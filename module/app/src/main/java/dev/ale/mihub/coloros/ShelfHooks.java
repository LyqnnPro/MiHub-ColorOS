package dev.ale.mihub.coloros;

import android.content.ContentProviderClient;
import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Looper;
import android.os.SystemClock;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * The Shelf, with ColorOS's step card. It asks OPPO Health or the phone's counter through Android's normal interface, so
 * that is where today's number is raised to the one of watch and phone together. Nothing is written anywhere.
 */
final class ShelfHooks {
    private static final Uri OURS = Uri.parse("content://" + Steps.AUTHORITY);
    private static final long FRESH_MS = 5_000, WAIT_MS = 1_500;
    private static final String DAY_RESULT = "query_result_from_table_day_step_data";

    private final Hooks hooks;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> new Thread(r, "MiHubSteps"));
    private volatile Bundle last;
    private volatile LocalDate lastDay;
    private volatile long lastAsk = -FRESH_MS;
    private volatile String told = "";

    ShelfHooks(Hooks hooks) { this.hooks = hooks; }

    void install() {
        // Every shorter form of these two ends here.
        hooks.install("shelf steps", () -> hooks.after(ContentProviderClient.class.getMethod("query", Uri.class, String[].class,
                Bundle.class, CancellationSignal.class), "shelf steps", (self, args, result) ->
                result instanceof Cursor c && args.get(0) instanceof Uri uri ? replace(uri, (Bundle) args.get(2), c) : result));
        hooks.install("shelf steps by call", () -> hooks.after(ContentProviderClient.class.getMethod("call", String.class, String.class,
                String.class, Bundle.class), "shelf steps by call", (self, args, result) -> {
            if (!(result instanceof Bundle b) || !b.containsKey(DAY_RESULT)) return result;
            Bundle ours = today();
            String stock = b.getString(DAY_RESULT), best = ours == null || stock == null ? stock : Steps.raise(stock, LocalDate.now(), ours.getLong(Steps.STEPS));
            // The Shelf asks for older days in the same way. Those have no entry for today.
            if (best == null || stock == null) hooks.note("steps by call", "no entry for today in an answer");
            else {
                if (!best.equals(stock)) b.putString(DAY_RESULT, best);
                tell("by call", ours != null, !best.equals(stock));
            }
            return b;
        }));
    }

    private Cursor replace(Uri uri, Bundle query, Cursor stock) {
        String address = uri.buildUpon().clearQuery().build().toString();
        boolean health = Steps.isHealth(address);
        if (!health && (!Steps.isCounter(address) || !asksForToday(query))) return stock;
        if (stock.getCount() != 1) return stock;
        String[] names = stock.getColumnNames();
        int steps = -1;
        for (String n : health ? new String[]{"step"} : new String[]{"day_offset", "amount"}) if (steps < 0) steps = Arrays.asList(names).indexOf(n);
        Bundle ours = steps < 0 ? null : today();
        String source = steps < 0 ? "unknown columns" : health ? "OPPO Health" : "counter";
        if (ours == null) {
            tell(source, false, false);
            return stock;
        }
        int before = stock.getPosition();
        stock.moveToFirst();
        long old = stock.getLong(steps), best = Steps.best(old, ours.getLong(Steps.STEPS));
        tell(source, true, best != old);
        if (best == old) {
            stock.moveToPosition(before);
            return stock;
        }
        Object[] row = new Object[names.length];
        for (int i = 0; i < names.length; i++) {
            row[i] = switch (stock.getType(i)) {
                case Cursor.FIELD_TYPE_INTEGER -> stock.getLong(i);
                case Cursor.FIELD_TYPE_FLOAT -> stock.getDouble(i);
                case Cursor.FIELD_TYPE_BLOB -> stock.getBlob(i);
                case Cursor.FIELD_TYPE_NULL -> null;
                default -> stock.getString(i);
            };
            // Both belong to the steps. An older value next to a new step count would look wrong.
            if (health && names[i].equals("calorie")) row[i] = Math.max(stock.getDouble(i), Math.rint(ours.getDouble(Steps.KCAL)));
            if (health && names[i].equals("distance")) row[i] = Math.max(stock.getDouble(i), ours.getDouble(Steps.METRES));
        }
        row[steps] = best;
        MatrixCursor out = new MatrixCursor(names, 1);
        out.addRow(row);
        out.setExtras(stock.getExtras());
        stock.close();
        return out;
    }

    /** For the problem report: what happened, never a number. */
    private void tell(String source, boolean answered, boolean raised) {
        String text = source + ", " + (!answered ? "switched off or no answer" : raised ? "raised" : "ColorOS had the larger number");
        if (text.equals(told)) return;
        told = text;
        hooks.note("steps", text);
    }

    private static boolean asksForToday(Bundle query) {
        if (query == null) return false;
        String[] args = query.getStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS);
        LocalDate day = LocalDate.now();
        return args != null && args.length == 1 ? Steps.isDay(args[0], day)
                : Steps.isDay(query.getString(ContentResolver.QUERY_ARG_SQL_SELECTION), day);
    }

    /** Never holds up the Shelf for long: without a quick answer it shows its own number. */
    private Bundle today() {
        Context context = Hooks.appContext();
        if (context == null) return null;
        LocalDate day = LocalDate.now();
        if (SystemClock.elapsedRealtime() - lastAsk >= FRESH_MS) {
            lastAsk = SystemClock.elapsedRealtime();
            Future<?> job = worker.submit(() -> {
                Bundle b = null;
                try {
                    b = context.getContentResolver().call(OURS, Steps.TODAY, null, null);
                } catch (RuntimeException e) {
                    hooks.failOnce("ask for steps", e);
                }
                last = b;
                lastDay = day;
            });
            if (Looper.myLooper() != Looper.getMainLooper()) {
                try {
                    job.get(WAIT_MS, TimeUnit.MILLISECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException ignored) {
                    // The next question gets the answer.
                }
            }
        }
        return day.equals(lastDay) ? last : null;
    }
}
