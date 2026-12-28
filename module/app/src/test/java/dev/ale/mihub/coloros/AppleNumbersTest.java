package dev.ale.mihub.coloros;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.Map;

public class AppleNumbersTest {
    private static String device(String mac, int maker, int model, int source) {
        return "[" + mac + "]\nName = x\nSdpDiManufacturer = " + maker + "\nSdpDiModel = " + model + "\nSdpDiVendorIdSource = " + source + "\n";
    }

    @Test
    public void readsOnlyApple() throws Exception {
        Map<String, Integer> m = AppleNumbers.read(new StringReader("[Info]\nFileSource = Empty\n\n" + device("00:11:22:33:44:5a", 76, 8223, 1)
                + device("00:11:22:33:44:02", 1452, 617, 2) + device("00:11:22:33:44:03", 911, 5, 1) + device("00:11:22:33:44:04", 76, 5, 2)
                + "[00:11:22:33:44:05]\nSdpDiModel = broken\n"));
        assertEquals(Map.of("00:11:22:33:44:5A", 0x201F, "00:11:22:33:44:02", 0x0269), m);
    }

    @Test
    public void ownerOverrulesTheDevice() {
        AppleNumbers n = new AppleNumbers();
        assertEquals(0, n.of("00:11:22:33:44:5a"));
        n.choose("00:11:22:33:44:5a", 0x201F);
        assertEquals(0x201F, n.of("00:11:22:33:44:5A"));
        n.choose("00:11:22:33:44:5A", 0);
        assertEquals(0, n.of("00:11:22:33:44:5a"));
    }

    @Test
    public void namesMatchColorOs() {
        assertEquals("AirPods Max", AppleNumbers.colorOsName(0x202D));
        assertEquals("AirPods Pro 2", AppleNumbers.colorOsName(0x2024));
        assertNull(AppleNumbers.colorOsName(0x2006));
    }

    /** The list of models: every entry complete, every address harmless, every announced colour present. */
    @Test
    public void catalogueIsComplete() throws Exception {
        JSONObject all = new JSONObject(new String(Files.readAllBytes(Path.of("src/main/assets/apple.json")), "UTF-8"));
        assertTrue(all.length() >= 40);
        for (Iterator<String> i = all.keys(); i.hasNext(); ) {
            String k = i.next();
            JSONObject m = all.getJSONObject(k);
            assertEquals(m.getString("kind"), Kind.parse(m.getString("kind")).name());
            assertTrue(k, m.getJSONArray("colors").length() > 0);
            for (int c = 0; c < m.getJSONArray("colors").length(); c++) {
                JSONObject v = m.getJSONArray("colors").getJSONObject(c);
                assertTrue(k, v.getString("id").matches("[a-z_]+") && v.getString("src").matches("[A-Za-z0-9_-]+") && v.getString("hex").matches("[0-9A-F]{6}"));
            }
        }
        for (String s : new String[]{"midnight", "starlight", "blue", "orange", "purple"}) assertTrue(all.getJSONObject("201f").toString().contains("\"" + s + "\""));
        for (String s : new String[]{"silver", "pink", "sky_blue", "space_gray", "green"}) assertTrue(all.getJSONObject("200a").toString().contains("\"" + s + "\""));
    }
}
