package com.hoshinocapsule;

import android.app.Application;
import android.app.Notification;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Debug;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.Process;
import android.os.SystemClock;
import android.system.Os;
import android.system.OsConstants;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import com.astraisland.sdk.ButtonLayout;
import com.astraisland.sdk.ButtonStyle;
import com.astraisland.sdk.Capsule;
import com.astraisland.sdk.CapsuleTrailing;
import com.astraisland.sdk.DetailsCard;
import com.astraisland.sdk.DismissPolicy;
import com.astraisland.sdk.EndReason;
import com.astraisland.sdk.GenericCard;
import com.astraisland.sdk.IslandActivity;
import com.astraisland.sdk.IslandCallback;
import com.astraisland.sdk.IslandCard;
import com.astraisland.sdk.IslandClient;
import com.astraisland.sdk.IslandImage;
import com.astraisland.sdk.IslandResult;
import com.astraisland.sdk.LockScreenVisibility;
import com.astraisland.sdk.MirrorCard;
import com.astraisland.sdk.MirrorSide;
import com.astraisland.sdk.Outro;
import com.astraisland.sdk.Priority;
import com.astraisland.sdk.Satellite;
import com.astraisland.sdk.TextButton;
import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;
import java.io.FileInputStream;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 在 FlClash 进程里把前台通知里的实时网速投送到星河岛。
 * - 顶部状态栏胶囊真像素测量挖孔左右平衡 + 高速流量（>= 1.0 MB/s）主题强调色动态点亮；
 * - 顶部胶囊与展开大卡片（紧凑单行 & 详情仪表盘）默认同步换肤与主题色联动，卡片文字遵循星河岛原生左对齐规范；
 * - 横屏纵向胶囊采用单侧精简速率（四行分组以内），停止操作统一采用 DESTRUCTIVE 语义与「已停止」Outro 收尾；
 * - 亮屏配合 setStaleAt 与 DismissPolicy.afterMillis 自动回收被强杀残留胶囊，息屏前自动解除超时并休眠；
 * - 冷启动自动向常驻 SystemUI 拉取最新配置缓存，并在 onForeground 入口做零分配短路去重。
 */
final class Bridge {
    private static final String TAG = IslandModule.TAG;
    private static final String CARD_ID = "flclash_speed";
    private static final String ACTION_BUTTON_ID = "flclash_stop";

    private static final String BRIDGE_PREFS = "hoshi_capsule_bridge";
    private static final String KEY_CONFIG_TS = "config_ts";
    private static final String KEY_CAPSULE_MODE = "capsule_mode";
    private static final String KEY_CAPSULE_ALIGN = "capsule_align";
    private static final String KEY_CARD_STYLE = "card_style";
    private static final String KEY_DASHBOARD_METRICS = "dashboard_metrics";
    private static final String KEY_DASHBOARD_ICON = "dashboard_icon";
    private static final String KEY_ACCENT = "accent_key";
    private static final String KEY_SATELLITE_RING = "satellite_ring";
    private static final String KEY_LOCK_VISIBILITY = "lock_visibility";

    /** 副岛小圆球实时网速负载环（方案 A）：16 KB/s 起亮环，10 MB/s 满环，按 5%（1/20）步进防抖。 */
    private static final long SAT_IDLE_THRESHOLD_BPS = 16L * 1024L;
    private static final double SAT_MIN_LOG = Math.log(16.0 * 1024.0);
    private static final double SAT_MAX_LOG = Math.log(10.0 * 1024.0 * 1024.0);

    private static final long UI_LEASE_MS = 8000L;
    /** 亮屏期间卡片过时提示窗口（30 秒未更新标记信息过时）与残留自动回收窗口（45 秒未续期自动下岛）。 */
    private static final long STALE_TIMEOUT_MS = 30000L;
    private static final long DISMISS_TIMEOUT_MS = 45000L;
    /** 网速静止时的亮屏保活续期周期（其余每秒通知回调在入口直接短路）。 */
    private static final long IDLE_HEARTBEAT_MS = 15000L;
    /** 含 CPU/内存仪表盘在网速静止时的低频采样与保活周期。 */
    private static final long IDLE_DASH_ALL_HEARTBEAT_MS = 12000L;
    /** 物理内存采样最小间隔（避免每秒打开 /proc/self/statm）。 */
    private static final long MEM_SAMPLE_INTERVAL_MS = 3000L;
    /** 星流宿主后台更新或重启断连后的亮屏低频自动自愈重绑间隔。 */
    private static final long AUTO_RECONNECT_INTERVAL_MS = 15000L;

    private static final int CPU_CORES = Math.max(1, Runtime.getRuntime().availableProcessors());
    private static final long PAGE_SIZE = resolvePageSize();

    /** 状态栏收起态双速率胶囊左侧图标等效槽位宽度（dp）与文字字号（sp），用于挖孔左右真像素平衡。 */
    private static final float CAPSULE_ICON_SLOT_DP = 24.5f;
    private static final float MAX_CAPSULE_BALANCE_DP = 108.0f;
    private static final float CAPSULE_RATE_SP = 12.5f;

    private static volatile ScheduledExecutorService workExec;
    private static final AtomicBoolean RETRY_SCHEDULED = new AtomicBoolean(false);

    /** 按需初始化工作线程池，避免模块 UI 进程调用工具方法时无意义创建后台线程。 */
    private static ScheduledExecutorService work() {
        ScheduledExecutorService w = workExec;
        if (w == null) {
            synchronized (Bridge.class) {
                w = workExec;
                if (w == null) {
                    w = Executors.newSingleThreadScheduledExecutor(r -> {
                        Thread t = new Thread(r, "HoshiNoCapsule");
                        t.setDaemon(true);
                        return t;
                    });
                    workExec = w;
                }
            }
        }
        return w;
    }

    /** 仅在单线程 work() 上懒加载并复用的胶囊文字测量画笔与缓冲，减少跨进程类加载与每秒分配开销。 */
    private static Paint capsulePaint;
    private static final int[] SPACE_COUNTS_BUF = new int[3];
    private static final int[] SPACE_COUNTS_BUF_2 = new int[3];
    private static final byte[] STATM_BUF = new byte[96];
    private static final String[] WORK_SPEED_BUF = new String[]{"", ""};
    private static final StringBuilder SIG_SB = new StringBuilder(192);

    private static Paint getCapsulePaint() {
        if (capsulePaint == null) capsulePaint = createMeasurePaint(true);
        return capsulePaint;
    }

    private static float cachedCapPxSize = -1f;
    private static float cachedCapFigW, cachedCapSpW, cachedCapHairW;

    private static final AtomicBoolean INITIALIZED = new AtomicBoolean(false);
    private static final AtomicBoolean PM_FALLBACK_HOOKED = new AtomicBoolean(false);

    private static volatile XposedModule module;
    private static volatile Context appCtx;
    private static volatile PowerManager powerManager;
    private static volatile boolean screenInteractive = true;
    private static volatile boolean pendingSleepHold = false;
    private static volatile IslandClient client;
    private static volatile PendingIntent openIntent;
    private static volatile WeakReference<Object> activeServiceRef;
    private static volatile IslandImage cachedAppIconImage;
    private static volatile String cachedBadgeKey;
    private static volatile IslandImage cachedBadgeImage;

    private static volatile long localConfigTs = 0L;
    /** 胶囊显示模式："both"（上传+下载，默认）、"down"（仅下载）、"up"（仅上传）。 */
    private static volatile String capsuleMode = "both";
    /** 双速率胶囊右侧对齐模式："balanced"（挖孔对称居中，默认）、"compact"（紧凑贴边）。 */
    private static volatile String capsuleAlign = "balanced";
    /** 展开卡片样式："compact"（紧凑单行，默认）、"dashboard"（详情仪表盘大卡）、"mirror"（双栏大字卡）。 */
    private static volatile String cardStyle = "compact";
    /** 仪表盘数据项："all"（上传+下载+CPU+内存，默认）、"both"（上传+下载）。 */
    private static volatile String dashboardMetrics = "all";
    /** 胶囊与展开卡片统一图标："crane" / "fox" / "loong" / "butterfly" / "phoenix" / "app"。 */
    private static volatile String dashboardIcon = "crane";
    /** 当前主题色："blue" / "violet" / "cyan" / "pink"。 */
    private static volatile String accentKey = "blue";
    /** 退居副岛小圆球时是否按实时流量显示外圈负载进度环（方案 A：闲置自动隐环，默认 true）。 */
    private static volatile boolean satelliteRing = true;
    /** 锁屏显示策略："public"（完整显示，默认）、"title_only"（仅显示标题）、"hidden"（锁屏隐藏）。 */
    private static volatile String lockVisibility = "public";
    /** 由 SystemUI 或模块主界面真实核验的本机星流宿主 HOST_PROTOCOL（>0 表示本机确已安装星流，用于兼容禁止读取应用列表与 HMA 隐藏）。 */
    private static volatile int verifiedHostProto = 0;

    private static volatile boolean proxyRunning = false;
    private static volatile boolean foregroundDetached = false;
    private static volatile long proxyStartElapsed = 0L;
    private static volatile String lastTitle = "FlClash";
    private static volatile String lastText = "";
    private static volatile int lastNotificationId = -1;
    private static volatile String lastNotificationTag = null;
    private static volatile String lastActionLabel = null;
    private static volatile PendingIntent lastActionIntent = null;

    private static volatile long lastCpuSampleElapsed = 0L;
    private static volatile long lastCpuTimeMs = 0L;
    private static volatile String cachedCpuText = "0%";
    private static volatile long lastMemSampleElapsed = 0L;
    private static volatile String cachedMemText = "—";

    /** 上一帧成功投送到星流的完整渲染指纹、时间戳与运行时长分钟数。 */
    private static volatile String pushedSignature = null;
    private static volatile long lastPushElapsed = 0L;
    private static volatile long lastPushedUptimeMin = -1L;
    private static volatile long lastPushedMetricsStamp = -1L;
    private static volatile boolean activityActive = false;
    private static volatile boolean suppressed = false;
    private static volatile String lastPushResult = "";
    private static volatile long backoffUntilElapsed = 0L;
    private static volatile long lastStopClickElapsed = 0L;
    private static volatile long uiSubscribedUntilElapsed = 0L;
    private static volatile long lastReconnectElapsed = 0L;

    private Bridge() {}

    private static Paint createMeasurePaint(boolean bold) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        if (bold) {
            if (Build.VERSION.SDK_INT >= 28) {
                try {
                    p.setTypeface(Typeface.create((Typeface) null, 600, false));
                } catch (Throwable t) {
                    p.setFakeBoldText(true);
                }
            } else {
                p.setFakeBoldText(true);
            }
        }
        if (Build.VERSION.SDK_INT >= 21) {
            p.setFontFeatureSettings("tnum");
        }
        return p;
    }

    /**
     * 获取融合系统最新字体与显示缩放的 DisplayMetrics：
     * 后台 Hook 进程的 Application.getResources() 在系统调整字号/显示大小时可能滞后于 Resources.getSystem()，
     * 优先取系统最新 DisplayMetrics 可确保胶囊像素平衡与卡片 50.00% 居中即时跟随新字号。
     */
    private static DisplayMetrics resolveLiveMetrics(Context ctx) {
        try {
            Resources sysRes = Resources.getSystem();
            if (sysRes != null) {
                DisplayMetrics sysDm = sysRes.getDisplayMetrics();
                if (sysDm != null && sysDm.density > 0f && sysDm.widthPixels > 0) {
                    return sysDm;
                }
            }
        } catch (Throwable ignored) {
        }
        return ctx != null ? ctx.getResources().getDisplayMetrics() : null;
    }

    private static long computeMetricsStamp(Context ctx) {
        DisplayMetrics dm = resolveLiveMetrics(ctx);
        if (dm == null || dm.density <= 0f) return 0L;
        long d = Math.round(dm.density * 1000f);
        long sp10 = Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 10f, dm) * 100f);
        long shortSide = Math.min(dm.widthPixels, dm.heightPixels);
        return (d << 36) ^ (sp10 << 16) ^ shortSide;
    }

    private static long resolvePageSize() {
        try {
            long sz = Os.sysconf(OsConstants._SC_PAGESIZE);
            return sz > 0 ? sz : 4096L;
        } catch (Throwable t) {
            return 4096L;
        }
    }

    private static boolean queryInteractive() {
        PowerManager pm = powerManager;
        if (pm == null) return true;
        try {
            return Build.VERSION.SDK_INT >= 20 ? pm.isInteractive() : pm.isScreenOn();
        } catch (Throwable t) {
            return true;
        }
    }

    static void log(String msg) {
        XposedModule m = module;
        if (m == null) return;
        try {
            m.log(4, TAG, msg);
        } catch (Throwable ignored) {
        }
    }

    static void init(Application app, XposedModule m) {
        if (app == null || !INITIALIZED.compareAndSet(false, true)) {
            return;
        }
        module = m;
        Context ctx = app.getApplicationContext();
        appCtx = ctx != null ? ctx : app;
        try {
            powerManager = (PowerManager) appCtx.getSystemService(Context.POWER_SERVICE);
        } catch (Throwable ignored) {
        }
        screenInteractive = queryInteractive();
        loadSavedPrefs();
        installHostVisibilityFallback(appCtx, m);
        refreshOpenIntent();
        try {
            IslandClient c = new IslandClient(appCtx);
            c.setCallback(new Cb());
            client = c;
            connectWithVerifiedFallback(c);
            log("client created sdk=" + IslandClient.SDK_VERSION
                    + " proto=" + IslandClient.PROTOCOL_VERSION + " state=" + c.getState()
                    + " mode=" + capsuleMode + " cardStyle=" + cardStyle
                    + " dashMetrics=" + dashboardMetrics + " islandIcon=" + dashboardIcon
                    + " accent=" + accentKey);
        } catch (Throwable t) {
            log("client init failed: " + t);
        }
        registerReceivers();
        requestConfigSyncFromSystemUi();
    }

    /**
     * 免「读取应用列表」权限 & 兼容 HMA 隐藏应用列表兜底（仅作用于 FlClash 进程内查询 com.astraflow.tool）：
     * 星河岛 SDK 的 IslandClient.connect() 前置会调 PackageManager.getPackageInfo("com.astraflow.tool", 128)，
     * 若用户禁止了 FlClash 读取应用列表或通过 HMA 隐藏了星流，SDK 会误报 NOT_INSTALLED 并放弃连接 SystemUI。
     * 当 SystemUI / 模块已核实本机确已安装星流（verifiedHostProto > 0）且本地查询被拦截时，补充最小协议元数据放行连接。
     */
    private static void installHostVisibilityFallback(Context ctx, final XposedModule mod) {
        if (ctx == null || mod == null || !PM_FALLBACK_HOOKED.compareAndSet(false, true)) {
            return;
        }
        try {
            PackageManager pm = ctx.getPackageManager();
            if (pm == null) return;
            XposedInterface.Hooker hooker = chain -> {
                Object pkgArg = chain.getArg(0);
                if (!IslandModule.ASTRAFLOW.equals(pkgArg)) {
                    return chain.proceed();
                }
                try {
                    Object real = chain.proceed();
                    if (real instanceof PackageInfo) {
                        PackageInfo pi = (PackageInfo) real;
                        if (pi.applicationInfo != null && pi.applicationInfo.metaData != null) {
                            int proto = pi.applicationInfo.metaData.getInt(
                                    IslandModule.META_HOST_PROTOCOL, 0);
                            if (proto > 0) {
                                if (verifiedHostProto != proto) {
                                    verifiedHostProto = proto;
                                }
                                return pi;
                            }
                        }
                    }
                    PackageInfo fallback = buildVerifiedHostPackageInfo();
                    return fallback != null ? fallback : real;
                } catch (Throwable t) {
                    PackageInfo fallback = buildVerifiedHostPackageInfo();
                    if (fallback != null) {
                        return fallback;
                    }
                    throw t;
                }
            };
            int hookedCount = 0;
            Set<String> seenSigs = new HashSet<>();
            Class<?> cls = pm.getClass();
            while (cls != null && cls != Object.class) {
                for (Method m : cls.getDeclaredMethods()) {
                    String mName = m.getName();
                    if (!"getPackageInfo".equals(mName) && !"getPackageInfoAsUser".equals(mName)) {
                        continue;
                    }
                    Class<?>[] pTypes = m.getParameterTypes();
                    if (pTypes.length < 2 || pTypes[0] != String.class) continue;
                    StringBuilder sigSb = new StringBuilder(mName);
                    for (Class<?> pt : pTypes) sigSb.append('#').append(pt.getName());
                    if (!seenSigs.add(sigSb.toString())) continue;
                    try {
                        mod.hook(m)
                                .setId("hoshinocapsule_flclash_host_vis_" + hookedCount)
                                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                                .intercept(hooker);
                        hookedCount++;
                    } catch (Throwable ignored) {
                    }
                }
                cls = cls.getSuperclass();
            }
            log("installed host visibility fallback for AstraFlow count=" + hookedCount);
        } catch (Throwable t) {
            log("host visibility fallback skip: " + t);
        }
    }

    /**
     * 纯 Java 直连兜底（不依赖系统框架层 PackageManager Hook）：
     * 在 Android 16 / ColorOS 16 开启空白通行证、禁止读取应用列表或 HMA 深度拦截时，
     * 若框架层 getPackageInfo Hook 被绕过导致 IslandClient.connect() 误判 NOT_INSTALLED，
     * 但 SystemUI 或模块主进程已真实核验本机星流协议匹配（verifiedHostProto == PROTOCOL_VERSION），
     * 则直接在主线程唤醒 IslandClient 的监听与向 SystemUI 的 REGISTER 握手。
     */
    private static void connectWithVerifiedFallback(final IslandClient c) {
        if (c == null) return;
        Runnable task = () -> {
            try {
                c.connect();
                if (c.getState() == IslandClient.State.NOT_INSTALLED
                        && verifiedHostProto == IslandClient.PROTOCOL_VERSION) {
                    forceClientRegisterOnMain(c);
                }
            } catch (Throwable t) {
                log("connect fallback err: " + t);
            }
        };
        if (Looper.myLooper() == Looper.getMainLooper()) {
            task.run();
        } else {
            new Handler(Looper.getMainLooper()).post(task);
        }
    }

    private static void forceClientRegisterOnMain(IslandClient c) {
        try {
            Field desiredF = IslandClient.class.getDeclaredField("desired");
            desiredF.setAccessible(true);
            desiredF.setBoolean(c, true);
            Field listeningF = IslandClient.class.getDeclaredField("listening");
            listeningF.setAccessible(true);
            if (!listeningF.getBoolean(c)) {
                Method regReadyM = IslandClient.class.getDeclaredMethod("registerReadyReceiver");
                regReadyM.setAccessible(true);
                regReadyM.invoke(c);
                listeningF.setBoolean(c, true);
            }
            Method regM = IslandClient.class.getDeclaredMethod("register");
            regM.setAccessible(true);
            regM.invoke(c);
            log("direct register fallback activated (state=" + c.getState() + ")");
        } catch (Throwable t) {
            log("direct register fallback err: " + t);
        }
    }

    private static PackageInfo buildVerifiedHostPackageInfo() {
        int proto = verifiedHostProto;
        if (proto <= 0) {
            return null;
        }
        PackageInfo pi = new PackageInfo();
        pi.packageName = IslandModule.ASTRAFLOW;
        ApplicationInfo ai = new ApplicationInfo();
        ai.packageName = IslandModule.ASTRAFLOW;
        Bundle meta = new Bundle();
        meta.putInt(IslandModule.META_HOST_PROTOCOL, proto);
        ai.metaData = meta;
        pi.applicationInfo = ai;
        return pi;
    }

    private static void requestConfigSyncFromSystemUi() {
        Context ctx = appCtx;
        if (ctx == null) return;
        try {
            Intent req = new Intent(IslandModule.ACTION_SYNC_REQ);
            req.setPackage(IslandModule.SYSTEMUI);
            IpcAuth.attachCallerToken(ctx, req);
            ctx.sendBroadcast(req);
        } catch (Throwable ignored) {
        }
    }

    private static void loadSavedPrefs() {
        Context ctx = appCtx;
        if (ctx == null) return;
        try {
            SharedPreferences sp = ctx.getSharedPreferences(BRIDGE_PREFS, Context.MODE_PRIVATE);
            localConfigTs = sp.getLong(KEY_CONFIG_TS, 0L);
            capsuleMode = normalizeMode(sp.getString(KEY_CAPSULE_MODE, "both"));
            capsuleAlign = normalizeCapsuleAlign(sp.getString(KEY_CAPSULE_ALIGN, "balanced"));
            cardStyle = normalizeCardStyle(sp.getString(KEY_CARD_STYLE, "compact"));
            dashboardMetrics = normalizeDashMetrics(sp.getString(KEY_DASHBOARD_METRICS, "all"));
            dashboardIcon = normalizeDashIcon(sp.getString(KEY_DASHBOARD_ICON, "crane"));
            accentKey = normalizeAccent(sp.getString(KEY_ACCENT, "blue"));
            satelliteRing = sp.getBoolean(KEY_SATELLITE_RING, true);
            lockVisibility = normalizeLockVisibility(sp.getString(KEY_LOCK_VISIBILITY, "public"));
            verifiedHostProto = Math.max(0, sp.getInt(IslandModule.KEY_HOST_PROTO, 0));
        } catch (Throwable ignored) {
        }
    }

    private static String normalizeMode(String raw) {
        if ("down".equals(raw) || "up".equals(raw) || "both".equals(raw)) {
            return raw;
        }
        return "both";
    }

    private static String normalizeCapsuleAlign(String raw) {
        return "compact".equals(raw) ? "compact" : "balanced";
    }

    private static String normalizeCardStyle(String raw) {
        if ("dashboard".equals(raw) || "mirror".equals(raw)) {
            return raw;
        }
        return "compact";
    }

    private static String normalizeDashMetrics(String raw) {
        return "both".equals(raw) ? "both" : "all";
    }

    private static String normalizeDashIcon(String raw) {
        if ("crane".equals(raw) || "fox".equals(raw) || "loong".equals(raw)
                || "butterfly".equals(raw) || "phoenix".equals(raw)
                || "star".equals(raw) || "neko".equals(raw) || "vortex".equals(raw)
                || "kitsune".equals(raw) || "dango".equals(raw)
                || "app".equals(raw)) {
            return raw;
        }
        return "crane";
    }

    private static String normalizeAccent(String raw) {
        if ("violet".equals(raw) || "cyan".equals(raw) || "pink".equals(raw) || "blue".equals(raw)) {
            return raw;
        }
        return "blue";
    }

    private static String normalizeLockVisibility(String raw) {
        if ("title_only".equals(raw) || "hidden".equals(raw)) {
            return raw;
        }
        return "public";
    }

    private static LockScreenVisibility resolveLockScreenVisibility(String key) {
        if ("hidden".equals(key)) return LockScreenVisibility.HIDDEN;
        if ("title_only".equals(key)) return LockScreenVisibility.TITLE_ONLY;
        return LockScreenVisibility.PUBLIC;
    }

    private static void invalidateAndPublish() {
        pushedSignature = null;
        lastPushElapsed = 0L;
        backoffUntilElapsed = 0L;
        if (proxyRunning && screenInteractive) {
            publish();
        }
    }

    private static void scheduleRateLimitRetry() {
        if (RETRY_SCHEDULED.compareAndSet(false, true)) {
            work().schedule(() -> {
                RETRY_SCHEDULED.set(false);
                if (proxyRunning && (screenInteractive || pendingSleepHold)) {
                    publishNow();
                }
            }, 320L, TimeUnit.MILLISECONDS);
        }
    }

    /** 星流宿主更新、重启或 SystemUI 稍晚就绪时的亮屏低频自动自愈重连（息屏零触发）。 */
    private static void maybeAutoReconnect(long nowElapsed, boolean immediate) {
        IslandClient c = client;
        if (c == null || c.isReady()) return;
        if (!immediate && (nowElapsed - lastReconnectElapsed < AUTO_RECONNECT_INTERVAL_MS)) {
            return;
        }
        lastReconnectElapsed = nowElapsed;
        if (suppressed) {
            suppressed = false;
        }
        if (verifiedHostProto <= 0 || c.getState() == IslandClient.State.NOT_INSTALLED) {
            requestConfigSyncFromSystemUi();
        }
        try {
            connectWithVerifiedFallback(c);
            log("auto-reconnect triggered (state=" + c.getState() + ", hostProto=" + verifiedHostProto + ")");
        } catch (Throwable ignored) {
        }
    }

    private static void applyConfigBundle(Intent intent) {
        boolean hostProtoUpdated = false;
        if (intent.hasExtra(IslandModule.KEY_HOST_PROTO)) {
            int incomingProto = Math.max(0, intent.getIntExtra(IslandModule.KEY_HOST_PROTO, 0));
            if (incomingProto != verifiedHostProto) {
                verifiedHostProto = incomingProto;
                hostProtoUpdated = true;
                Context c0 = appCtx;
                if (c0 != null) {
                    try {
                        c0.getSharedPreferences(BRIDGE_PREFS, Context.MODE_PRIVATE)
                                .edit()
                                .putInt(IslandModule.KEY_HOST_PROTO, incomingProto)
                                .apply();
                    } catch (Throwable ignored) {
                    }
                }
            }
            if (incomingProto > 0) {
                IslandClient c = client;
                if (c != null && (!c.isReady() || c.getState() == IslandClient.State.NOT_INSTALLED)) {
                    maybeAutoReconnect(SystemClock.elapsedRealtime(), true);
                }
            }
        }
        long incomingTs = intent.getLongExtra(KEY_CONFIG_TS, 0L);
        if (incomingTs > 0L && localConfigTs > incomingTs) {
            if (hostProtoUpdated) {
                log("host_proto synced=" + verifiedHostProto);
            }
            return;
        }
        boolean changed = false;
        SharedPreferences.Editor ed = null;
        Context ctx = appCtx;
        if (ctx != null) {
            try {
                ed = ctx.getSharedPreferences(BRIDGE_PREFS, Context.MODE_PRIVATE).edit();
            } catch (Throwable ignored) {
            }
        }
        if (incomingTs > 0L && incomingTs != localConfigTs) {
            localConfigTs = incomingTs;
            if (ed != null) ed.putLong(KEY_CONFIG_TS, incomingTs);
        }
        if (intent.hasExtra(KEY_CAPSULE_MODE)) {
            String clean = normalizeMode(intent.getStringExtra(KEY_CAPSULE_MODE));
            if (!clean.equals(capsuleMode)) {
                capsuleMode = clean;
                if (ed != null) ed.putString(KEY_CAPSULE_MODE, clean);
                changed = true;
            }
        }
        if (intent.hasExtra(KEY_CAPSULE_ALIGN)) {
            String clean = normalizeCapsuleAlign(intent.getStringExtra(KEY_CAPSULE_ALIGN));
            if (!clean.equals(capsuleAlign)) {
                capsuleAlign = clean;
                if (ed != null) ed.putString(KEY_CAPSULE_ALIGN, clean);
                changed = true;
            }
        }
        if (intent.hasExtra(KEY_CARD_STYLE)) {
            String clean = normalizeCardStyle(intent.getStringExtra(KEY_CARD_STYLE));
            if (!clean.equals(cardStyle)) {
                cardStyle = clean;
                if (ed != null) ed.putString(KEY_CARD_STYLE, clean);
                changed = true;
            }
        }
        if (intent.hasExtra(KEY_DASHBOARD_METRICS)) {
            String clean = normalizeDashMetrics(intent.getStringExtra(KEY_DASHBOARD_METRICS));
            if (!clean.equals(dashboardMetrics)) {
                dashboardMetrics = clean;
                if (ed != null) ed.putString(KEY_DASHBOARD_METRICS, clean);
                changed = true;
            }
        }
        if (intent.hasExtra(KEY_DASHBOARD_ICON)) {
            String clean = normalizeDashIcon(intent.getStringExtra(KEY_DASHBOARD_ICON));
            if (!clean.equals(dashboardIcon)) {
                dashboardIcon = clean;
                if (ed != null) ed.putString(KEY_DASHBOARD_ICON, clean);
                changed = true;
            }
        }
        if (intent.hasExtra(KEY_ACCENT)) {
            String clean = normalizeAccent(intent.getStringExtra(KEY_ACCENT));
            if (!clean.equals(accentKey)) {
                accentKey = clean;
                if (ed != null) ed.putString(KEY_ACCENT, clean);
                changed = true;
            }
        }
        if (intent.hasExtra(KEY_SATELLITE_RING)) {
            boolean sat = intent.getBooleanExtra(KEY_SATELLITE_RING, true);
            if (sat != satelliteRing) {
                satelliteRing = sat;
                if (ed != null) ed.putBoolean(KEY_SATELLITE_RING, sat);
                changed = true;
            }
        }
        if (intent.hasExtra(KEY_LOCK_VISIBILITY)) {
            String clean = normalizeLockVisibility(intent.getStringExtra(KEY_LOCK_VISIBILITY));
            if (!clean.equals(lockVisibility)) {
                lockVisibility = clean;
                if (ed != null) ed.putString(KEY_LOCK_VISIBILITY, clean);
                changed = true;
            }
        }
        if (ed != null) {
            try {
                ed.apply();
            } catch (Throwable ignored) {
            }
        }
        if (changed) {
            log("config bundle applied mode=" + capsuleMode + " align=" + capsuleAlign + " style=" + cardStyle
                    + " metrics=" + dashboardMetrics + " icon=" + dashboardIcon
                    + " accent=" + accentKey + " satRing=" + satelliteRing + " lockVis=" + lockVisibility);
            invalidateAndPublish();
        }
    }

    /** 单槽缓存当前生效的 128x128 上岛徽章（不向静态表累积多图，显著减轻 FlClash 堆内存与跨进程纹理体积）。 */
    private static IslandImage resolveCustomBadge(String iconStyle, String accent) {
        String key = iconStyle + "|" + accent;
        IslandImage cached = cachedBadgeImage;
        if (cached != null && key.equals(cachedBadgeKey)) {
            return cached;
        }
        Bitmap bmp = Icons.islandBadgeForBridge(appCtx, module, iconStyle, accent);
        IslandImage built = IslandImage.picture(bmp);
        cachedBadgeImage = built;
        cachedBadgeKey = key;
        return built;
    }

    /** 解析顶部状态栏收起态胶囊（及副胶囊小圆球）左侧图标：默认与所选图标同步换肤。 */
    private static IslandImage resolveCapsuleImage(String iconStyle, String accent) {
        if ("app".equals(iconStyle)) {
            return IslandImage.appIcon();
        }
        return resolveCustomBadge(iconStyle, accent);
    }

    /** 解析展开大卡片（紧凑单行与详情仪表盘通用）左侧图标。 */
    private static IslandImage resolveCardImage(String iconStyle, String accent) {
        if ("app".equals(iconStyle)) {
            IslandImage appImg = cachedAppIconImage;
            if (appImg != null) {
                return appImg;
            }
            Bitmap appBmp = Icons.appIconBadge(appCtx);
            if (appBmp != null) {
                appImg = IslandImage.picture(appBmp);
                cachedAppIconImage = appImg;
                return appImg;
            }
            return null;
        }
        return resolveCustomBadge(iconStyle, accent);
    }

    /**
     * 共享亚像素最优空白组合求解器（零堆分配）：用 (U+2007, U+0020, U+200A) 拟合目标像素宽度 padPx，
     * 将最佳个数写入 outCounts[0..2]，返回值表示是否存在非零空白填充。
     */
    private static boolean solveOptimalSpaces(float padPx, float figW, float spW, float hairW,
                                              int totalBudget, int[] outCounts) {
        outCounts[0] = 0;
        outCounts[1] = 0;
        outCounts[2] = 0;
        if (padPx <= 0.5f || figW <= 1f || totalBudget <= 0) {
            return false;
        }

        int approxFig = Math.min(totalBudget, (int) (padPx / figW));
        int minFig = Math.max(0, approxFig - 1);
        int maxFig = Math.min(totalBudget, approxFig + 1);

        int bestFig = 0;
        int bestSp = 0;
        int bestHair = 0;
        float bestErr = padPx;

        for (int nf = minFig; nf <= maxFig; nf++) {
            float afterFig = padPx - nf * figW;
            if (afterFig < -figW * 0.6f) continue;
            int remBudget1 = totalBudget - nf;
            int maxSp = (spW > 0.5f)
                    ? Math.min(remBudget1, Math.min(5, Math.max(0, (int) (afterFig / spW) + 1)))
                    : 0;
            for (int ns = 0; ns <= maxSp; ns++) {
                float afterSp = afterFig - ns * spW;
                int remBudget2 = remBudget1 - ns;
                int nh = 0;
                if (remBudget2 > 0 && hairW > 0.3f && afterSp > 0f) {
                    nh = Math.min(remBudget2, Math.max(0, Math.round(afterSp / hairW)));
                }
                float err = Math.abs((nf * figW + ns * spW + nh * hairW) - padPx);
                if (err < bestErr) {
                    bestErr = err;
                    bestFig = nf;
                    bestSp = ns;
                    bestHair = nh;
                }
            }
        }

        if (bestFig == 0 && bestSp == 0 && bestHair == 0) {
            return false;
        }
        outCounts[0] = bestFig;
        outCounts[1] = bestSp;
        outCounts[2] = bestHair;
        return true;
    }

    /**
     * 状态栏双速率胶囊真像素对称与右翼居中平衡：按真实渲染字宽 + 左侧图标槽位像素宽度，
     * 将补偿空白按前后两段分摊包裹在下行速率两侧（前后各带零宽锚点防止空白塌陷），
     * 既保持胶囊外框围绕前摄挖孔 1:1 绝对对称，又让下行速率落在右半翼视觉正中、消除右侧长黑尾巴。
     */
    private static String balanceCapsuleRightByPixel(String upText, String downText) {
        if (downText == null || downText.isEmpty()) return "";
        Context ctx = appCtx;
        if (ctx == null) return downText;
        try {
            DisplayMetrics dm = resolveLiveMetrics(ctx);
            if (dm == null) return downText;
            float density = dm.density;
            if (density <= 0f) return downText;

            float capPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, CAPSULE_RATE_SP, dm);
            if (Math.abs(capPx - cachedCapPxSize) > 0.01f) {
                getCapsulePaint().setTextSize(capPx);
                cachedCapFigW = getCapsulePaint().measureText("\u2007");
                cachedCapSpW = getCapsulePaint().measureText(" ");
                cachedCapHairW = getCapsulePaint().measureText("\u200A");
                cachedCapPxSize = capPx;
            }

            float leftPx = (upText == null ? 0f : getCapsulePaint().measureText(upText))
                    + (CAPSULE_ICON_SLOT_DP * density);
            float rightPx = getCapsulePaint().measureText(downText);
            float padPx = Math.min(MAX_CAPSULE_BALANCE_DP * density, leftPx - rightPx);
            if (padPx <= 0.5f) {
                return downText;
            }

            int totalBudget = Math.max(0, 128 - downText.length() - 2);
            int leadBudget = totalBudget / 2;
            int trailBudget = totalBudget - leadBudget;

            float leadPadPx = padPx * 0.55f;
            float trailPadPx = padPx - leadPadPx;

            boolean hasLead = solveOptimalSpaces(leadPadPx, cachedCapFigW, cachedCapSpW, cachedCapHairW,
                    leadBudget, SPACE_COUNTS_BUF);
            boolean hasTrail = solveOptimalSpaces(trailPadPx, cachedCapFigW, cachedCapSpW, cachedCapHairW,
                    trailBudget, SPACE_COUNTS_BUF_2);
            if (!hasLead && !hasTrail) {
                return downText;
            }

            int lFig = SPACE_COUNTS_BUF[0];
            int lSp = SPACE_COUNTS_BUF[1];
            int lHair = SPACE_COUNTS_BUF[2];
            int rFig = SPACE_COUNTS_BUF_2[0];
            int rSp = SPACE_COUNTS_BUF_2[1];
            int rHair = SPACE_COUNTS_BUF_2[2];

            StringBuilder sb = new StringBuilder(
                    downText.length() + lFig + lSp + lHair + rFig + rSp + rHair + 2);
            if (hasLead) {
                sb.append('\u200B');
                for (int i = 0; i < lFig; i++) sb.append('\u2007');
                for (int i = 0; i < lSp; i++) sb.append(' ');
                for (int i = 0; i < lHair; i++) sb.append('\u200A');
            }
            sb.append(downText);
            if (hasTrail) {
                for (int i = 0; i < rFig; i++) sb.append('\u2007');
                for (int i = 0; i < rSp; i++) sb.append(' ');
                for (int i = 0; i < rHair; i++) sb.append('\u200A');
                sb.append('\u200B');
            }
            return sb.toString();
        } catch (Throwable t) {
            return downText;
        }
    }

    /** 将网速文本（如 24.6KB、3.8MB、180B）解析为字节每秒（B/s），供副岛负载环与预览台共用。 */
    static long parseRateBytesPerSec(String raw) {
        if (raw == null || raw.isEmpty()) return 0L;
        int split = 0;
        int len = raw.length();
        while (split < len) {
            char c = raw.charAt(split);
            if ((c >= '0' && c <= '9') || c == '.') {
                split++;
            } else {
                break;
            }
        }
        if (split == 0) return 0L;
        double val;
        try {
            val = Double.parseDouble(raw.substring(0, split));
        } catch (Throwable t) {
            return 0L;
        }
        if (!(val > 0.0) || Double.isNaN(val) || Double.isInfinite(val)) return 0L;
        String unit = raw.substring(split).trim().toUpperCase(Locale.US);
        double mult = 1.0;
        if (unit.startsWith("TB") || unit.startsWith("TIB") || "T".equals(unit)) {
            mult = 1024.0 * 1024.0 * 1024.0 * 1024.0;
        } else if (unit.startsWith("GB") || unit.startsWith("GIB") || "G".equals(unit)) {
            mult = 1024.0 * 1024.0 * 1024.0;
        } else if (unit.startsWith("MB") || unit.startsWith("MIB") || "M".equals(unit)) {
            mult = 1024.0 * 1024.0;
        } else if (unit.startsWith("KB") || unit.startsWith("KIB") || "K".equals(unit)) {
            mult = 1024.0;
        }
        double res = val * mult;
        if (res >= Long.MAX_VALUE) return Long.MAX_VALUE;
        return Math.max(0L, Math.round(res));
    }

    /**
     * 计算方案 A 副岛小圆球实时网速负载环的 5% 量化步数（0..20）：
     * - 0 表示待机闲置（< 16 KB/s），此时不挂载 Satellite 进度环，退回原生满幅徽章；
     * - 1..20 对应 fraction = 0.05f .. 1.00f（16 KB/s -> 10 MB/s 对数映射），严格符合 SDK ChecksKt.requireFraction 校验。
     */
    static int computeSatelliteStep(String mode, String upRaw, String downRaw) {
        long activeBps;
        if ("up".equals(mode)) {
            activeBps = parseRateBytesPerSec(upRaw);
        } else if ("down".equals(mode)) {
            activeBps = parseRateBytesPerSec(downRaw);
        } else {
            activeBps = Math.max(parseRateBytesPerSec(downRaw), parseRateBytesPerSec(upRaw));
        }
        if (activeBps < SAT_IDLE_THRESHOLD_BPS) {
            return 0;
        }
        double raw = (Math.log((double) activeBps) - SAT_MIN_LOG) / (SAT_MAX_LOG - SAT_MIN_LOG);
        if (Double.isNaN(raw) || Double.isInfinite(raw)) {
            return 0;
        }
        double clamped = Math.max(0.05, Math.min(1.0, raw));
        int step = (int) Math.round(clamped * 20.0);
        return Math.max(1, Math.min(20, step));
    }

    /** 判定网速是否达到高速状态（>= 1.0 MB/s），用于动态点亮胶囊右侧速率的主题强调色。 */
    static boolean isHighSpeedRate(String raw) {
        if (raw == null || raw.isEmpty()) return false;
        int split = 0;
        int len = raw.length();
        while (split < len) {
            char c = raw.charAt(split);
            if ((c >= '0' && c <= '9') || c == '.') {
                split++;
            } else {
                break;
            }
        }
        if (split == 0 || split >= len) return false;
        double val;
        try {
            val = Double.parseDouble(raw.substring(0, split));
        } catch (Throwable t) {
            return false;
        }
        if (val <= 0.0) return false;
        String unit = raw.substring(split).trim().toUpperCase(Locale.US);
        if (unit.startsWith("GB") || unit.startsWith("GIB")
                || unit.startsWith("TB") || unit.startsWith("TIB")
                || "G".equals(unit)) {
            return true;
        }
        if (unit.startsWith("MB") || unit.startsWith("MIB") || "M".equals(unit)) {
            return val >= 1.0;
        }
        if (unit.startsWith("KB") || unit.startsWith("KIB") || "K".equals(unit)) {
            return val >= 1024.0;
        }
        return false;
    }

    /** 格式化仪表盘运行时长文案。 */
    private static String formatUptime(long nowElapsed) {
        long start = proxyStartElapsed;
        if (start <= 0L || nowElapsed <= start) {
            return "运行中 · 少于 1 分钟";
        }
        long mins = (nowElapsed - start) / 60000L;
        if (mins < 1L) {
            return "运行中 · 少于 1 分钟";
        }
        if (mins < 60L) {
            return "运行中 · " + mins + " 分钟";
        }
        long hrs = mins / 60L;
        long rem = mins % 60L;
        return rem == 0L
                ? ("运行中 · " + hrs + " 小时")
                : ("运行中 · " + hrs + " 小时 " + rem + " 分");
    }

    /** 采样当前 FlClash 进程（含 Go 核心线程）总 CPU 占用百分比。 */
    private static String sampleCpuPercent(long nowElapsed) {
        try {
            long cpuMs = Process.getElapsedCpuTime();
            long prevWall = lastCpuSampleElapsed;
            long prevCpu = lastCpuTimeMs;
            if (prevWall <= 0L) {
                lastCpuSampleElapsed = nowElapsed;
                lastCpuTimeMs = cpuMs;
                return cachedCpuText;
            }
            long dWall = nowElapsed - prevWall;
            if (dWall < 450L) {
                return cachedCpuText;
            }
            long dCpu = Math.max(0L, cpuMs - prevCpu);
            lastCpuSampleElapsed = nowElapsed;
            lastCpuTimeMs = cpuMs;

            double pct = (dCpu * 100.0) / (dWall * (double) CPU_CORES);
            if (pct < 0.0) pct = 0.0;
            if (pct > 100.0) pct = 100.0;

            String out;
            if (pct < 0.05) {
                out = "0%";
            } else if (pct < 10.0) {
                int tenths = (int) Math.round(pct * 10.0);
                out = (tenths % 10 == 0) ? ((tenths / 10) + "%") : ((tenths / 10) + "." + (tenths % 10) + "%");
            } else {
                out = Math.round(pct) + "%";
            }
            cachedCpuText = out;
            return out;
        } catch (Throwable t) {
            return cachedCpuText;
        }
    }

    /** 读取当前 FlClash 进程物理内存 RSS（带 3 秒缓存与字节流零分配解析）。 */
    private static String sampleMemoryText(long nowElapsed) {
        long prev = lastMemSampleElapsed;
        if (prev > 0L && (nowElapsed - prev) < MEM_SAMPLE_INTERVAL_MS) {
            return cachedMemText;
        }
        long bytes = 0L;
        synchronized (STATM_BUF) {
            byte[] buf = STATM_BUF;
            try (FileInputStream fis = new FileInputStream("/proc/self/statm")) {
            int n = fis.read(buf);
            if (n > 0) {
                int idx = 0;
                while (idx < n && buf[idx] <= ' ') idx++;
                while (idx < n && buf[idx] > ' ') idx++;
                while (idx < n && buf[idx] <= ' ') idx++;
                long pages = 0L;
                boolean hasDigit = false;
                while (idx < n) {
                    int b = buf[idx] & 0xFF;
                    if (b >= '0' && b <= '9') {
                        pages = pages * 10L + (b - '0');
                        hasDigit = true;
                        idx++;
                    } else {
                        break;
                    }
                }
                if (hasDigit && pages > 0L) {
                    bytes = pages * PAGE_SIZE;
                }
            }
            } catch (Throwable ignored) {
            }
        }
        if (bytes <= 0L) {
            try {
                Runtime rt = Runtime.getRuntime();
                bytes = Debug.getNativeHeapAllocatedSize() + (rt.totalMemory() - rt.freeMemory());
            } catch (Throwable ignored) {
            }
        }
        String out;
        if (bytes <= 0L) {
            out = "—";
        } else {
            long mbTenths = (bytes * 10L + 524288L) / (1024L * 1024L);
            if (mbTenths >= 10240L) {
                long gbTenths = (mbTenths + 51L) / 102L;
                // 精确换算 GB 一位小数：(bytes * 10) / 1073741824
                gbTenths = (bytes * 10L + 536870912L) / 1073741824L;
                out = (gbTenths / 10L) + "." + (gbTenths % 10L) + "GB";
            } else {
                long mb = Math.max(1L, (bytes + 524288L) / (1024L * 1024L));
                out = mb + "MB";
            }
        }
        lastMemSampleElapsed = nowElapsed;
        cachedMemText = out;
        return out;
    }

    /** 四格仪表盘网速格式化（适配星河岛 v8 智能列宽）：保留至多一位小数（如 24.6KB、3.8MB、214B），兼顾精度与清爽排版。 */
    static String compactTileRate(String raw) {
        if (raw == null || raw.isEmpty()) return "0B";
        int split = 0;
        while (split < raw.length()) {
            char c = raw.charAt(split);
            if ((c >= '0' && c <= '9') || c == '.') {
                split++;
            } else {
                break;
            }
        }
        if (split == 0 || split >= raw.length()) {
            return trim(raw, 8);
        }
        String numPart = raw.substring(0, split);
        String unitPart = raw.substring(split);
        try {
            double val = Double.parseDouble(numPart);
            if ("B".equalsIgnoreCase(unitPart) || val >= 1000.0) {
                return Math.round(val) + unitPart;
            }
            int dotIdx = numPart.indexOf('.');
            if (dotIdx < 0) {
                return numPart + unitPart;
            }
            int decLen = numPart.length() - dotIdx - 1;
            if (decLen <= 1) {
                return numPart + unitPart;
            }
            return String.format(Locale.US, "%.1f", val) + unitPart;
        } catch (Throwable t) {
            return trim(raw, 8);
        }
    }

    /** 双格仪表盘宽度充裕，直接保留完整网速精度与 /s 单位。 */
    static String wideTileRate(String raw) {
        if (raw == null || raw.isEmpty()) return "0B/s";
        return trim(raw, 10) + "/s";
    }

    /** 双栏大字卡（MirrorCard）主速率格式化：6 字符以内保留完整小数，超长速率智能精简防换行。 */
    static String mirrorScoreRate(String raw) {
        if (raw == null || raw.isEmpty()) return "0B/s";
        String clean = trim(raw, 10);
        if (clean.length() <= 6) {
            return clean + "/s";
        }
        return compactTileRate(clean) + "/s";
    }

    /** 按 Unicode 码点安全裁剪双栏大字卡中央节点名称，避免挤占左右速率空间或切碎 Emoji。 */
    static String compactMirrorCenterTitle(String raw) {
        if (raw == null) return "FlClash";
        String clean = raw.trim();
        if (clean.isEmpty()) return "FlClash";
        int cpCount = clean.codePointCount(0, clean.length());
        if (cpCount <= 8) {
            return clean;
        }
        int endIdx = clean.offsetByCodePoints(0, 7);
        return clean.substring(0, endIdx) + "…";
    }

    private static void refreshOpenIntent() {
        Context ctx = appCtx;
        if (ctx == null) return;
        try {
            Intent launch = ctx.getPackageManager().getLaunchIntentForPackage(IslandModule.FLCLASH);
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
                openIntent = PendingIntent.getActivity(
                        ctx, 0, launch,
                        PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            }
        } catch (Throwable t) {
            log("openIntent failed: " + t);
        }
    }

    private static void registerReceivers() {
        Context ctx = appCtx;
        if (ctx == null) return;
        try {
            // 1. 系统亮灭屏与字号配置变更广播：使用 RECEIVER_NOT_EXPORTED 隔离外部应用
            BroadcastReceiver sysReceiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    if (intent == null) return;
                    String action = intent.getAction();
                    if (Intent.ACTION_SCREEN_OFF.equals(action)) {
                        screenInteractive = false;
                        uiSubscribedUntilElapsed = 0L;
                        if (proxyRunning && activityActive) {
                            pendingSleepHold = true;
                            pushedSignature = null;
                            publish();
                        }
                    } else if (Intent.ACTION_CONFIGURATION_CHANGED.equals(action)) {
                        work().execute(() -> {
                            cachedCapPxSize = -1f;
                            pushedSignature = null;
                            lastPushElapsed = 0L;
                            if (proxyRunning && screenInteractive) {
                                publishNow();
                            }
                        });
                    } else if (Intent.ACTION_SCREEN_ON.equals(action)) {
                        pendingSleepHold = false;
                        screenInteractive = true;
                        long nowOn = SystemClock.elapsedRealtime();
                        lastCpuSampleElapsed = nowOn;
                        lastCpuTimeMs = Process.getElapsedCpuTime();
                        backoffUntilElapsed = 0L;
                        pushedSignature = null;
                        lastPushElapsed = 0L;
                        if (proxyRunning) {
                            maybeAutoReconnect(nowOn, false);
                            publish();
                        }
                    }
                }
            };
            IntentFilter sysFilter = new IntentFilter();
            sysFilter.addAction(Intent.ACTION_SCREEN_OFF);
            sysFilter.addAction(Intent.ACTION_SCREEN_ON);
            sysFilter.addAction(Intent.ACTION_CONFIGURATION_CHANGED);
            if (Build.VERSION.SDK_INT >= 33) {
                ctx.registerReceiver(sysReceiver, sysFilter, Context.RECEIVER_NOT_EXPORTED);
            } else {
                ctx.registerReceiver(sysReceiver, sysFilter);
            }

            // 2. 跨进程模块配置与状态订阅接收器：严格校验发送方 PendingIntent 内核凭据与 UID 白名单
            BroadcastReceiver ipcReceiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    if (intent == null) return;
                    Context verifyCtx = context != null ? context : ctx;
                    String action = intent.getAction();
                    if (IslandModule.ACTION_CONFIG.equals(action)) {
                        if (!IpcAuth.verifyCaller(this, verifyCtx, intent,
                                IslandModule.PACKAGE, IslandModule.SYSTEMUI)) {
                            return;
                        }
                        applyConfigBundle(intent);
                        return;
                    }
                    if (!IslandModule.ACTION_QUERY.equals(action)) {
                        return;
                    }
                    if (!IpcAuth.verifyCaller(this, verifyCtx, intent, IslandModule.PACKAGE)) {
                        return;
                    }
                    applyConfigBundle(intent);
                    boolean subscribe = intent.getBooleanExtra("subscribe", true);
                    if (!subscribe) {
                        uiSubscribedUntilElapsed = 0L;
                        return;
                    }
                    screenInteractive = queryInteractive();
                    long nowQuery = SystemClock.elapsedRealtime();
                    uiSubscribedUntilElapsed = nowQuery + UI_LEASE_MS;
                    if (suppressed) {
                        suppressed = false;
                        pushedSignature = null;
                        lastPushElapsed = 0L;
                        if (proxyRunning && screenInteractive) publish();
                    }
                    maybeAutoReconnect(nowQuery, true);
                    reportStatus(currentStateName(), proxyRunning ? lastText : "", proxyRunning, true);
                }
            };
            IntentFilter ipcFilter = new IntentFilter();
            ipcFilter.addAction(IslandModule.ACTION_QUERY);
            ipcFilter.addAction(IslandModule.ACTION_CONFIG);
            if (Build.VERSION.SDK_INT >= 33) {
                ctx.registerReceiver(ipcReceiver, ipcFilter, Context.RECEIVER_EXPORTED);
            } else {
                ctx.registerReceiver(ipcReceiver, ipcFilter);
            }
            log("authenticated ipc & non-exported system receivers registered");
        } catch (Throwable t) {
            log("status receiver failed: " + t);
        }
    }

    static boolean isForegroundService(Object service) {
        if (service == null) return false;
        WeakReference<Object> ref = activeServiceRef;
        return ref != null && ref.get() == service;
    }

    private static String currentStateName() {
        IslandClient c = client;
        return (c == null || c.getState() == null) ? "WAITING" : c.getState().name();
    }

    private static String sanitizeNotificationTag(String tag) {
        if (tag == null) return null;
        String trimmed = tag.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    static void onForeground(Object service, int notificationId, Notification n) {
        onForeground(service, null, notificationId, n);
    }

    private static void onForeground(Object service, String notificationTag, int notificationId, Notification n) {
        if (n == null) return;
        try {
            if (service != null) {
                activeServiceRef = new WeakReference<>(service);
                foregroundDetached = false;
            }
            Bundle extras = n.extras;
            if (extras == null) return;
            CharSequence t = extras.getCharSequence(Notification.EXTRA_TITLE);
            CharSequence x = extras.getCharSequence(Notification.EXTRA_TEXT);
            String title = t != null ? t.toString().trim() : "";
            String text = x != null ? x.toString().trim() : "";
            if (text.isEmpty()) return;

            String normTitle = title.isEmpty() ? "FlClash" : title;
            long nowElapsed = SystemClock.elapsedRealtime();
            boolean wasRunning = proxyRunning;
            if (!wasRunning || proxyStartElapsed <= 0L) {
                proxyStartElapsed = nowElapsed;
                lastCpuSampleElapsed = nowElapsed;
                lastCpuTimeMs = Process.getElapsedCpuTime();
            }

            String cleanTag = (service != null) ? null : sanitizeNotificationTag(notificationTag);
            String prevTag = lastNotificationTag;
            boolean sameTag = (cleanTag == null) ? (prevTag == null) : cleanTag.equals(prevTag);

            boolean sameRaw = wasRunning
                    && notificationId == lastNotificationId
                    && sameTag
                    && normTitle.equals(lastTitle)
                    && text.equals(lastText);

            proxyRunning = true;
            lastNotificationId = notificationId;
            if (service != null || cleanTag != null) {
                lastNotificationTag = cleanTag;
            }
            lastTitle = normTitle;
            lastText = text;

            if (!sameRaw || lastActionIntent == null) {
                String actLabel = null;
                PendingIntent actIntent = null;
                Notification.Action[] actions = n.actions;
                if (actions != null) {
                    for (Notification.Action a : actions) {
                        if (a != null && a.actionIntent != null) {
                            CharSequence label = a.title;
                            String s = label != null ? label.toString().trim() : "";
                            actLabel = s.isEmpty() ? "停止" : s;
                            actIntent = a.actionIntent;
                            break;
                        }
                    }
                }
                lastActionLabel = actLabel;
                lastActionIntent = actIntent;
            }

            boolean uiSub = isUiSubscribed();
            if (uiSub) {
                reportStatus(currentStateName(), text, true, false);
            }
            if (!screenInteractive && !uiSub) {
                return;
            }
            if (screenInteractive) {
                maybeAutoReconnect(nowElapsed, false);
            }

            if (sameRaw && activityActive && !suppressed && !uiSub) {
                boolean hasRichMetrics = "dashboard".equals(cardStyle) || "mirror".equals(cardStyle);
                long curMin = (proxyStartElapsed > 0L && nowElapsed > proxyStartElapsed)
                        ? ((nowElapsed - proxyStartElapsed) / 60000L) : 0L;
                long heartbeatWindow = (hasRichMetrics && "all".equals(dashboardMetrics))
                        ? IDLE_DASH_ALL_HEARTBEAT_MS
                        : IDLE_HEARTBEAT_MS;
                boolean uptimeUnchanged = !hasRichMetrics || (curMin == lastPushedUptimeMin);
                boolean metricsUnchanged = (computeMetricsStamp(appCtx) == lastPushedMetricsStamp);
                if (uptimeUnchanged && metricsUnchanged && (nowElapsed - lastPushElapsed) < heartbeatWindow) {
                    return;
                }
            }
            publish();
        } catch (Throwable e) {
            log("onForeground err: " + e);
        }
    }

    /** 兼容 NotificationManager.notify 刷新活跃前台通知：仅在代理运行且通知 ID 完全匹配时无缝接力更新并记录 tag。 */
    static void onNotificationPosted(String notificationTag, int notificationId, Notification n) {
        if (!proxyRunning || notificationId <= 0 || notificationId != lastNotificationId || n == null) {
            return;
        }
        onForeground(null, notificationTag, notificationId, n);
    }

    /** 记录前台服务调用了 STOP_FOREGROUND_DETACH（未立刻删除通知），供后续 NotificationManager.cancelAll 精确判定。 */
    static void onForegroundDetached(Object service) {
        if (isForegroundService(service)) {
            foregroundDetached = true;
        }
    }

    /** 兼容先解绑前台服务再通过 NotificationManager.cancel / cancelAll 移除通知的退场流程。 */
    static void onNotificationCancelled(String notificationTag, int notificationId, boolean cancelAll) {
        if (!proxyRunning || lastNotificationId <= 0) {
            return;
        }
        if (cancelAll) {
            WeakReference<Object> ref = activeServiceRef;
            if (!foregroundDetached && ref != null && ref.get() != null) {
                return;
            }
            onStopForeground(null, "nm_cancelAll");
            return;
        }
        if (notificationId != lastNotificationId) {
            return;
        }
        String cleanTag = sanitizeNotificationTag(notificationTag);
        String prevTag = lastNotificationTag;
        boolean sameTag = (cleanTag == null) ? (prevTag == null) : cleanTag.equals(prevTag);
        if (!sameTag) {
            return;
        }
        onStopForeground(null, "nm_cancel");
    }

    /** 按通知动作真实语义生成收尾文案：动作含「暂停/Pause」时显示「已暂停」，其余统一如实显示「已停止」。 */
    static String resolveOutroText(String actionLabel) {
        if (actionLabel != null) {
            String s = actionLabel.trim();
            if (s.contains("暂停") || "pause".equalsIgnoreCase(s)) {
                return "已暂停";
            }
        }
        return "已停止";
    }

    /** 横屏纵向胶囊简短文字：按星河岛横屏规范控制在单侧「箭头 + 数字 + 单位」四行分组以内，不含水平平衡空格。 */
    static String resolveLandscapeRateText(String mode, String upRaw, String downRaw) {
        if ("up".equals(mode)) {
            return "↑" + compactTileRate(upRaw);
        }
        if ("both".equals(mode)
                && parseRateBytesPerSec(downRaw) <= 0L
                && parseRateBytesPerSec(upRaw) > 0L) {
            return "↑" + compactTileRate(upRaw);
        }
        return "↓" + compactTileRate(downRaw);
    }

    static void onStopForeground(Object service, String what) {
        if (service != null && !isForegroundService(service)) {
            return;
        }
        final boolean wasRunning = proxyRunning;
        final String outroText = resolveOutroText(lastActionLabel);
        proxyRunning = false;
        foregroundDetached = false;
        pendingSleepHold = false;
        proxyStartElapsed = 0L;
        lastText = "";
        lastNotificationTag = null;
        activeServiceRef = null;
        lastPushResult = "";
        work().execute(() -> {
            try {
                boolean shouldEnd = wasRunning || activityActive;
                resetPushedState();
                IslandClient c = client;
                if (c != null && shouldEnd) {
                    IslandResult r;
                    try {
                        r = c.end(CARD_ID, new Outro(true, outroText));
                    } catch (Throwable fallback) {
                        r = c.end(CARD_ID);
                    }
                    log("service " + what + " -> end(" + outroText + ") " + r);
                }
                reportStatus(currentStateName(), "", false, false);
            } catch (Throwable e) {
                log("onStop err: " + e);
            }
        });
    }

    private static void resetPushedState() {
        pushedSignature = null;
        lastPushElapsed = 0L;
        lastPushedUptimeMin = -1L;
        lastPushedMetricsStamp = -1L;
        activityActive = false;
    }

    private static void publish() {
        work().execute(Bridge::publishNow);
    }

    private static boolean isUiSubscribed() {
        return SystemClock.elapsedRealtime() < uiSubscribedUntilElapsed;
    }

    private static void reportStatus(String state, String text, boolean running, boolean force) {
        if (!force && !isUiSubscribed()) return;
        Context ctx = appCtx;
        if (ctx == null) return;
        try {
            Intent i = new Intent(IslandModule.ACTION_STATUS);
            i.setPackage(IslandModule.PACKAGE);
            if (state != null) i.putExtra("state", state);
            if (text != null) i.putExtra("text", text);
            i.putExtra("title", lastTitle);
            i.putExtra("running", running);
            i.putExtra(IslandModule.KEY_BRIDGE_VER, IslandModule.VERSION_CODE);
            i.putExtra(IslandModule.KEY_HOST_PROTO, verifiedHostProto);
            i.putExtra(IslandModule.KEY_LAST_RESULT, lastPushResult);
            if (running) {
                long nowElapsed = SystemClock.elapsedRealtime();
                i.putExtra("uptime", formatUptime(nowElapsed));
                i.putExtra("cpu", sampleCpuPercent(nowElapsed));
                i.putExtra("mem", sampleMemoryText(nowElapsed));
                if (lastActionLabel != null && !lastActionLabel.isEmpty()) {
                    i.putExtra("action_label", lastActionLabel);
                }
            }
            IpcAuth.attachCallerToken(ctx, i);
            ctx.sendBroadcast(i);
        } catch (Throwable t) {
            log("reportStatus failed: " + t);
        }
    }

    private static void publishNow() {
        try {
            if (!proxyRunning) {
                pendingSleepHold = false;
                return;
            }
            boolean sleepHold = pendingSleepHold && !screenInteractive;
            if (!screenInteractive && !sleepHold && !isUiSubscribed()) return;
            IslandClient c = client;
            if (c == null || suppressed || !c.isReady()) {
                if (sleepHold && suppressed) {
                    pendingSleepHold = false;
                }
                return;
            }
            long now = SystemClock.elapsedRealtime();
            if (!sleepHold && now < backoffUntilElapsed) {
                scheduleRateLimitRetry();
                return;
            }

            String title = trim(lastTitle, 100);
            String text = trim(lastText, 256);
            if (text.isEmpty()) return;

            String actionLabel = lastActionLabel;
            String mode = capsuleMode;
            String cAlign = capsuleAlign;
            String cStyle = cardStyle;
            String dMetrics = dashboardMetrics;
            String dIcon = dashboardIcon;
            String accent = accentKey;
            boolean satRing = satelliteRing;
            String lockVis = lockVisibility;
            boolean isDashboard = "dashboard".equals(cStyle);
            boolean isMirror = "mirror".equals(cStyle);

            splitSpeedInto(text, WORK_SPEED_BUF);
            String upRaw = WORK_SPEED_BUF[0].isEmpty() ? "0B" : WORK_SPEED_BUF[0];
            String downRaw = WORK_SPEED_BUF[1].isEmpty() ? "0B" : WORK_SPEED_BUF[1];
            int satStep = satRing ? computeSatelliteStep(mode, upRaw, downRaw) : 0;

            String rawUptime = "";
            String upTileVal = "";
            String downTileVal = "";
            String cpuTileVal = "";
            String memTileVal = "";
            if (isDashboard || isMirror) {
                rawUptime = formatUptime(now);
                if (isMirror) {
                    upTileVal = mirrorScoreRate(upRaw);
                    downTileVal = mirrorScoreRate(downRaw);
                    if (!"both".equals(dMetrics)) {
                        cpuTileVal = sampleCpuPercent(now);
                        memTileVal = sampleMemoryText(now);
                    }
                } else if ("both".equals(dMetrics)) {
                    upTileVal = wideTileRate(upRaw);
                    downTileVal = wideTileRate(downRaw);
                } else {
                    upTileVal = compactTileRate(upRaw);
                    downTileVal = compactTileRate(downRaw);
                    cpuTileVal = sampleCpuPercent(now);
                    memTileVal = sampleMemoryText(now);
                }
            }

            String notifTag = lastNotificationTag;
            long metricsStamp = computeMetricsStamp(appCtx);
            StringBuilder sb = SIG_SB;
            sb.setLength(0);
            sb.append(mode).append('|').append(cAlign).append('|').append(cStyle).append('|')
                    .append(dMetrics).append('|').append(dIcon).append('|').append(accent).append('|')
                    .append(satRing).append('|').append(lockVis).append('|').append(satStep).append('|').append(metricsStamp).append('|')
                    .append(title).append('|').append(notifTag == null ? "" : notifTag).append('|')
                    .append(actionLabel == null ? "" : actionLabel).append('|');
            if (isDashboard || isMirror) {
                sb.append(rawUptime).append('|').append(upTileVal).append('|').append(downTileVal)
                        .append('|').append(cpuTileVal).append('|').append(memTileVal);
            } else {
                sb.append(upRaw).append('|').append(downRaw);
            }
            String prevSig = pushedSignature;
            if (activityActive && !sleepHold && prevSig != null && prevSig.contentEquals(sb)
                    && (now - lastPushElapsed) < IDLE_HEARTBEAT_MS) {
                return;
            }
            String sig = (prevSig != null && prevSig.contentEquals(sb)) ? prevSig : sb.toString();

            String upText = "↑" + upRaw;
            String downText = "↓" + downRaw;
            int accentArgb = Icons.dashboardAccentColor(accent);

            IslandImage leadImg = resolveCapsuleImage(dIcon, accent);
            Capsule.Builder capsuleBuilder = new Capsule.Builder(leadImg);
            if ("down".equals(mode)) {
                Integer trailColor = isHighSpeedRate(downRaw) ? Integer.valueOf(accentArgb) : null;
                capsuleBuilder.setTrailing(CapsuleTrailing.number(trim(downText, 64), trailColor));
            } else if ("up".equals(mode)) {
                Integer trailColor = isHighSpeedRate(upRaw) ? Integer.valueOf(accentArgb) : null;
                capsuleBuilder.setTrailing(CapsuleTrailing.number(trim(upText, 64), trailColor));
            } else {
                capsuleBuilder.setLabel(trim(upText, 32));
                String trailStr = "compact".equals(cAlign)
                        ? trim(downText, 64)
                        : trim(balanceCapsuleRightByPixel(upText, downText), 512);
                Integer trailColor = isHighSpeedRate(downRaw) ? Integer.valueOf(accentArgb) : null;
                capsuleBuilder.setTrailing(CapsuleTrailing.number(trailStr, trailColor));
            }
            if (satStep > 0) {
                float satFrac = Math.max(0.05f, Math.min(1.0f, satStep * 0.05f));
                if (!Float.isNaN(satFrac) && !Float.isInfinite(satFrac)) {
                    capsuleBuilder.setSatellite(
                            Satellite.progress(satFrac, leadImg, Integer.valueOf(accentArgb)));
                }
            }
            Capsule capsule = capsuleBuilder.build();

            String rawSubtitle = cardSubtitle(upText, downText);
            IslandImage cardImg = isMirror ? null : resolveCardImage(dIcon, accent);
            IslandCard builtCard;
            if (isMirror) {
                // 星流宿主 MIRROR 模板在设置 centerText 时隐藏 score 字段，并将 leftName / centerText / rightName
                // 渲染为左中右三列大号高亮白字主行，下方对应渲染 leftNote / detail / rightNote 副行
                boolean showSysNotes = !"both".equals(dMetrics);
                String leftMain = trim("↑ " + upTileVal, 32);
                String rightMain = trim("↓ " + downTileVal, 32);
                String leftNote = showSysNotes ? trim("CPU " + cpuTileVal, 32) : "上传速率";
                String rightNote = showSysNotes ? trim("内存 " + memTileVal, 32) : "下载速率";
                MirrorSide leftSide = new MirrorSide(leftMain, null, null, leftNote);
                MirrorSide rightSide = new MirrorSide(rightMain, null, null, rightNote);
                String cleanTitle = title.trim().isEmpty() ? "FlClash" : trim(title.trim(), 128);
                String centerNode = trim(compactMirrorCenterTitle(cleanTitle), 32);
                MirrorCard.Builder mc = new MirrorCard.Builder(cleanTitle, leftSide, rightSide)
                        .setCenterText(centerNode);
                if (!rawUptime.trim().isEmpty()) {
                    mc.setDetail(trim(rawUptime.trim(), 128));
                }
                builtCard = mc.build();
            } else if (isDashboard) {
                String stopLabel = (actionLabel == null || actionLabel.isEmpty()) ? "停止" : actionLabel;
                DetailsCard.Builder dc = new DetailsCard.Builder(trim(title, 128))
                        .setSubtitle(trim(rawUptime, 256));
                if (cardImg != null) {
                    dc.setImage(cardImg);
                }

                if ("both".equals(dMetrics)) {
                    dc.addDetail("↑ 上传", upTileVal)
                            .addDetail("↓ 下载", downTileVal);
                } else {
                    dc.addDetail("↑ 上传", upTileVal)
                            .addDetail("↓ 下载", downTileVal)
                            .addDetail("CPU", cpuTileVal)
                            .addDetail("内存", memTileVal);
                }
                dc.addButton(new TextButton(ACTION_BUTTON_ID, trim(stopLabel, 16), ButtonStyle.DESTRUCTIVE));
                dc.setButtonLayout(new ButtonLayout(
                        1,
                        ButtonLayout.RowFill.EQUAL,
                        ButtonLayout.LoneFill.FULL,
                        ButtonLayout.LoneAlign.CENTER));
                builtCard = dc.build();
            } else {
                GenericCard.Builder gc = new GenericCard.Builder(trim(title, 128))
                        .setSubtitle(trim(rawSubtitle, 256));
                if (cardImg != null) {
                    gc.setImage(cardImg);
                }
                if (actionLabel != null) {
                    String stopLabel = actionLabel.isEmpty() ? "停止" : actionLabel;
                    gc.addButton(new TextButton(ACTION_BUTTON_ID, trim(stopLabel, 32), ButtonStyle.DESTRUCTIVE));
                }
                builtCard = gc.build();
            }

            String landscapeRate = resolveLandscapeRateText(mode, upRaw, downRaw);
            IslandActivity.Builder builder =
                    new IslandActivity.Builder(CARD_ID, capsule, builtCard)
                            .setPriority(Priority.DEFAULT)
                            .setAlertOnStart(false)
                            .setAlertOnUpdate(false)
                            .setLockScreenVisibility(resolveLockScreenVisibility(lockVis))
                            .setAccentColor(accentArgb)
                            .setLandscapeText(trim(landscapeRate, 32))
                            .setContentDescription("网速 " + rawSubtitle);
            if (screenInteractive && !sleepHold) {
                builder.setStaleAt(System.currentTimeMillis() + STALE_TIMEOUT_MS)
                        .setDismissPolicy(DismissPolicy.afterMillis(DISMISS_TIMEOUT_MS));
            } else {
                builder.setDismissPolicy(DismissPolicy.untilEnded());
            }
            int notifId = lastNotificationId;
            if (notifId > 0) {
                if (notifTag != null && !notifTag.isEmpty()) {
                    builder.setOwnNotification(notifId, notifTag);
                } else {
                    builder.setOwnNotification(notifId);
                }
            }
            if (openIntent == null) {
                refreshOpenIntent();
            }
            PendingIntent open = openIntent;
            if (open != null) {
                builder.setOpenIntent(open);
            }

            IslandActivity activity = builder.build();
            String prevRes = lastPushResult;
            IslandResult r = activityActive ? c.update(activity) : c.start(activity);
            if (r == IslandResult.OK || r.getAccepted()) {
                if (sleepHold) {
                    pendingSleepHold = false;
                }
                lastPushResult = "";
                activityActive = true;
                pushedSignature = sig;
                lastPushElapsed = now;
                lastPushedMetricsStamp = metricsStamp;
                lastPushedUptimeMin = (proxyStartElapsed > 0L && now > proxyStartElapsed)
                        ? ((now - proxyStartElapsed) / 60000L) : 0L;
                if (!prevRes.isEmpty()) {
                    reportStatus(currentStateName(), lastText, proxyRunning, false);
                }
            } else if (r == IslandResult.RATE_LIMITED || r == IslandResult.BUSY) {
                backoffUntilElapsed = now + 300L;
                scheduleRateLimitRetry();
            } else if (r == IslandResult.NO_PERMISSION
                    || r == IslandResult.SOURCE_DISABLED
                    || r == IslandResult.KIND_DISABLED) {
                lastPushResult = r.name();
                pendingSleepHold = false;
                resetPushedState();
                suppressed = true;
                log("suppressed after " + r);
                reportStatus(currentStateName(), lastText, proxyRunning, false);
            } else if (r == IslandResult.NOT_CONNECTED) {
                if (sleepHold) {
                    pendingSleepHold = false;
                }
                resetPushedState();
                if (screenInteractive) {
                    maybeAutoReconnect(now, false);
                }
            } else {
                lastPushResult = r != null ? r.name() : "INVALID";
                if (sleepHold) {
                    pendingSleepHold = false;
                }
                resetPushedState();
                reportStatus(currentStateName(), lastText, proxyRunning, false);
            }
        } catch (Throwable e) {
            log("publish err: " + e);
        }
    }

    private static void sendStopAction() {
        work().execute(() -> {
            long now = SystemClock.elapsedRealtime();
            if (now - lastStopClickElapsed < 600L) {
                return;
            }
            lastStopClickElapsed = now;
            try {
                // 优先直接触发通知栏按钮自带的原生 PendingIntent，避免后台 startActivity 打断全屏游戏或视频焦点
                if (trySendNativeStopPendingIntent()) {
                    work().schedule(() -> {
                        if (proxyRunning) {
                            relayStopThroughSystemUi();
                        }
                    }, 400L, TimeUnit.MILLISECONDS);
                } else {
                    relayStopThroughSystemUi();
                }
            } catch (Throwable e) {
                log("sendStopAction err: " + e);
            }
        });
    }

    private static boolean trySendNativeStopPendingIntent() {
        PendingIntent p = lastActionIntent;
        if (p == null) return false;
        try {
            p.send();
            log("native stop pendingIntent sent");
            return true;
        } catch (Throwable t) {
            log("native stop pendingIntent failed: " + t);
            return false;
        }
    }

    private static boolean relayStopThroughSystemUi() {
        Context ctx = appCtx;
        if (ctx == null) return false;
        try {
            Intent i = new Intent(IslandModule.ACTION_RELAY_STOP);
            i.setPackage(IslandModule.SYSTEMUI);
            IpcAuth.attachCallerToken(ctx, i);
            ctx.sendBroadcast(i);
            return true;
        } catch (Throwable t) {
            log("relayStop failed: " + t);
            return false;
        }
    }

    /** 按 UTF-16 安全上限裁剪字符串：若截断点落在 Emoji 高代理项上则自动退一位，防止跨进程出现乱码方块。 */
    private static String trim(String s, int max) {
        if (s == null || max <= 0) return "";
        if (s.length() <= max) return s;
        int end = max;
        if (Character.isHighSurrogate(s.charAt(end - 1))) {
            end--;
        }
        return end <= 0 ? "" : s.substring(0, end);
    }

    static String[] splitSpeed(String text) {
        String[] out = new String[2];
        splitSpeedInto(text, out);
        return out;
    }

    private static void splitSpeedInto(String text, String[] out) {
        String up = "";
        String down = "";
        if (text != null) {
            int i = text.indexOf('↑');
            int j = text.indexOf('↓');
            if (i >= 0 && j >= 0) {
                if (i < j) {
                    up = text.substring(0, i);
                    down = text.substring(i + 1, j);
                } else {
                    down = text.substring(0, j);
                    up = text.substring(j + 1, i);
                }
            } else if (i > 0) {
                up = text.substring(0, i);
            } else if (j > 0) {
                down = text.substring(0, j);
            } else {
                up = text;
            }
        }
        out[0] = normalizeRate(up);
        out[1] = normalizeRate(down);
    }

    private static String normalizeRate(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        if (s.endsWith("/s") || s.endsWith("/S")) {
            s = s.substring(0, s.length() - 2).trim();
        }
        if (s.indexOf(' ') >= 0) {
            StringBuilder sb = new StringBuilder(s.length());
            for (int k = 0; k < s.length(); k++) {
                char c = s.charAt(k);
                if (c != ' ') sb.append(c);
            }
            s = sb.toString();
        }
        return s;
    }

    static String cardSubtitle(String upText, String downText) {
        String up = upText == null ? "" : upText.replace("↑", "").trim();
        String down = downText == null ? "" : downText.replace("↓", "").trim();
        if (up.isEmpty() && down.isEmpty()) return "网速";
        StringBuilder sb = new StringBuilder();
        if (!up.isEmpty()) sb.append(up).append(" ↑");
        if (!down.isEmpty()) {
            if (sb.length() > 0) sb.append("  ");
            sb.append(down).append(" ↓");
        }
        return sb.toString();
    }

    private static final class Cb extends IslandCallback {
        @Override
        public void onStateChanged(final IslandClient.State state) {
            log("state -> " + state);
            work().execute(() -> {
                if (state == IslandClient.State.WAITING || state == IslandClient.State.NOT_INSTALLED) {
                    lastPushResult = "";
                    resetPushedState();
                }
                reportStatus(state == null ? null : state.name(), proxyRunning ? lastText : "", proxyRunning, false);
                if (state == IslandClient.State.READY) {
                    suppressed = false;
                    backoffUntilElapsed = 0L;
                    resetPushedState();
                    IslandClient c = client;
                    boolean stillOnIsland = false;
                    if (c != null) {
                        try {
                            List<String> mine = c.listMine();
                            stillOnIsland = (mine != null && mine.contains(CARD_ID));
                        } catch (Throwable t) {
                            log("listMine err: " + t);
                        }
                    }
                    if (proxyRunning) {
                        activityActive = stillOnIsland;
                        if (screenInteractive || pendingSleepHold || !stillOnIsland) {
                            if (!screenInteractive && !pendingSleepHold) {
                                // 息屏期间星流重连导致内容丢失：静默补推一帧无过时时间的保活态后继续休眠
                                pendingSleepHold = true;
                            }
                            publishNow();
                        }
                    } else if (stillOnIsland && c != null) {
                        try {
                            IslandResult er = c.end(CARD_ID);
                            log("ready cleanup residual card -> " + er);
                        } catch (Throwable ignored) {
                        }
                    }
                }
            });
        }

        @Override
        public void onAction(String activityId, String actionId) {
            log("onAction " + activityId + "/" + actionId);
            if (CARD_ID.equals(activityId) && ACTION_BUTTON_ID.equals(actionId)) {
                sendStopAction();
            }
        }

        @Override
        public void onDismissed(final String activityId) {
            // 星河岛 v8 规范：沿主岛长边滑隐收起后内容仍在岛上保留（并未结束），
            // 保留 activityActive 与 pushedSignature 可维持静止期节流，并确保息屏前正常发送清除 setStaleAt 的保活帧。
            log("onDismissed (retained on island) " + activityId);
        }

        @Override
        public void onEnded(final String activityId, final EndReason reason) {
            log("onEnded " + activityId + " " + reason);
            if (CARD_ID.equals(activityId)) {
                work().execute(Bridge::resetPushedState);
            }
        }
    }
}
