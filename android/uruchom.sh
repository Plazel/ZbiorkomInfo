#!/bin/bash
# Uruchamia program testowy rdzenia: ./uruchom.sh PorownajRozklady argumenty…  (bez zestawu Android SDK)
cd "$(dirname "$0")" || exit 1
K=$1; shift
gradle -q -PtylkoRdzen :core:testClasses 2>&1 | grep -v 'Picked up' 
CP=$(cat core/build/cp.txt 2>/dev/null); if [ -z "$CP" ] || [ core/build.gradle.kts -nt core/build/cp.txt ]; then gradle -q -PtylkoRdzen :core:wypiszKlasy 2>/dev/null | grep '\.jar' > core/build/cp.txt; CP=$(cat core/build/cp.txt); fi
exec java -Xmx3g -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp "$CP" "io.github.plazel.zbiorkominfo.core.${K}Kt" "$@" 2> >(grep -v 'Picked up' >&2)
