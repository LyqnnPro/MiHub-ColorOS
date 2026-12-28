package dev.ale.mihub.coloros;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Who made an accessory, and which apps of the maker matter for it. Recognised by service, else by name. */
public enum Brand {
    XIAOMI("Xiaomi", "(xiaomi|redmi|poco|mijia|mi|miband|mitu)([ _\\-].*|$)", List.of(Link.PKG_FITNESS, Link.PKG_FITNESS_CHINA, Link.PKG_ZEPP_LIFE), List.of(Link.PKG_EARBUDS)),
    SAMSUNG("Samsung", "(samsung|galaxy|gear)" + Words.END, List.of("com.samsung.android.app.watchmanager"), List.of("com.samsung.android.app.watchmanager")),
    HUAWEI("Huawei", "(huawei|华为|freebuds|freeclip|freelace|freearc)" + Words.END, List.of("com.huawei.health"),
            List.of("com.huawei.smarthome", "com.huaweioverseas.smarthome", "com.huawei.smartaudio", "io.github.artifical0.huaweipods.coloros")),
    HONOR("Honor", "(honor|荣耀)" + Words.END, List.of("com.hihonor.health"), List.of("com.hihonor.smarthome", "com.huawei.smarthome", "com.huaweioverseas.smarthome")),
    AMAZFIT("Amazfit", "(amazfit|zepp)" + Words.END, List.of("com.huami.watch.hmwatchmanager"), List.of()),
    GARMIN("Garmin", "(garmin|forerunner|f[eē]nix|venu|v[ií]vo(active|smart|move|fit)|instinct|epix|lily|enduro|marq)" + Words.END, List.of("com.garmin.android.apps.connectmobile"), List.of()),
    GOOGLE("Google", "(google )?pixel (watch|buds)" + Words.END, List.of("com.google.android.apps.wear.companion"), List.of("com.google.android.apps.wearables.maestro.companion")),
    FITBIT("Fitbit", "(fitbit(?![\\p{L}\\p{N}_]).*|(charge|versa|sense|inspire|luxe) ?\\d*)", List.of("com.fitbit.FitbitMobile"), List.of()),
    /** ColorOS serves its own family completely. MiHub never touches these. */
    OPPO("OPPO", "(oppo|oneplus|one plus|realme|enco|oplus|一加|真我)" + Words.END, List.of(), List.of());

    /** Controls earbuds of many makers. Earbuds accept one app at a time, so we leave the line to it. */
    public static final String PAIRFREE = "io.github.omegadestroyer.pairfree";
    static final String UUID_SAMSUNG = "2e73a4ad-332d-41fc-90e2-16bef06523f2", UUID_SAMSUNG_2019 = "00001102-0000-1000-8000-00805f9b34fd",
            UUID_SERIAL = "00001101-0000-1000-8000-00805f9b34fb";

    public final String label;
    private final Pattern names;
    /** Apps for watches and bands, best first. */
    public final List<String> wearApps;
    /** Apps that need the data line of the earbuds for themselves. */
    final List<String> earApps;

    /** An enum cannot use its own constants this early. */
    private static final class Words {
        /** The word ends here, in every script. Android knows neither Java's option for that nor the same meaning of a word border. */
        static final String END = "(?![\\p{L}\\p{N}_]).*";
    }

    Brand(String label, String names, List<String> wearApps, List<String> earApps) {
        this.label = label;
        this.names = Pattern.compile(names);
        this.wearApps = wearApps;
        this.earApps = earApps;
    }

    /** Null: unknown maker. */
    public static Brand of(String name, Set<String> uuids) {
        if (uuids.contains(Kind.UUID_BUDS)) return XIAOMI;
        for (String u : uuids) if (u.startsWith(Kind.UUID_WEARABLE_PREFIX)) return XIAOMI;
        if (uuids.contains(UUID_SAMSUNG) || uuids.contains(UUID_SAMSUNG_2019)) return SAMSUNG;
        String n = name == null ? "" : name.trim().toLowerCase(Locale.ROOT);
        for (Brand b : values()) if (b.names.matcher(n).matches()) return b;
        return null;
    }
}
