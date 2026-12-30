package dev.ale.mihub.coloros;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.drawable.Drawable;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * ColorOS's widgets for the home and lock screen, and the device lists in their settings. ColorOS knows no
 * icon for our watches, cameras and routers there and shows headphones or a placeholder, so this sets the right one.
 */
final class ListIcons {
    private static final String[] PAGES = {"com.oplus.mydevices.remotecards.settings.SelectDeviceListFragment",
            "com.oplus.mydevices.remotecards.quickcardsettings.QuickSelectDeviceListFragment",
            "com.oplus.mydevices.quickapp.devicepreview.singlecard.DeviceSingleCardListContentFragment"};
    private static final String ROW = "androidx.preference.Preference";

    private final Hooks hooks;
    private final Function<IconSpec, String> drawing;

    /** @param drawing picks the name of the drawing: given an icon, for the colours of the current theme */
    ListIcons(Hooks hooks, Function<IconSpec, String> drawing) {
        this.hooks = hooks;
        this.drawing = drawing;
    }

    void install(Class<?> device) throws Exception {
        Class<?> row = hooks.find(ROW);
        Method setIcon = Hooks.onlyMethod(row, void.class, Drawable.class);
        for (String page : PAGES) {
            hooks.install("list icons " + page.substring(page.lastIndexOf('.') + 1), () -> {
                Class<?> owner = hooks.find(page);
                Method fill = Hooks.onlyMethod(owner, void.class, List.class);
                hooks.after(fill, "list icons", (self, args, result) -> {
                    fix(self, row, device, setIcon);
                    return result;
                });
            });
        }
    }

    /** The widgets themselves draw their icon after a word for the type. A paired watch is "some Bluetooth device" there, drawn as headphones. */
    void installTypes(Class<?> device) throws Exception {
        Class<?> data = hooks.find("com.oplus.mydevices.domain.entities.cards.QuickCardDeviceData");
        Field type = data.getDeclaredField("type");
        if (type.getType() != String.class) throw new NoSuchFieldException("type");
        type.setAccessible(true);
        Class<?> maker = hooks.find("com.oplus.mydevices.quickapp.data.QuickCardDeviceDataConverter");
        hooks.after(Hooks.onlyMethod(maker, data, device, boolean.class), "widget type", (self, args, result) -> {
            Context context = Hooks.appContext();
            String word = context == null || result == null ? null
                    : typeWord(saved(context).kind((String) Hooks.call(args.get(0), "getMyDeviceId")));
            if (word != null) type.set(result, word);
            return result;
        });
    }

    /** The picture on the headphone widget, without its empty border. */
    void installPictures(Class<?> device) throws Exception {
        Class<?> data = hooks.find("com.oplus.mydevices.domain.entities.cards.QuickCardDeviceData");
        Field icon = data.getDeclaredField("icon");
        if (icon.getType() != String.class) throw new NoSuchFieldException("icon");
        icon.setAccessible(true);
        Class<?> maker = hooks.find("com.oplus.mydevices.quickapp.data.QuickCardDeviceDataConverter");
        hooks.after(Hooks.onlyMethod(maker, data, device, boolean.class), "widget picture", (self, args, result) -> {
            String now = result == null ? null : (String) icon.get(result), tight = CardPicture.tight(Hooks.appContext(), now);
            if (tight != null && !tight.equals(now)) icon.set(result, tight);
            return result;
        });
    }

    /** Only words every ColorOS widget has a drawing for. Null: ColorOS knows better. */
    static String typeWord(Kind kind) {
        if (kind == null) return null;
        return switch (kind) {
            case WATCH -> "os17_WATCH";
            case BAND -> "WRISTBAND";
            case CAMERA -> "CAMERA";
            default -> null;
        };
    }

    /** Widgets run in another process than our storage, so the saved file is read directly, and never written. */
    private static OwnRows saved(Context context) {
        @SuppressWarnings("deprecation")
        SharedPreferences saved = context.getSharedPreferences(OwnRows.FILE, Context.MODE_MULTI_PROCESS);
        return new OwnRows(new ReadOnly(saved));
    }

    private void fix(Object page, Class<?> row, Class<?> device, Method setIcon) throws Exception {
        Context context = Hooks.appContext();
        if (context == null) return;
        OwnRows rows = saved(context);
        for (Object r : rowsOf(page, row)) {
            Object d = deviceOf(r, device);
            IconSpec icon = d == null ? null : rows.icon((String) Hooks.call(d, "getMyDeviceId"));
            int id = icon == null ? 0 : MyDevicesHooks.drawableId(drawing.apply(icon));
            if (id != 0) setIcon.invoke(r, context.getDrawable(id));
        }
    }

    /** The page keeps its rows in a list. */
    private static List<?> rowsOf(Object page, Class<?> row) throws IllegalAccessException {
        for (Field f : page.getClass().getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers()) || f.getType() != List.class) continue;
            f.setAccessible(true);
            if (f.get(page) instanceof List<?> l && !l.isEmpty() && l.stream().allMatch(row::isInstance)) return List.copyOf(l);
        }
        return List.of();
    }

    /** A row does not know its device, but its tap action does. */
    static Object deviceOf(Object row, Class<?> device) throws IllegalAccessException {
        for (Class<?> c = row.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers()) || !f.getType().isInterface()) continue;
                f.setAccessible(true);
                Object action = f.get(row);
                if (action == null || action.getClass().getName().startsWith("java.")) continue;
                for (Field g : action.getClass().getDeclaredFields()) {
                    if (Modifier.isStatic(g.getModifiers()) || g.getType() != device) continue;
                    g.setAccessible(true);
                    return g.get(action);
                }
            }
        }
        return null;
    }

    static boolean isNight(Context context) {
        return (context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    private record ReadOnly(SharedPreferences prefs) implements OwnRows.Store {
        @Override
        public Map<String, String> load() {
            Map<String, String> out = new java.util.HashMap<>();
            prefs.getAll().forEach((k, v) -> { if (v instanceof String s) out.put(k, s); });
            return out;
        }

        @Override public void put(String key, String value) { }
        @Override public void remove(Collection<String> keys) { }
    }
}
