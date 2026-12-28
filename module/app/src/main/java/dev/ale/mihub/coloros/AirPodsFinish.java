package dev.ale.mihub.coloros;

import java.util.Map;

/**
 * The colour AirPods Max announce by themselves. They send a short open message by Bluetooth LE: type 07, length 19, 01 in use
 * or 07 while pairing, two bytes of model, status, battery, charging, lid counter, then the colour.
 * Layout: furiousMAC/continuity and d4rken-org/capod. Colour numbers: Momentum-Apps (first model), show-all-batteries and
 * ClangNotch (USB-C model).
 */
final class AirPodsFinish {
    static final int APPLE = 0x004C;
    static final byte[] START = {0x07, 0x19};
    private static final int MODEL = 3, COLOR = 9;
    private static final int LIGHTNING = 0x0A20, USB_C = 0x1F20;
    private static final Map<Integer, String> FIRST = Map.of(0x00, "silver", 0x02, "pink", 0x03, "sky_blue", 0x0F, "space_gray", 0x11, "green");
    private static final Map<Integer, String> SECOND = Map.of(0x12, "midnight", 0x13, "starlight", 0x14, "blue", 0x15, "orange", 0x16, "purple");

    private AirPodsFinish() { }

    static boolean isMax(byte[] message) {
        if (message == null || message.length <= COLOR) return false;
        for (int i = 0; i < START.length; i++) if (message[i] != START[i]) return false;
        if (message[2] != 0x01 && message[2] != 0x07) return false;
        int model = model(message);
        return model == LIGHTNING || model == USB_C;
    }

    private static int model(byte[] m) { return (m[MODEL] & 0xFF) << 8 | m[MODEL + 1] & 0xFF; }

    static int number(byte[] message) { return message[COLOR] & 0xFF; }

    /** Null for another device or a colour nobody has named yet. */
    static String name(byte[] message) {
        return !isMax(message) ? null : (model(message) == LIGHTNING ? FIRST : SECOND).get(number(message));
    }
}
