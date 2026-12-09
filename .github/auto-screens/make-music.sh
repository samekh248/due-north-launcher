#!/usr/bin/env bash
# Makes a small, made-up music library: 4 albums by 3 artists, 3 songs each,
# with a cover per album. Short sine tones, so files stay tiny.
set -euo pipefail
out="$1"; mkdir -p "$out"
make_album() { # artist, album, colour1, colour2, year, titles...
  local artist="$1" album="$2" c0="$3" c1="$4" year="$5"; shift 5
  local cover="$out/cover-${album// /_}.png"
  ffmpeg -loglevel error -y -f lavfi -i "gradients=s=600x600:c0=$c0:c1=$c1:x0=0:y0=0:x1=600:y1=600:d=1" -frames:v 1 "$cover"
  local n=1
  for title in "$@"; do
    local f="$out/$(echo "$artist-$album-$n" | tr -c "A-Za-z0-9-" "_").mp3"
    ffmpeg -loglevel error -y -f lavfi -i "sine=frequency=$((220 + n * 110)):duration=200" -i "$cover" \
      -map 0:a -map 1:v -c:a libmp3lame -b:a 64k -c:v png -disposition:v attached_pic -id3v2_version 3 \
      -metadata title="$title" -metadata artist="$artist" -metadata album_artist="$artist" \
      -metadata album="$album" -metadata track="$n" -metadata date="$year" "$f"
    n=$((n + 1))
  done
}
make_album "Harbor & Pine" "Low Tide Lights" "0x1f4e79" "0x8fd3ff" 2021 "Salt Air" "Lantern Row" "Breakwater"
make_album "Harbor & Pine" "North Fields" "0x2e5a2e" "0xc9e7a7" 2023 "Field Notes" "Long Way Home" "Pine Smoke"
make_album "Mara Vell" "Glass Weather" "0x5b2a86" "0xf2a7ff" 2022 "Glass Weather" "Static Bloom" "Overpass"
make_album "The Quiet Engines" "Night Drive Radio" "0x7a2e12" "0xffc27a" 2020 "Mile Marker" "Neon Diner" "Road Trip"
ls "$out"
