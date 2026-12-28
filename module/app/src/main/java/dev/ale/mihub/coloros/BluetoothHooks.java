package dev.ale.mihub.coloros;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothA2dp;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.Looper;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Hands battery levels to the Bluetooth service, so every ColorOS screen shows them the normal way. */
@SuppressLint("MissingPermission")
final class BluetoothHooks {
    private static final String SERVICE = "com.android.bluetooth.btservice.AdapterService";
    private static final String REMOTE_DEVICES = "com.android.bluetooth.btservice.RemoteDevices";

    private static final long ASK_AGAIN_MS = 15 * 60_000;
    private static final long[] ASK_AFTER_CONNECT_MS = {8_000, 25_000};

    private final Hooks hooks;
    private final Map<String, Snapshot> known = new ConcurrentHashMap<>();
    private final AppleNumbers apple = new AppleNumbers();
    private final AirPodsHooks airPods;
    private Method getRemoteDevices;
    private Method updateBatteryLevel;

    BluetoothHooks(Hooks hooks) {
        this.hooks = hooks;
        airPods = new AirPodsHooks(hooks, apple);
    }

    void install() throws Exception {
        hooks.install("airpods switch", airPods::switchOn);
        Class<?> service = hooks.find(SERVICE);
        getRemoteDevices = service.getMethod("getRemoteDevices");
        updateBatteryLevel = hooks.find(REMOTE_DEVICES)
                .getMethod("updateBatteryLevel", BluetoothDevice.class, int.class, boolean.class);
        hooks.after(service.getDeclaredMethod("onCreate"), "bluetooth start", (self, args, result) -> {
            listen((Context) self);
            hooks.install("airpods max", () -> airPods.install((Context) self));
            Link.request((Context) self, Link.PKG_MY_DEVICES);
            return result;
        });
    }

    private void listen(Context service) {
        Link.onSnapshot(service, hooks, Link.FITNESS, s -> received(service, s));
        Handler handler = new Handler(Looper.getMainLooper());
        Runnable ask = () -> hooks.install("battery request", () -> Link.FITNESS.forEach(p -> Link.request(service, p)));
        Runnable[] repeat = new Runnable[1];
        repeat[0] = () -> {
            if (known.values().stream().anyMatch(s -> s.kind() == Snapshot.Kind.WEARABLE)) ask.run();
            handler.postDelayed(repeat[0], ASK_AGAIN_MS);
        };
        handler.postDelayed(repeat[0], ASK_AGAIN_MS);
        Link.onRequest(service, hooks, Set.of(Link.PKG_MY_DEVICES), guarded -> {
            tellApple(service);
            airPods.allow(guarded);
            // Also when it was allowed before: My Devices has restarted and knows nothing of the channels.
            airPods.tellAll();
            known.values().forEach(s -> Link.send(service, Link.PKG_MY_DEVICES, s));
            ask.run();
        });

        Link.onChoice(service, hooks, (mac, number) -> {
            apple.choose(mac, number);
            airPods.startAgain(mac);
        });

        BudsLink buds = new BudsLink(hooks, (device, b) -> new Handler(Looper.getMainLooper()).post(() ->
                hooks.install("buds battery", () -> received(service, new Snapshot(device.getAddress(), device.getName(),
                        b.level(), b.parts(), null, Snapshot.Kind.BUDS)))));
        IntentFilter filter = new IntentFilter(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED);
        filter.addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED);
        filter.addAction(BluetoothDevice.ACTION_ACL_CONNECTED);
        service.registerReceiver(new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent intent) {
                try {
                    BluetoothDevice d = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice.class);
                    if (d == null) return;
                    if (BluetoothDevice.ACTION_ACL_CONNECTED.equals(intent.getAction())) {
                        // A new device needs a moment until Android has filed its model.
                        if (apple.of(d.getAddress()) == 0) for (long delay : ASK_AFTER_CONNECT_MS) handler.postDelayed(() -> tellApple(service), delay);
                        // Xiaomi Wear needs a moment to log in to the watch before it can ask anything.
                        if (Accessories.isWearable(d)) for (long delay : ASK_AFTER_CONNECT_MS) handler.postDelayed(ask, delay);
                        return;
                    }
                    int state = intent.getIntExtra(BluetoothProfile.EXTRA_STATE, BluetoothProfile.STATE_DISCONNECTED);
                    if (state == BluetoothProfile.STATE_CONNECTED) {
                        if (d.getBondState() == BluetoothDevice.BOND_BONDED) buds.connected(service, d);
                    } else if (state == BluetoothProfile.STATE_DISCONNECTED) {
                        buds.disconnected(d);
                    }
                } catch (Throwable t) {
                    hooks.failOnce("buds connection", t);
                }
            }
        }, filter, Context.RECEIVER_EXPORTED);
    }

    private void tellApple(Context service) {
        hooks.install("apple models", () -> {
            Map<String, Integer> before = apple.all();
            apple.refresh();
            apple.all().forEach((mac, number) -> {
                Link.apple(service, mac, number, airPods.channel(mac));
                // Just paired: until now nobody knew what it is.
                if (!number.equals(before.get(mac))) airPods.startAgain(mac);
            });
        });
    }

    private void received(Context service, Snapshot raw) {
        BluetoothDevice device = Accessories.paired(service.getSystemService(BluetoothManager.class).getAdapter(), raw.mac(), raw.name());
        if (device == null) {
            hooks.infoOnce("no paired device for " + Snapshot.mask(raw.mac()) + " (" + raw.name() + ")");
            return;
        }
        Snapshot s = raw.withMac(device.getAddress());
        known.put(s.mac(), s);
        Link.send(service, Link.PKG_MY_DEVICES, s);
        if (!s.hasBattery()) return;
        try {
            if (!(Boolean) Hooks.call(device, "isConnected")) return;
            updateBatteryLevel.invoke(getRemoteDevices.invoke(service), device, s.battery(), true);
            hooks.infoOnce("battery is live for " + Snapshot.mask(s.mac()));
        } catch (ReflectiveOperationException e) {
            hooks.failOnce("battery update", e);
        }
    }
}
