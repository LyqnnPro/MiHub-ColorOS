package dev.ale.mihub.coloros;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * The model numbers of paired Apple devices. Every device reports maker and model while pairing, and Android files both in its
 * Bluetooth settings. A name can be changed by the owner, this number cannot. Only the three lines about maker and model are used.
 */
final class AppleNumbers {
    private static final Path FILE = Path.of("/data/misc/bluedroid/bt_config.conf");
    /** Apple in the list of Bluetooth makers (source 1) and in the one of USB makers (source 2). */
    private static final int BLUETOOTH_MAKER = 0x004C, USB_MAKER = 0x05AC;

    private volatile Map<String, Integer> known = Map.of();
    private final Map<String, Integer> chosen = new java.util.concurrent.ConcurrentHashMap<>();

    void refresh() throws IOException {
        try (Reader r = Files.newBufferedReader(FILE)) {
            known = read(r);
        }
    }

    Map<String, Integer> all() { return known; }

    int reported(String mac) { return known.getOrDefault(mac.toUpperCase(Locale.ROOT), 0); }

    /** The owner knows best. 0 takes the choice back. */
    void choose(String mac, int number) {
        if (number > 0) chosen.put(mac.toUpperCase(Locale.ROOT), number);
        else chosen.remove(mac.toUpperCase(Locale.ROOT));
    }

    boolean isChosen(String mac) { return chosen.containsKey(mac.toUpperCase(Locale.ROOT)); }

    /** What the owner chose, else what the device reported. 0: not Apple, or it has not said. */
    int of(String mac) {
        if (mac == null) return 0;
        String m = mac.toUpperCase(Locale.ROOT);
        return chosen.getOrDefault(m, known.getOrDefault(m, 0));
    }

    static Map<String, Integer> read(Reader in) throws IOException {
        Map<String, Integer> out = new HashMap<>();
        BufferedReader lines = new BufferedReader(in);
        String mac = null;
        int maker = 0, model = 0, source = 0;
        for (String l; ; ) {
            l = lines.readLine();
            if (l == null || l.startsWith("[")) {
                boolean apple = source == 1 && maker == BLUETOOTH_MAKER || source == 2 && maker == USB_MAKER;
                if (mac != null && apple && model > 0) out.put(mac, model);
                if (l == null) return out;
                String name = l.replaceAll("[\\[\\] ]", "").toUpperCase(Locale.ROOT);
                mac = name.matches("([0-9A-F]{2}:){5}[0-9A-F]{2}") ? name : null;
                maker = model = source = 0;
            } else if (l.startsWith("SdpDiManufacturer")) maker = number(l);
            else if (l.startsWith("SdpDiModel")) model = number(l);
            else if (l.startsWith("SdpDiVendorIdSource")) source = number(l);
        }
    }

    private static int number(String line) {
        try {
            return Integer.parseInt(line.substring(line.indexOf('=') + 1).trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** What ColorOS calls this model. Null: it has no page for it. */
    static String colorOsName(int number) {
        return switch (number) {
            case 0x2002 -> "AirPods 1";
            case 0x200F -> "AirPods 2";
            case 0x2013 -> "AirPods 3";
            case 0x2019 -> "AirPods 4";
            case 0x201B -> "AirPods 4 (ANC)";
            case 0x2030, 0x2032, 0x2036, 0x2037 -> "AirPods 5";
            case 0x200E -> "AirPods Pro 1";
            case 0x2014, 0x2024 -> "AirPods Pro 2";
            case 0x2027 -> "AirPods Pro 3";
            case 0x200A, 0x201F, 0x202D -> MAX;
            default -> null;
        };
    }

    static final String MAX = "AirPods Max";
}
