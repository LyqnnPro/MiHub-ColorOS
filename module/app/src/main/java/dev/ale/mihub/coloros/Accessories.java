package dev.ale.mihub.coloros;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothClass;
import android.bluetooth.BluetoothDevice;
import android.os.ParcelUuid;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** Decides which paired Bluetooth devices are accessories, and which of them get a card from us. Phones, computers and TVs do not. */
public final class Accessories {
    private static final int MAJOR_AUDIO_VIDEO = 0x0400, MAJOR_PERIPHERAL = 0x0500, MAJOR_WEARABLE = 0x0700,
            MAJOR_HEALTH = 0x0900, MAJOR_UNCATEGORIZED = 0x1F00, MAJOR_MASK = 0x1F00, VIDEO_MONITOR = 0x0430;

    private Accessories() { }

    /** Everything worn, heard or held. Computers, tablets, phones and TVs are not accessories, whatever their brand. */
    static boolean isAccessory(int deviceClass) {
        int major = deviceClass & MAJOR_MASK;
        return major == MAJOR_WEARABLE || major == MAJOR_HEALTH || major == MAJOR_PERIPHERAL || major == MAJOR_UNCATEGORIZED
                || major == 0 || (major == MAJOR_AUDIO_VIDEO && deviceClass < VIDEO_MONITOR);
    }

    public static boolean isAccessory(BluetoothDevice d) { return isAccessory(classOf(d)); }

    /** The same number My Devices uses for this device. */
    public static String idOf(BluetoothDevice d) { return OwnRows.idOf(d.getAddress()); }

    static boolean isXiaomi(int deviceClass, String name, Set<String> uuids) {
        return isAccessory(deviceClass) && Brand.of(name, uuids) == Brand.XIAOMI;
    }

    /**
     * ColorOS makes cards for headphones of every maker, but for watches and bands only of its own family. We add everything from Xiaomi,
     * and the watches and bands of all others. The OPPO family stays with ColorOS.
     */
    static boolean isOurs(int deviceClass, String name, Set<String> uuids) {
        if (!isAccessory(deviceClass)) return false;
        Brand b = Brand.of(name, uuids);
        return b == Brand.XIAOMI || b != Brand.OPPO && Kind.ofBluetooth(deviceClass, name, uuids).isWearable();
    }

    @SuppressLint("MissingPermission")
    public static boolean isOurs(BluetoothDevice d) { return isOurs(classOf(d), d.getName(), uuidsOf(d)); }

    @SuppressLint("MissingPermission")
    public static Brand brandOf(BluetoothDevice d) { return Brand.of(d.getName(), uuidsOf(d)); }

    @SuppressLint("MissingPermission")
    public static boolean isXiaomi(BluetoothDevice d) { return isXiaomi(classOf(d), d.getName(), uuidsOf(d)); }

    @SuppressLint("MissingPermission")
    public static Kind kindOf(BluetoothDevice d) { return Kind.ofBluetooth(classOf(d), d.getName(), uuidsOf(d)); }

    /** A watch or band that Xiaomi's fitness apps can know. */
    static boolean isWearable(BluetoothDevice d) { return kindOf(d).isWearable() && isXiaomi(d); }

    @SuppressLint("MissingPermission")
    private static int classOf(BluetoothDevice d) {
        BluetoothClass c = d.getBluetoothClass();
        return c == null ? MAJOR_UNCATEGORIZED : c.getDeviceClass();
    }

    @SuppressLint("MissingPermission")
    static Set<String> uuidsOf(BluetoothDevice d) {
        Set<String> out = new HashSet<>();
        ParcelUuid[] uuids = d.getUuids();
        if (uuids != null) for (ParcelUuid u : uuids) if (u != null) out.add(u.toString().toLowerCase(Locale.ROOT));
        return out;
    }

    /** By address. If the companion app knows another address, by a name that only one paired device has. */
    @SuppressLint("MissingPermission")
    static BluetoothDevice paired(BluetoothAdapter adapter, String mac, String name) {
        if (adapter == null || adapter.getBondedDevices() == null) return null;
        BluetoothDevice byName = null;
        int sameName = 0;
        for (BluetoothDevice d : adapter.getBondedDevices()) {
            if (mac.equals(d.getAddress())) return d;
            if (name != null && !name.isEmpty() && name.equals(d.getName())) {
                byName = d;
                sameName++;
            }
        }
        return sameName == 1 ? byName : null;
    }
}
