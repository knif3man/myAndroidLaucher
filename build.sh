#!/usr/bin/env bash
set -e
SDK=${ANDROID_HOME:-$HOME/.android-sdk}
[ -x "$SDK/build-tools/34.0.0/aapt2" ] || SDK=$HOME/.android-sdk
BT=$SDK/build-tools/34.0.0
cd "$(dirname "$0")"
rm -rf out gen dex res.zip base.apk unsigned.apk pclauncher.apk
mkdir -p out gen dex
$BT/aapt2 compile --dir res -o res.zip
$BT/aapt2 link -o base.apk -I $SDK/platforms/android-34/android.jar \
  --manifest AndroidManifest.xml -A assets --java gen \
  --min-sdk-version 21 --target-sdk-version 34 res.zip
javac --release 11 -cp $SDK/platforms/android-34/android.jar -d out $(find src gen -name '*.java')
$BT/d8 --lib $SDK/platforms/android-34/android.jar --min-api 21 --output dex $(find out -name '*.class')
python3 - <<'PY'
import zipfile, shutil
shutil.copy('base.apk','unsigned.apk')
z=zipfile.ZipFile('unsigned.apk','a'); z.write('dex/classes.dex','classes.dex'); z.close()
PY
$BT/apksigner sign --ks debug.keystore --ks-pass pass:android \
  --key-pass pass:android --out pclauncher.apk unsigned.apk
echo "OK: pclauncher.apk"
