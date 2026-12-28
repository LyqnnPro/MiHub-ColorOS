package dev.ale.mihub.coloros.ui;

import android.app.Activity;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.transition.AutoTransition;
import android.transition.TransitionManager;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import dev.ale.mihub.coloros.R;

/** A ColorOS settings page: glass buttons over a list of cards that scrolls away under a soft edge. */
abstract class Page extends Activity {
    static final String REPO = "https://github.com/LyqnnPro/MiHub-ColorOS";
    private static final int BAR = 52, FIRST_CARD = 60;

    protected Kit kit;
    protected Client client;
    protected LinearLayout content;
    private FrameLayout root;
    private TextView title;
    private String shownKey;
    private final Runnable update = this::update;
    private final Runnable onChange = () -> later(120);

    /** Fills {@link #content}. Called again only when {@link #key} changes. */
    protected abstract void build();

    protected abstract String key();

    protected abstract CharSequence pageTitle();

    protected boolean isFirstPage() { return false; }

    /** Optional round button at the end of the title bar. */
    protected View barButton() { return null; }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        kit = new Kit(this);
        client = Client.get();
        root = new FrameLayout(this);
        root.setBackgroundColor(kit.color(R.color.page));
        ScrollView scroll = new ScrollView(this);
        scroll.setId(R.id.scroll);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        content = kit.column();
        scroll.addView(content, new FrameLayout.LayoutParams(Kit.MATCH, Kit.WRAP));
        root.addView(scroll, Kit.at(Kit.MATCH, Kit.MATCH, Gravity.TOP));

        View edge = new View(this);
        int page = kit.color(R.color.page) & 0xFFFFFF;
        GradientDrawable fade = new GradientDrawable();
        fade.setOrientation(GradientDrawable.Orientation.TOP_BOTTOM);
        fade.setColors(new int[]{page | 0xFF000000, page | 0xFF000000, page | 0xB0000000, page}, new float[]{0, .8f, .9f, 1});
        edge.setBackground(fade);
        root.addView(edge, Kit.at(Kit.MATCH, 0, Gravity.TOP));

        LinearLayout bar = kit.line();
        bar.setClipToPadding(false);
        bar.setClipChildren(false);
        if (!isFirstPage()) {
            LinearLayout.LayoutParams p = Kit.size(kit.dp(40), kit.dp(40));
            p.setMarginEnd(kit.dp(10));
            bar.addView(kit.glassButton(R.drawable.ic_back, R.string.back, this::finish), p);
        }
        title = kit.text(pageTitle(), isFirstPage() ? 26 : 18, R.color.text, true);
        title.setMaxLines(1);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        title.setAccessibilityHeading(true);
        bar.addView(title, Kit.fill());
        View extra = barButton();
        if (extra != null) bar.addView(extra, Kit.size(kit.dp(40), kit.dp(40)));
        root.addView(bar, Kit.at(Kit.MATCH, kit.dp(BAR), Gravity.TOP));
        setContentView(root);

        root.setOnApplyWindowInsetsListener((v, insets) -> {
            android.graphics.Insets i = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            FrameLayout.LayoutParams b = (FrameLayout.LayoutParams) bar.getLayoutParams();
            b.topMargin = i.top;
            bar.setLayoutParams(b);
            bar.setPadding(kit.dp(16) + i.left, 0, kit.dp(16) + i.right, 0);
            edge.getLayoutParams().height = i.top + kit.dp(BAR + 14);
            edge.requestLayout();
            // Wide screens keep the cards at a comfortable width in the middle.
            int side = Math.max(0, (getResources().getDisplayMetrics().widthPixels - i.left - i.right - kit.dp(560)) / 2);
            content.setPadding(i.left + side, i.top + kit.dp(FIRST_CARD), i.right + side, i.bottom + kit.dp(28));
            return insets;
        });
        shownKey = key();
        build();
    }

    @Override
    protected void onStart() {
        super.onStart();
        client.listen(onChange);
        client.connect();
        later(0);
    }

    /** Also after the Quick Settings panel, which starts My Devices. */
    @Override
    public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus && !client.linked()) client.connect();
    }

    @Override
    protected void onStop() {
        client.forget(onChange);
        root.removeCallbacks(update);
        super.onStop();
    }

    protected final void later(long delay) {
        root.removeCallbacks(update);
        root.postDelayed(update, delay);
    }

    protected final void rebuild() {
        shownKey = null;
        later(0);
    }

    private void update() {
        String now = key();
        if (now.equals(shownKey)) return;
        shownKey = now;
        TransitionManager.beginDelayedTransition(content, new AutoTransition().setOrdering(AutoTransition.ORDERING_TOGETHER).setDuration(220));
        title.setText(pageTitle());
        content.removeAllViews();
        build();
    }

    protected final void go(Class<? extends Page> page) { startActivity(new Intent(this, page)); }

    protected final void toast(int text) { Toast.makeText(this, text, Toast.LENGTH_SHORT).show(); }

    protected final void openLink(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException e) {
            toast(R.string.no_browser);
        }
    }

    /** Installed: opens it. Missing: opens its store page. */
    protected final void openApp(String packageName) {
        Intent open = client.version(packageName) == null ? null : getPackageManager().getLaunchIntentForPackage(packageName);
        if (open == null && packageName.equals(Client.HUAWEI_HEALTH)) {
            // Not in the Play Store.
            openLink("https://consumer.huawei.com/en/mobileservices/health/");
            return;
        }
        for (Intent i : new Intent[]{open, new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + packageName)),
                new Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=" + packageName))}) {
            if (i == null) continue;
            try {
                startActivity(i);
                return;
            } catch (ActivityNotFoundException ignored) {
                // Try the next way.
            }
        }
        toast(R.string.no_store);
    }

    protected final void openMyDevices() {
        client.openMyDevices(p -> {
            try {
                if (p == null) throw new android.app.PendingIntent.CanceledException();
                p.send(this, 0, null, null, null, null, android.app.ActivityOptions.makeBasic()
                        .setPendingIntentBackgroundActivityStartMode(android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle());
            } catch (android.app.PendingIntent.CanceledException e) {
                toast(R.string.my_devices_silent);
            }
        });
    }

    /** Asks Vector to load MiHub into more apps. */
    protected final void allow(java.util.List<String> packages) {
        io.github.libxposed.service.XposedService f = client.framework;
        if (f == null) return;
        try {
            toast(R.string.allow_hint);
            f.requestScope(packages, new io.github.libxposed.service.XposedService.OnScopeEventListener() {
                @Override public void onScopeRequestApproved(java.util.List<String> approved) { runOnUiThread(() -> rebuild()); }
                @Override public void onScopeRequestFailed(String message) { runOnUiThread(() -> toast(R.string.did_not_work)); }
            });
        } catch (RuntimeException e) {
            toast(R.string.did_not_work);
        }
    }

    /** Asks first. Android lets only system apps restart the phone, so this needs root. */
    protected final void restartPhone() {
        message(R.string.step_restart, getString(R.string.restart_ask), R.string.restart_now, () -> new Thread(() -> {
            boolean allowed = true;
            try {
                // Shuts down in order, like the power menu.
                Painter.root("svc power reboot");
            } catch (java.io.IOException e) {
                allowed = false;
            } catch (InterruptedException e) {
                return;
            }
            // Still here after the waiting time: it did not work.
            android.util.Log.i("MiHubColorOS", "restart did not happen, root: " + allowed);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                String app = client.rootPackage();
                message(R.string.restart_no, getString(app == null ? R.string.restart_no_root : R.string.restart_not_allowed, client.rootApp()),
                        app == null ? R.string.ok : R.string.open_root_app, app == null ? null : () -> openApp(app));
            });
        }, "MiHubRestart").start());
    }

    /** ColorOS message card at the bottom of the screen. */
    protected final void message(int heading, CharSequence text, int button, Runnable action) {
        message(getString(heading), text, button, action, 0, null);
    }

    /** @param other a second, quieter button above the first. 0: none. */
    protected final void message(CharSequence heading, CharSequence text, int button, Runnable action, int other, Runnable otherAction) {
        Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box = kit.column();
        box.setBackground(new Smooth(kit.color(R.color.card), kit.dp(30)));
        box.setPadding(kit.dp(24), kit.dp(24), kit.dp(24), kit.dp(20));
        TextView h = kit.text(heading, 18, R.color.text, true);
        h.setGravity(Gravity.CENTER);
        h.setTextAlignment(View.TEXT_ALIGNMENT_GRAVITY);
        box.addView(h);
        TextView t = kit.text(text, 14, R.color.text_second, false);
        t.setLineSpacing(0, 1.15f);
        t.setPadding(0, kit.dp(10), 0, kit.dp(20));
        box.addView(t);
        if (other != 0) {
            t.setGravity(Gravity.CENTER);
            t.setTextAlignment(View.TEXT_ALIGNMENT_GRAVITY);
            LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(Kit.MATCH, Kit.WRAP);
            gap.bottomMargin = kit.dp(10);
            TextView quiet = kit.button(getString(other), false, () -> {
                d.dismiss();
                otherAction.run();
            });
            // As large as the main button below it.
            quiet.setTextSize(16);
            quiet.setPadding(kit.dp(28), kit.dp(11), kit.dp(28), kit.dp(11));
            box.addView(quiet, gap);
        }
        box.addView(kit.button(getString(button), true, () -> {
            d.dismiss();
            if (action != null) action.run();
        }));
        FrameLayout outer = new FrameLayout(this);
        outer.setPadding(kit.dp(12), 0, kit.dp(12), kit.dp(12));
        outer.addView(box);
        d.setContentView(outer);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0));
            w.setGravity(Gravity.BOTTOM);
            w.setLayout(Math.min(getResources().getDisplayMetrics().widthPixels, kit.dp(560)), Kit.WRAP);
            w.setDimAmount(.4f);
            w.setWindowAnimations(android.R.style.Animation_InputMethod);
        }
        d.show();
    }
}
