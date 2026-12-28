package dev.ale.mihub.coloros;

import android.annotation.SuppressLint;
import android.content.Context;
import android.os.Bundle;
import android.util.Log;

import java.lang.reflect.Executable;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

/** Small safety layer: nothing thrown by this module may reach the host app. */
final class Hooks {
    static final String TAG = "MiHubColorOS";

    interface Body { void run() throws Throwable; }
    interface Around { Object apply(XposedInterface.Chain chain) throws Throwable; }
    interface After { Object apply(Object self, java.util.List<Object> args, Object result) throws Throwable; }

    private final XposedModule module;
    final ClassLoader loader;
    final String process;
    private final Set<String> reported = ConcurrentHashMap.newKeySet();
    private final Map<String, String> groups = new ConcurrentHashMap<>();
    private final ArrayDeque<String> errors = new ArrayDeque<>();
    /** Answers questions of our app that only this process can answer. Null in most processes. */
    volatile Hub.Handler service;

    Hooks(XposedModule module, ClassLoader loader, String process) {
        this.module = module;
        this.loader = loader;
        this.process = process;
    }

    /** What was installed here: "ok" or a short reason. */
    Bundle groups() {
        Bundle b = new Bundle();
        groups.forEach(b::putString);
        return b;
    }

    /** A finding for the problem report. Android drops log lines of busy apps, so the log alone is not enough. */
    void note(String name, String text) {
        groups.put(name, clean(text));
        info(name + ": " + text);
    }

    ArrayList<String> errors() { synchronized (errors) { return new ArrayList<>(errors); } }

    /** Runs one group of hooks. A failure is logged and leaves the stock app untouched. */
    void install(String name, Body body) {
        try {
            body.run();
            groups.put(name, "ok");
            infoOnce("installed: " + name);
        } catch (Throwable t) {
            groups.put(name, clean(t.toString()));
            failOnce("install " + name, t);
        }
    }

    /** Lets the original run first, then lets us replace its result. Our errors keep the original result. */
    void after(Executable target, String name, After body) {
        module.hook(target).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept(chain -> {
            Object result = chain.proceed();
            try {
                return body.apply(chain.getThisObject(), chain.getArgs(), result);
            } catch (Throwable t) {
                failOnce(name, t);
                return result;
            }
        });
    }

    /** Full control over a call. If the body itself fails, the framework runs the original instead. */
    void around(Executable target, Around body) {
        module.hook(target).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept(body::apply);
    }

    /** Stops the compiler's inlined copies of a method from bypassing its hook. */
    void deoptimizeAll(Class<?> owner) { deoptimize(owner, Set.of()); }

    /**
     * The same for callers in other classes. Android copies methods of up to 32 code units into their callers, and those again
     * into theirs, and every one of them has to be named. Other versions of ColorOS may not have them, which is no error.
     */
    void deoptimizeCallers(String owner, String... methods) {
        try {
            if (deoptimize(find(owner), Set.of(methods)) == 0) infoOnce("no callers in " + owner);
        } catch (ClassNotFoundException | LinkageError e) {
            infoOnce("no callers, class missing: " + owner);
        }
    }

    /** No names: all methods. */
    static java.util.List<Method> pick(Class<?> owner, Set<String> names) {
        java.util.List<Method> out = new ArrayList<>();
        for (Method m : owner.getDeclaredMethods()) {
            if ((m.getModifiers() & (java.lang.reflect.Modifier.ABSTRACT | java.lang.reflect.Modifier.NATIVE)) != 0) continue;
            if (names.isEmpty() || names.contains(m.getName())) out.add(m);
        }
        return out;
    }

    private int deoptimize(Class<?> owner, Set<String> names) {
        java.util.List<Method> all = pick(owner, names);
        for (Method m : all) {
            try {
                module.deoptimize(m);
            } catch (Throwable t) {
                failOnce("deoptimize " + owner.getSimpleName(), t);
            }
        }
        return all.size();
    }

    Class<?> find(String name) throws ClassNotFoundException {
        return Class.forName(name, false, loader);
    }

    /** The only declared method with exactly this shape, so renamed methods are still found safely. */
    static Method onlyMethod(Class<?> owner, Class<?> returns, Class<?>... params) throws NoSuchMethodException {
        Method found = null;
        for (Method m : owner.getDeclaredMethods()) {
            if (m.isSynthetic() || m.getReturnType() != returns) continue;
            if (!java.util.Arrays.equals(m.getParameterTypes(), params)) continue;
            if (found != null) throw new NoSuchMethodException("more than one match in " + owner.getName());
            found = m;
        }
        if (found == null) throw new NoSuchMethodException("no match in " + owner.getName());
        found.setAccessible(true);
        return found;
    }

    static Object call(Object target, String method) throws ReflectiveOperationException {
        return target.getClass().getMethod(method).invoke(target);
    }

    @SuppressLint("PrivateApi")
    static Context appContext() {
        try {
            return (Context) Class.forName("android.app.ActivityThread")
                    .getMethod("currentApplication").invoke(null);
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    void info(String message) { module.log(Log.INFO, TAG, message); }

    void infoOnce(String message) { if (reported.add(message)) info(message); }

    void failOnce(String where, Throwable t) {
        if (!reported.add("fail:" + where)) return;
        module.log(Log.WARN, TAG, "stock behaviour kept, failed: " + where, t);
        StringBuilder line = new StringBuilder(where).append(": ").append(clean(t.toString()));
        StackTraceElement[] trace = t.getStackTrace();
        for (int i = 0; i < Math.min(3, trace.length); i++) line.append("\n    ").append(trace[i]);
        synchronized (errors) {
            if (errors.size() >= 30) errors.removeFirst();
            errors.addLast(line.toString());
        }
    }

    /** Reports are shared with testers, so addresses, links and long numbers never get into them. */
    static String clean(String text) {
        String s = text.replaceAll("([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}", "<address>")
                .replaceAll("https?://\\S+", "<link>").replaceAll("\\d{7,}", "<number>");
        return s.length() > 300 ? s.substring(0, 300) : s;
    }
}
