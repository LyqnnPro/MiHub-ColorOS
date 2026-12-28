package dev.ale.mihub.coloros;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Process;

import java.util.Set;

/** Runs in every hooked app. Tells our app what works there, and decides when a start counts as healthy. */
final class Agent {
    private static final long HEALTHY_MS = 30_000;
    private static final int WAIT_STEPS = 600;

    private final Hooks hooks;
    private final CrashGuard guard;
    private final String packageName;
    private final boolean resting;

    Agent(Hooks hooks, CrashGuard guard, String packageName, boolean resting) {
        this.hooks = hooks;
        this.guard = guard;
        this.packageName = packageName;
        this.resting = resting;
    }

    /** Needs no hook, so it also works while the hooks are resting. */
    void start() {
        HandlerThread thread = new HandlerThread("MiHubAgent");
        thread.start();
        Handler handler = new Handler(thread.getLooper());
        handler.post(new Runnable() {
            private int step;

            @Override
            public void run() {
                Context context = Hooks.appContext();
                if (context != null) ready(context, handler);
                else if (step++ < WAIT_STEPS) handler.postDelayed(this, 100);
            }
        });
    }

    private void ready(Context context, Handler handler) {
        try {
            if (!resting) {
                if (!lastRunCrashed(context)) guard.onlyThisStart();
                handler.postDelayed(guard::clear, HEALTHY_MS);
            }
            IBinder service = Hub.serve(uid -> owns(context, uid), (method, args) -> {
                if (Hub.RETRY.equals(method)) {
                    guard.clear();
                    handler.postDelayed(() -> Process.killProcess(Process.myPid()), 300);
                    return ok();
                }
                Hub.Handler h = hooks.service;
                return h == null ? null : h.handle(method, args);
            }, t -> hooks.failOnce("answer our app", t));
            Link.listen(context, hooks, Hub.ACTION_HELLO, Set.of(Hub.OWN_PACKAGE), handler, intent -> report(intent, service));
        } catch (Throwable t) {
            hooks.failOnce("agent", t);
        }
    }

    private void report(Intent intent, IBinder service) {
        Bundle extras = intent.getExtras();
        IBinder callback = extras == null ? null : extras.getBinder(Hub.CALLBACK);
        if (callback == null) return;
        Bundle b = new Bundle();
        b.putString(Hub.PACKAGE, packageName);
        b.putString(Hub.PROCESS, hooks.process);
        b.putString(Hub.VERSION, BuildConfig.VERSION_NAME);
        b.putBoolean(Hub.RESTING, resting);
        b.putBundle(Hub.GROUPS, hooks.groups());
        b.putStringArrayList(Hub.ERRORS, hooks.errors());
        b.putBoolean(Hub.OK, hooks.service != null);
        b.putBinder(Hub.SERVICE, service);
        Hub.call(callback, "report", b);
    }

    private boolean lastRunCrashed(Context context) {
        try {
            for (ApplicationExitInfo i : context.getSystemService(ActivityManager.class)
                    .getHistoricalProcessExitReasons(null, 0, 10)) {
                if (!hooks.process.equals(i.getProcessName())) continue;
                int r = i.getReason();
                return r == ApplicationExitInfo.REASON_CRASH || r == ApplicationExitInfo.REASON_CRASH_NATIVE
                        || r == ApplicationExitInfo.REASON_INITIALIZATION_FAILURE;
            }
            return false;
        } catch (RuntimeException e) {
            return true;
        }
    }

    static boolean owns(Context context, int uid) {
        String[] names = context.getPackageManager().getPackagesForUid(uid);
        if (names != null) for (String n : names) if (Hub.OWN_PACKAGE.equals(n)) return true;
        return false;
    }

    static Bundle ok() {
        Bundle b = new Bundle();
        b.putBoolean(Hub.OK, true);
        return b;
    }
}
