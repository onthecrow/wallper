#!/usr/bin/env python3
"""Finds casts in a release build that crash Androids older than the class they cast to.

A class of the app that implements (or extends) a framework type newer than minSdk can't be loaded on
older Androids. That is fine while only code behind an API check touches it. But R8 merges lambdas of
unrelated code into one class, and a lambda that captures such an object casts it to its class there
(check-cast): on an older Android the merged class then fails for all of its lambdas, whoever they
belong to. 3.1 (10) crashed Android 8 and 9 that way all over the app (PowerSaving's thermal listener,
cast in a class shared with Compose, Nimbus, Firebase and WorkManager).

Usage: check_release_dex.py <apk or aab> [--min-sdk 24]
Needs the Android SDK (ANDROID_HOME or ~/Library/Android/sdk): dexdump and a platform's api-versions.xml.
Exits 1 when it finds such a cast outside the class itself.
"""
import argparse
import os
import re
import subprocess
import sys
import tempfile
import xml.etree.ElementTree as ET
import zipfile
from pathlib import Path


def sdk_root() -> Path:
    for name in ("ANDROID_HOME", "ANDROID_SDK_ROOT"):
        if os.environ.get(name):
            return Path(os.environ[name])
    return Path.home() / "Library/Android/sdk"


def version_key(path: Path):
    return [int(part) for part in re.findall(r"\d+", path.name)]


def newest(paths):
    paths = sorted(paths, key=version_key)
    if not paths:
        sys.exit("check_release_dex: the Android SDK has no build-tools or no platform with api-versions.xml")
    return paths[-1]


def api_levels(sdk: Path) -> dict:
    """Framework class (as a dex descriptor) -> the API level it came in."""
    xml = newest(p for p in (sdk / "platforms").glob("android-*") if (p / "data/api-versions.xml").exists())
    levels = {}
    for cls in ET.parse(xml / "data/api-versions.xml").getroot().iter("class"):
        levels[f"L{cls.get('name')};"] = int(float(cls.get("since", "1")))
    return levels


# Framework types whose subclasses in the app are known to be safe to cast to: kotlinx.serialization
# tries its ClassValue caches (API 34) inside a try and falls back, and the casts are in those caches.
ALLOWED = {"Ljava/lang/ClassValue;"}

CLASS = re.compile(r"^\s*Class descriptor\s*:\s*'(L[^']+;)'")
SUPER = re.compile(r"^\s*Superclass\s*:\s*'(L[^']+;)'")
INTERFACE = re.compile(r"^\s*#\d+\s*:\s*'(L[^']+;)'")
METHOD = re.compile(r"\|\[[0-9a-f]+\] (\S+?)\.([^.:\s]+):")
CAST = re.compile(r"\|[0-9a-f]+: (check-cast|instance-of) .*?(L[^;\s]+;) // type@")


def scan(dumps):
    parents = {}  # program class -> its superclass and interfaces
    casts = []  # (in class, in method, instruction, target)
    for dump in dumps:
        current, in_interfaces, method = None, False, None
        for line in dump.splitlines():
            if "|" in line:
                found = METHOD.search(line)
                if found:
                    method = found.group(1), found.group(2)
                    continue
                found = CAST.search(line)
                if found and method:
                    casts.append((method[0], method[1], found.group(1), found.group(2)))
                continue
            found = CLASS.match(line)
            if found:
                current, in_interfaces = found.group(1), False
                parents[current] = []
                continue
            if current is None:
                continue
            found = SUPER.match(line)
            if found:
                parents[current].append(found.group(1))
            elif line.strip().startswith("Interfaces"):
                in_interfaces = True
            elif line.strip().startswith(("Static fields", "Annotations", "Class #")):
                in_interfaces = False
            elif in_interfaces:
                found = INTERFACE.match(line)
                if found:
                    parents[current].append(found.group(1))
    return parents, casts


def main():
    args = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    args.add_argument("archive", type=Path)
    args.add_argument("--min-sdk", type=int, default=24)
    args = args.parse_args()

    sdk = sdk_root()
    dexdump = newest(p for p in (sdk / "build-tools").iterdir() if (p / "dexdump").exists()) / "dexdump"
    levels = api_levels(sdk)

    dumps = []
    with tempfile.TemporaryDirectory() as tmp, zipfile.ZipFile(args.archive) as archive:
        for name in archive.namelist():
            if re.search(r"(^|/)classes\d*\.dex$", name):
                dex = Path(archive.extract(name, tmp))
                dumps.append(subprocess.run([dexdump, "-d", dex], capture_output=True, check=True)
                             .stdout.decode("utf-8", "replace"))
    if not dumps:
        sys.exit(f"check_release_dex: no dex files in {args.archive}")

    parents, casts = scan(dumps)

    needs = {}  # program class -> (API level it needs, the framework type that asks for it)

    def needed(cls, seen=()):
        if cls in needs:
            return needs[cls]
        worst = (0, None)
        for parent in parents.get(cls, []):
            if parent in parents:
                if parent not in seen:
                    worst = max(worst, needed(parent, seen + (cls,)), key=lambda need: need[0])
            elif levels.get(parent, 0) > worst[0]:
                worst = (levels[parent], parent)
        needs[cls] = worst
        return worst

    unloadable = {cls: needed(cls) for cls in parents
                  if needed(cls)[0] > args.min_sdk and needed(cls)[1] not in ALLOWED}
    bad = sorted({cast for cast in casts if cast[3] in unloadable and cast[0] != cast[3][1:-1]})

    print(f"{len(unloadable)} classes of the app need an Android newer than minSdk {args.min_sdk}.")
    if not bad:
        print("None is cast to outside itself.")
        return
    print(f"{len(bad)} casts to them (names as in the build; see its mapping.txt):")
    for owner, method, instruction, target in bad:
        level, why = unloadable[target]
        print(f"  {owner}.{method}: {instruction} {target} (API {level}: {why})")
    sys.exit(1)


if __name__ == "__main__":
    main()
