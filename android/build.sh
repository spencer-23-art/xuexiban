#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
export PATH="$ANDROID_HOME/build-tools/35.0.0:$PATH"
jarfile="$ANDROID_HOME/platforms/android-35/android.jar"
[[ "$CHILD_TOKEN" =~ ^[0-9a-f]{64}$ ]]
umask 077
mkdir -p build/classes build/dex
printf 'package top.alphaazure.tutor; final class Room { static final String URL = "https://alphaazure.top/tutor/#%s"; }\n' "$CHILD_TOKEN" > build/Room.java
printf %s "$KEYSTORE_B64" | base64 -d > build/board.jks
unset CHILD_TOKEN KEYSTORE_B64
aapt2 compile --dir res -o build/resources.zip
aapt2 link -I "$jarfile" --manifest AndroidManifest.xml --version-code "$GITHUB_RUN_NUMBER" --version-name "1.0.$GITHUB_RUN_NUMBER" -o build/unsigned.apk build/resources.zip
javac --release 11 -encoding UTF-8 -classpath "$jarfile" -d build/classes src/*.java build/Room.java
jar cf build/classes.jar -C build/classes .
d8 --lib "$jarfile" --min-api 26 --output build/dex build/classes.jar
(cd build/dex && zip -q ../unsigned.apk classes*.dex)
zipalign -p 4 build/unsigned.apk build/aligned.apk
apksigner sign --ks build/board.jks --ks-key-alias tutor --ks-pass env:SIGN_PASSWORD --key-pass env:SIGN_PASSWORD --out build/board.apk build/aligned.apk
apksigner verify --verbose --print-certs build/board.apk
sha256sum build/board.apk
openssl enc -aes-256-cbc -salt -pbkdf2 -iter 250000 -md sha256 -in build/board.apk -out build/board.apk.enc -pass env:ARTIFACT_PASSWORD
