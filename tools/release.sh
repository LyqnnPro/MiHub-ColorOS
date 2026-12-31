#!/bin/sh
# Every app that is built goes into the repository, whether alpha, beta, rc or stable. Usage: tools/release.sh "<what is new, what was tested>"
# Tests, builds, pushes, then publishes APK and tester guide under the version in module/app/build.gradle.kts.
# MODULE=recorder does the same for the app for testers, under recorder-v<version>.
cd "$(dirname "$0")/.." || exit 1
[ -n "$1" ] || { echo "say what is new"; exit 1; }
[ -z "$(git status --porcelain)" ] || { echo "commit first"; exit 1; }
m=${MODULE:-app}
case $m in recorder) tag=recorder-v title="MiHub Recorder" file=MiHub-Recorder ;; *) tag=v title=MiHub file=MiHub ;; esac
v=$(sed -n 's/.*versionName = "\(.*\)".*/\1/p' module/$m/build.gradle.kts)
gh release view "$tag$v" > /dev/null 2>&1 && { echo "$tag$v exists, raise the version"; exit 1; }
[ $m = recorder ] || grep -q "\"version\": \"$v\"" flash/update.json || { echo "flash/update.json is not at $v"; exit 1; }
sh tools/build.sh || exit 1
zip=; [ $m = recorder ] || { sh tools/test-flash.sh | grep FAIL && exit 1; sh tools/flash-zip.sh || exit 1; zip=releases/MiHub-$v-module.zip; }
git push -q origin main || exit 1
mkdir -p releases; n=releases/$file-$v; [ $m = recorder ] || n=$n-app
cp module/$m/build/outputs/apk/release/$m-release.apk "$n.apk" && cp docs/TESTERS.md releases/ || exit 1
# GitHub shows only one release on the front page, and never a pre-release. That place belongs to the newest MiHub, beta or not.
case $m in recorder) kind=--prerelease ;; *) kind=--latest ;; esac
gh release create "$tag$v" "$n.apk" $zip releases/TESTERS.md $kind --target "$(git rev-parse HEAD)" --title "$title $v" --notes "$1"
