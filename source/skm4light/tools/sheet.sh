#!/bin/bash
# sheet.sh <dir> <out> <names...>: joins pictures, three in a row
d=$1; o=$2; shift 2; n=$#; a=(); f=""; l=""; i=0
for x in "$@"; do a+=(-i "$d/look-$x.png"); f+="[$i:v]scale=640:360[s$i];"; l+="$((i%3*640))_$((i/3*360))|"; i=$((i+1)); done
for ((k=0;k<n;k++)); do f+="[s$k]"; done
ffmpeg -v error -y "${a[@]}" -filter_complex "${f}xstack=inputs=$n:layout=${l%|}:fill=black" -frames:v 1 "$o" </dev/null
