#!/usr/bin/env python3
"""
Fotos de los artistas en el Jellyfin de Rubén (solo lectura), para ajustar la cabecera de la
página de artista en móvil y tablet (13-oct: corte visible, cabezas grandes y cortadas en tablet).

Solo cifras: cuántos artistas tienen cada tipo de imagen, sus proporciones y dónde caen las caras
(posición y tamaño relativos, medidos aquí con OpenCV). Las fotos se leen en memoria y no se guardan
ni se suben a ningún sitio; no se escriben nombres.
"""
import collections
import json
import random
import os
import sys
import urllib.parse
import urllib.request

URL = os.environ["JELLYFIN_URL"].rstrip("/")
SAMPLE = 200
KEY = os.environ["JELLYFIN_API_KEY"]


def request(path, **params):
    q = ("?" + urllib.parse.urlencode(params)) if params else ""
    return urllib.request.Request(URL + path + q, headers={
        "Authorization": f'MediaBrowser Client="Kalena-diag", Device="ci", DeviceId="kalena-diag", Version="1", Token="{KEY}"',
    })


def get(path, **params):
    with urllib.request.urlopen(request(path, **params), timeout=120) as r:
        return json.loads(r.read().decode("utf-8"))


def faces(path, **params):
    """Caras de la imagen: lista de (centro x, centro y, alto), relativos a la imagen (0-1)."""
    import cv2
    import numpy as np
    try:
        with urllib.request.urlopen(request(path, **params), timeout=120) as r:
            data = np.frombuffer(r.read(), np.uint8)
    except Exception:
        return None
    img = cv2.imdecode(data, cv2.IMREAD_GRAYSCALE)
    if img is None:
        return None
    h, w = img.shape
    found = CASCADE.detectMultiScale(img, scaleFactor=1.1, minNeighbors=6, minSize=(int(min(w, h) * 0.06),) * 2)
    return [((x + fw / 2) / w, (y + fh / 2) / h, fh / h) for x, y, fw, fh in found]


def spread(values):
    if not values:
        return "sin datos"
    v = sorted(values)
    q = lambda f: v[min(len(v) - 1, int(f * len(v)))]
    return f"n={len(v)} p10={q(0.1):.2f} p25={q(0.25):.2f} mediana={q(0.5):.2f} p75={q(0.75):.2f} p90={q(0.9):.2f}"


def bucket(w, h):
    if not w or not h:
        return "sin tamaño"
    r = w / h
    for limit, label in ((0.7, "<0.7 (alta)"), (0.95, "0.7-0.95"), (1.05, "1:1"), (1.4, "1.05-1.4"),
                         (1.7, "1.4-1.7"), (1.85, "16:9 aprox"), (2.2, "1.85-2.2"), (3.0, "2.2-3"), (99, ">3 (franja)")):
        if r < limit:
            return label
    return ">3 (franja)"


def main():
    import cv2
    global CASCADE
    CASCADE = cv2.CascadeClassifier(cv2.data.haarcascades + "haarcascade_frontalface_default.xml")
    face = {t: {"x": [], "y": [], "top": [], "bottom": [], "h": []} for t in ("Primary", "Backdrop")}
    none = collections.Counter()
    artists = get("/Artists/AlbumArtists", Recursive="true", Limit="5000", Fields="", EnableImages="true",
                  ImageTypeLimit="1", EnableImageTypes="Primary,Backdrop,Logo").get("Items", [])
    print(f"Artistas de álbum: {len(artists)}")
    # Una muestra al azar basta para las proporciones (la primera vez, todos tardaron más de 10 min).
    random.seed(13)
    artists = random.sample(artists, min(SAMPLE, len(artists)))
    print(f"Muestra: {len(artists)}")
    have = collections.Counter()
    shapes = {t: collections.Counter() for t in ("Primary", "Backdrop", "Logo")}
    sizes = {t: [] for t in shapes}
    for a in artists:
        tags = a.get("ImageTags") or {}
        kinds = [t for t in ("Primary", "Logo") if t in tags] + (["Backdrop"] if a.get("BackdropImageTags") else [])
        for k in kinds:
            have[k] += 1
        if not kinds:
            continue
        try:
            infos = get(f"/Items/{a['Id']}/Images")
        except Exception:
            continue
        seen = set()
        for info in infos:
            t = info.get("ImageType")
            if t in shapes and t not in seen:
                seen.add(t)
                w, h = info.get("Width"), info.get("Height")
                shapes[t][bucket(w, h)] += 1
                if w and h:
                    sizes[t].append((w, h))
        for t, url in (("Primary", f"/Items/{a['Id']}/Images/Primary"), ("Backdrop", f"/Items/{a['Id']}/Images/Backdrop/0")):
            if t not in kinds:
                continue
            found = faces(url, maxWidth="400")
            if found is None:
                continue
            if not found:
                none[t] += 1
                continue
            # La cara más grande: la del artista.
            x, y, fh = max(found, key=lambda f: f[2])
            face[t]["x"].append(x)
            face[t]["y"].append(y)
            face[t]["top"].append(y - fh * 0.75)   # con el pelo
            face[t]["bottom"].append(y + fh * 0.6)  # con la barbilla
            face[t]["h"].append(fh)

    print("\n## Cuántos de la muestra tienen cada imagen")
    for k in ("Primary", "Backdrop", "Logo"):
        print(f"- {k}: {have[k]}")
    print("\n## Proporción (ancho / alto)")
    for t, c in shapes.items():
        print(f"- {t}: " + ", ".join(f"{k}={v}" for k, v in c.most_common()))
        if sizes[t]:
            ws = sorted(w for w, _ in sizes[t])
            print(f"  ancho mediano {ws[len(ws) // 2]} px")
    print("\n## Caras (relativo a la imagen, 0 arriba/izquierda, 1 abajo/derecha)")
    for t, d in face.items():
        print(f"- {t}: sin cara detectada {none[t]}")
        print(f"  centro x: {spread(d['x'])}")
        print(f"  centro y: {spread(d['y'])}")
        print(f"  alto de la cara: {spread(d['h'])}")
        print(f"  arriba del pelo: {spread(d['top'])}")
        print(f"  barbilla: {spread(d['bottom'])}")


if __name__ == "__main__":
    main()
