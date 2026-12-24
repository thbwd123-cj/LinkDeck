#!/bin/bash
set -e
cd "$(dirname "$0")/.."
bash tests/stability_1926.sh
cp="build/test-classes:${JSON_JAR:?org.json jar required}:${ANDROID_JAR:?android.jar required}"
java -m jdk.compiler/com.sun.tools.javac.Main -encoding UTF-8 -cp "$cp" -d build/test-classes tests/{Widget21,GitHubAppRelease,IrCodes,WifiIpv4,ConnectionAddress,SubnetAddresses,Palette,Connection,LegacyShell,ShellTimeout,AdbIdentityRecovery,ApkTransfer}Checks.java
for name in Widget21 GitHubAppRelease IrCodes WifiIpv4 ConnectionAddress SubnetAddresses Palette AdbIdentityRecovery ApkTransfer;do
  java -cp "$cp" cn.linkdeck.adb.${name}Checks
done
python tests/connection_test.py
python tests/legacy_shell_test.py
python tests/shell_timeout_test.py
