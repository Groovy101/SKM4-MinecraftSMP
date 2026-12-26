#!/bin/bash
# bench/first.sh: makes the animation of Drippy's first window (16 s, 30 pictures a second, 256 colours, 960 x 540) as bench/out/loading.apng.
# It starts where the clock of the show is at 32 s: Menu.java goes on from there. All cloth hangs still in it, else Drippy needs far more memory.
cd "$(dirname "$0")/.."; bash bench/run.sh -c still size:960x540 cut:LOADING clock:32 over:first loop:first,30,16 || exit 1
cd bench/out; ffmpeg -y -v error -i first.apng -vf palettegen=stats_mode=full:reserve_transparent=0 pal.png; ffmpeg -y -v error -i first.apng -i pal.png -lavfi "paletteuse=dither=bayer:bayer_scale=4" -plays 0 -pred mixed -f apng loading.apng; ls -la loading.apng
