package dev.ale.mihub.coloros.ui;

import android.content.Context;
import android.os.Bundle;

import dev.ale.mihub.coloros.Brand;
import dev.ale.mihub.coloros.Hub;
import dev.ale.mihub.coloros.IconSpec;
import dev.ale.mihub.coloros.Kind;
import dev.ale.mihub.coloros.R;

/** One device as My Devices reported it. */
record Device(String id, String name, Kind kind, String source, boolean shown, boolean canHide, boolean connected,
              int battery, String room, String model, String pick, boolean hasPicture, boolean unsure, boolean dressed, String finish, int apple, boolean appleChosen, int channel, Brand brand, String parts) {

    static Device of(Bundle b) {
        return new Device(b.getString(Hub.ID, ""), b.getString(Hub.NAME, ""), Kind.parse(b.getString(Hub.KIND)),
                b.getString(Hub.SOURCE, Hub.FROM_COLOROS), b.getBoolean(Hub.SHOWN), b.getBoolean(Hub.CAN_HIDE),
                b.getBoolean(Hub.CONNECTED), b.getInt(Hub.BATTERY, -1), b.getString(Hub.ROOM, ""), b.getString(Hub.MODEL, ""),
                b.getString(Hub.PICK), b.getBoolean(Hub.HAS_PICTURE), b.getBoolean(Hub.UNSURE), b.getBoolean(Hub.DRESSED), b.getString(Hub.FINISH), b.getInt(Hub.APPLE), b.getBoolean(Hub.APPLE_CHOSEN), b.getInt(Hub.CHANNEL), brand(b.getString(Hub.BRAND)), b.getString(Hub.PARTS, "")).typed();
    }

    Device withShown(boolean v) {
        return new Device(id, name, kind, source, v, canHide, connected, battery, room, model, pick, hasPicture, unsure, dressed, finish, apple, appleChosen, channel, brand, parts);
    }

    Device withPick(String v) {
        return new Device(id, name, kind, source, shown, canHide, connected, battery, room, model, v, hasPicture, unsure, dressed, finish, apple, appleChosen, channel, brand, parts);
    }

    /** Apple's number says exactly what it is, a Bluetooth class does not. */
    private Device typed() {
        AppleModel m = AppleModel.of(apple);
        return m == null || m.kind() == kind ? this
                : new Device(id, name, m.kind(), source, shown, canHide, connected, battery, room, model, pick, hasPicture, unsure, dressed, finish, apple, appleChosen, channel, brand, parts);
    }

    private static Brand brand(String name) {
        for (Brand b : Brand.values()) if (b.name().equals(name)) return b;
        return null;
    }

    /** Left, right and case in percent, -1 when unknown. Null: this device does not say it part by part. */
    int[] parts(int count) {
        String[] p = parts.split(",");
        return p.length != count ? null : java.util.Arrays.stream(p).mapToInt(Integer::parseInt).toArray();
    }

    /** Audio of another maker, whose settings only an app of its own can change. */
    boolean otherAudio() { return kind.isAudio() && apple == 0 && brand != Brand.XIAOMI && brand != Brand.OPPO && !fromHome() && !fromWifi() && !airPodsByName(); }

    private boolean airPodsByName() { return !airPods().isEmpty() || name.toLowerCase(java.util.Locale.ROOT).contains("beats"); }

    boolean fromHome() { return Hub.FROM_HOME.equals(source); }

    /** A router only Mi WiFi knows. */
    boolean fromWifi() { return Hub.FROM_WIFI.equals(source); }

    boolean fromColorOs() { return Hub.FROM_COLOROS.equals(source); }

    /** The owner's icon, else our default. Null: ColorOS chooses. */
    IconSpec icon() {
        IconSpec p = IconSpec.parse(pick);
        return p != null ? p : fromColorOs() ? null : IconSpec.parse(kind.icon);
    }

    String status(Context c) {
        StringBuilder s = new StringBuilder(c.getString(unsure ? R.string.no_live : connected ? R.string.connected : R.string.not_connected));
        if (connected && battery >= 0) s.append("  ·  ").append(c.getString(R.string.percent, battery));
        if (!room.isEmpty()) s.append("  ·  ").append(room);
        return s.toString();
    }

    private String airPods() {
        AppleModel m = AppleModel.of(apple);
        String n = (m != null ? m.name() : name).toLowerCase(java.util.Locale.ROOT);
        return !n.contains("airpods") ? "" : n.contains("max") ? "max" : n.contains("pro") ? "pro" : "pods";
    }

    /** The picture ColorOS itself has for this type, in the My Devices app of this phone. Null: none. */
    String systemPicture() {
        return switch (airPods()) {
            // ColorOS has the true shape only in 270 pixels, which looks blurry. This one is sharp.
            case "max" -> "airpods_max";
            case "pro" -> "airpods_pro";
            case "pods" -> "airpods_num";
            default -> switch (kind) {
                case WATCH -> "default_watch";
                case BAND -> "default_wristband";
                case BUDS -> "bt_tws_homepage";
                case HEADPHONES -> name.toLowerCase(java.util.Locale.ROOT).contains("neckband") ? "bt_neck_homepage" : "bt_headset_homepage_gradient";
                case SPEAKER, HOME_SPEAKER -> "bt_a2dp_homepage";
                case KEYBOARD -> "default_keyboard";
                case CAMERA -> "default_camera";
                case LIGHT -> "default_lamp";
                case TV -> "default_tv";
                case AIR_CONDITIONER -> "default_aircondition";
                case FAN -> "default_smart_electric_fan";
                case WASHER -> "default_smart_wash_machine";
                case WATER_HEATER -> "default_smart_water_heater";
                default -> null;
            };
        };
    }

    /** The turning AirPods of ColorOS. Null: it has no animation for this device. */
    String systemVideo(boolean night) {
        String a = airPods();
        return a.isEmpty() || a.equals("max") ? null : "airpods_animation_video_" + (a.equals("pro") ? "pro_" : "") + (night ? "night" : "light");
    }

    static int typeName(Kind k) {
        return switch (k) {
            case WATCH -> R.string.kind_watch;
            case BAND -> R.string.kind_band;
            case BUDS -> R.string.kind_buds;
            case HEADPHONES -> R.string.kind_headphones;
            case SPEAKER, HOME_SPEAKER -> R.string.kind_speaker;
            case GAMEPAD -> R.string.kind_gamepad;
            case KEYBOARD -> R.string.kind_keyboard;
            case MOUSE -> R.string.kind_mouse;
            case SCALE -> R.string.kind_scale;
            case BLUETOOTH -> R.string.kind_bluetooth;
            case CAMERA -> R.string.kind_camera;
            case ROUTER -> R.string.kind_router;
            case LIGHT -> R.string.kind_light;
            case PLUG -> R.string.kind_plug;
            case TV -> R.string.kind_tv;
            case AIR_CONDITIONER -> R.string.kind_aircon;
            case FAN -> R.string.kind_fan;
            case PURIFIER -> R.string.kind_purifier;
            case HUMIDIFIER -> R.string.kind_humidifier;
            case VACUUM -> R.string.kind_vacuum;
            case WASHER -> R.string.kind_washer;
            case FRIDGE -> R.string.kind_fridge;
            case WATER_HEATER -> R.string.kind_waterheater;
            case HEATER -> R.string.kind_heater;
            case KITCHEN -> R.string.kind_kitchen;
            case CURTAIN -> R.string.kind_curtain;
            case LOCK -> R.string.kind_lock;
            case SENSOR -> R.string.kind_sensor;
            case GATEWAY -> R.string.kind_gateway;
            case HOME_OTHER -> R.string.kind_home;
        };
    }
}
