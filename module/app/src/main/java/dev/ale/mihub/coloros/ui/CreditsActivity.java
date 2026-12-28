package dev.ale.mihub.coloros.ui;

import android.text.Layout;
import android.text.SpannableString;
import android.text.style.AlignmentSpan;
import android.widget.LinearLayout;

import dev.ale.mihub.coloros.R;

/** The people, each with a small window. Below them, smaller, the projects: a tap opens their page. The licences are in CREDITS.md. */
public final class CreditsActivity extends Page {
    /** Without a link the window has no button for a page. */
    private record Person(String name, int what, String link) { }

    private record Project(String name, String part, String link) { }

    @Override protected CharSequence pageTitle() { return getString(R.string.credits); }
    @Override protected String key() { return ""; }

    @Override
    protected void build() {
        LinearLayout people = kit.card();
        for (Person p : new Person[]{
                new Person("LyqnnPro", R.string.credits_lyqnnpro, "https://github.com/LyqnnPro"),
                new Person("Youssefnoser", R.string.credits_youssefnoser, "https://github.com/Youssefnoser"),
                new Person("Achraf", R.string.credits_achraf, null)})
            kit.add(people, kit.new Row(p.name(), null).click(() -> {
                SpannableString what = new SpannableString(getString(p.what()));
                what.setSpan(new AlignmentSpan.Standard(Layout.Alignment.ALIGN_CENTER), 0, what.length(), 0);
                message(p.name(), what, R.string.ok, null, p.link() == null ? 0 : R.string.credits_page, () -> openLink(p.link()));
            }));
        content.addView(people);

        content.addView(kit.heading(R.string.credits_projects));
        LinearLayout projects = kit.card();
        for (Project p : new Project[]{
                new Project("Vector", getString(R.string.credits_framework), "https://github.com/JingMatrix/Vector"),
                new Project("libxposed", getString(R.string.credits_library), "https://github.com/libxposed"),
                new Project("Gadgetbridge", "Xiaomi", "https://gadgetbridge.org"),
                new Project("GalaxyBudsClient", "Samsung", "https://github.com/timschneeb/GalaxyBudsClient"),
                new Project("OpenFreebuds", "Huawei", "https://github.com/melianmiko/OpenFreebuds"),
                new Project("FreeBuddy", "Huawei", "https://github.com/TheLastGimbus/FreeBuddy"),
                new Project("PairFree", getString(R.string.credits_brands), "https://github.com/Omega-Destroyer/PairFree"),
                new Project("CAPod", "Apple", "https://github.com/d4rken-org/capod"),
                new Project("AppleDB", "Apple", "https://github.com/littlebyteorg/appledb")}) {
            Kit.Row r = kit.new Row(p.name(), null).value(p.part()).opens(() -> openLink(p.link()));
            r.setMinimumHeight(kit.dp(44));
            r.setPaddingRelative(r.getPaddingStart(), kit.dp(8), r.getPaddingEnd(), kit.dp(8));
            r.title.setTextSize(14);
            r.value.setTextSize(12);
            kit.add(projects, r);
        }
        content.addView(projects);
    }
}
