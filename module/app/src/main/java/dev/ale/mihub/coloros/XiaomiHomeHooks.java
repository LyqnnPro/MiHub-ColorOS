package dev.ale.mihub.coloros;

import android.content.ContentProvider;
import android.content.Context;
import android.os.Bundle;
import android.os.Parcel;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Lets My Devices ask Xiaomi Home for cameras and routers, through the provider Xiaomi made for its own system.
 * Only one extra, read-only question is added, and only My Devices gets an answer to it.
 */
final class XiaomiHomeHooks {
    static final String AUTHORITY = "com.xiaomi.smarthome.control_state";
    static final String METHOD = "dev.ale.mihub.devices";
    static final String KEY_DEVICES = "devices";

    private static final String PROVIDER = "com.xiaomi.smarthome.control.MijiaStateProvider";
    private static final String ENTITY = "com.xiaomi.smarthome.controls.DeviceShadowEntity";
    private static final String DEVICE_API = "com.xiaomi.smarthome.device.api.DeviceApi";
    private static final String ONLINE_CALLBACK = "com.xiaomi.smarthome.control.OooOOOO";
    private static final long ONLINE_TIMEOUT_S = 8;

    private final Hooks hooks;
    private volatile Object waitingCallback;
    private volatile CompletableFuture<Object> waiting;
    private boolean onlineReady;

    XiaomiHomeHooks(Hooks hooks) { this.hooks = hooks; }

    void install() throws Exception {
        Method call = hooks.find(PROVIDER).getDeclaredMethod("call", String.class, String.class, String.class, Bundle.class);
        hooks.around(call, chain -> {
            if (!METHOD.equals(chain.getArg(1))) return chain.proceed();
            ContentProvider provider = (ContentProvider) chain.getThisObject();
            if (!Link.PKG_MY_DEVICES.equals(provider.getCallingPackage())) return new Bundle();
            try {
                return answer(provider.getContext());
            } catch (Throwable t) {
                hooks.failOnce("read Xiaomi Home", t);
                return new Bundle();
            }
        });
        hooks.install("xiaomi-home online", this::prepareOnline);
    }

    private synchronized Bundle answer(Context context) throws Exception {
        Map<String, HomeDevice> found = readSaved(context);
        Map<String, Boolean> online = found.isEmpty() ? Map.of() : askOnline(context, found.keySet());
        ArrayList<Bundle> out = new ArrayList<>();
        for (HomeDevice d : found.values()) {
            Bundle b = new Bundle();
            b.putString("did", d.did());
            b.putString("model", d.model());
            b.putString("name", d.name());
            b.putString("room", d.room());
            b.putString("picture", d.picture());
            // After a fresh start the saved copy calls everything offline. Only the server's "offline" counts.
            Boolean state = online.getOrDefault(d.did(), Boolean.TRUE.equals(d.online()) ? true : null);
            if (state != null) b.putBoolean("online", state);
            out.add(b);
        }
        hooks.infoOnce("answered with " + out.size() + " devices, online state known for " + online.size());
        Bundle result = new Bundle();
        result.putParcelableArrayList(KEY_DEVICES, out);
        return result;
    }

    /** Xiaomi Home saves its device list for its own widgets and controls. One file per home. */
    private Map<String, HomeDevice> readSaved(Context context) throws Exception {
        Class<?> entity = hooks.find(ENTITY);
        File[] files = new File(context.getFilesDir(), "control").listFiles((dir, n) -> n.startsWith("DeviceShadowEntity"));
        // Nothing saved: never opened, signed out or cleared. That is an answer, not an error.
        if (files == null) return Map.of();
        Map<String, HomeDevice> out = new LinkedHashMap<>();
        for (File file : files) {
            byte[] bytes = Files.readAllBytes(file.toPath());
            Parcel parcel = Parcel.obtain();
            try {
                parcel.unmarshall(bytes, 0, bytes.length);
                parcel.setDataPosition(0);
                for (int left = parcel.readInt(); left > 0; left--) {
                    Object e = parcel.readParcelable(hooks.loader, entity);
                    if (e == null) continue;
                    HomeDevice d = HomeDevice.of(text(e, "getId"), text(e, "getModel"), text(e, "getName"),
                            text(e, "getRoomName"), text(e, "getIconUrl"), savedOnline(e));
                    if (d != null) out.put(d.did(), d);
                }
            } finally {
                parcel.recycle();
            }
        }
        return out;
    }

    /** The state at the time Xiaomi Home saved its list. Used only when the server does not answer. */
    private static Boolean savedOnline(Object entity) {
        try {
            return (Boolean) Hooks.call(entity, "isOnline");
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private static String text(Object target, String getter) throws ReflectiveOperationException {
        return (String) Hooks.call(target, getter);
    }

    /** Xiaomi's callback is an abstract class, so we borrow one of its own and listen to that single object. */
    private void prepareOnline() throws Exception {
        Class<?> callback = hooks.find(ONLINE_CALLBACK);
        for (Method m : callback.getDeclaredMethods()) {
            boolean success = m.getName().equals("onSuccess");
            if (m.isSynthetic() || m.getParameterCount() != 1 || !(success || m.getName().equals("onFailure"))) continue;
            hooks.around(m, chain -> {
                CompletableFuture<Object> f = waiting;
                if (f == null || chain.getThisObject() != waitingCallback) return chain.proceed();
                f.complete(success ? chain.getArg(0) : null);
                return null;
            });
        }
        onlineReady = true;
    }

    private Map<String, Boolean> askOnline(Context context, Collection<String> dids) {
        Map<String, Boolean> out = new HashMap<>();
        if (!onlineReady) return out;
        try {
            Constructor<?> create = hooks.find(ONLINE_CALLBACK).getConstructor(ArrayList.class, boolean.class);
            Object callback = create.newInstance(new ArrayList<>(), false);
            Method ask = hooks.find(DEVICE_API).getMethod("getDeviceOnline", Context.class, Collection.class,
                    callback.getClass().getSuperclass());
            waitingCallback = callback;
            waiting = new CompletableFuture<>();
            ask.invoke(null, context, new ArrayList<>(dids), callback);
            JSONObject answer = (JSONObject) waiting.get(ONLINE_TIMEOUT_S, TimeUnit.SECONDS);
            JSONArray list = answer == null ? null : answer.optJSONArray("list");
            for (int i = 0; list != null && i < list.length(); i++) {
                JSONObject d = list.optJSONObject(i);
                // Newer servers send true/false, older ones 1/0.
                Object state = d == null ? null : d.opt("is_online");
                if (state != null) out.put(d.optString("did"), "1".equals(state.toString()) || "true".equals(state.toString()));
            }
        } catch (Throwable t) {
            hooks.failOnce("online state", t);
        } finally {
            waiting = null;
            waitingCallback = null;
        }
        return out;
    }
}
