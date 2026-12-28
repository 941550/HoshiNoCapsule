package com.hoshinocapsule;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Process;
import android.os.SystemClock;
import java.lang.reflect.Method;

/**
 * 跨进程广播发送方身份校验（防止第三方应用伪造广播篡改配置、伪造状态或触发停止代理）：
 * 1. 发送方通过 setPackage(targetPkg) 定向发送广播，并附带系统 ActivityManagerService 签发的不可变 PendingIntent 凭据；
 * 2. 接收方校验 PendingIntent.getCreatorPackage() 与 getCreatorUid() 命中白名单包名及系统真实 UID（带进程内 UID 缓存消除重复 Binder 查询）；
 * 3. Android 14+（API 34+）叠加校验 BroadcastReceiver.getSentFromPackage() / getSentFromUid()，任一不匹配直接拒绝。
 */
final class IpcAuth {
    static final String EXTRA_CALLER_TOKEN = "com.hoshinocapsule.extra.CALLER_TOKEN";
    private static final String ACTION_CALLER_IDENTITY = "com.hoshinocapsule.CALLER_IDENTITY";

    private static final long UID_CACHE_TTL_MS = 60000L;
    private static final int UID_VISIBILITY_RESTRICTED = -2;

    private static final String[] CACHED_PKGS = new String[4];
    private static final int[] CACHED_UIDS = new int[4];
    private static final long[] CACHED_EXPIRES = new long[4];

    private static volatile PendingIntent cachedSelfToken;
    private static volatile String cachedSelfPkg;

    private static final Method GET_SENT_FROM_PKG;
    private static final Method GET_SENT_FROM_UID;

    static {
        Method mPkg = null;
        Method mUid = null;
        if (Build.VERSION.SDK_INT >= 34) {
            try {
                mPkg = BroadcastReceiver.class.getMethod("getSentFromPackage");
                mUid = BroadcastReceiver.class.getMethod("getSentFromUid");
            } catch (Throwable ignored) {
            }
        }
        GET_SENT_FROM_PKG = mPkg;
        GET_SENT_FROM_UID = mUid;
    }

    private IpcAuth() {}

    /** 为发出的定向广播附加当前进程的系统级 PendingIntent 身份凭据。 */
    static void attachCallerToken(Context ctx, Intent outIntent) {
        if (ctx == null || outIntent == null) return;
        PendingIntent token = obtainSelfToken(ctx);
        if (token != null) {
            outIntent.putExtra(EXTRA_CALLER_TOKEN, token);
        }
    }

    private static PendingIntent obtainSelfToken(Context ctx) {
        String pkg = ctx.getPackageName();
        PendingIntent existing = cachedSelfToken;
        if (existing != null && pkg != null && pkg.equals(cachedSelfPkg)) {
            return existing;
        }
        try {
            Intent idIntent = new Intent(ACTION_CALLER_IDENTITY);
            if (pkg != null) {
                idIntent.setPackage(pkg);
            }
            PendingIntent created = PendingIntent.getBroadcast(
                    ctx, 0, idIntent, PendingIntent.FLAG_IMMUTABLE);
            if (created != null) {
                cachedSelfPkg = pkg;
                cachedSelfToken = created;
            }
            return created;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 校验广播发送方包名与 UID 是否属于允许的白名单进程（默认拒绝）。 */
    static boolean verifyCaller(BroadcastReceiver receiver, Context ctx,
                                Intent intent, String... allowedPackages) {
        if (ctx == null || intent == null || allowedPackages == null || allowedPackages.length == 0) {
            return false;
        }
        try {
            String expectedAction = intent.getAction();
            if (expectedAction == null || expectedAction.isEmpty()) {
                return false;
            }

            PendingIntent token = intent.getParcelableExtra(EXTRA_CALLER_TOKEN);
            if (token == null) {
                return false;
            }
            String creatorPkg = token.getCreatorPackage();
            int creatorUid = token.getCreatorUid();
            if (creatorPkg == null || creatorPkg.isEmpty() || creatorUid <= 0) {
                return false;
            }
            if (!isAllowed(creatorPkg, allowedPackages)) {
                return false;
            }
            if (!matchesPackageUid(ctx, creatorPkg, creatorUid)) {
                return false;
            }

            if (Build.VERSION.SDK_INT >= 34 && receiver != null) {
                if (GET_SENT_FROM_UID != null) {
                    Object uidObj = GET_SENT_FROM_UID.invoke(receiver);
                    if (uidObj instanceof Integer) {
                        int sentUid = ((Integer) uidObj).intValue();
                        if (sentUid > 0 && sentUid != creatorUid) {
                            return false;
                        }
                    }
                }
                if (GET_SENT_FROM_PKG != null) {
                    Object pkgObj = GET_SENT_FROM_PKG.invoke(receiver);
                    if (pkgObj instanceof String) {
                        String sentPkg = (String) pkgObj;
                        if (!sentPkg.isEmpty() && (!sentPkg.equals(creatorPkg)
                                || !isAllowed(sentPkg, allowedPackages))) {
                            return false;
                        }
                    }
                }
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean isAllowed(String pkg, String[] allowedPackages) {
        for (String allowed : allowedPackages) {
            if (allowed != null && allowed.equals(pkg)) {
                return true;
            }
        }
        return false;
    }

    private static boolean matchesPackageUid(Context ctx, String pkg, int uid) {
        if (pkg.equals(ctx.getPackageName())) {
            int selfUid = Process.myUid();
            return selfUid > 0 && selfUid == uid;
        }
        long now = SystemClock.elapsedRealtime();
        int cachedUid = 0;
        synchronized (CACHED_PKGS) {
            for (int i = 0; i < CACHED_PKGS.length; i++) {
                if (pkg.equals(CACHED_PKGS[i])) {
                    if (now < CACHED_EXPIRES[i]) {
                        cachedUid = CACHED_UIDS[i];
                    }
                    break;
                }
            }
        }
        if (cachedUid > 0 && cachedUid == uid) {
            return true;
        }
        if (cachedUid == UID_VISIBILITY_RESTRICTED) {
            return uid >= 1000;
        }
        try {
            int installedUid = ctx.getPackageManager().getPackageUid(pkg, 0);
            if (installedUid > 0) {
                cachePackageUid(pkg, installedUid, now + UID_CACHE_TTL_MS);
                return installedUid == uid;
            }
            return uid >= 1000;
        } catch (PackageManager.NameNotFoundException | SecurityException e) {
            // 宿主进程被限制读取应用列表或开启 HMA 时缓存受限状态，避免每秒重复跨进程查询抛异常
            cachePackageUid(pkg, UID_VISIBILITY_RESTRICTED, now + UID_CACHE_TTL_MS);
            return uid >= 1000;
        } catch (Throwable t) {
            return false;
        }
    }

    private static void cachePackageUid(String pkg, int uidOrFlag, long expireAt) {
        synchronized (CACHED_PKGS) {
            int emptySlot = -1;
            int oldestSlot = 0;
            long oldestExpire = Long.MAX_VALUE;
            for (int i = 0; i < CACHED_PKGS.length; i++) {
                if (pkg.equals(CACHED_PKGS[i])) {
                    CACHED_UIDS[i] = uidOrFlag;
                    CACHED_EXPIRES[i] = expireAt;
                    return;
                }
                if (CACHED_PKGS[i] == null && emptySlot < 0) {
                    emptySlot = i;
                }
                if (CACHED_EXPIRES[i] < oldestExpire) {
                    oldestExpire = CACHED_EXPIRES[i];
                    oldestSlot = i;
                }
            }
            int slot = emptySlot >= 0 ? emptySlot : oldestSlot;
            CACHED_PKGS[slot] = pkg;
            CACHED_UIDS[slot] = uidOrFlag;
            CACHED_EXPIRES[slot] = expireAt;
        }
    }
}
