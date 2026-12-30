#!/bin/bash
# Two rows of pictures: without a shader pack above, with one below.   tools/pair.sh NAME "outfit" "ticks" [night] ; SIZE, SUN, D
cd "$(dirname "$0")/.."; n=$1; for m in "van:" "new:-Dshader=comp"; do k=${m%%:*}; OUT=build/lab$n$k D="-Dsize=${SIZE:-400} -Dyaw=${YAW:-190} -Dsun=${SUN:-0.6} ${D:-} ${m#*:}" bash tools/lab.sh build/skin/steve.png build/adm $n$k "$2" "$3" $4 2>&1 | grep -v "WARN\|^Note" | head -5 & done; wait
cd build/adm && ffmpeg -y -v error -i ${n}van.png -i ${n}new.png -filter_complex "vstack=2,scale=${WIDE:-2000}:-1" $n.jpg; rm -rf ../lab${n}van* ../lab${n}new*
