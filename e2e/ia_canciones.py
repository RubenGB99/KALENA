#!/usr/bin/env python3
"""Precisión de «Sincronizar palabras con IA» con canciones de verdad de Jellyfin.

Para cada canción pedida: lee de Jellyfin su letra guardada (la versión buena, con los tiempos por
palabra corregidos a mano), le pasa la IA exactamente como en el móvil (misma referencia numpy +
ONNX que Kalena, con la letra sin tiempos, como cuando se pega) y compara palabra por palabra.

    python3 e2e/ia_canciones.py <carpeta de modelos> <carpeta de kalena-addons> "Título; Título - Artista" <nombre> <caché> [resultados.json]
    python3 e2e/ia_canciones.py --audios "Título - Artista; …"   (solo comprueba que están)

La dirección y la clave de Jellyfin llegan por el entorno (JELLYFIN_URL, JELLYFIN_API_KEY, secretos
de GitHub) y nunca se escriben. El audio se borra al terminar; solo quedan los tiempos.

Métricas (las mismas para comparar versiones, con las mismas canciones y en la misma máquina):
- Cobertura: líneas con tiempos por palabra de la IA / líneas comparables (las que tienen tiempos
  por palabra en la referencia; sin referencia, las que tienen letra).
- Precisión: palabras cuyo comienzo queda a ≤ 150 ms del de la referencia / palabras comparadas
  (también ≤ 300 ms, mediana del error y media con signo: − = se adelanta).
- La referencia es la letra guardada en Jellyfin; mientras no se haya comprobado a mano, las cifras
  son preliminares (solo sirven para comparar versiones entre sí).
- Umbral de confianza: el de la variable UMBRAL (0.30 si no se dice), el mismo para las letras con
  y sin tiempos de línea, fijado aquí para que todas las pruebas sean comparables.
- Tiempos por fase: leer la canción, separar la voz principal (o «reutilizada» de la caché),
  modelo de alineación, segunda separación, resto (alineación y demás) y memoria máxima.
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
            "searchTerm": term, "IncludeItemTypes": "Audio", "Recursive": "true", "Limit": "200",
        }).get("Items", [])

    def matching(items: list[dict]) -> list[dict]:
        want = simple(title)
        exact = [i for i in items if simple(i.get("Name", "")) == want]
        # «My Heart Will Go On (Love Theme from Titanic)», «… - Remastered»: the same title, longer.
        longer = [i for i in items if simple(i.get("Name", "")).startswith(want + " ")]
        found = exact or longer
        if artist:
            found = [i for i in found if any(simple(artist) in simple(a) for a in i.get("Artists", []))]
        return found

    items = search(title)
    same = matching(items)
    if not same:
        # Jellyfin no siempre encuentra los títulos con apóstrofos: se busca por su palabra más larga.
        longest = max(re.findall(r"\w+", title) or [title], key=len)
        items = search(longest)
        same = matching(items)
    if not same:
        raise JellyfinError(f"no la encuentro ({by_artist(artist) if artist else 'sin artista para buscar más'})")
    return same[0]


def by_artist(artist: str) -> str:
    """Lo que hay de ese artista, para saber si la canción falta o tiene otro nombre."""
    try:
        found = request("/Artists", {"searchTerm": artist, "Limit": "5"}).get("Items", [])
        ids = [a["Id"] for a in found if simple(artist) in simple(a.get("Name", ""))]
        if not ids:
            return f"no hay nada de «{artist}»"
        songs = request("/Items", {"ArtistIds": ",".join(ids), "IncludeItemTypes": "Audio", "Recursive": "true",
                                   "Limit": "12", "SortBy": "SortName"})
        names = [i.get("Name", "?") for i in songs.get("Items", [])]
        total = songs.get("TotalRecordCount", len(names))
        return f"de «{artist}» hay {total}: " + ", ".join(f"«{n}»" for n in names) + (" …" if total > len(names) else "")
    except JellyfinError as e:
        return f"no he podido mirar el artista: {e}"


def lrclib(item: dict) -> list[dict]:
    """La letra de LRCLIB (solo para poder medir tiempos cuando Jellyfin no tiene letra), en el formato
    de Jellyfin: [{Text, Start (ticks)}]. Vacía si no hay. Solo se envían título, artista y duración."""
    params = {"track_name": item.get("Name", ""), "artist_name": ", ".join(item.get("Artists", []))}
    seconds = (item.get("RunTimeTicks") or 0) / TICKS_PER_MS / 1000
    req = urllib.request.Request("https://lrclib.net/api/search?" + urllib.parse.urlencode(params),
                                 headers={"User-Agent": "Kalena (pruebas de la IA)"})
    try:
        with urllib.request.urlopen(req, timeout=60) as r:
            results = json.load(r)
    except Exception:  # noqa: BLE001
        return []
    best = [x for x in results if x.get("syncedLyrics") and (not seconds or abs((x.get("duration") or 0) - seconds) <= 2)]
    if not best:
        return []
    out = []
    for raw in best[0]["syncedLyrics"].splitlines():
        m = re.match(r"\[(\d+):(\d+)(?:[.:](\d+))?\](.*)", raw)
        if m:
            frac = (m.group(3) or "0").ljust(3, "0")[:3]
            ms = int(m.group(1)) * 60_000 + int(m.group(2)) * 1000 + int(frac)
            out.append({"Text": m.group(4).strip(), "Start": ms * TICKS_PER_MS})
    return out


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


# Cada separación hecha: (modelo, segundos, si vino de la caché).
SEPARATIONS: list[tuple[str, float, bool]] = []


NO_SPACE_SCRIPTS = re.compile("[\u4e00-\u9fff\u3400-\u4dbf\u3040-\u309f\u30a0-\u30ff\u0e00-\u0eff\u1780-\u17ff\u1000-\u109f]")


def respace(line: dict) -> dict:
    """Como Lyrics.respace de Kalena: el lector de LRC mejorado de Jellyfin quita los espacios entre
    las palabras con tiempo («There'safire…»); si ningún corte entre palabras toca un espacio, se pone
    uno entre cada dos y se corren las posiciones. Las escrituras sin espacios (chino, tailandés…) no se tocan."""
    text = line.get("Text") or ""
    cues = sorted(line.get("Cues") or [], key=lambda c: c["Position"])
    if len(cues) < 2 or NO_SPACE_SCRIPTS.search(text):
        return line
    glued = not any(b <= 0 or b >= len(text) or text[b - 1].isspace() or text[b].isspace()
                    for b in (c["Position"] for c in cues[1:]))
    if not glued:
        return line
    out, shifted, copied, shift = "", [], 0, 0
    for i, c in enumerate(cues):
        end = c.get("EndPosition", cues[i + 1]["Position"] if i + 1 < len(cues) else len(text))
        out += text[copied:c["Position"]]
        if i > 0 and out and not out[-1].isspace():
            out += " "
            shift += 1
        out += text[c["Position"]:end]
        copied = end
        shifted.append({**c, "Position": c["Position"] + shift, "EndPosition": end + shift})
    out += text[copied:]
    return {**line, "Text": out, "Cues": shifted}


def jellyfin_lyrics(item_id: str) -> list[dict]:
    """La letra de Jellyfin (vacía si no tiene: Jellyfin responde 404)."""
    try:
        payload = request(f"/Audio/{item_id}/Lyrics")
    except JellyfinError as e:
        if "404" in str(e):
            return []
        raise
    return [respace(l) for l in payload.get("Lyrics", [])]


def lyrics_level(lyric: list[dict]) -> str:
    """Qué tiempos tiene una letra de Jellyfin (contando, no fiándose de etiquetas)."""
    if not lyric:
        return "sin letra"
    words = sum(1 for l in lyric if len(l.get("Cues") or []) >= 2)
    lines = sum(1 for l in lyric if l.get("Start") is not None)
    if words:
        return f"palabra a palabra ({words} de {len(lyric)} líneas)"
    if lines:
        return f"por líneas ({lines} de {len(lyric)} líneas)"
    return f"sin tiempos ({len(lyric)} líneas)"


def audios(songs: str) -> int:
    """Comprueba que cada canción está en Jellyfin, con su archivo, y qué letra tiene. No descarga nada."""
    if songs.strip().startswith("validar:"):
        return 0  # Solo consultas a proveedores: no hay audios que comprobar.
    print("| Canción | En Jellyfin | Duración | Archivo | Letra en Jellyfin |")
    print("|---|---|---|---|---|")
    missing = 0
    for query in [q.strip() for q in songs.split(";") if q.strip() and not q.strip().startswith("azar:")]:
        try:
            item = find_song(query)
            full = request(f"/Items/{item['Id']}/PlaybackInfo")
            source = (full.get("MediaSources") or [{}])[0]
            try:
                lyric = jellyfin_lyrics(item["Id"])
            except JellyfinError:
                lyric = []
        except JellyfinError as e:
            missing += 1
            print(f"| {query} | no: {e} | | | |")
            continue
        seconds = (item.get("RunTimeTicks") or 0) // TICKS_PER_MS // 1000
        size = (source.get("Size") or 0) / 1e6
        kind = source.get("Container") or "?"
        bitrate = (source.get("Bitrate") or 0) // 1000
        name = f"{item.get('Name')} — {', '.join(item.get('Artists', []))}"
        level = lyrics_level(lyric)
        if not lyric:
            other = lrclib(item)
            level += "; en LRCLIB: " + (lyrics_level(other) if other else "no hay letra con tiempos")
        print(f"| {name} | sí | {seconds // 60}:{seconds % 60:02d} | {kind}, {bitrate} kbps, {size:.0f} MB | {level} |")
    return 1 if missing else 0


def ms_text(ms: int) -> str:
    return f"{ms // 60000}:{ms // 1000 % 60:02d}.{ms % 1000 // 10:02d}"


def review(songs: str, per_song: int = 8) -> int:
    """Lista corta de líneas para comprobar a mano la referencia (en Kalena: Editar → Letra → Revisar,
    tocando la línea para oírla en bucle): repartidas por toda la canción, con el tiempo de la línea y
    de sus primeras palabras. No descarga audio."""
    for query in [q.strip() for q in songs.split(";") if q.strip()]:
        try:
            item = find_song(query)
            lyric = jellyfin_lyrics(item["Id"])
        except JellyfinError as e:
            print(f"\n### {query}\n\n{e}\n")
            continue
        name = f"{item.get('Name')} — {', '.join(item.get('Artists', []))}"
        timed = [i for i, l in enumerate(lyric) if len(l.get("Cues") or []) >= 2]
        print(f"\n### {name}\n")
        if not timed:
            print(f"Sin tiempos por palabra en Jellyfin ({lyrics_level(lyric)}): no hay referencia que revisar.\n")
            continue
        n = min(per_song, len(timed))
        picks = sorted({timed[round(k * (len(timed) - 1) / max(1, n - 1))] for k in range(n)})
        print("| Línea | Empieza | Texto | Primeras palabras (tiempo de comienzo) | ¿Bien? |")
        print("|---|---|---|---|---|")
        for i in picks:
            line = lyric[i]
            text = line.get("Text", "")
            cues = sorted(line.get("Cues") or [], key=lambda c: c["Position"])
            words = []
            for k, c in enumerate(cues[:4]):
                end = cues[k + 1]["Position"] if k + 1 < len(cues) else len(text)
                words.append(f"«{text[c['Position']:end].strip()}» {ms_text(c['Start'] // TICKS_PER_MS)}")
            start = line.get("Start")
            print(f"| {i + 1} | {ms_text(start // TICKS_PER_MS) if start is not None else '—'} | {text} | {' · '.join(words)} | |")
        print()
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
                SEPARATIONS.append((name, 0.0, True))
                return tuple(paths) if len(paths) > 1 else paths[0]
            t = time.time()
            res = fn(mix_wav, out_dir)
            SEPARATIONS.append((name, time.time() - t, False))
            paths = list(res) if isinstance(res, tuple) else [res]
            os.makedirs(d, exist_ok=True)
            for path in paths:
                shutil.copy(path, os.path.join(d, os.path.basename(path)))
            json.dump([os.path.basename(path) for path in paths], open(index, "w"))
            return res
        return run

    separator.karaoke = wrap("karaoke", separator.karaoke)
    separator.vocals = wrap("voces", separator.vocals)


def cpu_name() -> str:
    try:
        model = next(l.split(":", 1)[1].strip() for l in open("/proc/cpuinfo") if l.startswith("model name"))
    except (OSError, StopIteration):
        model = "?"
    return f"{model}, {os.cpu_count()} núcleos"


def main(argv: list[str]) -> int:
    if argv[:1] == ["--comprobar"]:
        return check()
    if argv[:1] == ["--audios"]:
        return audios(argv[1])
    if argv[:1] == ["--revision"]:
        return review(argv[1])
    models, addons, songs, label, cache_dir = argv[:5]
    results_path = argv[5] if len(argv) > 5 else None
    import numpy as np
    sys.path.insert(0, os.path.join(addons, "movil"))
    sys.path.insert(0, os.path.join(addons, "kalena_letras", "app"))
    from kalena_letras import lyrics as L
    from kalena_letras import timing as T
    from kalena_letras.__main__ import align_audio
    from kalena_letras.audio import to_wav
    from referencia import OnnxAligner

    from referencia import peak_mb

    # El mismo umbral para todas las pruebas, sea cual sea el del complemento descargado.
    threshold = float(os.environ.get("UMBRAL") or "0.30")
    T.MIN_LINE_CONFIDENCE = threshold
    if hasattr(T, "MIN_LINE_CONFIDENCE_SYNCED"):
        T.MIN_LINE_CONFIDENCE_SYNCED = threshold
    machine = cpu_name()

    aligner = OnnxAligner(models, "int8")
    cached(aligner.separator, cache_dir)
    results = {"etiqueta": label, "umbral": threshold, "maquina": machine, "canciones": []}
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
    timing_rows = ["", "#### Tiempos por fase", "",
                   "| Canción | Modo | Leer la canción | Separar la voz | Modelo de alineación | Segunda separación | Resto | Total | Memoria máx. |",
                   "|---|---|---|---|---|---|---|---|---|"]

    def clock(seconds: float) -> str:
        s_ = int(round(seconds))
        return f"{s_ // 60}:{s_ % 60:02d}"

    for query in [s.strip() for s in songs.split(";") if s.strip()]:
        try:
            item = find_song(query)
            lyric = jellyfin_lyrics(item["Id"])
        except JellyfinError as e:
            out.append(f"| {query} | {e} | | | | | | |")
            continue
        name = f"{item.get('Name')} — {', '.join(item.get('Artists', []))}"
        source = "Jellyfin"
        if not any((l.get("Text") or "").strip() for l in lyric):
            # Sin letra en Jellyfin: la de LRCLIB, solo para medir tiempos (no hay referencia por palabra).
            lyric = lrclib(item)
            source = "LRCLIB"
            if not lyric:
                out.append(f"| {name} | no tiene letra en Jellyfin ni en LRCLIB | | | | | | |")
                continue
            name += " (letra de LRCLIB)"
        truth = [{c["Position"]: c["Start"] // TICKS_PER_MS for c in (l.get("Cues") or [])} for l in lyric]
        truth_line = [l.get("Start") // TICKS_PER_MS if l.get("Start") is not None else None for l in lyric]
        has_words = sum(len(t) >= 2 for t in truth) > 0
        has_lines = sum(t is not None for t in truth_line) > 0
        song_result = {"cancion": name, "letra": source, "referencia": lyrics_level(lyric), "referencia_validada": False, "modos": []}
        results["canciones"].append(song_result)
        mix = os.path.join(cache_dir, f"mezcla-{item['Id']}.wav")
        audio_seconds = 0.0
        if not os.path.exists(mix):
            t = time.time()
            src = os.path.join(cache_dir, "original")
            request(f"/Items/{item['Id']}/Download", to_file=src)
            to_wav(src, mix, 44_100, 2)
            os.remove(src)
            audio_seconds = time.time() - t
        modes = [("con tiempos de línea", True)] if has_lines else []
        modes.append(("sin tiempos de línea", False))
        for mode, synced in modes:
            lines = [L.Line(l.get("Text", ""), truth_line[i] if synced else None, L.split_words(l.get("Text", "")))
                     for i, l in enumerate(lyric)]
            global_starts.clear()
            SEPARATIONS.clear()
            emissions_before = getattr(aligner.model, "seconds", 0.0)
            with tempfile.TemporaryDirectory() as work:
                t = time.time()
                report = align_audio(aligner, mix, lines, synced, work)[0]
                seconds = time.time() - t
            stage = {"leer": audio_seconds, "total": seconds + audio_seconds}
            audio_seconds = 0.0  # solo la primera vez
            karaoke = [x for x in SEPARATIONS if x[0] == "karaoke"]
            vocals = [x for x in SEPARATIONS if x[0] == "voces"]
            stage["separar"] = sum(x[1] for x in karaoke)
            stage["separar_reutilizada"] = bool(karaoke) and all(x[2] for x in karaoke)
            stage["segunda"] = sum(x[1] for x in vocals)
            stage["alineacion"] = getattr(aligner.model, "seconds", 0.0) - emissions_before
            stage["resto"] = seconds - stage["separar"] - stage["segunda"] - stage["alineacion"]
            stage["memoria_mb"] = round(peak_mb())
            sep_text = "reutilizada" if stage["separar_reutilizada"] else clock(stage["separar"])
            timing_rows.append(
                f"| {name} | {mode} | {clock(stage['leer']) if stage['leer'] else '—'} | {sep_text} | {clock(stage['alineacion'])} | "
                f"{clock(stage['segunda']) if vocals else '—'} | {clock(stage['resto'])} | {clock(stage['total'])} | {stage['memoria_mb']} MB |")
            if has_words:
                considered = [i for i, c in enumerate(truth) if len(c) >= 2]
            else:
                considered = [i for i, l in enumerate(lyric) if (l.get("Text") or "").strip()]
            diffs, per_line = [], []
            for i in considered if has_words else []:
                line, cues = lines[i], truth[i]
                got = [(w.start_ms - cues[w.start_char]) for w in line.words
                       if w.start_ms is not None and w.start_char in cues]
                if got:
                    diffs += got
                    per_line.append((i, float(np.median(got)), line.text))
            timed = sum(1 for i in considered if lines[i].timed)
            mode_result = {"modo": mode, "lineas": len(considered), "lineas_con_tiempo": timed,
                           "cobertura": timed / len(considered) if considered else None, "tiempos_s": stage}
            song_result["modos"].append(mode_result)
            if diffs:
                d = np.array(diffs)
                mode_result.update({"palabras": int(d.size), "precision_150": float(np.mean(np.abs(d) <= 150)),
                                    "precision_300": float(np.mean(np.abs(d) <= 300)),
                                    "mediana_ms": float(np.median(np.abs(d))), "media_ms": float(d.mean())})
                out.append(f"| {name} | {mode} | {timed} de {len(considered)} | {d.size} | {np.median(np.abs(d)):.0f} ms | "
                           f"{np.mean(np.abs(d) <= 150):.0%} | {np.mean(np.abs(d) <= 300):.0%} | {d.mean():+.0f} ms |")
            elif has_words:
                out.append(f"| {name} | {mode} | 0 de {len(considered)} | 0 | | | | |")
            else:
                out.append(f"| {name} | {mode} | {timed} de {len(considered)} | sin referencia por palabra | | | | |")
            reasons = {}
            for entry in report["lines"]:
                if not entry["timed"]:
                    reasons[entry.get("motivo", "?")] = reasons.get(entry.get("motivo", "?"), 0) + 1
            details.append(f"\n**{name}, {mode}** ({seconds / 60:.0f} min). Sin tiempo: "
                           + (", ".join(f"{n} por «{r}»" for r, n in reasons.items()) or "ninguna") + ".")
            confs = [e["confidence"] for e in report["lines"]]
            if confs:
                mode_result["confianza"] = {"mediana": float(np.median(confs)), "min": float(min(confs)), "max": float(max(confs))}
                details.append(f"- Confianza de las líneas: mediana {np.median(confs):.2f}, mínima {min(confs):.2f}, máxima {max(confs):.2f}.")
            if not synced and global_starts and has_lines:
                errs = [(i, global_starts[i] - truth_line[i]) for i in considered if i in global_starts and truth_line[i] is not None]
                if errs:
                    e = np.array([x for _, x in errs])
                    details.append(f"- Dónde sitúa cada línea al alinear la letra entera: error mediano {np.median(np.abs(e)) / 1000:.1f} s, "
                                   f"{np.mean(np.abs(e) <= 1000):.0%} a menos de 1 s, peor {np.max(np.abs(e)) / 1000:.1f} s.")
                    first_bad = next(((i, x) for i, x in errs if abs(x) > 3000), None)
                    if first_bad:
                        details.append(f"- Primera línea que se va más de 3 s: la {first_bad[0] + 1} ({first_bad[1] / 1000:+.1f} s).")
            if not has_words:
                continue
            # Cobertura y precisión según el umbral: la misma pasada aceptando todas las líneas
            # (la separación sale de la caché), y luego cada umbral se queda con las que lo superan.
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
                details.append("- Según el umbral (estimado con la pasada que acepta todas las líneas):")
                details.append("")
                details.append("| Umbral | Cobertura | Precisión ≤ 150 ms | ≤ 300 ms |")
                details.append("|---|---|---|---|")
                curve = []
                for cut in (0.05, 0.10, 0.15, 0.20, 0.25, 0.30):
                    sel = [r for r in rows if r[0] >= cut]
                    if not sel:
                        details.append(f"| {cut:.2f} | 0 % | | |")
                        curve.append({"umbral": cut, "cobertura": 0.0})
                        continue
                    ws = np.abs(np.concatenate([np.array(r[2]) for r in sel]))
                    cov = len(sel) / len(considered)
                    details.append(f"| {cut:.2f} | {cov:.0%} ({len(sel)} de {len(considered)}) | {np.mean(ws <= 150):.0%} | {np.mean(ws <= 300):.0%} |")
                    curve.append({"umbral": cut, "cobertura": cov, "precision_150": float(np.mean(ws <= 150)),
                                  "precision_300": float(np.mean(ws <= 300))})
                mode_result["por_umbral"] = curve
                details.append("")
            off = [(i, m, text) for i, m, text in per_line if abs(m) > 250]
            for i, m, text in off[:12]:
                words = " ".join(text.split()[:6])
                details.append(f"- línea {i + 1} «{words}…»: {'se adelanta' if m < 0 else 'se retrasa'} {abs(m) / 1000:.2f} s")
    out.insert(1, f"Umbral {threshold:.2f} · {machine} · referencias sin validar a mano (cifras preliminares).")
    out.insert(2, "")
    out += timing_rows
    if results_path:
        with open(results_path, "w", encoding="utf-8") as f:
            json.dump(results, f, ensure_ascii=False, indent=1)
    print("\n".join(out + details) + "\n")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
