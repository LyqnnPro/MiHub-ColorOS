package dev.ale.mihub.coloros.ui;

import android.widget.ImageView;
import android.widget.LinearLayout;

import java.util.ArrayList;
import java.util.List;

import dev.ale.mihub.coloros.Brand;
import dev.ale.mihub.coloros.R;
import io.github.libxposed.service.XposedService;

/** The steps for someone who has never done this. Every step checks itself. */
public final class SetupActivity extends Page {
    private enum State { DONE, TODO, WAIT }
    private static final String[][] ROOTS = {{"KernelSU", "https://kernelsu.org/guide/installation.html"},
            {"KernelSU Next", "https://github.com/KernelSU-Next/KernelSU-Next"}, {"Magisk", "https://github.com/topjohnwu/Magisk"},
            {"APatch", "https://github.com/bmax121/APatch"}};

    @Override protected CharSequence pageTitle() { return getString(R.string.setup); }

    @Override
    protected String key() {
        StringBuilder s = new StringBuilder().append(client.settled).append(client.flashed()).append(client.framework != null).append(client.missingScope())
                .append(client.linked()).append(client.asleep()).append(client.outdated()).append(client.resting());
        s.append(client.rootApp()).append(otherApps());
        for (String p : new String[]{Client.MY_DEVICES, Client.FITNESS, Client.FITNESS_CHINA, Client.HOME, Client.MI_WIFI, Client.ZEPP_LIFE}) s.append(client.version(p)).append(client.hasReport(p));
        for (String p : otherApps()) s.append(client.version(p));
        return s.toString();
    }

    @Override
    protected void build() {
        if (client.basic()) {
            LinearLayout modes = kit.card();
            kit.add(modes, kit.row(R.string.mode_basic, R.string.mode_basic_sum));
            kit.add(modes, kit.row(R.string.mode_full, R.string.mode_full_sum));
            content.addView(modes);
        }
        boolean flashed = client.flashed();
        LinearLayout way = kit.card();
        kit.add(way, kit.row(flashed ? R.string.way_module : R.string.way_app, flashed ? R.string.way_module_sum : R.string.way_app_sum));
        content.addView(way);
        content.addView(kit.note(getString(R.string.setup_intro)));
        content.addView(kit.heading(R.string.steps));
        LinearLayout c = kit.card();
        String phone = client.version(Client.MY_DEVICES);
        step(c, R.string.step_phone, phone != null ? State.DONE : State.TODO,
                phone != null ? getString(R.string.step_phone_ok, phone) : getString(R.string.step_phone_no));

        // Hooks that answer prove that the framework runs, even if its own service is late.
        boolean on = client.framework != null || client.linked();
        need(c, on);
        step(c, R.string.step_module, on ? State.DONE : State.TODO, on ? getString(R.string.step_module_ok, frameworkName())
                : getString(client.settled ? R.string.step_module_no : R.string.checking));

        List<String> missing = client.missingScope();
        Kit.Row scope = step(c, R.string.step_scope, !on ? State.WAIT : missing.isEmpty() ? State.DONE : State.TODO,
                !on ? getString(R.string.step_waiting) : missing.isEmpty() ? getString(R.string.step_scope_ok) : getString(R.string.step_scope_no, names(missing)));
        if (on && !missing.isEmpty()) scope.end(kit.button(getString(R.string.allow), false, () -> allow(missing)));

        boolean runs = client.linked() && !client.outdated(), asleep = client.asleep();
        Kit.Row last = step(c, R.string.step_restart, runs ? State.DONE : on && missing.isEmpty() && client.settled ? State.TODO : State.WAIT,
                getString(runs ? R.string.step_restart_ok : !on || !missing.isEmpty() ? R.string.step_waiting
                        : asleep ? R.string.state_asleep : client.settled ? R.string.step_restart_no : R.string.checking));
        if (asleep) last.end(kit.button(getString(R.string.wake), false, client::wake));
        else if (!runs && client.settled && client.rootApp() != null) last.end(kit.button(getString(R.string.restart), false, this::restartPhone));
        content.addView(c);

        List<String> resting = client.resting();
        if (!resting.isEmpty()) {
            content.addView(kit.heading(R.string.paused));
            LinearLayout p = kit.card();
            for (String process : resting)
                kit.add(p, kit.new Row(name(process.split(":")[0]), getString(R.string.paused_sum))
                        .end(kit.button(getString(R.string.retry), false, () -> client.retry(process))));
            content.addView(p);
        }

        content.addView(kit.heading(R.string.apps));
        LinearLayout apps = kit.card();
        boolean china = client.version(Client.FITNESS) == null && client.version(Client.FITNESS_CHINA) != null;
        app(apps, R.string.app_fitness, R.string.app_fitness_for, china ? Client.FITNESS_CHINA : Client.FITNESS);
        app(apps, R.string.app_home, R.string.app_home_for, Client.HOME);
        app(apps, R.string.app_mi_wifi, R.string.app_mi_wifi_for, Client.MI_WIFI);
        app(apps, R.string.app_zepp, R.string.app_zepp_for, Client.ZEPP_LIFE);
        content.addView(apps);
        content.addView(kit.note(getString(R.string.apps_note)));

        List<String> others = otherApps();
        if (others.isEmpty()) return;
        content.addView(kit.heading(R.string.apps_other));
        LinearLayout more = kit.card();
        for (String p : others) app(more, appName(p), R.string.app_fitness_for, p);
        content.addView(more);
    }

    /** What has to be on the phone before MiHub can be switched on, each with the page of its maker. Done parts take one line. */
    private void need(LinearLayout c, boolean on) {
        String root = client.rootApp();
        if (!on && client.flashed()) {
            step(c, R.string.need_all, client.settled ? State.TODO : State.WAIT, getString(client.settled ? R.string.need_module : R.string.checking));
            return;
        }
        if (on) {
            step(c, R.string.need_all, State.DONE, root == null ? frameworkName() : root + ", " + frameworkName());
            return;
        }
        step(c, R.string.need_root, root != null ? State.DONE : State.TODO, root != null ? getString(R.string.need_found, root) : getString(R.string.need_root_no));
        if (root == null) for (String[] r : ROOTS) kit.add(c, kit.new Row(r[0], r[1].replace("https://", "")).opens(() -> openLink(r[1])), 54);
        boolean magisk = "Magisk".equals(root);
        State then = root != null && client.settled ? State.TODO : State.WAIT;
        step(c, R.string.need_zygisk, then, getString(magisk ? R.string.need_zygisk_magisk : R.string.need_zygisk_sum))
                .end(kit.button(getString(R.string.get), false, () -> openLink("https://github.com/Dr-TSNG/ZygiskNext/releases/latest")));
        step(c, R.string.need_vector, then, getString(R.string.need_vector_sum))
                .end(kit.button(getString(R.string.get), false, () -> openLink("https://github.com/JingMatrix/Vector/releases/latest")));
    }

    /** Apps of the makers whose watches and bands are paired here. Nobody needs to see the others. */
    private List<String> otherApps() {
        List<String> out = new ArrayList<>();
        for (Device d : client.devices) {
            if (d.brand() == null || d.brand() == Brand.XIAOMI || !d.kind().isWearable()) continue;
            for (String p : d.brand().wearApps) if (!out.contains(p)) out.add(p);
        }
        return out;
    }

    static int appName(String p) {
        return switch (p) {
            case Client.HOME -> R.string.app_home;
            case Client.MI_WIFI -> R.string.app_mi_wifi;
            case "com.samsung.android.app.watchmanager" -> R.string.app_samsung;
            case Client.HUAWEI_HEALTH -> R.string.app_huawei;
            case "com.hihonor.health" -> R.string.app_honor;
            case "com.huami.watch.hmwatchmanager" -> R.string.app_amazfit;
            case "com.garmin.android.apps.connectmobile" -> R.string.app_garmin;
            case "com.google.android.apps.wear.companion" -> R.string.app_google;
            case "com.fitbit.FitbitMobile" -> R.string.app_fitbit;
            default -> R.string.app_fitness;
        };
    }

    private String frameworkName() {
        XposedService f = client.framework;
        try {
            return f == null ? "Vector" : f.getFrameworkName() + " " + f.getFrameworkVersion().split(" ")[0];
        } catch (RuntimeException e) {
            return "Vector";
        }
    }

    private Kit.Row step(LinearLayout card, int title, State state, String text) {
        ImageView i = new ImageView(this);
        i.setImageResource(switch (state) {
            case DONE -> R.drawable.ic_done;
            case TODO -> R.drawable.ic_todo;
            case WAIT -> R.drawable.ic_wait;
        });
        Kit.Row r = kit.new Row(getString(title), text).lead(i, 24);
        kit.add(card, r, 54);
        return r;
    }

    private void app(LinearLayout card, int title, int use, String packageName) {
        boolean there = client.version(packageName) != null;
        kit.add(card, kit.row(title, use).end(kit.button(getString(there ? R.string.open : R.string.get), false, () -> openApp(packageName))));
        if (!there || !Client.SCOPE.contains(packageName) || !client.linked()) return;
        boolean linked = client.hasReport(packageName);
        ImageView i = new ImageView(this);
        i.setImageResource(linked ? R.drawable.ic_done : R.drawable.ic_todo);
        Kit.Row r = kit.row(linked ? R.string.app_linked : R.string.app_silent, linked ? 0 : R.string.app_silent_sum).lead(i, 24);
        kit.add(card, linked ? r : r.opens(() -> details(packageName)), 54);
    }

    /** The system page of the app, where ColorOS keeps "auto launch". */
    private void details(String packageName) {
        try {
            startActivity(new android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.fromParts("package", packageName, null)));
        } catch (android.content.ActivityNotFoundException e) {
            toast(R.string.did_not_work);
        }
    }

    private String names(List<String> packages) {
        List<String> out = new ArrayList<>();
        for (String p : packages) out.add(name(p));
        return String.join(", ", out);
    }

    private String name(String p) {
        return switch (p) {
            case Client.MY_DEVICES -> getString(R.string.app_mydevices);
            case Client.BLUETOOTH -> getString(R.string.app_bluetooth);
            case Client.FITNESS, Client.FITNESS_CHINA -> getString(R.string.app_fitness);
            case Client.HOME -> getString(R.string.app_home);
            case Client.MI_WIFI -> getString(R.string.app_mi_wifi);
            case Client.SHELF -> getString(R.string.app_shelf);
            default -> p;
        };
    }
}
