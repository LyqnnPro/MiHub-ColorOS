package dev.ale.mihub.coloros.ui;

import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import dev.ale.mihub.coloros.R;

/** The colours a device from Apple was sold in, as pictures to pick from. Asks for the model first if the device did not say it. */
public final class FinishActivity extends Page {
    private static final int COLUMNS = 2;

    private String busy;
    private boolean offline, choosing;

    private Device device() {
        String id = getIntent().getStringExtra("id");
        return id == null ? null : client.device(id);
    }

    @Override protected CharSequence pageTitle() {
        AppleModel m = Finishes.model(this, device());
        return m == null || choosing ? getString(R.string.apple_model) : m.name();
    }

    @Override protected String key() {
        Device d = device();
        AppleModel m = Finishes.model(this, d);
        return (d == null) + "|" + (m == null ? 0 : m.number()) + "|" + Finishes.chosen(this, d) + busy + offline + choosing;
    }

    @Override
    protected void build() {
        Device d = device();
        if (d == null) {
            LinearLayout c = kit.card();
            kit.add(c, client.settled ? kit.row(R.string.gone, R.string.gone_sum) : kit.row(R.string.state_search, 0));
            content.addView(c);
            return;
        }
        AppleModel m = Finishes.model(this, d);
        if (m == null || choosing) {
            models(d);
            return;
        }
        content.addView(kit.note(getString(offline ? R.string.finish_offline : R.string.finish_intro)));
        AppleModel.Finish now = Finishes.chosen(this, d);
        LinearLayout line = null;
        for (int i = 0; i < m.colors().size(); i++) {
            if (i % COLUMNS == 0) {
                line = new LinearLayout(this);
                line.setPadding(kit.dp(14), 0, kit.dp(14), 0);
                content.addView(line, Kit.size(Kit.MATCH, Kit.WRAP));
            }
            AppleModel.Finish f = m.colors().get(i);
            line.addView(tile(d, m, f, f.equals(now)), new LinearLayout.LayoutParams(0, Kit.WRAP, 1));
        }
        if (line != null && line.getChildCount() < COLUMNS) line.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));

        LinearLayout c = kit.card();
        if (now != null) kit.add(c, kit.row(R.string.picture_default, 0).click(() -> {
            Finishes.clear(this, d.id());
            changed(d);
        }));
        kit.add(c, kit.row(R.string.apple_model_change, R.string.apple_model_change_sum).opens(() -> {
            choosing = true;
            rebuild();
        }));
        if (Finishes.modelChosen(this, d)) kit.add(c, kit.row(R.string.apple_model_reported, 0).click(() -> setModel(d, 0)));
        content.addView(c);
    }

    private void models(Device d) {
        content.addView(kit.note(getString(R.string.apple_model_intro)));
        LinearLayout c = kit.card();
        String last = "";
        for (AppleModel m : AppleModel.all().stream().sorted(java.util.Comparator.comparing(AppleModel::name)).toList()) {
            if (m.name().equals(last)) continue;
            last = m.name();
            kit.add(c, kit.new Row(m.name(), null).opens(() -> setModel(d, m.number())));
        }
        content.addView(c);
    }

    /** The pictures of another model do not fit, so the colour is asked for again. */
    private void setModel(Device d, int number) {
        choosing = false;
        Finishes.forgetColor(this, d.id());
        client.appleModel(d, number);
        changed(d);
    }

    private View tile(Device d, AppleModel m, AppleModel.Finish f, boolean chosen) {
        FrameLayout outer = new FrameLayout(this);
        outer.setPadding(kit.dp(5), kit.dp(5), kit.dp(5), kit.dp(5));
        LinearLayout t = kit.column();
        t.setGravity(Gravity.CENTER_HORIZONTAL);
        t.setPadding(kit.dp(14), kit.dp(18), kit.dp(14), kit.dp(14));
        t.setBackground(new Smooth(kit.color(R.color.card), kit.dp(24)));
        ImageView picture = new ImageView(this);
        picture.setScaleType(ImageView.ScaleType.FIT_CENTER);
        // The colour itself stands in until its picture is there.
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(f.color());
        dot.setStroke(kit.dp(1), kit.color(R.color.divider));
        dot.setSize(kit.dp(44), kit.dp(44));
        picture.setImageDrawable(dot);
        picture.setPadding(kit.dp(40), kit.dp(40), kit.dp(40), kit.dp(40));
        t.addView(picture, Kit.size(Kit.MATCH, kit.dp(128)));
        Finishes.preview(getApplicationContext(), m, f, b -> {
            if (b == null) {
                if (!offline && !isFinishing()) {
                    offline = true;
                    rebuild();
                }
                return;
            }
            picture.setPadding(0, 0, 0, 0);
            picture.setImageBitmap(b);
        });
        TextView name = kit.text(f.label(this), 15, chosen ? R.color.accent : R.color.text, true);
        name.setGravity(Gravity.CENTER);
        name.setTextAlignment(View.TEXT_ALIGNMENT_GRAVITY);
        name.setPadding(0, kit.dp(12), 0, 0);
        t.addView(name, Kit.size(Kit.MATCH, Kit.WRAP));
        String state = f.id().equals(busy) ? getString(R.string.finish_loading) : chosen ? getString(R.string.finish_chosen)
                : f.id().equals(d.finish()) ? getString(R.string.finish_detected)
                : f.equals(Finishes.named(m, d.name())) ? getString(R.string.finish_named) : " ";
        TextView s = kit.text(state, 12, R.color.text_second, false);
        s.setGravity(Gravity.CENTER);
        s.setTextAlignment(View.TEXT_ALIGNMENT_GRAVITY);
        t.addView(s, Kit.size(Kit.MATCH, Kit.WRAP));
        t.setContentDescription(f.label(this) + " " + state.trim());
        t.setSelected(chosen);
        t.setOnClickListener(v -> pick(d, m, f));
        Kit.springy(t, .96f);
        outer.addView(t, new FrameLayout.LayoutParams(Kit.MATCH, Kit.WRAP));
        return outer;
    }

    private void pick(Device d, AppleModel m, AppleModel.Finish f) {
        if (busy != null) return;
        busy = f.id();
        rebuild();
        Finishes.choose(getApplicationContext(), d.id(), m, f, ok -> {
            busy = null;
            if (ok) {
                // A file picked by hand would hide the colour just chosen.
                OwnPicture.delete(this, d.id());
                changed(d);
            } else {
                toast(R.string.finish_failed);
                rebuild();
            }
        });
    }

    private void changed(Device d) {
        client.forgetPicture(d.id());
        client.dress(d);
        rebuild();
    }
}
