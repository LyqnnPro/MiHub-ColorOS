package dev.ale.mihub.coloros.ui;

import android.Manifest;
import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.content.Context;
import android.content.pm.PackageManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import dev.ale.mihub.coloros.Accessories;
import dev.ale.mihub.coloros.Hub;

/** What an ordinary app may see without root: paired accessories, whether they are connected, and their battery. */
@SuppressLint("MissingPermission")
final class Local {
    private Local() { }

    static boolean allowed(Context c) {
        return c.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED;
    }

    static List<Device> devices(Context c) {
        List<Device> out = new ArrayList<>();
        BluetoothManager m = c.getSystemService(BluetoothManager.class);
        BluetoothAdapter a = m == null ? null : m.getAdapter();
        if (a == null || !allowed(c)) return out;
        try {
            Set<BluetoothDevice> paired = a.getBondedDevices();
            if (paired != null) for (BluetoothDevice d : paired) {
                if (!Accessories.isAccessory(d)) continue;
                boolean on = Boolean.TRUE.equals(ask(d, "isConnected"));
                int battery = on && ask(d, "getBatteryLevel") instanceof Integer i && i >= 0 && i <= 100 ? i : -1;
                String id = Accessories.idOf(d), name = d.getName();
                out.add(new Device(id, name == null ? "Bluetooth" : name, Accessories.kindOf(d),
                        Accessories.isOurs(d) ? Hub.FROM_BLUETOOTH : Hub.FROM_COLOROS, true, false, on, battery, "", "",
                        prefs(c).getString(id, null), false, false, false, null, 0, false, 0, Accessories.brandOf(d), ""));
            }
        } catch (SecurityException e) {
            // The permission was taken back this moment.
        }
        return out;
    }

    static void setIcon(Context c, String id, String spec) {
        if (spec == null) prefs(c).edit().remove(id).apply();
        else prefs(c).edit().putString(id, spec).apply();
    }

    private static android.content.SharedPreferences prefs(Context c) { return c.getSharedPreferences("local_icons", 0); }

    /** Not part of the official interface, so a missing answer is normal. */
    private static Object ask(BluetoothDevice d, String method) {
        try {
            return BluetoothDevice.class.getMethod(method).invoke(d);
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }
}
