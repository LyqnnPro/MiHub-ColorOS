package dev.ale.mihub.coloros;

import android.app.Activity;
import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.ContentProviderClient;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.RemoteException;
import android.os.SystemClock;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Shows Xiaomi Home devices in My Devices. Runs in the process that owns the device list. */
final class HomeCards {
    private static final String HOME_PAGE = "DeviceCardHomeActivity";
    private static final long REPEAT_MS = 60_000;
    private static final long MIN_GAP_MS = 5_000;
    private static final long PANEL_GAP_MS = 5 * 60_000;
    private static final int GIVE_UP_AFTER = 3;

    private final Hooks hooks;
    private final Context context;
    private final OwnRows rows;
    private final Object observer;
    private final Object gson;
    private final Class<?> info;
    private final Method fromJson;
    private final Method add;
    private final Method update;
    private final Method remove;
    private final Handler handler;
    private final Map<String, HomeDevice> shown = new HashMap<>();
    private final OfflineCheck offline = new OfflineCheck();
    private boolean pageOpen;
    private int silent;
    private volatile long lastAsk;
    private volatile List<HomeDevice> known = List.of();

    HomeCards(Hooks hooks, Context context, OwnRows rows, Object observer, Class<?> info) throws Exception {
        this.hooks = hooks;
        this.context = context;
        this.rows = rows;
        this.observer = observer;
        this.info = info;
        Class<?> gsonClass = hooks.find("com.google.gson.Gson");
        gson = gsonClass.getConstructor().newInstance();
        fromJson = gsonClass.getMethod("fromJson", String.class, Class.class);
        Class<?> type = hooks.find("com.oplus.mydevices.domain.ports.scanner.IDeviceObserver");
        add = type.getMethod("onDeviceAdd", info);
        update = type.getMethod("onDeviceUpdated", info);
        remove = type.getMethod("onDeviceRemoved", String.class, boolean.class, String.class);
        HandlerThread thread = new HandlerThread("MiHubHome");
        thread.start();
        handler = new Handler(thread.getLooper());
        known = saved();
    }

    void start() {
        ((Application) context.getApplicationContext()).registerActivityLifecycleCallbacks(new PageWatcher());
        IntentFilter filter = new IntentFilter(Intent.ACTION_PACKAGE_REMOVED);
        filter.addAction(Intent.ACTION_PACKAGE_ADDED);
        filter.addAction(Intent.ACTION_PACKAGE_CHANGED);
        filter.addAction(Intent.ACTION_PACKAGE_DATA_CLEARED);
        filter.addDataScheme("package");
        context.registerReceiver(new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent intent) {
                if (intent.getData() == null || !Link.PKG_XIAOMI_HOME.equals(intent.getData().getSchemeSpecificPart())) return;
                // During an update the old version is "removed" first. The new one follows in a moment.
                if (!intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) schedule(500);
            }
        }, filter, Context.RECEIVER_EXPORTED);
        schedule(2_000);
    }

    /** All devices of the last answer, also those that are not shown. Their state is unknown until the next answer. */
    List<HomeDevice> known() { return known; }

    private List<HomeDevice> saved() {
        List<HomeDevice> out = new ArrayList<>();
        try {
            String text = rows.homes();
            if (text == null) return fromCards();
            JSONArray list = new JSONArray(text);
            for (int i = 0; i < list.length(); i++) {
                JSONObject o = list.getJSONObject(i);
                HomeDevice d = HomeDevice.of(o.optString("did"), o.optString("model"), o.optString("name"), o.optString("room"),
                        o.optString("picture"), null);
                if (d != null) out.add(d);
            }
        } catch (JSONException e) {
            hooks.failOnce("saved home list", e);
        }
        return out;
    }

    /** Version 0.3 kept no list, only the cards. */
    private List<HomeDevice> fromCards() throws JSONException {
        List<HomeDevice> out = new ArrayList<>();
        for (String id : rows.homeIds()) {
            String[] target = rows.homeTarget(id);
            JSONObject card = new JSONObject(rows.get(id) == null ? "{}" : rows.get(id));
            HomeDevice d = target == null ? null : HomeDevice.of(target[0], target[1], card.optString("name"), card.optString("roomName"),
                    card.optString("icon"), null);
            if (d != null) out.add(d);
        }
        return out;
    }

    private void save(List<HomeDevice> devices) throws JSONException {
        JSONArray list = new JSONArray();
        for (HomeDevice d : devices)
            list.put(new JSONObject().put("did", d.did()).put("model", d.model()).put("name", d.name()).put("room", d.room())
                    .put("picture", d.picture()));
        rows.setHomes(list.toString());
    }

    /** Our app is open, so its list should be fresh. */
    void askSoon() { if (SystemClock.elapsedRealtime() - lastAsk > MIN_GAP_MS) schedule(0); }

    /** The panel is being drawn. Asks again now and then, so its state is not from yesterday. */
    void poke() { if (SystemClock.elapsedRealtime() - lastAsk > PANEL_GAP_MS) schedule(0); }

    /** The owner changed what is shown. Needs no new answer from Xiaomi Home. */
    /** The owner chose another picture. */
    void redraw(String id) {
        handler.post(() -> hooks.install("home picture", () -> {
            for (HomeDevice d : known) {
                if (!d.cardId().equals(id) || rows.get(id) == null) continue;
                HomeDevice now = shown.getOrDefault(id, d);
                boolean online = new JSONObject(rows.get(id)).optBoolean("online");
                send(now.online() == null ? now.withOnline(online) : now, rows.get(id));
            }
        }));
    }

    void applyChoices() {
        handler.post(() -> hooks.install("home choices", () -> apply(known)));
    }

    private void schedule(long delay) {
        handler.removeCallbacksAndMessages(this);
        handler.postDelayed(this::refresh, this, delay);
    }

    void refresh() {
        lastAsk = SystemClock.elapsedRealtime();
        boolean unsure = false;
        try {
            List<HomeDevice> devices = ask();
            if (devices != null) {
                for (int i = 0; i < devices.size(); i++) {
                    HomeDevice d = devices.get(i);
                    Boolean state = offline.settle(d.did(), d.online(), lastAsk);
                    if (java.util.Objects.equals(state, d.online())) continue;
                    unsure = true;
                    devices.set(i, d.withOnline(state));
                }
                silent = 0;
                known = devices;
                save(devices);
                apply(devices);
            } else if (++silent == GIVE_UP_AFTER) {
                markUnreachable();
            }
        } catch (Throwable t) {
            hooks.failOnce("home cards", t);
        }
        if (unsure) schedule(OfflineCheck.WAIT_MS);
        else if (pageOpen) schedule(REPEAT_MS);
    }

    /** Null means no answer, so the cards stay as they are. */
    private List<HomeDevice> ask() throws Exception {
        try {
            if (!context.getPackageManager().getApplicationInfo(Link.PKG_XIAOMI_HOME, 0).enabled) return List.of();
        } catch (PackageManager.NameNotFoundException e) {
            return List.of();
        }
        Bundle answer;
        // "Unstable": if Xiaomi Home dies while answering, Android must not stop My Devices along with it.
        try (ContentProviderClient client = context.getContentResolver()
                .acquireUnstableContentProviderClient(XiaomiHomeHooks.AUTHORITY)) {
            answer = client == null ? null : client.call(XiaomiHomeHooks.METHOD, null, null);
        } catch (RemoteException e) {
            answer = null;
        }
        ArrayList<Bundle> list = answer == null ? null : answer.getParcelableArrayList(XiaomiHomeHooks.KEY_DEVICES, Bundle.class);
        if (list == null) {
            hooks.infoOnce("Xiaomi Home gave no device list");
            return null;
        }
        List<HomeDevice> out = new ArrayList<>();
        for (Bundle b : list) {
            HomeDevice d = HomeDevice.of(b.getString("did"), b.getString("model"), b.getString("name"), b.getString("room"),
                    b.getString("picture"), b.containsKey("online") ? b.getBoolean("online") : null);
            if (d != null) out.add(d);
        }
        return out;
    }

    private void apply(List<HomeDevice> devices) throws Exception {
        Set<String> present = new HashSet<>();
        for (HomeDevice d : devices) {
            String id = d.cardId();
            if (!rows.shown(id, d.kind().shownByDefault)) continue;
            present.add(id);
            String saved = rows.get(id);
            if (saved != null && (d.online() == null || d.equals(shown.get(id)))) continue;
            rows.claimHome(id, d.did(), d.model());
            send(d, saved);
            shown.put(id, d);
            hooks.info((saved == null ? "added " : "updated ") + d.kind() + ", online: " + d.online());
        }
        for (String id : rows.homeIds()) {
            if (present.contains(id) || !rows.has(id)) continue;
            remove.invoke(observer, id, false, "");
            shown.remove(id);
            hooks.info("removed a card that is no longer listed or shown");
        }
    }

    private void send(HomeDevice d, String saved) throws Exception {
        (saved == null ? add : update).invoke(observer, fromJson.invoke(gson, json(d, saved), info));
    }

    /** Xiaomi Home stays silent. Saying "connected" for ever would be wrong. */
    private void markUnreachable() throws Exception {
        for (Map.Entry<String, HomeDevice> e : new HashMap<>(shown).entrySet()) {
            HomeDevice d = e.getValue();
            String saved = rows.get(e.getKey());
            if (saved == null || !Boolean.TRUE.equals(d.online())) continue;
            HomeDevice off = d.withOnline(false);
            send(off, saved);
            shown.put(e.getKey(), off);
        }
    }

    /**
     * Type OTHER on purpose: the stock CAMERA type adds a power button that only works with Oppo's own smart home.
     * CONNECTED and DISCONNECTED are the states that get a readable text on such a card.
     */
    private String json(HomeDevice d, String saved) throws Exception {
        String own = CardPicture.uri(hooks, context, d.cardId()), picture = own != null ? own : d.picture();
        long now = System.currentTimeMillis();
        boolean online = Boolean.TRUE.equals(d.online());
        return new JSONObject()
                .put("id", d.cardId()).put("name", d.name()).put("roomName", d.room())
                .put("type", "OTHER").put("source", "UNKNOWN").put("packageName", Link.PKG_MY_DEVICES)
                .put("online", online).put("connectState", online ? "CONNECTED" : "DISCONNECTED")
                .put("icon", picture).put("rawIcon", picture)
                .put("iconId", "sAlm").put("modelId", "sAlm").put("productId", "sAlm").put("mac", "")
                .put("authState", true).put("autoSwitch", true).put("feature", 0).put("mask", -1)
                .put("tslList", new JSONArray()).put("shortcuts", new JSONArray())
                .put("createTime", saved == null ? now : new JSONObject(saved).optLong("createTime", now))
                .put("updateTime", now).toString();
    }

    /** Opens the device's own page in Xiaomi Home. Taps arrive in several processes, so this reads the saved file. */
    static boolean open(Context context, String cardId) {
        if (cardId == null) return false;
        @SuppressWarnings("deprecation")
        SharedPreferences prefs = context.getSharedPreferences(OwnRows.FILE, Context.MODE_MULTI_PROCESS);
        String[] target = OwnRows.parseHome(prefs.getString(OwnRows.HOME + cardId, null));
        if (target == null) return false;
        if (!enabled(context, Link.PKG_XIAOMI_HOME)) return explain(context, cardId);
        // The same fields Xiaomi Home's own device controls send. Without them its page stays on "Loading".
        context.startActivity(new Intent("com.xiaomi.smarthome.action.viewdevice")
                .setClassName(Link.PKG_XIAOMI_HOME, "com.xiaomi.smarthome.device.utils.DeviceLauncher2")
                .putExtra("device_id", target[0]).putExtra("user_model", target[1])
                .putExtra("source_tag", "isolate-control").putExtra("from", "fusion")
                .putExtra("from_main_activity", true).putExtra("floating", false)
                .putExtra("timestamp", System.currentTimeMillis())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        return true;
    }

    static boolean enabled(Context context, String packageName) {
        try {
            return context.getPackageManager().getApplicationInfo(packageName, 0).enabled;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    /** The Xiaomi app is missing. Our own page for this device says which one to install. */
    static boolean explain(Context context, String cardId) {
        context.startActivity(new Intent().setClassName(Hub.OWN_PACKAGE, Hub.OWN_PACKAGE + ".ui.DeviceActivity")
                .putExtra(Hub.ID, cardId).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        return true;
    }

    private final class PageWatcher implements Application.ActivityLifecycleCallbacks {
        private long last;

        @Override
        public void onActivityResumed(Activity a) {
            if (!a.getClass().getSimpleName().equals(HOME_PAGE)) return;
            long now = SystemClock.elapsedRealtime();
            long wait = last == 0 ? 0 : Math.max(0, last + MIN_GAP_MS - now);
            last = now;
            handler.post(() -> { pageOpen = true; schedule(wait); });
        }

        @Override
        public void onActivityPaused(Activity a) {
            if (a.getClass().getSimpleName().equals(HOME_PAGE)) handler.post(() -> pageOpen = false);
        }

        @Override public void onActivityCreated(Activity a, Bundle b) { }
        @Override public void onActivityStarted(Activity a) { }
        @Override public void onActivityStopped(Activity a) { }
        @Override public void onActivitySaveInstanceState(Activity a, Bundle b) { }
        @Override public void onActivityDestroyed(Activity a) { }
    }
}
