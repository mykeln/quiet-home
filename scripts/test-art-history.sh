#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
JDK="$PWD/.tools/jdk-17.0.20.1+1/Contents/Home"
"$JDK/bin/javac" -d .tools/rotation-tests launcher/app/src/main/java/org/myke/tv/ShuffleHistory.java tests/ShuffleHistoryTest.java
"$JDK/bin/java" -cp .tools/rotation-tests org.myke.tv.ShuffleHistoryTest
"$JDK/bin/javac" -d .tools/rotation-tests launcher/app/src/main/java/org/myke/tv/ViewingTrail.java tests/ViewingTrailTest.java
"$JDK/bin/java" -cp .tools/rotation-tests org.myke.tv.ViewingTrailTest
