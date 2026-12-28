package dev.ale.mihub.coloros;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanFilter;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Binder;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelUuid;
import android.os.Process;
import android.os.SystemClock;

import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * ColorOS has a page, battery levels and noise control for AirPods Max, but its Bluetooth part turns them away: it accepts
 * only devices whose services are all on a short list, and these headphones announce two more. It then files them as
 * "fakeAirpods" for good. This answers the question correctly. Nothing saved by ColorOS is changed.
 */
final class AirPodsHooks {
    static final String AIRPODS = "74ec2172-0bad-4d01-8f77-997b2be0722a";
    private static final String BASE = "-0000-1000-8000-00805f9b34fb";
    /** The list in ColorOS, then the additions: the old headset service and a chip maker's service channel. */
    private static final Set<String> KNOWN = Set.of("0000110b" + BASE, "0000110e" + BASE, "0000111e" + BASE,
            "4715650b-5e9d-4ac2-b898-a4fc0aa5df78", AIRPODS, "00000000-deca-fade-deca-deafdecacaff",
            "00001108" + BASE, "00000000-0000-0000-0099-aabbccddeeff");
    private static final long LOOK_AFTER_MS = 5_000, LISTEN_MS = 20_000;
    private static final String BATTERY_CHANGED = "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED";
    /** What ColorOS may offer without the data channel: battery (1), over-ear headphones (2). No noise control. */
    private static final int BASIC = 1 | 2;
    private static final int UNKNOWN = -1, OVER_EAR = 2;
    /** ColorOS's own value for Max. */
    private static final int ALL_OF_MAX = 1639;
    private static final int DISCHARGING = 2, TRIES = 3;
    static final String SWITCH = "persist.bluetooth.airpods_support";
    private static final String[] MODES = {"", "off", "noise cancellation", "transparency", "adaptive"};

    /**
     * True once My Devices confirmed that it cannot unpair by itself. A device that becomes "AirPods" leaves the list of
     * plain Bluetooth devices, and the stock cleanup of that list would delete the pairing.
     */
    private static volatile boolean allowed;
    private final PlainChannel channel = new PlainChannel();
    private final Set<String> refused = java.util.concurrent.ConcurrentHashMap.newKeySet();
    /** They refused the usual way once, so they get the plain one from then on. */
    private final Set<String> plain = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private final Set<String> open = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private final java.util.Map<String, Integer> again = new java.util.concurrent.ConcurrentHashMap<>();
    private Object manager;
    private Context context;

    private final Hooks hooks;
    private final AppleNumbers apple;

    AirPodsHooks(Hooks hooks, AppleNumbers apple) {
        this.hooks = hooks;
        this.apple = apple;
    }

    /** Call after the Bluetooth service has started, because ColorOS creates its AirPods part at that moment. */
    void install(Context service) throws Exception {
        context = service;
        hooks.install("airpods max scan", this::readWithoutLocation);
        manager = feature("IOplusExtendFeature");
        Class<?> type = manager.getClass();
        for (String name : new String[]{"isAirPodsDevice", "checkIsAirpodsDevice"})
            hooks.around(type.getDeclaredMethod(name, BluetoothDevice.class), chain -> model((BluetoothDevice) chain.getArg(0)) != null ? true : chain.proceed());
        // At every connection ColorOS reads its old verdict back. Without a model it asks for no battery and no features.
        Method info = type.getDeclaredMethod("getOrCreateDeviceInfo", BluetoothDevice.class);
        info.setAccessible(true);
        hooks.after(type.getDeclaredMethod("loadDeviceModelFromPrefs", BluetoothDevice.class), "airpods label", (self, args, result) -> {
            BluetoothDevice d = (BluetoothDevice) args.get(0);
            String name = model(d);
            if (name == null) return result;
            Object known = info.invoke(self, d);
            java.lang.reflect.Field label = known.getClass().getField("deviceModel");
            if (!name.equals(label.get(known))) {
                label.set(known, name);
                hooks.infoOnce("corrected to " + name);
            }
            return result;
        });
        hooks.after(type.getDeclaredMethod("getBatteryInfo", BluetoothDevice.class), "airpods battery", (self, args, result) -> {
            BluetoothDevice d = (BluetoothDevice) args.get(0);
            if (!isMax(d)) return result;
            int[] own = battery((int[]) result, level(d));
            return own == null ? oneBattery((int[]) result) : own;
        });
        // The last step before other apps passes AirPods on only when their data channel is open.
        Object store = feature("IOplusRemoteDevice");
        hooks.after(store.getClass().getDeclaredMethod("getBatteryInfo", BluetoothDevice.class), "airpods battery for apps", (self, args, result) -> {
            BluetoothDevice d = (BluetoothDevice) args.get(0);
            return result == null && isMax(d) ? run("getBatteryInfo", d) : result;
        });
        hooks.after(type.getDeclaredMethod("getDeviceExtendFeatureMask", BluetoothDevice.class), "airpods features", (self, args, result) -> {
            BluetoothDevice d = (BluetoothDevice) args.get(0);
            return isMax(d) ? (Object) maxFeatures((Integer) result, open.contains(d.getAddress()), basicOnly(d)) : result;
        });
        hooks.after(store.getClass().getDeclaredMethod("getDeviceExtendFeatureMask", BluetoothDevice.class), "airpods features for apps", (self, args, result) -> {
            BluetoothDevice d = (BluetoothDevice) args.get(0);
            return isMax(d) ? (Object) maxFeatures((Integer) result, open.contains(d.getAddress()), basicOnly(d)) : result;
        });
        IntentFilter filter = new IntentFilter(BATTERY_CHANGED);
        filter.addAction(BluetoothDevice.ACTION_ACL_CONNECTED);
        service.registerReceiver(new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent i) {
                BluetoothDevice d = i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice.class);
                if (BluetoothDevice.ACTION_ACL_CONNECTED.equals(i.getAction())) {
                    if (d != null) {
                        // A new connection starts from zero, whatever the last one refused.
                        again.remove(d.getAddress());
                        open.remove(d.getAddress());
                        refused.remove(d.getAddress());
                    }
                    if (isMax(d)) hooks.install("airpods max listen", () -> readFinish(d));
                    return;
                }
                if (isMax(d)) hooks.install("airpods max battery change", () -> tellBattery(d));
            }
        }, filter, Context.RECEIVER_EXPORTED);
        // Called when the headphones report their mode, also after a press of their own button.
        hooks.after(type.getDeclaredMethod("updateNoiseMode", BluetoothDevice.class, int.class), "airpods mode", (self, args, result) -> {
            int mode = (Integer) args.get(1);
            hooks.note("airpods mode", mode >= 1 && mode <= 4 ? MODES[mode] : "unknown " + mode);
            return result;
        });
        hooks.deoptimizeAll(type);
        // Its receiver for new connections.
        hooks.deoptimizeCallers(type.getName() + "$1");
        hooks.around(BluetoothSocket.class.getDeclaredMethod("connect"), chain -> {
            BluetoothSocket socket = (BluetoothSocket) chain.getThisObject();
            if (socket.getConnectionType() != BluetoothSocket.TYPE_L2CAP || model(socket.getRemoteDevice()) == null) return chain.proceed();
            String mac = socket.getRemoteDevice().getAddress();
            long start = SystemClock.elapsedRealtime();
            try {
                // Max always, others once they refused the usual way.
                boolean simple = isMax(socket.getRemoteDevice()) || plain.contains(mac);
                Object result = simple ? channel.with(chain::proceed, hooks) : chain.proceed();
                refused.remove(mac);
                open.add(mac);
                tell(mac);
                hooks.note("airpods max channel", "open after " + (SystemClock.elapsedRealtime() - start) + " ms");
                return result;
            } catch (Throwable t) {
                refused.add(mac);
                plain.add(mac);
                tell(mac);
                hooks.note("airpods max channel", t + " after " + (SystemClock.elapsedRealtime() - start) + " ms");
                throw t;
            }
        });
        hooks.after(type.getDeclaredMethod("getDeviceModel", BluetoothDevice.class), "airpods model", (self, args, result) -> {
            String name = model((BluetoothDevice) args.get(0));
            return name != null ? name : result;
        });
        // Over the channel the headphones say their name once more. Some copies say a wrong one there, "AirPods Pro 2" for Max.
        hooks.around(type.getDeclaredMethod("parseDeviceModel", BluetoothDevice.class, String.class), chain -> {
            String name = model((BluetoothDevice) chain.getArg(0)), said = (String) chain.getArg(1);
            if (name == null || name.equals(said)) return chain.proceed();
            hooks.note("airpods name", "says " + said + ", is " + name);
            return chain.proceed(new Object[]{chain.getArg(0), name});
        });
        // Over-ear headphones have one battery. "Unknown" for the right side would make ColorOS forget the level of the left.
        hooks.around(type.getDeclaredMethod("notifyBatteryLevelChanged", BluetoothDevice.class, int[].class), chain -> {
            int[] all = (int[]) chain.getArg(1);
            return isMax((BluetoothDevice) chain.getArg(0)) ? chain.proceed(new Object[]{chain.getArg(0), oneBattery(all)}) : chain.proceed();
        });
        // Runs as long as the channel is open.
        hooks.after(type.getDeclaredMethod("handleAirPodsSocket", BluetoothSocket.class, BluetoothDevice.class), "airpods channel end", (self, args, result) -> {
            BluetoothDevice d = (BluetoothDevice) args.get(1);
            if (model(d) != null) closed(d);
            return result;
        });
    }

    /**
     * With location switched off, Android hides Bluetooth LE messages, because they could reveal a place. The colour does not,
     * so the scans of Bluetooth itself, and no others, carry Android's own mark for "not about location".
     */
    private void readWithoutLocation() throws Exception {
        int hooked = 0;
        for (Method m : hooks.find("com.android.bluetooth.Util").getDeclaredMethods()) {
            if (!m.getName().equals("checkCallerHasScanWithoutLocationPermission") || m.getReturnType() != boolean.class) continue;
            hooks.after(m, "scan mark", (self, args, result) -> Binder.getCallingUid() == Process.myUid() ? (Object) true : result);
            hooked++;
        }
        if (hooked == 0) throw new NoSuchMethodException("scan mark");
        hooks.deoptimizeCallers("com.android.bluetooth.le_scan.ScanController", "startScan", "startScanInternal", "registerPiAndStartScan", "onScannerRegistered");
    }

    /** One of ColorOS's own additions to Bluetooth. */
    private Object feature(String name) throws ReflectiveOperationException {
        Class<?> type = hooks.find("com.oplus.bluetooth.common.interfaces." + name);
        for (Method m : hooks.find("com.oplus.bluetooth.common.OplusFeatureCache").getMethods()) {
            if (!m.getName().equals("get") || m.getParameterCount() != 1) continue;
            Object found = m.invoke(null, type.getField("DEFAULT").get(null));
            if (found != null) return found;
        }
        throw new ClassNotFoundException(name);
    }

    /**
     * The answer of My Devices. Headphones may have connected before it came. ColorOS prepares AirPods only at that moment,
     * so its steps are repeated for them: set the model, then open the channel for battery and noise control.
     */
    void allow(boolean guarded) {
        if (allowed == guarded) return;
        allowed = guarded;
        if (!guarded || manager == null) return;
        hooks.install("airpods max start", () -> {
            BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
            Set<BluetoothDevice> paired = adapter == null ? null : adapter.getBondedDevices();
            if (paired != null) for (BluetoothDevice d : paired) start(d);
        });
    }

    /** The model of this device became known or was changed. */
    void startAgain(String mac) {
        if (!allowed || manager == null) return;
        hooks.install("airpods start", () -> start(BluetoothAdapter.getDefaultAdapter().getRemoteDevice(mac)));
    }

    private void start(BluetoothDevice d) throws ReflectiveOperationException {
        String name = model(d);
        if (name == null || !(Boolean) Hooks.call(d, "isConnected")) return;
        run("loadDeviceModelFromPrefs", d);
        Method set = manager.getClass().getDeclaredMethod("parseDeviceModel", BluetoothDevice.class, String.class);
        set.setAccessible(true);
        set.invoke(manager, d, name);
        if (run("getDeviceSocket", d) == null) run("checkAndConnectAirPods", d);
        if (!isMax(d)) return;
        new Handler(Looper.getMainLooper()).postDelayed(() -> hooks.install("airpods max look", () -> {
            // The headphones may still have been busy connecting.
            if ((Boolean) Hooks.call(d, "isConnected") && run("getDeviceSocket", d) == null) run("checkAndConnectAirPods", d);
            tellBattery(d);
        }), LOOK_AFTER_MS);
        hooks.install("airpods max listen", () -> readFinish(d));
    }

    /** These headphones also report their battery the way every headset does. ColorOS looks only at the AirPods way. */
    private void tellBattery(BluetoothDevice d) throws ReflectiveOperationException {
        int[] now = (int[]) run("getBatteryInfo", d);
        hooks.note("airpods max battery", java.util.Arrays.toString(now));
        if (now[0] < 0) return;
        Method tell = manager.getClass().getDeclaredMethod("notifyBatteryLevelChanged", BluetoothDevice.class, int[].class);
        tell.setAccessible(true);
        tell.invoke(manager, d, now);
    }

    private static int level(BluetoothDevice d) throws ReflectiveOperationException { return (Integer) Hooks.call(d, "getBatteryLevel"); }

    /**
     * ColorOS's order: left, right, case, then the charging state of each. Over-ear headphones use the first. The second must
     * be 0: ColorOS saves the lower of the two unless the second is 0. Null: keep what it has.
     */
    static int[] battery(int[] known, int level) {
        boolean empty = known == null || known.length < 6 || known[0] < 0 && known[1] < 0 && known[2] < 0;
        return empty && level >= 0 && level <= 100 ? new int[]{level, 0, -1, DISCHARGING, 0, 0} : null;
    }

    /** Listens for the colour message. The nearest Max counts, because the message carries no address that can be compared. */
    private void readFinish(BluetoothDevice d) {
        BluetoothLeScanner scanner = BluetoothAdapter.getDefaultAdapter().getBluetoothLeScanner();
        if (scanner == null || context == null) return;
        Handler handler = new Handler(Looper.getMainLooper());
        boolean[] heard = {false};
        ScanCallback listener = new ScanCallback() {
            private int best = Integer.MIN_VALUE;

            @Override
            public void onScanResult(int kind, ScanResult r) {
                byte[] m = r.getScanRecord() == null ? null : r.getScanRecord().getManufacturerSpecificData(AirPodsFinish.APPLE);
                if (!AirPodsFinish.isMax(m) || r.getRssi() <= best) return;
                best = r.getRssi();
                heard[0] = true;
                String name = AirPodsFinish.name(m);
                hooks.note("airpods max color", (name == null ? "unknown" : name) + " (" + AirPodsFinish.number(m) + "), signal " + best);
                if (name != null) Link.finish(context, d.getAddress(), name);
            }

            @Override
            public void onScanFailed(int code) { hooks.note("airpods max color", "scan failed: " + code); }
        };
        ScanFilter apple = new ScanFilter.Builder().setManufacturerData(AirPodsFinish.APPLE, AirPodsFinish.START, new byte[]{-1, -1}).build();
        scanner.startScan(java.util.List.of(apple), new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), listener);
        handler.postDelayed(() -> hooks.install("airpods max listen", () -> {
            scanner.stopScan(listener);
            if (!heard[0]) hooks.note("airpods max color", "no message in " + LISTEN_MS / 1000 + " s");
        }), LISTEN_MS);
    }

    /** Only once the data channel was refused. Before that "not known yet" is the right answer, and ColorOS asks again. */
    private boolean basicOnly(BluetoothDevice d) throws ReflectiveOperationException {
        return isMax(d) && refused.contains(d.getAddress()) && run("getDeviceSocket", d) == null;
    }

    /**
     * Every new connection starts with 0 in ColorOS until the model is filled in, and headphones that call themselves "AirPods
     * Pro 2" get the value of those. My Devices takes both for earbuds, shows only a left one, and keeps it that way.
     */
    static int maxFeatures(int said, boolean open, boolean refused) {
        if (refused) return BASIC;
        if (said == UNKNOWN || (said & OVER_EAR) != 0) return said;
        return open ? ALL_OF_MAX : UNKNOWN;
    }

    static int[] oneBattery(int[] all) {
        if (all == null || all.length < 6 || all[0] < 0 || all[1] >= 0) return all;
        int[] out = all.clone();
        out[1] = 0;
        return out;
    }

    /** ColorOS gives up when the channel breaks. While the headphones stay connected it is worth another try, but not forever. */
    private void closed(BluetoothDevice d) {
        String mac = d.getAddress();
        open.remove(mac);
        tell(mac);
        if (again.merge(mac, 1, Integer::sum) > TRIES) return;
        new Handler(Looper.getMainLooper()).postDelayed(() -> hooks.install("airpods channel again", () -> {
            if ((Boolean) Hooks.call(d, "isConnected") && run("getDeviceSocket", d) == null) run("checkAndConnectAirPods", d);
        }), LOOK_AFTER_MS);
    }

    int channel(String mac) { return open.contains(mac) ? Hub.CHANNEL_OPEN : refused.contains(mac) ? Hub.CHANNEL_REFUSED : Hub.CHANNEL_UNKNOWN; }

    private void tell(String mac) { if (context != null) Link.apple(context, mac, apple.reported(mac), channel(mac)); }

    void tellAll() {
        Set<String> all = new HashSet<>(open);
        all.addAll(refused);
        all.forEach(this::tell);
    }

    /** Some ColorOS versions bring the AirPods part along but leave it switched off. Must run before Bluetooth builds its parts. */
    void switchOn() throws Exception {
        Method get = Class.forName("android.os.SystemProperties").getMethod("get", String.class, String.class);
        if ("true".equalsIgnoreCase((String) get.invoke(null, SWITCH, ""))) return;
        hooks.after(hooks.find("com.oplus.bluetooth.utils.OplusBtFeatureConfigHelper").getDeclaredMethod("hasAirpodsFeature"), "airpods switch", (self, args, result) -> true);
        hooks.deoptimizeCallers("com.oplus.bluetooth.feature.airpods.AirPodsManager$1", "onReceive");
        hooks.deoptimizeCallers("com.oplus.bluetooth.injector.OplusBTFactoryImpl", "getOplusAirPodsManager", "getFeature");
        hooks.deoptimizeCallers("com.android.bluetooth.avrcp.OplusAvrcpVolumeManager", "oplusSendVolumeChanged", "oplusSetVolume");
        hooks.note("airpods support", "was off in ColorOS, now on");
    }

    private Object run(String method, BluetoothDevice d) throws ReflectiveOperationException {
        Method m = manager.getClass().getDeclaredMethod(method, BluetoothDevice.class);
        m.setAccessible(true);
        return m.invoke(manager, d);
    }

    private boolean isMax(BluetoothDevice d) { return AppleNumbers.MAX.equals(model(d)); }

    /** By the number the device reported, which no owner can change. Null: ColorOS decides alone. */
    private String model(BluetoothDevice d) {
        if (d == null || !allowed) return null;
        int number = apple.of(d.getAddress());
        if (number != 0) {
            String name = AppleNumbers.colorOsName(number);
            // Number and name contradict each other and the owner has not decided: better plain headphones than wrong earbuds.
            return !apple.isChosen(d.getAddress()) && unsure(name, d.getName()) ? null : name;
        }
        return looksLikeMax(d) ? AppleNumbers.MAX : null;
    }

    static boolean unsure(String model, String name) {
        return !AppleNumbers.MAX.equals(model) && name != null && name.toLowerCase(Locale.ROOT).contains("airpods max");
    }

    private static boolean looksLikeMax(BluetoothDevice d) {
        ParcelUuid[] uuids = d.getUuids();
        if (uuids == null) return false;
        Set<String> all = new HashSet<>();
        for (ParcelUuid u : uuids) all.add(u.toString().toLowerCase(Locale.ROOT));
        return isMax(d.getName(), all);
    }

    /** By name and services. A service outside the list means it is something else, as in ColorOS. */
    static boolean isMax(String name, Set<String> uuids) {
        return name != null && name.toLowerCase(Locale.ROOT).contains("airpods max") && uuids.contains(AIRPODS) && KNOWN.containsAll(uuids);
    }
}
