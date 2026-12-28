package dev.ale.mihub.coloros;

import android.annotation.SuppressLint;
import android.os.IBinder;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.List;

/**
 * Small command line program for recoloured icons, started as root by our app:
 * "set SLOT FILE" shows a PNG in place of an unused drawing of My Devices, "clear SLOT" undoes it, "list" shows all.
 * It uses Android's own overlay system: no file of any app or of the system is changed.
 */
@SuppressLint("PrivateApi")
public final class OverlayTool {
    private static final String TARGET = "com.heytap.mydevices", PREFIX = "mihub_";
    /** Overlays of Android's shell are thrown away at the next start. Those of My Devices itself stay. */
    private static final String OWNER = TARGET;

    private OverlayTool() { }

    public static void main(String[] args) {
        try {
            switch (args[0]) {
                case "set" -> set(args[1], new File(args[2]));
                case "clear" -> clear(args[1]);
                case "list" -> list();
                default -> throw new IllegalArgumentException(args[0]);
            }
            System.out.println("OK");
            System.exit(0);
        } catch (Throwable t) {
            for (Throwable c = t; c != null; c = c.getCause()) System.out.println("FAILED " + c);
            System.exit(1);
        }
    }

    private static Object manager() throws Exception {
        IBinder b = (IBinder) Class.forName("android.os.ServiceManager").getMethod("getService", String.class).invoke(null, "overlay");
        return Class.forName("android.content.om.IOverlayManager$Stub").getMethod("asInterface", IBinder.class).invoke(null, b);
    }

    private static void commit(Object builder) throws Exception {
        Class<?> transaction = Class.forName("android.content.om.OverlayManagerTransaction");
        Object t = builder.getClass().getMethod("build").invoke(builder);
        Class.forName("android.content.om.IOverlayManager").getMethod("commit", transaction).invoke(manager(), t);
    }

    private static Object transaction() throws Exception {
        return Class.forName("android.content.om.OverlayManagerTransaction$Builder").getConstructor().newInstance();
    }

    private static void set(String slot, File png) throws Exception {
        Class<?> type = Class.forName("android.content.om.FabricatedOverlay"), make = Class.forName("android.content.om.FabricatedOverlay$Builder");
        Object b = make.getConstructor(String.class, String.class, String.class).newInstance(OWNER, PREFIX + slot, TARGET);
        // Android's overlay service may only read files from its own folder.
        File copy = new File("/data/resource-cache/mihub_new.png");
        Files.copy(png.toPath(), copy.toPath(), StandardCopyOption.REPLACE_EXISTING);
        try (ParcelFileDescriptor f = ParcelFileDescriptor.open(copy, ParcelFileDescriptor.MODE_READ_ONLY)) {
            make.getMethod("setResourceValue", String.class, ParcelFileDescriptor.class, String.class)
                    .invoke(b, TARGET + ":drawable/" + slot, f, null);
            Object overlay = make.getMethod("build").invoke(b);
            Object id = type.getMethod("getIdentifier").invoke(overlay);
            Object t = transaction();
            t.getClass().getMethod("registerFabricatedOverlay", type).invoke(t, overlay);
            enable(t, id);
            commit(t);
        } finally {
            Files.deleteIfExists(copy.toPath());
        }
    }

    private static void enable(Object transaction, Object id) throws Exception {
        for (Method m : transaction.getClass().getMethods()) {
            if (!m.getName().equals("setEnabled")) continue;
            Class<?>[] p = m.getParameterTypes();
            if (p.length != 3 || p[2] != int.class) continue;
            m.invoke(transaction, id, true, 0);
            return;
        }
        throw new NoSuchMethodException("setEnabled");
    }

    private static void clear(String slot) throws Exception {
        Object id = Class.forName("android.content.om.OverlayIdentifier").getConstructor(String.class, String.class).newInstance(OWNER, PREFIX + slot);
        Object t = transaction();
        t.getClass().getMethod("unregisterFabricatedOverlay", id.getClass()).invoke(t, id);
        commit(t);
    }

    private static void list() throws Exception {
        Object m = manager();
        List<?> all = (List<?>) Class.forName("android.content.om.IOverlayManager").getMethod("getOverlayInfosForTarget", String.class, int.class).invoke(m, TARGET, 0);
        for (Object o : all) {
            String name = (String) o.getClass().getMethod("getOverlayName").invoke(o);
            if (name != null && name.startsWith(PREFIX))
                System.out.println(name.substring(PREFIX.length()) + " " + o.getClass().getMethod("isEnabled").invoke(o));
        }
    }
}
