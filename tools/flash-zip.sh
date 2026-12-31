#!/bin/sh
# Packs the one-flash installer around the app that tools/build.sh has just built. Usage: tools/flash-zip.sh
cd "$(dirname "$0")/.." || exit 1
apk=module/app/build/outputs/apk/release/app-release.apk; [ -f $apk ] || { echo "run tools/build.sh first"; exit 1; }
python -I -X utf8 - "$apk" <<'P'
import re, sys, zipfile
g = open('module/app/build.gradle.kts', encoding='utf8').read()
v = re.search(r'versionName = "(.*?)"', g)[1]; c = re.search(r'versionCode = (\d+)', g)[1]
out = f'releases/MiHub-{v}-module.zip'
with zipfile.ZipFile(out, 'w', zipfile.ZIP_DEFLATED) as z:
    for n in ['META-INF/com/google/android/update-binary', 'META-INF/com/google/android/updater-script', 'module.prop', 'parts.sh', 'system.prop', 'customize.sh', 'service.sh', 'uninstall.sh']:
        z.writestr(n, open('flash/' + n, encoding='utf8').read().replace('\r', '').replace('@VERSION@', v).replace('@CODE@', c))
    z.write('flash/banner.webp', 'banner.webp')
    z.write(sys.argv[1], 'MiHub.apk')
print(out, zipfile.ZipFile(out).testzip() or 'ok')
P
