package dev.ale.mihub.coloros;

import java.util.Locale;

/** What is known about one accessory. battery is -1 when unknown and is then never shown. parts: "left,right,case" of earbuds, or empty. */
record Snapshot(String mac, String name, int battery, String parts, String picture, Kind kind) {

    enum Kind { WEARABLE, BUDS }

    static final int UNKNOWN = -1;

    Snapshot {
        mac = normalizeMac(mac);
        name = name == null ? "" : name;
        battery = battery >= 0 && battery <= 100 ? battery : UNKNOWN;
        parts = parts != null && parts.matches("(-1|\\d{1,3})(,(-1|\\d{1,3})){2}") ? parts : "";
        picture = picture != null && picture.startsWith("https://") ? picture : null;
    }

    boolean isValid() { return mac != null; }

    boolean hasBattery() { return battery != UNKNOWN; }

    Snapshot withMac(String other) { return new Snapshot(other, name, battery, parts, picture, kind); }

    static String normalizeMac(String mac) {
        if (mac == null) return null;
        String m = mac.trim().toUpperCase(Locale.ROOT);
        return m.matches("([0-9A-F]{2}:){5}[0-9A-F]{2}") ? m : null;
    }

    /** For logs: only the last two bytes. */
    static String mask(String mac) {
        return mac == null || mac.length() < 5 ? "?" : "**:" + mac.substring(mac.length() - 5);
    }
}
