#!/usr/bin/env python3
"""
Diagnóstico de las fotos de artistas y de la velocidad (solo lectura), nota de Rubén del 19-oct.

Algunos artistas salen sin foto en Kalena aunque Jellyfin la enseña. Esto cuenta, por usuario
(sin nombres: usuario 1, 2…), cuántos artistas de la lista de Kalena no traen foto y por qué otra
vía sí la tendrían; y mide cuánto tardan las peticiones que hace Kalena. Solo cifras: ningún
título, nombre ni dirección.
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


def get(path, **params):
    q = ("?" + urllib.parse.urlencode(params)) if params else ""
    req = urllib.request.Request(URL + path + q, headers=HEAD)
    with urllib.request.urlopen(req, timeout=120) as r:
        return json.loads(r.read().decode("utf-8"))


def status(path, method="GET"):
    req = urllib.request.Request(URL + path, headers=HEAD, method=method)
    try:
        with urllib.request.urlopen(req, timeout=60) as r:
            r.read(1)
            return r.status
    except urllib.error.HTTPError as e:
        return e.code
    except Exception:
        return -1


def timed(path, **params):
    t = time.time()
    try:
        get(path, **params)
        ok = "ok"
    except urllib.error.HTTPError as e:
        ok = f"error {e.code}"
    return int((time.time() - t) * 1000), ok


def has_primary(item):
    return bool((item.get("ImageTags") or {}).get("Primary"))


def main():
    print(f"Versión de Jellyfin: {get('/System/Info/Public').get('Version')}")
    users = get("/Users")
    for n, user in enumerate(users, 1):
        uid = user["Id"]
        print(f"\n## Usuario {n}{' (administrador)' if (user.get('Policy') or {}).get('IsAdministrator') else ''}")
        artists = get("/Artists/AlbumArtists", userId=uid, Limit="100000", imageTypeLimit="1",
                      enableImageTypes="Primary,Backdrop,Thumb", EnableUserData="false").get("Items", [])
        without = [a for a in artists if not has_primary(a)]
        print(f"- artistas de la lista: {len(artists)}; sin foto en la lista: {len(without)}")
        if not without:
            continue
        cannot_open = by_name = same_name_other = by_name_image = 0
        for a in without:
            name = a.get("Name") or ""
            if status(f"/Users/{uid}/Items/{a['Id']}") == 404:
                cannot_open += 1
            try:
                other = get(f"/Artists/{urllib.parse.quote(name, safe='')}", userId=uid)
                if has_primary(other):
                    by_name += 1
            except Exception:
                pass
            try:
                same = get("/Items", searchTerm=name, IncludeItemTypes="MusicArtist", Recursive="true", Limit="20").get("Items", [])
                if any(s["Id"] != a["Id"] and (s.get("Name") or "").casefold() == name.casefold() and has_primary(s) for s in same):
                    same_name_other += 1
            except Exception:
                pass
            if status(f"/Artists/{urllib.parse.quote(name, safe='')}/Images/Primary/0", "HEAD") == 200:
                by_name_image += 1
        print(f"  - de esos, su ficha no se puede abrir con este usuario: {cannot_open}")
        print(f"  - con foto pidiendo el artista por su nombre (/Artists/nombre): {by_name}")
        print(f"  - con foto en otra ficha del mismo nombre (otra biblioteca): {same_name_other}")
        print(f"  - con foto en /Artists/nombre/Images/Primary: {by_name_image}")

    print("\n## Velocidad (ms; usuario 1)")
    uid = users[0]["Id"]
    for label, path, params in [
        ("Lista de álbumes (100)", "/Items", dict(userId=uid, IncludeItemTypes="MusicAlbum", Recursive="true", Limit="100", imageTypeLimit="1", enableImageTypes="Primary,Backdrop,Thumb")),
        ("Lista de artistas (100)", "/Artists/AlbumArtists", dict(userId=uid, Limit="100", imageTypeLimit="1", enableImageTypes="Primary,Backdrop,Thumb")),
        ("Canciones (100)", "/Items", dict(userId=uid, IncludeItemTypes="Audio", Recursive="true", Limit="100")),
        ("Recientes (Inicio)", "/Items/Latest", dict(userId=uid, IncludeItemTypes="Audio", Limit="30")),
    ]:
        times = [timed(path, **params) for _ in range(3)]
        print(f"- {label}: " + ", ".join(f"{ms} ({ok})" for ms, ok in times))
    album = get("/Items", userId=uid, IncludeItemTypes="MusicAlbum", Recursive="true", Limit="1").get("Items", [])
    if album and (album[0].get("ImageTags") or {}).get("Primary"):
        a = album[0]
        for size in (160, 400, 1200):
            t = time.time()
            s = status(f"/Items/{a['Id']}/Images/Primary?tag={a['ImageTags']['Primary']}&maxWidth={size}&maxHeight={size}&quality=90")
            print(f"- portada de {size}px: {int((time.time() - t) * 1000)} ms ({s})")


if __name__ == "__main__":
    main()
