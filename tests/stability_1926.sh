#!/bin/bash
cd "$(dirname "$0")/.." || exit 1
set -e
mkdir -p build/test-classes
cp -r build/classes/* build/test-classes/
cases="KeyQueue Keepalive TvKeyboard VoiceCommand DiscoveryIndex RemoteRoute TouchPad HoldRepeater Stability"
src="tests/ClientIntegration.java"
for c in $cases;do src="$src tests/${c}Checks.java";done
java -m jdk.compiler/com.sun.tools.javac.Main -encoding UTF-8 -cp build/classes -d build/test-classes $src
for c in $cases;do java -cp build/test-classes cn.linkdeck.adb.${c}Checks; done
python tests/fake_adb_test.py
