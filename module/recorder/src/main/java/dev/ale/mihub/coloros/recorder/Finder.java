package dev.ale.mihub.coloros.recorder;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/** Looks for a few seconds which paired accessories are here. Signals of all others are ignored. */
@SuppressLint("MissingPermission")
public final class Finder {
    public enum Place { CONNECTED, NEARBY, PAIRED }

    public record Found(BluetoothDevice device, Place place) { }

    private static final long LOOK_MS = 4000;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Set<String> heard = new HashSet<>();
    private final ScanCallback scan = new ScanCallback() {
        // On the main thread, like everything here.
        @Override public void onScanResult(int type, ScanResult r) { heard.add(r.getDevice().getAddress()); }
    };
    private BluetoothLeScanner scanner;

    public void start(Context context, Consumer<List<Found>> done) {
        cancel();
        heard.clear();
        BluetoothAdapter a = context.getSystemService(BluetoothManager.class).getAdapter();
        scanner = a == null || !a.isEnabled() ? null : a.getBluetoothLeScanner();
        if (scanner != null) try {
            scanner.startScan(null, new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), scan);
        } catch (RuntimeException e) {
            // Connected ones are still found.
            scanner = null;
        }
        main.postDelayed(() -> {
            cancel();
            List<Found> out = new ArrayList<>();
            for (BluetoothDevice d : Recorder.paired(context))
                out.add(new Found(d, Boolean.TRUE.equals(Recorder.hidden(d, "isConnected")) ? Place.CONNECTED : heard.contains(d.getAddress()) ? Place.NEARBY : Place.PAIRED));
            out.sort(Comparator.comparing(Found::place));
            done.accept(out);
        }, LOOK_MS);
    }

    public void cancel() {
        main.removeCallbacksAndMessages(null);
        BluetoothLeScanner s = scanner;
        scanner = null;
        if (s != null) try {
            s.stopScan(scan);
        } catch (RuntimeException ignored) {
            // Bluetooth was switched off in between.
        }
    }
}
