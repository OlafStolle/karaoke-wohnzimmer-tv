#!/usr/bin/env bash
set -euo pipefail
umask 077
cd "$(dirname "$0")"
root=$PWD
sdk=${ANDROID_HOME:?Set ANDROID_HOME to the Android SDK directory}
bt="$sdk/build-tools/${BUILD_TOOLS_VERSION:-36.1.0}"
jar=${ANDROID_JAR:-$sdk/platforms/android-34/android.jar}
[[ -r "$jar" ]] || { echo "Missing Android platform: $jar" >&2; exit 1; }
mkdir -p build/deps
out=$(mktemp -d "$root/build/run.XXXXXXXX")
deps=$root/build/deps
central=https://repo.maven.apache.org/maven2

fetch() {
  local file="$deps/$1"
  if [[ ! -f "$file" ]]; then
    curl --proto '=https' --proto-redir '=https' -fsSL --retry 2 "$2" -o "$out/$1"
    echo "$3  $out/$1" | sha256sum -c -
    mv "$out/$1" "$file"
  else
    echo "$3  $file" | sha256sum -c -
  fi
}

if [[ ${1:-} == test ]]; then
  fetch json-20231013.jar "$central/org/json/json/20231013/json-20231013.jar" 0f18192df289114e17aa1a0d0a7f8372cc9f5c7e4f7e39adcf8906fe714fa7d3
  cp="$deps/json-20231013.jar:$jar"
  javac --release 8 -encoding UTF-8 -cp "$cp" -d "$out" tests/*.java app/{Lang,Meta,Profiles}.java
  java -cp "$out:$cp" app.karaoke.wohnzimmer.Home
  exit
fi
[[ $# == 0 ]] || { echo 'Usage: ./build.sh [test]' >&2; exit 2; }
[[ -x "$bt/aapt" ]] || { echo "Missing Android build tools: $bt" >&2; exit 1; }

encoder=https://jitpack.io/com/github/pedroSG94/RootEncoder
fetch common.aar "$encoder/common/2.6.1/common-2.6.1.aar" 51d7ae5ea8b66259a6df66b844e3a819f402d2468998198bd427c4f0a35b9ec4
fetch rtmp.aar "$encoder/rtmp/2.6.1/rtmp-2.6.1.aar" e7cc1f691d38f30a8d7c9cbd7ab701811be9caf9d300fc3f2e348b44035b492d
fetch qr.jar "$central/com/google/zxing/core/3.5.3/core-3.5.3.jar" 8d8064c1636fdaef7189dd9055c7d59950a8940a12f2293956446ec3c109fd82
fetch annotation-jvm-1.7.0.jar https://dl.google.com/dl/android/maven2/androidx/annotation/annotation-jvm/1.7.0/annotation-jvm-1.7.0.jar e36b8e4b8393a4adc74e3d4ab22ad5a36396f0cea2e40b5734eae14937dfd224
fetch kotlin-stdlib-2.1.20.jar "$central/org/jetbrains/kotlin/kotlin-stdlib/2.1.20/kotlin-stdlib-2.1.20.jar" 1bcc74e8ce84e2c25eaafde10f1248349cce3062b6e36978cbeec610db1e930a
fetch kotlinx-coroutines-android-1.10.2.jar "$central/org/jetbrains/kotlinx/kotlinx-coroutines-android/1.10.2/kotlinx-coroutines-android-1.10.2.jar" e713f1f874244115a07571065cffa0f24f5e78300e9720fea16de3af1d75fd41
fetch kotlinx-coroutines-core-jvm-1.10.2.jar "$central/org/jetbrains/kotlinx/kotlinx-coroutines-core-jvm/1.10.2/kotlinx-coroutines-core-jvm-1.10.2.jar" 5ca175b38df331fd64155b35cd8cae1251fa9ee369709b36d42e0a288ccce3fd

mkdir "$out/lib" "$out/classes"
for lib in common rtmp; do
  unzip -p "$deps/$lib.aar" classes.jar > "$out/lib/$lib.jar"
done
cp "$deps"/{qr,annotation-jvm-1.7.0,kotlin-stdlib-2.1.20,kotlinx-coroutines-android-1.10.2,kotlinx-coroutines-core-jvm-1.10.2}.jar "$out/lib/"
"$bt/aapt" package -f -M app/AndroidManifest.xml -S app/res -I "$jar" -F "$out/app.apk"
javac --release 8 -encoding UTF-8 -cp "$jar:$out/lib/*" -d "$out/classes" app/*.java
cd "$out"
"$bt/d8" --min-api 28 --lib "$jar" --output . classes/app/karaoke/wohnzimmer/*.class lib/*.jar
unzip -q lib/kotlinx-coroutines-android-*.jar 'META-INF/services/*'
"$bt/aapt" add app.apk classes*.dex META-INF/services/*
"$bt/zipalign" -f 4 app.apk aligned.apk
key=$root/build/debug.p12
pass=$root/build/debug.pass
if [[ ! -f "$key" ]]; then
  openssl rand -hex 24 > "$pass"
  keytool -genkeypair -alias debug -keyalg RSA -keysize 2048 -validity 3650 \
    -storetype PKCS12 -keystore "$key" -storepass:file "$pass" -dname "CN=Android Debug"
fi
apk=$root/build/karaoke-debug.apk
"$bt/apksigner" sign --v4-signing-enabled false --ks "$key" --ks-pass "file:$pass" --out "$apk" aligned.apk
"$bt/apksigner" verify "$apk"
echo "Verified $apk"
