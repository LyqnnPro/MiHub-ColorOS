package dev.ale.mihub.coloros.ui;

import android.app.BroadcastOptions;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.util.LruCache;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.function.Consumer;

import dev.ale.mihub.coloros.BuildConfig;
import dev.ale.mihub.coloros.Hub;
import io.github.libxposed.service.XposedService;
import io.github.libxposed.service.XposedServiceHelper;

/** Everything the pages know: the framework, the hooked apps and the devices. Lives as long as the app. */
final class Client {
    static final String MY_DEVICES = "com.heytap.mydevices", BLUETOOTH = "com.android.bluetooth",
            FITNESS = "com.xiaomi.wearable", FITNESS_CHINA = "com.mi.health", HOME = "com.xiaomi.smarthome", MI_WIFI = "com.xiaomi.router",
            ZEPP_LIFE = "com.xiaomi.hm.health", EARBUDS = "com.mi.earphone", HUAWEI_HEALTH = "com.huawei.health";
    /** The apps that manage root, with their names. */
    private static final String[][] ROOT_APPS = {{"me.weishu.kernelsu", "KernelSU"}, {"com.rifsxd.ksunext", "KernelSU Next"}, {"com.topjohnwu.magisk", "Magisk"}, {"me.bmax.apatch", "APatch"},
            {"com.sukisu.nova", "SukiSU"}, {"com.sukisu.ultra", "SukiSU"}};
    static final List<String> SCOPE = List.of(MY_DEVICES, BLUETOOTH, FITNESS, FITNESS_CHINA, HOME, MI_WIFI);
    /** ColorOS's Shelf. Needed for steps only, so it is no part of the setup. */
    static final String SHELF = dev.ale.mihub.coloros.Steps.SHELF;
    private static final int TRIES = 14;
    private static final long TRY_MS = 600;

    private static Client instance;

    final Context context;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Handler worker;
    private final Handler loader;
    private final IBinder callback;
    private final Set<Runnable> listeners = new CopyOnWriteArraySet<>();
    private final LruCache<String, Bitmap> pictures = new LruCache<>(24 << 20) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };

    /** Reports of the hooked processes, by process name. */
    final Map<String, Bundle> reports = new ConcurrentHashMap<>();
    volatile XposedService framework;
    volatile List<Device> devices = List.of();
    /** False until the first search has an answer or gave up. */
    volatile boolean settled;
    volatile boolean loaded;
    private int tries, unsureLoads;

    private Client(Context context) {
        this.context = context;
        HandlerThread w = new HandlerThread("hub"), l = new HandlerThread("pictures");
        w.start();
        l.start();
        worker = new Handler(w.getLooper());
        loader = new Handler(l.getLooper());
        callback = Hub.serve(this::isHookedApp, (method, args) -> {
            String process = args.getString(Hub.PROCESS);
            if (process == null) return null;
            reports.put(process, args);
            if (args.getBoolean(Hub.OK) && MY_DEVICES.equals(process)) worker.post(this::load);
            changed();
            return null;
        }, t -> { });
    }

    static void start(Context context) {
        instance = new Client(context);
        instance.watchBluetooth();
        XposedServiceHelper.registerListener(new XposedServiceHelper.OnServiceListener() {
            @Override
            public void onServiceBind(XposedService service) {
                instance.framework = service;
                instance.changed();
            }

            @Override
            public void onServiceDied(XposedService service) {
                instance.framework = null;
                instance.changed();
            }
        });
    }

    static Client get() { return instance; }

    private boolean isHookedApp(int uid) {
        String[] names = context.getPackageManager().getPackagesForUid(uid);
        if (names != null) for (String n : names) if (SCOPE.contains(n) || SHELF.equals(n)) return true;
        return false;
    }

    void listen(Runnable r) { listeners.add(r); }

    void forget(Runnable r) { listeners.remove(r); }

    private void changed() { main.post(() -> listeners.forEach(Runnable::run)); }

    /** In its own thread: a slow connection must not hold up the pictures. */
    void askForUpdate() {
        new Thread(() -> {
            if (Updates.ask(context)) changed();
        }, "MiHubUpdate").start();
    }

    /** Looks for the hooked apps again. Called whenever a page comes to the front. */
    void connect() {
        worker.post(() -> {
            worker.removeCallbacksAndMessages(this);
            reports.values().removeIf(b -> b.getBinder(Hub.SERVICE) == null || !b.getBinder(Hub.SERVICE).isBinderAlive());
            tries = 0;
            unsureLoads = 0;
            search();
        });
    }

    private void search() {
        boolean all = tries == 0 || !linked();
        for (String p : SCOPE) if (all || !hasReport(p)) hello(p);
        if (StepsProvider.on(context) && (all || !hasReport(SHELF))) hello(SHELF);
        if (linked() && (tries > 2 || hasReport(BLUETOOTH))) {
            settled = true;
            changed();
        }
        // Xiaomi Home was asked when the list was read. Its answer is in the next one.
        if (tries == 3 && loaded) load();
        if (++tries < (linked() ? 4 : TRIES)) worker.postDelayed(this::search, this, TRY_MS);
        else {
            settled = true;
            changed();
        }
        // Without the framework there is nothing to wait for.
        if (framework == null && !linked() && tries >= 3) {
            settled = true;
            loadBasic();
            changed();
        }
    }

    /** Our code runs in this app and answered. */
    boolean hasReport(String packageName) {
        for (Bundle b : reports.values()) if (packageName.equals(b.getString(Hub.PACKAGE))) return true;
        return false;
    }

    private void hello(String target) {
        Bundle extras = new Bundle();
        extras.putBinder(Hub.CALLBACK, callback);
        context.sendBroadcast(new Intent(Hub.ACTION_HELLO).setPackage(target).putExtras(extras)
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND), null, BroadcastOptions.makeBasic().setShareIdentityEnabled(true).toBundle());
    }

    /** The setup is right, only the My Devices app is not running at the moment. */
    boolean asleep() { return settled && !linked() && framework != null && missingScope().isEmpty() && hasReport(BLUETOOTH); }

    /** ColorOS lets no app start My Devices, but its own Quick Settings panel does. So this opens the panel. */
    @android.annotation.SuppressLint("WrongConstant")
    void wake() {
        try {
            Object bar = context.getSystemService("statusbar");
            bar.getClass().getMethod("expandSettingsPanel").invoke(bar);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // The owner can open the panel by hand.
        }
        settled = false;
        changed();
        main.postDelayed(this::connect, 700);
    }


    private IBinder service() {
        Bundle b = reports.get(MY_DEVICES);
        IBinder s = b == null || !b.getBoolean(Hub.OK) ? null : b.getBinder(Hub.SERVICE);
        if (s != null && !s.isBinderAlive()) {
            reports.remove(MY_DEVICES);
            return null;
        }
        return s;
    }

    boolean linked() { return service() != null; }

    /** No Vector here, so probably no root: only what an ordinary app may do. */
    boolean basic() { return settled && framework == null && !linked(); }

    private void loadBasic() {
        List<Device> found = Local.devices(context);
        if (linked() || framework != null || found.equals(devices)) return;
        devices = found;
        changed();
    }

    private void watchBluetooth() {
        android.content.IntentFilter f = new android.content.IntentFilter("android.bluetooth.device.action.BATTERY_LEVEL_CHANGED");
        for (String a : new String[]{"ACL_CONNECTED", "ACL_DISCONNECTED", "BOND_STATE_CHANGED"}) f.addAction("android.bluetooth.device.action." + a);
        context.registerReceiver(new android.content.BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent i) {
                if (!basic()) return;
                worker.postDelayed(Client.this::loadBasic, 500);
                Tiles.refresh(context);
            }
        }, f, Context.RECEIVER_EXPORTED);
    }

    private void load() {
        Bundle b = Hub.call(service(), Hub.DEVICES, new Bundle());
        ArrayList<Bundle> list = b == null ? null : b.getParcelableArrayList(Hub.LIST, Bundle.class);
        if (list == null) return;
        List<Device> out = new ArrayList<>();
        for (Bundle d : list) {
            out.add(Device.of(d));
            newFace(d.getString(Hub.ID), d.getLong(Hub.FACE));
        }
        devices = out;
        loaded = true;
        for (Device d : out) {
            String version = OwnPicture.version(context, d);
            if (version == null || d.dressed() && version.equals(context.getSharedPreferences("dressed", 0).getString(d.id(), null))) continue;
            pictures.remove(d.id());
            dress(d);
        }
        // Xiaomi Home is still being asked. An "offline" takes two answers, so look again after that.
        if (unsureLoads < 3 && out.stream().anyMatch(Device::unsure)) {
            unsureLoads++;
            worker.postDelayed(this::load, this, 6_000);
        }
        changed();
    }

    Device device(String id) {
        for (Device d : devices) if (d.id().equals(id)) return d;
        return null;
    }

    private void replace(Device n) {
        List<Device> out = new ArrayList<>(devices);
        out.replaceAll(d -> d.id().equals(n.id()) ? n : d);
        devices = out;
        changed();
    }

    void show(Device d, boolean on, Consumer<Boolean> done) {
        Bundle a = new Bundle();
        a.putString(Hub.ID, d.id());
        a.putBoolean(Hub.VALUE, on);
        ask(Hub.SHOW, a, ok -> {
            if (ok) replace(d.withShown(on));
            done.accept(ok);
            // My Devices needs a moment to add the card and give it its state.
            if (ok) worker.postDelayed(this::load, 2_500);
        });
    }

    void icon(Device d, String spec, Consumer<Boolean> done) {
        if (basic()) {
            Local.setIcon(context, d.id(), spec);
            Tiles.refresh(context);
            replace(d.withPick(spec));
            done.accept(true);
            return;
        }
        Bundle a = new Bundle();
        a.putString(Hub.ID, d.id());
        a.putString(Hub.VALUE, spec);
        ask(Hub.ICON, a, ok -> {
            Device now = device(d.id());
            if (ok && now != null) replace(now.withPick(spec));
            done.accept(ok);
        });
    }

    private void ask(String method, Bundle args, Consumer<Boolean> done) {
        worker.post(() -> {
            Bundle b = Hub.call(service(), method, args);
            main.post(() -> done.accept(b != null && b.getBoolean(Hub.OK)));
        });
    }

    void openMyDevices(Consumer<android.app.PendingIntent> done) {
        worker.post(() -> {
            Bundle b = Hub.call(service(), Hub.OPEN, new Bundle());
            android.app.PendingIntent p = b == null ? null : b.getParcelable(Hub.INTENT, android.app.PendingIntent.class);
            main.post(() -> done.accept(p));
        });
    }

    /** Lets resting hooks try again. The app restarts, which takes a few seconds. */
    void retry(String process) {
        Bundle report = reports.remove(process);
        worker.post(() -> {
            if (report != null) Hub.call(report.getBinder(Hub.SERVICE), Hub.RETRY, new Bundle());
            worker.postDelayed(this::connect, 1_500);
        });
        changed();
    }

    /**
     * The best real picture there is: the owner's own, then the official one from Xiaomi, then the one of ColorOS.
     * Official ones are kept, so they are also there without root. Not called when nothing exists.
     */
    void picture(Device d, Consumer<Bitmap> done) {
        Bitmap ready = pictures.get(d.id());
        if (ready != null) {
            done.accept(ready);
            return;
        }
        loader.post(() -> {
            Bitmap image = OwnPicture.still(context, d);
            boolean lasting = image != null;
            File kept = new File(new File(context.getFilesDir(), "official"), d.id());
            if (image == null && kept.length() > 0) lasting = (image = BitmapFactory.decodeFile(kept.getPath())) != null;
            if (image == null && d.hasPicture()) {
                Bundle a = new Bundle();
                a.putString(Hub.ID, d.id());
                Bundle b = Hub.call(service(), Hub.PICTURE, a);
                try (ParcelFileDescriptor f = b == null ? null : b.getParcelable(Hub.FILE, ParcelFileDescriptor.class)) {
                    if (f != null) image = BitmapFactory.decodeFileDescriptor(f.getFileDescriptor());
                    if (image != null) {
                        image = Pictures.trim(image);
                        lasting = true;
                        java.nio.file.Files.createDirectories(kept.getParentFile().toPath());
                        try (java.io.FileOutputStream out = new java.io.FileOutputStream(kept)) {
                            image.compress(Bitmap.CompressFormat.PNG, 100, out);
                        }
                    }
                } catch (java.io.IOException | RuntimeException ignored) {
                    // The picture of ColorOS follows.
                }
            }
            if (image == null && d.systemPicture() != null) image = new Icons(context).picture(d.systemPicture());
            if (image == null) return;
            Bitmap cut = Pictures.trim(image);
            // A stand-in is not remembered, so the official one can still replace it.
            if (lasting || !d.hasPicture()) pictures.put(d.id(), cut);
            main.post(() -> done.accept(cut));
        });
    }

    /** Counts changed pictures, so that open lists notice. */
    int pictureChanges;

    void forgetPicture(String id) {
        pictures.remove(id);
        pictureChanges++;
    }

    /** The watch shows another face, so the picture kept here is out of date. */
    private void newFace(String id, long face) {
        android.content.SharedPreferences known = context.getSharedPreferences("faces", 0);
        if (id == null || face == known.getLong(id, 0)) return;
        known.edit().putLong(id, face).apply();
        // In the queue of the loader, so that a picture being kept right now goes as well.
        loader.post(() -> {
            new File(new File(context.getFilesDir(), "official"), id).delete();
            main.post(() -> {
                forgetPicture(id);
                changed();
            });
        });
    }

    /** Gives the owner's picture to My Devices, or takes it back. */
    void dress(Device d) {
        String id = d.id(), version = OwnPicture.version(context, d);
        loader.post(() -> {
            Bitmap own = OwnPicture.still(context, d);
            context.getSharedPreferences("dressed", 0).edit().putString(id, version).apply();
            Bundle a = new Bundle();
            a.putString(Hub.ID, id);
            File file = new File(context.getCacheDir(), "dress.png");
            try {
                if (own == null) {
                    Hub.call(service(), Hub.DRESS, a);
                    return;
                }
                try (java.io.FileOutputStream out = new java.io.FileOutputStream(file)) {
                    Pictures.square(Pictures.trim(own)).compress(Bitmap.CompressFormat.PNG, 100, out);
                }
                try (ParcelFileDescriptor f = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)) {
                    a.putParcelable(Hub.FILE, f);
                    Hub.call(service(), Hub.DRESS, a);
                }
            } catch (java.io.IOException e) {
                // My Devices keeps the picture it has.
            } finally {
                file.delete();
            }
        });
    }

    /** The owner says which model it is. 0: believe the device again. Without root only the app itself knows. */
    void appleModel(Device d, int number) {
        Finishes.setModel(context, d.id(), number);
        worker.post(() -> {
            Bundle a = new Bundle();
            a.putString(Hub.ID, d.id());
            a.putInt(Hub.VALUE, number);
            Hub.call(service(), Hub.APPLE_MODEL, a);
            load();
        });
    }

    /** An animation of ColorOS, or null. */
    void video(Device d, boolean night, Consumer<ParcelFileDescriptor> done) {
        String name = d.systemVideo(night);
        if (name == null) return;
        loader.post(() -> {
            Bundle a = new Bundle();
            a.putString(Hub.VALUE, name);
            Bundle b = Hub.call(service(), Hub.VIDEO, a);
            ParcelFileDescriptor f = b == null ? null : b.getParcelable(Hub.FILE, ParcelFileDescriptor.class);
            if (f != null) main.post(() -> done.accept(f));
        });
    }

    // ---- setup state ------------------------------------------------------

    /** MiHub came with the zip for root apps. That zip also brings Vector and Zygisk, and its updates come in the root app. */
    boolean flashed() { return android.provider.Settings.Global.getString(context.getContentResolver(), "mihub_module") != null; }

    /** The version with the way it was installed, for example 1.0.1-module. */
    String ownVersion() { return BuildConfig.VERSION_NAME + (flashed() ? "-module" : "-app"); }

    /** Installed and switched on. Null otherwise. */
    String version(String packageName) {
        try {
            PackageInfo p = context.getPackageManager().getPackageInfo(packageName, 0);
            return p.applicationInfo != null && p.applicationInfo.enabled ? String.valueOf(p.versionName) : null;
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    /** Package of the root app on this phone, or null. */
    String rootPackage() {
        for (String[] a : ROOT_APPS) if (version(a[0]) != null) return a[0];
        return null;
    }

    /** Name of the root app on this phone, or null. Hidden or renamed apps are not found, which is fine: then Vector proves it later. */
    String rootApp() {
        for (String[] a : ROOT_APPS) if (version(a[0]) != null) return a[1];
        return null;
    }

    /** Installed apps the module needs but the framework does not let it into. */
    List<String> missingScope() {
        XposedService f = framework;
        if (f == null) return List.of();
        List<String> out = new ArrayList<>();
        try {
            List<String> have = f.getScope();
            for (String p : SCOPE) if (version(p) != null && !have.contains(p)) out.add(p);
        } catch (RuntimeException e) {
            return List.of();
        }
        return out;
    }

    /** Vector may load MiHub into the Shelf. */
    boolean shelfTicked() {
        XposedService f = framework;
        try {
            return f != null && f.getScope().contains(SHELF);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** The code of an older version is still running somewhere. Only a restart changes that. */
    boolean outdated() {
        for (Bundle b : reports.values()) if (!BuildConfig.VERSION_NAME.equals(b.getString(Hub.VERSION))) return true;
        if (settled && linked() && updatedSinceStart())
            for (String p : SCOPE) if (!p.equals(BLUETOOTH) && version(p) != null && !hasReport(p)) return true;
        // Bluetooth is on, but our code there does not answer: it has not loaded this version yet.
        return linked() && settled && !hasReport(BLUETOOTH)
                && android.provider.Settings.Global.getInt(context.getContentResolver(), "bluetooth_on", 0) != 0;
    }

    /** Apps that were already running at the update still use the old code, or none. */
    private boolean updatedSinceStart() {
        try {
            long start = System.currentTimeMillis() - android.os.SystemClock.elapsedRealtime();
            return context.getPackageManager().getPackageInfo(context.getPackageName(), 0).lastUpdateTime > start;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    List<String> resting() {
        List<String> out = new ArrayList<>();
        reports.forEach((process, b) -> { if (b.getBoolean(Hub.RESTING)) out.add(process); });
        return out;
    }

    boolean ready() { return linked() && !outdated() && resting().isEmpty() && missingScope().isEmpty(); }

    /** Text for a problem report. No names, addresses or account data. */
    String report() {
        StringBuilder s = new StringBuilder("MiHub ").append(ownVersion()).append('\n');
        s.append(android.os.Build.DISPLAY).append(", Android ").append(android.os.Build.VERSION.RELEASE)
                .append(" (SDK ").append(android.os.Build.VERSION.SDK_INT).append(")\n");
        XposedService f = framework;
        try {
            s.append("Framework: ").append(f == null ? "not connected" : f.getFrameworkName() + " " + f.getFrameworkVersion()
                    + ", API " + f.getApiVersion() + "\nApps ticked: " + f.getScope()).append('\n');
        } catch (RuntimeException e) {
            s.append("Framework: ").append(e).append('\n');
        }
        s.append("\nApps\n");
        for (String p : new String[]{MY_DEVICES, BLUETOOTH, "com.android.systemui", FITNESS, FITNESS_CHINA, HOME, MI_WIFI, ZEPP_LIFE, EARBUDS})
            s.append("  ").append(p).append(": ").append(version(p) == null ? "-" : version(p)).append('\n');
        s.append("\nParts\n");
        if (reports.isEmpty()) s.append("  no answer from any app\n");
        new TreeMap<>(reports).forEach((process, b) -> {
            s.append("  ").append(process).append(" ").append(b.getString(Hub.VERSION));
            if (b.getBoolean(Hub.RESTING)) s.append(" RESTING");
            s.append('\n');
            Bundle g = b.getBundle(Hub.GROUPS);
            if (g != null) for (String k : new java.util.TreeSet<>(g.keySet())) s.append("    ").append(k).append(": ").append(g.getString(k)).append('\n');
            List<String> errors = b.getStringArrayList(Hub.ERRORS);
            if (errors != null) for (String e : errors) s.append("    ! ").append(e).append('\n');
        });
        s.append("\nDevices\n");
        for (Device d : devices) {
            s.append("  ").append(d.kind()).append(", ").append(d.source()).append(d.shown() ? ", shown" : ", hidden")
                    .append(d.connected() ? ", connected" : "").append(d.battery() >= 0 ? ", battery" : "")
                    .append(d.model().isEmpty() ? "" : ", " + d.model()).append(d.pick() == null ? "" : ", icon " + d.pick()).append('\n');
        }
        return s.toString();
    }
}
