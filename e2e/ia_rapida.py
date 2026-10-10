#!/usr/bin/env python3
"""Mide la IA rápida de Kalena (2.15) con canciones de Jellyfin: el mismo código Kotlin del móvil
(e2e/ia-kotlin), por líneas y repasando solo las palabras en que dos fuentes no coinciden.

    python3 e2e/ia_rapida.py "Título - Artista" <carpeta de trabajo> [anterior]

Prepara la canción (letra de Jellyfin como referencia y audio en float32) y llama al medidor. La
dirección y la clave de Jellyfin llegan por el entorno (JELLYFIN_URL, JELLYFIN_API_KEY) y nunca se
escriben. El audio se borra al terminar; en el informe solo hay cifras.
"""
from __future__ import annotations

import json
import os
import subprocess
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from ia_canciones import TICKS_PER_MS, JellyfinError, find_song, jellyfin_lyrics, request  # noqa: E402


def main(argv: list[str]) -> int:
    query, work = argv[0], argv[1]
    previous = len(argv) > 2 and argv[2] == "anterior"
    os.makedirs(work, exist_ok=True)
    try:
        item = find_song(query)
        lyric = jellyfin_lyrics(item["Id"])
    except JellyfinError as e:
        print(f"### {query}\n\n{e}\n")
        return 0
    if not any((l.get("Text") or "").strip() for l in lyric):
        print(f"### {query}\n\nSin letra en Jellyfin: no hay referencia.\n")
        return 0
    name = f"{item.get('Name')} — {', '.join(item.get('Artists', []))}"
    src = os.path.join(work, "original")
    mix = os.path.join(work, "mezcla.f32")
    entrada = os.path.join(work, "entrada.json")
    try:
        request(f"/Items/{item['Id']}/Download", to_file=src)
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", src, "-f", "f32le", "-ac", "2", "-ar", "44100", mix], check=True)
        os.remove(src)
        lines = [{
            "texto": l.get("Text") or "",
            "inicio": l["Start"] // TICKS_PER_MS if l.get("Start") is not None else None,
            "palabras": [{"pos": c["Position"], "inicio": c["Start"] // TICKS_PER_MS} for c in (l.get("Cues") or [])],
        } for l in lyric]
        with open(entrada, "w", encoding="utf-8") as f:
            json.dump({
                "nombre": name,
                "titulo": item.get("Name") or "",
                "artista": (item.get("Artists") or [item.get("AlbumArtist") or ""])[0],
                "duracion_ms": (item.get("RunTimeTicks") or 0) // TICKS_PER_MS,
                "mezcla": os.path.abspath(mix),
                "letra": lines,
            }, f, ensure_ascii=False)
        here = os.path.dirname(os.path.abspath(__file__))
        args = [os.path.abspath(entrada), os.path.abspath(work)] + (["anterior"] if previous else [])
        gradle = os.path.join(here, "..", "gradlew")
        run = subprocess.run([gradle, "-q", "-p", os.path.join(here, "ia-kotlin"), "run", "--args=" + " ".join(args)],
                             capture_output=True, text=True)
        print(run.stdout)
        if run.returncode != 0:
            # Solo el final del error (sin datos de la canción).
            print("El medidor ha fallado:\n```\n" + "\n".join(run.stderr.splitlines()[-25:]) + "\n```")
            return 1
        return 0
    finally:
        for f in (src, mix, entrada):
            if os.path.exists(f):
                os.remove(f)


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
