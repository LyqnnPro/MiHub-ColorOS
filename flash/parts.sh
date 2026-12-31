# The parts of other makers. They come unchanged from their own pages and are checked before use. MiHub never carries them:
# the licence of Zygisk Next forbids that. Raise the versions with every MiHub release.
ZYGISK_URL=https://github.com/Dr-TSNG/ZygiskNext/releases/download/v1.5.4/Zygisk-Next-1.5.4-905-8e766fa-release.zip
ZYGISK_SUM=da8a16694d02d0670651d67e7f3398c260ded3bd7a7f15bdb575e5decc508cfa
# For root apps below KernelSU level 7. Newer Zygisk Next refuses them.
ZYGISK_OLD_URL=https://github.com/Dr-TSNG/ZygiskNext/releases/download/v1.5.3/Zygisk-Next-1.5.3-880-22a1bf5-release.zip
ZYGISK_OLD_SUM=186a0a26c9fcb895af1954b42de831433c23d72d1bd0758b986069154359db67
VECTOR_URL=https://github.com/JingMatrix/Vector/releases/download/v2.2/Vector-v2.2-3080-Release.zip
VECTOR_SUM=9ee8323575d615f7b3f1076ff60b2a63a49390ef11881b52632311a37f6f79cc
APP=dev.ale.mihub.coloros
KEEP=/data/adb/mihub_module
CLI=/data/adb/lspd/cli

# Switches MiHub on in Vector, with the apps from MiHub's own fixed list. Needs a running Vector.
switch_on() {
    "$CLI" status > /dev/null 2>&1 || return 1
    "$CLI" scope add $APP com.heytap.mydevices/0 com.android.bluetooth/0 com.xiaomi.wearable/0 com.mi.health/0 \
        com.xiaomi.smarthome/0 com.xiaomi.router/0 com.coloros.assistantscreen/0 > /dev/null 2>&1 || return 1
    "$CLI" modules enable $APP > /dev/null 2>&1
    "$CLI" modules ls -e 2> /dev/null | grep -q "$APP" || return 1
    mkdir -p "$KEEP" && touch "$KEEP/on"
}
