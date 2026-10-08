#!/usr/bin/env python3
"""
Which .m4a (and .mp4) songs does Jellyfin index as songs? AAC, ALAC, AC-3 and E-AC-3 (the codec of
Dolby Atmos music), with and without cover art, fragmented (as some stores deliver Atmos), with an
upper-case extension… For each file: is it indexed, as what, and does Kalena's own song query
(includeItemTypes=Audio) return it. Run after e2e/setup-jellyfin.sh.
"""
import os
import subprocess
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from importlib import import_module

probe = import_module("probe-edit-persistence")
call, login, say, wait_scan = probe.call, probe.login, probe.say, probe.wait_scan

ALBUM = os.path.join(os.getcwd(), "e2e", "media", "music", "M4A Artist", "M4A Album")
COVER = os.path.join(ALBUM, "..", "cover-source.jpg")

EAC3 = ["-c:a", "eac3", "-ac", "6", "-b:a", "384k"]
FRAG = ["-movflags", "frag_keyframe+default_base_moof", "-frag_duration", "2000000"]
WITH_COVER = "cover"
WITH_VIDEO = "video"

# (title, file name, audio codec args, extra muxer args, picture)
FILES = [
    ("M4A AAC", "01 M4A AAC.m4a", ["-c:a", "aac"], [], None),
    ("M4A ALAC", "02 M4A ALAC.m4a", ["-c:a", "alac"], [], None),
    ("M4A AC3", "03 M4A AC3.m4a", ["-c:a", "ac3", "-ac", "6"], [], None),
    ("M4A EAC3", "04 M4A EAC3.m4a", EAC3, [], None),
    ("M4A EAC3 carátula", "05 M4A EAC3 cover.m4a", EAC3, [], WITH_COVER),
    ("M4A EAC3 fragmentado", "06 M4A EAC3 frag.m4a", EAC3, FRAG, None),
    ("M4A EAC3 fragmentado carátula", "07 M4A EAC3 frag cover.m4a", EAC3, FRAG, WITH_COVER),
    ("M4A EAC3 pista de vídeo", "08 M4A EAC3 video.m4a", EAC3, [], WITH_VIDEO),
    ("M4A EAC3 mayúsculas", "09 M4A EAC3 upper.M4A", EAC3, [], None),
    ("M4A AAC carátula", "10 M4A AAC cover.m4a", ["-c:a", "aac"], [], WITH_COVER),
    ("MP4 AAC", "11 MP4 AAC.mp4", ["-c:a", "aac"], [], None),
    ("MP4 EAC3", "12 MP4 EAC3.mp4", EAC3, [], None),
]


def make_files():
    os.makedirs(ALBUM, exist_ok=True)
    subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-f", "lavfi", "-i", "color=c=red:s=600x600:d=1", "-frames:v", "1", COVER], check=True)
    for i, (title, name, codec, mux, picture) in enumerate(FILES, 1):
        inputs = ["-f", "lavfi", "-i", f"sine=frequency={400 + i * 40}:duration=60"]
        maps = []
        if picture == WITH_COVER:
            inputs += ["-i", COVER]
            maps = ["-map", "0", "-map", "1", "-c:v", "copy", "-disposition:v", "attached_pic"]
        elif picture == WITH_VIDEO:
            # The cover stored as a normal (one-frame-per-second) video track, not as a picture.
            inputs += ["-f", "lavfi", "-i", "color=c=blue:s=600x600:r=1:d=60"]
            maps = ["-map", "0", "-map", "1", "-c:v", "mpeg4"]
        tags = ["-metadata", f"title={title}", "-metadata", "artist=M4A Artist", "-metadata", "album_artist=M4A Artist",
                "-metadata", "album=M4A Album", "-metadata", f"track={i}"]
        subprocess.run(["ffmpeg", "-loglevel", "error", "-y", *inputs, *maps, *codec, *tags, *mux, "-f", "mp4", os.path.join(ALBUM, name)], check=True)
    for _, name, _, _, _ in FILES:
        out = subprocess.run(["ffprobe", "-v", "error", "-show_entries", "stream=codec_type,codec_name:stream_disposition=attached_pic",
                              "-of", "compact=p=0:nk=1", os.path.join(ALBUM, name)], capture_output=True, text=True)
        say(f"  · {name}: {' + '.join(out.stdout.split())}")


def main():
    token, uid = login("tester", "sonora-e2e")
    s, info = call("GET", "/System/Info", token)
    say(f"Jellyfin {info.get('Version')} · ¿qué .m4a indexa como canción?")
    say("Archivos de prueba (códec | tipo | ¿carátula?):")
    make_files()
    call("POST", "/Library/Refresh", token)
    wait_scan(token, "escaneo")
    call("POST", "/Library/Refresh", token)
    wait_scan(token, "segundo escaneo")

    s, r = call("GET", "/Items", token, params={"userId": uid, "recursive": "true", "fields": "Path,MediaSources"})
    by_path = {}
    for it in (r.get("Items") or []) if s == 200 else []:
        path = it.get("Path") or ""
        if "/M4A Album/" in path:
            by_path[os.path.basename(path)] = it
    s, r = call("GET", "/Items", token, params={"userId": uid, "recursive": "true", "includeItemTypes": "Audio", "fields": "Path"})
    songs = {os.path.basename(it.get("Path") or "") for it in (r.get("Items") or [])} if s == 200 else set()

    say("")
    say("Resultado (lo que Kalena ve = lo que devuelve Jellyfin como «Audio»):")
    for title, name, _, _, _ in FILES:
        it = by_path.get(name)
        if it is None:
            say(f"  ✗ {name}: Jellyfin NO lo ha indexado")
            continue
        src = (it.get("MediaSources") or [{}])[0]
        audio = next((m for m in src.get("MediaStreams") or [] if m.get("Type") == "Audio"), {})
        mark = "✓" if name in songs else "✗"
        say(f"  {mark} {name}: {it.get('Type')} ({it.get('MediaType')}) · contenedor {src.get('Container')} · "
            f"audio {audio.get('Codec')} {audio.get('Channels')}ch · duración {round((it.get('RunTimeTicks') or 0) / 1e7)} s · "
            f"{'sale en Kalena' if name in songs else 'NO sale en Kalena'}")

    out = os.environ.get("GITHUB_STEP_SUMMARY")
    if out:
        with open(out, "a") as f:
            f.write("## .m4a en Jellyfin\n\n```\n" + "\n".join(probe.report) + "\n```\n")


if __name__ == "__main__":
    main()
