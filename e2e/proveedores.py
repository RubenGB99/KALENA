#!/usr/bin/env python3
"""Investigación de proveedores de letras sincronizadas (LRCLIB y LiriQo): solo consultas.

Para cada canción pide la letra a cada proveedor y mira la respuesta real (no sus etiquetas):
coincidencia de título, artista y duración; nivel de sincronización que de verdad trae (línea,
palabra o sílaba); si los tiempos por palabra parecen estimados (repartidos según la longitud);
problemas de estructura (tiempos cero o negativos, finales antes del comienzo, fuera de la canción,
desordenados, líneas vacías); de dónde sale (procedencia que declara el proveedor) y cuánto tarda.
Si la canción tiene letra en Jellyfin, compara el texto y, si tiene tiempos por palabra, los tiempos
(cifras preliminares: la referencia no está validada a mano).

    python3 e2e/proveedores.py "Título - Artista; …"
    python3 e2e/proveedores.py "azar:45"          (cobertura con 45 canciones al azar de la biblioteca)
    python3 e2e/proveedores.py "validar:Título=Apple Music; Título=KuGou; …"
                                                  (cinco líneas por canción con sus tiempos, para escucharlas)

Solo se envían a los proveedores título, artista y duración. No se guarda ni se imprime la letra:
solo cifras (en «validar:», además, unas pocas palabras de las líneas que hay que escuchar). La
dirección y la clave de Jellyfin llegan por el entorno y nunca se escriben.
"""
from __future__ import annotations

import json
import os
import re
import statistics
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from ia_canciones import TICKS_PER_MS, JellyfinError, find_song, jellyfin_lyrics, lyrics_level, simple  # noqa: E402

LIRIQO = "https://api.liriqo-alfarrizi.my.id/v1"
LRCLIB = "https://lrclib.net/api"
AGENT = "Kalena (investigacion de proveedores de letras)"


def fetch(url: str, timeout: int = 45):
    """(estado HTTP o error, segundos, cuerpo JSON o texto o None)."""
    req = urllib.request.Request(url, headers={"User-Agent": AGENT, "Accept": "application/json"})
    t = time.time()
    try:
        with urllib.request.urlopen(req, timeout=timeout) as r:
            raw = r.read().decode("utf-8", "replace")
            status = r.status
    except urllib.error.HTTPError as e:
        return f"HTTP {e.code}", time.time() - t, None
    except Exception as e:  # noqa: BLE001
        return f"error ({type(e).__name__}: {str(e)[:80]})", time.time() - t, None
    try:
        return status, time.time() - t, json.loads(raw)
    except ValueError:
        return status, time.time() - t, raw


# ---------------------------------------------------------------- Un formato común

def lrc_lines(text: str) -> list[dict]:
    """LRC (con o sin etiquetas <mm:ss.xx> por palabra) a [{text, start, end, words:[{text,start,end}]}] en ms."""
    out = []
    tag = r"(\d+):(\d{1,2})(?:[.:](\d{1,3}))?"

    def ms(m):
        frac = (m.group(3) or "0").ljust(3, "0")[:3]
        return int(m.group(1)) * 60_000 + int(m.group(2)) * 1000 + int(frac)

    for raw in text.splitlines():
        m = re.match(r"\[" + tag + r"\](.*)", raw)
        if not m:
            continue
        body = m.group(4)
        words = []
        parts = re.split(r"<" + tag + r">", body)
        if len(parts) > 1:
            # parts: [antes, min, s, frac, texto, min, s, frac, texto…]
            for k in range(1, len(parts), 4):
                t = int(parts[k]) * 60_000 + int(parts[k + 1]) * 1000 + int((parts[k + 2] or "0").ljust(3, "0")[:3])
                words.append({"text": parts[k + 3], "start": t, "end": None})
            for a, b in zip(words, words[1:]):
                a["end"] = b["start"]
        plain = re.sub(r"<" + tag + r">", "", body).strip()
        out.append({"text": plain, "start": ms(m), "end": None, "words": [w for w in words if w["text"].strip()]})
    for a, b in zip(out, out[1:]):
        a["end"] = b["start"]
    return out


def to_ms(value, seconds: bool):
    if value is None:
        return None
    try:
        v = float(value)
    except (TypeError, ValueError):
        return None
    return int(round(v * 1000)) if seconds else int(round(v))


def liriqo_lines(track: dict, duration_s: float | None) -> tuple[list[dict], str]:
    """timed[] de LiriQo a ms. La unidad no está documentada: se deduce del tamaño de los tiempos."""
    timed = track.get("timed") or []
    starts = [float(x.get("start")) for x in timed if isinstance(x.get("start"), (int, float))]
    biggest = max(starts) if starts else 0
    if duration_s:
        seconds = biggest <= duration_s * 1.5
    else:
        seconds = biggest < 3000
    unit = "segundos" if seconds else "milisegundos"
    out = []
    for x in timed:
        words = []
        for w in x.get("words") or []:
            words.append({"text": str(w.get("text", "")), "start": to_ms(w.get("start"), seconds), "end": to_ms(w.get("end"), seconds)})
        out.append({"text": str(x.get("text", "")), "start": to_ms(x.get("start"), seconds), "end": to_ms(x.get("end"), seconds), "words": words})
    return out, unit


# ---------------------------------------------------------------- Lo que trae de verdad

def real_level(lines: list[dict]) -> str:
    """Lo que trae de verdad: sin palabras con tiempo, «línea»; con más trozos que palabras tiene la
    línea (una palabra en varias piezas), «sílaba»; si no, «palabra». Con el porcentaje de líneas."""
    timed = [l for l in lines if l["start"] is not None]
    if not timed:
        return "sin tiempos"
    with_words = [l for l in timed if len(l["words"]) >= 2]
    if not with_words:
        return "línea"
    split = [l for l in with_words if len(l["words"]) > len(l["text"].split())]
    share = len(with_words) / len(timed)
    if len(split) >= 0.2 * len(with_words):
        return f"sílaba (piezas en {len(split)} de {len(with_words)} líneas; {share:.0%} de las líneas con tiempos por pieza)"
    return f"palabra ({share:.0%} de las líneas)"


def looks_estimated(lines: list[dict]) -> str:
    """Tiempos por palabra repartidos según la longitud: cada palabra dura casi lo mismo por letra."""
    cvs = []
    for l in lines:
        ws = [w for w in l["words"] if w["start"] is not None and w["end"] is not None and w["text"].strip()]
        if len(ws) < 3:
            continue
        # Un reparto por longitud puede contar o no el espacio de después: se mira lo más parecido.
        best = None
        for extra in (0, 1):
            per_char = [(w["end"] - w["start"]) / max(1, len(w["text"].strip()) + extra) for w in ws]
            mean = statistics.mean(per_char)
            if mean > 0:
                cv = statistics.pstdev(per_char) / mean
                best = cv if best is None else min(best, cv)
        if best is not None:
            cvs.append(best)
    if not cvs:
        return "—"
    med = statistics.median(cvs)
    return f"parece estimado (variación {med:.2f})" if med < 0.08 else f"parecen reales (variación {med:.2f})"


def structure(lines: list[dict], duration_ms: int | None) -> list[str]:
    problems = []
    starts = [l["start"] for l in lines if l["start"] is not None]
    if not starts:
        return ["sin tiempos"]
    if any(s < 0 for s in starts):
        problems.append("tiempos negativos")
    zeros = sum(1 for s in starts if s == 0)
    if zeros > 1:
        problems.append(f"{zeros} líneas en 0")
    if any(b < a for a, b in zip(starts, starts[1:])):
        problems.append(f"{sum(1 for a, b in zip(starts, starts[1:]) if b < a)} líneas desordenadas")
    bad_end = sum(1 for l in lines if l["start"] is not None and l["end"] is not None and l["end"] <= l["start"])
    if bad_end:
        problems.append(f"{bad_end} líneas acaban antes de empezar")
    words = [w for l in lines for w in l["words"]]
    bad_words = sum(1 for w in words if w["start"] is None or (w["end"] is not None and w["end"] < w["start"]))
    if bad_words:
        problems.append(f"{bad_words} palabras sin tiempo o al revés")
    empty = sum(1 for l in lines if not l["text"].strip())
    if empty:
        problems.append(f"{empty} líneas vacías")
    if duration_ms:
        late = sum(1 for s in starts if s > duration_ms + 2000)
        if late:
            problems.append(f"{late} líneas pasado el final")
        problems.append(f"cubre {starts[0] / 1000:.0f}–{starts[-1] / 1000:.0f} s de {duration_ms / 1000:.0f} s")
    return problems or ["sin problemas"]


def norm_words(text: str) -> list[str]:
    return [w for w in simple(text).split() if w]


def lcs_pairs(a: list, b: list) -> list[tuple[int, int]]:
    n, m = len(a), len(b)
    dp = [[0] * (m + 1) for _ in range(n + 1)]
    for i in range(n - 1, -1, -1):
        for j in range(m - 1, -1, -1):
            dp[i][j] = dp[i + 1][j + 1] + 1 if a[i] == b[j] else max(dp[i + 1][j], dp[i][j + 1])
    pairs, i, j = [], 0, 0
    while i < n and j < m:
        if a[i] == b[j]:
            pairs.append((i, j))
            i += 1
            j += 1
        elif dp[i + 1][j] >= dp[i][j + 1]:
            i += 1
        else:
            j += 1
    return pairs


def text_match(lines: list[dict], reference: list[dict]) -> str:
    ref = [simple(l.get("Text", "")) for l in reference if (l.get("Text") or "").strip()]
    got = [simple(l["text"]) for l in lines if l["text"].strip()]
    if not ref or not got:
        return "—"
    same = len(lcs_pairs(ref, got))
    return f"{same / len(ref):.0%} de las líneas iguales"


def timing_vs_reference(lines: list[dict], reference: list[dict]) -> str:
    """Comienzo de cada palabra frente a la referencia de Jellyfin (preliminar), emparejando palabras iguales."""
    ref_words = []
    for l in reference:
        text = l.get("Text") or ""
        cues = sorted(l.get("Cues") or [], key=lambda c: c["Position"])
        if len(cues) < 2:
            continue
        for k, c in enumerate(cues):
            end = cues[k + 1]["Position"] if k + 1 < len(cues) else len(text)
            for w in norm_words(text[c["Position"]:end])[:1]:
                ref_words.append((w, c["Start"] // TICKS_PER_MS))
    got_words = []
    for l in lines:
        if len(l["words"]) >= 2:
            # Las sílabas de una palabra se juntan: cuenta el comienzo de la palabra.
            word, start = "", None
            for piece in l["words"]:
                if start is None:
                    start = piece["start"]
                word += piece["text"]
                if piece["text"].endswith(" ") or piece is l["words"][-1]:
                    for w in norm_words(word)[:1]:
                        got_words.append((w, start))
                    word, start = "", None
    if not ref_words or not got_words:
        return "—"
    pairs = lcs_pairs([w for w, _ in ref_words], [w for w, _ in got_words])
    diffs = [got_words[j][1] - ref_words[i][1] for i, j in pairs if got_words[j][1] is not None]
    if not diffs:
        return "—"
    absd = sorted(abs(d) for d in diffs)
    return (f"{len(diffs)} palabras: mediana {statistics.median(absd):.0f} ms, "
            f"{sum(d <= 150 for d in absd) / len(absd):.0%} ≤ 150 ms, {sum(d <= 300 for d in absd) / len(absd):.0%} ≤ 300 ms")


def line_timing_vs_reference(lines: list[dict], reference: list[dict]) -> str:
    ref = [(simple(l.get("Text", "")), l["Start"] // TICKS_PER_MS) for l in reference if l.get("Start") is not None and (l.get("Text") or "").strip()]
    got = [(simple(l["text"]), l["start"]) for l in lines if l["start"] is not None and l["text"].strip()]
    if not ref or not got:
        return "—"
    pairs = lcs_pairs([t for t, _ in ref], [t for t, _ in got])
    absd = sorted(abs(got[j][1] - ref[i][1]) for i, j in pairs)
    if not absd:
        return "—"
    return f"{len(absd)} líneas: mediana {statistics.median(absd):.0f} ms, {sum(d <= 300 for d in absd) / len(absd):.0%} ≤ 300 ms"


# ---------------------------------------------------------------- Proveedores

def lrclib(title: str, artist: str, duration_s: float | None) -> dict:
    params = {"track_name": title, "artist_name": artist}
    if duration_s:
        params["duration"] = str(int(round(duration_s)))
    status, secs, body = fetch(f"{LRCLIB}/get?" + urllib.parse.urlencode(params))
    total = secs
    pick, how = None, ""
    if isinstance(body, dict) and body.get("syncedLyrics"):
        pick, how = body, "coincidencia exacta"
    else:
        status2, secs2, results = fetch(f"{LRCLIB}/search?" + urllib.parse.urlencode({"track_name": title, "artist_name": artist}))
        total += secs2
        status = f"{status} / búsqueda {status2}"
        if isinstance(results, list):
            synced = [r for r in results if r.get("syncedLyrics")]
            if duration_s:
                synced = [r for r in synced if abs((r.get("duration") or 0) - duration_s) <= 2]
            if synced:
                pick, how = synced[0], f"búsqueda ({len(results)} resultados)"
    if not pick:
        # 404 en «get» y una búsqueda sin resultados válidos: no la tiene. Cualquier otro fallo es un
        # error de consulta (red, límite de peticiones…), no una ausencia.
        statuses = [x.strip() for x in str(status).replace("búsqueda", "").split("/")]
        error = any(x not in ("200", "HTTP 404") for x in statuses)
        return {"estado": status, "segundos": total, "encontrada": False, "error": error}
    return {
        "estado": status, "segundos": total, "encontrada": True, "como": how,
        "titulo": pick.get("trackName"), "artista": pick.get("artistName"), "duracion": pick.get("duration"),
        "nivel_declarado": "palabra" if "<" in (pick.get("syncedLyrics") or "") else "línea",
        "procedencia": "LRCLIB (comunidad)", "lineas": lrc_lines(pick["syncedLyrics"]), "unidad": "LRC",
    }


def liriqo(title: str, artist: str, duration_s: float | None) -> list[dict]:
    params = {"title": title, "artist": artist, "debug": "1"}
    if duration_s:
        params["duration"] = str(int(round(duration_s)))
    status, secs, body = fetch(f"{LIRIQO}/lyrics?" + urllib.parse.urlencode(params), timeout=60)
    if not isinstance(body, dict):
        return [{"estado": status, "segundos": secs, "encontrada": False, "error": True,
                 "nota": (re.sub(r"\s+", " ", body)[:120] if isinstance(body, str) else "")}]
    meta = body.get("metadata") or {}
    tracks = body.get("tracks") or []
    if not tracks:
        return [{"estado": status, "segundos": secs, "encontrada": False, "error": status != 200,
                 "nota": f"claves: {sorted(body)[:12]}"}]
    out = []
    for tr in tracks:
        lines, unit = liriqo_lines(tr, duration_s)
        out.append({
            "estado": status, "segundos": secs, "encontrada": True, "como": f"took {body.get('tookMs')} ms",
            "titulo": meta.get("title"), "artista": meta.get("artist"), "duracion": meta.get("duration"),
            "nivel_declarado": tr.get("syncLevel"),
            "procedencia": f"{tr.get('provider')}" + (f" ← {tr.get('upstreamProvider')}" if tr.get("upstreamProvider") else ""),
            "lineas": lines, "unidad": unit, "primaria": tr is tracks[0],
        })
    return out


def row(provider: str, r: dict, title: str, artist: str, duration_s: float | None, reference: list[dict]) -> str:
    if not r.get("encontrada"):
        what = "**error de consulta**" if r.get("error") else "no la tiene"
        return f"| {provider} | {what} ({r['estado']}{'; ' + r['nota'] if r.get('nota') else ''}) | | | | | | | {r['segundos']:.1f} s |"
    match = []
    match.append("título ✓" if simple(r.get("titulo") or "").startswith(simple(title)) else f"título «{r.get('titulo')}»")
    match.append("artista ✓" if simple(artist.split(",")[0]) in simple(r.get("artista") or "") else f"artista «{r.get('artista')}»")
    if duration_s and r.get("duracion"):
        d = float(r["duracion"])
        d = d / 1000 if d > 10_000 else d
        match.append(f"Δ duración {d - duration_s:+.1f} s")
    lines = r["lineas"]
    duration_ms = int(duration_s * 1000) if duration_s else None
    words = timing_vs_reference(lines, reference) if reference else "—"
    by_line = line_timing_vs_reference(lines, reference) if reference else "—"
    return (f"| {provider} | sí · {r['procedencia']} | {', '.join(match)} | {r['nivel_declarado']} → **{real_level(lines)}** | "
            f"{looks_estimated(lines)} | {'; '.join(structure(lines, duration_ms))} (unidad: {r['unidad']}) | "
            f"{text_match(lines, reference) if reference else '—'} | líneas: {by_line} · palabras: {words} | {r['segundos']:.1f} s |")


# ---------------------------------------------------------------- Cobertura con una muestra al azar

SPANISH = set("de la el que y en los las un una mi tu no me te se por con para lo como mas pero yo sin "
              "amor corazon quiero vida noche nada todo eres esta estoy cuando donde porque siempre".split())
ENGLISH = set("the and you i to a my me it in of is on that your all we be for love cant dont "
              "im just like when what this with baby know never feel".split())
SPANISH_HINTS = ("latin", "latino", "reggaeton", "regueton", "flamenco", "espanol", "urbano", "bachata", "salsa", "cumbia", "rumba")


def language(text: str) -> str:
    """Idioma probable de un texto, contando palabras frecuentes (sin acentos)."""
    tokens = simple(text).split()
    es = sum(t in SPANISH for t in tokens)
    en = sum(t in ENGLISH for t in tokens)
    if es + en < 6:
        return "desconocido"
    if es > en * 1.3:
        return "español"
    if en > es * 1.3:
        return "inglés"
    return "mezcla"


def looks_spanish(item: dict) -> bool:
    """Antes de consultar nada: título o artista con letras del español, o un género latino."""
    text = f"{item.get('Name', '')} {' '.join(item.get('Artists') or [])}"
    if any(c in text for c in "ñÑáéíóúÁÉÍÓÚ¿¡"):
        return True
    genres = " ".join(simple(g) for g in item.get("Genres") or [])
    return any(h in genres for h in SPANISH_HINTS) or language(item.get("Name", "")) == "español"


def library() -> list[dict]:
    """Todas las canciones (solo lectura): nombre, artistas, duración, géneros y si tienen letra."""
    from ia_canciones import request
    out, start = [], 0
    while True:
        page = request("/Items", {"IncludeItemTypes": "Audio", "Recursive": "true", "Fields": "Genres",
                                  "StartIndex": str(start), "Limit": "1000"})
        items = page.get("Items") or []
        out += items
        start += len(items)
        if not items or start >= (page.get("TotalRecordCount") or 0):
            return out


def sample(items: list[dict], n: int, seed: int) -> list[dict]:
    """Muestra variada: ~40 % que parecen en español; dentro de cada grupo, por turnos entre «con letra
    en Jellyfin» / «sin letra» y entre géneros, para que no salgan todas del mismo estilo."""
    import random
    rng = random.Random(seed)

    def varied(pool: list[dict], k: int) -> list[dict]:
        pool = pool[:]
        rng.shuffle(pool)
        buckets: dict = {}
        for it in pool:
            genre = simple((it.get("Genres") or ["sin genero"])[0])
            buckets.setdefault((bool(it.get("HasLyrics")), genre), []).append(it)
        keys = list(buckets)
        rng.shuffle(keys)
        keys.sort(key=lambda k: k[0])  # alterna con / sin letra al recorrer por turnos
        lyr = [k for k in keys if k[0]]
        nolyr = [k for k in keys if not k[0]]
        order = [k for pair in zip(lyr, nolyr) for k in pair] + lyr[len(nolyr):] + nolyr[len(lyr):]
        out = []
        while len(out) < k and any(buckets[key] for key in order):
            for key in order:
                if buckets[key] and len(out) < k:
                    out.append(buckets[key].pop())
        return out

    spanish = [i for i in items if looks_spanish(i)]
    others = [i for i in items if not looks_spanish(i)]
    want_es = min(len(spanish), round(n * 0.4))
    chosen = varied(spanish, want_es) + varied(others, n - want_es)
    rng.shuffle(chosen)
    return chosen


def usable(r: dict, title: str, artist: str, duration_s: float | None) -> bool:
    """Resultado aprovechable: coincide título, artista y duración (±2 s), no es un reparto estimado
    y su estructura no tiene fallos (desorden, ceros, finales antes del comienzo, fuera de la canción)."""
    if not r.get("encontrada") or "wordsync" in (r.get("procedencia") or "").lower():
        return False
    if not simple(r.get("titulo") or "").startswith(simple(title)):
        return False
    if simple(artist.split(",")[0]) not in simple(r.get("artista") or ""):
        return False
    if duration_s and r.get("duracion"):
        d = float(r["duracion"])
        d = d / 1000 if d > 10_000 else d
        if abs(d - duration_s) > 2:
            return False
    problems = structure(r["lineas"], int(duration_s * 1000) if duration_s else None)
    bad = [p for p in problems if not p.startswith(("cubre", "sin problemas")) and "vacías" not in p]
    return not bad and real_level(r["lineas"]) != "sin tiempos"


def level_name(lines: list[dict]) -> str:
    return real_level(lines).split(" ")[0]


def source_group(provenance: str) -> str:
    p = provenance.lower()
    for key, name in (("apple", "Apple Music"), ("kugou", "KuGou"), ("qq", "QQ Music"), ("netease", "NetEase"),
                      ("youtube", "YouTube Music"), ("unison", "Unison"), ("lrclib", "LRCLIB")):
        if key in p:
            return name
    return provenance or "?"


RANK = {"sílaba": 3, "palabra": 2, "línea": 1}
BACKOFF_S = 15


def coverage(n: int, seed: int) -> int:
    items = library()
    chosen = sample(items, n, seed)
    print(f"Biblioteca: {len(items)} canciones. Muestra al azar de {len(chosen)} (semilla {seed}), solo lectura en Jellyfin.")
    print("Esto mide **cobertura** (si hay letra con tiempos que encaja con la canción), no la precisión frente al audio.\n")
    results, errors, times_lrclib, times_liriqo = [], [], [], []
    for it in chosen:
        title = it.get("Name", "")
        artist = ", ".join(it.get("Artists") or []) or it.get("AlbumArtist") or ""
        duration_s = (it.get("RunTimeTicks") or 0) / TICKS_PER_MS / 1000 or None
        reference = []
        if it.get("HasLyrics"):
            try:
                reference = jellyfin_lyrics(it["Id"])
            except JellyfinError as e:
                errors.append(f"Jellyfin letra de «{title}»: {e}")
        first_artist = artist.split(",")[0]
        lr = lrclib(title, first_artist, duration_s)
        times_lrclib.append(lr["segundos"])
        if lr.get("error"):
            errors.append(f"LRCLIB «{title}»: {lr['estado']}")
        # Sin reintentos: tras un 429 (demasiadas peticiones) se espera más antes de la siguiente.
        time.sleep(BACKOFF_S if "429" in str(lr.get("estado")) else 1)
        li = liriqo(title, first_artist, duration_s)
        times_liriqo.append(li[0]["segundos"])
        if li[0].get("error"):
            errors.append(f"LiriQo «{title}»: {li[0]['estado']}")
        time.sleep(BACKOFF_S if "429" in str(li[0].get("estado")) else 1)
        best = None
        for r in li:
            if usable(r, title, artist, duration_s):
                key = (RANK.get(level_name(r["lineas"]), 0), source_group(r["procedencia"]) == "Apple Music")
                if best is None or key > best[0]:
                    best = (key, r)
        text = " ".join(l.get("Text") or "" for l in reference)
        if not text and best:
            text = " ".join(l["text"] for l in best[1]["lineas"])
        if not text and lr.get("encontrada"):
            text = " ".join(l["text"] for l in lr["lineas"])
        results.append({
            "titulo": title, "artista": artist, "genero": (it.get("Genres") or ["—"])[0],
            "idioma": language(text), "letra_jellyfin": lyrics_level(reference) if reference else "sin letra",
            "con_letra": bool(reference),
            "lrclib_error": bool(lr.get("error")), "lrclib_valida": usable(lr, title, artist, duration_s),
            "lrclib_nivel": level_name(lr["lineas"]) if lr.get("encontrada") else "—",
            "liriqo_error": bool(li[0].get("error")),
            "liriqo_valida": best is not None,
            "liriqo_nivel": level_name(best[1]["lineas"]) if best else "—",
            "liriqo_fuente": source_group(best[1]["procedencia"]) if best else "—",
            "s_lrclib": lr["segundos"], "s_liriqo": li[0]["segundos"],
        })

    def pct(rows, cond):
        return f"{sum(1 for r in rows if cond(r))}/{len(rows)} ({sum(1 for r in rows if cond(r)) / len(rows):.0%})" if rows else "—"

    groups = [("Todas", results)]
    for lang in ("español", "inglés", "mezcla", "desconocido"):
        g = [r for r in results if r["idioma"] == lang]
        if g:
            groups.append((f"Idioma: {lang}", g))
    groups.append(("Con letra en Jellyfin", [r for r in results if r["con_letra"]]))
    groups.append(("Sin letra en Jellyfin", [r for r in results if not r["con_letra"]]))
    print("| Grupo | Canciones | LRCLIB válida | LRCLIB por palabra | LiriQo válida | LiriQo sílaba | LiriQo palabra o más | LiriQo de Apple Music | Errores de consulta |")
    print("|---|---|---|---|---|---|---|---|---|")
    for name, g in groups:
        if not g:
            continue
        print(f"| {name} | {len(g)} | {pct(g, lambda r: r['lrclib_valida'])} | {pct(g, lambda r: r['lrclib_valida'] and r['lrclib_nivel'] != 'línea')} | "
              f"{pct(g, lambda r: r['liriqo_valida'])} | {pct(g, lambda r: r['liriqo_nivel'] == 'sílaba')} | "
              f"{pct(g, lambda r: r['liriqo_nivel'] in ('sílaba', 'palabra'))} | {pct(g, lambda r: r['liriqo_fuente'] == 'Apple Music')} | "
              f"{sum(1 for r in g if r['lrclib_error'] or r['liriqo_error'])} |")
    print()
    sources: dict = {}
    for r in results:
        sources[r["liriqo_fuente"]] = sources.get(r["liriqo_fuente"], 0) + 1
    print("Mejor resultado válido de LiriQo por fuente: " + ", ".join(f"{k} {v}" for k, v in sorted(sources.items(), key=lambda x: -x[1])))
    for name, ts in (("LRCLIB", times_lrclib), ("LiriQo", times_liriqo)):
        ts = sorted(ts)
        if ts:
            print(f"Respuesta de {name}: mediana {statistics.median(ts):.1f} s, 90 % ≤ {ts[int(0.9 * (len(ts) - 1))]:.1f} s, máx. {ts[-1]:.1f} s.")
    print(f"Errores de consulta ({len(errors)}): " + ("; ".join(errors) if errors else "ninguno"))
    print()
    print("| Canción | Género | Idioma (estimado) | Letra en Jellyfin | LRCLIB | LiriQo (mejor válida) | Respuesta LRCLIB / LiriQo |")
    print("|---|---|---|---|---|---|---|")
    for r in results:
        lr_text = "error" if r["lrclib_error"] else (r["lrclib_nivel"] if r["lrclib_valida"] else ("no válida" if r["lrclib_nivel"] != "—" else "no"))
        li_text = "error" if r["liriqo_error"] else (f"{r['liriqo_nivel']} ← {r['liriqo_fuente']}" if r["liriqo_valida"] else "no")
        print(f"| {r['titulo']} — {r['artista']} | {r['genero']} | {r['idioma']} | {r['letra_jellyfin']} | {lr_text} | {li_text} | {r['s_lrclib']:.1f} / {r['s_liriqo']:.1f} s |")
    return 0


# ---------------------------------------------------------------- Validación a mano de las fuentes

VALIDATED_SOURCES = ("Apple Music", "KuGou", "QQ Music")
EXCERPT_WORDS = 4


def ms_text(ms: int) -> str:
    return f"{ms // 60000}:{ms // 1000 % 60:02d}.{ms % 1000 // 10:02d}"


def excerpt(text: str) -> str:
    """Unas pocas palabras para reconocer la línea; nunca la letra entera."""
    words = text.split()
    return "«" + " ".join(words[:EXCERPT_WORDS]) + (" …»" if len(words) > EXCERPT_WORDS else "»")


def word_groups(line: dict) -> list[list[dict]]:
    """Las piezas con tiempo agrupadas por palabra de la línea. Cada pieza se busca en el texto de la
    línea, en orden, y pertenece a la palabra donde cae: sirve igual si los espacios van al final de
    la pieza, al principio o en ninguna (las sílabas de una palabra son varias piezas)."""
    text = line["text"]
    groups: dict[int, list[dict]] = {}
    pos = 0
    for piece in line["words"]:
        bit = piece["text"].strip()
        if piece["start"] is None or not bit:
            continue
        at = text.find(bit, pos)
        if at < 0:
            return []  # el texto de las piezas no es el de la línea: no se adivina
        groups.setdefault(len(text[:at].split()) - (0 if at == 0 or text[at - 1].isspace() else 1), []).append(piece)
        pos = at + len(bit)
    return [groups[k] for k in sorted(groups)]


def to_listen(line: dict) -> str:
    """Qué escuchar dentro de la línea: dos palabras (la segunda y la última) o, si la fuente trae
    sílabas, dos sílabas de una palabra partida en varias piezas."""
    groups = word_groups(line)
    split = [g for g in groups if len(g) >= 2]
    if split:
        g = split[0]
        word = "".join(p["text"].strip() for p in g)
        return (f"sílabas de «{word}»: «{g[0]['text'].strip()}» {ms_text(g[0]['start'])} · "
                f"«{g[1]['text'].strip()}» {ms_text(g[1]['start'])} (en Jellyfin se guardaría solo {ms_text(g[0]['start'])}, la palabra)")
    picks = [groups[1], groups[-1]] if len(groups) >= 3 else groups[1:2] or groups[:1]
    return " · ".join(f"«{''.join(p['text'].strip() for p in g)}» {ms_text(g[0]['start'])}" for g in picks) or "sin palabras con tiempo"


def matched_starts(lines: list[dict], other: list[dict]) -> dict[int, int]:
    """Índice de línea → comienzo de la misma línea (mismo texto, en orden) en otra fuente."""
    a = [simple(l["text"]) for l in lines]
    b = [simple(l["text"]) for l in other]
    return {i: other[j]["start"] for i, j in lcs_pairs(a, b) if a[i] and other[j]["start"] is not None}


def pick_lines(lines: list[dict], others: dict[str, dict[int, int]]) -> list[tuple[int, str]]:
    """Cinco líneas que dicen algo: la primera cantada (¿va toda desplazada?), una del medio, la
    primera tras la pausa más larga, la que más difiere de las otras fuentes y la última."""
    timed = [i for i, l in enumerate(lines) if l["start"] is not None and l["text"].strip()]
    if not timed:
        return []
    chosen: list[tuple[int, str]] = []

    def add(i: int | None, why: str):
        if i is not None and i not in [c[0] for c in chosen]:
            chosen.append((i, why))

    add(timed[0], "primera cantada")
    add(timed[len(timed) // 2], "mitad de la canción")
    gaps = [(lines[b]["start"] - lines[a]["start"], b) for a, b in zip(timed, timed[1:])]
    if gaps:
        gap, after = max(gaps)
        add(after, f"tras la pausa más larga ({gap / 1000:.0f} s)")
    worst = None
    for i in timed:
        diffs = [abs(lines[i]["start"] - starts[i]) for starts in others.values() if i in starts]
        if diffs and (worst is None or max(diffs) > worst[0]):
            worst = (max(diffs), i)
    if worst and worst[0] >= 100:
        add(worst[1], f"más diferencia con otra fuente ({worst[0]} ms)")
    add(timed[-1], "última")
    for i in (timed[len(timed) // 4], timed[3 * len(timed) // 4]):
        if len(chosen) < 5:
            add(i, "otra línea")
    return sorted(chosen)


def validation(queries: list[str]) -> int:
    """Para cada «Título=Fuente» (Apple Music, KuGou o QQ Music; sin «=» todas las que haya), cinco
    líneas con sus tiempos para escucharlas, junto al comienzo de la misma línea en las demás fuentes."""
    print("Líneas para comprobar escuchando. En cada una: ¿la línea y las palabras (o sílabas) empiezan "
          "cuando suena la voz? Anota «bien», «se adelanta», «se retrasa» o «no es esa frase».")
    print("Tiempos en minutos:segundos.centésimas. Solo se muestran unas palabras de cada línea.\n")
    errors = []
    for query in queries:
        song, _, wanted = (p.strip() for p in query.partition("="))
        title, _, artist = (p.strip() for p in song.partition(" - "))
        duration_s, reference, jellyfin = None, [], "no está en Jellyfin"
        try:
            item = find_song(song)
            title, artist = item.get("Name", title), ", ".join(item.get("Artists", [])) or artist
            duration_s = (item.get("RunTimeTicks") or 0) / TICKS_PER_MS / 1000 or None
            reference = jellyfin_lyrics(item["Id"])
            jellyfin = f"en Jellyfin: {lyrics_level(reference) if reference else 'sin letra'}"
        except JellyfinError as e:
            errors.append(f"Jellyfin «{song}»: {e}")
        print(f"### {title} — {artist}")
        print(f"{f'{duration_s // 60:.0f}:{duration_s % 60:02.0f}' if duration_s else 'duración desconocida'} · {jellyfin}\n")
        first_artist = artist.split(",")[0]
        lr = lrclib(title, first_artist, duration_s)
        if lr.get("error"):
            errors.append(f"LRCLIB «{title}»: {lr['estado']}")
        time.sleep(BACKOFF_S if "429" in str(lr.get("estado")) else 1)
        li = liriqo(title, first_artist, duration_s)
        if li[0].get("error"):
            errors.append(f"LiriQo «{title}»: {li[0]['estado']}")
        time.sleep(BACKOFF_S if "429" in str(li[0].get("estado")) else 1)

        if li[0].get("error"):
            print(f"**Error de consulta en LiriQo ({li[0]['estado']}): no significa que no tenga letra.** Sin reintentos.\n")
            continue
        candidates = []
        for r in li:
            if not usable(r, title, artist, duration_s):
                continue
            group = source_group(r["procedencia"])
            if group in VALIDATED_SOURCES and level_name(r["lineas"]) in ("palabra", "sílaba"):
                candidates.append((group, r))
        shown = [c for c in candidates if not wanted or c[0].lower() == wanted.lower()]
        if wanted and not shown:
            have = ", ".join(sorted({g for g, _ in candidates})) or "ninguna"
            print(f"LiriQo no ha devuelto ahora una versión válida de {wanted} (sí: {have}).\n")
            shown = candidates[:1]
        if not shown:
            print("Sin versiones por palabra o sílaba de Apple Music, KuGou o QQ Music.\n")
            continue
        seen = set()
        for group, r in shown:
            if group in seen:
                continue
            seen.add(group)
            lines = r["lineas"]
            others: dict[str, dict[int, int]] = {}
            for other_group, other in candidates:
                if other is not r and other_group not in others and other_group != group:
                    others[other_group] = matched_starts(lines, other["lineas"])
            if lr.get("encontrada") and usable(lr, title, artist, duration_s):
                others["LRCLIB"] = matched_starts(lines, lr["lineas"])
            ref_lines = [{"text": l.get("Text") or "", "start": l["Start"] // TICKS_PER_MS if l.get("Start") is not None else None}
                         for l in reference]
            if any(l["start"] is not None for l in ref_lines):
                others["Jellyfin"] = matched_starts(lines, ref_lines)
            print(f"**Fuente: {group}** (vía LiriQo · nivel real: {real_level(lines)} · {looks_estimated(lines)})\n")
            print("| Línea | Por qué esta | Empieza | Fragmento | Qué escuchar dentro | La misma línea en otras fuentes |")
            print("|---|---|---|---|---|---|")
            for i, why in pick_lines(lines, others):
                l = lines[i]
                comparison = " · ".join(
                    f"{name} {ms_text(starts[i])} ({starts[i] - l['start']:+d} ms)" for name, starts in others.items() if i in starts
                ) or "—"
                print(f"| {i + 1} | {why} | **{ms_text(l['start'])}** | {excerpt(l['text'])} | {to_listen(l)} | {comparison} |")
            print()
    print(f"Errores de consulta ({len(errors)}): " + ("; ".join(errors) if errors else "ninguno"))
    return 0


def main(argv: list[str]) -> int:
    # «azar:45» (o «azar:45:semilla»): cobertura con una muestra al azar de la biblioteca.
    if argv[0].strip().startswith("azar:"):
        parts = argv[0].strip().split(":")
        n = int(parts[1]) if len(parts) > 1 and parts[1] else 45
        seed = int(parts[2]) if len(parts) > 2 and parts[2] else int(time.time()) % 100_000
        return coverage(n, seed)
    # «validar:Título=Fuente; Título=Fuente; …»: líneas con sus tiempos para comprobarlas escuchando.
    if argv[0].strip().startswith("validar:"):
        return validation([q.strip() for q in argv[0].strip()[len("validar:"):].split(";") if q.strip()])
    songs = [q.strip() for q in argv[0].split(";") if q.strip()]
    print("Cifras preliminares: las referencias de Jellyfin no están validadas a mano.\n")
    status, secs, body = fetch(f"{LIRIQO}/health?upstream=1", timeout=60)
    summary = ""
    if isinstance(body, dict):
        summary = " · " + json.dumps({k: v for k, v in body.items() if not isinstance(v, (list, dict)) or k in ("upstream", "providers")}, ensure_ascii=False)[:500]
    print(f"LiriQo /health?upstream=1: {status} en {secs:.1f} s{summary}")
    print()
    print("| Proveedor | Encontrada · procedencia | Coincide | Nivel declarado → real | ¿Tiempos estimados? | Estructura | Texto frente a Jellyfin | Tiempos frente a la referencia (prelim.) | Respuesta |")
    print("|---|---|---|---|---|---|---|---|---|")
    for query in songs:
        title, _, artist = (p.strip() for p in query.partition(" - "))
        duration_s, reference, where = None, [], "no está en Jellyfin"
        try:
            item = find_song(query)
            title, artist = item.get("Name", title), ", ".join(item.get("Artists", [])) or artist
            duration_s = (item.get("RunTimeTicks") or 0) / TICKS_PER_MS / 1000 or None
            reference = jellyfin_lyrics(item["Id"])
            where = f"Jellyfin: {lyrics_level(reference)}"
        except JellyfinError:
            pass
        print(f"| **{title} — {artist}** | {where} | {f'{duration_s:.0f} s' if duration_s else 'duración desconocida'} | | | | | | |")
        print(row("LRCLIB", lrclib(title, artist.split(',')[0], duration_s), title, artist, duration_s, reference))
        time.sleep(1)
        for i, r in enumerate(liriqo(title, artist.split(',')[0], duration_s)):
            print(row("LiriQo" + (" (principal)" if r.get("primaria") else ""), r, title, artist, duration_s, reference))
        time.sleep(1)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
