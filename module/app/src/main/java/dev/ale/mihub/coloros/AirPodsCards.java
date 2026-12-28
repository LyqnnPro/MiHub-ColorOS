package dev.ale.mihub.coloros;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.Context;
import android.content.res.Resources;
import android.graphics.drawable.Drawable;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Right type and picture for every AirPods card. ColorOS reads "features unknown", its answer for AirPods that are not
 * connected, as "has every feature". One of them is "over-ear", so all AirPods turn into headphones and are saved that way.
 */
@SuppressLint({"DiscouragedApi", "MissingPermission", "UseCompatLoadingForDrawables"})
final class AirPodsCards {
    private static final String CORE = "com.heytap.mydevices.plugin.airpods.core.";
    /** What ColorOS calls the two kinds. */
    private static final int OVER_EAR = 2000, EARBUDS = 2001;
    private static final int UNKNOWN = -1;

    /** My Devices' number for the headphones whose page is open. */
    static volatile String page;

    private final Hooks hooks;
    private volatile String noted;

    AirPodsCards(Hooks hooks) { this.hooks = hooks; }

    /** Some ColorOS versions bring the AirPods pages along but leave them switched off. Nothing is hooked where they are on. */
    void switchOn() throws Exception {
        Method get = Class.forName("android.os.SystemProperties").getMethod("get", String.class, String.class);
        if ("true".equalsIgnoreCase((String) get.invoke(null, AirPodsHooks.SWITCH, ""))) return;
        hooks.after(get, "airpods switch", (self, args, result) -> AirPodsHooks.SWITCH.equals(args.get(0)) ? "true" : result);
        hooks.note("airpods support", "was off in ColorOS, now on");
    }

    void install(Class<?> info) throws Exception {
        Class<?> device = hooks.find("android.bluetooth.OplusBluetoothDevice");
        Method model = device.getMethod("getDeviceModel");
        hooks.after(device.getMethod("getDeviceExtendFeatureMask"), "airpods features", (self, args, result) -> {
            int said = (Integer) result;
            // Over-ear is already in the answer.
            if (said != UNKNOWN && (said & 2) != 0) return result;
            String name = (String) model.invoke(self);
            boolean max = AppleNumbers.MAX.equals(name);
            // Known earbuds. Without over-ear, Max would become earbuds as well, and stay it.
            if (said != UNKNOWN && !max) return result;
            // Connected Max: their functions are still being asked for, and over-ear is what ColorOS assumes for "unknown".
            return max && maxConnected() ? (Object) UNKNOWN : (Object) features(name);
        });
        for (String caller : new String[]{CORE + "AirpodsJobHelper", CORE + "AirpodsBluetoothManager$startGetDeviceInfo$2$1", "com.heytap.mydevices.core.bluetooth.OplusBluetoothAdapterWrapper"})
            hooks.deoptimizeCallers(caller);

        Field type = info.getDeclaredField("deviceSecondaryType");
        type.setAccessible(true);
        Method setIcon = info.getMethod("setIcon", String.class), setRawIcon = info.getMethod("setRawIcon", String.class);
        hooks.around(maker(info), chain -> {
            BluetoothDevice d = (BluetoothDevice) chain.getArg(0);
            Object before = chain.getArg(1);
            // What was saved wrong is put right, in both directions.
            boolean max = isMax(d);
            if (before != null && Integer.valueOf(max ? EARBUDS : OVER_EAR).equals(type.get(before))) type.set(before, max ? OVER_EAR : EARBUDS);
            Object card = chain.proceed();
            try {
                if (max && card != null) cardNote(Integer.valueOf(OVER_EAR).equals(type.get(card)) ? "headphones" : "earbuds, wrong");
                String own = card == null ? null : CardPicture.uri(hooks, Hooks.appContext(), OwnRows.idOf(d.getAddress()));
                if (own != null) {
                    setIcon.invoke(card, own);
                    setRawIcon.invoke(card, own);
                }
            } catch (Exception e) {
                hooks.failOnce("own airpods picture", e);
            }
            return card;
        });

        // For its card ColorOS has a tiny picture of over-ear headphones, but also the same one in a good size.
        hooks.after(hooks.find(CORE + "AirpodsIconHelper").getMethod("getHomeIconUri", int.class, boolean.class), "over-ear picture", (self, args, result) -> {
            Context c = Hooks.appContext();
            int id = c == null || !args.get(0).equals(OVER_EAR) ? 0 : drawable(c, "airpods_max");
            return id == 0 ? result : CardPicture.share(hooks, c, id, "over_ear");
        });
    }

    private void cardNote(String now) {
        if (now.equals(noted)) return;
        noted = now;
        hooks.note("airpods max card", now);
    }

    /** The page of the headphones does not use the picture of the card. Its own one is replaced while it loads. */
    void installPage() throws Exception {
        Set<Integer> pictures = new HashSet<>();
        Hooks.Around swap = chain -> {
            Context c = Hooks.appContext();
            if (c == null) return chain.proceed();
            if (pictures.isEmpty()) for (String s : new String[]{"airpods_max", "airpods_fragment_max", "airpods_fragment_lid", "airpods_fragment_pro_lid"}) pictures.add(drawable(c, s));
            if (!pictures.contains((Integer) chain.getArg(0))) return chain.proceed();
            File own = pagePicture(c);
            Drawable d = own == null ? null : Drawable.createFromPath(own.getPath());
            return d == null ? chain.proceed() : d;
        };
        // Android's compiler builds the second into the first, so both are needed.
        hooks.around(Context.class.getDeclaredMethod("getDrawable", int.class), swap);
        hooks.around(Resources.class.getDeclaredMethod("getDrawable", int.class, Resources.Theme.class), swap);
    }

    /** The one method that turns a Bluetooth device into an AirPods card. Its name changes with updates, its shape does not. */
    private Method maker(Class<?> info) throws ReflectiveOperationException {
        for (Method m : hooks.find(CORE + "a").getDeclaredMethods()) {
            if (Modifier.isStatic(m.getModifiers()) && m.getReturnType() == info
                    && Arrays.equals(m.getParameterTypes(), new Class<?>[]{BluetoothDevice.class, info, int.class})) return m;
        }
        throw new NoSuchMethodException("AirPods card");
    }

    private static int drawable(Context c, String name) { return c.getResources().getIdentifier(name, "drawable", c.getPackageName()); }

    /** The owner's picture for the headphones whose page is open. Never the one of another pair. */
    private static File pagePicture(Context c) { return CardPicture.file(c, page); }

    private static boolean maxConnected() throws ReflectiveOperationException {
        BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
        Set<BluetoothDevice> paired = a == null ? null : a.getBondedDevices();
        if (paired != null) for (BluetoothDevice d : paired) if (isMax(d) && (Boolean) Hooks.call(d, "isConnected")) return true;
        return false;
    }

    /** By model number, as everywhere. The page runs in a process of its own, so the saved file is read. */
    @SuppressWarnings("deprecation")
    private static boolean isMax(BluetoothDevice d) {
        if (d == null) return false;
        Context c = Hooks.appContext();
        if (c != null) {
            android.content.SharedPreferences saved = c.getSharedPreferences(OwnRows.FILE, Context.MODE_MULTI_PROCESS);
            String id = OwnRows.idOf(d.getAddress());
            int number = OwnRows.number(saved.getString(OwnRows.APPLE_PICK + id, null));
            if (number == 0) number = OwnRows.number(saved.getString(OwnRows.APPLE + id, null));
            if (number != 0) return AppleNumbers.MAX.equals(AppleNumbers.colorOsName(number));
        }
        return d.getName() != null && d.getName().toLowerCase(Locale.ROOT).contains("airpods max");
    }

    /**
     * ColorOS's own table, from its Bluetooth part. Only Max has the 2 for over-ear. Asked for Max only while its data channel
     * is closed: then noise control cannot work, so it is left out. With an open channel ColorOS knows the answer itself.
     */
    static int features(String model) {
        if (model == null || !model.startsWith("AirPods")) return UNKNOWN;
        if (model.contains("Max")) return 1 | 2;
        if (model.contains("Pro 1")) return 1637;
        if (model.contains("Pro")) return 1149;
        if (model.contains("(ANC)") || model.contains("AirPods 5")) return 1661;
        return model.contains("AirPods 1") || model.contains("AirPods 2") ? 33 : 97;
    }
}
