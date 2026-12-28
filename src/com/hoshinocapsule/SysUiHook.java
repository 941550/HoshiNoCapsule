package com.hoshinocapsule;

import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.SystemClock;
import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 系统界面进程：
 * 1. 仅为 FlClash 放行星河岛投送权限；
 * 2. 作为通知原生 PendingIntent 的兜底通道，代发后台停止动作；
 * 3. 常驻缓存最新星河岛外观与锁屏显示配置，供未运行的 FlClash 下次冷启动即时同步。
 */
final class SysUiHook {
    private static final String FLCLASH_STOP_ACTION = "com.follow.clash.action.STOP";
    private static final String FLCLASH_QUICK_ACTIVITY = "com.follow.clash.QuickActionActivity";
    private static final String RELAY_PREFS = "hoshi_sysui_relay";

    private static final String KEY_CONFIG_TS = "config_ts";
    private static final String KEY_CAPSULE_MODE = "capsule_mode";
    private static final String KEY_CAPSULE_ALIGN = "capsule_align";
    private static final String KEY_CARD_STYLE = "card_style";
    private static final String KEY_DASHBOARD_METRICS = "dashboard_metrics";
    private static final String KEY_DASHBOARD_ICON = "dashboard_icon";
    private static final String KEY_ACCENT = "accent_key";
    private static final String KEY_SATELLITE_RING = "satellite_ring";
    private static final String KEY_LOCK_VISIBILITY = "lock_visibility";

    private static final AtomicBoolean INSTALLED = new AtomicBoolean(false);
    private static final AtomicBoolean RECEIVER_REGISTERED = new AtomicBoolean(false);
    private static volatile long lastRelayElapsed = 0L;

    private static volatile boolean hasCachedConfig = false;
    private static volatile long cachedConfigTs = 0L;
    private static volatile String cachedCapsuleMode = "both";
    private static volatile String cachedCapsuleAlign = "balanced";
    private static volatile String cachedCardStyle = "compact";
    private static volatile String cachedDashMetrics = "all";
    private static volatile String cachedDashIcon = "crane";
    private static volatile String cachedAccent = "blue";
    private static volatile boolean cachedSatelliteRing = true;
    private static volatile String cachedLockVisibility = "public";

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

    private static SharedPreferences relayPrefs(Context ctx) {
        try {
            Context storageCtx = ctx;
            if (Build.VERSION.SDK_INT >= 24 && !ctx.isDeviceProtectedStorage()) {
                Context dp = ctx.createDeviceProtectedStorageContext();
                if (dp != null) storageCtx = dp;
            }
            return storageCtx.getSharedPreferences(RELAY_PREFS, Context.MODE_PRIVATE);
        } catch (Throwable t) {
            return null;
        }
    }

    private static void loadRelayCache(Context ctx) {
        try {
            SharedPreferences sp = relayPrefs(ctx);
            if (sp == null || !sp.contains(KEY_CAPSULE_MODE)) return;
            cachedConfigTs = sp.getLong(KEY_CONFIG_TS, 0L);
            cachedCapsuleMode = sp.getString(KEY_CAPSULE_MODE, "both");
            cachedCapsuleAlign = sp.getString(KEY_CAPSULE_ALIGN, "balanced");
            cachedCardStyle = sp.getString(KEY_CARD_STYLE, "compact");
            cachedDashMetrics = sp.getString(KEY_DASHBOARD_METRICS, "all");
            cachedDashIcon = sp.getString(KEY_DASHBOARD_ICON, "crane");
            cachedAccent = sp.getString(KEY_ACCENT, "blue");
            cachedSatelliteRing = sp.getBoolean(KEY_SATELLITE_RING, true);
            cachedLockVisibility = sp.getString(KEY_LOCK_VISIBILITY, "public");
            hasCachedConfig = true;
        } catch (Throwable ignored) {
        }
    }

    private static void updateRelayCacheFromIntent(Context ctx, Intent intent) {
        if (intent == null || !intent.hasExtra(KEY_CAPSULE_MODE)) {
            return;
        }
        long ts = intent.getLongExtra(KEY_CONFIG_TS, 0L);
        if (hasCachedConfig && ts > 0L && cachedConfigTs > ts) {
            return;
        }
        if (ts > 0L) {
            cachedConfigTs = ts;
        } else if (cachedConfigTs <= 0L) {
            cachedConfigTs = System.currentTimeMillis();
        }
        String capMode = intent.getStringExtra(KEY_CAPSULE_MODE);
        String capAlign = intent.getStringExtra(KEY_CAPSULE_ALIGN);
        String cStyle = intent.getStringExtra(KEY_CARD_STYLE);
        String dMetrics = intent.getStringExtra(KEY_DASHBOARD_METRICS);
        String dIcon = intent.getStringExtra(KEY_DASHBOARD_ICON);
        String accent = intent.getStringExtra(KEY_ACCENT);
        String lockVis = intent.getStringExtra(KEY_LOCK_VISIBILITY);
        if (capMode != null) cachedCapsuleMode = capMode;
        if (capAlign != null) cachedCapsuleAlign = capAlign;
        if (cStyle != null) cachedCardStyle = cStyle;
        if (dMetrics != null) cachedDashMetrics = dMetrics;
        if (dIcon != null) cachedDashIcon = dIcon;
        if (accent != null) cachedAccent = accent;
        if (lockVis != null) cachedLockVisibility = lockVis;
        if (intent.hasExtra(KEY_SATELLITE_RING)) {
            cachedSatelliteRing = intent.getBooleanExtra(KEY_SATELLITE_RING, true);
        }
        hasCachedConfig = true;
        try {
            SharedPreferences sp = relayPrefs(ctx);
            if (sp != null) {
                sp.edit()
                        .putLong(KEY_CONFIG_TS, cachedConfigTs)
                        .putString(KEY_CAPSULE_MODE, cachedCapsuleMode)
                        .putString(KEY_CAPSULE_ALIGN, cachedCapsuleAlign)
                        .putString(KEY_CARD_STYLE, cachedCardStyle)
                        .putString(KEY_DASHBOARD_METRICS, cachedDashMetrics)
                        .putString(KEY_DASHBOARD_ICON, cachedDashIcon)
                        .putString(KEY_ACCENT, cachedAccent)
                        .putBoolean(KEY_SATELLITE_RING, cachedSatelliteRing)
                        .putString(KEY_LOCK_VISIBILITY, cachedLockVisibility)
                        .apply();
            }
        } catch (Throwable ignored) {
        }
    }

    private static volatile int cachedHostProto = -1;
    private static volatile String cachedHostVersion = null;
    private static volatile long lastHostProtoElapsed = 0L;

    private static void invalidateHostCache() {
        cachedHostProto = -1;
        lastHostProtoElapsed = 0L;
    }

    /** 由具备系统包可见性的 SystemUI 核验本机星流宿主的 HOST_PROTOCOL 协议号（仅在 >0 时缓存 10 秒，避免覆盖安装瞬间缓存 0）。 */
    private static int resolveRealHostProto(Context ctx) {
        if (ctx == null) return 0;
        long now = SystemClock.elapsedRealtime();
        int cached = cachedHostProto;
        if (cached > 0 && (now - lastHostProtoElapsed) < 10000L) {
            return cached;
        }
        int resolved = 0;
        String verName = null;
        try {
            PackageInfo pi = ctx.getPackageManager().getPackageInfo(
                    IslandModule.ASTRAFLOW, PackageManager.GET_META_DATA);
            if (pi != null) {
                verName = pi.versionName;
                if (pi.applicationInfo != null && pi.applicationInfo.metaData != null) {
                    resolved = Math.max(0, pi.applicationInfo.metaData.getInt(IslandModule.META_HOST_PROTOCOL, 0));
                }
            }
        } catch (Throwable ignored) {
        }
        cachedHostVersion = verName;
        if (resolved > 0) {
            cachedHostProto = resolved;
            lastHostProtoElapsed = now;
        } else {
            cachedHostProto = -1;
        }
        return resolved;
    }

    private static void pushCachedConfigToFlClash(Context ctx, XposedModule module) {
        int hostProto = resolveRealHostProto(ctx);
        if (!hasCachedConfig && hostProto <= 0) return;
        try {
            Intent cfg = new Intent(IslandModule.ACTION_CONFIG);
            cfg.setPackage(IslandModule.FLCLASH);
            cfg.putExtra(IslandModule.KEY_HOST_PROTO, hostProto);
            if (hasCachedConfig) {
                cfg.putExtra(KEY_CONFIG_TS, cachedConfigTs);
                cfg.putExtra(KEY_CAPSULE_MODE, cachedCapsuleMode);
                cfg.putExtra(KEY_CAPSULE_ALIGN, cachedCapsuleAlign);
                cfg.putExtra(KEY_CARD_STYLE, cachedCardStyle);
                cfg.putExtra(KEY_DASHBOARD_METRICS, cachedDashMetrics);
                cfg.putExtra(KEY_DASHBOARD_ICON, cachedDashIcon);
                cfg.putExtra(KEY_ACCENT, cachedAccent);
                cfg.putExtra(KEY_SATELLITE_RING, cachedSatelliteRing);
                cfg.putExtra(KEY_LOCK_VISIBILITY, cachedLockVisibility);
            }
            IpcAuth.attachCallerToken(ctx, cfg);
            ctx.sendBroadcast(cfg);
            module.log(4, IslandModule.TAG,
                    "sysui relayed config/hostProto=" + hostProto + " to FlClash ts=" + cachedConfigTs);
        } catch (Throwable t) {
            module.log(5, IslandModule.TAG, "sysui pushCachedConfig err: " + t);
        }
    }

    private static void registerStatusReceiver(final XposedModule module, final Context ctx) {
        if (ctx == null || !RECEIVER_REGISTERED.compareAndSet(false, true)) {
            return;
        }
        loadRelayCache(ctx);
        try {
            BroadcastReceiver receiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    if (intent == null) return;
                    try {
                        Context verifyCtx = context != null ? context : ctx;
                        String action = intent.getAction();
                        if (IslandModule.ACTION_RELAY_STOP.equals(action)) {
                            if (!IpcAuth.verifyCaller(this, verifyCtx, intent, IslandModule.FLCLASH)) {
                                return;
                            }
                            long now = SystemClock.elapsedRealtime();
                            if (now - lastRelayElapsed < 600L) {
                                return;
                            }
                            lastRelayElapsed = now;
                            ctx.startActivity(buildStopIntent());
                            module.log(4, IslandModule.TAG, "sysui relayed stop action");
                        } else if (IslandModule.ACTION_CONFIG.equals(action)) {
                            if (!IpcAuth.verifyCaller(this, verifyCtx, intent, IslandModule.PACKAGE)) {
                                return;
                            }
                            updateRelayCacheFromIntent(ctx, intent);
                            pushCachedConfigToFlClash(ctx, module);
                        } else if (IslandModule.ACTION_SYNC_REQ.equals(action)) {
                            if (!IpcAuth.verifyCaller(this, verifyCtx, intent, IslandModule.FLCLASH)) {
                                return;
                            }
                            pushCachedConfigToFlClash(ctx, module);
                        } else if (IslandModule.ACTION_QUERY.equals(action)) {
                            if (!IpcAuth.verifyCaller(this, verifyCtx, intent, IslandModule.PACKAGE)) {
                                return;
                            }
                            updateRelayCacheFromIntent(ctx, intent);
                            int hostProto = resolveRealHostProto(ctx);
                            pushCachedConfigToFlClash(ctx, module);
                            Intent out = new Intent(IslandModule.ACTION_STATUS);
                            out.setPackage(IslandModule.PACKAGE);
                            out.putExtra("sysui", 1);
                            out.putExtra(IslandModule.KEY_HOST_PROTO, hostProto);
                            if (cachedHostVersion != null) {
                                out.putExtra(IslandModule.KEY_HOST_VER, cachedHostVersion);
                            }
                            IpcAuth.attachCallerToken(ctx, out);
                            ctx.sendBroadcast(out);
                        }
                    } catch (Throwable t) {
                        module.log(6, IslandModule.TAG, "sysui receiver err", t);
                    }
                }
            };
            IntentFilter filter = new IntentFilter();
            filter.addAction(IslandModule.ACTION_QUERY);
            filter.addAction(IslandModule.ACTION_CONFIG);
            filter.addAction(IslandModule.ACTION_SYNC_REQ);
            filter.addAction(IslandModule.ACTION_RELAY_STOP);
            if (Build.VERSION.SDK_INT >= 33) {
                ctx.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                ctx.registerReceiver(receiver, filter);
            }
            BroadcastReceiver pkgReceiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    if (intent == null) return;
                    Uri data = intent.getData();
                    String pkg = data != null ? data.getSchemeSpecificPart() : null;
                    if (IslandModule.ASTRAFLOW.equals(pkg)) {
                        invalidateHostCache();
                        pushCachedConfigToFlClash(ctx, module);
                    }
                }
            };
            IntentFilter pkgFilter = new IntentFilter();
            pkgFilter.addAction(Intent.ACTION_PACKAGE_ADDED);
            pkgFilter.addAction(Intent.ACTION_PACKAGE_REPLACED);
            pkgFilter.addDataScheme("package");
            if (Build.VERSION.SDK_INT >= 33) {
                ctx.registerReceiver(pkgReceiver, pkgFilter, Context.RECEIVER_NOT_EXPORTED);
            } else {
                ctx.registerReceiver(pkgReceiver, pkgFilter);
            }
            pushCachedConfigToFlClash(ctx, module);
            module.log(4, IslandModule.TAG, "sysui status & config relay receiver registered");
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
