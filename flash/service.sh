#!/system/bin/sh
# After a start: tells the app that it came with this module, and shows in the root app how MiHub is. After the first start with
# Vector: switches MiHub on, once. Later the choice in Vector counts, so this never switches MiHub on again.
cd "${0%/*}" || exit 1
. ./parts.sh
# Puts the state in front of the description. Root apps read it from there.
say() { sed -i "s/^description=\(\[[^]]*\] \)\{0,1\}/description=[$1] /" module.prop; }
(
    n=0; until [ "$(getprop sys.boot_completed)" = 1 ] || [ $n -ge 60 ]; do sleep 5; n=$((n + 1)); done
    settings put global mihub_module "$(sed -n 's/^versionCode=//p' module.prop)"
    [ -d /data/adb/modules/zygisk_vector ] || { say "❌ Vector is missing"; exit 0; }
    [ ! -e /data/adb/modules/zygisk_vector/disable ] || { say "⏸️ Vector is off, MiHub rests"; exit 0; }
    n=0; until "$CLI" status > /dev/null 2>&1; do n=$((n + 1)); [ $n -lt 24 ] || { say "❌ Vector does not run"; exit 0; }; sleep 5; done
    if [ -e "$KEEP/on" ]; then
        if "$CLI" modules ls -e 2> /dev/null | grep -q "$APP"; then say "✅ MiHub is on"; else say "⏸️ MiHub is off in Vector"; fi
        exit 0
    fi
    n=0; until switch_on; do n=$((n + 1)); [ $n -lt 24 ] || { say "❌ Switch MiHub on in Vector"; exit 0; }; sleep 5; done
    say "🔄 Restart the phone once more"
    # Bluetooth is already running without MiHub. Only a restart changes that.
    su 2000 -c "cmd notification post -S bigtext -t 'MiHub is ready' mihub 'Restart the phone once more. Then open MiHub.'" > /dev/null 2>&1
) &
