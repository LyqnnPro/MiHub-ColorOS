#!/bin/sh
# Runs the installer against made-up phones in a temporary folder. Nothing is downloaded and no phone is touched.
cd "$(dirname "$0")/.." || exit 1
D=$(mktemp -d); trap 'rm -rf "$D"' EXIT; n=100
sum() { sha256sum "$1" | cut -d ' ' -f 1; }
# name, what must be in the output, what must not, then settings for this phone
# Four at a time, each in its own folder.
run() { n=$((n + 1)); one $n "$@" > "$D/$n.txt" 2>&1 & [ $((n % 4)) != 0 ] || wait; }
one() {
    P=$D/p$1; shift
    name=$1 want=$2 not=$3; shift 3; mkdir -p "$P/data/adb/modules" "$P/data/local/tmp" "$P/sdcard/Download" "$P/mod" "$P/bin"
    for f in flash/*.sh; do sed "s#/data/#$P/data/#g; s#/sdcard/#$P/sdcard/#g" "$f" > "$P/mod/${f##*/}"; done
    echo zy > "$P/zy"; echo ve > "$P/ve"; echo versionCode=121 > "$P/mod/module.prop"; echo apk > "$P/mod/MiHub.apk"
    sed -i "s/^ZYGISK_SUM=.*/ZYGISK_SUM=$(sum "$P/zy")/; s/^ZYGISK_OLD_SUM=.*/ZYGISK_OLD_SUM=$(sum "$P/zy")/; s/^VECTOR_SUM=.*/VECTOR_SUM=$(sum "$P/ve")/" "$P/mod/parts.sh"
    out=$( . /dev/stdin <<S
P=$P MODPATH=$P/mod BOOTMODE=true ARCH=arm64 API=36 KSU=true APATCH= NET=yes MYDEV=17 HAVE= PM=ok MOD=ok MAGZ=0 KSU_UAPI_VER=7 UAPI=7 OWNZ=false
ui_print() { echo "\$1"; }
abort() { echo "\$1"; exit 1; }
set_perm_recursive() { :; }
module() { mkdir -p "\$P/data/adb/modules/\$1"; echo id=\$1 > "\$P/data/adb/modules/\$1/module.prop"; }
$(for s in "$@"; do echo "$s"; done)
echo "\$HAVE" > "\$P/have"
echo '{"daemon_running":false,"enabled":'\$OWNZ',"fully_active":false}' > "\$P/data/adb/z.json"
dumpsys() { case \$2 in *mydevices) v=\$MYDEV ;; *) v=\$(cat "\$P/have") ;; esac; [ -z "\$v" ] || echo " versionCode=\$v minSdk=35"; }
curl() { for a; do u=\$a; done; echo "CURL \${u##*/}" >> "\$P/log"; while [ \$1 != -o ]; do shift; done; case \$NET\$u in no*) return 6 ;; bad*) echo x > "\$2" ;; *Zygisk*) cp "\$P/zy" "\$2" ;; *) cp "\$P/ve" "\$2" ;; esac; }
pm() { echo APP >> "\$P/log"; [ \$PM = ok ] && echo 121 > "\$P/have" || echo "INSTALL_FAILED_UPDATE_INCOMPATIBLE"; }
magisk() { case "\$2" in SELECT*) echo "value=\$MAGZ" ;; REPLACE*) echo MAGISKZYGISK >> "\$P/log" ;; *) inst "\$2" ;; esac; }
inst() { echo "nested \${1##*/}"; [ \$MOD = ok ] || return 1; case \$1 in *zygisk*) i=zygisksu ;; *) i=zygisk_vector ;; esac; mkdir -p "\$P/data/adb/modules_update/\$i"; echo id=\$i > "\$P/data/adb/modules_update/\$i/module.prop"; }
printf '#!/bin/sh\n[ "\$1" != -V ] || { echo "ksud 3.0.0 (uapi: %s)"; exit; }\n[ "\$1" != zygisk ] || { cat "\${0%%/*}/z.json"; exit; }\n[ %s = ok ] || exit 1\necho "nested \${3##*/}"\ncase \$3 in *zygisk.zip) i=zygisksu ;; *) i=zygisk_vector ;; esac\nmkdir -p %s/data/adb/modules_update/\$i; echo id=\$i > %s/data/adb/modules_update/\$i/module.prop\n' \$UAPI \$MOD "\$P" "\$P" > "\$P/data/adb/ksud"; chmod +x "\$P/data/adb/ksud"; cp "\$P/data/adb/ksud" "\$P/data/adb/apd"
. "\$MODPATH/customize.sh"
echo FINISHED
S
    ); [ ! -e "$P/data/adb/modules/zygisk_vector/disable" ] || echo VECTOROFF >> "$P/log"; log=$(cat "$P/log" 2>/dev/null | tr '\n' ' '); [ ! -e "$P/data/adb/modules_update/zygisksu" ] || log="$log nested zygisk.zip"; [ ! -e "$P/data/adb/modules_update/zygisk_vector" ] || log="$log nested vector.zip"; all="$out
LOG $log"; ok=yes
    for w in $want; do printf '%s' "$all" | grep -q -- "$(echo $w | tr _ ' ')" || { ok="missing: $w"; break; }; done
    for w in $not; do ! printf '%s' "$all" | grep -q -- "$(echo $w | tr _ ' ')" || { ok="unwanted: $w"; break; }; done
    [ ! -e "$P/data/adb/mihub_install" ] || ok="work folder left behind"
    [ "$ok" = yes ] && echo "ok    $name" || { echo "FAIL  $name ($ok)"; echo "$all" | sed 's/^/        /'; }
}
Z=nested_zygisk.zip V=nested_vector.zip
run "fresh phone, KernelSU"        "FINISHED $Z $V APP second_restart" "MAGISKZYGISK was_not"
run "fresh phone, APatch"          "FINISHED $Z $V APP" "was_not" KSU= APATCH=true
run "fresh phone, Magisk"          "FINISHED $V MAGISKZYGISK APP" "$Z was_not" KSU=
run "Magisk with Zygisk on"        "FINISHED $V" "$Z MAGISKZYGISK" KSU= MAGZ=1
run "Magisk with Zygisk Next"      "FINISHED $V" "$Z MAGISKZYGISK" KSU= "module zygisksu"
run "KernelSU level 7"             "FINISHED Zygisk-Next-1.5.4" "Zygisk-Next-1.5.3"
run "KernelSU level 6"             "FINISHED Zygisk-Next-1.5.3 $Z" "Zygisk-Next-1.5.4" KSU_UAPI_VER=6
run "level only from ksud"         "FINISHED Zygisk-Next-1.5.3 $Z" "Zygisk-Next-1.5.4" KSU_UAPI_VER= UAPI=6
run "own Zygisk of the root app"   "FINISHED Zygisk_is_already $V" "$Z" OWNZ=true
run "all there already"            "FINISHED Vector_is_already Zygisk_is_already" "nested CURL" "module zygisksu" "module zygisk_vector"
run "other Zygisk"                 "FINISHED $V" "$Z" "module rezygisk"
run "newer app stays"              "FINISHED already_here" "LOG_.*APP" HAVE=130
run "first install, Vector off"    "FINISHED Vector_was_switched_off APP" "VECTOROFF nested_vector stays_off" "module zygisk_vector" 'touch $P/data/adb/modules/zygisk_vector/disable'
run "update, Vector off stays off"  "FINISHED VECTOROFF stays_off APP" "nested CURL on_again" "module zygisksu" "module mihub_coloros" "module zygisk_vector" 'touch $P/data/adb/modules/zygisk_vector/disable'
run "first install, Zygisk off"    "FINISHED Zygisk_was_switched_off" "$Z" "module zygisksu" 'touch $P/data/adb/modules/zygisksu/disable'
run "no internet"                  "could_not_be_downloaded" "FINISHED nested LOG_.*APP" NET=no
run "changed download"             "not_the_original" "FINISHED nested LOG_.*APP" NET=bad
run "no internet, files in Download" "FINISHED taken_from_Download $Z $V" "CURL" NET=no 'cp $P/zy $P/sdcard/Download/Zygisk-Next-1.5.4-905-8e766fa-release.zip' 'cp $P/ve $P/sdcard/Download/Vector-v2.2-3080-Release.zip'
run "not ColorOS"                  "ColorOS_only" "FINISHED nested CURL APP" MYDEV=
run "MiHub built into the ROM"     "built_into" "FINISHED nested CURL APP" HAVE=1000120
run "recovery"                     "not_in_recovery" "FINISHED nested CURL APP" BOOTMODE=false
run "32 bit"                       "64-bit" "FINISHED nested CURL APP" ARCH=arm
run "app does not install"         "did_not_install" "FINISHED nested" PM=no
run "root app too old"             "Zygisk_Next_did_not update_it" "FINISHED $V" MOD=no
# After a start: name, what the root app must show, then settings for this phone.
start() {
    n=$((n + 1)); P=$D/p$n; name=$1 want=$2; shift 2; mkdir -p "$P/data/adb/modules/zygisk_vector" "$P/data/adb/lspd" "$P/data/adb/mihub_module"
    touch "$P/data/adb/mihub_module/on"; printf 'versionCode=121\ndescription=[old state] Text, [more] text.\n' > "$P/module.prop"
    for f in parts service; do sed "s#/data/#$P/data/#g; s#^cd .*#cd '$P'#" flash/$f.sh > "$P/$f.sh"; done
    ( RUNS=yes ON=dev.ale.mihub.coloros; for s in "$@"; do eval "$s"; done
      printf '#!/bin/sh\n[ "$1" != status ] || { [ %s = yes ]; exit; }\n[ "$2" != ls ] || echo %s\n' $RUNS "$ON" > "$P/data/adb/lspd/cli"; chmod +x "$P/data/adb/lspd/cli"
      getprop() { echo 1; }; settings() { :; }; su() { :; }; sleep() { :; }; . "$P/service.sh"; wait )
    [ "$(tail -n 1 "$P/module.prop")" = "description=[$want] Text, [more] text." ] && echo "ok    $name" || echo "FAIL  $name ($(tail -n 1 "$P/module.prop"))"
}
start "start: all well"            "✅ MiHub is on" > "$D/s1.txt"
start "start: Vector off"          "⏸️ Vector is off, MiHub rests" 'touch $P/data/adb/modules/zygisk_vector/disable' > "$D/s2.txt"
start "start: Vector missing"      "❌ Vector is missing" 'rmdir $P/data/adb/modules/zygisk_vector' > "$D/s3.txt"
start "start: Vector does not run" "❌ Vector does not run" RUNS=no > "$D/s4.txt"
start "start: off in Vector"       "⏸️ MiHub is off in Vector" ON= > "$D/s5.txt"
start "start: first time"          "🔄 Restart the phone once more" 'rm $P/data/adb/mihub_module/on' > "$D/s6.txt"
wait; cat "$D"/*.txt; ! grep -q "^FAIL" "$D"/*.txt
