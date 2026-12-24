#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_HOME:?Set ANDROID_HOME to the Android SDK directory}"
PLATFORM="${ANDROID_JAR:-$ANDROID_HOME/platforms/android-34/android.jar}"
BUILD_TOOLS="${BUILD_TOOLS_DIR:-$ANDROID_HOME/build-tools/34.0.0}"
BUILD=build
rm -rf "$BUILD"
mkdir -p "$BUILD"/{res,classes,dex}
"$BUILD_TOOLS/aapt2" compile --dir src/main/res -o "$BUILD/res/resources.zip"
"$BUILD_TOOLS/aapt2" link -I "$PLATFORM" --manifest src/main/AndroidManifest.xml \
  --min-sdk-version 26 --target-sdk-version 34 -o "$BUILD/unsigned.apk" "$BUILD/res/resources.zip"
if command -v javac >/dev/null; then
  javac --release 8 -encoding UTF-8 -classpath "$PLATFORM" -d "$BUILD/classes" $(find src/main/java -name '*.java' | sort)
elif [[ -n "${ECJ_JAR:-}" && -f "$ECJ_JAR" ]]; then
  java -jar "$ECJ_JAR" -1.8 -classpath "$PLATFORM" -encoding UTF-8 -d "$BUILD/classes" $(find src/main/java -name '*.java' | sort)
else
  echo 'Install a JDK (javac), or set ECJ_JAR to the Eclipse compiler jar.' >&2; exit 1
fi
"$BUILD_TOOLS/d8" --release --min-api 26 --lib "$PLATFORM" --output "$BUILD/dex" $(find "$BUILD/classes" -name '*.class')
(cd "$BUILD/dex" && zip -q -u ../unsigned.apk classes.dex)
"$BUILD_TOOLS/zipalign" -f -p 4 "$BUILD/unsigned.apk" "$BUILD/aligned.apk"
KEYSTORE_PATH="${KEYSTORE_PATH:-signing/debug.keystore}"
KEY_ALIAS="${KEY_ALIAS:-localforecast}"
if [[ ! -f "$KEYSTORE_PATH" ]]; then
  echo 'Missing signing keystore. Supply KEYSTORE_PATH or restore signing/debug.keystore privately.' >&2
  exit 1
fi
if [[ -z "${KEYSTORE_PASSWORD:-}" ]]; then
  if [[ ! -t 0 ]]; then
    echo 'Set KEYSTORE_PASSWORD in the environment for a noninteractive build.' >&2
    exit 1
  fi
  read -r -s -p 'Keystore password: ' KEYSTORE_PASSWORD
  echo
fi
KEY_PASSWORD="${KEY_PASSWORD:-$KEYSTORE_PASSWORD}"
export KEYSTORE_PASSWORD KEY_PASSWORD
"$BUILD_TOOLS/apksigner" sign --ks "$KEYSTORE_PATH" --ks-key-alias "$KEY_ALIAS" \
  --ks-pass env:KEYSTORE_PASSWORD --key-pass env:KEY_PASSWORD --out "$BUILD/LocalForecast.apk" "$BUILD/aligned.apk"
"$BUILD_TOOLS/apksigner" verify --verbose "$BUILD/LocalForecast.apk"
echo "Built: $PWD/$BUILD/LocalForecast.apk"
