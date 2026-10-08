#!/usr/bin/env python3
"""
How Jellyfin reads back uploaded lyrics with accents (á, í, ñ…): plain UTF-8, UTF-8 with BOM, and
the exact request Kalena sends. Prints every line as Jellyfin returns it. Run after setup-jellyfin.sh.
"""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from importlib import import_module

probe = import_module("probe-edit-persistence")
call, login, say = probe.call, probe.login, probe.say

LRC = "[00:01.00]<00:01.00>Letra <00:01.60>editada <00:02.30>en <00:02.60>Kalena\n[00:05.00]Segunda línea\n[00:08.00]Canción ñandú pingüino\n"


def lines(token, iid):
    s, r = call("GET", f"/Audio/{iid}/Lyrics", token)
    if s != 200:
        return f"HTTP {s}"
    return [l.get("Text") for l in r.get("Lyrics") or []]


def main():
    token, uid = login("tester", "sonora-e2e")
    iid = probe.song(token, uid, "Track 3")
    say("Letras con tildes (Track 3)")
    variants = [
        ("UTF-8 sin BOM, text/plain", LRC.encode("utf-8"), "text/plain"),
        ("UTF-8 sin BOM, text/plain; charset=utf-8 (como Kalena 2.8.0)", LRC.encode("utf-8"), "text/plain; charset=utf-8"),
        ("UTF-8 con BOM", b"\xef\xbb\xbf" + LRC.encode("utf-8"), "text/plain; charset=utf-8"),
    ]
    import urllib.request
    for label, body, ctype in variants:
        req = urllib.request.Request(
            probe.BASE + f"/Audio/{iid}/Lyrics?fileName=03%20Track%203.lrc", data=body, method="POST",
            headers={"Authorization": probe.AUTH + f', Token="{token}"', "Content-Type": ctype},
        )
        try:
            with urllib.request.urlopen(req, timeout=30) as r:
                status = r.status
        except urllib.error.HTTPError as e:
            status = e.code
        say(f"  · {label}: subida HTTP {status} → {lines(token, iid)!r}")


if __name__ == "__main__":
    main()
