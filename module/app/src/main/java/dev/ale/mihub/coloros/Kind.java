package dev.ale.mihub.coloros;

import java.util.Locale;
import java.util.Set;

import dev.ale.mihub.coloros.buds.OverEar;

/** What a device is. Decides its default panel icon, its picture in the app and whether it is shown at once. */
public enum Kind {
    // Bluetooth. An empty icon means ColorOS picks one itself, which it does well for audio.
    WATCH("icon_watch", true), BAND("icon_wristband", true), BUDS("", true), HEADPHONES("", true), SPEAKER("", true),
    GAMEPAD("icon_separate_default", true), KEYBOARD("icon_keyboard", true), MOUSE("icon_separate_default", true),
    SCALE("icon_separate_default", true), BLUETOOTH("icon_separate_default", true),
    // Xiaomi Home. Only cameras and routers appear by themselves, so a full smart home does not flood My Devices.
    CAMERA("icon_camera", true), ROUTER(IconSpec.WIRELESS, true), LIGHT("icon_lamp", false), PLUG(Kind.HOUSE, false),
    TV("icon_tv", false), HOME_SPEAKER("icon_bt_a2dp_homecard", false),
    AIR_CONDITIONER("icon_cabinet_air_conditioner", false), FAN("icon_smart_electric_fan", false),
    PURIFIER(Kind.HOUSE, false), HUMIDIFIER(Kind.HOUSE, false), VACUUM(Kind.HOUSE, false),
    WASHER("icon_smart_wash_machine", false), FRIDGE(Kind.HOUSE, false),
    WATER_HEATER("icon_smart_water_heater", false), HEATER(Kind.HOUSE, false), KITCHEN(Kind.HOUSE, false),
    CURTAIN(Kind.HOUSE, false), LOCK(Kind.HOUSE, false), SENSOR(Kind.HOUSE, false), GATEWAY(Kind.HOUSE, false),
    HOME_OTHER(Kind.HOUSE, false);

    private static final String HOUSE = "device_smarthome_icon";
    static final String UUID_BUDS = "0000fd2d-0000-1000-8000-00805f9b34fb";
    static final String UUID_WEARABLE_PREFIX = "cc353442-be58-";

    private static final int MAJOR_MASK = 0x1F00, AUDIO_VIDEO = 0x0400, PERIPHERAL = 0x0500, WEARABLE = 0x0700;

    /** Panel icon as an {@link IconSpec} text. Empty: keep what ColorOS chose. */
    public final String icon;
    public final boolean shownByDefault;

    Kind(String icon, boolean shownByDefault) {
        this.icon = icon;
        this.shownByDefault = shownByDefault;
    }

    public boolean isWearable() { return this == WATCH || this == BAND; }

    /** The ColorOS headphone page suits these. For anything else it would be wrong. */
    public boolean isAudio() { return this == BUDS || this == HEADPHONES || this == SPEAKER; }

    public boolean isHome() { return ordinal() >= CAMERA.ordinal(); }

    public static Kind parse(String name) {
        for (Kind k : values()) if (k.name().equals(name)) return k;
        return BLUETOOTH;
    }

    /** Xiaomi bands often report no device class at all, so the name is checked before the class. */
    static Kind ofBluetooth(int deviceClass, String name, Set<String> uuids) {
        String n = name == null ? "" : name.toLowerCase(Locale.ROOT);
        int major = deviceClass & MAJOR_MASK;
        if (word(n, "band") && !n.contains("neckband") && major != AUDIO_VIDEO) return BAND;
        if (word(n, "watch") && major != AUDIO_VIDEO) return WATCH;
        // Named after the model only. Several of them report no device class.
        if (n.matches("(samsung )?(galaxy fit|gear fit).*") && major != AUDIO_VIDEO) return BAND;
        if (major != AUDIO_VIDEO && major != PERIPHERAL) {
            Brand b = Brand.of(name, uuids);
            if (b == Brand.FITBIT || b == Brand.AMAZFIT && !n.contains("scale")) return n.contains("versa") || n.contains("sense") || b == Brand.AMAZFIT ? WATCH : BAND;
            if (b == Brand.GARMIN) return n.contains("vivosmart") || n.contains("vívosmart") || n.contains("vivofit") || n.contains("vívofit") ? BAND : WATCH;
        }
        if (major == AUDIO_VIDEO && (deviceClass & 0x1FFC) != 0x0414 && OverEar.is(n)) return HEADPHONES;
        if (uuids.contains(UUID_BUDS) || n.contains("buds") || n.contains("airdots") || n.contains("freeclip") || n.contains("true wireless")) return BUDS;
        for (String u : uuids) if (u.startsWith(UUID_WEARABLE_PREFIX)) return WATCH;
        if (n.contains("airpods max") || n.contains("headphone")) return HEADPHONES;
        if (n.contains("controller") || n.contains("gamepad")) return GAMEPAD;
        if (n.contains("speaker") || n.contains("soundbar")) return SPEAKER;
        if (n.contains("scale")) return SCALE;
        if (major == WEARABLE) return WATCH;
        if (major == AUDIO_VIDEO) {
            return switch (deviceClass & 0x1FFC) {
                case 0x0414, 0x041C, 0x0428 -> SPEAKER;
                case 0x0418 -> n.contains("ear") ? BUDS : HEADPHONES;
                default -> n.contains("headphone") || n.contains("neckband") ? HEADPHONES : BUDS;
            };
        }
        if (major == PERIPHERAL) {
            if ((deviceClass & 0x40) != 0) return KEYBOARD;
            if ((deviceClass & 0x80) != 0) return MOUSE;
            return GAMEPAD;
        }
        return BLUETOOTH;
    }

    private static boolean word(String text, String word) { return text.matches(".*\\b" + word + "\\b.*"); }

    /** Xiaomi models read maker.category.version, for example chuangmi.camera.021a04. Null: not a model name. */
    static Kind ofModel(String model) {
        if (model == null) return null;
        String[] parts = model.toLowerCase(Locale.ROOT).split("\\.");
        if (parts.length < 3) return null;
        return switch (parts[1]) {
            // Worn on Bluetooth and already covered there, or not a device at all.
            case "watch", "band", "wristband", "bracelet", "phone", "phone_ir", "virtual", "group" -> null;
            case "camera", "cateye", "doorbell", "ipc" -> CAMERA;
            case "router", "repeater", "wifi" -> ROUTER;
            case "light", "bulb", "lamp", "ceiling", "ceil", "strip", "bslamp", "desklamp", "nightlight", "mono", "color", "ct" -> LIGHT;
            case "plug", "switch", "outlet", "powerstrip", "relay", "ctrl_ln", "ctrl_neutral", "remote" -> PLUG;
            case "tv", "projector", "tvbox", "display" -> TV;
            case "wifispeaker", "speaker", "soundbar" -> HOME_SPEAKER;
            case "aircondition", "airc", "acpartner", "airrtc", "aircon", "ac" -> AIR_CONDITIONER;
            case "fan", "ventilationfan" -> FAN;
            case "airpurifier", "airp", "airfresh", "airmonitor" -> PURIFIER;
            case "humidifier", "derh", "diffuser", "dehumidifier" -> HUMIDIFIER;
            case "vacuum", "mop", "sweeper" -> VACUUM;
            case "washer", "dryer", "dishwasher", "washingmachine", "airer", "dry" -> WASHER;
            case "fridge", "refrigerator", "freezer" -> FRIDGE;
            case "waterheater", "wh" -> WATER_HEATER;
            case "heater", "bhf_light", "bhf", "blanket" -> HEATER;
            case "cooker", "ihcooker", "kettle", "hood", "oven", "microwave", "waterpuri", "waterpurifier", "fryer",
                 "health_pot", "coffee", "blender", "juicer", "steriliser", "gasstove", "stove", "pre_cooker" -> KITCHEN;
            case "curtain", "blinds", "roller" -> CURTAIN;
            case "lock", "safe", "safe-box" -> LOCK;
            case "gateway", "hub", "controller", "bridge" -> GATEWAY;
            default -> parts[1].startsWith("sensor") || parts[1].contains("sensor") || parts[1].equals("magnet")
                    || parts[1].equals("motion") || parts[1].equals("smoke") || parts[1].equals("natgas") ? SENSOR : HOME_OTHER;
        };
    }
}
