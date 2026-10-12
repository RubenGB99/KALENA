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

    for un, u in enumerate(users, 1):
        pol = u.get("Policy") or {}
        print(f"- usuario {un}: admin={pol.get('IsAdministrator')}, todas las carpetas={pol.get('EnableAllFolders')}, "
              f"carpetas permitidas={len(pol.get('EnabledFolders') or [])}, edad máxima={pol.get('MaxParentalRating')}, "
              f"etiquetas bloqueadas={len(pol.get('BlockedTags') or [])}, etiquetas permitidas={len(pol.get('AllowedTags') or [])}")
    _, _, folders, _ = jf("/Library/VirtualFolders")
    print("- bibliotecas: " + ", ".join(f"{i}: {(f.get('CollectionType') or 'mixta')}" for i, f in enumerate(folders or [], 1)))
    for un, u in enumerate(users, 1):
        allowed = set((u.get("Policy") or {}).get("EnabledFolders") or [])
        print(f"- usuario {un} puede ver las bibliotecas: {[i for i, f in enumerate(folders or [], 1) if f.get('ItemId') in allowed]}")

    for n, name in enumerate(ARTISTAS, 1):
        print(f"\n## Artista {n}")
        _, _, r, _ = jf("/Items", searchTerm=name, IncludeItemTypes="MusicArtist", Recursive="true", Limit="20")
        items = [a for a in (r or {}).get("Items", []) if normalized(a.get("Name")) == normalized(name)]
        print(f"- fichas de artista con ese nombre (sin usuario): {len(items)}")
        for k, a in enumerate(items, 1):
            aid = a["Id"]
            _, _, songs_all, _ = jf("/Items", artistIds=aid, includeItemTypes="Audio", recursive="true", Fields="OfficialRating,Tags")
            a = jf(f"/Items/{aid}", Fields="Path")[2] or a
            all_songs = (songs_all or {}).get("Items", [])
            ratings = sorted({x.get("OfficialRating") or "-" for x in all_songs})
            print(f"- ficha {k}: canciones (sin usuario) {len(all_songs)}; edades de las canciones {ratings}; "
                  f"con etiquetas {sum(1 for x in all_songs if x.get('Tags'))}")
            for un, u in enumerate(users, 1):
                st, _, _, _ = jf(f"/Items/{aid}", userId=u["Id"])
                _, _, r4, _ = jf("/Items", userId=u["Id"], artistIds=aid, includeItemTypes="Audio", recursive="true")
                _, _, r5, _ = jf("/Items", userId=u["Id"], albumArtistIds=aid, includeItemTypes="MusicAlbum", recursive="true")
                _, _, r6, _ = jf("/Items", userId=u["Id"], searchTerm=name, IncludeItemTypes="MusicArtist", Recursive="true")
                _, _, r7, _ = jf("/Items", userId=u["Id"], ids=aid)
                _, _, r8, _ = jf("/Items", userId=u["Id"], artistIds=aid, includeItemTypes="Audio", recursive="true", limit="1")
                song = ((r8 or {}).get("Items") or [{}])[0]
                in_song = aid in [x.get("Id") for x in (song.get("ArtistItems") or [])]
                in_song_album = aid in [x.get("Id") for x in (song.get("AlbumArtists") or [])]
                other_ids = [x.get("Id") for x in (song.get("ArtistItems") or []) + (song.get("AlbumArtists") or [])
                             if normalized(x.get("Name")) == normalized(name)]
                _, _, r9, _ = jf(f"/Artists/{urllib.parse.quote(name)}", userId=u["Id"])
                by_name = (r9 or {}).get("Id")
                print(f"  - usuario {un}: por ids {len((r7 or {}).get('Items', []))}; su canción la nombra con esta ficha: "
                      f"{in_song}/{in_song_album}; con otra ficha del mismo nombre: {any(i != aid for i in other_ids)}; "
                      f"/Artists/nombre: {'esta' if by_name == aid else ('otra' if by_name else 'nada')}")
                print(f"  - usuario {un}: ficha HTTP {st}; sus canciones {len((r4 or {}).get('Items', []))}; "
                      f"álbumes propios {len((r5 or {}).get('Items', []))}; la búsqueda le da {len((r6 or {}).get('Items', []))} fichas")
            _, _, songs_all, _ = jf("/Items", artistIds=aid, includeItemTypes="Audio", recursive="true", Fields="ParentId,Path")
            libs = {}
            for x in (songs_all or {}).get("Items", []):
                path = x.get("Path") or ""
                hit = next((i for i, f in enumerate(folders or [], 1) if any(path.startswith(l) for l in (f.get("Locations") or []))), 0)
                libs[hit] = libs.get(hit, 0) + 1
            print(f"  - sus canciones por biblioteca (número de biblioteca: canciones): {libs}")
            print(f"  - ficha guardada en: biblioteca {next((i for i, f in enumerate(folders or [], 1) if any((a.get('Path') or '').startswith(l) for l in (f.get('Locations') or []))), 0)} (0 = carpeta general de artistas)")

if __name__ == "__main__":
    main()
