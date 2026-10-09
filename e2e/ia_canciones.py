#!/usr/bin/env python3
"""Precisión de «Sincronizar palabras con IA» con canciones de verdad de Jellyfin.

Para cada canción pedida: lee de Jellyfin su letra guardada (la versión buena, con los tiempos por
palabra corregidos a mano), le pasa la IA exactamente como en el móvil (misma referencia numpy +
ONNX que Kalena, con la letra sin tiempos, como cuando se pega) y compara palabra por palabra.

    python3 e2e/ia_canciones.py <carpeta de modelos> <carpeta de kalena-addons> "Título; Título - Artista"

La dirección y la clave de Jellyfin llegan por el entorno (JELLYFIN_URL, JELLYFIN_API_KEY, secretos
de GitHub) y nunca se escriben. El audio se borra al terminar; solo quedan los tiempos.
"""
from __future__ import annotations

import json
import os
import re
import sys
import tempfile
import time
import unicodedata
import urllib.error
import urllib.parse
import urllib.request


TICKS_PER_MS = 10_000


class JellyfinError(Exception):
    pass


def request(path: str, params: dict | None = None, to_file: str | None = None):
    base = os.environ["JELLYFIN_URL"].rstrip("/")
    url = base + path + ("?" + urllib.parse.urlencode(params) if params else "")
    req = urllib.request.Request(url, headers={
        "Authorization": f'MediaBrowser Client="Kalena pruebas", Token="{os.environ["JELLYFIN_API_KEY"]}"',
    })
    try:
        with urllib.request.urlopen(req, timeout=120) as r:
            if to_file is None:
                return json.load(r)
            with open(to_file, "wb") as f:
                while chunk := r.read(1 << 16):
                    f.write(chunk)
            return None
    except urllib.error.HTTPError as e:
        # Sin la dirección ni la clave en el mensaje.
        raise JellyfinError(f"Jellyfin respondió {e.code}") from None
    except Exception as e:  # noqa: BLE001
        raise JellyfinError(f"No se ha podido conectar con Jellyfin ({type(e).__name__})") from None


def simple(text: str) -> str:
    """Para comparar títulos: sin acentos, mayúsculas ni apóstrofos (« Ain’t » = « aint »)."""
    t = unicodedata.normalize("NFKD", text).encode("ascii", "ignore").decode()
    t = "".join(c for c in t.lower() if c.isalnum() or c.isspace())
    return " ".join(t.split())


def find_song(query: str) -> dict:
    title, _, artist = (p.strip() for p in query.partition(" - "))
    def search(term: str) -> list[dict]:
        return request("/Items", {
            "searchTerm": term, "IncludeItemTypes": "Audio", "Recursive": "true", "Limit": "100",
        }).get("Items", [])

    items = search(title)
    same = [i for i in items if simple(i.get("Name", "")) == simple(title)]
    if not same:
        # Jellyfin no siempre encuentra los títulos con apóstrofos: se busca por su palabra más larga.
        longest = max(re.findall(r"\w+", title) or [title], key=len)
        items = search(longest)
        same = [i for i in items if simple(i.get("Name", "")) == simple(title)]
    if artist:
        same = [i for i in same if any(simple(artist) in simple(a) for a in i.get("Artists", []))]
    if not same:
        found = ", ".join(f"«{i.get('Name')}»" for i in items[:8]) or "nada"
        raise JellyfinError(f"no la encuentro (parecidas: {found})")
    return same[0]


def check() -> int:
    """Solo la conexión: versión del servidor y número de canciones (sin escribir la dirección)."""
    try:
        info = request("/System/Info")
        songs = request("/Items", {"IncludeItemTypes": "Audio", "Recursive": "true", "Limit": "0"})
    except JellyfinError as e:
        print(f"Jellyfin: {e}")
        return 1
    print(f"Jellyfin {info.get('Version')} conectado: {songs.get('TotalRecordCount')} canciones.")
    return 0


def main(argv: list[str]) -> int:
    if argv[:1] == ["--comprobar"]:
        return check()
    models, addons, songs = argv[:3]
    import numpy as np
    sys.path.insert(0, os.path.join(addons, "movil"))
    sys.path.insert(0, os.path.join(addons, "kalena_letras", "app"))
    from kalena_letras import lyrics as L
    from kalena_letras.__main__ import align_audio
    from kalena_letras.audio import to_wav
    from referencia import OnnxAligner

    aligner = OnnxAligner(models, "int8")
    every = []
    out = ["| Canción | Palabras comparadas | Mediana | ≤ 150 ms | ≤ 300 ms | Media (− = adelanta) | Líneas sin tiempos |",
           "|---|---|---|---|---|---|---|"]
    details = []
    for query in [s.strip() for s in songs.split(";") if s.strip()]:
        try:
            item = find_song(query)
            lyric = request(f"/Audio/{item['Id']}/Lyrics").get("Lyrics", [])
        except JellyfinError as e:
            out.append(f"| {query} | {e} | | | | | |")
            continue
        name = f"{item.get('Name')} — {', '.join(item.get('Artists', []))}"
        truth = [{c["Position"]: c["Start"] // TICKS_PER_MS for c in (l.get("Cues") or [])} for l in lyric]
        if sum(len(t) >= 2 for t in truth) == 0:
            out.append(f"| {name} | su letra en Jellyfin no tiene tiempos por palabra | | | | | |")
            continue
        lines = [L.Line(l.get("Text", ""), None, L.split_words(l.get("Text", ""))) for l in lyric]
        with tempfile.TemporaryDirectory() as work:
            src = os.path.join(work, "original")
            request(f"/Items/{item['Id']}/Download", to_file=src)
            mix = os.path.join(work, "mezcla.wav")
            to_wav(src, mix, 44_100, 2)
            os.remove(src)
            t = time.time()
            align_audio(aligner, mix, lines, False, work)
            seconds = time.time() - t
        diffs, untimed, per_line = [], 0, []
        for i, (line, cues) in enumerate(zip(lines, truth)):
            if len(cues) < 2:
                continue
            got = [(w.start_ms - cues[w.start_char]) for w in line.words
                   if w.start_ms is not None and w.start_char in cues]
            if not line.timed:
                untimed += 1
            if got:
                diffs += got
                per_line.append((i, float(np.median(got)), line.text))
        if not diffs:
            out.append(f"| {name} | la IA no ha colocado ninguna palabra comparable | | | | | {untimed} |")
            continue
        d = np.array(diffs)
        every += diffs
        out.append(f"| {name} | {d.size} | {np.median(np.abs(d)):.0f} ms | {np.mean(np.abs(d) <= 150):.0%} | "
                   f"{np.mean(np.abs(d) <= 300):.0%} | {d.mean():+.0f} ms | {untimed} |")
        off = [(i, m, text) for i, m, text in per_line if abs(m) > 250]
        details.append(f"\n**{name}** ({seconds / 60:.0f} min): " + (
            "todas las líneas a menos de 250 ms." if not off else "líneas desviadas (mediana de sus palabras):"))
        for i, m, text in off:
            words = " ".join(text.split()[:6])
            details.append(f"- línea {i + 1} «{words}…»: {'se adelanta' if m < 0 else 'se retrasa'} {abs(m) / 1000:.2f} s")
    if every:
        d = np.array(every)
        out.append(f"| **Todas** | {d.size} | {np.median(np.abs(d)):.0f} ms | {np.mean(np.abs(d) <= 150):.0%} | "
                   f"{np.mean(np.abs(d) <= 300):.0%} | {d.mean():+.0f} ms | |")
    print("\n".join(out + details))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
