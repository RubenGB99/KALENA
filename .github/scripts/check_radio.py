#!/usr/bin/env python3
"""
Checks «Emisoras de Kalena» (app/src/main/assets/kalena-radio.json) before it is published:
the list is well made (ids, names, web addresses, logos that exist in docs/radio/) and, unless
--offline, every station's address answers with sound (or an HLS list) and every logo with a
picture. Prints one line per station; exits 1 if anything fails, so nothing broken is published.
"""
import json
import os
import re
import sys
import urllib.error
import urllib.request

LIST = "app/src/main/assets/kalena-radio.json"
LOGOS = "docs/radio"
UA = "Kalena-radio-check/1.0"
ID = re.compile(r"^[a-z0-9_-]+$")
GEO_BLOCKED = 451  # «Unavailable For Legal Reasons»: the station only sounds in Spain
# Some say it with 403 instead (StreamTheWorld's local signals, as Europa FM Granada's): only for
# the stations marked "spain_only" in the list, checked by hand from Spain.
FORBIDDEN = 403
FILE = re.compile(r"^[A-Za-z0-9_-][A-Za-z0-9_.-]*$")


def fetch(url, size=16384, timeout=20):
    """First bytes and content type of url (redirects followed). Live streams never end: only size bytes are read."""
    req = urllib.request.Request(url, headers={"User-Agent": UA, "Icy-MetaData": "1"})
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return r.status, (r.headers.get("Content-Type") or "").lower(), r.read(size), dict(r.headers)


def sounds(url):
    status, ctype, body, headers = fetch(url)
    if status not in (200, 206):
        return f"HTTP {status}"
    if body.lstrip().startswith(b"#EXTM3U"):
        # HLS: the list must lead to something (a variant or segments).
        if b"#EXTINF" in body or b"#EXT-X-STREAM-INF" in body:
            return None
        return "lista HLS vacía"
    if ctype.startswith("audio/") or ctype in ("application/ogg", "application/octet-stream") \
            or any(k.lower().startswith("icy-") for k in headers):
        return None if len(body) > 1024 else "casi sin datos"
    return f"no parece audio ({ctype or 'sin tipo'})"


def picture(url):
    status, ctype, body, _ = fetch(url, size=64)
    if status not in (200, 206):
        return f"HTTP {status}"
    if ctype.startswith("image/") or body[:8] == b"\x89PNG\r\n\x1a\n" or body[:3] == b"\xff\xd8\xff":
        return None
    return f"no es una imagen ({ctype or 'sin tipo'})"


def main():
    offline = "--offline" in sys.argv
    with open(LIST, encoding="utf-8") as f:
        doc = json.load(f)
    stations = doc.get("stations")
    errors = []
    warnings = []
    if not isinstance(stations, list) or not stations:
        print("::error::La lista no tiene emisoras")
        return 1
    seen = set()
    for s in stations:
        sid = str(s.get("id", ""))
        name = str(s.get("name", "")).strip()
        url = str(s.get("url", "")).strip()
        logo = (s.get("logo") or "").strip()
        spain_only = s.get("spain_only") is True
        problems = []
        if not ID.match(sid):
            problems.append("id no válido (solo a-z, 0-9, - y _)")
        if sid in seen:
            problems.append("id repetido")
        seen.add(sid)
        if not name:
            problems.append("sin nombre")
        if not url.startswith("https://"):
            problems.append("la dirección debe ser https://")
        if logo and not logo.startswith("https://"):
            if not FILE.match(logo) or not os.path.isfile(os.path.join(LOGOS, logo)):
                problems.append(f"el logo {logo} no está en {LOGOS}/")
        if not offline and not problems:
            try:
                why = sounds(url)
                if why == f"HTTP {FORBIDDEN}" and spain_only:
                    raise urllib.error.HTTPError(url, FORBIDDEN, "Forbidden", {}, None)
                if why:
                    problems.append(f"no suena: {why}")
            except urllib.error.HTTPError as e:
                if e.code == GEO_BLOCKED or (spain_only and e.code == FORBIDDEN):
                    # GitHub's machines are not in Spain: only the phone can tell whether it sounds.
                    warnings.append(name)
                    print(f"⚠ {name}: bloqueada fuera de España (HTTP {e.code}), hay que probarla desde España")
                    print(f"::warning::{name}: bloqueada fuera de España (HTTP {e.code}); probarla desde España")
                    continue
                problems.append(f"no suena: HTTP {e.code}")
            except Exception as e:  # noqa: BLE001 — any failure is a station that does not sound
                problems.append(f"no suena: {e}")
            if logo.startswith("https://"):
                try:
                    why = picture(logo)
                    if why:
                        problems.append(f"logo: {why}")
                except Exception as e:  # noqa: BLE001
                    problems.append(f"logo: {e}")
        if problems:
            errors.append(sid or name)
            print(f"✗ {name or sid}: {'; '.join(problems)}")
            print(f"::error::{name or sid}: {'; '.join(problems)}")
        else:
            print(f"✓ {name}")
    good = len(stations) - len(errors) - len(warnings)
    print(f"\n{good} de {len(stations)} suenan; {len(warnings)} solo desde España; {len(errors)} mal")
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())
