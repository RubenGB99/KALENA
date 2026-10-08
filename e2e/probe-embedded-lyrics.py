#!/usr/bin/env python3
"""
Proof for songs whose lyrics are inside the audio file's own tags (no .lrc): does Jellyfin show
them, and when a client uploads new lyrics, which ones win (now and after every kind of scan)?
FLAC (LYRICS Vorbis comment), MP3 (ID3 USLT) and M4A (©lyr). Run after e2e/setup-jellyfin.sh.
"""
import os
import subprocess
import sys
import time

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from importlib import import_module

probe = import_module("probe-edit-persistence")
call, login, lyrics, say, wait_scan = probe.call, probe.login, probe.lyrics, probe.say, probe.wait_scan

MODE = os.environ.get("MEDIA_MODE", "rw")
ALBUM = os.path.join(os.getcwd(), "e2e", "media", "music", "Embedded Artist", "Embedded Album")

OLD = "[00:01.00]Letra original del archivo\n[00:05.00]Segunda línea original\n"
NEW = "[00:01.00]<00:01.00>Letra <00:01.60>nueva <00:02.30>de <00:02.60>Kalena\n[00:05.00]<00:05.00>Segunda <00:05.80>línea <00:06.50>nueva\n"

FILES = [
    ("Embedded FLAC", "01 Embedded FLAC.flac", ["-c:a", "flac"]),
    ("Embedded MP3", "02 Embedded MP3.mp3", ["-c:a", "libmp3lame", "-id3v2_version", "3"]),
    ("Embedded M4A", "03 Embedded M4A.m4a", ["-c:a", "aac"]),
    # Dolby Atmos music usually comes as E-AC-3 in .mp4.
    ("Embedded MP4", "04 Embedded MP4.mp4", ["-c:a", "eac3", "-ac", "6", "-b:a", "384k"]),
]


def make_files():
    os.makedirs(ALBUM, exist_ok=True)
    for i, (title, name, codec) in enumerate(FILES, 1):
        subprocess.run(
            ["ffmpeg", "-loglevel", "error", "-y", "-f", "lavfi", "-i", f"sine=frequency={500 + i * 70}:duration=60",
             *codec, "-metadata", f"title={title}", "-metadata", "artist=Embedded Artist", "-metadata", "album_artist=Embedded Artist",
             "-metadata", "album=Embedded Album", "-metadata", f"track={i}", "-metadata", f"lyrics={OLD}",
             os.path.join(ALBUM, name)],
            check=True,
        )
    out = subprocess.run(["ffprobe", "-v", "error", "-show_entries", "format_tags", "-of", "compact", os.path.join(ALBUM, FILES[1][1])], capture_output=True, text=True)
    say(f"  · Etiquetas del MP3 (comprobación): {'lyrics' in out.stdout.lower() or 'uslt' in out.stdout.lower()}")


def find(token, uid, title):
    """The item's id (any type: a .mp4 may be indexed as a video), or None if it never appears."""
    for _ in range(40):
        s, r = call("GET", "/Items", token, params={"userId": uid, "recursive": "true", "searchTerm": title})
        for it in (r.get("Items") or []) if s == 200 else []:
            if it["Name"] == title or it["Name"].startswith(title):
                say(f"  · {title}: Jellyfin lo ve como «{it.get('Type')}» ({it.get('MediaType')})")
                return it["Id"]
        time.sleep(3)
    say(f"  · {title}: Jellyfin NO lo ha indexado")
    return None


def main():
    token, uid = login("tester", "sonora-e2e")
    s, info = call("GET", "/System/Info", token)
    say(f"Jellyfin {info.get('Version')} · letras DENTRO del archivo · carpeta «{MODE}»")
    make_files()
    call("POST", "/Library/Refresh", token)
    found = {title: find(token, uid, title) for title, _, _ in FILES}
    ids = {t: i for t, i in found.items() if i}
    wait_scan(token, "escaneo inicial")

    say("")
    say("1) ¿Jellyfin muestra la letra que va dentro del archivo?")
    for title, iid in ids.items():
        say(f"  · {title}: {lyrics(token, iid)}")

    s, folders = call("GET", "/Library/VirtualFolders", token)
    music = next(f for f in folders if f.get("CollectionType") == "music")
    opts = music.get("LibraryOptions") or {}

    def upload(label):
        say("")
        say(label)
        for title, iid in ids.items():
            name = next(n for t, n, _ in FILES if t == title).rsplit(".", 1)[0] + ".lrc"
            s, r = call("POST", f"/Audio/{iid}/Lyrics", token, params={"fileName": name}, raw=NEW, ctype="text/plain")
            l = lyrics(token, iid)
            win = "NUEVA" if l and l["primera"] and "nueva" in l["primera"] else ("VIEJA" if l and l["primera"] and "original" in l["primera"] else "?")
            say(f"  · {title}: subida HTTP {s} → Jellyfin muestra la {win} · {l}")

    upload("2) Subir letra nueva con «guardar letras junto a la música» DESACTIVADO (lo normal)")
    if MODE == "rw":
        opts["SaveLyricsWithMedia"] = True
        s, _ = call("POST", "/Library/VirtualFolders/LibraryOptions", token, body={"Id": music["ItemId"], "LibraryOptions": opts})
        upload(f"3) Lo mismo con la opción ACTIVADA (HTTP {s})")
        say(f"  · Archivos en la carpeta: {sorted(os.listdir(ALBUM))}")

    def check(stage):
        say(f"  Tras «{stage}»:")
        for title, iid in ids.items():
            l = lyrics(token, iid)
            win = "NUEVA" if l and l["primera"] and "nueva" in l["primera"] else ("VIEJA" if l and l["primera"] and "original" in l["primera"] else "?")
            say(f"    · {title}: {win}")

    say("")
    say("3b) Se bloquean FLAC y MP4 (como haría Kalena al guardar); M4A queda sin bloquear")
    for title in ("Embedded FLAC", "Embedded MP4"):
        if title not in ids:
            continue
        it = probe.item(token, uid, ids[title])
        it["LockData"] = True
        s, _ = call("POST", f"/Items/{ids[title]}", token, body=it)
        say(f"  · {title} bloqueada → HTTP {s}")

    say("")
    say("4) Escaneos")
    call("POST", "/Library/Refresh", token)
    wait_scan(token, "escaneo normal")
    check("escaneo normal")
    future = time.time() + 120
    for _, name, _ in FILES:
        os.utime(os.path.join(ALBUM, name), (future, future))
    call("POST", "/Library/Refresh", token)
    wait_scan(token, "escaneo")
    check("archivo cambiado + escaneo")
    for iid in ids.values():
        call("POST", f"/Items/{iid}/Refresh", token, params={"metadataRefreshMode": "FullRefresh", "imageRefreshMode": "Default", "replaceAllMetadata": "true", "replaceAllImages": "false"})
    time.sleep(20)
    check("reemplazar todos los metadatos")

    # Leave the library as the next probe expects it.
    opts["SaveLyricsWithMedia"] = False
    call("POST", "/Library/VirtualFolders/LibraryOptions", token, body={"Id": music["ItemId"], "LibraryOptions": opts})

    out = os.environ.get("GITHUB_STEP_SUMMARY")
    if out:
        with open(out, "a") as f:
            f.write(f"## Letras dentro del archivo ({MODE})\n\n```\n" + "\n".join(probe.report) + "\n```\n")


if __name__ == "__main__":
    main()
