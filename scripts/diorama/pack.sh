#!/usr/bin/env bash
# SPDX-License-Identifier: MPL-2.0
# Run from CampusKit root. Dependencies: Blender 4.3, ImageMagick, C++17.
set -euo pipefail
work="${1:-$(mktemp -d)}"
target=client/android/res/drawable-nodpi
for batch in heroes pads campus; do
    blender -b --python-exit-code 1 -P scripts/diorama/"$batch".py -- "$work"
done
g++ -O3 -fopenmp scripts/diorama/sky.cpp -o "$work/clouds"
"$work/clouds" "$work"
for sky in "$work"/sky?.ppm; do
    convert "$sky" -quality 90 "$target/jump_$(basename "$sky" .ppm).webp"
done
for hero in pawn ivory robot; do
    montage "$work"/"$hero"??.png -background none -geometry +0+0 -tile 5x4 -quality 90 "$target/jump_$hero.webp"
done
for hero in pawn ivory robot; do
    montage "$work"/flip"$hero"??.png -background none -geometry +0+0 -tile 4x4 -quality 87 "$target/jump_flip_$hero.webp"
done
for pad in "$work"/pad??.png; do
    convert "$pad" -quality 91 "$target/jump_pad_${pad: -6:2}.webp"
done
for isle in "$work"/district?.png "$work"/isle?.png; do
    convert "$isle" -quality 90 "$target/jump_$(basename "$isle" .png).webp"
done
