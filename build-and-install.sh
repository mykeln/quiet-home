#!/bin/sh
set -eu
cd "$(dirname "$0")"
export JAVA_HOME="$PWD/.tools/jdk-17.0.20.1+1/Contents/Home"
.venv/bin/python scripts/build_art_catalog.py
.tools/gradle-8.9/bin/gradle -p launcher assembleDebug --console=plain
.venv/bin/python scripts/install.py
