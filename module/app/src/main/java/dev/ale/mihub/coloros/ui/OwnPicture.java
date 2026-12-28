package dev.ale.mihub.coloros.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.graphics.drawable.Drawable;
import android.media.MediaMetadataRetriever;
import android.net.Uri;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;

/** A picture or short video the owner chose for a device. It is copied into the app and never leaves the phone. */
final class OwnPicture {
    private static final long MOST = 40L << 20;
    private static final int SIDE = 1024;

    private OwnPicture() { }

    private static File file(Context c, String id) { return new File(new File(c.getFilesDir(), "own"), id.replaceAll("[^A-Za-z0-9]", "_")); }

    static boolean exists(Context c, String id) { return file(c, id).length() > 0; }

    static void delete(Context c, String id) { file(c, id).delete(); }

    /** False when the file is too large or neither an image nor a video. The old choice then stays. */
    static boolean save(Context c, String id, Uri from) {
        File target = file(c, id), part = new File(target.getPath() + ".new");
        try {
            Files.createDirectories(target.getParentFile().toPath());
            try (InputStream in = c.getContentResolver().openInputStream(from); OutputStream out = Files.newOutputStream(part.toPath())) {
                byte[] buffer = new byte[65_536];
                long total = 0;
                for (int n; in != null && (n = in.read(buffer)) > 0; ) {
                    if ((total += n) > MOST) throw new IOException("too large");
                    out.write(buffer, 0, n);
                }
            }
            if (!isVideo(part) && image(part) == null) return false;
            return part.renameTo(target);
        } catch (IOException | RuntimeException e) {
            return false;
        } finally {
            part.delete();
        }
    }

    static File video(Context c, String id) {
        File f = file(c, id);
        return f.length() > 0 && isVideo(f) ? f : null;
    }

    /** Moving images stay moving. */
    static Drawable image(Context c, String id) {
        File f = file(c, id);
        return f.length() == 0 || isVideo(f) ? null : image(f);
    }

    /** Changes when another picture should be shown. Null: nothing but the usual one. */
    static String version(Context c, Device d) {
        File own = file(c, d.id()), finish = Finishes.picture(c, d);
        return own.length() > 0 ? "own" + own.lastModified() : finish != null ? finish.getName() + finish.lastModified() : null;
    }

    static Bitmap still(Context c, Device d) {
        Bitmap own = still(c, d.id());
        File finish = own == null ? Finishes.picture(c, d) : null;
        return finish == null ? own : android.graphics.BitmapFactory.decodeFile(finish.getPath());
    }

    private static Bitmap still(Context c, String id) {
        File f = file(c, id);
        if (f.length() == 0) return null;
        try {
            if (!isVideo(f)) return ImageDecoder.decodeBitmap(ImageDecoder.createSource(f), OwnPicture::small);
            try (MediaMetadataRetriever r = new MediaMetadataRetriever()) {
                r.setDataSource(f.getPath());
                return r.getFrameAtTime();
            }
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private static Drawable image(File f) {
        try {
            return ImageDecoder.decodeDrawable(ImageDecoder.createSource(f), OwnPicture::small);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private static void small(ImageDecoder d, ImageDecoder.ImageInfo i, ImageDecoder.Source s) {
        d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
        int most = Math.max(i.getSize().getWidth(), i.getSize().getHeight());
        if (most > SIDE) d.setTargetSize(Math.max(1, i.getSize().getWidth() * SIDE / most), Math.max(1, i.getSize().getHeight() * SIDE / most));
    }

    /** MP4 files say "ftyp" at the fifth byte, but so do HEIC images. */
    private static boolean isVideo(File f) {
        try (MediaMetadataRetriever r = new MediaMetadataRetriever()) {
            r.setDataSource(f.getPath());
            return "yes".equals(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO));
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }
}
