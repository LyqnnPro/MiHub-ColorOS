package dev.ale.mihub.coloros;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.content.Context;
import android.os.Build;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

import dev.ale.mihub.coloros.buds.Battery;
import dev.ale.mihub.coloros.buds.BudsSession;
import dev.ale.mihub.coloros.buds.BudsTalk;
import dev.ale.mihub.coloros.buds.HuaweiTalk;
import dev.ale.mihub.coloros.buds.SamsungTalk;

/** Keeps one data connection per pair of connected earbuds whose language we know: Xiaomi, Samsung, Huawei and Honor. */
@SuppressLint("MissingPermission")
final class BudsLink {
    /** Leaves the first moments to the audio connection. */
    private static final long[] DELAYS_MS = {8_000, 15_000, 60_000};

    private final Hooks hooks;
    private final BiConsumer<BluetoothDevice, Battery> onBattery;
    private final Map<String, Worker> workers = new ConcurrentHashMap<>();

    BudsLink(Hooks hooks, BiConsumer<BluetoothDevice, Battery> onBattery) {
        this.hooks = hooks;
        this.onBattery = onBattery;
    }

    /** The service to connect to, and who speaks there. */
    record Line(Brand brand, String uuid, Function<Consumer<Battery>, BudsTalk> talk) { }

    /** Null: we do not know the language of these earbuds, or it is no audio device. */
    static Line lineOf(Brand brand, Kind kind, Set<String> uuids) {
        if (brand == null) return null;
        if (brand == Brand.XIAOMI) return uuids.contains(Kind.UUID_BUDS) ? new Line(brand, Kind.UUID_BUDS, BudsSession::new) : null;
        if (!kind.isAudio()) return null;
        boolean serial = uuids.contains(Brand.UUID_SERIAL);
        if (brand == Brand.HUAWEI || brand == Brand.HONOR) return serial ? new Line(brand, Brand.UUID_SERIAL, HuaweiTalk::new) : null;
        if (brand != Brand.SAMSUNG) return null;
        boolean first = uuids.contains(Brand.UUID_SAMSUNG_2019);
        String uuid = first ? Brand.UUID_SAMSUNG_2019 : uuids.contains(Brand.UUID_SAMSUNG) ? Brand.UUID_SAMSUNG : serial ? Brand.UUID_SERIAL : null;
        return uuid == null ? null : new Line(brand, uuid, to -> new SamsungTalk(first, Build.VERSION.SDK_INT, to));
    }

    /** Earbuds accept one data connection. The maker's own app needs it more than we do. */
    private static String otherApp(Context context, Brand brand) {
        List<String> apps = new java.util.ArrayList<>(brand.earApps);
        apps.add(Brand.PAIRFREE);
        for (String p : apps) if (HomeCards.enabled(context, p)) return p;
        return null;
    }

    void connected(Context context, BluetoothDevice device) {
        Line line = lineOf(Accessories.brandOf(device), Accessories.kindOf(device), Accessories.uuidsOf(device));
        if (line == null) return;
        String name = "earbuds " + line.brand().label, other = otherApp(context, line.brand());
        if (other != null) {
            hooks.note(name, "left to " + other);
            return;
        }
        workers.computeIfAbsent(device.getAddress(), k -> {
            Worker w = new Worker(device, line, name);
            w.start();
            return w;
        });
    }

    void disconnected(BluetoothDevice device) {
        Worker w = workers.remove(device.getAddress());
        if (w != null) w.close();
    }

    private final class Worker extends Thread {
        private final BluetoothDevice device;
        private final Line line;
        private final String name;
        private volatile BluetoothSocket socket;
        private volatile boolean closed;
        private boolean heard;

        Worker(BluetoothDevice device, Line line, String name) {
            super("MiHubBuds");
            this.device = device;
            this.line = line;
            this.name = name;
            setDaemon(true);
        }

        @Override
        public void run() {
            try {
                for (long delay : DELAYS_MS) {
                    Thread.sleep(delay);
                    if (closed) return;
                    try {
                        talk();
                    } catch (IOException e) {
                        if (!closed) hooks.note(name, (heard ? "worked, then ended: " : "no line: ") + e.getMessage());
                    } finally {
                        closeSocket();
                    }
                    if (closed) return;
                }
            } catch (InterruptedException ignored) {
                // Closed while waiting.
            } catch (Throwable t) {
                hooks.failOnce("buds link", t);
            } finally {
                workers.remove(device.getAddress(), this);
            }
        }

        private void talk() throws IOException {
            socket = device.createRfcommSocketToServiceRecord(UUID.fromString(line.uuid()));
            if (closed) return;
            socket.connect();
            hooks.note(name, "connected, no battery yet");
            BudsTalk talk = line.talk().apply(b -> {
                if (!heard) hooks.note(name, "battery received");
                heard = true;
                onBattery.accept(device, b);
            });
            byte[] hello = talk.start();
            if (hello.length > 0) socket.getOutputStream().write(hello);
            byte[] data = new byte[1024];
            for (int n; !closed && (n = socket.getInputStream().read(data)) >= 0; ) {
                for (byte[] reply : talk.feed(data, n)) socket.getOutputStream().write(reply);
            }
        }

        void close() {
            closed = true;
            closeSocket();
            interrupt();
        }

        private void closeSocket() {
            BluetoothSocket s = socket;
            if (s == null) return;
            try {
                s.close();
            } catch (IOException ignored) {
                // Already closed.
            }
        }
    }
}
