package dev.ale.mihub.coloros;

import android.os.Binder;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;

import java.util.function.IntPredicate;

/** The line between our app and the code running inside My Devices, Bluetooth and the Xiaomi apps. */
public final class Hub {
    public static final String OWN_PACKAGE = "dev.ale.mihub.coloros";
    public static final String ACTION_HELLO = OWN_PACKAGE + ".HELLO";

    // Questions our app asks inside My Devices.
    public static final String DEVICES = "devices", SHOW = "show", ICON = "icon", PICTURE = "picture", VIDEO = "video", DRESS = "dress", APPLE_MODEL = "apple_model", OPEN = "open", RETRY = "retry";
    // Report of one hooked process.
    public static final String PACKAGE = "package", PROCESS = "process", VERSION = "version", RESTING = "resting",
            GROUPS = "groups", ERRORS = "errors", SERVICE = "service", CALLBACK = "callback";
    // Fields of one device.
    public static final String ID = "id", NAME = "name", KIND = "kind", SOURCE = "source", SHOWN = "shown", CAN_HIDE = "canHide",
            CONNECTED = "connected", BATTERY = "battery", ROOM = "room", PICK = "pick", HAS_PICTURE = "hasPicture",
            VALUE = "value", FILE = "file", INTENT = "intent", LIST = "list", OK = "ok", MODEL = "model", UNSURE = "unsure", DRESSED = "dressed", FACE = "face", FINISH = "finish", APPLE = "apple", APPLE_CHOSEN = "apple_chosen", CHANNEL = "channel", PARTS = "parts", BRAND = "brand";
    static final int CHANNEL_UNKNOWN = 0;
    public static final int CHANNEL_OPEN = 1, CHANNEL_REFUSED = 2;
    public static final String FROM_BLUETOOTH = "bluetooth", FROM_HOME = "home", FROM_WIFI = "wifi", FROM_COLOROS = "coloros";

    private static final int CODE = IBinder.FIRST_CALL_TRANSACTION;

    private Hub() { }

    public interface Handler { Bundle handle(String method, Bundle args) throws Exception; }

    /** Answers only callers the check accepts. Errors go back as an empty answer, never as a crash. */
    public static IBinder serve(IntPredicate callerAllowed, Handler handler, java.util.function.Consumer<Throwable> onError) {
        return new Binder() {
            @Override
            protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
                if (code != CODE) return super.onTransact(code, data, reply, flags);
                Bundle out = null;
                try {
                    if (callerAllowed.test(Binder.getCallingUid())) {
                        String method = data.readString();
                        Bundle args = data.readBundle(Hub.class.getClassLoader());
                        long identity = Binder.clearCallingIdentity();
                        try {
                            out = handler.handle(method, args == null ? new Bundle() : args);
                        } finally {
                            Binder.restoreCallingIdentity(identity);
                        }
                    }
                } catch (Throwable t) {
                    onError.accept(t);
                }
                if (reply != null) reply.writeBundle(out);
                return true;
            }
        };
    }

    /** Null when the other side refused, failed or is gone. */
    public static Bundle call(IBinder target, String method, Bundle args) {
        if (target == null) return null;
        Parcel data = Parcel.obtain(), reply = Parcel.obtain();
        try {
            data.writeString(method);
            data.writeBundle(args);
            return target.transact(CODE, data, reply, 0) ? reply.readBundle(Hub.class.getClassLoader()) : null;
        } catch (RemoteException | RuntimeException e) {
            return null;
        } finally {
            data.recycle();
            reply.recycle();
        }
    }
}
