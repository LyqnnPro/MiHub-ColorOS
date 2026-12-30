#!/system/bin/sh
# Takes away what this module brought, except Vector and Zygisk: other modules may use them.
rm -rf /data/adb/mihub_module /data/adb/mihub_install
(
    n=0; until [ "$(getprop sys.boot_completed)" = 1 ] || [ $n -ge 60 ]; do sleep 5; n=$((n + 1)); done
    settings delete global mihub_module
    pm uninstall dev.ale.mihub.coloros
) > /dev/null 2>&1 &
