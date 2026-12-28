package dev.ale.mihub.coloros.ui;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.drawable.Drawable;
import android.widget.ImageView;

import dev.ale.mihub.coloros.IconSpec;
import dev.ale.mihub.coloros.R;

/** Real product pictures only: from Xiaomi, from ColorOS or from the owner. Where none exists, the ColorOS icon is shown. */
final class Pictures {
    private Pictures() { }

    static void small(ImageView view, Device d) {
        boolean night = (view.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        view.setTag(d.id());
        if (d.systemPicture() == null && !d.hasPicture()) {
            int p = Math.round(12 * view.getResources().getDisplayMetrics().density);
            view.setPadding(p, p, p, p);
            view.setImageDrawable(glyph(view.getContext(), d, night));
        }
        Client.get().picture(d, b -> {
            if (!d.id().equals(view.getTag())) return;
            view.setPadding(0, 0, 0, 0);
            view.setImageBitmap(b);
            // Supported, so in colour.
            if (!d.fromColorOs() || Finishes.model(view.getContext(), d) != null) return;
            ColorMatrix m = new ColorMatrix();
            m.setSaturation(0);
            view.setColorFilter(new ColorMatrixColorFilter(m));
        });
    }

    static Drawable glyph(Context c, Device d, boolean night) {
        IconSpec s = d.icon();
        Drawable g = new Icons(c).load(s == null ? "icon_bt_homecard" : s.isCustom() ? s.glyph() : night ? s.dim() : s.lit(), night);
        return g != null ? g : c.getDrawable(R.drawable.ic_launcher_mono);
    }

    /** Cards of My Devices expect a square picture with some air around the device. */
    static Bitmap square(Bitmap b) {
        int side = Math.round(Math.max(b.getWidth(), b.getHeight()) * 1.28f);
        Bitmap out = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888);
        new android.graphics.Canvas(out).drawBitmap(b, (side - b.getWidth()) / 2f, (side - b.getHeight()) / 2f, null);
        return out;
    }

    /** Apple shows some headphones twice in one picture, from the front and from the side. This keeps the front. */
    static Bitmap firstView(Bitmap b) {
        int[] column = new int[b.getHeight()];
        for (int x = b.getWidth() / 3; x < b.getWidth(); x++) {
            b.getPixels(column, 0, 1, x, 0, 1, b.getHeight());
            boolean empty = true;
            for (int p : column) if (p >>> 24 >= 12) empty = false;
            if (empty) return trim(Bitmap.createBitmap(b, 0, 0, x, b.getHeight()));
        }
        return b;
    }

    /** Cuts empty borders, so pictures from different sources look equally large. */
    static Bitmap trim(Bitmap b) {
        int w = b.getWidth(), h = b.getHeight(), l = w, t = h, r = -1, e = -1;
        if (!b.hasAlpha() || w > 2048 || h > 2048) return b;
        int[] line = new int[w];
        for (int y = 0; y < h; y++) {
            b.getPixels(line, 0, w, 0, y, w, 1);
            for (int x = 0; x < w; x++) {
                if (line[x] >>> 24 < 12) continue;
                if (x < l) l = x;
                if (x > r) r = x;
                if (y < t) t = y;
                e = y;
            }
        }
        return r < l ? b : Bitmap.createBitmap(b, l, t, r - l + 1, e - t + 1);
    }
}
