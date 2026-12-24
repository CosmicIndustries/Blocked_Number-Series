#!/usr/bin/env bash
# Build and test NumberBlock without Gradle or the Google SDK download.
#   ./build.sh test   -> compile and run the plain-Java tests against the repo's rule files
#   ./build.sh apk    -> test, then build a signed APK in build/NumberBlock.apk
# Needs: JDK 17+, and for apk: apt install aapt dalvik-exchange zipalign apksigner android-sdk-platform-23
# Env:
#   ANDROID_ALL_JAR  Robolectric android-all jar (API 30+) used only as a compile classpath, e.g.
#                    https://repo1.maven.org/maven2/org/robolectric/android-all/11-robolectric-6757853/
#   ANDROID_JAR      platform android.jar for aapt (default /usr/lib/android-sdk/platforms/android-23/android.jar)
#   KEYSTORE, KS_PASS  signing key (keep it private; never commit it). Same key = updates install over the old app.
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_ALL_JAR:?set ANDROID_ALL_JAR}"
ANDROID_JAR="${ANDROID_JAR:-/usr/lib/android-sdk/platforms/android-23/android.jar}"
rm -rf build && mkdir -p build/classes build/test-classes build/apk/assets
SRC=$(find src -name '*.java')
javac -nowarn --release 8 -cp "$ANDROID_ALL_JAR" -d build/classes $SRC
javac -nowarn --release 8 -cp "$ANDROID_ALL_JAR:build/classes" -d build/test-classes test/*.java
java -cp "$ANDROID_ALL_JAR:build/classes:build/test-classes" com.cosmicindustries.numberblock.MatcherTest ..
[ "${1:-test}" = apk ] || exit 0
: "${KEYSTORE:?set KEYSTORE}" ; : "${KS_PASS:?set KS_PASS}"
cp ../blocked_numbers.json ../nanp_area_codes.json build/apk/assets/
dalvik-exchange --dex --min-sdk-version=26 --output=build/apk/classes.dex build/classes
aapt package -f -0 arsc -M AndroidManifest.xml -S res -I "$ANDROID_JAR" -A build/apk/assets -F build/unsigned.apk
(cd build/apk && aapt add -0 arsc ../unsigned.apk classes.dex >/dev/null)
zipalign -f -p 4 build/unsigned.apk build/aligned.apk
apksigner sign --ks "$KEYSTORE" --ks-pass "pass:$KS_PASS" --out build/NumberBlock.apk build/aligned.apk
apksigner verify --print-certs build/NumberBlock.apk | head -3
echo "built build/NumberBlock.apk"
