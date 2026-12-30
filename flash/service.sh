#!/system/bin/sh
# After a start: tells the app that it came with this module. After the first start with Vector: switches MiHub on, once.
# Later the choice in Vector counts, so this never switches MiHub on again.
cd "${0%/*}" || exit 1
. ./parts.sh
(
    n=0; until [ "$(getprop sys.boot_completed)" = 1 ] || [ $n -ge 60 ]; do sleep 5; n=$((n + 1)); done
    settings put global mihub_module "$(sed -n 's/^versionCode=//p' module.prop)"
    [ ! -e "$KEEP/on" ] || exit 0
    n=0; until switch_on; do n=$((n + 1)); [ $n -lt 24 ] || exit 0; sleep 5; done
    # Bluetooth is already running without MiHub. Only a restart changes that.
    su 2000 -c "cmd notification post -S bigtext -t 'MiHub is ready' mihub 'Restart the phone once more. Then open MiHub.'" > /dev/null 2>&1
) &
