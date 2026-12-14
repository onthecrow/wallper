#!/usr/bin/env python3
"""The catalog of downloadable wallpapers: its videos from source to the server and Remote Config.

Media live in catalog-media/ (git-ignored; WALLPER_CATALOG_MEDIA overrides it):
  <id>.<ext>        the sources, the only copies: never `git clean -x`
  ready/<id>.mp4    what the server serves
  previews/<id>.webp
  catalog.json      the catalog itself, Remote Config's `wallpaper_catalog` (it has the server's address)

Steps, each its own command (`catalog.py <command> -h`):
  probe SOURCE...       what a source is and what `prepare` would do with it
  prepare ID SOURCE     the video as served: H.264, video only, a key frame every second, capped bitrate
  verify ID             checks ready/<id>.mp4 (and against its source)
  preview ID            previews/<id>.webp
  add ID...             puts the videos into catalog.json under names hashed from their content
  remove ID...          takes them out of catalog.json; their files stay on the server until r2-delete
  upload [ID...]        sends the files catalog.json names to R2 (wrangler; `npx wrangler login` once)
  check [ID...]         asks the server, through the Worker, for every file catalog.json names
  publish               Remote Config: checks the files first, validates, then publishes catalog.json
  versions | rollback N Remote Config's history
  r2-delete KEY...      deletes files no catalog names any more

Needs ffmpeg, ffprobe, cwebp, openssl and (for R2) node. Everything runs on this machine; nothing is in the app.
"""
import argparse
import base64
import hashlib
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
import time
import urllib.error
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
MEDIA = Path(os.environ.get('WALLPER_CATALOG_MEDIA', ROOT / 'catalog-media'))
READY = MEDIA / 'ready'
PREVIEWS = MEDIA / 'previews'
CATALOG = MEDIA / 'catalog.json'
DEBUG_ASSET = ROOT / 'app/src/debug/assets/catalog.json'
FIREBASE_DIR = ROOT / 'firebase'
BUCKET = os.environ.get('WALLPER_R2_BUCKET', 'wallper')
PARAMETER = 'wallpaper_catalog'
REMOTE_CONFIG_SCOPE = 'https://www.googleapis.com/auth/firebase.remoteconfig'
USER_AGENT = 'wallper-catalog-tool'

# The recipe (see the skill): x264 High, CRF 20, a key frame every second, the bitrate capped by the
# resolution and by the source's own bitrate.
CRF = 20
RESOLUTION_CAPS_KBPS = [(3840, 35_000), (2560, 16_000), (0, 10_000)]  # by the longer side
FACTOR_HALVED = 0.75   # 60 -> 30 fps: half the frames
FACTOR_KEPT = 1.25     # same frames, plus key frames every second


def die(message):
    sys.exit(f'error: {message}')


def run(command, **kwargs):
    return subprocess.run(command, check=True, **kwargs)


def ffprobe_json(path, *entries):
    out = subprocess.run(['ffprobe', '-v', 'error', *entries, '-of', 'json', str(path)],
                         capture_output=True, text=True, check=True).stdout
    return json.loads(out)


def video_stream(path):
    streams = ffprobe_json(path, '-select_streams', 'v:0', '-show_entries',
                           'stream=codec_name,profile,level,width,height,r_frame_rate,avg_frame_rate,nb_frames,'
                           'duration,bit_rate,pix_fmt')['streams']
    if not streams:
        die(f'{path}: no video')
    return streams[0]


def rate(text):
    num, den = (int(x) for x in text.split('/'))
    return num / den if den else 0.0


def half_rate(text):
    """Half of a rate as ffmpeg writes it: 60/1 -> 30, 60000/1001 -> 30000/1001, 50/1 -> 25."""
    num, den = (int(x) for x in text.split('/'))
    if num % 2 == 0:
        num //= 2
    else:
        den *= 2
    return str(num) if den == 1 else f'{num}/{den}'


def stream_types(path):
    return [s['codec_type'] for s in ffprobe_json(path, '-show_entries', 'stream=codec_type')['streams']]


def key_gap(path):
    out = subprocess.run(['ffprobe', '-v', 'error', '-select_streams', 'v:0', '-show_entries', 'packet=pts_time,flags',
                          '-of', 'csv=p=0', str(path)], capture_output=True, text=True, check=True).stdout
    keys = [float(t) for t, f in (line.split(',')[:2] for line in out.splitlines() if ',' in line)
            if 'K' in f and t not in ('', 'N/A')]
    gaps = [b - a for a, b in zip(keys, keys[1:])]
    return len(keys), max(gaps) if gaps else 0.0


def frame_durations(path):
    out = subprocess.run(['ffprobe', '-v', 'error', '-select_streams', 'v:0', '-show_entries', 'packet=duration_time',
                          '-of', 'csv=p=0', str(path)], capture_output=True, text=True, check=True).stdout
    counts = {}
    for line in out.split():
        counts[line] = counts.get(line, 0) + 1
    return counts


def moov_first(path):
    with open(path, 'rb') as f:
        return b'moov' in f.read(64)


def frame_diffs(path):
    """The mean luma difference of each frame from the one before, on a small copy: ~0 for a repeated frame."""
    out = subprocess.run(['ffmpeg', '-v', 'error', '-i', str(path), '-vf',
                          'scale=270:-2,tblend=all_mode=difference,signalstats,'
                          'metadata=print:key=lavfi.signalstats.YAVG:file=-', '-f', 'null', '-'],
                         capture_output=True, text=True).stdout
    return [float(line.split('=')[1]) for line in out.splitlines() if 'YAVG=' in line]


def frame_lumas(path):
    out = subprocess.run(['ffmpeg', '-v', 'error', '-i', str(path), '-vf',
                          'scale=96:-2,signalstats,metadata=print:key=lavfi.signalstats.YAVG:file=-', '-f', 'null',
                          '-'], capture_output=True, text=True).stdout
    return [float(line.split('=')[1]) for line in out.splitlines() if 'YAVG=' in line]


def fade_in_frames(path):
    """Frames before the picture reaches 80% of its mean brightness: a fade from black at the start."""
    lumas = frame_lumas(path)
    if not lumas:
        return 0
    mean = sum(lumas) / len(lumas)
    frames = 0
    while frames < len(lumas) and lumas[frames] < 0.8 * mean:
        frames += 1
    return frames


def resolution_cap(width, height):
    longer = max(width, height)
    return next(cap for side, cap in RESOLUTION_CAPS_KBPS if longer >= side)


def level_for(width, height, fps):
    """The H.264 level such a video needs (macroblocks per frame and per second), at least 4.1."""
    mbs = ((width + 15) // 16) * ((height + 15) // 16)
    for level, max_fs, max_mbps in (('4.1', 8192, 245_760), ('5.0', 22_080, 589_824), ('5.1', 36_864, 983_040),
                                    ('5.2', 36_864, 2_073_600)):
        if mbs <= max_fs and mbs * fps <= max_mbps:
            return level
    die(f'{width}x{height} at {fps:.2f} fps fits no H.264 level up to 5.2')


def plan(source):
    """What prepare would do with [source] by default."""
    s = video_stream(source)
    fps = rate(s['r_frame_rate'])
    halves = fps > 50
    out_fps = fps / 2 if halves else fps
    width, height = int(s['width']), int(s['height'])
    bitrate = int(s.get('bit_rate') or 0) // 1000
    cap = resolution_cap(width, height)
    if bitrate:
        cap = min(cap, int(bitrate * (FACTOR_HALVED if halves else FACTOR_KEPT)))
    keys, gap = key_gap(source)
    remux = (s['codec_name'] == 'h264' and not halves and gap <= 1.05 and s.get('pix_fmt') == 'yuv420p'
             and s.get('profile') in ('High', 'Main', 'Constrained Baseline', 'Baseline'))
    return {
        'fps': half_rate(s['r_frame_rate']) if halves else 'keep',
        'cap': cap,
        'level': level_for(width, height, out_fps),
        'remux': remux,
        'source_level': s.get('level'),
    }


# probe

def cmd_probe(args):
    for source in args.sources:
        path = Path(source)
        s = video_stream(path)
        fps, avg = rate(s['r_frame_rate']), rate(s['avg_frame_rate'])
        keys, gap = key_gap(path)
        durations = frame_durations(path)
        diffs = frame_diffs(path)
        repeats = [i + 1 for i, d in enumerate(diffs) if d < 0.15]
        fade = fade_in_frames(path)
        p = plan(path)
        print(f'== {path.name} ({path.stat().st_size / 1e6:.1f} MB)')
        print(f"   {s['codec_name']} {s.get('profile')} L{int(s.get('level', 0)) / 10:.1f} {s['width']}x{s['height']} "
              f"{s.get('pix_fmt')}, {fps:.3f} fps (avg {avg:.3f}), {int(s.get('bit_rate') or 0) / 1e6:.1f} Mbit/s, "
              f"{float(s.get('duration') or 0):.2f} s, {s.get('nb_frames')} frames")
        print(f'   streams {stream_types(path)}, {keys} key frames, longest gap {gap:.2f} s, '
              f"moov {'first' if moov_first(path) else 'LATE'}, frame durations {sorted(durations, key=durations.get, reverse=True)[:3]}")
        mean = sum(diffs) / len(diffs) if diffs else 0
        print(f'   frame-to-frame difference: mean {mean:.2f}; {len(repeats)} near-repeats at {repeats[:12]}'
              f"{' (a pattern every N frames is a frame-rate conversion: prepare --drop-repeats)' if len(repeats) > len(diffs) / 8 and mean > 0.3 else ''}")
        if fade:
            print(f'   fades in from black over {fade} frames: preview --frame {fade + 10} or later')
        verb = 'remux (no re-encode)' if p['remux'] else f"re-encode, fps {p['fps']}, cap {p['cap']} kbit/s"
        print(f"   prepare would: {verb}, level {p['level']}")


# prepare

def cmd_prepare(args):
    source = Path(args.source)
    if not source.exists():
        die(f'{source} not found')
    if not re.fullmatch(r'[0-9]+', args.id):
        die('an id is digits only, like the others')
    p = plan(source)
    out = Path(args.out) if args.out else READY / f'{args.id}.mp4'
    out.parent.mkdir(parents=True, exist_ok=True)
    common = ['-map', '0:v:0', '-an', '-sn', '-dn', '-map_metadata', '-1', '-map_chapters', '-1',
              '-movflags', '+faststart']
    remux = args.remux if args.remux is not None else (p['remux'] and not args.drop_repeats and args.fps is None)
    if remux:
        # A stream that says it needs more than it does (5.2 for 4K at 30) is told what it needs: a decoder that
        # stops at 5.1 would turn it down.
        set_level = args.set_level or (p['level'] if int(p['source_level'] or 0) > round(float(p['level']) * 10) else None)
        if set_level:
            print(f"level {int(p['source_level']) / 10:.1f} -> {set_level}")
        bsf = ['-bsf:v', f'h264_metadata=level={set_level}'] if set_level else []
        run(['ffmpeg', '-hide_banner', '-v', 'error', '-y', '-i', str(source), *common, '-c:v', 'copy', *bsf, str(out)])
        print(f'remuxed {source.name} -> {out}')
        return
    s = video_stream(source)
    fps = args.fps or p['fps']
    filters = []
    timing = ['-fps_mode', 'passthrough', '-enc_time_base', 'demux']
    if args.drop_repeats is not None:
        if fps == 'keep':
            die('--drop-repeats needs --fps: the rate the content really has (24, 25, ...)')
        diffs = frame_diffs(source)
        drop = [i + 1 for i, d in enumerate(diffs) if d < args.drop_repeats]
        print(f'dropping {len(drop)} repeated frames of {len(diffs) + 1}')
        expression = '+'.join(f'eq(n\\,{i})' for i in drop) or '0'
        filters += [f"select='not({expression})'", f'settb=1/{fps}', 'setpts=N']
        timing = ['-fps_mode', 'cfr', '-r', fps]
    elif fps != 'keep':
        filters.append(f'fps={fps}')
        timing = ['-fps_mode', 'cfr']
    if args.scale:
        filters.append(f'scale={args.scale}:flags=lanczos')
    out_fps = rate(fps if '/' in fps else f'{fps}/1') if fps != 'keep' else rate(s['r_frame_rate'])
    width, height = (int(x) for x in args.scale.split(':')) if args.scale else (int(s['width']), int(s['height']))
    level = args.level or level_for(width, height, out_fps)
    cap = args.cap or p['cap']
    vf = ['-vf', ','.join(filters)] if filters else []
    print(f'== {args.id} <- {source.name}: fps {fps}, cap {cap} kbit/s, level {level}')
    run(['ffmpeg', '-hide_banner', '-v', 'error', '-nostats', '-y', '-i', str(source), *common, *vf, *timing,
         '-c:v', 'libx264', '-preset', 'slow', '-crf', str(CRF), '-maxrate', f'{cap}k', '-bufsize', f'{cap * 2}k',
         '-profile:v', 'high', '-level:v', level, '-pix_fmt', 'yuv420p',
         '-force_key_frames', 'expr:gte(t,n_forced*1)',
         '-color_primaries', 'bt709', '-color_trc', 'bt709', '-colorspace', 'bt709', '-color_range', 'tv',
         str(out)])
    print(f'wrote {out} ({out.stat().st_size / 1e6:.1f} MB)')


# verify

def cmd_verify(args):
    failed = False
    for id_ in args.ids:
        out = READY / f'{id_}.mp4'
        s = video_stream(out)
        types = stream_types(out)
        keys, gap = key_gap(out)
        durations = frame_durations(out)
        problems = []
        if types != ['video']:
            problems.append(f'streams {types}')
        if gap > 1.05:
            problems.append(f'key frames {gap:.2f} s apart')
        if not moov_first(out):
            problems.append('moov not first')
        if len(durations) > 2:
            problems.append(f'uneven frame durations {durations}')
        if int(s.get('level', 0)) > 51:
            problems.append(f"level {int(s['level']) / 10:.1f}: decoders that stop at 5.1 won't offer it")
        if s['codec_name'] != 'h264':
            problems.append(f"codec {s['codec_name']}")
        line = (f"{id_}: {s['width']}x{s['height']} {rate(s['r_frame_rate']):.3f} fps L{int(s.get('level', 0)) / 10:.1f}, "
                f"{out.stat().st_size / 1e6:.1f} MB, {keys} keys, gap {gap:.2f} s")
        source = next((p for p in MEDIA.glob(f'{id_}.*') if p.is_file()), None)
        if source and not args.no_psnr:
            src = video_stream(source)
            if src.get('nb_frames') == s.get('nb_frames'):
                log = subprocess.run(['ffmpeg', '-v', 'info', '-nostats', '-i', str(out), '-i', str(source),
                                      '-filter_complex', '[0:v]settb=1/100,setpts=N[a];[1:v]settb=1/100,setpts=N[b];'
                                      '[a][b]psnr', '-f', 'null', '-'], capture_output=True, text=True).stderr
                m = re.search(r'average:([0-9.inf]+)', log)
                line += f', PSNR {m.group(1) if m else "?"} dB'
            else:
                line += f", {s.get('nb_frames')} frames from {src.get('nb_frames')} (no PSNR)"
        print(line + (' | ' + '; '.join(problems) if problems else ' | ok'))
        failed |= bool(problems)
    if failed:
        sys.exit(1)


# preview

def cmd_preview(args):
    out_png = Path(tempfile.mkstemp(suffix='.png')[1])
    try:
        video = READY / f'{args.id}.mp4'
        if args.frame is not None:
            frame = args.frame
        else:
            fade = fade_in_frames(video)
            frame = fade + 10 if fade else 0
        PREVIEWS.mkdir(parents=True, exist_ok=True)
        run(['ffmpeg', '-v', 'error', '-y', '-i', str(video), '-vf',
             f"select='eq(n\\,{frame})',setparams=color_primaries=bt709:color_trc=bt709:colorspace=bt709:range=tv,"
             'scale=-2:1200:flags=lanczos+accurate_rnd+full_chroma_int:in_color_matrix=bt709:in_range=tv,format=rgb24',
             '-frames:v', '1', str(out_png)])
        target = PREVIEWS / f'{args.id}.webp'
        run(['cwebp', '-quiet', '-q', '78', '-m', '6', '-sharp_yuv', '-metadata', 'none', str(out_png), '-o', str(target)])
        print(f'{target} from frame {frame} ({target.stat().st_size / 1e3:.0f} KB)')
    finally:
        out_png.unlink(missing_ok=True)


# catalog.json

def sha256(path):
    h = hashlib.sha256()
    with open(path, 'rb') as f:
        for block in iter(lambda: f.read(1 << 20), b''):
            h.update(block)
    return h.hexdigest()


def load_catalog():
    if not CATALOG.exists():
        die(f'{CATALOG} not found')
    return json.loads(CATALOG.read_text())


def save_catalog(catalog):
    text = json.dumps(catalog, indent=2) + '\n'
    CATALOG.write_text(text)
    DEBUG_ASSET.parent.mkdir(parents=True, exist_ok=True)
    DEBUG_ASSET.write_text(text)
    print(f"{CATALOG.name}: {len(catalog['wallpapers'])} videos (also the debug build's asset)")


def codecs_of(stream):
    profile = {'High': 0x64, 'Main': 0x4D, 'Baseline': 0x42, 'Constrained Baseline': 0x42}[stream['profile']]
    constraints = 0x40 if stream['profile'] == 'Constrained Baseline' else 0
    return 'avc1.%02x%02x%02x' % (profile, constraints, int(stream['level']))


def entry_of(id_):
    video, preview = READY / f'{id_}.mp4', PREVIEWS / f'{id_}.webp'
    for path in (video, preview):
        if not path.exists():
            die(f'{path} not found: prepare and preview it first')
    s = video_stream(video)
    video_hash = sha256(video)
    return {
        'id': id_,
        'video': f'{id_}-{video_hash[:10]}.mp4',
        'bytes': video.stat().st_size,
        'sha256': video_hash,
        'preview': f'{id_}-{sha256(preview)[:10]}.webp',
        'width': int(s['width']),
        'height': int(s['height']),
        'fps': round(rate(s['r_frame_rate']), 3),
        'codecs': codecs_of(s),
    }


def cmd_add(args):
    catalog = load_catalog()
    by_id = {w['id']: i for i, w in enumerate(catalog['wallpapers'])}
    for id_ in args.ids:
        entry = entry_of(id_)
        if id_ in by_id:
            old = catalog['wallpapers'][by_id[id_]]
            catalog['wallpapers'][by_id[id_]] = entry
            changed = [k for k in entry if entry[k] != old.get(k)]
            print(f"{id_}: updated in place ({', '.join(changed) or 'nothing changed'}); "
                  'phones that downloaded it keep their copy')
        else:
            catalog['wallpapers'].append(entry)
            print(f'{id_}: added at the end')
    save_catalog(catalog)


def cmd_remove(args):
    catalog = load_catalog()
    gone = [w for w in catalog['wallpapers'] if w['id'] in args.ids]
    missing = set(args.ids) - {w['id'] for w in gone}
    if missing:
        die(f"not in the catalog: {', '.join(sorted(missing))}")
    catalog['wallpapers'] = [w for w in catalog['wallpapers'] if w['id'] not in args.ids]
    save_catalog(catalog)
    print('publish now; delete these from R2 only later (a phone may still hold the old catalog for an hour or more):')
    for w in gone:
        print(f"  {w['video']} {w['preview']}")


# the server

def entries(catalog, ids):
    chosen = [w for w in catalog['wallpapers'] if not ids or w['id'] in ids]
    if ids and len(chosen) != len(set(ids)):
        die('some ids are not in the catalog: add them first')
    return chosen


def remote_file(base, key, full=False, expected=None):
    """(ok, note) for a file through the Worker: a range of one byte, or all of it with --full."""
    headers = {'User-Agent': USER_AGENT}
    if not full:
        headers['Range'] = 'bytes=0-0'
    request = urllib.request.Request(base + key, headers=headers)
    try:
        with urllib.request.urlopen(request, timeout=60) as response:
            ctype = response.headers.get('Content-Type')
            if full:
                h = hashlib.sha256()
                size = 0
                for block in iter(lambda: response.read(1 << 20), b''):
                    h.update(block)
                    size += len(block)
                return (expected is None or h.hexdigest() == expected), f'{size} bytes, {ctype}'
            total = int(response.headers.get('Content-Range', '/0').split('/')[-1])
            return response.status == 206, f'{total} bytes, {ctype}'
    except urllib.error.HTTPError as error:
        return False, f'HTTP {error.code}'
    except OSError as error:
        return False, str(error)[:80]


def check_files(catalog, ids=(), full=False):
    base = catalog['baseUrl']
    bad = []
    for w in entries(catalog, ids):
        ok, note = remote_file(base, w['video'], full, w['sha256'])
        if ok and not full and not note.startswith(f"{w['bytes']} "):
            ok, note = False, f"{note} (catalog says {w['bytes']})"
        print(f"{'ok ' if ok else 'BAD'} {w['video']}: {note}")
        bad += [] if ok else [w['video']]
        ok, note = remote_file(base, w['preview'])
        print(f"{'ok ' if ok else 'BAD'} {w['preview']}: {note}")
        bad += [] if ok else [w['preview']]
    return bad


def cmd_check(args):
    bad = check_files(load_catalog(), args.ids, args.full)
    if bad:
        sys.exit(f'{len(bad)} files missing or wrong')


def wrangler(*arguments):
    return ['npx', '--yes', 'wrangler@4', *arguments]


def cmd_upload(args):
    catalog = load_catalog()
    base = catalog['baseUrl']
    for w in entries(catalog, args.ids):
        for key, path, ctype in ((w['video'], READY / f"{w['id']}.mp4", 'video/mp4'),
                                 (w['preview'], PREVIEWS / f"{w['id']}.webp", 'image/webp')):
            if remote_file(base, key)[0]:
                print(f'there already: {key}')
                continue
            if sha256(path)[:10] != key.split('-')[-1].split('.')[0]:
                die(f"{path} isn't the file {key} names: run add again")
            command = wrangler('r2', 'object', 'put', f'{BUCKET}/{key}', f'--file={path}',
                               f'--content-type={ctype}', '--remote')
            if args.dry_run:
                print(' '.join(command))
            else:
                print(f'uploading {key} ({path.stat().st_size / 1e6:.1f} MB)')
                run(command)


def cmd_r2_delete(args):
    catalog = load_catalog()
    named = {k for w in catalog['wallpapers'] for k in (w['video'], w['preview'])}
    still = [k for k in args.keys if k in named]
    if still:
        die(f"still in catalog.json: {', '.join(still)}; remove and publish first")
    if not args.yes:
        die('deleting from R2 cannot be undone: pass --yes once the user has agreed')
    for key in args.keys:
        run(wrangler('r2', 'object', 'delete', f'{BUCKET}/{key}', '--remote'))


# Remote Config

def service_account():
    keys = sorted(FIREBASE_DIR.glob('*.json'))
    if len(keys) != 1:
        die(f'expected one service account key in {FIREBASE_DIR}, found {len(keys)}')
    return json.loads(keys[0].read_text())


def access_token(account):
    def b64(data):
        return base64.urlsafe_b64encode(data).rstrip(b'=')

    now = int(time.time())
    header = b64(json.dumps({'alg': 'RS256', 'typ': 'JWT'}).encode())
    claims = b64(json.dumps({'iss': account['client_email'], 'scope': REMOTE_CONFIG_SCOPE,
                             'aud': account['token_uri'], 'iat': now, 'exp': now + 600}).encode())
    signing_input = header + b'.' + claims
    fd, key_path = tempfile.mkstemp()
    try:
        os.chmod(key_path, 0o600)
        with os.fdopen(fd, 'w') as f:
            f.write(account['private_key'])
        signature = subprocess.run(['openssl', 'dgst', '-sha256', '-sign', key_path], input=signing_input,
                                   capture_output=True, check=True).stdout
    finally:
        os.remove(key_path)
    body = ('grant_type=urn%3Aietf%3Aparams%3Aoauth%3Agrant-type%3Ajwt-bearer&assertion='
            + (signing_input + b'.' + b64(signature)).decode()).encode()
    request = urllib.request.Request(account['token_uri'], data=body,
                                     headers={'Content-Type': 'application/x-www-form-urlencoded'})
    return json.load(urllib.request.urlopen(request, timeout=30))['access_token']


class RemoteConfig:
    def __init__(self):
        account = service_account()
        self.url = f"https://firebaseremoteconfig.googleapis.com/v1/projects/{account['project_id']}/remoteConfig"
        self.token = access_token(account)

    def call(self, method, url, body=None, headers=None):
        h = {'Authorization': 'Bearer ' + self.token, 'Accept-Encoding': 'identity'}
        h.update(headers or {})
        data = None
        if body is not None:
            data = json.dumps(body).encode()
            h['Content-Type'] = 'application/json; UTF-8'
        request = urllib.request.Request(url, data=data, method=method, headers=h)
        try:
            with urllib.request.urlopen(request, timeout=30) as response:
                return json.load(response), response.headers.get('ETag')
        except urllib.error.HTTPError as error:
            die(f'{method} {url}: HTTP {error.code}: {error.read().decode()[:600]}')

    def template(self):
        return self.call('GET', self.url)


def cmd_publish(args):
    catalog = load_catalog()
    if not args.skip_check:
        print('checking every file the catalog names on the server first:')
        if check_files(catalog):
            die('not publishing a catalog that names files the server hasn\'t: upload them first')
    rc = RemoteConfig()
    template, etag = rc.template()
    value = json.dumps(catalog, separators=(',', ':'), ensure_ascii=False)
    current = template.get('parameters', {}).get(PARAMETER, {}).get('defaultValue', {}).get('value')
    if current == value:
        print(f"Remote Config already has this catalog (version {template.get('version', {}).get('versionNumber')})")
        return
    template.setdefault('parameters', {})[PARAMETER] = {
        'defaultValue': {'value': value},
        'valueType': 'JSON',
        'description': 'The catalog of downloadable wallpapers (Wallper 3.0+): the server and each video\'s files.',
    }
    template.pop('version', None)
    headers = {'If-Match': etag or '*'}
    rc.call('PUT', rc.url + '?validateOnly=true', template, headers)
    print(f"valid: {len(catalog['wallpapers'])} videos, {len(value)} characters")
    if args.dry_run:
        return
    result, _ = rc.call('PUT', rc.url, template, headers)
    print(f"published as version {result.get('version', {}).get('versionNumber')}")


def cmd_versions(args):
    rc = RemoteConfig()
    versions, _ = rc.call('GET', rc.url + ':listVersions?pageSize=20')
    for v in versions.get('versions', []):
        print(f"{v.get('versionNumber'):>4} {v.get('updateTime')} {v.get('updateType')} {v.get('updateOrigin')} "
              f"{v.get('description', '')}")


def cmd_rollback(args):
    if not args.yes:
        die('a rollback changes what every phone gets: pass --yes once the user has agreed')
    rc = RemoteConfig()
    result, _ = rc.call('POST', rc.url + ':rollback', {'versionNumber': str(args.version)})
    print(f"rolled back: now version {result.get('version', {}).get('versionNumber')}")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = parser.add_subparsers(dest='command', required=True)

    p = sub.add_parser('probe', help='what a source is and what prepare would do')
    p.add_argument('sources', nargs='+')
    p.set_defaults(func=cmd_probe)

    p = sub.add_parser('prepare', help='the video as served, into ready/<id>.mp4')
    p.add_argument('id')
    p.add_argument('source')
    p.add_argument('--fps', help="output rate: 30, 30000/1001, 24, 25 ... (default: 60 -> half, else as it is); "
                                 "the content's rate with --drop-repeats")
    p.add_argument('--cap', type=int, help='bitrate cap in kbit/s (default: by resolution and the source)')
    p.add_argument('--level', help='H.264 level (default: what the size and rate need)')
    p.add_argument('--scale', help='W:H, e.g. 3840:2160 for a 4096-wide source')
    p.add_argument('--drop-repeats', type=float, metavar='THRESHOLD', nargs='?', const=0.3,
                   help='drop frames repeating the one before (a 29.97 timeline over 24/25 fps content)')
    p.add_argument('--remux', dest='remux', action='store_true', default=None, help='copy the stream as it is')
    p.add_argument('--no-remux', dest='remux', action='store_false', help='re-encode even if it could be copied')
    p.add_argument('--set-level', help='with a remux: rewrite the stream\'s level (5.2 -> 5.1 when it fits)')
    p.add_argument('--out', help='another output file, to try something without touching ready/')
    p.set_defaults(func=cmd_prepare)

    p = sub.add_parser('verify', help='checks ready/<id>.mp4')
    p.add_argument('ids', nargs='+')
    p.add_argument('--no-psnr', action='store_true')
    p.set_defaults(func=cmd_verify)

    p = sub.add_parser('preview', help='previews/<id>.webp')
    p.add_argument('id')
    p.add_argument('--frame', type=int, help='the frame (default: the first, or past a fade from black)')
    p.set_defaults(func=cmd_preview)

    p = sub.add_parser('add', help='into catalog.json, named by content')
    p.add_argument('ids', nargs='+')
    p.set_defaults(func=cmd_add)

    p = sub.add_parser('remove', help='out of catalog.json')
    p.add_argument('ids', nargs='+')
    p.set_defaults(func=cmd_remove)

    p = sub.add_parser('upload', help='to R2 with wrangler')
    p.add_argument('ids', nargs='*')
    p.add_argument('--dry-run', action='store_true')
    p.set_defaults(func=cmd_upload)

    p = sub.add_parser('check', help='every file on the server, through the Worker')
    p.add_argument('ids', nargs='*')
    p.add_argument('--full', action='store_true', help='download and hash the videos')
    p.set_defaults(func=cmd_check)

    p = sub.add_parser('publish', help='catalog.json to Remote Config')
    p.add_argument('--dry-run', action='store_true')
    p.add_argument('--skip-check', action='store_true')
    p.set_defaults(func=cmd_publish)

    p = sub.add_parser('versions', help="Remote Config's history")
    p.set_defaults(func=cmd_versions)

    p = sub.add_parser('rollback', help='Remote Config back to a version')
    p.add_argument('version', type=int)
    p.add_argument('--yes', action='store_true')
    p.set_defaults(func=cmd_rollback)

    p = sub.add_parser('r2-delete', help='delete files no catalog names')
    p.add_argument('keys', nargs='+')
    p.add_argument('--yes', action='store_true')
    p.set_defaults(func=cmd_r2_delete)

    for tool in ('ffmpeg', 'ffprobe'):
        if not shutil.which(tool):
            die(f'{tool} not found')
    args = parser.parse_args()
    args.func(args)


if __name__ == '__main__':
    main()
