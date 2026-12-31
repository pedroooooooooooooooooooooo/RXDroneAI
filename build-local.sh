#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_HOME:?Defina ANDROID_HOME para o SDK Android}"
b="${BUILD_TOOLS:-$ANDROID_HOME/build-tools/35.0.0}"
p="$ANDROID_HOME/platforms/android-35/android.jar"
a=app/src/main
out="$PWD/RXDroneAI-FPV-0.9.3.apk"
d=$(mktemp -d);trap 'rm -rf "$d"' EXIT
mkdir -p "$d"/{java,gen,dex,lib}
for ar in tools/*.aar; do unzip -p "$ar" classes.jar > "$d/$(basename "$ar").jar"; done
unzip -qo tools/litert.aar 'jni/arm64-v8a/*' 'jni/x86_64/*' -d "$d"
cp -r "$d"/jni/* "$d/lib/"
"$b/aapt2" compile --dir "$a/res" -o "$d/res.zip"
sed 's/<manifest /<manifest package="br.jp.rxfpv" /' "$a/AndroidManifest.xml" > "$d/AndroidManifest.xml"
"$b/aapt2" link -I "$p" -o "$d/base.apk" --manifest "$d/AndroidManifest.xml" -A "$a/assets" --java "$d/gen" "$d/res.zip"
java com.sun.tools.javac.Main -encoding UTF-8 -source 8 -target 8 -Xlint:-options -bootclasspath "$b/core-lambda-stubs.jar:$p" -cp "$d/litert.aar.jar:$d/litert-api.aar.jar" -d "$d/java" $(find "$a/java" "$d/gen" -name '*.java')
(cd "$d/java"; zip -qr ../src.jar .)
"$b/d8" --min-api 26 --lib "$p" --output "$d/dex" "$d"/*.jar
(cd "$d";cp base.apk all.apk;zip -q -j all.apk dex/classes*.dex;zip -q -r all.apk lib/)
"$b/zipalign" -f -P 16 4 "$d/all.apk" "$d/aligned.apk"
key="${RX_TEST_KEY:-$HOME/.android/rxfpv-test.jks}"
export RX_KEY_PASSWORD="${RX_KEY_PASSWORD:-android}"
if [ ! -e "$key" ]; then
    mkdir -p "$(dirname "$key")"
    (umask 077
     keytool -genkeypair -keystore "$key" -storepass:env RX_KEY_PASSWORD -keypass:env RX_KEY_PASSWORD \
         -alias debug -keyalg RSA -keysize 3072 -validity 7300 -dname 'CN=RX FPV Development')
fi
"$b/apksigner" sign --ks "$key" --ks-pass env:RX_KEY_PASSWORD --out "$out" "$d/aligned.apk"
"$b/apksigner" verify --verbose --print-certs "$out"
