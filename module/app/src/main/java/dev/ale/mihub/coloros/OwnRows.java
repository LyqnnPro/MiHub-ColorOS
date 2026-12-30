package dev.ale.mihub.coloros;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collection;
import java.util.Map;
import java.util.TreeMap;

/**
 * Keeps the entries this module adds, away from the My Devices database.
 *
 * Why: stock My Devices calls BluetoothDevice.removeBond() on every generic entry in its list that it
 * no longer accepts. An entry left in the stock database would therefore be unpaired after the
 * module is switched off. Entries kept here vanish with the module, so the pairing is never touched.
 */
final class OwnRows {
    /** Where the text values live. Production uses SharedPreferences. */
    interface Store {
        Map<String, String> load();
        void put(String key, String value);
        void remove(Collection<String> keys);
    }

    static final String FILE = "mihub_coloros";
    /** My Devices stops with an error on a card whose picture is missing. An empty text is fine. */
    static final String NO_PICTURE = "";
    static final String HOME = "home:";
    static final String ROW = "row:";
    static final String OWN = "own:";
    static final String PICTURE = "pic:";
    /** The {@link Kind} of a Bluetooth device. */
    static final String ICON = "icon:";
    /** The owner's own choices, for any card in My Devices: its panel icon, and whether it is shown. */
    static final String PICK = "pick:";
    static final String SHOW = "show:";
    private static final String FINISH = "finish:";
    static final String APPLE = "apple:", APPLE_PICK = "applepick:";
    /** How the data channel of headphones is doing. Known only while they are connected, so it is not saved. */
    final Map<String, Integer> channels = new java.util.concurrent.ConcurrentHashMap<>();
    /** Left, right and case of earbuds. Old numbers would mislead, so they are not saved either. */
    final Map<String, String> parts = new java.util.concurrent.ConcurrentHashMap<>();
    /** The last device list of Xiaomi Home, for the time until it answers again. */
    private static final String HOMES = "homes";

    private final Store store;
    private final Map<String, String> values = new TreeMap<>();

    OwnRows(Store store) {
        this.store = store;
        values.putAll(store.load());
        // A damaged row could break the whole list, so it is dropped. The next scan writes it again.
        java.util.List<String> broken = values.entrySet().stream()
                .filter(e -> e.getKey().startsWith(ROW) && !isJson(e.getValue())).map(Map.Entry::getKey).toList();
        broken.forEach(values::remove);
        if (!broken.isEmpty()) store.remove(broken);
        values.replaceAll((k, v) -> k.startsWith(ROW) && values.containsKey(HOME + k.substring(ROW.length())) ? withPicture(v) : v);
    }

    /** Up to version 1.0.0-beta17 a device without a picture was saved without this field. */
    private static String withPicture(String row) {
        try {
            org.json.JSONObject o = new org.json.JSONObject(row);
            return o.has("icon") && !o.isNull("icon") ? row : o.put("icon", NO_PICTURE).put("rawIcon", NO_PICTURE).toString();
        } catch (org.json.JSONException e) {
            return row;
        }
    }

    /** My Devices uses the MD5 of the upper-case address as its entry id. */
    static String idOf(String mac) {
        try {
            byte[] digest = MessageDigest.getInstance("MD5").digest(mac.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(32);
            for (byte b : digest) sb.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    synchronized void claim(String mac) { set(OWN + idOf(mac), "1"); }

    /** A Xiaomi Home device. Remembers what is needed to open its page later. */
    synchronized void claimHome(String id, String did, String model) {
        set(OWN + id, "1");
        set(HOME + id, did + "\n" + model);
    }

    synchronized java.util.List<String> homeIds() {
        return values.keySet().stream().filter(k -> k.startsWith(HOME)).map(k -> k.substring(HOME.length())).toList();
    }

    private static boolean isJson(String s) { return s != null && s.startsWith("{") && s.endsWith("}"); }

    synchronized void setKind(String mac, Kind kind) { if (isOwnMac(mac)) set(ICON + idOf(mac), kind.name()); }

    /** The owner's choice, else the default for our own devices. Null keeps the icon ColorOS chose. */
    synchronized IconSpec icon(String id) {
        IconSpec picked = IconSpec.parse(values.get(PICK + id));
        return picked != null ? picked : IconSpec.parse(defaultIcon(id));
    }

    synchronized String defaultIcon(String id) {
        Kind kind = kind(id);
        return kind == null ? "" : kind.icon;
    }

    /** Null when unknown, or when the card is not ours. */
    synchronized Kind kind(String id) {
        if (!isOwnId(id)) return null;
        String[] home = parseHome(values.get(HOME + id));
        return home != null ? Kind.ofModel(home[1]) : values.containsKey(ICON + id) ? Kind.parse(values.get(ICON + id)) : null;
    }

    synchronized void setFinish(String mac, String name) { set(FINISH + idOf(mac), name); }

    synchronized void setApple(String mac, int number, int channel) {
        if (number > 0) set(APPLE + idOf(mac), String.valueOf(number));
        channels.put(idOf(mac), channel);
    }

    /** The model number the owner chose, else the reported one. 0: not from Apple, or not known. */
    synchronized int apple(String id) {
        int chosen = applePick(id);
        return chosen > 0 ? chosen : number(values.get(APPLE + id));
    }

    synchronized int applePick(String id) { return number(values.get(APPLE_PICK + id)); }

    /** 0 goes back to what the device reports. */
    synchronized void setApplePick(String id, int number) {
        if (number > 0) set(APPLE_PICK + id, String.valueOf(number));
        else if (values.remove(APPLE_PICK + id) != null) store.remove(java.util.List.of(APPLE_PICK + id));
    }

    static int number(String v) { return v != null && v.matches("\\d{1,5}") ? Integer.parseInt(v) : 0; }

    synchronized String finish(String id) { return values.get(FINISH + id); }

    synchronized String pick(String id) { return values.get(PICK + id); }

    /** Null goes back to the default. False when the text is not a valid icon. */
    synchronized boolean setPick(String id, String spec) {
        if (id == null) return false;
        if (spec == null || spec.isEmpty()) {
            if (values.remove(PICK + id) != null) store.remove(java.util.List.of(PICK + id));
            return true;
        }
        if (IconSpec.parse(spec) == null) return false;
        set(PICK + id, spec);
        return true;
    }

    synchronized void setShown(String id, boolean shown) { set(SHOW + id, shown ? "1" : "0"); }

    synchronized boolean shown(String id, boolean byDefault) {
        String v = values.get(SHOW + id);
        return v == null ? byDefault : v.equals("1");
    }

    /** Hidden by the owner. The device stays ours, so the protection against unpairing stays too. */
    synchronized boolean hidden(String id) { return "0".equals(values.get(SHOW + id)); }

    synchronized void setHomes(String json) { set(HOMES, json); }

    synchronized String homes() { return values.get(HOMES); }

    synchronized boolean isHome(String id) { return homeTarget(id) != null; }

    synchronized String[] homeTarget(String id) { return parseHome(values.get(HOME + id)); }

    /** Device number and model, or null. */
    static String[] parseHome(String value) {
        String[] parts = value == null ? new String[0] : value.split("\n", 2);
        return parts.length == 2 && !parts[0].isEmpty() ? parts : null;
    }

    synchronized boolean isOwnId(String id) { return id != null && values.containsKey(OWN + id); }

    boolean isOwnMac(String mac) { return mac != null && !mac.isEmpty() && isOwnId(idOf(mac)); }

    /** Saves a row. False when nothing changed or the text is not the plain JSON we expect. */
    synchronized boolean put(String id, String json) {
        if (!isOwnId(id) || !isJson(json)) return false;
        return set(ROW + id, json);
    }

    synchronized String get(String id) { return hidden(id) ? null : values.get(ROW + id); }

    /** Also true for a hidden row that still has to be taken out. */
    synchronized boolean has(String id) { return values.containsKey(ROW + id); }

    synchronized Map<String, String> all() {
        Map<String, String> out = new TreeMap<>();
        values.forEach((k, v) -> {
            if (k.startsWith(ROW) && !hidden(k.substring(ROW.length()))) out.put(k.substring(ROW.length()), v);
        });
        return out;
    }

    synchronized int delete(String id) {
        if (values.remove(ROW + id) == null) return 0;
        store.remove(java.util.List.of(ROW + id));
        return 1;
    }

    synchronized int clear() {
        java.util.List<String> keys = values.keySet().stream().filter(k -> k.startsWith(ROW)).toList();
        keys.forEach(values::remove);
        if (!keys.isEmpty()) store.remove(keys);
        return keys.size();
    }

    synchronized boolean setPicture(String mac, String url) { return url != null && set(PICTURE + mac, url); }

    synchronized String picture(String mac) { return mac == null ? null : values.get(PICTURE + mac); }

    private boolean set(String key, String value) {
        if (value.equals(values.put(key, value))) return false;
        store.put(key, value);
        return true;
    }
}
