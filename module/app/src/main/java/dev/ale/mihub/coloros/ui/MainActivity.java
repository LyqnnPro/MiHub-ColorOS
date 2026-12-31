package dev.ale.mihub.coloros.ui;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

import dev.ale.mihub.coloros.BuildConfig;
import dev.ale.mihub.coloros.R;

/** First page, built like "About device": the big picture, the state, then the accessories. */
public final class MainActivity extends Page {
    private static final int FEW = 6, STEPS = 2;

    private Silk silk;
    private boolean all;

    @Override protected CharSequence pageTitle() { return getString(R.string.app_name); }
    @Override protected boolean isFirstPage() { return true; }

    @Override
    protected View barButton() { return kit.glassButton(R.drawable.ic_refresh, R.string.refresh, () -> client.connect()); }

    @Override
    protected String key() {
        return Updates.newer(this) + "|" + client.pictureChanges + "|" + client.settled + "|" + client.basic() + Local.allowed(this) + client.asleep() + client.linked() + client.loaded + client.outdated() + client.resting() + client.missingScope() + all + StepsProvider.on(this) + StepsProvider.allowed(this) + client.shelfTicked() + client.hasReport(Client.SHELF) + client.devices;
    }

    @Override
    protected void onStart() {
        super.onStart();
        client.askForUpdate();
    }

    /** The app comes from GitHub, the module from the root app. */
    private void update(Updates.Version v) {
        String title = getString(R.string.update_title, v.name());
        if (!client.flashed()) {
            message(title, getString(R.string.update_app), R.string.update_get, () -> openLink(REPO + "/releases/tag/v" + v.name()), R.string.later, () -> { });
            return;
        }
        String root = client.rootPackage();
        if (root == null) message(title, getString(R.string.update_module, getString(R.string.update_root_app)), R.string.ok, null, 0, null);
        else message(title, getString(R.string.update_module, client.rootApp()), R.string.open_root_app, () -> openApp(root), R.string.later, () -> { });
    }

    @Override
    protected void build() {
        content.addView(hero());
        content.addView(state());
        Updates.Version news = Updates.newer(this);
        if (news != null) {
            LinearLayout c = kit.card();
            kit.add(c, kit.row(R.string.update, client.flashed() ? R.string.update_module_sum : R.string.update_app_sum).value(news.name()).opens(() -> update(news)));
            content.addView(c);
            if (Updates.firstTime(this, news)) content.post(() -> { if (!isFinishing() && !isDestroyed()) update(news); });
        }
        List<Device> shown = new ArrayList<>(), hidden = new ArrayList<>(), stock = new ArrayList<>(), apple = new ArrayList<>();
        for (Device d : client.devices) (Finishes.model(this, d) != null ? apple : d.fromColorOs() ? stock : d.shown() ? shown : hidden).add(d);
        shown.sort(java.util.Comparator.comparing(d -> !d.connected()));

        boolean ask = client.basic() && !Local.allowed(this);
        if (ask) {
            LinearLayout c = kit.card();
            kit.add(c, kit.row(R.string.allow_bluetooth, R.string.allow_bluetooth_sum).end(kit.button(getString(R.string.allow), false,
                    () -> requestPermissions(new String[]{android.Manifest.permission.BLUETOOTH_CONNECT}, 1))));
            content.addView(c);
        }
        if (!ask && (client.loaded || client.basic()) && shown.isEmpty() && hidden.isEmpty()) {
            LinearLayout c = kit.card();
            kit.add(c, kit.row(R.string.none_title, R.string.none_sum));
            content.addView(c);
        }
        if (!shown.isEmpty()) content.addView(list(client.basic() ? R.string.your_devices : R.string.in_my_devices, shown));
        if (!hidden.isEmpty()) {
            content.addView(kit.heading(R.string.found_more));
            LinearLayout c = kit.card();
            int n = all || hidden.size() <= FEW + 1 ? hidden.size() : FEW;
            for (Device d : hidden.subList(0, n)) {
                TextView add = kit.button(getString(R.string.add), false, null);
                add.setOnClickListener(v -> {
                    add.setEnabled(false);
                    add.setAlpha(.4f);
                    client.show(d, true, ok -> {
                        if (ok) return;
                        add.setEnabled(true);
                        add.setAlpha(1);
                        toast(R.string.did_not_work);
                    });
                });
                kit.add(c, deviceRow(d).end(add).click(() -> open(d)), 86);
            }
            if (n < hidden.size()) {
                Kit.Row r = kit.new Row(getString(R.string.show_all, hidden.size()), null);
                r.title.setTextColor(kit.color(R.color.accent));
                kit.add(c, r.click(() -> {
                    all = true;
                    rebuild();
                }));
            }
            content.addView(c);
            content.addView(kit.note(getString(R.string.found_more_note)));
        }

        if (!apple.isEmpty()) content.addView(list(R.string.apple, apple));
        if (!stock.isEmpty()) {
            content.addView(list(client.basic() ? R.string.other_brands : R.string.from_coloros, stock));
            content.addView(kit.note(getString(R.string.other_brands_note)));
        }

        if (client.linked() && client.version(Client.SHELF) != null) content.addView(steps());

        content.addView(kit.heading(R.string.more));
        LinearLayout c = kit.card();
        if (client.linked()) kit.add(c, kit.row(R.string.open_my_devices, 0).opens(this::openMyDevices));
        kit.add(c, kit.row(R.string.setup, 0).value(client.ready() ? getString(R.string.setup_done) : "").opens(() -> go(SetupActivity.class)));
        kit.add(c, kit.row(R.string.help, 0).opens(() -> go(HelpActivity.class)));
        kit.add(c, kit.row(R.string.report, 0).opens(() -> go(ReportActivity.class)));
        kit.add(c, kit.row(R.string.version, client.flashed() ? R.string.version_module : R.string.version_sum).value(BuildConfig.VERSION_NAME).opens(() -> openLink(REPO + "/releases")));
        content.addView(c);
        // The room of a heading, as above every other group.
        View room = kit.heading(R.string.credits);
        room.setVisibility(View.INVISIBLE);
        content.addView(room);
        LinearLayout thanks = kit.card();
        kit.add(thanks, kit.row(R.string.credits, 0).opens(() -> go(CreditsActivity.class)));
        content.addView(thanks);
    }

    /** Steps of watch and phone on ColorOS's step card. Off until the owner agrees. */
    private View steps() {
        LinearLayout box = kit.column(), c = kit.card();
        box.addView(kit.heading(R.string.steps_heading));
        boolean on = StepsProvider.on(this);
        Toggle t = new Toggle(this);
        t.setChecked(on);
        t.setContentDescription(getString(R.string.steps_title));
        t.setOnClickListener(v -> {
            if (!t.isChecked()) {
                StepsProvider.set(this, false);
                rebuild();
                return;
            }
            // Stays off until the owner has read what happens and agreed.
            t.setChecked(false);
            message(R.string.steps_title, getString(R.string.steps_ask), R.string.steps_agree, () -> {
                StepsProvider.set(this, true);
                if (!StepsProvider.allowed(this)) requestPermissions(StepsProvider.PERMISSIONS, STEPS);
                rebuild();
            });
        });
        kit.add(c, kit.row(R.string.steps_title, R.string.steps_sum).end(t));
        if (on && !StepsProvider.allowed(this)) kit.add(c, kit.row(R.string.steps_health, R.string.steps_health_sum)
                .end(kit.button(getString(R.string.allow), false, () -> requestPermissions(StepsProvider.PERMISSIONS, STEPS))));
        else if (on && client.framework != null && !client.shelfTicked()) kit.add(c, kit.row(R.string.steps_shelf, R.string.steps_shelf_sum)
                .end(kit.button(getString(R.string.allow), false, () -> allow(List.of(Client.SHELF)))));
        else if (on && client.settled && !client.hasReport(Client.SHELF)) kit.add(c, kit.row(R.string.step_restart, R.string.steps_restart_sum)
                .end(kit.button(getString(R.string.restart), false, this::restartPhone)));
        box.addView(c);
        return box;
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] names, int[] results) {
        super.onRequestPermissionsResult(code, names, results);
        if (code == STEPS) {
            // Android asks only a few times. After that its own page is the only way.
            if (!StepsProvider.allowed(this)) try {
                startActivity(new Intent("android.health.connect.action.MANAGE_HEALTH_PERMISSIONS").putExtra(Intent.EXTRA_PACKAGE_NAME, getPackageName()));
            } catch (android.content.ActivityNotFoundException | SecurityException e) {
                toast(R.string.did_not_work);
            }
            rebuild();
            return;
        }
        if (Local.allowed(this)) client.connect();
        else if (!shouldShowRequestPermissionRationale(android.Manifest.permission.BLUETOOTH_CONNECT))
            startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", getPackageName(), null)));
    }

    private View list(int heading, List<Device> devices) {
        LinearLayout box = kit.column(), c = kit.card();
        box.addView(kit.heading(heading));
        for (Device d : devices) kit.add(c, deviceRow(d).opens(() -> open(d)), 86);
        box.addView(c);
        return box;
    }

    private View hero() {
        // Kept over rebuilds, so the motion does not jump.
        if (silk == null) silk = new Silk(this);
        Silk picture = silk;
        FrameLayout box = new FrameLayout(this) {
            @Override
            public boolean dispatchTouchEvent(android.view.MotionEvent e) {
                picture.touch(e);
                return super.dispatchTouchEvent(e);
            }

            /** Without this Android would send only the first touch. */
            @SuppressLint("ClickableViewAccessibility")
            @Override public boolean onTouchEvent(android.view.MotionEvent e) { return true; }
        };
        LinearLayout.LayoutParams p = Kit.size(Kit.MATCH, kit.dp(248));
        p.setMargins(kit.dp(14), 0, kit.dp(14), kit.dp(16));
        box.setLayoutParams(p);
        kit.clipSmooth(box, 30);
        if (silk.getParent() != null) ((android.view.ViewGroup) silk.getParent()).removeView(silk);
        box.addView(silk, Kit.at(Kit.MATCH, Kit.MATCH, Gravity.CENTER));
        LinearLayout words = kit.column();
        words.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView name = kit.text(getString(R.string.app_name), 52, R.color.text, true);
        name.setTextColor(0xFFFFFFFF);
        name.setLetterSpacing(-.035f);
        name.setIncludeFontPadding(false);
        TextView line = kit.text(getString(R.string.tagline), 14, R.color.text, true);
        line.setTextColor(0xD9FFFFFF);
        // Room for the soft shadow.
        name.setPadding(kit.dp(20), kit.dp(14), kit.dp(20), 0);
        line.setPadding(kit.dp(14), kit.dp(6), kit.dp(14), kit.dp(14));
        for (TextView t : new TextView[]{name, line}) t.setShadowLayer(kit.dp(10), 0, kit.dp(1), 0x40140A3C);
        name.setOnClickListener(v -> openLink(REPO));
        name.setContentDescription(getString(R.string.project_page));
        words.addView(name, Kit.size(Kit.WRAP, Kit.WRAP));
        words.addView(line, Kit.size(Kit.WRAP, Kit.WRAP));
        box.addView(words, Kit.at(Kit.WRAP, Kit.WRAP, Gravity.CENTER));
        return box;
    }

    private View state() {
        int color = R.color.warn, title, text = 0;
        Runnable action = () -> go(SetupActivity.class);
        if (!client.settled) {
            title = R.string.state_search;
            color = R.color.switch_off;
        } else if (!client.resting().isEmpty()) {
            title = R.string.state_paused;
            text = R.string.state_paused_sum;
        } else if (client.outdated()) {
            title = R.string.state_restart;
            text = R.string.state_restart_sum;
            action = this::restartPhone;
        } else if (client.basic()) {
            title = R.string.state_basic;
            text = R.string.state_basic_sum;
            color = R.color.accent;
        } else if (client.asleep()) {
            title = R.string.state_asleep;
            text = R.string.state_asleep_sum;
            action = client::wake;
        } else if (!client.ready()) {
            title = R.string.state_setup;
            text = R.string.state_setup_sum;
        } else {
            title = R.string.state_ready;
            color = R.color.good;
        }
        View dot = new View(this);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(kit.color(color));
        dot.setBackground(g);
        LinearLayout c = kit.card();
        kit.add(c, kit.row(title, text).lead(dot, 10).opens(action));
        return c;
    }

    private Kit.Row deviceRow(Device d) {
        Kit.Row r = kit.new Row(d.name(), d.shown() ? d.status(this) : getString(Device.typeName(d.kind())) + (d.room().isEmpty() ? "" : "  ·  " + d.room()));
        ImageView i = new ImageView(this);
        i.setScaleType(ImageView.ScaleType.FIT_CENTER);
        i.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        Pictures.small(i, d);
        r.title.setMaxLines(2);
        r.title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        r.setPaddingRelative(kit.dp(Kit.INNER), kit.dp(10), kit.dp(Kit.INNER), kit.dp(10));
        return r.lead(i, 56);
    }

    private void open(Device d) { startActivity(new Intent(this, DeviceActivity.class).putExtra("id", d.id())); }
}
