package dev.ale.mihub.coloros;

/**
 * One panel icon, saved as text: "name", "lit|dim", or "custom|slot|glyph|rrggbb" for a recoloured one.
 * SystemUI loads the drawing itself by number, so every name must exist in My Devices, or in Android with "android:".
 * SystemUI must never be hooked: it crashes at start and ColorOS then reboots the phone.
 */
public record IconSpec(String lit, String dim, String glyph, int color) {
    /** Android's wireless symbol: black for a lit button, white for a dim one. Used for routers; ColorOS has none. */
    public static final String WIRELESS = "android:ic_hotspot_transient_animation_drawable|android:stat_sys_tether_wifi";
    private static final String NAME = "(android:)?[A-Za-z0-9_]{1,80}";

    /** Null when the text is empty or broken. Then the default is used. */
    public static IconSpec parse(String text) {
        if (text == null || text.isEmpty()) return null;
        String[] p = text.split("\\|", -1);
        for (String s : p) if (!s.matches(NAME)) return null;
        if (p.length == 1) return new IconSpec(p[0], p[0], null, 0);
        if (p.length == 2) return new IconSpec(p[0], p[1], null, 0);
        if (p.length != 4 || !p[0].equals("custom") || !p[3].matches("[0-9a-fA-F]{6}")) return null;
        return new IconSpec(p[1], p[1], p[2], 0xFF000000 | Integer.parseInt(p[3], 16));
    }

    public static IconSpec custom(String slot, String glyph, int color) { return new IconSpec(slot, slot, glyph, color | 0xFF000000); }

    public boolean isCustom() { return glyph != null; }

    @Override
    public String toString() {
        if (isCustom()) return "custom|" + lit + "|" + glyph + "|" + String.format(java.util.Locale.ROOT, "%06x", color & 0xFFFFFF);
        return lit.equals(dim) ? lit : lit + "|" + dim;
    }
}
