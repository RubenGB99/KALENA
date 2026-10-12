#!/usr/bin/env python3
"""
Diagnóstico (solo lectura): artistas con una ficha por biblioteca en Jellyfin.

Para cada usuario, recorre su lista de artistas (la de Kalena, /Artists/AlbumArtists, y también
/Artists) y cuenta cuántas fichas no puede abrir (404) y si el arreglo de Kalena 2.18.1
(misma ficha por nombre) encuentra una que sí. Escribe solo cifras (ni títulos ni nombres).
"""
import json
import os
import urllib.error
import urllib.parse
import urllib.request

URL = os.environ["JELLYFIN_URL"].rstrip("/")
KEY = os.environ["JELLYFIN_API_KEY"]


def jf(path, **params):
    q = ("?" + urllib.parse.urlencode(params)) if params else ""
    req = urllib.request.Request(URL + path + q, headers={
        "Authorization": f'MediaBrowser Client="Kalena-diag", Device="ci", DeviceId="kalena-diag", Version="1", Token="{KEY}"',
        "Accept": "application/json",
    })
    try:
        with urllib.request.urlopen(req, timeout=60) as r:
            return r.status, json.loads(r.read().decode("utf-8"))
    except urllib.error.HTTPError as e:
        return e.code, None


def main():
    _, users = jf("/Users")
    _, allart = jf("/Items", IncludeItemTypes="MusicArtist", Recursive="true", Limit="20000")
    names = {}
    for a in (allart or {}).get("Items", []):
        names.setdefault((a.get("Name") or "").casefold(), []).append(a["Id"])
    print(f"Fichas de artista en el servidor: {sum(len(v) for v in names.values())}; "
          f"nombres con más de una ficha: {sum(1 for v in names.values() if len(v) > 1)}")
    for un, u in enumerate(users or [], 1):
        uid = u["Id"]
        seen = {}
        for path in ("/Artists/AlbumArtists", "/Artists"):
            _, r = jf(path, userId=uid, Limit="20000")
            for a in (r or {}).get("Items", []):
                seen[a["Id"]] = a.get("Name") or ""
        dup_names = {}
        for i, n in seen.items():
            dup_names.setdefault(n.casefold(), []).append(i)
        broken = fixed = 0
        for aid, name in seen.items():
            st, _ = jf(f"/Items/{aid}", userId=uid)
            if st != 404:
                continue
            broken += 1
            _, r = jf("/Items", userId=uid, IncludeItemTypes="MusicArtist", Recursive="true", searchTerm=name, Limit="20")
            others = [x["Id"] for x in (r or {}).get("Items", []) if x["Id"] != aid and (x.get("Name") or "").casefold() == name.casefold()]
            if any(jf(f"/Items/{o}", userId=uid)[0] == 200 for o in others):
                fixed += 1
        print(f"- usuario {un}: artistas en sus listas {len(seen)}; nombres repetidos en sus listas "
              f"{sum(1 for v in dup_names.values() if len(v) > 1)}; fichas que no puede abrir {broken}; "
              f"de esas, el arreglo encuentra la buena en {fixed}")


if __name__ == "__main__":
    main()
