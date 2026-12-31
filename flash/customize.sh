# Runs inside the root app. Checks everything first, then downloads everything, then installs.
. "$MODPATH/parts.sh"
M=/data/adb/modules
W=/data/adb/mihub_install   # not $TMPDIR: installing another module empties that

stop() { rm -rf "$W"; ui_print " "; ui_print "! $1"; [ -z "$2" ] || ui_print "! $2"; abort "! MiHub was not installed"; }
# Name of a module folder: on, off or missing. A new version waits in modules_update until the restart.
state() {
    [ -f "$M/$1/module.prop" ] || [ -f "/data/adb/modules_update/$1/module.prop" ] || { echo missing; return; }
    [ ! -e "$M/$1/remove" ] || { echo missing; return; }
    [ ! -e "$M/$1/disable" ] || { echo off; return; }
    echo on
}
app_code() { dumpsys package "$1" 2> /dev/null | sed -n 's/.*versionCode=\([0-9]*\).*/\1/p' | head -n 1; }
good() { [ -f "$1" ] && [ "$(sha256sum "$1" | cut -d ' ' -f 1)" = "$2" ]; }
# address, checksum, place. A file the owner has put into Download is used first, for phones that do not reach GitHub.
fetch() {
    f=${1##*/}
    if good "/sdcard/Download/$f" "$2"; then ui_print "- $f: taken from Download"; cp "/sdcard/Download/$f" "$3"; return; fi
    ui_print "- Downloading $f"
    curl -fsSL --connect-timeout 20 --max-time 180 --retry 2 -o "$3" "$1" 2> /dev/null
    good "$3" "$2" || stop "$f could not be downloaded, or is not the original file." "Check the internet connection, or put that file into Download, and flash again."
}
# The other installers write a lot. Their text is shown only if something went wrong.
add_module() {
    if [ "$KSU" ]; then /data/adb/ksud module install "$1"; elif [ "$APATCH" ]; then /data/adb/apd module install "$1"; else magisk --install-module "$1"; fi > "$W/log" 2>&1
    [ "$(state "$2")" = on ] && return
    tail -n 15 "$W/log" | while IFS= read -r l; do ui_print "    $l"; done
    return 1
}

[ "$BOOTMODE" = true ] || stop "Please install this zip in your root app, not in recovery."
[ "$ARCH" = arm64 ] && [ "$API" -ge 35 ] || stop "MiHub needs a 64-bit phone with Android 15 or newer."
[ "$(app_code com.heytap.mydevices)" ] || stop "This phone has no My Devices app. MiHub works on ColorOS only."
have=$(app_code $APP); new=$(sed -n 's/^versionCode=//p' "$MODPATH/module.prop")
[ "${have:-0}" -lt 1000000 ] || stop "MiHub is already built into this ROM. You do not need this zip."

zygisk=missing
for m in zygisksu rezygisk; do s=$(state $m); [ "$s" = missing ] || zygisk=$s; done
# Some root apps bring their own Zygisk.
if [ $zygisk != on ] && [ "$KSU" ]; then
    case "$(/data/adb/ksud zygisk status 2> /dev/null)" in *'"enabled":true'*) zygisk=on ;; esac
fi
level=$(/data/adb/ksud -V 2> /dev/null | sed -n 's/.*uapi: *\([0-9]*\).*/\1/p')
[ ! "$KSU" ] || [ "${KSU_UAPI_VER:-${level:-0}}" -ge 7 ] || { ZYGISK_URL=$ZYGISK_OLD_URL; ZYGISK_SUM=$ZYGISK_OLD_SUM; }
builtin=
if [ ! "$KSU" ] && [ ! "$APATCH" ]; then
    if [ $zygisk = missing ]; then
        case "$(magisk --sqlite "SELECT value FROM settings WHERE key='zygisk'")" in *value=1*) zygisk=on ;; *) builtin=yes ;; esac
    fi
fi
vector=$(state zygisk_vector)
# A first install switches on what MiHub needs. An update leaves it off: then the owner wants it off, for example for a game.
first=yes; [ ! -f "$M/mihub_coloros/module.prop" ] || [ -e "$M/mihub_coloros/remove" ] || first=

rm -rf "$W"; mkdir -p "$W" || stop "No space on the phone."
if [ $zygisk != missing ]; then ui_print "- Zygisk is already here"; elif [ ! "$builtin" ]; then fetch "$ZYGISK_URL" $ZYGISK_SUM "$W/zygisk.zip"; fi
if [ "$vector" != missing ]; then ui_print "- Vector is already here"; else fetch "$VECTOR_URL" $VECTOR_SUM "$W/vector.zip"; fi

if [ "${have:-0}" -lt "$new" ]; then
    ui_print "- Installing the MiHub app"
    [ "$have" ] || rm -f "$KEEP/on"   # a new app has to be switched on in Vector again
    cp "$MODPATH/MiHub.apk" /data/local/tmp/MiHub.apk; chmod 644 /data/local/tmp/MiHub.apk
    said=$(pm install -r /data/local/tmp/MiHub.apk 2>&1); rm -f /data/local/tmp/MiHub.apk
    [ "$(app_code $APP)" = "$new" ] || stop "Android did not install the MiHub app: $said"
else
    ui_print "- The MiHub app is already here"
fi
rm -f "$MODPATH/MiHub.apk"
ui_print "- The warning at high headphone volume is switched off"

if [ -f "$W/zygisk.zip" ]; then
    ui_print "- Installing Zygisk Next"
    add_module "$W/zygisk.zip" zygisksu || stop "Zygisk Next did not install, the reason is above." "Often the root app is too old: update it and flash again."
fi
if [ "$builtin" ]; then
    ui_print "- Switching on Zygisk in Magisk"
    magisk --sqlite "REPLACE INTO settings (key,value) VALUES('zygisk',1)" > /dev/null || stop "Switch on Zygisk in the Magisk settings and flash again."
fi
if [ -f "$W/vector.zip" ]; then
    ui_print "- Installing Vector"
    add_module "$W/vector.zip" zygisk_vector || stop "Vector did not install, the reason is above."
fi
rm -rf "$W"
if [ "$first" ]; then
    for m in zygisksu rezygisk zygisk_vector; do
        [ "$(state $m)" = off ] || continue
        rm -f "$M/$m/disable"; [ $m = zygisk_vector ] && m=Vector || m=Zygisk
        ui_print "- $m was switched off. It is on again, MiHub needs it"
    done
fi

ui_print " "
if [ "$(state zygisk_vector)" = off ]; then
    ui_print "- Vector is switched off and stays off. MiHub rests until you switch it on."
elif [ -e "$KEEP/on" ] || switch_on; then
    ui_print "- Restart the phone. Then open MiHub."
else
    ui_print "- Restart the phone and unlock it."
    ui_print "- A notification then asks for a second restart."
fi
set_perm_recursive "$MODPATH" 0 0 0755 0644
