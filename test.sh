#!/bin/bash
# Compile the app and run the phone logic checks. Needs the same variables as build.sh.
set -eu
cd "$(dirname "$0")"
: "${DOBBY_DEPS:?}" "${JAVA_HOME:?}"
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
cp=$(ls "$DOBBY_DEPS"/{lm,legacy}/classes.jar "$DOBBY_DEPS"/kotlin*.jar "$DOBBY_DEPS"/gson.jar "$DOBBY_DEPS"/sdk/android-35/android.jar | paste -sd: -)
"$JAVA_HOME/bin/java" -jar "$DOBBY_DEPS/ecj.jar" -8 -proc:none -encoding UTF-8 -nowarn -cp "$cp" -d "$out" src/*.java tests/java/*.java
"$JAVA_HOME/bin/java" -cp "$out:$cp" app.uprex.dobby.LogicTest
