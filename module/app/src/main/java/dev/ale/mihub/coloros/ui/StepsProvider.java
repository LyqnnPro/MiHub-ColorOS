package dev.ale.mihub.coloros.ui;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.health.connect.AggregateRecordsRequest;
import android.health.connect.AggregateRecordsResponse;
import android.health.connect.HealthConnectException;
import android.health.connect.HealthConnectManager;
import android.health.connect.TimeInstantRangeFilter;
import android.health.connect.datatypes.ActiveCaloriesBurnedRecord;
import android.health.connect.datatypes.AggregationType;
import android.health.connect.datatypes.DistanceRecord;
import android.health.connect.datatypes.StepsRecord;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;
import android.os.OutcomeReceiver;
import android.os.Process;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import dev.ale.mihub.coloros.Steps;

/**
 * Today's steps from Health Connect, for ColorOS's step card only. Off until the owner switches it on. The numbers are
 * read when the card asks, and are not kept, not logged and not part of a problem report.
 */
public final class StepsProvider extends ContentProvider {
    static final String[] PERMISSIONS = {"android.permission.health.READ_STEPS", "android.permission.health.READ_DISTANCE",
            "android.permission.health.READ_ACTIVE_CALORIES_BURNED", "android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND"};
    private static final long WAIT_MS = 1_300;

    private static SharedPreferences saved(Context c) { return c.getSharedPreferences("steps", Context.MODE_PRIVATE); }

    static boolean on(Context c) { return saved(c).getBoolean("on", false); }

    static void set(Context c, boolean on) { saved(c).edit().putBoolean("on", on).apply(); }

    /** Steps, and reading them while MiHub is closed. The other two only add distance and calories. */
    static boolean allowed(Context c) { return granted(c, PERMISSIONS[0]) && granted(c, PERMISSIONS[3]); }

    private static boolean granted(Context c, String permission) {
        return c.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    @Override public boolean onCreate() { return true; }

    @Override
    public Bundle call(String method, String arg, Bundle extras) {
        Context c = getContext();
        if (c == null || !Steps.TODAY.equals(method) || !trusted(c)) return null;
        long caller = Binder.clearCallingIdentity();
        try {
            return on(c) && allowed(c) ? today(c) : null;
        } finally {
            Binder.restoreCallingIdentity(caller);
        }
    }

    private static boolean trusted(Context c) {
        int uid = Binder.getCallingUid();
        if (uid == Process.myUid()) return true;
        try {
            return c.getPackageManager().getPackageUid(Steps.SHELF, 0) == uid;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    private static Bundle today(Context c) {
        Long steps = read(c, StepsRecord.STEPS_COUNT_TOTAL);
        if (steps == null) return null;
        Bundle b = new Bundle();
        b.putLong(Steps.STEPS, steps);
        if (granted(c, PERMISSIONS[1])) {
            var metres = read(c, DistanceRecord.DISTANCE_TOTAL);
            if (metres != null) b.putDouble(Steps.METRES, metres.getInMeters());
        }
        if (granted(c, PERMISSIONS[2])) {
            var energy = read(c, ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL);
            // Android counts in small calories here.
            if (energy != null) b.putDouble(Steps.KCAL, energy.getInCalories() / 1000);
        }
        return b;
    }

    /** Health Connect joins all sources and leaves out what two of them counted at the same time. */
    private static <T> T read(Context c, AggregationType<T> what) {
        HealthConnectManager health = c.getSystemService(HealthConnectManager.class);
        if (health == null) return null;
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<T> out = new AtomicReference<>();
        try {
            health.aggregate(new AggregateRecordsRequest.Builder<T>(new TimeInstantRangeFilter.Builder()
                    .setStartTime(LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant()).setEndTime(Instant.now()).build())
                    .addAggregationType(what).build(), Runnable::run, new OutcomeReceiver<AggregateRecordsResponse<T>, HealthConnectException>() {
                @Override
                public void onResult(AggregateRecordsResponse<T> r) {
                    out.set(r.get(what));
                    done.countDown();
                }

                @Override public void onError(HealthConnectException e) { done.countDown(); }
            });
            return done.await(WAIT_MS, TimeUnit.MILLISECONDS) ? out.get() : null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }
    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) { return null; }
    @Override public int delete(Uri uri, String s, String[] a) { return 0; }
    @Override public int update(Uri uri, ContentValues values, String s, String[] a) { return 0; }
}
