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


def cached(separator, cache_dir: str):
    """La separación de voces (lo más lento) se guarda por el contenido del audio de entrada: las
    otras pasadas (con o sin tiempos de línea, la versión anterior de la IA) la reutilizan."""
    import hashlib
    import shutil

    def wrap(name, fn):
        def run(mix_wav, out_dir):
            key = hashlib.sha1(open(mix_wav, "rb").read()).hexdigest()[:20]
            d = os.path.join(cache_dir, f"{name}-{key}")
            index = os.path.join(d, "resultado.json")
            os.makedirs(out_dir, exist_ok=True)
            if os.path.exists(index):
                names = json.load(open(index))
                paths = [shutil.copy(os.path.join(d, n), os.path.join(out_dir, n)) for n in names]
                return tuple(paths) if len(paths) > 1 else paths[0]
            res = fn(mix_wav, out_dir)
            paths = list(res) if isinstance(res, tuple) else [res]
            os.makedirs(d, exist_ok=True)
            for path in paths:
                shutil.copy(path, os.path.join(d, os.path.basename(path)))
            json.dump([os.path.basename(path) for path in paths], open(index, "w"))
            return res
        return run

    separator.karaoke = wrap("karaoke", separator.karaoke)
    separator.vocals = wrap("voces", separator.vocals)


def main(argv: list[str]) -> int:
    if argv[:1] == ["--comprobar"]:
        return check()
    models, addons, songs, label, cache_dir = argv[:5]
    import numpy as np
    sys.path.insert(0, os.path.join(addons, "movil"))
    sys.path.insert(0, os.path.join(addons, "kalena_letras", "app"))
    from kalena_letras import lyrics as L
    from kalena_letras import timing as T
    from kalena_letras.__main__ import align_audio
    from kalena_letras.audio import to_wav
    from referencia import OnnxAligner

    aligner = OnnxAligner(models, "int8")
    cached(aligner.separator, cache_dir)
    # Dónde cree la IA que empieza cada línea cuando la letra no tiene tiempos.
    global_starts = {}
    original_global = T.global_line_starts

    def spy(*a, **k):
        res = original_global(*a, **k)
        global_starts.clear()
        global_starts.update(res or {})
        return res
    T.global_line_starts = spy

    out = [f"### {label}", "",
           "| Canción | Modo | Líneas con tiempo | Palabras | Mediana | ≤ 150 ms | ≤ 300 ms | Media (− = adelanta) |",
           "|---|---|---|---|---|---|---|---|"]
    details = []
    os.makedirs(cache_dir, exist_ok=True)
    for query in [s.strip() for s in songs.split(";") if s.strip()]:
        try:
            item = find_song(query)
            lyric = request(f"/Audio/{item['Id']}/Lyrics").get("Lyrics", [])
        except JellyfinError as e:
            out.append(f"| {query} | {e} | | | | | | |")
            continue
        name = f"{item.get('Name')} — {', '.join(item.get('Artists', []))}"
        truth = [{c["Position"]: c["Start"] // TICKS_PER_MS for c in (l.get("Cues") or [])} for l in lyric]
        truth_line = [l.get("Start") // TICKS_PER_MS if l.get("Start") is not None else None for l in lyric]
        if sum(len(t) >= 2 for t in truth) == 0:
            out.append(f"| {name} | su letra en Jellyfin no tiene tiempos por palabra | | | | | | |")
            continue
        mix = os.path.join(cache_dir, f"mezcla-{item['Id']}.wav")
        if not os.path.exists(mix):
            src = os.path.join(cache_dir, "original")
            request(f"/Items/{item['Id']}/Download", to_file=src)
            to_wav(src, mix, 44_100, 2)
            os.remove(src)
        for mode, synced in (("con tiempos de línea", True), ("sin tiempos de línea", False)):
            lines = [L.Line(l.get("Text", ""), truth_line[i] if synced else None, L.split_words(l.get("Text", "")))
                     for i, l in enumerate(lyric)]
            global_starts.clear()
            with tempfile.TemporaryDirectory() as work:
                t = time.time()
                report = align_audio(aligner, mix, lines, synced, work)[0]
                seconds = time.time() - t
            diffs, per_line = [], []
            considered = [i for i, c in enumerate(truth) if len(c) >= 2]
            for i in considered:
                line, cues = lines[i], truth[i]
                got = [(w.start_ms - cues[w.start_char]) for w in line.words
                       if w.start_ms is not None and w.start_char in cues]
                if got:
                    diffs += got
                    per_line.append((i, float(np.median(got)), line.text))
            timed = sum(1 for i in considered if lines[i].timed)
            if diffs:
                d = np.array(diffs)
                out.append(f"| {name} | {mode} | {timed} de {len(considered)} | {d.size} | {np.median(np.abs(d)):.0f} ms | "
                           f"{np.mean(np.abs(d) <= 150):.0%} | {np.mean(np.abs(d) <= 300):.0%} | {d.mean():+.0f} ms |")
            else:
                out.append(f"| {name} | {mode} | 0 de {len(considered)} | 0 | | | | |")
            reasons = {}
            for entry in report["lines"]:
                if not entry["timed"]:
                    reasons[entry.get("motivo", "?")] = reasons.get(entry.get("motivo", "?"), 0) + 1
            details.append(f"\n**{name}, {mode}** ({seconds / 60:.0f} min). Sin tiempo: "
                           + (", ".join(f"{n} por «{r}»" for r, n in reasons.items()) or "ninguna") + ".")
            confs = [e["confidence"] for e in report["lines"]]
            if confs:
                details.append(f"- Confianza de las líneas: mediana {np.median(confs):.2f}, mínima {min(confs):.2f}, máxima {max(confs):.2f}.")
            if not synced and global_starts:
                errs = [(i, global_starts[i] - truth_line[i]) for i in considered if i in global_starts and truth_line[i] is not None]
                if errs:
                    e = np.array([x for _, x in errs])
                    details.append(f"- Dónde sitúa cada línea al alinear la letra entera: error mediano {np.median(np.abs(e)) / 1000:.1f} s, "
                                   f"{np.mean(np.abs(e) <= 1000):.0%} a menos de 1 s, peor {np.max(np.abs(e)) / 1000:.1f} s.")
                    first_bad = next(((i, x) for i, x in errs if abs(x) > 3000), None)
                    if first_bad:
                        details.append(f"- Primera línea que se va más de 3 s: la {first_bad[0] + 1} ({first_bad[1] / 1000:+.1f} s).")
            # Diagnóstico: la misma pasada aceptando todas las líneas, para ver si las que la IA
            # rechaza estaban bien colocadas (error de cada línea según su confianza).
            conf_of = {e["index"]: e["confidence"] for e in report["lines"]}
            saved = T.MIN_LINE_CONFIDENCE, getattr(T, "MIN_LINE_CONFIDENCE_SYNCED", None)
            T.MIN_LINE_CONFIDENCE = 0.0
            if saved[1] is not None:
                T.MIN_LINE_CONFIDENCE_SYNCED = 0.0
            try:
                all_lines = [L.Line(l.get("Text", ""), truth_line[i] if synced else None, L.split_words(l.get("Text", "")))
                             for i, l in enumerate(lyric)]
                with tempfile.TemporaryDirectory() as work:
                    align_audio(aligner, mix, all_lines, synced, work)
            finally:
                T.MIN_LINE_CONFIDENCE = saved[0]
                if saved[1] is not None:
                    T.MIN_LINE_CONFIDENCE_SYNCED = saved[1]
            rows = []
            for i in considered:
                cues = truth[i]
                got = [(w.start_ms - cues[w.start_char]) for w in all_lines[i].words
                       if w.start_ms is not None and w.start_char in cues]
                if got and i in conf_of:
                    rows.append((conf_of[i], float(np.median(np.abs(got))), got))
            if rows:
                details.append("- Si aceptara todas las líneas (error de cada línea según su confianza):")
                details.append("")
                details.append("| Confianza | Líneas | Error mediano de la línea | Palabras ≤ 150 ms | Palabras ≤ 300 ms |")
                details.append("|---|---|---|---|---|")
                for lo, hi in ((0, .05), (.05, .1), (.1, .15), (.15, .2), (.2, .3), (.3, 1.01)):
                    sel = [r for r in rows if lo <= r[0] < hi]
                    if not sel:
                        continue
                    ws = np.abs(np.concatenate([np.array(r[2]) for r in sel]))
                    details.append(f"| {lo:.2f}–{min(hi, 1):.2f} | {len(sel)} | {np.median([r[1] for r in sel]):.0f} ms | "
                                   f"{np.mean(ws <= 150):.0%} | {np.mean(ws <= 300):.0%} |")
                for cut in (0.05, 0.08, 0.1, 0.15, 0.2):
                    sel = [r for r in rows if r[0] >= cut]
                    if sel:
                        ws = np.abs(np.concatenate([np.array(r[2]) for r in sel]))
                        details.append(f"- Con límite {cut:.2f}: {len(sel)} de {len(considered)} líneas, palabras ≤ 150 ms {np.mean(ws <= 150):.0%}, ≤ 300 ms {np.mean(ws <= 300):.0%}.")
                details.append("")
            off = [(i, m, text) for i, m, text in per_line if abs(m) > 250]
            for i, m, text in off[:12]:
                words = " ".join(text.split()[:6])
                details.append(f"- línea {i + 1} «{words}…»: {'se adelanta' if m < 0 else 'se retrasa'} {abs(m) / 1000:.2f} s")
    print("\n".join(out + details) + "\n")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
