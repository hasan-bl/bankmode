#!/bin/bash
# Build script for مبدّل وضع البنك (com.hasan.bankmode)
# Needs: JDK 17, Android SDK platform android-37.0 + build-tools 37.0.0
# Shizuku jars: api, provider, aidl, shared (13.1.5) from Maven Central.
set -e
export JAVA_HOME=${JAVA_HOME:-/tmp/jdk}
PATH=$JAVA_HOME/bin:$PATH
SDK=${SDK:-/tmp/asdk}
BT=$SDK/build-tools/android-37.0
AJ=$SDK/platforms/android-37.0/android.jar
SHIZ=${SHIZ:-/tmp/shiz}
CP=$SHIZ/api/classes.jar:$SHIZ/provider/classes.jar:$SHIZ/aidl/classes.jar:$SHIZ/shared/classes.jar
KS=${KS:-/workspace/bankmode-keystore.jks}
KSPASS=${KSPASS:-bankmode2026}

rm -rf build && mkdir -p build/gen build/classes build/dex
$BT/aapt2 compile --dir res -o build/res.zip
$BT/aapt2 link -o build/base.apk -I $AJ --manifest AndroidManifest.xml -R build/res.zip \
  --java build/gen --min-sdk-version 26 --target-sdk-version 37 \
  --version-code 1 --version-name 1.0 --auto-add-overlay
javac -nowarn -encoding UTF-8 --release 8 -classpath "$AJ:$CP" -d build/classes \
  $(find src build/gen -name '*.java')
jar cf build/classes.jar -C build/classes .
$BT/d8 --lib $AJ --min-api 26 --output build/dex build/classes.jar \
  $SHIZ/api/classes.jar $SHIZ/provider/classes.jar $SHIZ/aidl/classes.jar $SHIZ/shared/classes.jar
cp build/base.apk build/unaligned.apk
(cd build && zip -q -j unaligned.apk dex/classes.dex)
$BT/zipalign -f -p 4 build/unaligned.apk build/aligned.apk
$BT/apksigner sign --ks $KS --ks-pass pass:$KSPASS --key-pass pass:$KSPASS \
  --out build/bankmode.apk build/aligned.apk
$BT/apksigner verify build/bankmode.apk && echo "SIGNED OK"
ls -l build/bankmode.apk && sha256sum build/bankmode.apk
