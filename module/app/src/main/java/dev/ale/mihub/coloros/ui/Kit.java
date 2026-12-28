package dev.ale.mihub.coloros.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import dev.ale.mihub.coloros.R;

/** The parts every page is built from, in the sizes of the ColorOS 17 Settings app. */
final class Kit {
    static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT, WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;
    static final Typeface MEDIUM = Typeface.create(Typeface.DEFAULT, 500, false);
    static final PathInterpolator EASE = new PathInterpolator(.3f, 0, .1f, 1);
    /** Side margin of cards, and the inner margin of their content. */
    static final int MARGIN = 16, INNER = 16;

    final Context context;
    private final float density;

    Kit(Context context) {
        this.context = context;
        density = context.getResources().getDisplayMetrics().density;
    }

    int dp(float v) { return Math.round(v * density); }

    int color(int id) { return context.getColor(id); }

    TextView text(CharSequence value, float sp, int colorId, boolean medium) {
        TextView t = new TextView(context);
        t.setText(value);
        t.setTextSize(sp);
        t.setTextColor(color(colorId));
        t.setTypeface(medium ? MEDIUM : Typeface.DEFAULT);
        t.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        return t;
    }

    static LinearLayout.LayoutParams size(int w, int h) { return new LinearLayout.LayoutParams(w, h); }

    static LinearLayout.LayoutParams fill() { return new LinearLayout.LayoutParams(0, WRAP, 1); }

    LinearLayout column() {
        LinearLayout l = new LinearLayout(context);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    LinearLayout line() {
        LinearLayout l = new LinearLayout(context);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    /** White group with smooth corners. Rows inside it get dividers from {@link #add}. */
    LinearLayout card() {
        LinearLayout l = column();
        l.setBackground(new Smooth(color(R.color.card), dp(24)));
        l.setClipToOutline(true);
        LinearLayout.LayoutParams p = size(MATCH, WRAP);
        p.setMargins(dp(MARGIN), 0, dp(MARGIN), dp(16));
        l.setLayoutParams(p);
        return l;
    }

    /** Small grey heading above a card. */
    TextView heading(int text) {
        TextView t = text(context.getString(text), 13, R.color.text_second, false);
        t.setPadding(dp(MARGIN + INNER), dp(6), dp(MARGIN + INNER), dp(9));
        t.setAccessibilityHeading(true);
        return t;
    }

    TextView note(CharSequence text) {
        TextView t = text(text, 13, R.color.text_second, false);
        t.setLineSpacing(0, 1.12f);
        t.setPadding(dp(MARGIN + INNER), 0, dp(MARGIN + INNER), dp(18));
        return t;
    }

    void add(LinearLayout card, View row, float dividerStart) {
        if (card.getChildCount() > 0) {
            View d = new View(context);
            d.setBackgroundColor(color(R.color.divider));
            LinearLayout.LayoutParams p = size(MATCH, Math.max(1, dp(.33f)));
            p.setMarginStart(dp(dividerStart));
            p.setMarginEnd(dp(INNER));
            card.addView(d, p);
        }
        card.addView(row);
    }

    void add(LinearLayout card, View row) { add(card, row, INNER); }

    final class Row extends LinearLayout {
        final TextView title, summary, value;
        final LinearLayout texts;

        Row(CharSequence titleText, CharSequence summaryText) {
            super(Kit.this.context);
            setGravity(Gravity.CENTER_VERTICAL);
            setMinimumHeight(dp(56));
            setPaddingRelative(dp(INNER), dp(12), dp(INNER), dp(12));
            texts = column();
            title = text(titleText, 16, R.color.text, true);
            summary = text(summaryText, 13, R.color.text_second, false);
            summary.setPadding(0, dp(2), 0, 0);
            summary.setVisibility(TextUtils.isEmpty(summaryText) ? GONE : VISIBLE);
            texts.addView(title);
            texts.addView(summary);
            addView(texts, fill());
            value = text("", 14, R.color.text_value, false);
            value.setGravity(Gravity.END);
            value.setMaxLines(2);
            value.setPaddingRelative(dp(12), 0, 0, 0);
        }

        Row value(CharSequence v) {
            if (value.getParent() == null) addView(value, size(WRAP, WRAP));
            value.setMaxWidth(dp(190));
            value.setText(v);
            return this;
        }

        Row lead(View v, int sizeDp) {
            LinearLayout.LayoutParams p = size(dp(sizeDp), dp(sizeDp));
            p.setMarginEnd(dp(14));
            addView(v, 0, p);
            return this;
        }

        Row end(View v) {
            LinearLayout.LayoutParams p = size(WRAP, WRAP);
            p.setMarginStart(dp(12));
            addView(v, p);
            return this;
        }

        /** Arrow at the end, pressed colour and click sound, like every row that opens something. */
        Row opens(Runnable action) {
            ImageView arrow = new ImageView(Kit.this.context);
            arrow.setImageResource(R.drawable.ic_chevron);
            LinearLayout.LayoutParams p = size(dp(16), dp(16));
            p.setMarginStart(dp(6));
            addView(arrow, p);
            return click(action);
        }

        Row click(Runnable action) {
            setBackground(pressed());
            setOnClickListener(v -> { if (action != null) action.run(); });
            return this;
        }
    }

    Row row(int title, int summary) {
        return new Row(context.getString(title), summary == 0 ? null : context.getString(summary));
    }

    private Drawable pressed() {
        StateListDrawable s = new StateListDrawable();
        s.setEnterFadeDuration(60);
        s.setExitFadeDuration(220);
        s.addState(new int[]{android.R.attr.state_pressed}, new ColorDrawable(color(R.color.card_pressed)));
        s.addState(new int[0], new ColorDrawable(0));
        return s;
    }

    /** Round glass button of the ColorOS 17 title bar. */
    ImageView glassButton(int icon, int label, Runnable action) {
        ImageView b = new ImageView(context);
        b.setImageResource(icon);
        b.setContentDescription(context.getString(label));
        b.setScaleType(ImageView.ScaleType.CENTER);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color(R.color.glass));
        g.setStroke(dp(1), color(R.color.glass_edge));
        b.setBackground(g);
        b.setElevation(dp(8));
        b.setOutlineAmbientShadowColor(0x22000000);
        b.setOutlineSpotShadowColor(0x33000000);
        b.setOnClickListener(v -> { if (action != null) action.run(); });
        springy(b, .92f);
        return b;
    }

    /** Pill button. Filled for the one main action, soft for others. */
    TextView button(CharSequence label, boolean filled, Runnable action) {
        TextView t = text(label, filled ? 16 : 14, R.color.accent, true);
        if (filled) t.setTextColor(0xFFFFFFFF);
        t.setGravity(Gravity.CENTER);
        t.setTextAlignment(View.TEXT_ALIGNMENT_GRAVITY);
        int accent = color(R.color.accent);
        t.setBackground(new Smooth(filled ? accent : (accent & 0xFFFFFF) | 0x1F000000, dp(60)));
        t.setPadding(dp(filled ? 28 : 16), dp(filled ? 11 : 7), dp(filled ? 28 : 16), dp(filled ? 11 : 7));
        t.setOnClickListener(v -> { if (action != null) action.run(); });
        springy(t, .95f);
        return t;
    }

    /** Shrinks a little under the finger, like ColorOS cards and buttons. */
    static void springy(View v, float to) {
        v.setOnTouchListener((view, e) -> {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) view.animate().scaleX(to).scaleY(to).setDuration(180).setInterpolator(EASE);
            else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL)
                view.animate().scaleX(1).scaleY(1).setDuration(320).setInterpolator(EASE);
            return false;
        });
    }

    void clipSmooth(View v, float cornerDp) {
        v.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline o) {
                android.graphics.Path p = new android.graphics.Path();
                Smooth.shape(p, 0, 0, view.getWidth(), view.getHeight(), dp(cornerDp));
                o.setPath(p);
            }
        });
        v.setClipToOutline(true);
    }

    static ColorStateList solid(int c) { return ColorStateList.valueOf(c); }

    static FrameLayout.LayoutParams at(int w, int h, int gravity) { return new FrameLayout.LayoutParams(w, h, gravity); }
}
