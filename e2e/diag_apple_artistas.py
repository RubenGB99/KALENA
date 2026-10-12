#!/usr/bin/env python3
"""
Diagnóstico (solo lectura): por qué Kalena no encuentra en Apple Music a ciertos artistas.

Repite los pasos de AppleLooks.artist con los datos reales de Jellyfin y escribe solo cifras y
códigos HTTP (ni títulos ni nombres): los artistas se numeran en el orden de ARTISTAS.
"""
import json
import os
import re
import time
import unicodedata
import urllib.error
import urllib.parse
import urllib.request

URL = os.environ["JELLYFIN_URL"].rstrip("/")
KEY = os.environ["JELLYFIN_API_KEY"]
ARTISTAS = [a.strip() for a in os.environ.get("ARTISTAS", "").split(";") if a.strip()]
UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0 Mobile Safari/537.36"
COUNTRY = "es"


def jf(path, **params):
    q = ("?" + urllib.parse.urlencode(params)) if params else ""
    req = urllib.request.Request(URL + path + q, headers={
        "Authorization": f'MediaBrowser Client="Kalena-diag", Device="ci", DeviceId="kalena-diag", Version="1", Token="{KEY}"',
        "Accept": "application/json",
    })
    with urllib.request.urlopen(req, timeout=120) as r:
        return json.loads(r.read().decode("utf-8"))


def apple(url):
    time.sleep(4)  # Apple corta si se le pregunta deprisa: aquí se mide lo demás.
    req = urllib.request.Request(url, headers={"User-Agent": UA})
    try:
        with urllib.request.urlopen(req, timeout=30) as r:
            return r.status, r.read().decode("utf-8")
    except urllib.error.HTTPError as e:
        return e.code, ""


def normalized(s):
    s = unicodedata.normalize("NFD", (s or "").lower())
    s = "".join(c for c in s if unicodedata.category(c) != "Mn")
    return "".join(c for c in s if c.isalnum())


def same(found, wanted, loose=False):
    a, b = normalized(found), normalized(wanted)
    if not a or not b:
        return False
    return a == b or (loose and min(len(a), len(b)) >= 4 and (a in b or b in a))


def without_extras(s):
    return re.sub(r"\([^)]*\)|\[[^\]]*]", " ", s or "").split(" - ")[0]


def main():
    counts = jf("/Items/Counts")
    print(f"Recuento del servidor: canciones={counts.get('SongCount')}, artistas={counts.get('ArtistCount')}")
    # Sin usuario: con la clave de API se ve toda la biblioteca (como en diag_artistas.py).
    for n, name in enumerate(ARTISTAS, 1):
        print(f"\n## Artista {n}")
        ways = {
            "Artists": lambda: jf("/Artists", searchTerm=name, Limit="20"),
            "AlbumArtists": lambda: jf("/Artists/AlbumArtists", searchTerm=name, Limit="20"),
            "Items": lambda: jf("/Items", searchTerm=name, IncludeItemTypes="MusicArtist", Recursive="true", Limit="20"),
        }
        found = []
        for way, call in ways.items():
            try:
                got = call().get("Items", [])
            except Exception as e:  # noqa: BLE001
                print(f"- Jellyfin ({way}): error {type(e).__name__}")
                continue
            print(f"- Jellyfin ({way}): {len(got)} resultados, {sum(1 for a in got if same(a.get('Name'), name))} con el mismo nombre")
            found = found or got
        exact = [a for a in found if same(a.get("Name"), name)]
        if not exact:
            continue
        art = exact[0]
        names_differ = normalized(art.get("Name")) != normalized(name) or art.get("Name") != name
        print(f"- el nombre en Jellyfin se escribe distinto (mayúsculas/acentos): {names_differ}")
        albums = jf("/Items", AlbumArtistIds=art["Id"], IncludeItemTypes="MusicAlbum", Recursive="true",
                    Limit="300").get("Items", [])
        songs = jf("/Items", ArtistIds=art["Id"], IncludeItemTypes="Audio", Recursive="true",
                   SortBy="PlayCount,SortName", SortOrder="Descending", Limit="10").get("Items", [])
        print(f"- álbumes propios en Jellyfin: {len(albums)}; canciones más escuchadas: {len(songs)}")
        album_titles = [a.get("Name") for a in albums]
        song_titles = [s.get("Name") for s in songs]

        st, body = apple("https://itunes.apple.com/search?" + urllib.parse.urlencode(
            {"term": art["Name"], "entity": "musicArtist", "limit": 10, "country": COUNTRY}))
        results = json.loads(body).get("results", []) if st == 200 else []
        cands = [r for r in results if same(r.get("artistName"), art["Name"])]
        print(f"- Apple, búsqueda: HTTP {st}; {len(results)} resultados; {len(cands)} con el mismo nombre")
        chosen = None
        for i, c in enumerate(cands, 1):
            st_a, b_a = apple("https://itunes.apple.com/lookup?" + urllib.parse.urlencode(
                {"id": c["artistId"], "entity": "album", "limit": 200, "country": COUNTRY}))
            theirs = [without_extras(r.get("collectionName")) for r in (json.loads(b_a).get("results", []) if st_a == 200 else [])
                      if r.get("collectionName")]
            alb = sum(1 for m in album_titles if any(same(t, without_extras(m), loose=True) for t in theirs))
            st_s, b_s = apple("https://itunes.apple.com/lookup?" + urllib.parse.urlencode(
                {"id": c["artistId"], "entity": "song", "limit": 200, "country": COUNTRY}))
            theirs_s = [without_extras(r.get("trackName")) for r in (json.loads(b_s).get("results", []) if st_s == 200 else [])
                        if r.get("trackName")]
            son = sum(1 for m in song_titles if any(same(t, without_extras(m), loose=True) for t in theirs_s))
            print(f"  - candidato {i}: álbumes HTTP {st_a} ({len(theirs)} en Apple, {alb} coinciden); "
                  f"canciones HTTP {st_s} ({len(theirs_s)} en Apple, {son} coinciden)")
            if chosen is None and (alb or son):
                chosen = c
        if chosen is None:
            print("- resultado: Kalena no elegiría a ninguno")
            continue
        st_p, html = apple(f"https://music.apple.com/{COUNTRY}/artist/{chosen['artistId']}")
        has = "artistDetailHeader" in html
        print(f"- página de Apple Music: HTTP {st_p}; cabecera con foto: {has}")


if __name__ == "__main__":
    main()
