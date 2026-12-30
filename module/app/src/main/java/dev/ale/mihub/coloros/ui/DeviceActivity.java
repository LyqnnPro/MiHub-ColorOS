package dev.ale.mihub.coloros.ui;

import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.PorterDuff;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

import dev.ale.mihub.coloros.Brand;
import dev.ale.mihub.coloros.IconSpec;
import dev.ale.mihub.coloros.R;

/** One accessory: its picture, whether My Devices shows it, and which icon Quick Settings uses. */
public final class DeviceActivity extends Page {
    private enum Shelf { SOLID, COLORED, MORE, OWN }

    private static final int[] SHELF_NAMES = {R.string.icons_solid, R.string.icons_color, R.string.icons_more, R.string.icons_own};
    private static final int[] COLORS = {0xFF0080FF, 0xFF00B4D8, 0xFF00B894, 0xFF2EBD3A, 0xFFFFB800, 0xFFFF7A00, 0xFFFF3B30, 0xFFFF2D87, 0xFFAF52DE, 0xFF6C5CE7, 0xFF8D6E63, 0xFF607D8B};
    private static final int CELL = 60, PICK = 7;

    private Icons icons;
    private Shelf shelf;
    private Stage table;
    private String tableOf;
    private int color = COLORS[0];
    private String glyph;
    private boolean busy;

    private Device device() {
        String id = getIntent().getStringExtra("id");
        return id == null ? null : client.device(id);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        rebuild();
    }

    @Override
    protected CharSequence pageTitle() {
        Device d = device();
        return d == null ? getString(R.string.app_name) : d.name();
    }

    @Override
    protected String key() { return client.loaded + "|" + client.settled + client.basic() + shelf + color + glyph + busy + device() + Finishes.chosen(this, device()) + (device() == null ? "" : OwnPicture.version(this, device())) + missingApp(device()); }

    @Override
    protected void build() {
        Device d = device();
        if (d == null) {
            LinearLayout c = kit.card();
            kit.add(c, client.settled ? kit.row(R.string.gone, R.string.gone_sum) : kit.row(R.string.state_search, 0));
            if (client.settled) kit.add(c, kit.row(R.string.setup, 0).opens(() -> go(SetupActivity.class)));
            content.addView(c);
            return;
        }
        if (icons == null) icons = new Icons(getApplicationContext());
        IconSpec now = d.icon();
        if (client.basic()) shelf = Shelf.SOLID;
        if (shelf == null) shelf = now != null && now.isCustom() ? Shelf.OWN : now != null && icons.colored().contains(now.toString()) ? Shelf.COLORED : Shelf.SOLID;
        if (glyph == null && now != null && now.isCustom()) {
            glyph = now.glyph();
            color = now.color();
        }

        content.addView(hero(d));
        String app = missingApp(d);
        if (app != null) {
            LinearLayout c = kit.card();
            kit.add(c, kit.new Row(getString(R.string.needs_app, getString(SetupActivity.appName(app))), getString(R.string.needs_app_sum))
                    .end(kit.button(getString(R.string.get), false, () -> openApp(app))));
            content.addView(c);
        }

        LinearLayout show = kit.card();
        if (client.basic()) {
            Toggle t = new Toggle(this);
            t.setChecked(Tiles.has(this, d.id()));
            t.setContentDescription(getString(R.string.tile));
            t.setOnClickListener(v -> {
                if (!t.isChecked()) Tiles.remove(this, d.id());
                else if (Tiles.full(this)) {
                    t.setChecked(false);
                    message(R.string.tile_full, getString(R.string.tile_full_sum), R.string.ok, null);
                } else Tiles.add(this, d, t::setChecked);
            });
            kit.add(show, kit.row(R.string.tile, R.string.tile_sum).end(t).click(t::performClick));
            kit.add(show, kit.row(R.string.native_card, R.string.native_card_sum).opens(() -> go(SetupActivity.class)));
        } else if (d.canHide()) {
            Toggle t = new Toggle(this);
            t.setChecked(d.shown());
            t.setContentDescription(getString(R.string.show_in));
            t.setOnClickListener(v -> {
                boolean on = t.isChecked();
                client.show(d, on, ok -> {
                    if (ok) return;
                    t.setChecked(!on);
                    toast(R.string.did_not_work);
                });
            });
            kit.add(show, kit.row(R.string.show_in, R.string.show_in_sum).end(t).click(t::performClick));
        } else kit.add(show, kit.new Row(getString(R.string.by_coloros), getString(R.string.stock_card)));
        content.addView(show);

        content.addView(kit.heading(R.string.qs_icon));
        content.addView(iconCard(d, now));

        content.addView(kit.heading(R.string.picture));
        LinearLayout own = kit.card();
        boolean mine = OwnPicture.exists(this, d.id());
        AppleModel apple = Finishes.model(this, d);
        AppleModel.Finish finish = Finishes.chosen(this, d);
        if (apple != null || d.name().matches("(?i).*(airpods|beats|powerbeats|magic (mouse|keyboard|trackpad)).*"))
            kit.add(own, kit.row(R.string.finish, apple == null ? R.string.apple_model_ask : R.string.finish_sum).value(finish == null ? "" : finish.label(this))
                    .opens(() -> startActivity(new Intent(this, FinishActivity.class).putExtra("id", d.id()))));
        kit.add(own, kit.row(R.string.picture_choose, R.string.picture_choose_sum).opens(() -> {
            Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                    .putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/*", "video/mp4"});
            try {
                startActivityForResult(pick, PICK);
            } catch (android.content.ActivityNotFoundException e) {
                toast(R.string.did_not_work);
            }
        }));
        if (mine) {
            Kit.Row r = kit.row(R.string.picture_default, 0);
            r.title.setTextColor(kit.color(R.color.accent));
            kit.add(own, r.click(() -> {
                OwnPicture.delete(this, d.id());
                pictureChanged(d.id());
            }));
        }
        content.addView(own);

        content.addView(kit.heading(R.string.about_device));
        LinearLayout c = kit.card();
        kit.add(c, kit.row(R.string.type, 0).value(getString(Device.typeName(d.kind()))));
        kit.add(c, kit.row(R.string.found_by, 0).value(getString(d.fromHome() ? R.string.by_home : d.fromWifi() ? R.string.app_mi_wifi : d.fromColorOs() ? R.string.by_coloros : R.string.by_bluetooth)));
        if (apple != null) {
            kit.add(c, kit.row(R.string.model, 0).value(apple.name()));
            if (apple.noiseControl()) {
                Kit.Row noise = kit.row(R.string.noise, !apple.isAirPods() ? R.string.noise_device : !d.connected() ? R.string.noise_coloros
                        : d.channel() == dev.ale.mihub.coloros.Hub.CHANNEL_OPEN ? R.string.noise_open
                        : d.channel() == dev.ale.mihub.coloros.Hub.CHANNEL_REFUSED ? R.string.noise_refused : R.string.noise_coloros);
                kit.add(c, apple.isAirPods() ? noise.opens(this::openMyDevices) : noise);
            }
        }
        if (d.battery() >= 0) kit.add(c, kit.row(R.string.battery, 0).value(getString(R.string.percent, d.battery())));
        int[] parts = d.parts(3), names = {R.string.battery_left, R.string.battery_right, R.string.battery_case};
        if (parts != null) for (int i = 0; i < 3; i++) if (parts[i] >= 0) kit.add(c, kit.row(names[i], 0).value(getString(R.string.percent, parts[i])));
        if (!d.room().isEmpty()) kit.add(c, kit.row(R.string.room, 0).value(d.room()));
        if (!d.model().isEmpty()) kit.add(c, kit.row(R.string.model, 0).value(d.model()));
        content.addView(c);
        if (d.otherAudio()) {
            boolean there = client.version(Brand.PAIRFREE) != null;
            LinearLayout other = kit.card();
            kit.add(other, kit.row(R.string.other_audio, R.string.other_audio_sum).end(kit.button(getString(there ? R.string.open : R.string.get), false,
                    () -> { if (there) openApp(Brand.PAIRFREE); else openLink("https://f-droid.org/packages/" + Brand.PAIRFREE + "/"); })));
            content.addView(other);
        }
    }

    /** The app of the maker this device needs and the phone does not have. */
    private String missingApp(Device d) {
        if (d == null || d.fromColorOs()) return null;
        if (d.fromHome()) return client.version(Client.HOME) == null ? Client.HOME : null;
        if (d.fromWifi()) return client.version(Client.MI_WIFI) == null ? Client.MI_WIFI : null;
        if (!d.kind().isWearable() || d.brand() == null) return null;
        for (String app : d.brand().wearApps) if (client.version(app) != null) return null;
        return d.brand().wearApps.isEmpty() ? null : d.brand().wearApps.get(0);
    }

    private void pictureChanged(String id) {
        client.forgetPicture(id);
        Device d = client.device(id);
        if (d != null) client.dress(d);
        table = null;
        rebuild();
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        String id = getIntent().getStringExtra("id");
        if (request != PICK || result != RESULT_OK || data == null || data.getData() == null || id == null) return;
        android.net.Uri from = data.getData();
        new Thread(() -> {
            boolean ok = OwnPicture.save(getApplicationContext(), id, from);
            runOnUiThread(() -> {
                if (ok) pictureChanged(id);
                else toast(R.string.picture_bad);
            });
        }).start();
    }

    private View hero(Device d) {
        LinearLayout box = kit.column();
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(kit.dp(24), kit.dp(28), kit.dp(24), kit.dp(24));
        LinearLayout.LayoutParams p = Kit.size(Kit.MATCH, Kit.WRAP);
        p.setMargins(kit.dp(14), 0, kit.dp(14), kit.dp(16));
        box.setLayoutParams(p);
        box.setBackground(new Smooth(kit.color(R.color.card), kit.dp(30)));
        // Kept over rebuilds, so the device keeps turning.
        String shown = d.id() + OwnPicture.version(this, d);
        if (table == null || !shown.equals(tableOf)) {
            table = new Stage(this, kit);
            tableOf = shown;
            table.setContentDescription(getString(Device.typeName(d.kind())));
            table.show(d, night());
        }
        if (table.getParent() != null) ((android.view.ViewGroup) table.getParent()).removeView(table);
        box.addView(table, Kit.size(Kit.MATCH, kit.dp(236)));
        TextView name = kit.text(d.name(), 22, R.color.text, true);
        name.setGravity(Gravity.CENTER);
        name.setTextAlignment(View.TEXT_ALIGNMENT_GRAVITY);
        name.setPadding(0, kit.dp(18), 0, kit.dp(3));
        box.addView(name);
        TextView s = kit.text(d.status(this), 14, R.color.text_second, false);
        s.setGravity(Gravity.CENTER);
        s.setTextAlignment(View.TEXT_ALIGNMENT_GRAVITY);
        box.addView(s);
        return box;
    }

    private View iconCard(Device d, IconSpec now) {
        LinearLayout c = kit.card();
        int in = kit.dp(Kit.INNER);
        LinearLayout pair = kit.line();
        pair.setGravity(Gravity.CENTER);
        pair.setPadding(0, kit.dp(20), 0, kit.dp(14));
        boolean own = shelf == Shelf.OWN && glyph != null;
        String lit = own ? glyph : now == null ? null : now.isCustom() ? now.glyph() : now.lit();
        String dim = own ? glyph : now == null ? null : now.isCustom() ? now.glyph() : now.dim();
        int tint = own ? color : now != null && now.isCustom() ? now.color() : 0;
        pair.addView(sample(lit, tint, true, R.string.preview_on), Kit.size(kit.dp(130), Kit.WRAP));
        pair.addView(sample(dim, tint, false, R.string.preview_off), Kit.size(kit.dp(130), Kit.WRAP));
        if (lit != null) c.addView(pair);

        LinearLayout tabs = kit.line();
        tabs.setPadding(kit.dp(3), kit.dp(3), kit.dp(3), kit.dp(3));
        tabs.setBackground(new Smooth(kit.color(R.color.well), kit.dp(18)));
        for (Shelf s : Shelf.values()) {
            // Android paints its own buttons in one colour.
            if (client.basic() && s != Shelf.SOLID) continue;
            boolean on = s == shelf;
            TextView t = kit.text(getString(SHELF_NAMES[s.ordinal()]), 13, on ? R.color.text : R.color.text_second, true);
            t.setGravity(Gravity.CENTER);
            t.setTextAlignment(View.TEXT_ALIGNMENT_GRAVITY);
            t.setMaxLines(1);
            t.setSelected(on);
            if (on) t.setBackground(new Smooth(kit.color(night() ? R.color.switch_off : R.color.card), kit.dp(15)));
            t.setOnClickListener(v -> {
                shelf = s;
                rebuild();
            });
            tabs.addView(t, new LinearLayout.LayoutParams(0, kit.dp(32), 1));
        }
        LinearLayout.LayoutParams tp = Kit.size(Kit.MATCH, Kit.WRAP);
        tp.setMargins(in, kit.dp(lit == null ? 16 : 4), in, kit.dp(10));
        if (!client.basic()) c.addView(tabs, tp);

        if (shelf == Shelf.OWN) c.addView(colors());
        c.addView(grid(d, now));
        if (shelf == Shelf.OWN) {
            TextView note = kit.text(getString(R.string.own_note), 12, R.color.text_second, false);
            note.setPadding(in, 0, in, kit.dp(12));
            c.addView(note);
            TextView b = kit.button(getString(busy ? R.string.own_busy : R.string.own_apply), true, () -> paint(d, now));
            b.setEnabled(!busy && glyph != null);
            b.setAlpha(b.isEnabled() ? 1 : .4f);
            LinearLayout.LayoutParams p = Kit.size(Kit.MATCH, Kit.WRAP);
            p.setMargins(in, 0, in, in);
            c.addView(b, p);
        }
        if (d.pick() != null) {
            Kit.Row r = kit.row(R.string.use_default, 0);
            r.title.setTextColor(kit.color(R.color.accent));
            kit.add(c, r.click(() -> choose(d, now, null)));
        }
        return c;
    }

    private boolean night() {
        return (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    /** One round Quick Settings button, as it looks in the panel. */
    private View sample(String name, int tint, boolean on, int label) {
        LinearLayout l = kit.column();
        l.setGravity(Gravity.CENTER_HORIZONTAL);
        ImageView i = new ImageView(this);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(on ? 0xFFFFFFFF : 0xFF6E7480);
        i.setBackground(g);
        i.setElevation(on && !night() ? kit.dp(3) : 0);
        i.setOutlineSpotShadowColor(0x55000000);
        int p = kit.dp(15);
        i.setPadding(p, p, p, p);
        put(i, name, tint, !on);
        l.addView(i, Kit.size(kit.dp(60), kit.dp(60)));
        TextView t = kit.text(getString(label), 12, R.color.text_second, false);
        t.setPadding(0, kit.dp(8), 0, 0);
        l.addView(t, Kit.size(Kit.WRAP, Kit.WRAP));
        l.setClipToPadding(false);
        l.setClipChildren(false);
        l.setPadding(0, kit.dp(4), 0, 0);
        return l;
    }

    private void put(ImageView view, String name, int tint, boolean dark) {
        Drawable d = name == null ? null : icons.load(name, dark);
        view.setImageDrawable(d);
        if (tint != 0) view.setColorFilter(tint, PorterDuff.Mode.SRC_IN);
    }

    private View colors() {
        GridLayout g = new GridLayout(this);
        g.setColumnCount(6);
        g.setPadding(kit.dp(10), 0, kit.dp(10), kit.dp(4));
        for (int k : COLORS) {
            FrameLayout f = new FrameLayout(this);
            View v = new View(this);
            GradientDrawable o = new GradientDrawable();
            o.setShape(GradientDrawable.OVAL);
            o.setColor(k);
            v.setBackground(o);
            boolean on = k == color;
            f.addView(v, Kit.at(kit.dp(on ? 24 : 30), kit.dp(on ? 24 : 30), Gravity.CENTER));
            if (on) {
                View ring = new View(this);
                GradientDrawable r = new GradientDrawable();
                r.setShape(GradientDrawable.OVAL);
                r.setStroke(kit.dp(2), k);
                ring.setBackground(r);
                f.addView(ring, Kit.at(kit.dp(34), kit.dp(34), Gravity.CENTER));
            }
            f.setContentDescription(String.format("#%06X", k & 0xFFFFFF));
            f.setSelected(on);
            f.setOnClickListener(x -> {
                color = k;
                rebuild();
            });
            GridLayout.LayoutParams p = new GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f));
            p.width = 0;
            p.height = kit.dp(44);
            g.addView(f, p);
        }
        return g;
    }

    private View grid(Device d, IconSpec now) {
        List<String> names = switch (shelf) {
            case SOLID, OWN -> icons.solid();
            case COLORED -> icons.colored();
            case MORE -> icons.more();
        };
        GridLayout g = new GridLayout(this);
        g.setPadding(kit.dp(10), 0, kit.dp(10), kit.dp(10));
        String current = shelf == Shelf.OWN ? glyph : now == null ? null : now.toString();
        int n = 0;
        for (String name : names) {
            IconSpec i = IconSpec.parse(name);
            String shownName = i.lit();
            boolean on = shelf == Shelf.OWN ? shownName.equals(current) : name.equals(current);
            FrameLayout cell = new FrameLayout(this);
            ImageView v = new ImageView(this);
            int p = kit.dp(12);
            v.setPadding(p, p, p, p);
            put(v, night() && shelf != Shelf.OWN ? i.dim() : shownName, shelf == Shelf.OWN ? color : 0, night());
            if (on) {
                GradientDrawable r = new GradientDrawable();
                r.setCornerRadius(kit.dp(16));
                r.setColor((kit.color(R.color.accent) & 0xFFFFFF) | 0x1F000000);
                r.setStroke(kit.dp(1.5f), kit.color(R.color.accent));
                v.setBackground(r);
            }
            cell.addView(v, Kit.at(kit.dp(52), kit.dp(52), Gravity.CENTER));
            cell.setContentDescription(getString(R.string.icon_n, ++n));
            cell.setSelected(on);
            Kit.springy(cell, .88f);
            cell.setOnClickListener(x -> {
                if (shelf == Shelf.OWN) {
                    glyph = shownName;
                    rebuild();
                } else choose(d, now, name);
            });
            GridLayout.LayoutParams q = new GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f));
            q.width = 0;
            q.height = kit.dp(CELL);
            cell.setLayoutParams(q);
            g.addView(cell);
        }
        int width = Math.min(getResources().getDisplayMetrics().widthPixels, kit.dp(560)) - kit.dp(52);
        g.setColumnCount(Math.max(4, width / kit.dp(CELL)));
        return g;
    }

    private void choose(Device d, IconSpec old, String spec) {
        if (busy) return;
        busy = true;
        client.icon(d, spec, ok -> {
            busy = false;
            if (ok) {
                if (spec == null) glyph = null;
                Painter.clear(client, old);
                toast(R.string.icon_saved);
            } else toast(R.string.did_not_work);
            rebuild();
        });
    }

    private void paint(Device d, IconSpec old) {
        if (busy || glyph == null) return;
        busy = true;
        rebuild();
        Painter.paint(client, icons, glyph, color, (result, spec) -> {
            busy = false;
            if (isDestroyed()) return;
            switch (result) {
                case DONE -> choose(d, old, spec);
                case NO_ROOT -> message(R.string.own_no_root, getString(R.string.own_no_root_sum), R.string.ok, null);
                case FAILED -> message(R.string.did_not_work, getString(R.string.own_failed), R.string.ok, null);
            }
            rebuild();
        });
    }
}
