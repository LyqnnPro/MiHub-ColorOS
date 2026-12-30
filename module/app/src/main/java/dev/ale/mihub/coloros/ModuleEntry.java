package dev.ale.mihub.coloros;

import android.app.Application;

import java.io.File;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.libxposed.api.XposedModule;

/** Entry point. Picks the hooks for the app this copy was loaded into. */
public final class ModuleEntry extends XposedModule {
    private final AtomicBoolean started = new AtomicBoolean();

    @Override
    public void onPackageReady(PackageReadyParam param) {
        // Vector may call this again when an app adds split APKs.
        if (!param.isFirstPackage() || !started.compareAndSet(false, true)) return;
        String name = param.getPackageName();
        String process = Application.getProcessName();
        if (process == null) process = name;
        Hooks hooks = new Hooks(this, param.getClassLoader(), process);
        CrashGuard guard = new CrashGuard(new File(param.getApplicationInfo().deviceProtectedDataDir,
                "mihub_guard_" + process.replaceAll("[^A-Za-z0-9.]", "_")), BuildConfig.VERSION_NAME, System::currentTimeMillis);
        boolean run = guard.start();
        if (run) installFor(name, hooks);
        else hooks.info("resting after repeated crashes in " + process);
        hooks.install("agent", () -> new Agent(hooks, guard, name, !run).start());
    }

    private static void installFor(String name, Hooks hooks) {
        switch (name) {
            case Link.PKG_MY_DEVICES -> hooks.install("my-devices", () -> new MyDevicesHooks(hooks).install());
            case Link.PKG_BLUETOOTH -> hooks.install("bluetooth", () -> new BluetoothHooks(hooks).install());
            case Link.PKG_FITNESS, Link.PKG_FITNESS_CHINA ->
                    hooks.install("xiaomi-fitness", () -> new XiaomiWearHooks(hooks).install());
            case Link.PKG_XIAOMI_HOME -> hooks.install("xiaomi-home", () -> new XiaomiHomeHooks(hooks).install());
            case Link.PKG_MI_WIFI -> hooks.install("mi-wifi", () -> new MiWifiHooks(hooks).install());
            case Steps.SHELF -> hooks.install("shelf", () -> new ShelfHooks(hooks).install());
            default -> { }
        }
    }
}
