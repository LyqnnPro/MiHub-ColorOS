package dev.ale.mihub.coloros.recorder;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Takes addresses, names and serial numbers out before anything is written down. In doubt it hides too much, not too little. */
public final class Scrub {
    /** Text inside data that is at least this long may be a name or a serial number. */
    static final int TEXT = 6;
    private static final Pattern ADDRESS = Pattern.compile("(?i)\\b[0-9a-f]{2}([:-][0-9a-f]{2}){5}\\b");
    private static final Pattern SERIAL = Pattern.compile("\\b(?=\\w*\\d)\\w{8,}\\b");

    private final byte[] address;
    private final List<Pattern> names = new ArrayList<>();

    public Scrub(String address, String... names) {
        String hex = address == null ? "" : address.replace(":", "");
        this.address = new byte[hex.length() / 2];
        for (int i = 0; i < this.address.length; i++) this.address[i] = (byte) Integer.parseInt(hex.substring(2 * i, 2 * i + 2), 16);
        for (String n : names) if (n != null && !n.isBlank()) this.names.add(Pattern.compile(Pattern.quote(n.trim()), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE));
    }

    public String text(String s) {
        if (s == null) return "none";
        s = ADDRESS.matcher(s).replaceAll("[address]");
        for (Pattern n : names) s = n.matcher(s).replaceAll(Matcher.quoteReplacement("[name]"));
        return SERIAL.matcher(s).replaceAll("[hidden]").replaceAll("\\p{Cntrl}+", " ");
    }

    /** Hexadecimal, with the parts that could identify someone replaced by their length. */
    public String bytes(byte[] b, int length) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < length; ) {
            if (out.length() > 0) out.append(' ');
            int text = textAt(b, i, length);
            if (isAddress(b, i, length)) {
                out.append("[address]");
                i += address.length;
            } else if (text >= TEXT) {
                out.append("[text ").append(text).append(']');
                i += text;
            } else {
                out.append(String.format("%02X", b[i++]));
            }
        }
        return out.toString();
    }

    private boolean isAddress(byte[] b, int at, int length) {
        int n = address.length;
        if (n == 0 || at + n > length) return false;
        boolean forward = true, backward = true;
        for (int i = 0; i < n; i++) {
            forward &= b[at + i] == address[i];
            backward &= b[at + i] == address[n - 1 - i];
        }
        return forward || backward;
    }

    /** How many bytes from here on read as letters, digits and the signs common in names, in any script. */
    private static int textAt(byte[] b, int at, int length) {
        int i = at;
        while (i < length) {
            int c = b[i] & 0xFF, n = c < 0x80 ? 1 : c >= 0xC2 && c < 0xE0 ? 2 : c >= 0xE0 && c < 0xF0 ? 3 : c >= 0xF0 && c < 0xF5 ? 4 : 0;
            if (n == 0 || i + n > length || n == 1 && !Character.isLetterOrDigit(c) && " '-_.:()+/".indexOf(c) < 0) break;
            boolean whole = true;
            for (int k = 1; k < n; k++) whole &= (b[i + k] & 0xC0) == 0x80;
            if (!whole) break;
            i += n;
        }
        return i - at;
    }

    /** The name without its owner and without the digits makers append: "Anna's Buds3 (1A2B)" becomes "Buds3". */
    public static String model(String name) {
        if (name == null) return "";
        String s = name.replaceFirst("(?i)^.*['’]s?\\s+", "").replaceFirst("(?i)^(.*) (von|de|di|van) .*$", "$1")
                .replaceFirst("\\s*\\([0-9A-Fa-f]{4}\\)$", "");
        // Four digits alone can be the model, like "Buds 2024".
        return s.replaceFirst("[ _-](LE[ _-]?)?(?=[0-9A-F]*[A-F])(?=[A-F]*[0-9])[0-9A-F]{4}$", "").trim();
    }
}
