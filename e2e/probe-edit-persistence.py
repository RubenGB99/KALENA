#!/usr/bin/env python3
"""
Proof before building «Editar» (metadata + lyrics): does what a client edits in Jellyfin survive
library scans? Run against the test server of e2e/setup-jellyfin.sh (user «tester», admin).

It edits two songs the way Kalena would (one locked, one not, as a control), uploads lyrics with
word timings, then runs every kind of scan and prints, field by field, what survived. It also
checks what a non-admin user may do and that a backup of the edits can live in Jellyfin.
No passwords or tokens are printed.
"""
import json
import os
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

BASE = "http://localhost:8096"
AUTH = 'MediaBrowser Client="e2e", Device="ci", DeviceId="sonora-e2e-probe", Version="1.0"'
MEDIA = os.path.join(os.getcwd(), "e2e", "media", "music", "Test Artist", "Test Album")
MODE = os.environ.get("MEDIA_MODE", "rw")

report = []


def say(line=""):
    print(line, flush=True)
    report.append(line)


def call(method, path, token=None, body=None, params=None, raw=None, ctype="application/json"):
    url = BASE + path + ("?" + urllib.parse.urlencode(params) if params else "")
    auth = AUTH + (f', Token="{token}"' if token else "")
    data = raw.encode() if raw is not None else (json.dumps(body).encode() if body is not None else None)
    req = urllib.request.Request(url, data=data, method=method, headers={"Authorization": auth})
    if data is not None:
        req.add_header("Content-Type", ctype)
    try:
        with urllib.request.urlopen(req, timeout=60) as r:
            text = r.read().decode() or "null"
            try:
                return r.status, json.loads(text)
            except ValueError:
                return r.status, text
    except urllib.error.HTTPError as e:
        return e.code, e.read().decode()[:300]


def login(name, pw):
    s, r = call("POST", "/Users/AuthenticateByName", body={"Username": name, "Pw": pw})
    assert s == 200, f"login {name}: {s}"
    return r["AccessToken"], r["User"]["Id"]


def item(token, uid, iid):
    s, r = call("GET", f"/Items/{iid}", token, params={"userId": uid})
    if s != 200:
        s, r = call("GET", f"/Users/{uid}/Items/{iid}", token)
    assert s == 200, f"get item: {s} {r}"
    return r


def song(token, uid, title):
    s, r = call("GET", "/Items", token, params={"userId": uid, "recursive": "true", "includeItemTypes": "Audio", "searchTerm": title})
    for it in r["Items"]:
        if it["Name"] == title:
            return it["Id"]
    raise SystemExit(f"song {title} not found")


def snapshot(token, uid, iid):
    it = item(token, uid, iid)
    return {
        "Nombre": it.get("Name"),
        "Artistas": it.get("Artists"),
        "Artista del álbum": [a.get("Name") for a in it.get("AlbumArtists") or []],
        "Álbum": it.get("Album"),
        "Género": it.get("Genres"),
        "Año": it.get("ProductionYear"),
        "N.º de pista": it.get("IndexNumber"),
        "Bloqueada": it.get("LockData"),
    }


def lyrics(token, iid):
    s, r = call("GET", f"/Audio/{iid}/Lyrics", token)
    if s != 200:
        return None
    lines = r.get("Lyrics") or []
    words = sum(len(l.get("Cues") or []) for l in lines)
    first = next((l for l in lines if (l.get("Text") or "").strip()), {})
    return {"lineas": len(lines), "primera": first.get("Text"), "inicio_ms": (first.get("Start") or 0) // 10_000, "tiempos_por_palabra": words}


def wait_scan(token, label):
    time.sleep(3)
    for _ in range(120):
        s, tasks = call("GET", "/ScheduledTasks", token)
        scan = next((t for t in tasks if t.get("Key") == "RefreshLibrary"), None) if s == 200 else None
        if scan is None or scan.get("State") == "Idle":
            break
        time.sleep(2)
    time.sleep(8)  # item refreshes are queued after the scan task itself
    say(f"  · {label}: terminado")


EDIT = {
    "Nombre": "Canción editada en Kalena",
    "Artistas": ["Artista Editado", "Invitado"],
    "Álbum": "Álbum editado",
    "Género": ["Rock"],
    "Año": 1999,
    "N.º de pista": 7,
}


def edit(token, uid, iid, lock):
    it = item(token, uid, iid)
    it["Name"] = EDIT["Nombre"]
    it["Artists"] = EDIT["Artistas"]
    it["ArtistItems"] = [{"Name": n} for n in EDIT["Artistas"]]
    it["AlbumArtists"] = [{"Name": "Artista Editado"}]
    it["Album"] = EDIT["Álbum"]
    it["Genres"] = EDIT["Género"]
    it["GenreItems"] = [{"Name": g} for g in EDIT["Género"]]
    it["ProductionYear"] = EDIT["Año"]
    it["IndexNumber"] = EDIT["N.º de pista"]
    it["LockData"] = lock
    if lock:
        it["LockedFields"] = sorted(set((it.get("LockedFields") or []) + ["Name", "Genres"]))
    return call("POST", f"/Items/{iid}", token, body=it)


LRC = """[00:01.00]<00:01.00>Letra <00:01.60>editada <00:02.30>en <00:02.60>Kalena
[00:05.00]<00:05.00>Segunda <00:05.80>línea <00:06.50>corregida
[00:09.50]<00:09.50>Con <00:10.00>tiempos <00:10.70>por <00:11.00>palabra
"""


def main():
    token, uid = login("tester", "sonora-e2e")
    s, info = call("GET", "/System/Info", token)
    say(f"Jellyfin {info.get('Version')} · carpeta de música montada en modo «{MODE}»")

    locked = song(token, uid, "Track 2")
    control = song(token, uid, "Track 3")
    with_lrc = song(token, uid, "Track 1")

    say("")
    say("1) Editar como lo haría Kalena (administrador)")
    s, _ = edit(token, uid, locked, lock=True)
    say(f"  · Track 2 editada y BLOQUEADA → HTTP {s}")
    s, _ = edit(token, uid, control, lock=False)
    say(f"  · Track 3 editada SIN bloquear (control) → HTTP {s}")

    say("")
    say("2) Subir letras con tiempos por palabra")
    s, r = call("POST", f"/Audio/{locked}/Lyrics", token, params={"fileName": "02 Track 2.lrc"}, raw=LRC, ctype="text/plain")
    say(f"  · Track 2 (no tenía letra) → HTTP {s}{'' if s == 200 else ' · ' + str(r)[:160]}")
    s, r = call("POST", f"/Audio/{with_lrc}/Lyrics", token, params={"fileName": "01 Track 1.lrc"}, raw=LRC, ctype="text/plain")
    say(f"  · Track 1 (ya tenía .lrc, se reemplaza) → HTTP {s}{'' if s == 200 else ' · ' + str(r)[:160]}")
    lyr_files = sorted(f for f in os.listdir(MEDIA) if f.endswith(".lrc"))
    say(f"  · .lrc en la carpeta de música: {lyr_files}")
    say(f"  · Jellyfin devuelve ahora (Track 2): {lyrics(token, locked)}")

    if MODE == "ro":
        say("")
        say("2b) Carpeta de solo lectura: guardar las letras en la carpeta interna de Jellyfin")
        s, folders = call("GET", "/Library/VirtualFolders", token)
        music = next(f for f in folders if f.get("CollectionType") == "music")
        opts = music.get("LibraryOptions") or {}
        say(f"  · Opción «SaveLyricsWithMedia» antes: {opts.get('SaveLyricsWithMedia')}")
        opts["SaveLyricsWithMedia"] = False
        s, _ = call("POST", "/Library/VirtualFolders/LibraryOptions", token, body={"Id": music["ItemId"], "LibraryOptions": opts})
        say(f"  · Desactivada → HTTP {s}")
        s, r = call("POST", f"/Audio/{locked}/Lyrics", token, params={"fileName": "02 Track 2.lrc"}, raw=LRC, ctype="text/plain")
        say(f"  · Track 2 otra vez → HTTP {s}{'' if s == 200 else ' · ' + str(r)[:160]}")
        say(f"  · Jellyfin devuelve ahora (Track 2): {lyrics(token, locked)}")

    say("")
    say("2c) Canción que YA tenía su .lrc en la carpeta de música (Track 1)")
    say(f"  · Jellyfin devuelve justo después de subir: {lyrics(token, with_lrc)}")
    s, folders = call("GET", "/Library/VirtualFolders", token)
    music = next(f for f in folders if f.get("CollectionType") == "music")
    opts = music.get("LibraryOptions") or {}
    if MODE == "rw":
        opts["SaveLyricsWithMedia"] = True
        s, _ = call("POST", "/Library/VirtualFolders/LibraryOptions", token, body={"Id": music["ItemId"], "LibraryOptions": opts})
        say(f"  · «Guardar letras junto a la música» activado → HTTP {s}")
        s, r = call("POST", f"/Audio/{with_lrc}/Lyrics", token, params={"fileName": "01 Track 1.lrc"}, raw=LRC, ctype="text/plain")
        say(f"  · Subida otra vez → HTTP {s}{'' if s == 200 else ' · ' + str(r)[:160]}")
        with open(os.path.join(MEDIA, "01 Track 1.lrc"), encoding="utf-8") as f:
            say(f"  · El .lrc de la carpeta de música empieza ahora por: {f.readline().strip()!r}")
    else:
        s, r = call("DELETE", f"/Audio/{with_lrc}/Lyrics", token)
        say(f"  · Borrar la letra existente (carpeta de solo lectura) → HTTP {s}{'' if s < 300 else ' · ' + str(r)[:160]}")
        s, r = call("POST", f"/Audio/{with_lrc}/Lyrics", token, params={"fileName": "01 Track 1.lrc"}, raw=LRC, ctype="text/plain")
        say(f"  · Subida otra vez → HTTP {s}")
    say(f"  · Jellyfin devuelve ahora (Track 1): {lyrics(token, with_lrc)}")

    before = {"bloqueada": snapshot(token, uid, locked), "control": snapshot(token, uid, control)}

    def check(stage):
        say(f"  Resultado tras «{stage}»:")
        for key, iid in (("bloqueada", locked), ("control", control)):
            now = snapshot(token, uid, iid)
            lost = [f for f in EDIT if now[f] != before[key][f]]
            label = "Track 2 (bloqueada)" if key == "bloqueada" else "Track 3 (sin bloquear)"
            if lost:
                say(f"    ✗ {label}: se perdió {', '.join(f'{f} → {now[f]!r}' for f in lost)}")
            else:
                say(f"    ✓ {label}: todo se mantiene")
        for name, iid in (("Track 2", locked), ("Track 1", with_lrc)):
            l = lyrics(token, iid)
            ok = l and l["primera"] and "editada" in l["primera"]
            say(f"    {'✓' if ok else '✗'} Letra de {name}: {l}")

    say("")
    say("3) Escaneo normal de la biblioteca")
    call("POST", "/Library/Refresh", token)
    wait_scan(token, "escaneo")
    check("escaneo normal")

    say("")
    say("4) Los archivos cambian (como al retocar etiquetas con otro programa) y se escanea")
    future = time.time() + 120
    for f in os.listdir(MEDIA):
        if f.endswith(".flac"):
            os.utime(os.path.join(MEDIA, f), (future, future))
    call("POST", "/Library/Refresh", token)
    wait_scan(token, "escaneo")
    check("archivos cambiados + escaneo")

    say("")
    say("5) «Actualizar metadatos → Reemplazar todos los metadatos» de cada canción")
    for iid in (locked, control, with_lrc):
        call("POST", f"/Items/{iid}/Refresh", token, params={"metadataRefreshMode": "FullRefresh", "imageRefreshMode": "Default", "replaceAllMetadata": "true", "replaceAllImages": "false"})
    time.sleep(20)
    check("reemplazar todos los metadatos (canción)")

    say("")
    say("6) «Reemplazar todos los metadatos» de toda la biblioteca")
    s, folders = call("GET", "/Library/VirtualFolders", token)
    music = next(f for f in folders if f.get("CollectionType") == "music")
    call("POST", f"/Items/{music['ItemId']}/Refresh", token, params={"metadataRefreshMode": "FullRefresh", "imageRefreshMode": "Default", "replaceAllMetadata": "true", "replaceAllImages": "false", "recursive": "true"})
    time.sleep(30)
    check("reemplazar todos los metadatos (biblioteca)")

    say("")
    say("7) Copia de seguridad de las ediciones en Jellyfin (para volver a ponerlas si algo las borra)")
    backup = json.dumps({locked: EDIT})
    s, prefs = call("GET", "/DisplayPreferences/kalena-edits", token, params={"userId": uid, "client": "kalena"})
    prefs = prefs if s == 200 else {"Id": "kalena-edits", "Client": "kalena"}
    prefs["CustomPrefs"] = {**(prefs.get("CustomPrefs") or {}), locked: backup}
    s, _ = call("POST", "/DisplayPreferences/kalena-edits", token, body=prefs, params={"userId": uid, "client": "kalena"})
    s2, back = call("GET", "/DisplayPreferences/kalena-edits", token, params={"userId": uid, "client": "kalena"})
    ok = s2 == 200 and (back.get("CustomPrefs") or {}).get(locked) == backup
    say(f"  {'✓' if ok else '✗'} Guardada y leída ({len(backup)} caracteres) → HTTP {s}/{s2}")

    say("")
    say("8) Un usuario que NO es administrador")
    s, new = call("POST", "/Users/New", token, body={"Name": "jorge", "Password": "probe-jorge"})
    jtoken, juid = login("jorge", "probe-jorge")
    s, _ = call("POST", f"/Items/{control}", jtoken, body=item(jtoken, juid, control))
    say(f"  · Editar metadatos → HTTP {s} ({'permitido' if s < 300 else 'denegado'})")
    s, _ = call("POST", f"/Audio/{control}/Lyrics", jtoken, params={"fileName": "03 Track 3.lrc"}, raw=LRC, ctype="text/plain")
    say(f"  · Subir letra → HTTP {s} ({'permitido' if s < 300 else 'denegado'})")
    s, policy = call("GET", f"/Users/{juid}", token)
    pol = policy.get("Policy") or {}
    if "EnableLyricManagement" in pol:
        pol["EnableLyricManagement"] = True
        call("POST", f"/Users/{juid}/Policy", token, body=pol)
        s, _ = call("POST", f"/Audio/{control}/Lyrics", jtoken, params={"fileName": "03 Track 3.lrc"}, raw=LRC, ctype="text/plain")
        say(f"  · Con el permiso «Gestionar letras» activado → HTTP {s} ({'permitido' if s < 300 else 'denegado'})")
    else:
        say("  · Esta versión no tiene permiso separado para letras")

    out = os.environ.get("GITHUB_STEP_SUMMARY")
    if out:
        with open(out, "a") as f:
            f.write(f"## Prueba de edición ({MODE})\n\n```\n" + "\n".join(report) + "\n```\n")


if __name__ == "__main__":
    main()
