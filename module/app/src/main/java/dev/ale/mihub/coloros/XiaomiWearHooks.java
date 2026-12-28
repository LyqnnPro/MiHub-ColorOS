package dev.ale.mihub.coloros;

import android.content.Context;
import android.os.SystemClock;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/** Reads what Mi Fitness (once called Xiaomi Wear) already knows. One shared device class covers watches, bands and earphones. */
final class XiaomiWearHooks {
    private static final String DEVICE = "com.xiaomi.fitness.device.manager.bean.DeviceInfo";
    private static final String BATTERY = "com.xiaomi.fitness.device.manager.bean.BatteryInfo";
    private static final String EXTENSIONS = "com.xiaomi.fitness.device.manager.DeviceModelExtKt";
    /** Classes that store battery values. Their compiled code may contain a copy of the small setter we hook. */
    private static final String[] WRITERS = {
            "com.xiaomi.fitness.device.contact.syncer.BatterySyncer",
            "com.xiaomi.fitness.device.manager.DeviceBasicStatusDataHandler",
            "com.xiaomi.fitness.device.manager.provider.DeviceModelExtKt",
            "com.xiaomi.fitness.device.manager.ui.tab.DeviceTabV4ViewModel",
            "com.xiaomi.fitness.eco.device.manager.extensions.DeviceExtKt",
    };
    private static final String SYNCER = "com.xiaomi.fitness.device.contact.syncer.BatterySyncer";
    private static final String SYNC_CALLBACK = "com.xiaomi.fitness.device.contact.export.DeviceSyncCallback";
    private static final long REPEAT_MS = 60_000;

    private record Sent(Snapshot snapshot, long at) { }

    private final Hooks hooks;
    private final Map<String, Sent> sent = new ConcurrentHashMap<>();
    /** Xiaomi's own ids of the devices seen in this process. */
    private final Set<String> ids = ConcurrentHashMap.newKeySet();
    private final AtomicBoolean listening = new AtomicBoolean();
    private final WatchFace face;

    XiaomiWearHooks(Hooks hooks) {
        this.hooks = hooks;
        face = new WatchFace(hooks);
    }

    void install() throws Exception {
        Class<?> device = hooks.find(DEVICE);
        Class<?> battery = hooks.find(BATTERY);
        Method level = battery.getMethod("getBattery");
        Method mac = device.getMethod("getMac");
        Method name = device.getMethod("getName");
        Method id = device.getMethod("getDid");
        Method picture = pictureMethod(device);

        hooks.after(device.getMethod("setBatteryInfo", battery), "battery", (self, args, result) -> {
            Object info = args.get(0);
            if (info == null) return result;
            answerRequests();
            if (id.invoke(self) instanceof String did && !did.isEmpty()) ids.add(did);
            String url = null;
            try {
                url = picture == null ? null : (String) picture.invoke(null, self);
            } catch (ReflectiveOperationException e) {
                hooks.failOnce("picture", e);
            }
            publish(new Snapshot((String) mac.invoke(self), (String) name.invoke(self), (Integer) level.invoke(info),
                    null, url, Snapshot.Kind.WEARABLE));
            return result;
        });
        hooks.install("xiaomi-wear face", face::install);
        for (String writer : WRITERS) hooks.install("xiaomi-wear writer", () -> hooks.deoptimizeAll(hooks.find(writer)));
    }

    /** On request, asks the watch for its battery through Xiaomi Wear's own sync. The answer arrives at the hook above. */
    private void answerRequests() {
        Context context = Hooks.appContext();
        if (context == null || !listening.compareAndSet(false, true)) return;
        Link.onRequest(context, hooks, Set.of(Link.PKG_BLUETOOTH), asked -> {
            sent.clear();
            face.sendAll(context);
            try {
                Class<?> syncer = hooks.find(SYNCER);
                Method sync = syncer.getMethod("syncData", String.class, hooks.find(SYNC_CALLBACK));
                Object instance = syncer.getConstructor().newInstance();
                for (String did : ids) sync.invoke(instance, did, null);
                hooks.infoOnce("battery sync requested");
            } catch (ReflectiveOperationException e) {
                hooks.failOnce("battery sync", e);
            }
        });
    }

    private Method pictureMethod(Class<?> device) {
        try {
            return hooks.find(EXTENSIONS).getMethod("getBigIcon", device);
        } catch (ReflectiveOperationException e) {
            hooks.failOnce("picture lookup", e);
            return null;
        }
    }

    private void publish(Snapshot s) {
        if (!s.isValid() || !s.hasBattery()) return;
        long now = SystemClock.elapsedRealtime();
        Sent last = sent.get(s.mac());
        if (last != null && last.snapshot().equals(s) && now - last.at() < REPEAT_MS) return;
        Context context = Hooks.appContext();
        if (context == null) return;
        sent.put(s.mac(), new Sent(s, now));
        Link.send(context, Link.PKG_BLUETOOTH, s);
        hooks.infoOnce("reading " + Snapshot.mask(s.mac()));
    }
}
