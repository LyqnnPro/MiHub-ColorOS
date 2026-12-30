package dev.ale.mihub.coloros;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.util.TypedValue;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/** Hooks for com.heytap.mydevices. Safety pieces come first; devices are accepted only if all of them installed. */
final class MyDevicesHooks {
    private static final String SCANNER = "com.heytap.mydevices.plugin.bluetooth.core.BlueToothScannerImpl";
    private static final String DAO = "com.heytap.mydevices.core.persist.DevicesDao";
    private static final String PROVIDER = "com.heytap.mydevices.core.persist.DevicesProvider";
    private static final String PAIRED_MANAGER = "com.heytap.mydevices.core.paireddevice.PairedDeviceManager";
    private static final String DEVICE = "com.oplus.mydevices.domain.ports.device.IDevice";
    private static final String DEVICE_INFO = "com.oplus.mydevices.domain.entities.device.DeviceInfo";
    private static final String HOME_PAGE = "com.oplus.mydevices.deviceui.devicecard.DeviceCardHomeActivity";
    private static final String PANEL = "com.oplus.mydevices.bluetooth.PluginPanelHostActivity";
    private static final String CARD_ACTION = "com.oplus.mydevices.quickapp.action.QuickAppCardAction";
    private static final String PANEL_DEVICE = "com.oplus.mydevices.domain.entities.plugin.PanelDevice";
    /** Positions in PanelDevice's constructor. */
    private static final int SQUARE_ICON = 13, RECTANGLE_ICON = 14, SQUARE_ON = 15, SQUARE_OFF = 16,
            RECTANGLE_ON = 17, RECTANGLE_OFF = 18, CLASSIC_ICON = 19;
    private static final Uri DEVICES = Uri.parse("content://com.oplus.mydevices.core.DevicesProvider/devices");
    private static final long REFRESH_DELAY_MS = 1_000;
    private static final String BY_ID = "device_id = ?";

    private final Hooks hooks;
    private final AtomicBoolean refreshing = new AtomicBoolean();
    private final ThreadLocal<Boolean> inCleanup = ThreadLocal.withInitial(() -> false);
    /** Set only in the process that owns the storage provider, once its hooks are in place. */
    private volatile OwnRows rows;
    private volatile boolean guarded;
    private volatile HomeCards home;
    /** Rebuilds the card of one of our devices. Set once the scanner is running. */
    private volatile Consumer<String> refresh = mac -> { };

    MyDevicesHooks(Hooks hooks) { this.hooks = hooks; }

    void install() throws Exception {
        Class<?> scanner = hooks.find(SCANNER);
        Class<?> device = hooks.find(DEVICE);
        Class<?> info = hooks.find(DEVICE_INFO);

        guardAgainstUnpairing(scanner, device);
        isolateStorage(device);
        accept(scanner);

        hooks.install("my-devices refresh", () -> keepFresh(scanner, info));
        hooks.install("my-devices picture", () -> showPicture(scanner, info));
        hooks.install("my-devices tap", this::openCompanionApp);
        hooks.install("my-devices home tap", this::openHomeDevice);
        hooks.install("my-devices page", this::watchPage);
        hooks.install("my-devices panel icon", this::setPanelIcons);
        ListIcons widgets = new ListIcons(hooks, icon -> {
            IconSpec i = icon.isCustom() && !isPainted(icon.lit()) ? IconSpec.parse(icon.glyph()) : icon;
            Context c = Hooks.appContext();
            return c != null && ListIcons.isNight(c) ? i.dim() : i.lit();
        });
        hooks.install("my-devices list icons", () -> widgets.install(device));
        hooks.install("my-devices widget types", () -> widgets.installTypes(device));
        hooks.install("my-devices widget pictures", () -> widgets.installPictures(device));
        hooks.install("my-devices small widget", () -> SmallCard.install(hooks));
        AirPodsCards airPods = new AirPodsCards(hooks);
        hooks.install("airpods switch", airPods::switchOn);
        hooks.install("airpods cards", () -> airPods.install(info));
        hooks.install("airpods page", airPods::installPage);
    }

    /**
     * Stock cleanup and account sync may unpair devices by themselves. The cleanup may never do that to a device that is
     * still paired, whoever made it: it once cost a pairing when a card changed its type. The owner still can, by hand.
     */
    private void guardAgainstUnpairing(Class<?> scanner, Class<?> device) throws Exception {
        int cleanups = 0;
        for (Method m : scanner.getDeclaredMethods()) {
            if (m.getReturnType() != void.class
                    || !java.util.Arrays.equals(m.getParameterTypes(), new Class<?>[]{List.class, boolean.class})) continue;
            hooks.around(m, chain -> {
                boolean outer = inCleanup.get();
                inCleanup.set(true);
                try {
                    return chain.proceed();
                } finally {
                    inCleanup.set(outer);
                }
            });
            cleanups++;
        }
        if (cleanups == 0) throw new NoSuchMethodException("cleanup method");

        hooks.around(scanner.getDeclaredMethod("removeBond", device), chain -> {
            String mac = macOf(chain.getArg(0));
            if (inCleanup.get() && (isOwn(mac) || isPaired(mac))) {
                hooks.infoOnce("blocked an automatic unpair");
                return "";
            }
            return chain.proceed();
        });

        hooks.around(Hooks.onlyMethod(hooks.find(PAIRED_MANAGER), boolean.class, List.class), chain -> {
            OwnRows r = rows;
            List<?> ids = (List<?>) chain.getArg(0);
            if (r == null || ids == null) return chain.proceed();
            List<Object> others = new ArrayList<>();
            for (Object id : ids) if (!(id instanceof String s && r.isOwnId(s))) others.add(id);
            return chain.proceed(new Object[]{others});
        });
        hooks.deoptimizeAll(scanner);
        guarded = true;
    }

    /** Rows of our devices go to {@link OwnRows}; the stock database never sees them. */
    private void isolateStorage(Class<?> device) throws Exception {
        Class<?> provider = hooks.find(PROVIDER);

        hooks.around(provider.getDeclaredMethod("insert", Uri.class, ContentValues.class), chain -> {
            ContentValues v = (ContentValues) chain.getArg(1);
            String id = isDevices(chain.getArg(0)) && v != null ? v.getAsString("device_id") : null;
            OwnRows r = rows;
            if (r == null || !r.isOwnId(id)) return chain.proceed();
            return r.put(id, v.getAsString("device_data")) ? chain.getArg(0) : null;
        });

        hooks.around(provider.getDeclaredMethod("update", Uri.class, ContentValues.class, String.class, String[].class), chain -> {
            ContentValues v = (ContentValues) chain.getArg(1);
            String id = isDevices(chain.getArg(0)) && v != null ? v.getAsString("device_id") : null;
            OwnRows r = rows;
            if (r == null || !r.isOwnId(id)) return chain.proceed();
            return r.put(id, v.getAsString("device_data")) ? 1 : 0;
        });

        hooks.around(provider.getDeclaredMethod("delete", Uri.class, String.class, String[].class), chain -> {
            OwnRows r = rows;
            if (r == null || !isDevices(chain.getArg(0))) return chain.proceed();
            String id = singleId(chain.getArg(1), chain.getArg(2));
            if (id != null && r.isOwnId(id)) return r.delete(id);
            int ours = chain.getArg(1) == null ? r.clear() : 0;
            return (Integer) chain.proceed() + ours;
        });

        hooks.around(provider.getDeclaredMethod("query", Uri.class, String[].class, String.class, String[].class, String.class), chain -> {
            Object stock = chain.proceed();
            OwnRows r = rows;
            if (r == null || !isDevices(chain.getArg(0)) || !(stock instanceof Cursor cursor)) return stock;
            try {
                if (chain.getArg(2) == null) return merge(cursor, r.all());
                String id = singleId(chain.getArg(2), chain.getArg(3));
                String json = id == null ? null : r.get(id);
                return json == null ? stock : merge(cursor, Map.of(id, json));
            } catch (Throwable t) {
                hooks.failOnce("merge rows", t);
                cursor.moveToPosition(-1);
                return stock;
            }
        });

        // Saves our entries as plain JSON, because the provider returns our rows without its decryption step.
        Class<?> dao = hooks.find(DAO);
        Method toJson = hooks.find("com.google.gson.Gson").getMethod("toJson", Object.class);
        Object gson = hooks.find("com.google.gson.Gson").getConstructor().newInstance();
        int writers = 0;
        for (Method m : dao.getDeclaredMethods()) {
            if (m.getReturnType() != boolean.class || m.getName().equals("insert") || m.getName().equals("update")
                    || !java.util.Arrays.equals(m.getParameterTypes(), new Class<?>[]{device})) continue;
            hooks.around(m, chain -> {
                Object entry = chain.getArg(0);
                String id = idOf(entry);
                OwnRows r = rows;
                if (r == null || !r.isOwnId(id)) return chain.proceed();
                Context context = Hooks.appContext();
                if (context == null) return false;
                ContentValues v = new ContentValues();
                v.put("device_id", id);
                v.put("device_data", (String) toJson.invoke(gson, entry));
                return context.getContentResolver().insert(DEVICES, v) != null;
            });
            writers++;
        }
        if (writers != 2) throw new NoSuchMethodException("expected 2 row writers, found " + writers);
        hooks.deoptimizeAll(dao);

        // Last: from here on this process is ready to own rows.
        hooks.after(provider.getDeclaredMethod("onCreate"), "provider ready", (self, args, result) -> {
            Context context = ((ContentProvider) self).getContext();
            rows = new OwnRows(new PrefsStore(context.getSharedPreferences(OwnRows.FILE, Context.MODE_PRIVATE)));
            Set<String> senders = new HashSet<>(Link.FITNESS);
            senders.add(Link.PKG_BLUETOOTH);
            Link.onSnapshot(context, hooks, senders, s -> {
                if (rows.setPicture(s.mac(), s.picture())) hooks.info("picture received for " + Snapshot.mask(s.mac()));
                if (!s.parts().isEmpty()) rows.parts.put(OwnRows.idOf(s.mac()), s.parts());
                refresh.accept(s.mac());
            });
            Link.onFinish(context, hooks, rows::setFinish);
            Link.onFace(context, hooks, (mac, name, picture) -> hooks.install("watch face", () -> {
                BluetoothDevice d = Accessories.paired(BluetoothAdapter.getDefaultAdapter(), mac, name);
                if (d == null || !CardPicture.keepFace(context, OwnRows.idOf(d.getAddress()), picture)) return;
                hooks.info("new watch face for " + Snapshot.mask(d.getAddress()));
                refresh.accept(d.getAddress());
            }));
            Link.onApple(context, hooks, rows::setApple);
            greetBluetooth(context);
            Link.onRequest(context, hooks, Set.of(Link.PKG_BLUETOOTH), g -> greetBluetooth(context));
            return result;
        });
    }

    /** The owner's models go first, because Bluetooth starts its work on headphones with the request. */
    private void greetBluetooth(Context context) {
        BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
        Set<BluetoothDevice> paired = a == null ? null : a.getBondedDevices();
        if (paired != null) for (BluetoothDevice d : paired) {
            int number = rows.applePick(OwnRows.idOf(d.getAddress()));
            if (number > 0) Link.choice(context, d.getAddress(), number);
        }
        Link.request(context, Link.PKG_BLUETOOTH, guarded);
    }

    private void accept(Class<?> scanner) throws Exception {
        hooks.after(Hooks.onlyMethod(scanner, boolean.class, BluetoothDevice.class), "accept", (self, args, stock) -> {
            OwnRows r = rows;
            if (r == null || Boolean.TRUE.equals(stock) || !(args.get(0) instanceof BluetoothDevice d)) return stock;
            String mac = d.getAddress();
            if (!r.shown(OwnRows.idOf(mac), true)) return stock;
            if (r.isOwnMac(mac)) return true;
            if (!Accessories.isOurs(d)) return stock;
            r.claim(mac);
            hooks.info("added accessory " + Snapshot.mask(mac));
            return true;
        });
    }

    /**
     * Stock code ignores live changes of watches. On a change we let stock build the entry again and pass it to
     * stock's own update method, so state, battery and picture follow at once.
     */
    private void keepFresh(Class<?> scanner, Class<?> info) throws Exception {
        Method build = Hooks.onlyMethod(scanner, info, BluetoothDevice.class, int.class);
        Method update = scanner.getMethod("onDeviceInfoChanged", info);
        Method start = null;
        for (Method m : scanner.getDeclaredMethods()) if (m.getName().equals("registerObserver") && !m.isSynthetic()) start = m;
        if (start == null) throw new NoSuchMethodException("registerObserver");

        hooks.after(start, "refresh start", (self, args, result) -> {
            Context context = Hooks.appContext();
            if (rows == null || context == null || !refreshing.compareAndSet(false, true)) return result;
            hooks.install("home cards", () -> {
                HomeCards cards = new HomeCards(hooks, context, rows, args.get(0), info);
                cards.start();
                home = cards;
            });
            HandlerThread thread = new HandlerThread("MiHubRefresh");
            thread.start();
            Handler handler = new Handler(thread.getLooper());
            hooks.install("app link", () ->
                    hooks.service = new DeviceHub(hooks, context, rows, self, build, args.get(0), info, home, handler));
            refresh = mac -> {
                if (!isOwn(mac) || rows.hidden(OwnRows.idOf(mac))) return;
                // Several changes arrive together. Wait for the Bluetooth service to settle, then update once.
                handler.removeCallbacksAndMessages(mac.intern());
                handler.postDelayed(() -> {
                    try {
                        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
                        if (adapter == null) return;
                        BluetoothDevice d = adapter.getRemoteDevice(mac);
                        if (d.getBondState() != BluetoothDevice.BOND_BONDED) return;
                        Object entry = build.invoke(self, d, -1);
                        if (entry != null) update.invoke(self, entry);
                    } catch (Throwable t) {
                        hooks.failOnce("refresh", t);
                    }
                }, mac.intern(), REFRESH_DELAY_MS);
            };
            IntentFilter filter = new IntentFilter(BluetoothDevice.ACTION_ACL_CONNECTED);
            filter.addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED);
            context.registerReceiver(new BroadcastReceiver() {
                @Override
                public void onReceive(Context c, Intent intent) {
                    BluetoothDevice d = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice.class);
                    if (d != null) refresh.accept(d.getAddress());
                }
            }, filter, Context.RECEIVER_EXPORTED);
            return result;
        });
    }

    /** Uses Xiaomi's own product picture; stock code downloads and caches it. */
    private void showPicture(Class<?> scanner, Class<?> info) throws Exception {
        Method setIcon = info.getMethod("setIcon", String.class);
        Method setRawIcon = info.getMethod("setRawIcon", String.class);
        hooks.after(Hooks.onlyMethod(scanner, info, BluetoothDevice.class, int.class), "picture", (self, args, entry) -> {
            OwnRows r = rows;
            BluetoothDevice d = (BluetoothDevice) args.get(0);
            if (r != null) r.setKind(d.getAddress(), Accessories.kindOf(d));
            String own = entry == null ? null : CardPicture.uri(hooks, Hooks.appContext(), OwnRows.idOf(d.getAddress()));
            String url = own != null ? own : r == null || entry == null ? null : r.picture(d.getAddress());
            if (url != null) {
                setIcon.invoke(entry, url);
                setRawIcon.invoke(entry, url);
            }
            return entry;
        });
    }

    /** The stock page only has headphone settings, so a watch or band opens the app of its maker instead. */
    private void openCompanionApp() throws Exception {
        // Before the page loads its picture: with two pairs of headphones each must show its own.
        hooks.around(hooks.find(PANEL).getDeclaredMethod("onCreate", Bundle.class), chain -> {
            Intent i = ((Activity) chain.getThisObject()).getIntent();
            String mac = i == null ? null : Snapshot.normalizeMac(i.getStringExtra("device_mac_info"));
            AirPodsCards.page = mac != null ? OwnRows.idOf(mac) : i == null ? null : i.getStringExtra("device_id");
            return chain.proceed();
        });
        hooks.after(hooks.find(PANEL).getDeclaredMethod("onCreate", Bundle.class), "tap", (self, args, result) -> {
            Activity activity = (Activity) self;
            if (HomeCards.open(activity, activity.getIntent().getStringExtra("device_id"))) {
                activity.finish();
                return result;
            }
            String mac = Snapshot.normalizeMac(activity.getIntent().getStringExtra("device_mac_info"));
            BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
            if (mac == null || adapter == null) return result;
            BluetoothDevice device = adapter.getRemoteDevice(mac);
            String id = OwnRows.idOf(mac);
            // This page runs in another process than our storage, so the saved file is read directly.
            @SuppressWarnings("deprecation")
            boolean ours = activity.getSharedPreferences(OwnRows.FILE, Context.MODE_MULTI_PROCESS).contains(OwnRows.OWN + id);
            if (!ours || Accessories.kindOf(device).isAudio()) return result;
            Intent open = Accessories.kindOf(device).isWearable() ? wearApp(activity, Accessories.brandOf(device)) : null;
            if (open != null) activity.startActivity(open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            else HomeCards.explain(activity, id);
            activity.finish();
            return result;
        });
    }

    private static Intent wearApp(Context context, Brand brand) {
        if (brand != null) for (String p : brand.wearApps) {
            Intent open = HomeCards.enabled(context, p) ? context.getPackageManager().getLaunchIntentForPackage(p) : null;
            if (open != null) return open;
        }
        return null;
    }

    /** While the page is open, the list is asked for news once a minute. */
    private void watchPage() throws Exception {
        Class<?> page = hooks.find(HOME_PAGE);
        Handler main = new Handler(Looper.getMainLooper());
        hooks.after(page.getDeclaredMethod("onResume"), "page open", (self, args, result) -> {
            Context context = ((Activity) self).getApplicationContext();
            main.removeCallbacksAndMessages(HOME_PAGE);
            new Runnable() {
                @Override public void run() {
                    Link.page(context);
                    main.postDelayed(this, HOME_PAGE, HomeCards.REPEAT_MS);
                }
            }.run();
            return result;
        });
        hooks.after(page.getDeclaredMethod("onPause"), "page closed", (self, args, result) -> {
            main.removeCallbacksAndMessages(HOME_PAGE);
            return result;
        });
    }

    /** Stock has no tap action for cameras and routers. It logs that and does nothing, so we act right after it. */
    private void openHomeDevice() throws Exception {
        hooks.after(hooks.find(CARD_ACTION).getDeclaredMethod("A", String.class), "home tap", (self, args, result) -> {
            Context context = Hooks.appContext();
            if (context != null) HomeCards.open(context, (String) args.get(0));
            return result;
        });
    }

    /** Quick Settings draws the icon number found in this record. Without one it guesses from the device type. */
    private void setPanelIcons() throws Exception {
        Constructor<?> full = null;
        for (Constructor<?> c : hooks.find(PANEL_DEVICE).getDeclaredConstructors()) if (!c.isSynthetic()) full = c;
        Class<?>[] types = full == null ? new Class<?>[0] : full.getParameterTypes();
        if (types.length != 21 || types[0] != String.class) throw new NoSuchMethodException("PanelDevice");
        for (int i = SQUARE_ICON; i <= CLASSIC_ICON; i++) {
            if (types[i] != Integer.class) throw new NoSuchMethodException("PanelDevice icon " + i);
        }
        hooks.around(full, chain -> {
            int on = 0, off = 0;
            try {
                OwnRows r = rows;
                String id = (String) chain.getArg(0);
                HomeCards cards = home;
                if (cards != null && r != null && r.isHome(id)) cards.poke();
                IconSpec icon = r == null ? null : r.icon(id);
                if (icon != null && icon.isCustom() && !isPainted(icon.lit())) icon = IconSpec.parse(icon.glyph());
                if (icon != null) {
                    on = drawableId(icon.lit());
                    off = drawableId(icon.dim());
                }
            } catch (Throwable t) {
                hooks.failOnce("panel icon", t);
                on = off = 0;
            }
            if (on == 0 || off == 0) return chain.proceed();
            Object[] args = chain.getArgs().toArray();
            // One number for both states, or 0 and a number for each.
            args[SQUARE_ICON] = args[RECTANGLE_ICON] = on == off ? on : 0;
            args[SQUARE_ON] = args[RECTANGLE_ON] = on == off ? 0 : on;
            args[SQUARE_OFF] = args[RECTANGLE_OFF] = on == off ? 0 : off;
            args[CLASSIC_ICON] = on;
            return chain.proceed(args);
        });
    }

    /**
     * Recoloured icons replace an unused drawing of My Devices by an Android overlay. If the overlay is gone, the
     * original drawing would show up, so this checks that the drawing really comes from another package.
     */
    private static boolean isPainted(String slot) {
        Context context = Hooks.appContext();
        int id = drawableId(slot), normal = drawableId("icon_watch");
        if (context == null || id == 0 || normal == 0) return false;
        TypedValue a = new TypedValue(), b = new TypedValue();
        context.getResources().getValue(id, a, false);
        context.getResources().getValue(normal, b, false);
        return a.assetCookie != b.assetCookie;
    }

    /** Number of a My Devices drawing, or of an Android one when the name starts with "android:". 0 if missing. */
    @SuppressLint("DiscouragedApi")
    static int drawableId(String name) {
        Context context = Hooks.appContext();
        if (context == null) return 0;
        String[] parts = name.split(":");
        return context.getResources().getIdentifier(parts[parts.length - 1], "drawable",
                parts.length == 2 ? parts[0] : context.getPackageName());
    }

    /** When in doubt, yes. */
    private static boolean isPaired(String mac) {
        try {
            BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
            return mac != null && !mac.isEmpty() && (a == null || !a.isEnabled() || a.getRemoteDevice(mac).getBondState() != BluetoothDevice.BOND_NONE);
        } catch (RuntimeException e) {
            return true;
        }
    }

    private boolean isOwn(String mac) {
        OwnRows r = rows;
        return r != null && r.isOwnMac(mac);
    }

    private static String macOf(Object device) throws ReflectiveOperationException {
        return device == null ? null : (String) Hooks.call(device, "getMacAddress");
    }

    /** Bluetooth entries are keyed by address, the others by their own id. */
    private static String idOf(Object device) throws ReflectiveOperationException {
        String mac = macOf(device);
        if (mac != null && !mac.isEmpty()) return OwnRows.idOf(mac);
        return device == null ? null : (String) Hooks.call(device, "getMyDeviceId");
    }

    private static boolean isDevices(Object uri) { return DEVICES.equals(uri); }

    private static String singleId(Object selection, Object args) {
        return BY_ID.equals(selection) && args instanceof String[] a && a.length == 1 ? a[0] : null;
    }

    private static Cursor merge(Cursor stock, Map<String, String> ours) {
        if (ours.isEmpty()) return stock;
        MatrixCursor out = new MatrixCursor(new String[]{"device_id", "device_data"});
        int id = stock.getColumnIndexOrThrow("device_id");
        int data = stock.getColumnIndexOrThrow("device_data");
        for (boolean ok = stock.moveToFirst(); ok; ok = stock.moveToNext()) {
            out.addRow(new Object[]{stock.getString(id), stock.getString(data)});
        }
        ours.forEach((k, v) -> out.addRow(new Object[]{k, v}));
        stock.close();
        return out;
    }

    private record PrefsStore(SharedPreferences prefs) implements OwnRows.Store {
        @Override
        public Map<String, String> load() {
            Map<String, String> out = new HashMap<>();
            prefs.getAll().forEach((k, v) -> { if (v instanceof String s) out.put(k, s); });
            return out;
        }

        @Override
        public void put(String key, String value) { prefs.edit().putString(key, value).apply(); }

        @Override
        public void remove(Collection<String> keys) {
            SharedPreferences.Editor e = prefs.edit();
            keys.forEach(e::remove);
            e.apply();
        }
    }
}
