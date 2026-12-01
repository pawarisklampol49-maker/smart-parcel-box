#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

SDK=${ANDROID_HOME:-$HOME/Android/Sdk}
# d8 from build-tools 34 crashes on JDK 27 class files, 37 handles them.
BT=$SDK/build-tools/${BUILD_TOOLS:-37.0.0}
AJ=$SDK/platforms/android-34/android.jar
PAHO_VERSION=1.2.5
PAHO_SHA256=59914287adac506a28d5e8172eed262a22605f3df4d426b9d92f41dae2448185
PAHO=libs/org.eclipse.paho.client.mqttv3-$PAHO_VERSION.jar

if [ ! -f "$PAHO" ]; then
  mkdir -p libs
  curl -fsSL -o "$PAHO" "https://repo1.maven.org/maven2/org/eclipse/paho/org.eclipse.paho.client.mqttv3/$PAHO_VERSION/org.eclipse.paho.client.mqttv3-$PAHO_VERSION.jar"
fi
echo "$PAHO_SHA256  $PAHO" | sha256sum -c --quiet

if [ ! -f debug.keystore ]; then
  keytool -genkeypair -keystore debug.keystore -storepass android -keypass android \
    -alias parcelbox -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Parcel Box Debug"
fi

rm -rf build
mkdir -p build/classes build/dex build/gen

"$BT/aapt2" compile --dir res -o build/res.zip
"$BT/aapt2" link -o build/res.apk --manifest AndroidManifest.xml -I "$AJ" \
  --min-sdk-version 29 --target-sdk-version 34 --version-code 3 --version-name 1.2 \
  --java build/gen build/res.zip
javac --release 17 -Xlint:-options -cp "$AJ:$PAHO" -d build/classes \
  src/com/parcelbox/owner/*.java build/gen/com/parcelbox/owner/R.java
javac --release 17 -Xlint:-options -cp build/classes -d build/test test/*.java
java -cp build/classes:build/test com.parcelbox.owner.HeroCheck
java -cp build/classes:build/test com.parcelbox.owner.FillCheck
"$BT/d8" --min-api 29 --lib "$AJ" --output build/dex $(find build/classes -name '*.class') "$PAHO"

cp build/res.apk build/unaligned.apk
# Paho loads its message bundles and network modules (ServiceLoader) as classpath resources, which d8 drops.
mkdir build/res
(cd build/res && jar xf "../../$PAHO" org/eclipse/paho/client/mqttv3/internal/nls META-INF/services)
jar uf build/unaligned.apk -C build/dex classes.dex -C build/res org -C build/res META-INF
"$BT/zipalign" -f -p 4 build/unaligned.apk build/aligned.apk
"$BT/apksigner" sign --ks debug.keystore --ks-pass pass:android --key-pass pass:android \
  --out build/parcelbox.apk build/aligned.apk
echo "built android/build/parcelbox.apk"
