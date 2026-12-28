package dev.ale.mihub.coloros.ui;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.bluetooth.BluetoothDevice;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import dev.ale.mihub.coloros.R;
import dev.ale.mihub.coloros.buds.OverEar;
import dev.ale.mihub.coloros.recorder.Finder;
import dev.ale.mihub.coloros.recorder.Recorder;
import dev.ale.mihub.coloros.recorder.Report;
import dev.ale.mihub.coloros.recorder.Scrub;

/** The whole app: choose the accessory, record, read, share. */
@SuppressLint("MissingPermission")
public final class RecorderActivity extends Activity {
    private static final String[] NEEDED = {Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN};
    private static final String ASKED = "asked", CREDIT = "credit", GITHUB = "github";

    private final Recorder recorder = Recorder.get();
    private Kit kit;
    private LinearLayout content;
    private ScrollView scroll;
    private TextView live;
    private Kit.Row status;
    private BluetoothDevice chosen;
    private Recorder.State shown;
    private final Finder finder = new Finder();
    /** Null: not looked yet. */
    private List<Finder.Found> found;
    private boolean scanning;
    private boolean asked;
    /** What the tester wrote for the credits: the name is needed, GitHub is not. */
    private String credit = "", github = "";

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        kit = new Kit(this);
        asked = state != null && state.getBoolean(ASKED);
        if (state != null) {
            credit = state.getString(CREDIT, "");
            github = state.getString(GITHUB, "");
        }
        content = kit.column();
        scroll = new ScrollView(this);
        scroll.setBackgroundColor(kit.color(R.color.page));
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(content, new FrameLayout.LayoutParams(Kit.MATCH, Kit.WRAP));
        // The frame keeps scrolled text from running under the clock.
        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(kit.color(R.color.page));
        frame.addView(scroll);
        setContentView(frame);
        frame.setOnApplyWindowInsetsListener((v, insets) -> {
            android.graphics.Insets i = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
            int side = Math.max(0, (getResources().getDisplayMetrics().widthPixels - i.left - i.right - kit.dp(560)) / 2);
            frame.setPadding(0, i.top, 0, 0);
            scroll.setPadding(i.left + side, kit.dp(12), i.right + side, i.bottom + kit.dp(28));
            return insets;
        });
        build();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean(ASKED, asked);
        out.putString(CREDIT, credit);
        out.putString(GITHUB, github);
    }

    @Override
    protected void onResume() {
        super.onResume();
        recorder.listen(this::news);
        // Permission, Bluetooth or the pairing may have changed outside.
        if (recorder.state() == Recorder.State.IDLE && chosen == null) build();
        else news();
    }

    @Override
    protected void onPause() {
        recorder.listen(null);
        super.onPause();
    }

    /** Never listens unseen: leaving the app or locking the phone ends the recording. What was seen so far stays readable. */
    @Override
    protected void onStop() {
        if (!isChangingConfigurations()) {
            recorder.stop();
            finder.cancel();
            scanning = false;
        }
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        if (isFinishing()) recorder.reset();
        super.onDestroy();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] names, int[] results) {
        super.onRequestPermissionsResult(code, names, results);
        build();
    }

    private void news() {
        if (recorder.state() != shown) build();
        else if (live != null && recorder.report() != null) {
            live.setText(recorder.report().last());
            status.value(String.valueOf(recorder.report().size()));
        }
    }

    private void build() {
        shown = recorder.state();
        content.removeAllViews();
        live = null;
        scroll.scrollTo(0, 0);
        boolean running = shown == Recorder.State.PROBING || shown == Recorder.State.LISTENING;
        if (running) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        TextView title = kit.text(getString(R.string.rec_app), 26, R.color.text, true);
        title.setPadding(kit.dp(Kit.MARGIN), 0, kit.dp(Kit.MARGIN), kit.dp(16));
        title.setAccessibilityHeading(true);
        content.addView(title);
        switch (shown) {
            case PROBING -> probing();
            case LISTENING -> listening();
            case DONE -> review();
            default -> {
                if (!allowed()) welcome();
                else if (chosen == null) choose();
                else prepare();
            }
        }
    }

    private boolean allowed() {
        for (String p : NEEDED) if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) return false;
        return true;
    }

    private void welcome() {
        content.addView(kit.note(getString(R.string.rec_what_text)));
        safety();
        content.addView(kit.note(getString(R.string.rec_allow_text)));
        action(R.string.rec_allow, () -> {
            boolean again = false;
            for (String p : NEEDED) again |= shouldShowRequestPermissionRationale(p);
            // Android stays silent after two refusals. Then only its settings page helps.
            if (asked && !again) startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", getPackageName(), null)));
            else requestPermissions(NEEDED, 1);
            asked = true;
        });
    }

    /** Stays visible after the permission is given: this is what careful people look for. */
    private void safety() {
        content.addView(kit.heading(R.string.rec_safe));
        LinearLayout c = kit.card();
        int[][] rows = {{R.string.rec_safe_net, R.string.rec_safe_net_text}, {R.string.rec_safe_private, R.string.rec_safe_private_text},
                {R.string.rec_safe_change, R.string.rec_safe_change_text}, {R.string.rec_safe_hide, R.string.rec_safe_hide_text}};
        for (int[] r : rows) kit.add(c, kit.row(r[0], r[1]));
        kit.add(c, kit.row(R.string.rec_safe_check, R.string.rec_safe_check_text)
                .opens(() -> startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", getPackageName(), null)))));
        content.addView(c);
    }

    private void choose() {
        if (scanning) {
            LinearLayout c = kit.card();
            ProgressBar p = new ProgressBar(this);
            p.setIndeterminateTintList(Kit.solid(kit.color(R.color.accent)));
            kit.add(c, kit.row(R.string.rec_scanning, R.string.rec_scanning_text).lead(p, 28));
            content.addView(c);
        } else if (found == null) {
            content.addView(kit.note(getString(R.string.rec_what_text)));
            action(R.string.rec_scan, this::scan);
        } else {
            content.addView(kit.heading(R.string.rec_choose));
            LinearLayout c = kit.card();
            for (Finder.Found f : found) {
                BluetoothDevice d = f.device();
                String name = d.getAlias() != null ? d.getAlias() : d.getName();
                int place = switch (f.place()) {
                    case CONNECTED -> R.string.rec_connected;
                    case NEARBY -> R.string.rec_nearby;
                    case PAIRED -> R.string.rec_paired;
                };
                kit.add(c, kit.new Row(name == null ? getString(R.string.rec_no_name) : name, getString(place)).opens(() -> {
                    chosen = d;
                    build();
                }));
            }
            if (found.isEmpty()) kit.add(c, kit.row(R.string.rec_none, R.string.rec_none_text)
                    .opens(() -> startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS))));
            content.addView(c);
            content.addView(kit.note(getString(R.string.rec_choose_note)));
            second(R.string.rec_scan_again, this::scan);
        }
        safety();
    }

    private void scan() {
        scanning = true;
        found = null;
        finder.start(this, all -> {
            scanning = false;
            found = all;
            build();
        });
        build();
    }

    private void prepare() {
        content.addView(kit.heading(R.string.rec_model));
        EditText model = field(R.string.rec_model_hint);
        model.setText(Scrub.model(chosen.getName()));
        content.addView(kit.note(getString(R.string.rec_model_note)));
        content.addView(kit.heading(R.string.rec_before));
        LinearLayout c = kit.card();
        kit.add(c, kit.row(R.string.rec_before_1, R.string.rec_before_1_text));
        kit.add(c, kit.row(R.string.rec_before_2, R.string.rec_before_2_text));
        content.addView(c);
        action(R.string.rec_start, () -> {
            String m = model.getText().toString().trim();
            if (m.isEmpty()) toast(R.string.rec_model_missing);
            else recorder.start(this, chosen, m);
        });
        second(R.string.rec_other, () -> {
            chosen = null;
            build();
        });
    }

    private boolean warned;

    private void statusCard(int text, int summary) {
        LinearLayout c = kit.card();
        status = kit.row(text, summary);
        status.value(String.valueOf(recorder.report().size()));
        kit.add(c, status);
        live = kit.text(recorder.report().last(), 12, R.color.text_second, false);
        live.setTypeface(android.graphics.Typeface.MONOSPACE);
        live.setLines(3);
        live.setPadding(kit.dp(Kit.INNER), kit.dp(10), kit.dp(Kit.INNER), kit.dp(12));
        kit.add(c, live);
        content.addView(c);
    }

    private void probing() {
        content.addView(kit.heading(R.string.rec_step_1));
        statusCard(R.string.rec_probing, R.string.rec_probing_text);
        second(R.string.rec_stop, recorder::stop);
    }

    private void listening() {
        warned = false;
        content.addView(kit.heading(R.string.rec_step_2));
        statusCard(R.string.rec_listening, R.string.rec_listening_text);
        if (recorder.isRefused()) {
            LinearLayout w = kit.card();
            Kit.Row r = kit.row(R.string.rec_refused, R.string.rec_refused_text);
            r.title.setTextColor(kit.color(R.color.warn));
            kit.add(w, r);
            content.addView(w);
            second(R.string.rec_again, recorder::reset);
        }
        content.addView(kit.heading(R.string.rec_do));
        LinearLayout c = kit.card();
        int[] steps = recorder.isAudio() && OverEar.is(recorder.model()) ? new int[]{R.string.rec_take_off, R.string.rec_put_on, R.string.rec_noise, R.string.rec_charger_on, R.string.rec_charger_off}
                : recorder.isAudio() ? new int[]{R.string.rec_case_close, R.string.rec_case_open, R.string.rec_left_out, R.string.rec_right_out, R.string.rec_left_in, R.string.rec_right_in,
                R.string.rec_noise} : new int[]{R.string.rec_take_off, R.string.rec_put_on, R.string.rec_charger_on, R.string.rec_charger_off};
        for (int s : steps) {
            Kit.Row r = kit.row(s, 0);
            r.end(kit.button(getString(R.string.rec_did), false, () -> {
                // English, whatever the language of the phone.
                recorder.mark(getResources().getResourceEntryName(s).substring("rec_".length()).replace('_', ' '));
                r.title.setTextColor(kit.color(R.color.good));
            }));
            kit.add(c, r);
        }
        content.addView(c);
        content.addView(kit.note(getString(R.string.rec_do_note)));
        content.addView(kit.heading(R.string.rec_battery));
        EditText battery = field(R.string.rec_battery_hint);
        battery.setImeOptions(EditorInfo.IME_ACTION_DONE);
        Runnable save = () -> {
            String t = battery.getText().toString().trim();
            if (t.isEmpty()) return;
            recorder.mark("tester sees: " + t);
            battery.setText("");
            toast(R.string.rec_noted);
        };
        battery.setOnEditorActionListener((v, id, e) -> {
            save.run();
            return false;
        });
        content.addView(kit.note(getString(R.string.rec_battery_note)));
        action(R.string.rec_finish, () -> {
            save.run();
            // A report without steps says little. Asks once, then lets go.
            if (!recorder.report().isMarked() && !warned) {
                warned = true;
                toast(R.string.rec_no_steps);
            } else recorder.stop();
        });
    }

    private void review() {
        content.addView(kit.heading(R.string.rec_step_3));
        content.addView(kit.note(getString(R.string.rec_review_note)));
        content.addView(kit.heading(R.string.rec_credit));
        EditText name = field(R.string.rec_credit_hint);
        name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(40)});
        name.setImeOptions(EditorInfo.IME_ACTION_NEXT);
        name.setText(credit);
        EditText page = field(R.string.rec_github_hint);
        page.setFilters(new InputFilter[]{new InputFilter.LengthFilter(160)});
        page.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        page.setImeOptions(EditorInfo.IME_ACTION_DONE);
        page.setText(github);
        content.addView(kit.note(getString(R.string.rec_credit_note)));
        action(R.string.rec_share, () -> {
            if (Report.credit(credit).isEmpty()) {
                toast(R.string.rec_credit_missing);
                name.requestFocus();
            } else if (Report.github(github) == null) {
                toast(R.string.rec_github_wrong);
                page.requestFocus();
            } else share(credits() + "\n");
        });
        second(R.string.rec_again, () -> {
            chosen = null;
            found = null;
            recorder.reset();
        });
        LinearLayout c = kit.card();
        // The report on the screen is the report in the file, with the name.
        TextView first = kit.text("", 11, R.color.text, false);
        first.setTypeface(android.graphics.Typeface.MONOSPACE);
        first.setPadding(kit.dp(Kit.INNER), kit.dp(14), kit.dp(Kit.INNER), 0);
        c.addView(first);
        Runnable show = () -> {
            first.setText(credits());
            first.setVisibility(first.length() == 0 ? View.GONE : View.VISIBLE);
        };
        show.run();
        TextWatcher typed = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
            @Override public void afterTextChanged(Editable s) {
                credit = name.getText().toString();
                github = page.getText().toString();
                show.run();
            }
        };
        name.addTextChangedListener(typed);
        page.addTextChangedListener(typed);
        // Long reports in pieces: one huge text makes scrolling slow.
        String[] lines = recorder.report().text().split("\n");
        for (int i = 0; i < lines.length; i += 40) {
            TextView t = kit.text(String.join("\n", java.util.Arrays.copyOfRange(lines, i, Math.min(lines.length, i + 40))), 11, R.color.text, false);
            t.setTypeface(android.graphics.Typeface.MONOSPACE);
            t.setTextIsSelectable(true);
            t.setPadding(kit.dp(Kit.INNER), kit.dp(i == 0 ? 14 : 0), kit.dp(Kit.INNER), i + 40 >= lines.length ? kit.dp(14) : 0);
            c.addView(t);
        }
        content.addView(c);
    }

    /** The first lines of the file. */
    private String credits() {
        String who = Report.credit(credit), where = Report.github(github);
        return where == null || where.isEmpty() ? who : who.isEmpty() ? "GitHub: " + where : who + "\nGitHub: " + where;
    }

    private void share(String credits) {
        String name = "MiHub-Recorder-" + recorder.model().replaceAll("[^A-Za-z0-9]+", "-") + "-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(new Date()) + ".txt";
        ContentValues v = new ContentValues();
        v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
        v.put(MediaStore.MediaColumns.MIME_TYPE, "text/plain");
        Uri file = null;
        try {
            file = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            if (file == null) throw new IOException("no place");
            try (OutputStream out = getContentResolver().openOutputStream(file)) {
                if (out == null) throw new IOException("no stream");
                out.write((credits + recorder.report().text()).getBytes(StandardCharsets.UTF_8));
            }
        } catch (IOException | RuntimeException e) {
            if (file != null) getContentResolver().delete(file, null, null);
            toast(R.string.rec_not_saved);
            return;
        }
        toast(R.string.rec_saved);
        Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, file).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        i.setClipData(android.content.ClipData.newRawUri(name, file));
        startActivity(Intent.createChooser(i, null));
    }

    private EditText field(int hint) {
        LinearLayout c = kit.card();
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setTextSize(16);
        e.setTextColor(kit.color(R.color.text));
        e.setHintTextColor(kit.color(R.color.text_value));
        e.setBackground(null);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        e.setPadding(kit.dp(Kit.INNER), kit.dp(16), kit.dp(Kit.INNER), kit.dp(16));
        c.addView(e, Kit.size(Kit.MATCH, Kit.WRAP));
        content.addView(c);
        return e;
    }

    private void action(int label, Runnable r) { button(kit.button(getString(label), true, r)); }

    private void second(int label, Runnable r) { button(kit.button(getString(label), false, r)); }

    private void button(View b) {
        LinearLayout.LayoutParams p = Kit.size(Kit.WRAP, Kit.WRAP);
        p.gravity = Gravity.CENTER_HORIZONTAL;
        p.setMargins(0, kit.dp(4), 0, kit.dp(14));
        content.addView(b, p);
    }

    private void toast(int text) { Toast.makeText(this, text, Toast.LENGTH_SHORT).show(); }
}
