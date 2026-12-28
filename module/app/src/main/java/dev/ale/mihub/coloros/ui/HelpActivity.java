package dev.ale.mihub.coloros.ui;

import android.widget.LinearLayout;

import dev.ale.mihub.coloros.R;

public final class HelpActivity extends Page {
    private static final int[][] TEXTS = {{R.string.help_find_t, R.string.help_find}, {R.string.help_bridge_t, R.string.help_bridge},
            {R.string.help_private_t, R.string.help_private}, {R.string.help_steps_t, R.string.help_steps},
            {R.string.help_gone_t, R.string.help_gone},
            {R.string.help_undo_t, R.string.help_undo}, {R.string.help_licence_t, R.string.help_licence}};

    @Override protected CharSequence pageTitle() { return getString(R.string.help); }
    @Override protected String key() { return ""; }

    @Override
    protected void build() {
        for (int[] t : TEXTS) {
            LinearLayout c = kit.card();
            Kit.Row r = kit.row(t[0], t[1]);
            r.summary.setTextSize(14);
            r.summary.setLineSpacing(0, 1.18f);
            r.summary.setPadding(0, kit.dp(6), 0, kit.dp(2));
            kit.add(c, r);
            content.addView(c);
        }
    }
}
