#!/bin/sh
# Unit tests and release build. Usage: tools/build.sh [gradle tasks]. MODULE=recorder builds the app for testers instead of MiHub.
# With a computer name in private/build_host the work happens there over ssh. The key stays here: only the finished app is signed on this computer.
# The other computer needs ~/mihub with gradle-9.4.1/ and sdk/ (platform 37.0, build tools 37.0.0), and JDK 21.
cd "$(dirname "$0")/.." || exit 1
m=${MODULE:-app}
tasks=${*:-:$m:testDebugUnitTest :$m:assembleRelease}
out=module/$m/build/outputs/apk/release
show() { grep -E "error:|FAILED|^BUILD|^ERROR|^e:|warning: \[|AssertionError|Exception at" -A2 module/build.log | head -60; }
if [ ! -f private/build_host ]; then
  export JAVA_HOME="${JAVA_HOME_21:-/c/Program Files/Eclipse Adoptium/jdk-21.0.13.9-hotspot}"
  (cd module && ../tools/gradle-9.4.1/bin/gradle --console=plain --priority low --max-workers 2 --build-cache $tasks > build.log 2>&1); r=$?
  show; exit $r
fi
host=$(cat private/build_host)
tar -cf - --exclude=build --exclude=.gradle --exclude=local.properties --exclude='*.log' module | ssh -o BatchMode=yes "$host" "
  cd ~/mihub/src && find . -type f -not -path '*/build/*' -not -path '*/.gradle/*' -delete; tar -xf - && cd module && echo sdk.dir=\$HOME/mihub/sdk > local.properties &&
  JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 nice -n 15 ~/mihub/gradle-9.4.1/bin/gradle --console=plain --max-workers 2 --build-cache $tasks" > module/build.log 2>&1
r=$?; show; [ $r = 0 ] || exit $r
case "$tasks" in *assembleRelease*) ;; *) exit 0 ;; esac
mkdir -p $out && ssh -o BatchMode=yes "$host" "cat ~/mihub/src/$out/$m-release-unsigned.apk" > $out/unsigned.apk || exit 1
p() { sed -n "s/^$1=//p" private/release.properties | tr -d '\r'; }
sdk=$(sed -n 's/^sdk.dir=//p' module/local.properties | tr -d '\\\r')
KEY=$(p password) "${JAVA_HOME_21:-/c/Program Files/Eclipse Adoptium/jdk-21.0.13.9-hotspot}/bin/java" -Xmx512m -jar "$sdk/build-tools/37.0.0/lib/apksigner.jar" sign \
  --ks "private/$(p file)" --ks-key-alias "$(p alias)" --ks-pass env:KEY --key-pass env:KEY --out $out/$m-release.apk $out/unsigned.apk && rm -f $out/unsigned.apk $out/$m-release.apk.idsig && ls -la $out/$m-release.apk
