#!/usr/bin/env python3
"""
Diagnóstico (solo lectura): por qué la página de ciertos artistas no carga en Kalena.

Repite, con los datos reales de Jellyfin, las cinco consultas que hace Kalena al abrir un artista
(LibraryRepository.artist) y escribe solo códigos HTTP, tiempos y recuentos (ni títulos ni
nombres): los artistas se numeran en el orden de ARTISTAS.
"""
import json
import os
import time
import unicodedata
import urllib.error
import urllib.parse
import urllib.request

URL = os.environ["JELLYFIN_URL"].rstrip("/")
KEY = os.environ["JELLYFIN_API_KEY"]
ARTISTAS = [a.strip() for a in os.environ.get("ARTISTAS", "").split(";") if a.strip()]


def jf(path, **params):
    q = ("?" + urllib.parse.urlencode(params)) if params else ""
    req = urllib.request.Request(URL + path + q, headers={
        "Authorization": f'MediaBrowser Client="Kalena-diag", Device="ci", DeviceId="kalena-diag", Version="1", Token="{KEY}"',
        "Accept": "application/json",
    })
    t = time.time()
    try:
        with urllib.request.urlopen(req, timeout=60) as r:
            return r.status, int((time.time() - t) * 1000), json.loads(r.read().decode("utf-8")), ""
    except urllib.error.HTTPError as e:
        detail = e.read().decode("utf-8", "replace").strip().splitlines()[:1]
        return e.code, int((time.time() - t) * 1000), None, (detail[0][:160] if detail else "")
    except Exception as e:  # noqa: BLE001
        return 0, int((time.time() - t) * 1000), None, type(e).__name__


def normalized(s):
    s = unicodedata.normalize("NFD", (s or "").lower())
    s = "".join(c for c in s if unicodedata.category(c) != "Mn")
    return "".join(c for c in s if c.isalnum())


def show(label, res):
    st, ms, body, err = res
    if body is None:
        print(f"  - {label}: HTTP {st} en {ms} ms  {err}")
        return None
    n = len(body.get("Items", [])) if isinstance(body, dict) and "Items" in body else 1
    print(f"  - {label}: HTTP {st} en {ms} ms, {n} elementos")
    return body


def main():
    _, _, counts, _ = jf("/Items/Counts")
    print(f"Recuento del servidor: canciones={counts.get('SongCount')}, artistas={counts.get('ArtistCount')}")
    # El usuario que ve la biblioteca (el de Kalena): el que ve más canciones.
    _, _, users, _ = jf("/Users")
    best, uid = -1, None
    for u in users:
        _, _, r, _ = jf("/Items", userId=u["Id"], IncludeItemTypes="Audio", Recursive="true", Limit="1",
                        EnableTotalRecordCount="true")
        n = (r or {}).get("TotalRecordCount", 0)
        if n > best:
            best, uid = n, u["Id"]
    print(f"Usuarios: {len(users)}; el que más ve: {best} canciones")

    for u in users:
        pol = u.get("Policy") or {}
        print(f"- usuario: admin={pol.get('IsAdministrator')}, todas las carpetas={pol.get('EnableAllFolders')}, "
              f"carpetas permitidas={len(pol.get('EnabledFolders') or [])}, edad máxima={pol.get('MaxParentalRating')}, "
              f"etiquetas bloqueadas={len(pol.get('BlockedTags') or [])}, etiquetas permitidas={len(pol.get('AllowedTags') or [])}")
    _, _, folders, _ = jf("/Library/VirtualFolders")
    print("- bibliotecas: " + ", ".join(f"{(f.get('CollectionType') or 'mixta')} ({len(f.get('Locations') or [])} rutas)" for f in (folders or [])))

    for n, name in enumerate(ARTISTAS, 1):
        print(f"\n## Artista {n}")
        _, _, r, _ = jf("/Items", searchTerm=name, IncludeItemTypes="MusicArtist", Recursive="true", Limit="20")
        items = [a for a in (r or {}).get("Items", []) if normalized(a.get("Name")) == normalized(name)]
        print(f"- fichas de artista con ese nombre (sin usuario): {len(items)}")
        for k, a in enumerate(items, 1):
            aid = a["Id"]
            _, _, songs_all, _ = jf("/Items", artistIds=aid, includeItemTypes="Audio", recursive="true", Fields="OfficialRating,Tags")
            all_songs = (songs_all or {}).get("Items", [])
            ratings = sorted({x.get("OfficialRating") or "-" for x in all_songs})
            print(f"- ficha {k}: canciones (sin usuario) {len(all_songs)}; edades de las canciones {ratings}; "
                  f"con etiquetas {sum(1 for x in all_songs if x.get('Tags'))}")
            show("ficha del artista", jf(f"/Items/{aid}", userId=uid))
            show("más escuchadas", jf("/Items", userId=uid, includeItemTypes="Audio", recursive="true", fields="DateCreated",
                                      imageTypeLimit="1", enableImageTypes="Primary,Backdrop", artistIds=aid,
                                      sortBy="PlayCount,Name", sortOrder="Descending", limit="10"))
            show("álbumes propios", jf("/Items", userId=uid, albumArtistIds=aid, includeItemTypes="MusicAlbum", recursive="true",
                                       sortBy="ProductionYear,SortName", sortOrder="Descending",
                                       fields="ChildCount,CumulativeRunTimeTicks", limit="300",
                                       imageTypeLimit="1", enableImageTypes="Primary,Backdrop"))
            show("aparece en", jf("/Items", userId=uid, contributingArtistIds=aid, includeItemTypes="MusicAlbum", recursive="true",
                                  sortBy="ProductionYear,SortName", sortOrder="Descending", limit="30",
                                  imageTypeLimit="1", enableImageTypes="Primary,Backdrop"))
            show("similares", jf(f"/Items/{aid}/Similar", userId=uid, limit="12", imageTypeLimit="1",
                                 enableImageTypes="Primary,Backdrop"))

if __name__ == "__main__":
    main()
