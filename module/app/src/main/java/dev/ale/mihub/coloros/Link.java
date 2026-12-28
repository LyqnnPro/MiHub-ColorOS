package dev.ale.mihub.coloros;

import android.app.BroadcastOptions;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.Looper;

import java.util.Set;
import java.util.function.Consumer;

/** Passes snapshots between the hooked apps. Receivers accept only the named sender, checked by Android. */
final class Link {
    static final String PKG_MY_DEVICES = "com.heytap.mydevices";
    static final String PKG_BLUETOOTH = "com.android.bluetooth";
    /** Mi Fitness, and its China edition. Both are built from the same Xiaomi code. */
    static final String PKG_FITNESS = "com.xiaomi.wearable", PKG_FITNESS_CHINA = "com.mi.health";
    static final Set<String> FITNESS = Set.of(PKG_FITNESS, PKG_FITNESS_CHINA);
    /** Zepp Life, for Mi Band 1 to 6. It only opens on a tap. */
    static final String PKG_ZEPP_LIFE = "com.xiaomi.hm.health";
    static final String PKG_EARBUDS = "com.mi.earphone";
    static final String PKG_XIAOMI_HOME = "com.xiaomi.smarthome";

    private static final String ACTION_SNAPSHOT = "dev.ale.mihub.coloros.SNAPSHOT";
    private static final String ACTION_CHOICE = "dev.ale.mihub.coloros.CHOICE";
    private static final String ACTION_APPLE = "dev.ale.mihub.coloros.APPLE";
    private static final String ACTION_FINISH = "dev.ale.mihub.coloros.FINISH";
    private static final String ACTION_FACE = "dev.ale.mihub.coloros.FACE";
    private static final String ACTION_REQUEST = "dev.ale.mihub.coloros.REQUEST";

    private Link() { }

    static void send(Context context, String target, Snapshot s) {
        deliver(context, new Intent(ACTION_SNAPSHOT).setPackage(target)
                .putExtra("mac", s.mac()).putExtra("name", s.name())
                .putExtra("battery", s.battery()).putExtra("parts", s.parts())
                .putExtra("picture", s.picture()).putExtra("kind", s.kind().name()));
    }

    static void request(Context context, String target) { request(context, target, false); }

    /** @param guarded My Devices only: its cleanup can no longer unpair devices. */
    static void request(Context context, String target, boolean guarded) {
        deliver(context, new Intent(ACTION_REQUEST).setPackage(target).putExtra("guarded", guarded));
    }

    /** The watch with its current face, as Mi Fitness shows it. */
    static void face(Context context, String mac, String name, byte[] picture) {
        deliver(context, new Intent(ACTION_FACE).setPackage(PKG_MY_DEVICES).putExtra("mac", mac).putExtra("name", name).putExtra("picture", picture));
    }

    interface FaceNews { void accept(String mac, String name, byte[] picture); }

    static void onFace(Context context, Hooks hooks, FaceNews body) {
        listen(context, hooks, ACTION_FACE, FITNESS, new Handler(Looper.getMainLooper()), i -> {
            String mac = Snapshot.normalizeMac(i.getStringExtra("mac"));
            byte[] picture = i.getByteArrayExtra("picture");
            if (mac != null && picture != null && picture.length > 0 && picture.length <= WatchFace.MOST_BYTES) body.accept(mac, i.getStringExtra("name"), picture);
        });
    }

    /** The colour a pair of headphones announced. */
    static void finish(Context context, String mac, String name) {
        deliver(context, new Intent(ACTION_FINISH).setPackage(PKG_MY_DEVICES).putExtra("mac", mac).putExtra("name", name));
    }

    static void onFinish(Context context, Hooks hooks, java.util.function.BiConsumer<String, String> body) {
        listen(context, hooks, ACTION_FINISH, Set.of(PKG_BLUETOOTH), new Handler(Looper.getMainLooper()), i -> {
            String mac = Snapshot.normalizeMac(i.getStringExtra("mac")), name = i.getStringExtra("name");
            if (mac != null && name != null && name.matches("[a-z_]{1,20}")) body.accept(mac, name);
        });
    }

    /** The model number an Apple device reported, and how its data channel is doing. */
    static void apple(Context context, String mac, int number, int channel) {
        deliver(context, new Intent(ACTION_APPLE).setPackage(PKG_MY_DEVICES).putExtra("mac", mac).putExtra("number", number).putExtra("channel", channel));
    }

    /** The model the owner chose. 0: none. */
    static void choice(Context context, String mac, int number) {
        deliver(context, new Intent(ACTION_CHOICE).setPackage(PKG_BLUETOOTH).putExtra("mac", mac).putExtra("number", number));
    }

    static void onChoice(Context context, Hooks hooks, java.util.function.BiConsumer<String, Integer> body) {
        listen(context, hooks, ACTION_CHOICE, Set.of(PKG_MY_DEVICES), new Handler(Looper.getMainLooper()), i -> {
            String mac = Snapshot.normalizeMac(i.getStringExtra("mac"));
            int number = i.getIntExtra("number", 0);
            if (mac != null && number >= 0 && number <= 0xFFFF) body.accept(mac, number);
        });
    }

    interface AppleNews { void accept(String mac, int number, int channel); }

    static void onApple(Context context, Hooks hooks, AppleNews body) {
        listen(context, hooks, ACTION_APPLE, Set.of(PKG_BLUETOOTH), new Handler(Looper.getMainLooper()), i -> {
            String mac = Snapshot.normalizeMac(i.getStringExtra("mac"));
            int number = i.getIntExtra("number", 0);
            if (mac != null && number >= 0 && number <= 0xFFFF) body.accept(mac, number, i.getIntExtra("channel", 0));
        });
    }

    private static void deliver(Context context, Intent intent) {
        intent.addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
        context.sendBroadcast(intent, null,
                BroadcastOptions.makeBasic().setShareIdentityEnabled(true).toBundle());
    }

    static void onSnapshot(Context context, Hooks hooks, Set<String> senders, Consumer<Snapshot> consumer) {
        listen(context, hooks, ACTION_SNAPSHOT, senders, new Handler(Looper.getMainLooper()), intent -> {
            Snapshot s = new Snapshot(intent.getStringExtra("mac"), intent.getStringExtra("name"),
                    intent.getIntExtra("battery", Snapshot.UNKNOWN), intent.getStringExtra("parts"),
                    intent.getStringExtra("picture"),
                    "BUDS".equals(intent.getStringExtra("kind")) ? Snapshot.Kind.BUDS : Snapshot.Kind.WEARABLE);
            if (s.isValid()) consumer.accept(s);
        });
    }

    static void onRequest(Context context, Hooks hooks, Set<String> senders, Consumer<Boolean> reply) {
        listen(context, hooks, ACTION_REQUEST, senders, new Handler(Looper.getMainLooper()), intent -> reply.accept(intent.getBooleanExtra("guarded", false)));
    }

    static void listen(Context context, Hooks hooks, String action, Set<String> senders, Handler handler,
                       Consumer<Intent> body) {
        context.registerReceiver(new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent intent) {
                try {
                    String sender = getSentFromPackage();
                    if (sender == null || !senders.contains(sender)) {
                        hooks.infoOnce("ignored message from " + sender);
                        return;
                    }
                    body.accept(intent);
                } catch (Throwable t) {
                    hooks.failOnce("receive " + action, t);
                }
            }
        }, new IntentFilter(action), null, handler, Context.RECEIVER_EXPORTED);
    }
}
