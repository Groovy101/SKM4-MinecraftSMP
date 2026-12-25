#!/bin/bash
export JAVA_HOME="C:/Program Files/Java/jdk-21"
timeout 170 ./gradlew runServer --console=plain > build/left-$1.log 2>&1 </dev/null &
if [ $1 = old ]; then node tools/rcon.js 25678 probe <<'C'
forceload add 0 0
wait 1
setblock 5 -50 5 light[level=15]
setblock 8 -50 8 light[level=10]
summon armor_stand 0.5 -60 0.5 {HandItems:[{id:"minecraft:torch",count:1},{}]}
summon armor_stand 12.5 -60 0.5 {HandItems:[{id:"minecraft:soul_torch",count:1},{}]}
wait 3
execute if block 0 -60 0 light[level=10]
execute if block 12 -60 0 light[level=5]
execute if entity @e[type=marker]
stop
C
else node tools/rcon.js 25678 probe <<'C'
wait 3
execute if entity @e[type=armor_stand]
execute if block 0 -60 0 light
execute if block 0 -59 0 light
execute if block 12 -60 0 light
execute if entity @e[type=marker]
execute if block 5 -50 5 light[level=15]
execute if block 8 -50 8 light[level=10]
stop
C
fi
wait
grep -h "Exception\|\[SKM4 Light\]" build/left-$1.log | head -5
