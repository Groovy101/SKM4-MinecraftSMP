#!/bin/bash
# Three pictures side by side: without a shader pack, with one as it was before, with one now.   tools/shade.sh NAME "outfit;outfit" "ticks" [night] ; D: more for java
cd "$(dirname "$0")/.."; n=$1; for m in "van:" "old:-Dshader=old" "new:-Dshader=comp"; do k=${m%%:*}; OUT=build/lab$n$k D="-Dsize=${SIZE:-300} -Dyaw=190 -Dsun=${SUN:-0.35} ${D:-} ${m#*:}" bash tools/lab.sh build/skin/steve.png build/adm $n$k "$2" "$3" $4 2>&1 | grep -v "WARN\|^Note" | head -5 & done; wait
cd build/adm && ffmpeg -y -v error -i ${n}van.png -i ${n}old.png -i ${n}new.png -filter_complex "hstack=3,scale=${WIDE:-2160}:-1" $n.jpg; rm -rf ../lab${n}van* ../lab${n}old* ../lab${n}new*
