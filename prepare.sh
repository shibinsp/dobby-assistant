#!/bin/bash
# Build dependencies for macOS arm64. Provide a JDK 17 installation via JAVA_HOME.
set -eu
: "${DOBBY_DEPS:?Set DOBBY_DEPS to a build cache directory}"
mkdir -p "$DOBBY_DEPS"
cd "$DOBBY_DEPS"
function fetch_dependency() {
    if [ ! -f "$1" ]; then
        curl -fsSL --retry 3 "$2" -o "$1.part"
        mv "$1.part" "$1"
    fi
}
google=https://dl.google.com/dl/android/maven2
central=https://repo.maven.apache.org/maven2
fetch_dependency platform.zip https://dl.google.com/android/repository/platform-35_r02.zip
fetch_dependency tools.zip https://dl.google.com/android/repository/build-tools_r35_macosx.zip
fetch_dependency lm.aar "$google/com/google/ai/edge/litertlm/litertlm-android/0.17.1/litertlm-android-0.17.1.aar"
fetch_dependency legacy.aar https://github.com/k2-fsa/sherpa-onnx/releases/download/v1.12.23/sherpa-onnx-1.12.23.aar
fetch_dependency r8.jar "$google/com/android/tools/r8/9.6.3/r8-9.6.3.jar"
fetch_dependency ecj.jar "$central/org/eclipse/jdt/ecj/3.40.0/ecj-3.40.0.jar"
fetch_dependency gson.jar "$central/com/google/code/gson/gson/2.14.0/gson-2.14.0.jar"
for dep in kotlin-stdlib kotlin-reflect; do
    fetch_dependency "$dep.jar" "$central/org/jetbrains/kotlin/$dep/2.4.0/$dep-2.4.0.jar"
done
for dep in kotlinx-coroutines-android kotlinx-coroutines-core-jvm; do
    fetch_dependency "$dep.jar" "$central/org/jetbrains/kotlinx/$dep/1.11.0/$dep-1.11.0.jar"
done
unzip -qo platform.zip '*/android.jar' -d sdk
unzip -qo tools.zip
for dep in lm legacy; do
    unzip -qo "$dep.aar" 'jni/arm64-v8a/*' classes.jar -d "$dep"
done
