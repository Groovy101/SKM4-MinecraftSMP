# bash tools/lab-sheet.sh FOLDER FROMms TOms COLUMNS WIDTH OUT.png : one sheet of the pictures of "tools/lab.sh frames", with their times in hundredths of a second. Needs ffmpeg.
set -e
cd "$1"; mkdir s_$$; i=0; a=; b=
for f in $(ls *.png | awk -F. -v a=$2 -v b=$3 '{n=$1+0; if(n>=a&&n<b) print $0}'); do cp $f s_$$/$(printf %05d $i).png; n=$((10#${f%.png})); [ -z "$a" ] && a=$n || { [ -z "$b" ] && b=$n; }; i=$((i+1)); done
r=$(( (i+$4-1)/$4 ))
ffmpeg -loglevel error -y -framerate 1 -i s_$$/%05d.png -vf "scale=$5:-1,drawtext=fontfile='C\:/Windows/Fonts/arialbd.ttf':text='%{eif\:($a+n*$((${b:-$a}-a)))/10\:d}':x=4:y=3:fontsize=15:fontcolor=yellow:borderw=2,tile=$4x$r:padding=2" -frames:v 1 $6; rm -rf s_$$
