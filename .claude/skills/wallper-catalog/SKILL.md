---
name: wallper-catalog
description: Add, replace or remove videos of Wallper's downloadable wallpaper catalog end to end - probe the source, re-encode or remux it (H.264, video only, a key frame every second, capped bitrate and frame rate), make its preview, upload to R2, check it through the Worker, publish Remote Config. Use whenever the user asks to add, replace, remove or restore catalog wallpapers, or to touch the R2 bucket or the Remote Config catalog.
---

# Wallper catalog

Everything goes through `tools/catalog/catalog.py` (run it with `python3 -I`; `-h` on any command). Read its
docstring once. The app side (how phones read the catalog, what removal does to them) is in CLAUDE.md, «Catalog».

## Where things are

- `catalog-media/` (git-ignored, in the project root): the sources `<id>.<ext>` (the only copies: never delete,
  overwrite or `git clean -x` them), `ready/<id>.mp4` (served), `previews/<id>.webp`, and `catalog.json`, the
  catalog itself: Remote Config's `wallpaper_catalog`. `add`/`remove` keep the debug build's
  `app/src/debug/assets/catalog.json` the same. Neither is in git: they have the Worker's address, whose
  subdomain is the user's email.
- The server: a private R2 bucket `wallper` behind the Worker at `catalog.json`'s `baseUrl` (Workers Free plan,
  100k requests a day: don't loop over it). Files are named `<id>-<sha256[:10]>.<ext>` and served `immutable`: a
  changed file is a new name, never an overwrite.
- Remote Config: the Firebase service account key in `firebase/` (git-ignored). Never print it.
- Uploads and deletions in R2 go through wrangler (`npx --yes wrangler@4`). It needs the user's `npx wrangler login`
  once; if `upload` says they aren't logged in, ask them to run it (or to upload the files `upload --dry-run`
  lists through the dashboard, into the bucket's root), then go on.

## The recipe, and why

- **H.264 only** (High; Main as it comes in a remux). The user turned HEVC and AV1 down: not every phone decodes
  them. Level 5.1 at most for 4K at 30: a stream that says 5.2 is turned down by decoders that stop at 5.1, so a
  remux rewrites its level (`prepare` does it by itself).
- **Video only**, no metadata, `moov` first: the app never plays sound, and a phone streams nothing but needs the
  index first anyway.
- **A key frame every second**: a clip cut from the middle decodes from the key frame before its start at every
  loop (CLAUDE.md, «Stall protection»).
- **60 fps becomes 30** (half the decoding on a wallpaper that runs all day), as an even frame rate so the loop's
  last frame lasts as long as the others. Other rates stay as they are.
- **CRF 20 and a cap**: 35 Mbit/s for 4K, 16 for 1440p, 10 for 1080p, and no more than the source's bitrate × 0.75
  when the frame rate halves, × 1.25 otherwise (the key frames cost a little). `--cap` overrides.
- **Remux, don't re-encode**, what already fits: H.264, key frames at most a second apart, no frame rate to change.
  A re-encode of a delivery file only loses quality. The user's 40 Mbit/s masters from DaVinci are re-encoded, at
  about their own bitrate.
- **No downscaling of the user's portrait masters** (2160 wide): the crop zooms, and a turned screen's window is cut
  from the width. The user decided so.
- **Repeated frames**: a DaVinci timeline at 29.97 over 24 or 25 fps content repeats every 5th or 6th frame (a
  judder). `probe` shows the pattern; `prepare --drop-repeats --fps 24` (or 25) takes them out. Slow footage shows
  many near-repeats with no pattern: that isn't it.
- **Ids are digits only**, like the rest. A new one: the source file's modification time, `stat -f %m`; check it
  isn't taken. Rename the source to `<id>.<ext>` (a rename, not a copy). Never reuse an id, and never give a video
  that is in the catalog a new one: phones match their downloads by id, and a new id offers the same video twice.
- **Preview**: 1200 px tall WebP of the first frame, or a little past a fade from black (`preview` finds it). Look
  at it.

## Adding videos

1. `probe` every source. Tell the user what you found and decide with them what isn't obvious (a frame rate to
   change, repeats, a low-quality source, an odd size). Name the new ids.
2. `prepare <id> <source> [...]`, then `verify <id>`: video only, key frames ≤ 1 s apart, even frames, `moov`
   first, level ≤ 5.1; PSNR against the source where the frames match (expect 42+ dB; a remux is `inf`). Compare
   sizes with the source: a re-encode that grew it is wrong.
3. `preview <id>` and look at the picture.
4. `add <ids>`: new ones go to the end of the list (the list's order is the catalog's: the user may reorder
   `catalog.json` by hand).
5. `upload <ids>`, then `check <ids> --full` (downloads and hashes them through the Worker).
6. `publish`: it checks every file the catalog names first and refuses a catalog that names a missing one. It is
   what the user asked for, so publish without asking again; report the version.

## Replacing a video (a better export, same id)

`prepare` the same id, `preview`, `add` (it updates in place and says what changed), `upload`, `check --full`,
`publish`. Phones that downloaded it keep their copy. The old files stay on the server: delete them later, as
below.

## Removing videos

1. `remove <ids>`, then `publish`. Phones then drop the offer, its preview and any unfinished download; a download
   stays, the user's own wallpaper now, without «Collection».
2. Only later (a day or more: a phone may hold the old catalog) delete the files `remove` listed:
   `r2-delete <keys> --yes`, and only after the user said yes to deleting them; it can't be undone. The tool
   refuses keys `catalog.json` still names.

Off the server only (without `remove`) is safe too: the preview's 404 hides the video. But take it out of the
catalog first.

## Restoring

`versions` lists Remote Config's history; `rollback <n> --yes` brings a version back, after the user's yes (every
phone gets it). A rollback brings back the whole template, `catalog_enabled` and its conditions too: say what that
switch will be after it. Rebuilding a catalog by hand: keep every id as it was, or downloads stop matching.

## Switching the catalog off

`catalog_enabled` (a boolean of its own in Remote Config, set in the Firebase console, not by this tool) false turns
the catalog off, for everyone or for the users a condition picks (a random percentile, an app version): offers and
preview requests go at once, downloads stay. `publish` leaves it as it is. Never use an empty `wallpaper_catalog`
for that: `publish` writes that parameter whole, and an empty catalog (`[]`) removes previews and unfinished
downloads.

## Afterwards

Report what was added or removed, the sizes, the Remote Config version. Video playback can't be checked on the
emulator (its decoder fails on every video): ask the user to look on a phone.
