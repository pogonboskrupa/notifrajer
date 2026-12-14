#!/usr/bin/env bash
# Gradi potpisan APK bez Gradle-a. Treba: JDK, aapt, dx, zipalign, apksigner (Ubuntu: apt install aapt dalvik-exchange zipalign apksigner)
# i android.jar (npr. https://github.com/Sable/android-platforms, android-34/android.jar) u ANDROID_JAR.
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_JAR:=/tmp/apk/tools/android.jar}"
: "${KEYSTORE:=$HOME/spd-nedim-keystore.jks}"
: "${KS_PASS:=spdnedim}"
: "${VERSION_NAME:=1.12.1}"; : "${VERSION_CODE:=59}"
DX=/usr/lib/android-sdk/build-tools/debian/dx
rm -rf build assets && mkdir -p build/classes assets && cp ../index.html assets/index.html
javac -source 8 -target 8 -bootclasspath "$ANDROID_JAR" -d build/classes src/ba/spd/nedim/*.java 2>&1 | grep -v "^warning\|^Note\|^[0-9]* warning" || true
"$DX" --dex --output=build/classes.dex build/classes
aapt package -f -M AndroidManifest.xml -S res -A assets -I "$ANDROID_JAR" \
  --min-sdk-version 29 --target-sdk-version 33 --version-code "$VERSION_CODE" --version-name "$VERSION_NAME" -F build/unsigned.apk
(cd build && aapt add unsigned.apk classes.dex >/dev/null)
zipalign -f -p 4 build/unsigned.apk build/aligned.apk
if [ ! -f "$KEYSTORE" ]; then
  # U CI-ju nikad ne pravi novi ključ: APK potpisan drugim ključem se ne instalira preko stare verzije.
  [ -z "${CI:-}" ] || { echo "Ključ $KEYSTORE ne postoji (provjeri secret KEYSTORE_BASE64)" >&2; exit 1; }
  keytool -genkeypair -keystore "$KEYSTORE" -storepass "$KS_PASS" -keypass "$KS_PASS" -alias spd -keyalg RSA -keysize 2048 -validity 36500 -dname "CN=SPD Nedim"
fi
apksigner sign --ks "$KEYSTORE" --ks-pass "pass:$KS_PASS" --key-pass "pass:$KS_PASS" --out ../spd-nedim.apk build/aligned.apk
apksigner verify --print-certs ../spd-nedim.apk | head -3
printf '{"versionName":"%s","versionCode":%s,"apk":"spd-nedim.apk"}\n' "$VERSION_NAME" "$VERSION_CODE" > ../version.json
ls -la ../spd-nedim.apk ../version.json
