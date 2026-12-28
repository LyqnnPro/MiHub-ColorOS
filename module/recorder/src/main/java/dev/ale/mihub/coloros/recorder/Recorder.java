package dev.ale.mihub.coloros.recorder;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothClass;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothHeadset;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.BluetoothSocket;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanRecord;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelUuid;
import android.os.SystemClock;
import android.util.SparseArray;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import dev.ale.mihub.coloros.BuildConfig;
import dev.ale.mihub.coloros.buds.Battery;
import dev.ale.mihub.coloros.buds.BudsSession;
import dev.ale.mihub.coloros.buds.BudsTalk;
import dev.ale.mihub.coloros.buds.HuaweiTalk;
import dev.ale.mihub.coloros.buds.SamsungTalk;

/**
 * Listens to one paired accessory with what every app may do. It never pairs, unpairs or changes a setting. Only earbuds whose language it
 * knows are asked for their battery or state. All other lines are opened and listened to.
 */
@SuppressLint("MissingPermission")
public final class Recorder {
    public enum State { IDLE, PROBING, LISTENING, DONE }

    private static final String BATTERY_CHANGED = "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED", BATTERY_LEVEL = "android.bluetooth.device.extra.BATTERY_LEVEL";
    private static final int SDP_S = 8, GATT_S = 15, LINE_MS = 10_000;
    /** Advertising counts only right next to the phone: everything further away belongs to somebody else. */
    private static final int NEAR = -50, MOST_SENDERS = 12, MOST_PER_SENDER = 40;
    /** Makers whose headset messages Android passes on: Bluetooth SIG company numbers. */
    private static final int[] COMPANIES = {10, 15, 29, 76, 85, 87, 101, 103, 117, 120, 158, 196, 204, 224, 272, 301, 343, 474, 494, 637, 688, 911, 989, 1177, 1447, 1452, 1494, 1660, 2085, 2425, 2447, 2524};
    private static final Map<String, String> READABLE = Map.of("2a19", "battery", "2a24", "model", "2a26", "firmware", "2a29", "maker");

    private static final Recorder INSTANCE = new Recorder();

    public static Recorder get() { return INSTANCE; }

    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<BluetoothSocket> open = new CopyOnWriteArrayList<>();
    /** Lines whose accessory answers only when asked. */
    private final Map<BluetoothSocket, LineReader> askers = new ConcurrentHashMap<>();
    private Context context;
    private BluetoothDevice device;
    private Scrub scrub;
    private volatile Report report;
    private volatile State state = State.IDLE;
    private volatile Thread worker;
    private volatile CountDownLatch services;
    private volatile BluetoothGatt gatt;
    private ScanCallback scan;
    private Runnable listener;
    private String model = "";
    private boolean audio;
    private volatile boolean refused;

    private Recorder() { }

    public State state() { return state; }

    public Report report() { return report; }

    public String model() { return model; }

    public boolean isAudio() { return audio; }

    /** The accessory has data lines, but opened none for us. Mostly the app of its maker holds them. */
    public boolean isRefused() { return refused; }

    /** Called on the main thread after every news. */
    public void listen(Runnable r) { listener = r; }

    private void changed() {
        main.post(() -> { if (listener != null) listener.run(); });
    }

    private void add(String line) {
        Report r = report;
        if (r == null || state == State.DONE) return;
        r.add(line);
        changed();
    }

    public void mark(String text) {
        report.mark(scrub.text(text));
        changed();
        // So the report shows what the step changed.
        if (!askers.isEmpty()) new Thread(() -> askers.forEach((s, reader) -> {
            try {
                reader.ask(s.getOutputStream());
            } catch (IOException e) {
                // The reader notes the end of its line.
            }
        }), "MiHubRecorderAsk").start();
    }

    public void start(Context c, BluetoothDevice d, String modelName) {
        if (state == State.PROBING || state == State.LISTENING) return;
        context = c.getApplicationContext();
        device = d;
        model = modelName;
        scrub = new Scrub(d.getAddress(), d.getName(), d.getAlias());
        report = new Report(SystemClock::elapsedRealtime);
        state = State.PROBING;
        refused = false;
        BluetoothClass k = d.getBluetoothClass();
        audio = k != null && k.getMajorDeviceClass() == BluetoothClass.Device.Major.AUDIO_VIDEO;
        add("recorder " + BuildConfig.VERSION_NAME + ", accessory: " + model);
        add("phone: " + Build.BRAND + " " + Build.MODEL + ", Android " + Build.VERSION.RELEASE + " (" + Build.VERSION.SDK_INT + "), " + Build.DISPLAY);
        add(String.format(Locale.ROOT, "class %06X, radio %s, connected %s, battery %s", k == null ? 0 : k.hashCode(),
                switch (d.getType()) { case 1 -> "classic"; case 2 -> "low energy"; case 3 -> "both"; default -> "unknown"; }, hidden(d, "isConnected"), hidden(d, "getBatteryLevel")));
        register();
        startScan();
        Thread t = worker = new Thread(this::probe, "MiHubRecorder");
        t.start();
        changed();
    }

    /** Not part of the official interface, so it may be missing. */
    static Object hidden(BluetoothDevice device, String method) {
        try {
            return BluetoothDevice.class.getMethod(method).invoke(device);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return "unknown";
        }
    }

    public void stop() {
        if (state != State.PROBING && state != State.LISTENING) return;
        add("end");
        state = State.DONE;
        Thread t = worker;
        if (t != null) t.interrupt();
        try {
            context.unregisterReceiver(events);
        } catch (IllegalArgumentException ignored) {
            // Was not registered.
        }
        stopScan();
        BluetoothGatt g = gatt;
        if (g != null) g.close();
        gatt = null;
        // Closing may wait for the other side.
        List<BluetoothSocket> all = new ArrayList<>(open);
        open.clear();
        new Thread(() -> all.forEach(Recorder::close), "MiHubRecorderEnd").start();
        changed();
    }

    public void reset() {
        stop();
        state = State.IDLE;
        report = null;
        changed();
    }

    // What Android tells every app that may use Bluetooth.

    private final BroadcastReceiver events = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            @SuppressWarnings("deprecation") BluetoothDevice d = i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
            if (d == null || !d.equals(device) || i.getAction() == null) return;
            switch (i.getAction()) {
                case BluetoothDevice.ACTION_UUID -> {
                    CountDownLatch l = services;
                    if (l != null) l.countDown();
                }
                case BATTERY_CHANGED -> add("android: battery " + i.getIntExtra(BATTERY_LEVEL, -1));
                case BluetoothHeadset.ACTION_VENDOR_SPECIFIC_HEADSET_EVENT -> {
                    Object args = i.getSerializableExtra(BluetoothHeadset.EXTRA_VENDOR_SPECIFIC_HEADSET_EVENT_ARGS);
                    add("headset: " + scrub.text(i.getStringExtra(BluetoothHeadset.EXTRA_VENDOR_SPECIFIC_HEADSET_EVENT_CMD) + " "
                            + (args instanceof Object[] a ? Arrays.toString(a) : args)) + " companies " + i.getCategories());
                }
                default -> {
                    int s = i.getIntExtra(BluetoothProfile.EXTRA_STATE, -1);
                    // Known since Android 13. Without it, the end of our own low energy question looks like the accessory left.
                    String way = switch (i.getIntExtra("android.bluetooth.device.extra.TRANSPORT", 0)) { case 1 -> ", classic"; case 2 -> ", low energy"; default -> ""; };
                    add("android: " + i.getAction().replaceFirst("^android\\.bluetooth\\.", "") + (s < 0 ? "" : " " + s) + way);
                }
            }
        }
    };

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    private void register() {
        IntentFilter f = new IntentFilter();
        for (String a : new String[]{BluetoothDevice.ACTION_UUID, BATTERY_CHANGED, BluetoothHeadset.ACTION_VENDOR_SPECIFIC_HEADSET_EVENT, BluetoothDevice.ACTION_ACL_CONNECTED,
                BluetoothDevice.ACTION_ACL_DISCONNECTED, BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED, "android.bluetooth.a2dp.profile.action.CONNECTION_STATE_CHANGED",
                "android.bluetooth.a2dp.profile.action.PLAYING_STATE_CHANGED"}) f.addAction(a);
        for (int c : COMPANIES) f.addCategory(BluetoothHeadset.VENDOR_SPECIFIC_HEADSET_EVENT_COMPANY_ID_CATEGORY + "." + c);
        // All of these can be sent by Android itself only. Bluetooth runs under its own number, so "not exported" would shut it out.
        if (Build.VERSION.SDK_INT >= 33) context.registerReceiver(events, f, Context.RECEIVER_EXPORTED);
        else context.registerReceiver(events, f);
    }

    // The accessory's own services, one after the other.

    private void probe() {
        try {
            TreeSet<String> uuids = askServices();
            StringBuilder s = new StringBuilder("services:");
            for (String u : uuids) s.append(' ').append(Lines.brief(u));
            add(uuids.isEmpty() ? "services: none" : s.toString());
            if (device.getType() != BluetoothDevice.DEVICE_TYPE_CLASSIC) askLowEnergy();
            List<String> lines = Lines.toTry(uuids);
            for (String u : lines) {
                if (Thread.interrupted()) return;
                openLine(u);
            }
            if (state != State.PROBING) return;
            add("listening, lines open: " + open.size());
            refused = !lines.isEmpty() && open.isEmpty();
            state = State.LISTENING;
            changed();
        } catch (InterruptedException e) {
            // Stopped by the tester.
        } catch (RuntimeException e) {
            add("probe failed: " + scrub.text(e.toString()));
            if (state == State.PROBING) state = State.LISTENING;
            changed();
        }
    }

    private TreeSet<String> askServices() throws InterruptedException {
        services = new CountDownLatch(1);
        if (device.fetchUuidsWithSdp()) add(services.await(SDP_S, TimeUnit.SECONDS) ? "services: answered" : "services: no answer, using the known ones");
        TreeSet<String> out = new TreeSet<>();
        ParcelUuid[] known = device.getUuids();
        if (known != null) for (ParcelUuid u : known) out.add(u.toString().toLowerCase(Locale.ROOT));
        return out;
    }

    private void askLowEnergy() throws InterruptedException {
        CountDownLatch done = new CountDownLatch(1);
        BluetoothGattCallback cb = new BluetoothGattCallback() {
            private final Deque<BluetoothGattCharacteristic> wanted = new ArrayDeque<>();

            @Override
            public void onConnectionStateChange(BluetoothGatt g, int status, int now) {
                add("low energy: status " + status + (now == BluetoothProfile.STATE_CONNECTED ? ", connected" : ", not connected"));
                if (now != BluetoothProfile.STATE_CONNECTED || !g.discoverServices()) done.countDown();
            }

            @Override
            public void onServicesDiscovered(BluetoothGatt g, int status) {
                for (BluetoothGattService s : g.getServices()) {
                    StringBuilder line = new StringBuilder("low energy service " + Lines.brief(s.getUuid().toString()) + ":");
                    for (BluetoothGattCharacteristic c : s.getCharacteristics()) {
                        String u = Lines.brief(c.getUuid().toString());
                        line.append(' ').append(u).append('/').append(Integer.toHexString(c.getProperties()));
                        if (READABLE.containsKey(u) && (c.getProperties() & BluetoothGattCharacteristic.PROPERTY_READ) != 0) wanted.add(c);
                    }
                    add(line.toString());
                }
                next(g);
            }

            private void next(BluetoothGatt g) {
                while (!wanted.isEmpty()) if (g.readCharacteristic(wanted.poll())) return;
                done.countDown();
            }

            // Android 12 calls only the old one. Newer versions call the new one, which leads here.
            @Override
            @SuppressWarnings("deprecation")
            public void onCharacteristicRead(BluetoothGatt g, BluetoothGattCharacteristic c, int status) {
                byte[] v = c.getValue();
                String u = Lines.brief(c.getUuid().toString());
                if (status == BluetoothGatt.GATT_SUCCESS && v != null)
                    add("low energy " + READABLE.get(u) + ": " + (u.equals("2a19") ? scrub.bytes(v, v.length) + " (hex)" : scrub.text(new String(v, StandardCharsets.UTF_8))));
                next(g);
            }
        };
        BluetoothGatt g = gatt = device.connectGatt(context, false, cb, BluetoothDevice.TRANSPORT_LE);
        try {
            if (g == null || !done.await(GATT_S, TimeUnit.SECONDS)) add("low energy: no complete answer");
        } finally {
            gatt = null;
            if (g != null) {
                g.disconnect();
                g.close();
            }
        }
    }

    private void openLine(String uuid) {
        String name = "line " + Lines.brief(uuid);
        BluetoothSocket s = null;
        try {
            BluetoothSocket socket = s = device.createRfcommSocketToServiceRecord(UUID.fromString(uuid));
            // Connecting has no time limit of its own.
            Runnable limit = () -> new Thread(() -> close(socket), "MiHubRecorderLimit").start();
            main.postDelayed(limit, LINE_MS);
            try {
                s.connect();
            } finally {
                main.removeCallbacks(limit);
            }
            if (state != State.PROBING) {
                close(s);
                return;
            }
            open.add(s);
            add(name + ": open");
            Thread t = new Thread(() -> read(socket, uuid, name), "MiHubRecorderLine");
            t.setDaemon(true);
            t.start();
        } catch (IOException | RuntimeException e) {
            add(name + ": closed to us, " + scrub.text(String.valueOf(e.getMessage())));
            if (s != null) close(s);
        }
    }

    private void read(BluetoothSocket s, String uuid, String name) {
        try {
            BudsTalk talk = languageOf(uuid, b -> add("MiHub understands: left " + b.left() + ", right " + b.right() + ", case " + b.box() + ", charging " + b.charging()));
            LineReader reader = new LineReader(uuid, scrub, talk, this::add);
            if (talk instanceof SoundcoreAsk) askers.put(s, reader);
            reader.read(s.getInputStream(), s.getOutputStream());
            add(name + ": ended");
        } catch (IOException e) {
            add(name + ": ended, " + scrub.text(String.valueOf(e.getMessage())));
        } catch (InterruptedException | RuntimeException e) {
            add(name + ": stopped, " + scrub.text(e.toString()));
        } finally {
            askers.remove(s);
            open.remove(s);
            close(s);
            changed();
        }
    }

    /** Null: a language we do not know, so we stay silent. */
    private BudsTalk languageOf(String uuid, Consumer<Battery> to) {
        String n = model.toLowerCase(Locale.ROOT);
        boolean samsung = n.contains("galaxy") || n.contains("samsung"), huawei = n.contains("huawei") || n.contains("honor") || n.contains("freebuds") || n.contains("freeclip");
        return switch (uuid) {
            case Lines.XIAOMI -> new BudsSession(to);
            case Lines.SAMSUNG -> new SamsungTalk(false, Build.VERSION.SDK_INT, to);
            case Lines.SAMSUNG_2019 -> new SamsungTalk(true, Build.VERSION.SDK_INT, to);
            case Lines.SERIAL -> SoundcoreAsk.is(n) && audio ? new SoundcoreAsk() : huawei && audio ? new HuaweiTalk(to) : samsung && audio ? new SamsungTalk(false, Build.VERSION.SDK_INT, to) : null;
            default -> uuid.startsWith(SoundcoreAsk.LINE) ? new SoundcoreAsk() : null;
        };
    }

    private static void close(BluetoothSocket s) {
        try {
            s.close();
        } catch (IOException ignored) {
            // Already closed.
        }
    }

    // What accessories call out when their case is opened next to the phone.

    private void startScan() {
        BluetoothAdapter a = context.getSystemService(BluetoothManager.class).getAdapter();
        BluetoothLeScanner s = a == null ? null : a.getBluetoothLeScanner();
        if (s == null) return;
        Map<String, Integer> senders = new HashMap<>(), counts = new HashMap<>();
        Map<String, String> last = new HashMap<>();
        scan = new ScanCallback() {
            @Override
            public void onScanResult(int type, ScanResult r) {
                String from = r.getDevice().getAddress();
                boolean ours = from.equals(device.getAddress());
                ScanRecord rec = r.getScanRecord();
                if (rec == null || !ours && r.getRssi() < NEAR) return;
                String data = describe(rec, ours);
                if (data.isEmpty() || data.equals(last.get(from))) return;
                if (!senders.containsKey(from) && senders.size() >= MOST_SENDERS || counts.merge(from, 1, Integer::sum) > MOST_PER_SENDER) return;
                last.put(from, data);
                senders.putIfAbsent(from, senders.size() + 1);
                add("nearby " + (ours ? "(this accessory)" : senders.get(from)) + ", strength " + r.getRssi() + ":" + data);
            }

            @Override public void onScanFailed(int error) { add("nearby: not possible, " + error); }
        };
        try {
            s.startScan(null, new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).setLegacy(false).build(), scan);
        } catch (RuntimeException e) {
            scan = null;
            add("nearby: not possible, " + scrub.text(e.toString()));
        }
    }

    /** Names are left out: they may belong to a neighbour. */
    private String describe(ScanRecord r, boolean ours) {
        StringBuilder s = new StringBuilder();
        SparseArray<byte[]> makers = r.getManufacturerSpecificData();
        for (int i = 0; makers != null && i < makers.size(); i++)
            if (ours || Lines.isAccessoryCall(makers.keyAt(i), makers.valueAt(i))) s.append(" maker ").append(makers.keyAt(i)).append(" = ").append(scrub.bytes(makers.valueAt(i), makers.valueAt(i).length));
        for (Map.Entry<ParcelUuid, byte[]> e : r.getServiceData().entrySet())
            s.append(" service ").append(Lines.brief(e.getKey().toString())).append(" = ").append(scrub.bytes(e.getValue(), e.getValue().length));
        return s.toString();
    }

    private void stopScan() {
        ScanCallback c = scan;
        scan = null;
        BluetoothAdapter a = context.getSystemService(BluetoothManager.class).getAdapter();
        BluetoothLeScanner s = a == null ? null : a.getBluetoothLeScanner();
        if (c == null || s == null) return;
        try {
            s.stopScan(c);
        } catch (RuntimeException ignored) {
            // Bluetooth was switched off in between.
        }
    }

    public static List<BluetoothDevice> paired(Context c) {
        BluetoothAdapter a = c.getSystemService(BluetoothManager.class).getAdapter();
        Collection<BluetoothDevice> all = a == null || !a.isEnabled() ? List.of() : a.getBondedDevices();
        List<BluetoothDevice> out = new ArrayList<>();
        for (BluetoothDevice d : all) {
            int major = d.getBluetoothClass() == null ? 0 : d.getBluetoothClass().getMajorDeviceClass();
            if (major != BluetoothClass.Device.Major.PHONE && major != BluetoothClass.Device.Major.COMPUTER) out.add(d);
        }
        return out;
    }
}
