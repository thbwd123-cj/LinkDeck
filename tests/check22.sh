#!/bin/bash
set -eu
cd "$(dirname "$0")/.."
tc=${TC:-../../tc}
export ANDROID_JAR="$tc/platform/android-36/android.jar" JSON_JAR="$tc/json.jar"
java -m jdk.compiler/com.sun.tools.javac.Main -encoding UTF-8 -cp build/classes -d build/classes tests/SceneChecks.java
java -cp build/classes cn.linkdeck.adb.SceneChecks
bash tests/regression_0210.sh
