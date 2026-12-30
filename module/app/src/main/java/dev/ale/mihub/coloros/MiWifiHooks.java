package dev.ale.mihub.coloros;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

import org.json.JSONArray;
import org.json.JSONException;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Tells My Devices which routers Mi WiFi knows and which are online. Mi WiFi keeps no list on the phone, so its own
 * request is used, the same it sends when it is opened. Nothing on a router is changed.
 */
final class MiWifiHooks {
    /** Made for Xiaomi Home, so it is open to other apps: the way in while Mi WiFi is closed. */
    static final String DOOR = "com.xiaomi.router.main.SmartHomeReceiver";
    static final String QUESTION = "dev.ale.mihub.routers";
    private static final String BRIDGE = "com.xiaomi.router.common.application.RouterBridge";
    private static final String DATA = "com.xiaomi.router.common.api.model.CoreResponseData$";
    private static final String REQUESTS = "com.xiaomi.router.common.api.util.api.e";

    /** All of them travel in one message, which Android limits to about 1 MB. */
    private static final int MOST_PICTURES = 5, MOST_BYTES = 100_000;

    private record Router(String serial, String hardware, String name, String status) { }

    private final Hooks hooks;
    private final Map<String, Router> routers = new LinkedHashMap<>();
    private final Map<String, String> states = new LinkedHashMap<>();
    private boolean listed;

    MiWifiHooks(Hooks hooks) { this.hooks = hooks; }

    void install() throws Exception {
        Class<?> bridge = hooks.find(BRIDGE), info = hooks.find(DATA + "RouterInfo"), status = hooks.find(DATA + "RouterStatus");
        hooks.after(taking(bridge, info), "router list", (self, args, result) -> {
            setRouters((List<?>) args.get(0));
            publish();
            return result;
        });
        hooks.after(taking(bridge, status), "router states", (self, args, result) -> {
            setStates((List<?>) args.get(0));
            publish();
            return result;
        });
        hooks.install("mi-wifi door", this::openDoor);
    }

    private void openDoor() throws Exception {
        hooks.around(hooks.find(DOOR).getMethod("onReceive", Context.class, Intent.class), chain -> {
            Intent intent = (Intent) chain.getArg(1);
            if (intent == null || !intent.hasExtra(QUESTION)) return chain.proceed();
            if (Link.PKG_MY_DEVICES.equals(((BroadcastReceiver) chain.getThisObject()).getSentFromPackage()))
                hooks.install("mi-wifi request", () -> ask((Context) chain.getArg(0)));
            return null;
        });
    }

    private void ask(Context context) throws Exception {
        // Only whether it is there. Its content is the sign-in and is never read.
        if (!context.getSharedPreferences(Link.PKG_MI_WIFI, Context.MODE_PRIVATE).contains("credential")) {
            hooks.infoOnce("Mi WiFi is signed out");
            Link.routers(context, "[]", Bundle.EMPTY);
            return;
        }
        Class<?> requests = hooks.find(REQUESTS);
        for (String answer : new String[]{"RouterListResult", "RouterStatusResult"}) {
            returning(requests, hooks.find(DATA + answer)).invoke(null, (Object) null);
        }
    }

    private synchronized void setRouters(List<?> list) throws ReflectiveOperationException {
        if (list == null) return;
        listed = true;
        routers.clear();
        for (Object r : list) {
            // Parts of a mesh are no routers of their own. Mi WiFi leaves them out of its list too.
            if (r == null || "1".equals(text(r, "whcRole"))) continue;
            String serial = text(r, "routerId");
            if (!serial.isEmpty()) routers.put(text(r, "routerPrivateId"), new Router(serial, text(r, "routerModel"), text(r, "routerName"), text(r, "status")));
        }
    }

    private synchronized void setStates(List<?> list) throws ReflectiveOperationException {
        if (list == null) return;
        for (Object s : list) if (s != null) states.put(text(s, "routerPrivateId"), text(s, "status"));
    }

    private synchronized void publish() throws JSONException {
        Context context = Hooks.appContext();
        if (context == null || !listed) return;
        JSONArray out = new JSONArray();
        StringBuilder seen = new StringBuilder();
        Bundle pictures = new Bundle();
        for (Map.Entry<String, Router> e : routers.entrySet()) {
            Router r = e.getValue();
            Boolean online = online(states.getOrDefault(e.getKey(), r.status()));
            out.put(WifiRouters.write(r.serial(), r.hardware(), r.name(), online));
            if (Boolean.TRUE.equals(online) && pictures.size() < MOST_PICTURES) pictures.putByteArray(WifiRouters.key(r.serial()), picture(context, r.hardware()));
            seen.append(' ').append(WifiRouters.model(r.hardware())).append('=').append(online);
        }
        hooks.note("mi-wifi routers", out.length() + seen.toString());
        Link.routers(context, out.toString(), pictures);
    }

    /** The picture Mi WiFi itself shows for this model, or null. */
    private byte[] picture(Context context, String hardware) {
        for (String name : WifiRouters.pictures(hardware)) {
            int id = context.getResources().getIdentifier(name, "drawable", Link.PKG_MI_WIFI);
            if (id == 0) continue;
            try (InputStream in = context.getResources().openRawResource(id)) {
                byte[] bytes = in.readNBytes(MOST_BYTES + 1);
                if (bytes.length <= MOST_BYTES) return bytes;
            } catch (IOException | android.content.res.Resources.NotFoundException e) {
                hooks.failOnce("router picture", e);
            }
        }
        return null;
    }

    /** Null for "timeout" and everything else that says neither. */
    static Boolean online(String status) {
        return "online".equalsIgnoreCase(status) ? Boolean.TRUE : "offline".equalsIgnoreCase(status) ? Boolean.FALSE : null;
    }

    private static String text(Object target, String field) throws ReflectiveOperationException {
        Field f = target.getClass().getField(field);
        return f.get(target) instanceof String s ? s : "";
    }

    /** Methods have short names that change with every version, so they are found by what they take or return. */
    static Method taking(Class<?> owner, Class<?> item) throws NoSuchMethodException {
        for (Method m : owner.getDeclaredMethods()) {
            Type[] p = m.getGenericParameterTypes();
            if (Modifier.isPublic(m.getModifiers()) && !m.isSynthetic() && p.length == 1 && m.getParameterTypes()[0] == List.class && holds(p[0], item)) return m;
        }
        throw new NoSuchMethodException("list of " + item.getSimpleName());
    }

    static Method returning(Class<?> owner, Class<?> item) throws NoSuchMethodException {
        for (Method m : owner.getDeclaredMethods())
            if (Modifier.isStatic(m.getModifiers()) && m.getParameterCount() == 1 && !m.getParameterTypes()[0].isPrimitive() && holds(m.getGenericReturnType(), item)) return m;
        throw new NoSuchMethodException("request for " + item.getSimpleName());
    }

    private static boolean holds(Type type, Class<?> item) {
        return type instanceof ParameterizedType t && t.getActualTypeArguments().length == 1 && t.getActualTypeArguments()[0] == item;
    }
}
