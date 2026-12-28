package dev.ale.mihub.coloros;

import android.content.Context;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;

/** The owner's own picture of a device, or a watch with its current face, kept inside My Devices, so its cards and the Quick Settings panel can show it. */
final class CardPicture {
    private static final String PROVIDER = "com.oplus.mydevices.fileprovider";
    private static final long MOST = 12L << 20;

    private CardPicture() { }

    private static File kept(Context c, String id) { return new File(c.getFilesDir(), "mihub_own/" + id.replaceAll("[^A-Za-z0-9]", "_")); }

    static File file(Context c, String id) {
        File f = c == null || id == null ? null : kept(c, id);
        return f != null && f.length() > 0 ? f : null;
    }

    /** Null takes the picture away. */
    static void keep(Context c, String id, ParcelFileDescriptor picture) throws IOException {
        File f = kept(c, id);
        if (picture == null) {
            Files.deleteIfExists(f.toPath());
            return;
        }
        if (picture.getStatSize() > MOST) throw new IOException("picture too large");
        store(new ParcelFileDescriptor.AutoCloseInputStream(picture), f);
    }

    private static File faceFile(Context c, String id) { return new File(c.getFilesDir(), "mihub_face/" + id.replaceAll("[^A-Za-z0-9]", "_")); }

    /** The watch with its current face, or null. */
    static File face(Context c, String id) {
        File f = c == null || id == null ? null : faceFile(c, id);
        return f != null && f.length() > 0 ? f : null;
    }

    /** False if this face is there already, or is no picture. */
    static boolean keepFace(Context c, String id, byte[] picture) throws IOException {
        File f = faceFile(c, id);
        if (f.length() == picture.length && Arrays.equals(Files.readAllBytes(f.toPath()), picture)) return false;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(picture, 0, picture.length, o);
        if (o.outWidth <= 0 || o.outHeight <= 0 || Math.max(o.outWidth, o.outHeight) > WatchFace.LONGEST) return false;
        store(new ByteArrayInputStream(picture), f);
        // Copies of earlier faces. The last day stays, a screen may still show one.
        File[] old = new File(c.getCacheDir(), "device_image").listFiles((d, n) -> n.startsWith("IMG_mihub_face_" + f.getName() + "_"));
        if (old != null) for (File o1 : old) if (System.currentTimeMillis() - o1.lastModified() > 86_400_000) Files.deleteIfExists(o1.toPath());
        return true;
    }

    /** Address for a card, or null. It changes with the picture, because the panel remembers pictures by their address. */
    static String uri(Hooks hooks, Context c, String id) throws ReflectiveOperationException, IOException {
        File f = file(c, id);
        if (f != null) return share(hooks, c, f, "own_" + f.getName() + "_" + f.lastModified());
        f = face(c, id);
        return f == null ? null : share(hooks, c, f, "face_" + f.getName() + "_" + f.lastModified());
    }

    /** Only this folder of My Devices can be read by the panel. Android may empty it, so it holds copies. */
    static String share(Hooks hooks, Context c, File from, String name) throws ReflectiveOperationException, IOException {
        File copy = new File(c.getCacheDir(), "device_image/IMG_mihub_" + name + ".webp");
        if (copy.length() == 0) store(Files.newInputStream(from.toPath()), copy);
        return address(hooks, c, copy);
    }

    static String share(Hooks hooks, Context c, int resource, String name) throws ReflectiveOperationException, IOException {
        File copy = new File(c.getCacheDir(), "device_image/IMG_mihub_" + name + ".webp");
        if (copy.length() == 0) store(c.getResources().openRawResource(resource), copy);
        return address(hooks, c, copy);
    }

    private static String address(Hooks hooks, Context c, File f) throws ReflectiveOperationException {
        return ((Uri) hooks.find("androidx.core.content.FileProvider").getMethod("getUriForFile", Context.class, String.class, File.class)
                .invoke(null, c, PROVIDER, f)).toString();
    }

    private static void store(InputStream in, File to) throws IOException {
        Files.createDirectories(to.getParentFile().toPath());
        File part = File.createTempFile("new", null, to.getParentFile());
        try (in) {
            Files.copy(in, part.toPath(), StandardCopyOption.REPLACE_EXISTING);
            Files.move(part.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(part.toPath());
        }
    }
}
