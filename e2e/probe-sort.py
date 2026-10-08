#!/usr/bin/env python3
"""
How Jellyfin orders songs «by title»: FLAC and .m4a mixed, with and without disc/track numbers,
accents, lower case, «The…», numbers. Prints the order for each sortBy Kalena could ask for, and
the SortName Jellyfin keeps for each song. Run after e2e/setup-jellyfin.sh.
"""
import os
import subprocess
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from importlib import import_module

probe = import_module("probe-edit-persistence")
call, login, say, wait_scan = probe.call, probe.login, probe.say, probe.wait_scan

ROOT = os.path.join(os.getcwd(), "e2e", "media", "music", "Sort Artist")

# (title, album, file, track, disc)
SONGS = [
    ("Zeta", "Sort FLAC", "01 Zeta.flac", 1, None),
    ("beta", "Sort FLAC", "09 beta.flac", 9, None),
    ("Él", "Sort FLAC", "03 El.flac", 3, None),
    ("The Song", "Sort FLAC", "04 The Song.flac", 4, None),
    ("agua", "Sort M4A", "05 agua.m4a", 5, 1),
    ("Árbol", "Sort M4A", "02 Arbol.m4a", 2, 1),
    ("Mango", "Sort M4A", "01 Mango.m4a", 1, 1),
    ("¿Qué pasa?", "Sort M4A", "07 Que pasa.m4a", 7, 2),
    ("10 Años", "Sort M4A", "08 10 Anos.m4a", 8, 1),
    ("Casa", "Sort M4A", "Casa.m4a", None, None),
]


def make_files():
    for i, (title, album, name, track, disc) in enumerate(SONGS):
        folder = os.path.join(ROOT, album)
        os.makedirs(folder, exist_ok=True)
        codec = ["-c:a", "flac"] if name.endswith(".flac") else ["-c:a", "aac"]
        tags = ["-metadata", f"title={title}", "-metadata", "artist=Sort Artist", "-metadata", "album_artist=Sort Artist", "-metadata", f"album={album}"]
        if track:
            tags += ["-metadata", f"track={track}"]
        if disc:
            tags += ["-metadata", f"disc={disc}"]
        subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-f", "lavfi", "-i", f"sine=frequency={300 + i * 30}:duration=20", *codec, *tags,
                        os.path.join(folder, name)], check=True)


def main():
    token, uid = login("tester", "sonora-e2e")
    say("Orden de canciones «por título» (FLAC y .m4a mezclados)")
    make_files()
    call("POST", "/Library/Refresh", token)
    wait_scan(token, "escaneo")
    titles = {t for t, *_ in SONGS}
    for sort in ("SortName", "Name", "Name,SortName"):
        s, r = call("GET", "/Items", token, params={"userId": uid, "recursive": "true", "includeItemTypes": "Audio",
                                                     "sortBy": sort, "sortOrder": "Ascending", "fields": "SortName"})
        items = [it for it in (r.get("Items") or []) if it.get("Name") in titles] if s == 200 else []
        say(f"  sortBy={sort} (HTTP {s}):")
        for it in items:
            say(f"    · {it.get('Name')!r:16} SortName={it.get('SortName')!r} disco={it.get('ParentIndexNumber')} pista={it.get('IndexNumber')}")

    out = os.environ.get("GITHUB_STEP_SUMMARY")
    if out:
        with open(out, "a") as f:
            f.write("## Orden por título\n\n```\n" + "\n".join(probe.report) + "\n```\n")


if __name__ == "__main__":
    main()
