package dev.ale.mihub.coloros;

import android.annotation.SuppressLint;
import android.app.PendingIntent;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.ale.mihub.coloros.buds.OverEar;

/** What our app can ask My Devices: the full device list, and the owner's choices for each device. */
@SuppressLint("MissingPermission")
final class DeviceHub implements Hub.Handler {
    private static final String HOME_PAGE = "com.oplus.mydevices.deviceui.devicecard.DeviceCardHomeActivity";
    private static final int MAX_PICTURE = 6 << 20;

    private final Hooks hooks;
    private final Context context;
    private final OwnRows rows;
    private final Object observer;
    private final Method add;
    private final Method remove;
    private final Method update;
    private final Method build;
    private final Object scanner;
    private final HomeCards home;
    private final Handler worker;
    private final Object cache;
    private final Method cachedList;

    DeviceHub(Hooks hooks, Context context, OwnRows rows, Object scanner, Method build, Object observer, Class<?> info,
              HomeCards home, Handler worker) throws Exception {
        this.hooks = hooks;
        this.context = context;
        this.rows = rows;
        this.scanner = scanner;
        this.build = build;
        this.observer = observer;
        this.home = home;
        this.worker = worker;
        Class<?> type = hooks.find("com.oplus.mydevices.domain.ports.scanner.IDeviceObserver");
        add = type.getMethod("onDeviceAdd", info);
        update = type.getMethod("onDeviceUpdated", info);
        remove = type.getMethod("onDeviceRemoved", String.class, boolean.class, String.class);

        // The list of all cards sits behind the scanner's first constructor argument.
        Class<?> cacheType = scanner.getClass().getDeclaredConstructors()[0].getParameterTypes()[0];
        Object found = null;
        for (Field f : scanner.getClass().getDeclaredFields()) {
            if (f.getType() != cacheType || Modifier.isStatic(f.getModifiers())) continue;
            f.setAccessible(true);
            found = f.get(scanner);
        }
        cache = found;
        cachedList = Hooks.onlyMethod(cacheType, List.class);
        if (cache == null) throw new NoSuchFieldException("card list");
    }

    @Override
    public Bundle handle(String method, Bundle args) throws Exception {
        String id = args.getString(Hub.ID);
        return switch (method) {
            case Hub.DEVICES -> devices();
            case Hub.SHOW -> show(id, args.getBoolean(Hub.VALUE));
            case Hub.ICON -> icon(id, args.getString(Hub.VALUE));
            case Hub.PICTURE -> picture(id);
            case Hub.VIDEO -> video(args.getString(Hub.VALUE));
            case Hub.DRESS -> dress(id, args.getParcelable(Hub.FILE, ParcelFileDescriptor.class));
            case Hub.APPLE_MODEL -> appleModel(id, args.getInt(Hub.VALUE));
            case Hub.OPEN -> open();
            default -> null;
        };
    }

    private List<?> cards() throws ReflectiveOperationException { return new ArrayList<>((List<?>) cachedList.invoke(cache)); }

    private static Set<BluetoothDevice> bonded() {
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        Set<BluetoothDevice> d = adapter == null ? null : adapter.getBondedDevices();
        return d == null ? Set.of() : d;
    }

    private Bundle devices() throws Exception {
        Map<String, BluetoothDevice> paired = new LinkedHashMap<>();
        for (BluetoothDevice d : bonded()) paired.put(OwnRows.idOf(d.getAddress()), d);
        if (home != null) home.askSoon();
        Map<String, HomeDevice> smart = new LinkedHashMap<>();
        for (HomeDevice d : home == null ? List.<HomeDevice>of() : home.known()) smart.put(d.cardId(), d);

        Map<String, Bundle> out = new LinkedHashMap<>();
        Set<String> seen = new java.util.HashSet<>();
        for (Object card : cards()) {
            try {
                String id = (String) Hooks.call(card, "getMyDeviceId");
                if (id == null) continue;
                boolean own = rows.isOwnId(id);
                HomeDevice h = smart.get(id);
                BluetoothDevice d = paired.get(id);
                Kind kind = h != null ? h.kind() : d != null ? Accessories.kindOf(d) : stockKind(Hooks.call(card, "getDeviceType"), String.valueOf(Hooks.call(card, "getDeviceName")));
                if (kind == null || (d != null && !own && !Accessories.isAccessory(d))) {
                    seen.add(id);
                    continue;
                }
                String source = !own ? Hub.FROM_COLOROS : rows.isHome(id) ? WifiRouters.is(rows.homeTarget(id)[0]) ? Hub.FROM_WIFI : Hub.FROM_HOME : Hub.FROM_BLUETOOTH;
                Bundle b = entry(id, (String) Hooks.call(card, "getDeviceName"), kind, source, true, own);
                boolean online = (Boolean) Hooks.call(card, "isConnected");
                b.putInt(Hub.BATTERY, d == null ? -1 : battery(d));
                if (d != null) maker(b, d);
                b.putBoolean(Hub.HAS_PICTURE, isLink((String) Hooks.call(card, "getDevicePictureUrl")) || d != null && rows.picture(d.getAddress()) != null);
                if (h != null) details(b, h);
                b.putBoolean(Hub.CONNECTED, d != null ? connected(d) : h != null && h.online() != null ? h.online() : online);
                out.put(id, b);
            } catch (ReflectiveOperationException e) {
                hooks.failOnce("read a card", e);
            }
        }
        paired.forEach((id, d) -> {
            if (out.containsKey(id) || seen.contains(id) || !Accessories.isAccessory(d)) return;
            Bundle b = entry(id, d.getName() == null ? "Bluetooth" : d.getName(), Accessories.kindOf(d), Hub.FROM_BLUETOOTH, false, true);
            b.putBoolean(Hub.CONNECTED, connected(d));
            b.putInt(Hub.BATTERY, battery(d));
            maker(b, d);
            b.putBoolean(Hub.HAS_PICTURE, rows.picture(d.getAddress()) != null);
            out.put(id, b);
        });
        smart.forEach((id, h) -> {
            if (out.containsKey(id)) return;
            Bundle b = entry(id, h.name(), h.kind(), h.fromWifi() ? Hub.FROM_WIFI : Hub.FROM_HOME, false, true);
            details(b, h);
            out.put(id, b);
        });
        Bundle result = Agent.ok();
        result.putParcelableArrayList(Hub.LIST, new ArrayList<>(out.values()));
        return result;
    }

    private Bundle entry(String id, String name, Kind kind, String source, boolean shown, boolean canHide) {
        Bundle b = new Bundle();
        b.putString(Hub.ID, id);
        b.putString(Hub.NAME, name == null ? "" : name);
        b.putString(Hub.KIND, kind.name());
        b.putString(Hub.SOURCE, source);
        b.putBoolean(Hub.SHOWN, shown);
        b.putBoolean(Hub.CAN_HIDE, canHide);
        b.putString(Hub.PICK, rows.pick(id));
        b.putString(Hub.FINISH, rows.finish(id));
        b.putInt(Hub.APPLE, rows.apple(id));
        b.putBoolean(Hub.APPLE_CHOSEN, rows.applePick(id) > 0);
        b.putInt(Hub.CHANNEL, rows.channels.getOrDefault(id, Hub.CHANNEL_UNKNOWN));
        b.putBoolean(Hub.DRESSED, CardPicture.file(context, id) != null);
        File face = CardPicture.face(context, id);
        b.putLong(Hub.FACE, face == null ? 0 : face.lastModified());
        return b;
    }

    private void maker(Bundle b, BluetoothDevice d) {
        Brand brand = Accessories.brandOf(d);
        b.putString(Hub.BRAND, brand == null ? "" : brand.name());
        String parts = connected(d) ? rows.parts.get(OwnRows.idOf(d.getAddress())) : null;
        b.putString(Hub.PARTS, parts == null ? "" : parts);
    }

    private static void details(Bundle b, HomeDevice h) {
        b.putString(Hub.ROOM, h.room());
        b.putString(Hub.MODEL, h.model());
        b.putBoolean(Hub.CONNECTED, Boolean.TRUE.equals(h.online()));
        b.putBoolean(Hub.UNSURE, h.online() == null);
        b.putInt(Hub.BATTERY, -1);
        b.putBoolean(Hub.HAS_PICTURE, h.picture() != null || b.getLong(Hub.FACE) > 0);
    }

    /** Null for things that are no accessories. */
    private static Kind stockKind(Object type, String name) {
        String n = String.valueOf(type);
        if (n.startsWith("CAMERA")) return Kind.CAMERA;
        if (n.startsWith("SMART_AIR") || n.startsWith("AIR_COND")) return Kind.AIR_CONDITIONER;
        if (n.contains("SPEAKER")) return Kind.SPEAKER;
        if (n.contains("WATER_HEATER")) return Kind.WATER_HEATER;
        if (n.startsWith("BT_") || n.equals("HEADSET")) return OverEar.is(name) ? Kind.HEADPHONES : Kind.BUDS;
        return switch (n) {
            case "WATCH" -> Kind.WATCH;
            case "WRISTBAND" -> Kind.BAND;
            case "LAMP" -> Kind.LIGHT;
            // Not accessories.
            case "COMPUTER", "MACBOOK", "IMAC", "PAD", "PHONE", "IPHONE", "TV" -> null;
            case "KEYBOARD" -> Kind.KEYBOARD;
            case "SMART_WASH_MACHINE" -> Kind.WASHER;
            case "SMART_ELECTRIC_FAN" -> Kind.FAN;
            default -> Kind.BLUETOOTH;
        };
    }

    private static boolean connected(BluetoothDevice d) {
        try {
            return (Boolean) Hooks.call(d, "isConnected");
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    private static int battery(BluetoothDevice d) {
        try {
            int level = (Integer) Hooks.call(d, "getBatteryLevel");
            return level >= 0 && level <= 100 ? level : -1;
        } catch (ReflectiveOperationException e) {
            return -1;
        }
    }

    private Bundle show(String id, boolean show) throws Exception {
        if (id == null) return null;
        if (home != null && home.known().stream().anyMatch(d -> d.cardId().equals(id))) {
            rows.setShown(id, show);
            home.applyChoices();
            return Agent.ok();
        }
        BluetoothDevice device = null;
        for (BluetoothDevice d : bonded()) if (OwnRows.idOf(d.getAddress()).equals(id)) device = d;
        if (device == null) return null;
        if (!show) {
            // Only our own cards can be hidden. For those the protection against unpairing is always active.
            if (!rows.isOwnId(id)) return null;
            rows.setShown(id, false);
            worker.post(() -> hooks.install("hide", () -> remove.invoke(observer, id, false, "")));
            return Agent.ok();
        }
        for (Object card : cards()) if (id.equals(Hooks.call(card, "getMyDeviceId"))) return Agent.ok();
        BluetoothDevice d = device;
        rows.setShown(id, true);
        rows.claim(d.getAddress());
        rows.setKind(d.getAddress(), Accessories.kindOf(d));
        worker.post(() -> hooks.install("show", () -> {
            Object entry = build.invoke(scanner, d, -1);
            if (entry != null) add.invoke(observer, entry);
        }));
        return Agent.ok();
    }

    private Bundle icon(String id, String spec) {
        return rows.setPick(id, spec) ? Agent.ok() : null;
    }

    private Bundle open() {
        Bundle b = Agent.ok();
        Intent page = new Intent().setClassName(context, HOME_PAGE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        b.putParcelable(Hub.INTENT, PendingIntent.getActivity(context, 0, page,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        return b;
    }

    private static boolean isLink(String s) { return s != null && s.startsWith("https://"); }

    /** Our app has no internet access. My Devices loads these pictures anyway, so it passes the file on. */
    private Bundle picture(String id) throws Exception {
        File face = CardPicture.face(context, id);
        if (face != null) {
            Bundle b = Agent.ok();
            b.putParcelable(Hub.FILE, ParcelFileDescriptor.open(face, ParcelFileDescriptor.MODE_READ_ONLY));
            return b;
        }
        String link = null;
        for (Object card : cards()) if (id != null && id.equals(Hooks.call(card, "getMyDeviceId"))) link = (String) Hooks.call(card, "getDevicePictureUrl");
        if (!isLink(link)) for (BluetoothDevice d : bonded()) if (OwnRows.idOf(d.getAddress()).equals(id)) link = rows.picture(d.getAddress());
        if (!isLink(link) && home != null) for (HomeDevice h : home.known()) if (h.cardId().equals(id)) link = h.picture();
        if (!isLink(link)) return null;
        File dir = new File(context.getCacheDir(), "mihub_pictures");
        // Signed links change every day while the picture stays the same.
        File file = new File(dir, OwnRows.idOf(link.split("\\?")[0]));
        if (file.length() == 0) {
            Files.createDirectories(dir.toPath());
            download(link, file);
        }
        Bundle b = Agent.ok();
        b.putParcelable(Hub.FILE, ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY));
        return b;
    }

    /** Some copies report a wrong model. What the owner says counts everywhere, also in the Bluetooth part. */
    private Bundle appleModel(String id, int number) {
        if (id == null || number < 0 || number > 0xFFFF) return null;
        rows.setApplePick(id, number);
        for (BluetoothDevice d : bonded()) if (OwnRows.idOf(d.getAddress()).equals(id)) Link.choice(context, d.getAddress(), number);
        return Agent.ok();
    }

    /** The owner's picture for a card. Works for every paired Bluetooth device and for our cards. */
    private Bundle dress(String id, ParcelFileDescriptor picture) throws Exception {
        if (id == null) return null;
        CardPicture.keep(context, id, picture);
        if (home != null) home.redraw(id);
        String uri = CardPicture.uri(hooks, context, id);
        for (BluetoothDevice d : bonded()) if (OwnRows.idOf(d.getAddress()).equals(id)) worker.post(() -> hooks.install("picture", () -> {
            for (Object card : cards()) {
                if (!id.equals(Hooks.call(card, "getMyDeviceId"))) continue;
                Object fresh = rows.isOwnId(id) ? build.invoke(scanner, d, -1) : uri != null ? card : null;
                if (fresh == null) continue;
                if (uri != null) for (String s : new String[]{"setIcon", "setRawIcon"}) fresh.getClass().getMethod(s, String.class).invoke(fresh, uri);
                update.invoke(observer, fresh);
            }
        }));
        return Agent.ok();
    }

    /** The turning AirPods that ColorOS shows when they connect. It downloads them by itself. */
    private Bundle video(String name) throws Exception {
        if (name == null || !name.matches("[a-z_]{1,60}")) return null;
        for (File dir : new File[]{context.getFilesDir(), new File("/data/oplus/common/sau_res/res/mydevice_airpods_config/airpods_config")}) {
            File f = new File(dir, "airpods_dialog_animation_video/" + name + ".mp4");
            if (f.length() == 0) continue;
            Bundle b = Agent.ok();
            b.putParcelable(Hub.FILE, ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY));
            return b;
        }
        return null;
    }

    private static void download(String link, File target) throws Exception {
        HttpURLConnection c = (HttpURLConnection) URI.create(link).toURL().openConnection();
        c.setConnectTimeout(8_000);
        c.setReadTimeout(8_000);
        File part = File.createTempFile("pic", null, target.getParentFile());
        try (InputStream in = c.getInputStream(); OutputStream out = Files.newOutputStream(part.toPath())) {
            byte[] buffer = new byte[16_384];
            int total = 0;
            for (int n; (n = in.read(buffer)) > 0; ) {
                total += n;
                if (total > MAX_PICTURE) throw new java.io.IOException("picture too large");
                out.write(buffer, 0, n);
            }
        } catch (Exception e) {
            Files.deleteIfExists(part.toPath());
            throw e;
        } finally {
            c.disconnect();
        }
        Files.move(part.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
    }
}
