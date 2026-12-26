#!/bin/bash
set -eu
cd "$(dirname "$0")"
export JAVA_HOME="${JAVA_HOME:-/Applications/Android Studio.app/Contents/jbr/Contents/Home}"
sdk="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
export PATH="$JAVA_HOME/bin:$sdk/build-tools/36.0.0:$PATH"
jar="$sdk/platforms/android-35/android.jar"
work=$(mktemp -d)
mkdir -p "$work/classes" build
aapt2 compile --dir app/src/main/res -o "$work/res.zip"
sed 's/<manifest /<manifest package="eg.cairo.tilawa" /' app/src/main/AndroidManifest.xml > "$work/AndroidManifest.xml"
aapt2 link -A app/src/main/assets -I "$jar" --manifest "$work/AndroidManifest.xml" --min-sdk-version 26 --target-sdk-version 35 --version-code 4 --version-name 4.0 --java "$work" -o "$work/base.apk" "$work/res.zip"
javac -encoding UTF-8 -source 8 -target 8 -bootclasspath "$jar:$sdk/build-tools/36.0.0/core-lambda-stubs.jar" -d "$work/classes" app/src/main/java/eg/cairo/tilawa/*.java "$work/eg/cairo/tilawa/R.java"
(cd "$work" && jar cf code.jar -C classes . && d8 --lib "$jar" --min-api 26 code.jar && zip -q base.apk classes.dex)
zipalign -f 4 "$work/base.apk" "$work/app.apk"
if [ ! -f debug.jks ]; then
 keytool -genkeypair -keystore debug.jks -storepass android -keypass android -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 -dname 'CN=Android Debug'
fi
apksigner sign --ks debug.jks --ks-pass pass:android --out build/CairoRadio.apk "$work/app.apk"
apksigner verify --verbose build/CairoRadio.apk
