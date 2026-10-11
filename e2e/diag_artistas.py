#!/usr/bin/env python3
"""
Diagnóstico de los artistas de las canciones en el Jellyfin de Rubén (solo lectura).

Rubén (2.17.4): las canciones con varios artistas muestran solo el secundario. Esto mira, sin
cambiar nada y sin escribir títulos ni nombres (solo cifras, fechas y ajustes):
- cuántas canciones tienen a su artista del álbum fuera de sus artistas;
- si el cambio coincide con una actualización de metadatos (fechas de DateLastRefreshed/Saved);
- los ajustes de la biblioteca que deciden cómo se leen los artistas;
- cuándo se ejecutaron las tareas programadas de la biblioteca.
"""
import collections
import json
import os
import sys
import urllib.parse
import urllib.request

URL = os.environ["JELLYFIN_URL"].rstrip("/")
KEY = os.environ["JELLYFIN_API_KEY"]


def get(path, **params):
    q = ("?" + urllib.parse.urlencode(params)) if params else ""
    req = urllib.request.Request(URL + path + q, headers={
        "Authorization": f'MediaBrowser Client="Kalena-diag", Device="ci", DeviceId="kalena-diag", Version="1", Token="{KEY}"',
        "Accept": "application/json",
    })
    with urllib.request.urlopen(req, timeout=120) as r:
        return json.loads(r.read().decode("utf-8"))


def day(s):
    return (s or "")[:10] or "sin fecha"


def norm(s):
    return (s or "").strip().casefold()


def main():
    info = get("/System/Info/Public")
    print(f"Versión de Jellyfin: {info.get('Version')}")

    print("\n## Ajustes de las bibliotecas de música")
    for lib in get("/Library/VirtualFolders"):
        if (lib.get("CollectionType") or "").lower() != "music":
            continue
        o = lib.get("LibraryOptions") or {}
        keys = ["PreferNonstandardArtistsTag", "UseCustomTagDelimiters", "CustomTagDelimiters", "DelimiterWhitelist",
                "SaveLyricsWithMedia", "EnableRealtimeMonitor", "AutomaticRefreshIntervalDays"]
        print("- biblioteca de música: " + ", ".join(f"{k}={o.get(k)!r}" for k in keys if k in o))

    users = get("/Users")
    admin = next((u for u in users if (u.get("Policy") or {}).get("IsAdministrator")), users[0])
    uid = admin["Id"]

    songs = get("/Items", userId=uid, IncludeItemTypes="Audio", Recursive="true", Limit="50000",
                Fields="DateLastRefreshed,DateLastSaved,DateCreated", EnableImages="false",
                EnableUserData="false").get("Items", [])
    print(f"\n## Canciones: {len(songs)}")

    several = 0          # canciones con más de un artista (por sus artistas o su artista del álbum)
    album_out = 0        # su artista del álbum no está entre sus artistas
    items_short = 0      # ArtistItems con menos nombres que Artists
    feat = 0
    feat_out = 0
    one_artist = 0
    refreshed_all = collections.Counter()
    refreshed_out = collections.Counter()
    saved_out = collections.Counter()
    created_out = collections.Counter()
    for s in songs:
        artists = [norm(a) for a in (s.get("Artists") or [])]
        album_artists = [norm(a.get("Name")) for a in (s.get("AlbumArtists") or [])]
        if len(artists) == 1:
            one_artist += 1
        if len(set(artists) | set(album_artists)) > 1:
            several += 1
        out = bool(album_artists) and not any(a in artists for a in album_artists) and bool(artists)
        if out:
            album_out += 1
            refreshed_out[day(s.get("DateLastRefreshed"))] += 1
            saved_out[day(s.get("DateLastSaved"))] += 1
            created_out[day(s.get("DateCreated"))] += 1
        refreshed_all[day(s.get("DateLastRefreshed"))] += 1
        if len(s.get("ArtistItems") or []) < len(s.get("Artists") or []):
            items_short += 1
        if "feat" in (s.get("Name") or "").casefold():
            feat += 1
            if out:
                feat_out += 1

    print(f"- con un solo artista: {one_artist}")
    print(f"- con varios artistas (contando el del álbum): {several}")
    print(f"- su artista del álbum NO está entre sus artistas: {album_out}")
    print(f"- con «feat» en el título: {feat}; de ellas, sin su artista del álbum entre sus artistas: {feat_out}")
    print(f"- ArtistItems con menos artistas que Artists: {items_short}")

    def show(title, counter):
        print(f"\n{title}")
        for d, n in sorted(counter.items(), reverse=True)[:12]:
            print(f"  {d}: {n}")

    show("Última actualización de metadatos (todas las canciones), por día:", refreshed_all)
    show("Última actualización de metadatos (las que no tienen a su artista del álbum), por día:", refreshed_out)
    show("Último guardado (las que no tienen a su artista del álbum), por día:", saved_out)
    show("Añadidas a la biblioteca (las que no tienen a su artista del álbum), por día:", created_out)

    print("\n## Tareas programadas (última ejecución)")
    for t in get("/ScheduledTasks"):
        last = t.get("LastExecutionResult") or {}
        if t.get("Category") in ("Library", "Metadata") or "efresh" in (t.get("Key") or ""):
            print(f"- {t.get('Key')}: {last.get('StartTimeUtc')} → {last.get('Status')} (estado: {t.get('State')})")

    print("\n## Registro de actividad (últimos 200, solo tipo y día)")
    kinds = collections.Counter()
    try:
        for e in get("/System/ActivityLog/Entries", limit="200").get("Items", []):
            kinds[(day(e.get("Date")), e.get("Type"))] += 1
    except Exception as e:  # noqa: BLE001
        print(f"  no disponible ({type(e).__name__})")
    for (d, k), n in sorted(kinds.items(), reverse=True)[:30]:
        print(f"  {d} {k}: {n}")


if __name__ == "__main__":
    try:
        main()
    except Exception as e:  # noqa: BLE001
        print(f"Error: {type(e).__name__}")
        sys.exit(1)
