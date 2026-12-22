#!/bin/bash
set -eu
cd "$(dirname "$0")"
: "${DOBBY_DEPS:?Directory holding the Android tools and unpacked AARs}"
: "${JAVA_HOME:?JDK 17 required}"
export PATH="$JAVA_HOME/bin:$DOBBY_DEPS/android-15:$PATH"
android="$DOBBY_DEPS/sdk/android-35/android.jar"
libs=("$DOBBY_DEPS"/{lm,legacy}/classes.jar "$DOBBY_DEPS"/kotlin-*.jar "$DOBBY_DEPS"/kotlinx-*.jar "$DOBBY_DEPS/gson.jar")
classpath=$(IFS=:; echo "${libs[*]}")
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
mkdir -p "$out/classes" "$out/lib/arm64-v8a"
java -jar "$DOBBY_DEPS/ecj.jar" -8 -proc:none -encoding UTF-8 -cp "$android:$classpath" -d "$out/classes" src/*.java
jar cf "$out/app.jar" -C "$out/classes" .
java -cp "$DOBBY_DEPS/r8.jar" com.android.tools.r8.D8 --min-api 30 --lib "$android" --output "$out" "$out/app.jar" "${libs[@]}"
aapt2 compile --dir res -o "$out/res.zip"
aapt2 link -I "$android" -A assets --manifest AndroidManifest.xml -o "$out/base.apk" "$out/res.zip"
cp "$DOBBY_DEPS"/{lm,legacy}/jni/arm64-v8a/*.so "$out/lib/arm64-v8a/"
(cd "$out" && zip -q base.apk classes*.dex lib/arm64-v8a/*.so)
zipalign -f 4 "$out/base.apk" "$out/aligned.apk"
key="$HOME/.android/dobby-local.jks"
mkdir -p "$HOME/.android"
if [ ! -f "$key" ]; then
    (umask 077
    keytool -genkeypair -keystore "$key" -alias dobby -keyalg RSA -validity 3650 -dname CN=Dobby -storepass android -keypass android)
fi
apksigner sign --ks "$key" --ks-pass pass:android --out Dobby.apk "$out/aligned.apk"
apksigner verify Dobby.apk
