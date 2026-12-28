package dev.ale.mihub.coloros.ui;

import android.content.Intent;
import android.widget.LinearLayout;
import android.widget.TextView;

import dev.ale.mihub.coloros.R;

public final class ReportActivity extends Page {
    @Override protected CharSequence pageTitle() { return getString(R.string.report); }
    @Override protected String key() { return client.report(); }

    @Override
    protected void build() {
        content.addView(kit.note(getString(R.string.report_intro)));
        String text = client.report();
        TextView share = kit.button(getString(R.string.share), true, () -> startActivity(Intent.createChooser(
                new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null)));
        LinearLayout.LayoutParams p = Kit.size(Kit.MATCH, Kit.WRAP);
        p.setMargins(kit.dp(16), 0, kit.dp(16), kit.dp(16));
        content.addView(share, p);
        LinearLayout c = kit.card();
        TextView t = kit.text(text, 12, R.color.text_second, false);
        t.setTypeface(android.graphics.Typeface.MONOSPACE);
        t.setTextIsSelectable(true);
        t.setPadding(kit.dp(16), kit.dp(16), kit.dp(16), kit.dp(16));
        c.addView(t);
        content.addView(c);
    }
}
