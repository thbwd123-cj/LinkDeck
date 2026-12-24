#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
export TC="${TC:-$PWD/.toolchain}"
LINKDECK_UNSIGNED_ONLY=1 python3 build.py --toolchain "$TC"
if ! test -f "$TC/json.jar";then
 curl -fsSL --retry 2 https://repo.maven.apache.org/maven2/org/json/json/20240303/json-20240303.jar -o "$TC/json.jar"
fi
bash tests/check22.sh
python3 tests/widget_apk.py "$TC/build-tools-36/android-16/aapt" build/aligned.apk
