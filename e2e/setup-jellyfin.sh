#!/usr/bin/env bash
# Starts a real Jellyfin server in Docker with a small generated music library, completes the
# startup wizard and creates a music library. Used by the end-to-end workflow.
set -euo pipefail

IMAGE="${JELLYFIN_IMAGE:-jellyfin/jellyfin:latest}"
MEDIA="$PWD/e2e/media/music"
USER_NAME="tester"
USER_PASS="sonora-e2e"
BASE="http://localhost:8096"
AUTH='MediaBrowser Client="e2e", Device="ci", DeviceId="sonora-e2e-setup", Version="1.0"'

mkdir -p "$MEDIA/Test Artist/Test Album" "$MEDIA/Test Artist/HiRes Album"
for i in 1 2 3; do
  ffmpeg -loglevel error -y -f lavfi -i "sine=frequency=$((300 + i * 110)):duration=240" \
    -ar 44100 -sample_fmt s16 -c:a flac \
    -metadata title="Track $i" -metadata artist="Test Artist" -metadata album_artist="Test Artist" \
    -metadata album="Test Album" -metadata track="$i" -metadata genre="Electronic" -metadata date=2024 \
    -metadata REPLAYGAIN_TRACK_GAIN="-4.50 dB" \
    "$MEDIA/Test Artist/Test Album/0$i Track $i.flac"
done
# Word-by-word (enhanced LRC) lyrics for Track 1
cat > "$MEDIA/Test Artist/Test Album/01 Track 1.lrc" <<'LRC'
[00:01.00]<00:01.00>Hola <00:02.00>mundo
[00:05.00]<00:05.00>Segunda <00:06.00>línea
[00:09.00]<00:09.00>Muy <00:09.40>largooo <00:12.00>ya <00:12.60>
[00:13.00]
[00:18.00]<00:18.00>Fin
LRC
# 24-bit / 96 kHz file to verify Hi-Res detection
ffmpeg -loglevel error -y -f lavfi -i "sine=frequency=880:duration=30" \
  -ar 96000 -sample_fmt s32 -bits_per_raw_sample 24 -c:a flac \
  -metadata title="HiRes Tone" -metadata artist="Test Artist" -metadata album_artist="Test Artist" \
  -metadata album="HiRes Album" -metadata track=1 -metadata genre="Electronic" -metadata date=2025 \
  "$MEDIA/Test Artist/HiRes Album/01 HiRes Tone.flac"

docker run -d --name jellyfin -p 8096:8096 -v "$PWD/e2e/media:/media:${MEDIA_MODE:-ro}" "$IMAGE"

echo "Waiting for Jellyfin…"
# On busy CI runners Jellyfin sometimes stalls during start-up: restart it once if needed.
for attempt in 1 2; do
  for i in $(seq 1 120); do
    if curl -sf -m 5 "$BASE/System/Info/Public" >/dev/null; then break 2; fi
    sleep 2
  done
  echo "Jellyfin did not start, restarting the container (attempt $attempt)"
  docker restart jellyfin
done
# Jellyfin 12 answers /System/Info/Public from a temporary "setup server" while it migrates
# the database, then restarts its web server: wait for the real server (wizard endpoints).
curl -s -m 5 "$BASE/System/Info/Public" || true; echo
# /System/Info/Public answers while the server is still finishing its start-up; the wizard
# endpoints may refuse requests for a few more seconds, so every call retries.
for i in $(seq 1 150); do
  if curl -sf -m 5 "$BASE/Startup/Configuration" -H "Authorization: $AUTH" >/dev/null; then echo "Jellyfin ready"; break; fi
  sleep 2
done

post() {
  curl -sS --fail-with-body --retry 15 --retry-all-errors --retry-delay 2 \
    -X POST -H "Authorization: $AUTH" -H "Content-Type: application/json" "$@"
}

post "$BASE/Startup/Configuration" -d '{"UICulture":"es-ES","MetadataCountryCode":"ES","PreferredMetadataLanguage":"es"}'
curl -sf -H "Authorization: $AUTH" "$BASE/Startup/User" >/dev/null || true
post "$BASE/Startup/User" -d "{\"Name\":\"$USER_NAME\",\"Password\":\"$USER_PASS\"}"
post "$BASE/Startup/RemoteAccess" -d '{"EnableRemoteAccess":true}'
post "$BASE/Startup/Complete"

TOKEN=$(post "$BASE/Users/AuthenticateByName" -d "{\"Username\":\"$USER_NAME\",\"Pw\":\"$USER_PASS\"}" | python3 -c 'import json,sys; print(json.load(sys.stdin)["AccessToken"])')
TAUTH="$AUTH, Token=\"$TOKEN\""

# `paths` query parameter + PathInfos body: accepted by Jellyfin 10.x and 12.x.
curl -sS --fail-with-body --retry 10 --retry-all-errors --retry-delay 2 -X POST -H "Authorization: $TAUTH" -H "Content-Type: application/json" \
  "$BASE/Library/VirtualFolders?name=Music&collectionType=music&paths=%2Fmedia%2Fmusic&refreshLibrary=true" \
  -d '{"LibraryOptions":{"PathInfos":[{"Path":"/media/music"}]}}'
echo "Libraries:"
curl -sS -H "Authorization: $TAUTH" "$BASE/Library/VirtualFolders"; echo
ls -laR "$MEDIA" | head -20
curl -sS -X POST -H "Authorization: $TAUTH" "$BASE/Library/Refresh" || true

echo "Waiting for the library scan…"
for i in $(seq 1 90); do
  COUNT=$(curl -sf -H "Authorization: $TAUTH" "$BASE/Items?recursive=true&includeItemTypes=Audio" | python3 -c 'import json,sys; print(json.load(sys.stdin)["TotalRecordCount"])' || echo 0)
  if [ "$COUNT" -ge 4 ]; then echo "Songs indexed: $COUNT"; break; fi
  if [ "$i" = 30 ]; then curl -sS -X POST -H "Authorization: $TAUTH" "$BASE/Library/Refresh" || true; fi
  sleep 3
done
if [ "${COUNT:-0}" -lt 4 ]; then echo "Library scan did not index the test files (count=${COUNT:-0})"; exit 1; fi

# "LAN" endpoint = TCP proxy on 8098 (the test can compare it with the direct "WAN" endpoint on 8096)
nohup socat TCP-LISTEN:8098,fork,reuseaddr TCP:localhost:8096 >/dev/null 2>&1 &
sleep 1
curl -sf "http://localhost:8098/System/Info/Public" >/dev/null && echo "LAN proxy ready"
