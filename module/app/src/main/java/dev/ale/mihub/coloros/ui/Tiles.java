package dev.ale.mihub.coloros.ui;

import android.app.PendingIntent;
import android.app.StatusBarManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.PorterDuff;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

import java.util.function.Consumer;

import dev.ale.mihub.coloros.IconSpec;
import dev.ale.mihub.coloros.R;

/** Quick Settings buttons of our own. They need no root. One small service per button, because Android wants it so. */
abstract class Tiles extends TileService {
    public static final class One extends Tiles { }
    public static final class Two extends Tiles { }
    public static final class Three extends Tiles { }
    public static final class Four extends Tiles { }

    private static final Class<?>[] ALL = {One.class, Two.class, Three.class, Four.class};
    private static final int SIZE = 96;

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("tiles", 0); }

    private static Class<?> of(Context c, String id) {
        for (Class<?> t : ALL) if (id.equals(prefs(c).getString(t.getSimpleName(), null))) return t;
        return null;
    }

    static boolean has(Context c, String id) { return of(c, id) != null; }

    static boolean full(Context c) {
        for (Class<?> t : ALL) if (!prefs(c).contains(t.getSimpleName())) return false;
        return true;
    }

    static void add(Context c, Device d, Consumer<Boolean> done) {
        Class<?> free = null;
        for (Class<?> t : ALL) if (free == null && !prefs(c).contains(t.getSimpleName())) free = t;
        if (free == null) {
            done.accept(false);
            return;
        }
        Class<?> tile = free;
        prefs(c).edit().putString(tile.getSimpleName(), d.id()).commit();
        enable(c, tile, true);
        // Android shows its own question with the name and the icon.
        c.getSystemService(StatusBarManager.class).requestAddTileService(new ComponentName(c, tile), d.name(), icon(c, d), c.getMainExecutor(), r -> {
            boolean ok = r == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED || r == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED;
            if (!ok) remove(c, d.id());
            done.accept(ok);
        });
    }

    static void remove(Context c, String id) {
        Class<?> t = of(c, id);
        if (t == null) return;
        prefs(c).edit().remove(t.getSimpleName()).commit();
        enable(c, t, false);
    }

    static void refresh(Context c) {
        for (Class<?> t : ALL) if (prefs(c).contains(t.getSimpleName())) requestListeningState(c, new ComponentName(c, t));
    }

    private static void enable(Context c, Class<?> t, boolean on) {
        c.getPackageManager().setComponentEnabledSetting(new ComponentName(c, t), on ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                : PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, PackageManager.DONT_KILL_APP);
    }

    private static Icon icon(Context c, Device d) {
        IconSpec s = d.icon();
        String name = s == null || s.lit().startsWith("device_") ? "icon_bt_homecard" : s.isCustom() ? s.glyph() : s.lit();
        Drawable g = new Icons(c).load(name, true);
        if (g == null) return Icon.createWithResource(c, R.drawable.ic_launcher_mono);
        Bitmap b = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
        g.setBounds(0, 0, SIZE, SIZE);
        g.draw(new Canvas(b));
        // The panel paints the outline itself. The question before that shows it as it is.
        boolean night = (c.getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        new Canvas(b).drawColor(night ? 0xFFFFFFFF : 0xFF000000, PorterDuff.Mode.SRC_IN);
        return Icon.createWithBitmap(b);
    }

    private Device device() {
        String id = prefs(this).getString(getClass().getSimpleName(), null);
        for (Device d : Local.devices(this)) if (d.id().equals(id)) return d;
        return null;
    }

    @Override
    public void onStartListening() {
        Tile t = getQsTile();
        if (t == null) return;
        Device d = device();
        t.setState(d == null ? Tile.STATE_UNAVAILABLE : d.connected() ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        if (d != null) {
            t.setLabel(d.name());
            t.setIcon(icon(this, d));
            t.setSubtitle(d.battery() >= 0 ? getString(R.string.percent, d.battery()) : getString(d.connected() ? R.string.connected : R.string.not_connected));
        }
        t.updateTile();
    }

    @Override
    @android.annotation.SuppressLint("StartActivityAndCollapseDeprecated")
    public void onClick() {
        Device d = device();
        Intent open = null;
        if (d != null && d.kind().isWearable() && !d.fromColorOs())
            for (String p : new String[]{Client.FITNESS, Client.FITNESS_CHINA, Client.ZEPP_LIFE})
                if (open == null) open = getPackageManager().getLaunchIntentForPackage(p);
        if (open == null) open = new Intent(this, DeviceActivity.class).putExtra("id", d == null ? "" : d.id()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivityAndCollapse(PendingIntent.getActivity(this, getClass().hashCode(), open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
    }
}
