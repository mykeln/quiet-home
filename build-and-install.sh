#!/bin/sh
set -eu
cd "$(dirname "$0")"
export JAVA_HOME="$PWD/.tools/jdk-17.0.20.1+1/Contents/Home"
.venv/bin/python scripts/build_art_catalog.py
swiftc -O scripts/encode_art_4k.swift -o .tools/encode_art_4k
.tools/encode_art_4k launcher/app/src/main/assets/art/catalog.json art-curation/images art-4k --pattern
.tools/encode_art_4k launcher/app/src/main/assets/art/catalog.json art-curation/images art-4k
.tools/gradle-8.9/bin/gradle -p launcher assembleDebug --console=plain
.venv/bin/python scripts/install.py
.venv/bin/python scripts/push_art_4k.py
