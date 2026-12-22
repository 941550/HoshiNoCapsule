package com.hoshinocapsule;

import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.SystemClock;
import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicBoolean;

/** 系统界面进程：放行 FlClash 投送星河岛权限，并在独立透明任务栈中静默代发暂停/停止动作。 */
final class SysUiHook {
    private static final String FLCLASH_STOP_ACTION = "com.follow.clash.action.STOP";
    private static final String FLCLASH_QUICK_ACTIVITY = "com.follow.clash.QuickActionActivity";

    private static final AtomicBoolean INSTALLED = new AtomicBoolean(false);
    private static final AtomicBoolean RECEIVER_REGISTERED = new AtomicBoolean(false);
    private static volatile long lastRelayElapsed = 0L;

    private SysUiHook() {}

    static void install(final XposedModule module, ClassLoader classLoader) {
        if (!INSTALLED.compareAndSet(false, true)) {
            return;
        }
        try {
            int count = 0;
            for (Method method : Class.forName("android.app.ApplicationPackageManager", false, classLoader)
                    .getDeclaredMethods()) {
                if (!"checkPermission".equals(method.getName()) || method.getParameterCount() != 2) continue;
                Class<?>[] types = method.getParameterTypes();
                if (types[0] != String.class || types[1] != String.class) continue;
                module.hook(method)
                        .setId("hoshinocapsule_sysui_checkPermission")
                        .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                        .intercept(chain -> {
                            Object perm = chain.getArg(0);
                            Object pkg = chain.getArg(1);
                            if (IslandModule.PERM_PUBLISH.equals(perm)
                                    && IslandModule.FLCLASH.equals(pkg)) {
                                return 0; // PackageManager.PERMISSION_GRANTED
                            }
                            return chain.proceed();
                        });
                count++;
            }
            module.log(4, IslandModule.TAG, "sysui hook checkPermission count=" + count);
            tryInitFromCurrentApp(module, classLoader);
            hookApplicationCreate(module, classLoader);
        } catch (Throwable t) {
            module.log(6, IslandModule.TAG, "sysui hook failed", t);
        }
    }

    private static void tryInitFromCurrentApp(final XposedModule module, ClassLoader classLoader) {
        try {
            Method current = Class.forName("android.app.ActivityThread", false, classLoader)
                    .getDeclaredMethod("currentApplication");
            current.setAccessible(true);
            Object app = current.invoke(null);
            if (app instanceof Application) {
                Context ctx = ((Application) app).getApplicationContext();
                registerStatusReceiver(module, ctx != null ? ctx : (Application) app);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void hookApplicationCreate(final XposedModule module, ClassLoader classLoader) {
        try {
            Method m = Class.forName("android.app.Instrumentation", false, classLoader)
                    .getDeclaredMethod("callApplicationOnCreate", Application.class);
            module.hook(m)
                    .setId("hoshinocapsule_sysui_callApp")
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        Object result = chain.proceed();
                        try {
                            Object arg = chain.getArg(0);
                            if (arg instanceof Application) {
                                Context ctx = ((Application) arg).getApplicationContext();
                                registerStatusReceiver(module, ctx != null ? ctx : (Application) arg);
                            }
                        } catch (Throwable t) {
                            module.log(6, IslandModule.TAG, "sysui status register err", t);
                        }
                        return result;
                    });
        } catch (Throwable t) {
            module.log(5, IslandModule.TAG, "sysui status hook failed: " + t);
        }
    }

    private static void registerStatusReceiver(final XposedModule module, final Context ctx) {
        if (ctx == null || !RECEIVER_REGISTERED.compareAndSet(false, true)) {
            return;
        }
        try {
            BroadcastReceiver receiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    if (intent == null) return;
                    try {
                        String action = intent.getAction();
                        if (IslandModule.ACTION_RELAY_STOP.equals(action)) {
                            long now = SystemClock.elapsedRealtime();
                            if (now - lastRelayElapsed < 600L) {
                                return;
                            }
                            lastRelayElapsed = now;
                            ctx.startActivity(buildStopIntent());
                            module.log(4, IslandModule.TAG, "sysui relayed stop action");
                        } else if (IslandModule.ACTION_QUERY.equals(action)) {
                            Intent out = new Intent(IslandModule.ACTION_STATUS);
                            out.setPackage(IslandModule.PACKAGE);
                            out.putExtra("sysui", 1);
                            ctx.sendBroadcast(out);
                        }
                    } catch (Throwable t) {
                        module.log(6, IslandModule.TAG, "sysui receiver err", t);
                    }
                }
            };
            IntentFilter filter = new IntentFilter();
            filter.addAction(IslandModule.ACTION_QUERY);
            filter.addAction(IslandModule.ACTION_RELAY_STOP);
            if (Build.VERSION.SDK_INT >= 33) {
                ctx.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                ctx.registerReceiver(receiver, filter);
            }
            module.log(4, IslandModule.TAG, "sysui status receiver registered");
        } catch (Throwable t) {
            RECEIVER_REGISTERED.set(false);
            module.log(5, IslandModule.TAG, "sysui status receiver failed: " + t);
        }
    }

    private static Intent buildStopIntent() {
        Intent i = new Intent(FLCLASH_STOP_ACTION);
        i.setClassName(IslandModule.FLCLASH, FLCLASH_QUICK_ACTIVITY);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_MULTIPLE_TASK
                | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                | Intent.FLAG_ACTIVITY_NO_ANIMATION);
        return i;
    }
}
