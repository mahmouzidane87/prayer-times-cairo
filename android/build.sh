#!/usr/bin/env bash
# يبني APK. المتطلبات على أوبنتو:
#   sudo apt-get install aapt apksigner zipalign dalvik-exchange android-sdk-platform-23 openjdk-17-jdk-headless zip
# التوقيع: KEYSTORE=مسار KEYSTORE_PASS=كلمة السر (وإلا يُنشأ مفتاح تجريبي)
set -euo pipefail
cd "$(dirname "$0")"
JAR=/usr/lib/android-sdk/platforms/android-23/android.jar
VC=${VERSION_CODE:-1}
rm -rf build; mkdir -p build/classes build/assets
cp ../web/index.html ../web/privacy.html ../web/adhan_main.mp3 ../web/adhan_fajr.mp3 build/assets/
aapt2 compile --dir res -o build/res.zip
aapt2 link -I "$JAR" --manifest AndroidManifest.xml -A build/assets -0 .mp3 -o build/base.apk \
  --min-sdk-version 24 --target-sdk-version 33 --version-code "$VC" --version-name "1.$VC" build/res.zip
javac -nowarn -encoding utf-8 -source 8 -target 8 -bootclasspath "$JAR" -d build/classes $(find java -name '*.java')
dalvik-exchange --dex --min-sdk-version=24 --output=build/classes.dex build/classes
(cd build && zip -q base.apk classes.dex)
zipalign -f 4 build/base.apk build/aligned.apk
if [ -z "${KEYSTORE:-}" ]; then
  KEYSTORE=build/debug.p12; KEYSTORE_PASS=android
  keytool -genkeypair -keystore "$KEYSTORE" -storetype PKCS12 -storepass android -alias mawaqit -keyalg RSA -keysize 2048 -validity 10000 -dname CN=Debug
fi
export KEYSTORE_PASS
apksigner sign --ks "$KEYSTORE" --ks-pass env:KEYSTORE_PASS --ks-key-alias mawaqit --out build/mawaqit.apk build/aligned.apk
echo "build/mawaqit.apk"
