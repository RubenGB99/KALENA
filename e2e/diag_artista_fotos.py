#!/usr/bin/env python3
"""
Diagnóstico de fotos de artista que no salen (solo lectura), lista de Jorge del 8-nov: Camila
Cabello y Enrique Iglesias salen sin foto en Kalena aunque Kalena se la cambió, y en Jellyfin la
foto se queda cargando. Para cada uno: cuántos artistas de ese nombre hay, qué imágenes tienen y
qué contesta Jellyfin al pedirlas como las pide Kalena (código, tipo, tamaño y tiempo). No cambia nada.
"""
import json
import os
import time
import urllib.error
import urllib.parse
import urllib.request

URL = os.environ["JELLYFIN_URL"].rstrip("/")
KEY = os.environ["JELLYFIN_API_KEY"]
HEAD = {
    "Authorization": f'MediaBrowser Client="Kalena-diag", Device="ci", DeviceId="kalena-diag", Version="1", Token="{KEY}"',
    "Accept": "application/json",
}
NAMES = ["Camila Cabello", "Enrique Iglesias", "Shakira"]  # the last one as a control


def get(path, **params):
    q = ("?" + urllib.parse.urlencode(params)) if params else ""
    req = urllib.request.Request(URL + path + q, headers=HEAD)
    with urllib.request.urlopen(req, timeout=120) as r:
        return json.loads(r.read().decode("utf-8"))


def fetch(path):
    req = urllib.request.Request(URL + path, headers={"Authorization": HEAD["Authorization"]})
    t = time.time()
    try:
        with urllib.request.urlopen(req, timeout=90) as r:
            body = r.read()
            return r.status, r.headers.get("Content-Type"), len(body), int((time.time() - t) * 1000), body[:12]
    except urllib.error.HTTPError as e:
        return e.code, e.headers.get("Content-Type"), 0, int((time.time() - t) * 1000), b""
    except Exception as e:
        return -1, type(e).__name__, 0, int((time.time() - t) * 1000), b""


def magic(head):
    if head.startswith(b"\xff\xd8"): return "jpeg"
    if head.startswith(b"\x89PNG"): return "png"
    if head[:4] == b"RIFF" and head[8:12] == b"WEBP": return "webp"
    if head[4:8] == b"ftyp": return "heic/avif"
    return head.hex() if head else "-"


def main():
    print(f"Versión de Jellyfin: {get('/System/Info/Public').get('Version')}\n")
    user = get("/Users")[0]["Id"]
    for name in NAMES:
        print(f"## {name}")
        found = get("/Artists", searchTerm=name, userId=user, Fields="ImageTags,BackdropImageTags", Limit=20).get("Items", [])
        exact = [a for a in found if a.get("Name", "").lower() == name.lower()]
        print(f"- artistas con ese nombre: {len(exact)} (búsqueda: {len(found)})")
        for i, a in enumerate(exact):
            tags = a.get("ImageTags") or {}
            print(f"- artista {i + 1}: imágenes {sorted(tags.keys())}, fondos {len(a.get('BackdropImageTags') or [])}")
            item = get(f"/Users/{user}/Items/{a['Id']}")
            print(f"  - tipo {item.get('Type')}, ruta {'sí' if item.get('Path') else 'no'}, ImageTags del item {sorted((item.get('ImageTags') or {}).keys())}")
            infos = get(f"/Items/{a['Id']}/Images")
            for info in infos:
                print(f"  - imagen {info.get('ImageType')}: {info.get('Width')}×{info.get('Height')}, {info.get('Size')} bytes, archivo .{(info.get('Path') or '').rsplit('.', 1)[-1]}")
            for kind in ("Primary", "Backdrop", "Logo"):
                tag = tags.get(kind) if kind != "Backdrop" else (a.get("BackdropImageTags") or [None])[0]
                if not tag:
                    continue
                for w in (160, 400, 1200, None):
                    q = f"?tag={tag}" + (f"&maxWidth={w}&quality=90" if w else "")
                    code, ctype, size, ms, head = fetch(f"/Items/{a['Id']}/Images/{kind}{q}")
                    print(f"  - {kind} {w or 'original'}: {code} {ctype} {size} bytes ({magic(head)}) en {ms} ms")
        print()


if __name__ == "__main__":
    main()
