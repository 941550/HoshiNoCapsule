package com.hoshinocapsule;

import android.app.Activity;
import android.app.Dialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import com.astraisland.sdk.IslandClient;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** 模块首页：显示实时上下行速率、进程连接状态、快捷操作与设备信息。 */
public class MainActivity extends Activity {
    public static final String PACKAGE = IslandModule.PACKAGE;
    public static final String ACTION_STATUS = IslandModule.ACTION_STATUS;
    public static final String ACTION_QUERY = IslandModule.ACTION_QUERY;

    private static final int STATE_GREY = 0;
    private static final int STATE_OK = 1;
    private static final int STATE_WARN = 2;
    private static final int STATE_ERR = 3;

    private static final long HEARTBEAT_MS = 3500L;
    private static Bitmap cachedRoundLauncherBmp;
    private static int cachedRoundLauncherPx = -1;

    private Ui ui;
    private String signature;
    private ScrollView homeScroll;
    private boolean envDrawerOpen = false;
    private boolean guideDrawerOpen = false;

    // 主视觉实时状态与双速率舱引用
    private TextView heroLiveBadge;
    private ImageView heroNodeBadgeIcon;
    private TextView heroNodeTag;
    private String shownBadgeSig = "";
    private TextView upSpeedVal;
    private TextView downSpeedVal;
    private TextView sysuiStatus;
    private TextView flClashStatus;
    private TextView islandStatus;
    private TextView streamStatus;
    private TextView hintTv;

    private Dialog activeDialog;

    private boolean gotFlClash;
    private boolean gotSysUi;
    private boolean freshFlClashReply;
    private boolean freshSysUiReply;
    private boolean proxyActiveNow;
    private String lastIslandState;
    private String lastPushResult = "";
    private boolean receiverRegistered = false;
    private boolean holdingLiveSub = false;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable timeoutTask = this::afterTimeout;
    private final Runnable heartbeatTask = new Runnable() {
        @Override
        public void run() {
            sendQuery(true);
            handler.postDelayed(this, HEARTBEAT_MS);
        }
    };

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null) return;
            if (!IpcAuth.verifyCaller(this, context != null ? context : MainActivity.this,
                    intent, IslandModule.FLCLASH, IslandModule.SYSTEMUI)) {
                return;
            }
            int sys = intent.getIntExtra("sysui", -1);
            if (sys == 0 || sys == 1) {
                freshSysUiReply = true;
            }
            if (intent.hasExtra("running")
                    || intent.getStringExtra("state") != null
                    || intent.getStringExtra("text") != null) {
                freshFlClashReply = true;
            }
            Ui.LiveSnapshot.updateFromStatusIntent(intent);
            if (sys == 1) {
                refreshStreamVersion();
            }
            applyState(
                    intent.getStringExtra("state"),
                    sys,
                    intent.getStringExtra("text"),
                    intent.getStringExtra("title"),
                    intent.hasExtra("running") ? Boolean.valueOf(intent.getBooleanExtra("running", false)) : null,
                    intent.hasExtra(IslandModule.KEY_LAST_RESULT)
                            ? intent.getStringExtra(IslandModule.KEY_LAST_RESULT) : null);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ui = new Ui(this);
        signature = ui.signature();
        setTheme(ui.activityThemeRes());
        super.onCreate(savedInstanceState);
        if (Build.VERSION.SDK_INT >= 24) {
            try {
                deleteSharedPreferences("telemetry");
            } catch (Throwable ignored) {
            }
        }
        int restoredY = 0;
        if (savedInstanceState != null) {
            restoredY = savedInstanceState.getInt("home_scroll_y", 0);
            envDrawerOpen = savedInstanceState.getBoolean("home_env_open", false);
            guideDrawerOpen = savedInstanceState.getBoolean("home_guide_open", false);
        }
        ui.setupStatusBar(this);
        setContentView(buildUi());
        if (restoredY > 0) {
            Ui.restoreScrollBeforeDraw(homeScroll, restoredY);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (homeScroll != null) {
            outState.putInt("home_scroll_y", homeScroll.getScrollY());
        }
        outState.putBoolean("home_env_open", envDrawerOpen);
        outState.putBoolean("home_guide_open", guideDrawerOpen);
    }

    private void rebuildHomeInPlace() {
        int savedY = homeScroll != null ? homeScroll.getScrollY() : 0;
        int topPad = homeScroll != null ? homeScroll.getPaddingTop() : 0;
        int botPad = homeScroll != null ? homeScroll.getPaddingBottom() : 0;
        dismissActiveDialog();
        ui = new Ui(this);
        signature = ui.signature();
        shownBadgeSig = "";
        ui.setupStatusBar(this);
        View newRoot = buildUi();
        if (homeScroll != null && (topPad > 0 || botPad > 0)) {
            homeScroll.setPadding(0, topPad, 0, botPad);
        }
        setContentView(newRoot);
        if (Build.VERSION.SDK_INT >= 20 && homeScroll != null) {
            homeScroll.requestApplyInsets();
        }
        Ui.restoreScrollBeforeDraw(homeScroll, savedY);
        if (receiverRegistered) {
            refreshStatus(false);
        } else if (Ui.LiveSnapshot.hasAny()) {
            applySnapshotToViews();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (ui == null || !new Ui(this).signature().equals(signature)) {
            rebuildHomeInPlace();
        } else {
            refreshHeroBadgeIcon();
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (ui != null && !new Ui(this).signature().equals(signature)) {
            rebuildHomeInPlace();
        } else {
            refreshHeroBadgeIcon();
        }
        if (!holdingLiveSub) {
            holdingLiveSub = true;
            Ui.retainLiveSubscription();
        }
        IntentFilter filter = new IntentFilter(ACTION_STATUS);
        if (!receiverRegistered) {
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                registerReceiver(receiver, filter);
            }
            receiverRegistered = true;
        }
        refreshStatus(false);
        handler.removeCallbacks(heartbeatTask);
        handler.postDelayed(heartbeatTask, HEARTBEAT_MS);
    }

    @Override
    protected void onStop() {
        super.onStop();
        handler.removeCallbacksAndMessages(null);
        if (holdingLiveSub) {
            holdingLiveSub = false;
            if (Ui.releaseLiveSubscription()) {
                sendQuery(false);
            }
        }
        if (receiverRegistered) {
            try {
                unregisterReceiver(receiver);
            } catch (Throwable ignored) {
            }
            receiverRegistered = false;
        }
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level >= TRIM_MEMORY_UI_HIDDEN) {
            Icons.clearCache();
        }
    }

    @Override
    protected void onDestroy() {
        dismissActiveDialog();
        super.onDestroy();
    }

    private void dismissActiveDialog() {
        if (activeDialog != null) {
            try {
                if (activeDialog.isShowing()) activeDialog.dismiss();
            } catch (Throwable ignored) {
            }
            activeDialog = null;
        }
    }

    private void refreshStatusNow() {
        refreshStatus(true);
    }

    /**
     * 刷新双进程与星河岛状态：
     * - forceReset = false（从设置页返回或前后台切换）：若已有进程内快照，第 0 帧直接保留绿灯与实时网速零闪烁无缝续接，并在后台静默探测；
     * - forceReset = true（手动轻点健康矩阵或快捷重启后）：清空快照并显式进入检测态重新探测。
     */
    private void refreshStatus(boolean forceReset) {
        if (forceReset) {
            Ui.LiveSnapshot.clear();
        }
        freshFlClashReply = false;
        freshSysUiReply = false;
        if (forceReset || !Ui.LiveSnapshot.hasAny()) {
            gotFlClash = false;
            gotSysUi = false;
            proxyActiveNow = false;
            lastIslandState = null;
            lastPushResult = "";
            resetStatus();
        } else {
            applySnapshotToViews();
        }
        refreshStreamVersion();
        sendQuery(true);
        handler.removeCallbacks(timeoutTask);
        handler.postDelayed(timeoutTask, 2200L);
    }

    private void applySnapshotToViews() {
        int snapSys = Ui.LiveSnapshot.hasSysUi ? Ui.LiveSnapshot.sysuiState : -1;
        if (Ui.LiveSnapshot.hasFlClash) {
            applyState(
                    Ui.LiveSnapshot.islandState,
                    snapSys,
                    Ui.LiveSnapshot.text,
                    Ui.LiveSnapshot.title,
                    Boolean.valueOf(Ui.LiveSnapshot.running),
                    Ui.LiveSnapshot.lastResult);
        } else if (snapSys != -1) {
            applyState(null, snapSys, null, null, null, null);
        }
    }

    private void refreshHeroBadgeIcon() {
        if (heroNodeBadgeIcon == null || ui == null) return;
        String iconKey = Ui.getDashboardIcon(this);
        String sig = iconKey + "|" + ui.accentKey;
        if (sig.equals(shownBadgeSig) && heroNodeBadgeIcon.getDrawable() != null) {
            return;
        }
        shownBadgeSig = sig;
        Bitmap bmp = "app".equals(iconKey)
                ? Icons.appIconBadgeForPreview(this, IslandModule.FLCLASH, ui.accentKey)
                : Icons.dashboardBadge(this, iconKey, ui.accentKey);
        heroNodeBadgeIcon.setImageBitmap(bmp);
    }

    private void sendQuery(boolean subscribe) {
        sendQueryTo(IslandModule.SYSTEMUI, subscribe, subscribe);
        sendQueryTo(IslandModule.FLCLASH, subscribe, subscribe);
    }

    private void sendQueryTo(String targetPkg, boolean subscribe, boolean includeIslandPrefs) {
        try {
            Intent query = new Intent(ACTION_QUERY);
            query.setPackage(targetPkg);
            query.putExtra("subscribe", subscribe);
            if (includeIslandPrefs) {
                Ui.attachIslandConfigExtras(this, query, Ui.getConfigTimestamp(this));
            }
            IpcAuth.attachCallerToken(this, query);
            sendBroadcast(query);
        } catch (Throwable ignored) {
        }
    }

    private boolean isAlive() {
        if (Build.VERSION.SDK_INT >= 17 && isDestroyed()) return false;
        return !isFinishing();
    }

    private void resetStatus() {
        setMatrixState(sysuiStatus, "检测中", STATE_GREY);
        setMatrixState(flClashStatus, "检测中", STATE_GREY);
        setMatrixState(islandStatus, "检测中", STATE_GREY);
        setHeroLiveBadge("正在检测状态…", STATE_GREY);
        if (heroNodeTag != null) {
            heroNodeTag.setText("等待响应");
        }
        if (upSpeedVal != null) {
            upSpeedVal.setText("—");
            upSpeedVal.setTextColor(ui.text);
        }
        if (downSpeedVal != null) {
            downSpeedVal.setText("—");
            downSpeedVal.setTextColor(ui.text);
        }
        if (hintTv != null) {
            hintTv.setVisibility(View.GONE);
        }
    }

    private boolean isHostPresentLocally() {
        return Ui.versionOf(this, IslandModule.ASTRAFLOW) != null
                || Ui.LiveSnapshot.sysuiHostVer != null
                || Ui.LiveSnapshot.sysuiHostProto > 0;
    }

    private void refreshStreamVersion() {
        String streamVersion = Ui.versionOf(this, IslandModule.ASTRAFLOW);
        if (streamVersion == null) {
            streamVersion = Ui.LiveSnapshot.sysuiHostVer;
        }
        String cleanBadge = Ui.formatHostVersionBadge(streamVersion);
        if (cleanBadge == null) {
            if (Ui.LiveSnapshot.sysuiHostProto > 0) {
                setMatrixState(streamStatus, "协议 v" + Ui.LiveSnapshot.sysuiHostProto, STATE_OK);
            } else {
                setMatrixState(streamStatus, "未安装", STATE_ERR);
            }
        } else {
            setMatrixState(streamStatus, cleanBadge, STATE_OK);
        }
    }

    private void afterTimeout() {
        if (!isAlive()) return;
        if (!freshSysUiReply) {
            gotSysUi = false;
            Ui.LiveSnapshot.hasSysUi = false;
            Ui.LiveSnapshot.sysuiState = -1;
            setMatrixState(sysuiStatus, "未生效", STATE_ERR);
        }
        if (!freshFlClashReply) {
            gotFlClash = false;
            proxyActiveNow = false;
            lastIslandState = null;
            lastPushResult = "";
            Ui.LiveSnapshot.clearFlClash();
            boolean installed = Ui.versionOf(this, IslandModule.FLCLASH) != null;
            setMatrixState(flClashStatus, installed ? "未运行" : "未安装", installed ? STATE_WARN : STATE_ERR);
            setMatrixState(islandStatus, "等待连接", STATE_GREY);
            setHeroLiveBadge(!gotSysUi ? "作用域待激活" : (installed ? "等待 FlClash 启动" : "未安装 FlClash"),
                    !gotSysUi || !installed ? STATE_ERR : STATE_WARN);
            if (heroNodeTag != null) {
                heroNodeTag.setText("待连接");
            }
            updateTwinSpeedPods(null, false);
            showDiagnosticHint(installed
                    ? "未收到 FlClash 响应：请先打开 FlClash，或在 LSPosed 勾选「系统界面」与「FlClash」后点下方「快捷重启」。"
                    : "未安装 FlClash（com.follow.clash）。");
        } else if (!gotSysUi) {
            setHeroLiveBadge("系统界面未生效", STATE_WARN);
            showDiagnosticHint("FlClash 已连接，但系统界面未响应，请点下方「快捷重启」。");
        }
    }

    private void applyState(String state, int sysui, String text, String title, Boolean running,
                            String pushResult) {
        if (sysui == 1) {
            gotSysUi = true;
            setMatrixState(sysuiStatus, "已就绪", STATE_OK);
        } else if (sysui == 0) {
            gotSysUi = true;
            setMatrixState(sysuiStatus, "未生效", STATE_ERR);
        }

        if (pushResult != null) {
            lastPushResult = pushResult.trim();
        }

        if (state != null || text != null || running != null || pushResult != null) {
            gotFlClash = true;
            if (state != null) {
                lastIslandState = state;
            }
            proxyActiveNow = running != null ? running : (text != null && !text.trim().isEmpty());
            if (!proxyActiveNow) {
                lastPushResult = "";
            }
            setMatrixState(flClashStatus, proxyActiveNow ? "运行中" : "已就绪", STATE_OK);

            if ("READY".equals(lastIslandState)) {
                if ("SOURCE_DISABLED".equals(lastPushResult)) {
                    setMatrixState(islandStatus, "宿主已关", STATE_WARN);
                } else if ("NO_PERMISSION".equals(lastPushResult)) {
                    setMatrixState(islandStatus, "权限未放行", STATE_ERR);
                } else if ("QUOTA_EXCEEDED".equals(lastPushResult)) {
                    setMatrixState(islandStatus, "名额已满", STATE_WARN);
                } else if ("INVALID".equals(lastPushResult)) {
                    setMatrixState(islandStatus, "参数受拒", STATE_ERR);
                } else {
                    setMatrixState(islandStatus, "已连接", STATE_OK);
                }
            } else if ("WAITING".equals(lastIslandState)) {
                setMatrixState(islandStatus, "等待宿主", STATE_WARN);
            } else if ("NOT_INSTALLED".equals(lastIslandState)) {
                boolean localHost = isHostPresentLocally();
                int hostProto = Ui.resolveLocalHostProto(this);
                int bVer = Ui.LiveSnapshot.bridgeVer;
                if (hostProto > 0 && hostProto != IslandClient.PROTOCOL_VERSION) {
                    setMatrixState(islandStatus, "协议 v" + hostProto + " 待适配", STATE_ERR);
                } else if (localHost && gotFlClash && bVer < IslandModule.VERSION_CODE) {
                    setMatrixState(islandStatus, "需快捷重启", STATE_WARN);
                } else {
                    setMatrixState(islandStatus, localHost ? "同步宿主中" : "未装星流",
                            localHost ? STATE_WARN : STATE_ERR);
                }
            } else if ("REJECTED".equals(lastIslandState)) {
                setMatrixState(islandStatus, "权限被拒", STATE_ERR);
            } else {
                setMatrixState(islandStatus, lastIslandState == null ? "已就绪" : lastIslandState, STATE_GREY);
            }

            if (heroNodeTag != null) {
                String cleanTitle = (title != null && !title.trim().isEmpty()) ? title.trim() : "代理运行中";
                heroNodeTag.setText(proxyActiveNow ? cleanTitle : "代理未开启");
            }

            updateTwinSpeedPods(text, proxyActiveNow);
        }

        if (gotFlClash) {
            if ("NOT_INSTALLED".equals(lastIslandState)) {
                boolean localHost = isHostPresentLocally();
                int hostProto = Ui.resolveLocalHostProto(this);
                int bVer = Ui.LiveSnapshot.bridgeVer;
                if (hostProto > 0 && hostProto != IslandClient.PROTOCOL_VERSION) {
                    setHeroLiveBadge("协议版本不兼容", STATE_ERR);
                    showDiagnosticHint("当前星流通信协议为 v" + hostProto
                            + "，模块 SDK 为 v" + IslandClient.PROTOCOL_VERSION
                            + (hostProto < IslandClient.PROTOCOL_VERSION ? "，请更新星流。" : "，请更新本模块。"));
                } else if (localHost && bVer < IslandModule.VERSION_CODE) {
                    setHeroLiveBadge("需快捷重启", STATE_WARN);
                    showDiagnosticHint("FlClash 仍运行旧版模块代码，请点下方「快捷重启」。");
                } else if (localHost) {
                    setHeroLiveBadge("正在同步星流…", STATE_WARN);
                    showDiagnosticHint("正在同步星流协议信息；若未自动恢复，请点下方「快捷重启」。");
                } else {
                    setHeroLiveBadge("未安装星流", STATE_ERR);
                    showDiagnosticHint("未检测到星流（com.astraflow.tool），安装并开启星河岛后即可使用。");
                }
            } else if ("REJECTED".equals(lastIslandState)) {
                setHeroLiveBadge("连接被拒绝", STATE_ERR);
                showDiagnosticHint("星河岛拒绝了连接，请确认系统界面作用域已勾选并点「快捷重启」。");
            } else if ("READY".equals(lastIslandState) && "SOURCE_DISABLED".equals(lastPushResult)) {
                setHeroLiveBadge("星流中已关闭显示", STATE_WARN);
                showDiagnosticHint("星流「外部应用接入」中已关闭 FlClash，开启后即可上岛。");
            } else if ("READY".equals(lastIslandState) && "NO_PERMISSION".equals(lastPushResult)) {
                setHeroLiveBadge("权限未放行", STATE_ERR);
                showDiagnosticHint("FlClash 缺少投送权限，请确认系统界面作用域已勾选并点「快捷重启」。");
            } else if ("READY".equals(lastIslandState) && "QUOTA_EXCEEDED".equals(lastPushResult)) {
                setHeroLiveBadge("在岛数量已满", STATE_WARN);
                showDiagnosticHint("FlClash 当前在星河岛的内容已达 3 条上限，请点「快捷重启」清理旧会话。");
            } else if (proxyActiveNow && "WAITING".equals(lastIslandState)) {
                setHeroLiveBadge("等待星河岛响应…", STATE_WARN);
                showDiagnosticHint("正在等待星河岛响应，请确认星流已启用星河岛且系统界面作用域已生效。");
            } else if (proxyActiveNow && "READY".equals(lastIslandState)) {
                setHeroLiveBadge("正在显示网速", STATE_OK);
                hideDiagnosticHint();
            } else if (proxyActiveNow) {
                setHeroLiveBadge("代理运行中", STATE_OK);
                hideDiagnosticHint();
            } else {
                setHeroLiveBadge("已就绪", STATE_OK);
                hideDiagnosticHint();
            }
        } else if (gotSysUi) {
            setHeroLiveBadge("系统界面已就绪", STATE_OK);
        }
    }

    private void updateTwinSpeedPods(String rawText, boolean proxyOn) {
        if (upSpeedVal == null || downSpeedVal == null) return;
        if (!proxyOn || rawText == null || rawText.trim().isEmpty()) {
            upSpeedVal.setText(proxyOn ? "0 B/s" : "—");
            upSpeedVal.setTextColor(ui.text);
            downSpeedVal.setText(proxyOn ? "0 B/s" : "—");
            downSpeedVal.setTextColor(ui.text);
            return;
        }
        String[] parts = Bridge.splitSpeed(rawText);
        String upRaw = (parts.length > 0 && parts[0] != null) ? parts[0] : "";
        String downRaw = (parts.length > 1 && parts[1] != null) ? parts[1] : "";

        upSpeedVal.setText(formatPodRate(upRaw));
        upSpeedVal.setTextColor(Bridge.isHighSpeedRate(upRaw) ? ui.accent : ui.text);

        downSpeedVal.setText(formatPodRate(downRaw));
        downSpeedVal.setTextColor(Bridge.isHighSpeedRate(downRaw) ? ui.accent : ui.text);
    }

    private static String formatPodRate(String rate) {
        if (rate == null || rate.isEmpty()) return "0 B/s";
        int split = 0;
        while (split < rate.length()) {
            char c = rate.charAt(split);
            if ((c >= '0' && c <= '9') || c == '.') {
                split++;
            } else {
                break;
            }
        }
        if (split > 0 && split < rate.length()) {
            return rate.substring(0, split) + " " + rate.substring(split) + "/s";
        }
        return rate.endsWith("/s") ? rate : (rate + "/s");
    }

    private void showDiagnosticHint(String msg) {
        if (hintTv == null) return;
        hintTv.setText(msg);
        hintTv.setVisibility(View.VISIBLE);
    }

    private void hideDiagnosticHint() {
        if (hintTv != null) {
            hintTv.setVisibility(View.GONE);
        }
    }

    // ─────────────────────── Bento 极光棱镜液态玻璃首页构建 ───────────────────────

    private int dp(float v) {
        return Ui.dp(this, v);
    }

    private View buildUi() {
        ScrollView scroll = new ScrollView(this);
        this.homeScroll = scroll;
        Ui.applySystemBarsPadding(scroll);

        final int pad = dp(15);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, dp(8), pad, dp(26));
        scroll.addView(root);

        String myVer = Ui.versionOf(this, getPackageName());
        final String verStr = "v" + (myVer == null ? IslandModule.VERSION_NAME : myVer);

        // 0. 紧凑左对齐品牌顶栏 + 右侧圆形液态玻璃设置按钮
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(2), dp(4), dp(2), dp(12));

        FrameLayout avatarFrame = new FrameLayout(this);
        int outerAvatarPx = dp(44);
        int innerAvatarPx = dp(40);
        GradientDrawable avatarRing = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{0xF2FFFFFF, Ui.withAlpha(ui.accent, 0x7A)});
        avatarRing.setCornerRadius(dp(15));
        avatarFrame.setBackground(avatarRing);
        int avatarPad = dp(2);
        avatarFrame.setPadding(avatarPad, avatarPad, avatarPad, avatarPad);
        if (Build.VERSION.SDK_INT >= 21) {
            avatarFrame.setElevation(dp(3));
        }

        ImageView logo = new ImageView(this);
        logo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        if (cachedRoundLauncherBmp != null && !cachedRoundLauncherBmp.isRecycled()
                && cachedRoundLauncherPx == innerAvatarPx) {
            logo.setImageBitmap(cachedRoundLauncherBmp);
        } else {
            logo.setImageResource(R.drawable.ic_launcher);
            Drawable bgDrawable = logo.getDrawable();
            if (bgDrawable instanceof BitmapDrawable) {
                Bitmap src = ((BitmapDrawable) bgDrawable).getBitmap();
                Bitmap rounded = roundedRectBitmap(src, innerAvatarPx, dp(13));
                if (rounded != null) {
                    cachedRoundLauncherBmp = rounded;
                    cachedRoundLauncherPx = innerAvatarPx;
                    logo.setImageBitmap(rounded);
                }
            }
        }
        avatarFrame.addView(logo, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        header.addView(avatarFrame, new LinearLayout.LayoutParams(outerAvatarPx, outerAvatarPx));

        LinearLayout brandCol = new LinearLayout(this);
        brandCol.setOrientation(LinearLayout.VERTICAL);
        brandCol.setPadding(dp(11), 0, dp(8), 0);

        TextView brandName = ui.text(this, "Hoshi no Capsule", 19.5f, ui.text, true);
        brandName.setSingleLine(true);
        brandCol.addView(brandName);

        LinearLayout brandSubRow = new LinearLayout(this);
        brandSubRow.setOrientation(LinearLayout.HORIZONTAL);
        brandSubRow.setGravity(Gravity.CENTER_VERTICAL);
        brandSubRow.setPadding(0, dp(3), 0, 0);

        TextView verChip = ui.text(this, verStr, 10.8f, ui.accent, true);
        verChip.setPadding(dp(7.5f), dp(1.5f), dp(7.5f), dp(1.5f));
        verChip.setBackground(ui.roundRing(ui.accentSoft, dp(99), Math.max(1, dp(0.8f)), ui.accentBorder));
        brandSubRow.addView(verChip);

        TextView subDesc = ui.text(this, "星河岛实时网速", 11.5f, ui.sub, false);
        subDesc.setPadding(dp(6), 0, 0, 0);
        subDesc.setSingleLine(true);
        brandSubRow.addView(subDesc);

        brandCol.addView(brandSubRow);
        header.addView(brandCol, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        header.addView(ui.topIconButton(this, "设置",
                Icons.gear(this, ui.topIconColor(), dp(20)),
                v -> startActivity(new Intent(this, SettingsActivity.class))));
        root.addView(header);

        // 1. 主视觉：实时投送状态 + 对称双速率磨砂舱 + 2x2 双进程与宿主健康胶囊矩阵
        LinearLayout heroCard = ui.card(this);

        int screenW = getResources().getDisplayMetrics().widthPixels;
        int cardInnerW = Math.max(dp(220), screenW - pad * 2 - dp(ui.coui ? 14 : 16) * 2);

        LinearLayout heroTop = new LinearLayout(this);
        heroTop.setOrientation(LinearLayout.HORIZONTAL);
        heroTop.setGravity(Gravity.CENTER_VERTICAL);

        heroLiveBadge = ui.text(this, "● 正在检测状态…", 11.8f, ui.sub, true);
        heroLiveBadge.setSingleLine(true);
        heroLiveBadge.setEllipsize(TextUtils.TruncateAt.END);
        heroLiveBadge.setMaxWidth((int) (cardInnerW * 0.54f));
        heroLiveBadge.setPadding(dp(10.5f), dp(4), dp(10.5f), dp(4));
        heroTop.addView(heroLiveBadge);

        FrameLayout rightPillSlot = new FrameLayout(this);
        LinearLayout.LayoutParams rslp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        rslp.leftMargin = dp(8);

        LinearLayout heroNodePill = new LinearLayout(this);
        heroNodePill.setOrientation(LinearLayout.HORIZONTAL);
        heroNodePill.setGravity(Gravity.CENTER_VERTICAL);
        heroNodePill.setPadding(dp(5.5f), dp(3f), dp(10f), dp(3f));
        heroNodePill.setBackground(ui.roundRing(ui.accentSoft, dp(99), Math.max(1, dp(0.8f)), ui.accentBorder));
        heroNodePill.setOnClickListener(v -> {
            Ui.performClickHaptic(v);
            startActivity(new Intent(this, SettingsActivity.class));
        });

        heroNodeBadgeIcon = new ImageView(this);
        heroNodeBadgeIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int nodeBadgePx = dp(18f);
        LinearLayout.LayoutParams nblp = new LinearLayout.LayoutParams(nodeBadgePx, nodeBadgePx);
        nblp.rightMargin = dp(5);
        heroNodePill.addView(heroNodeBadgeIcon, nblp);

        final int fixedNodeOverheadPx = dp(5.5f + 10f + 5f) + nodeBadgePx + dp(2f);
        heroNodeTag = ui.text(this, "等待响应", 11.8f, ui.accent, true);
        heroNodeTag.setSingleLine(true);
        heroNodeTag.setEllipsize(TextUtils.TruncateAt.END);
        heroNodeTag.setMaxWidth(Math.max(dp(64), (int) (cardInnerW * 0.46f) - fixedNodeOverheadPx));
        heroNodePill.addView(heroNodeTag);
        shownBadgeSig = "";
        refreshHeroBadgeIcon();

        rightPillSlot.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            int slotW = r - l;
            if (slotW > 0 && slotW != (or - ol) && heroNodeTag != null) {
                heroNodeTag.setMaxWidth(Math.max(dp(56), slotW - fixedNodeOverheadPx));
            }
        });
        rightPillSlot.addView(heroNodePill, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.END | Gravity.CENTER_VERTICAL));
        heroTop.addView(rightPillSlot, rslp);
        heroCard.addView(heroTop, Ui.lp(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 0, dp(13)));

        // 双舱对称上下行实时网速
        LinearLayout speedRow = new LinearLayout(this);
        speedRow.setOrientation(LinearLayout.HORIZONTAL);

        LinearLayout upPod = buildSpeedPod("↑ 上传速率", true);
        LinearLayout downPod = buildSpeedPod("↓ 下载速率", false);
        speedRow.addView(upPod, Ui.half(this, true));
        speedRow.addView(downPod, Ui.half(this, false));
        heroCard.addView(speedRow, Ui.lp(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 0, dp(10)));

        // 2x2 双进程与宿主健康胶囊矩阵（轻点刷新）
        LinearLayout matrixWrap = new LinearLayout(this);
        matrixWrap.setOrientation(LinearLayout.VERTICAL);

        LinearLayout mRow1 = new LinearLayout(this);
        mRow1.setOrientation(LinearLayout.HORIZONTAL);
        sysuiStatus = buildHealthChip(mRow1, "SystemUI", true);
        flClashStatus = buildHealthChip(mRow1, "FlClash", false);
        matrixWrap.addView(mRow1, Ui.lp(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 0, dp(7)));

        LinearLayout mRow2 = new LinearLayout(this);
        mRow2.setOrientation(LinearLayout.HORIZONTAL);
        islandStatus = buildHealthChip(mRow2, "星河岛会话", true);
        streamStatus = buildHealthChip(mRow2, "星流宿主", false);
        matrixWrap.addView(mRow2);

        matrixWrap.setOnClickListener(v -> {
            Ui.performTickHaptic(v);
            refreshStatusNow();
            Toast.makeText(this, "状态已刷新", Toast.LENGTH_SHORT).show();
        });
        heroCard.addView(matrixWrap);

        hintTv = ui.text(this, "", 11.8f, ui.sub, false);
        hintTv.setPadding(dp(2), dp(9), dp(2), 0);
        hintTv.setLineSpacing(0, 1.22f);
        hintTv.setVisibility(View.GONE);
        heroCard.addView(hintTv);

        refreshStreamVersion();
        root.addView(heroCard);

        // 2. 快捷操作：2x2 Bento 液态玻璃快捷磁贴（抬手即达）
        root.addView(ui.sectionTitle(this, "快捷操作"));
        boolean hasFlClash = Ui.versionOf(this, IslandModule.FLCLASH) != null;
        boolean hasAstra = Ui.versionOf(this, IslandModule.ASTRAFLOW) != null;

        LinearLayout bentoRow1 = new LinearLayout(this);
        bentoRow1.setOrientation(LinearLayout.HORIZONTAL);
        bentoRow1.addView(buildBentoActionTile(
                Icons.flash(this, ui.accent, dp(19)),
                "打开 FlClash",
                hasFlClash ? "切换节点与代理" : "设备未安装",
                null,
                v -> openAppOrToast(IslandModule.FLCLASH, "FlClash")),
                Ui.half(this, true));
        bentoRow1.addView(buildBentoActionTile(
                Icons.compassOrb(this, ui.accent, dp(19)),
                "打开星流",
                hasAstra ? "管理星河岛宿主" : "设备未安装",
                null,
                v -> openAppOrToast(IslandModule.ASTRAFLOW, "星流")),
                Ui.half(this, false));
        root.addView(bentoRow1, Ui.lp(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 0, dp(9)));

        View restartTile = buildBentoActionTile(
                Icons.restart(this, ui.accent, dp(19)),
                "快捷重启",
                "重启系统界面与 FlClash",
                null,
                v -> showRestartDialog());
        root.addView(restartTile, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        // 3. 设备信息与使用说明
        root.addView(ui.sectionTitle(this, "设备与说明"));
        LinearLayout envGuideCard = ui.groupCard(this);

        String shortEnvSummary = Build.MODEL + " · Android " + Build.VERSION.RELEASE;
        LinearLayout envBody = new LinearLayout(this);
        envBody.setOrientation(LinearLayout.VERTICAL);
        envBody.setPadding(dp(1), dp(2), dp(1), dp(12));

        LinearLayout envGrid1 = new LinearLayout(this);
        envGrid1.setOrientation(LinearLayout.HORIZONTAL);
        envGrid1.addView(buildEnvPill("机型：" + compactModelName()), Ui.equalCol(this, true));
        envGrid1.addView(buildEnvPill("系统：Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")"),
                Ui.equalCol(this, false));
        envBody.addView(envGrid1, Ui.lp(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 0, dp(6)));

        LinearLayout envGrid2 = new LinearLayout(this);
        envGrid2.setOrientation(LinearLayout.HORIZONTAL);
        envGrid2.addView(buildEnvPill("固件：" + compactDisplayRom()), Ui.equalCol(this, true));
        envGrid2.addView(buildEnvPill("框架：LSPosed API 102"), Ui.equalCol(this, false));
        envBody.addView(envGrid2);

        addCollapsibleDrawer(envGuideCard, "本机环境", shortEnvSummary, envBody, false, envDrawerOpen,
                open -> envDrawerOpen = open);
        envGuideCard.addView(ui.dividerView(this));

        LinearLayout guideBody = new LinearLayout(this);
        guideBody.setOrientation(LinearLayout.VERTICAL);
        guideBody.setPadding(dp(2), dp(2), dp(2), dp(13));
        TextView guideTv = ui.text(this,
                "1. 在 LSPosed 启用模块，勾选「系统界面」与「FlClash」。\n"
                        + "2. 首次启用或更新模块后，点上方「快捷重启」重启两个进程。\n"
                        + "3. 若显示已连接仍不上岛，请检查星流「外部应用接入」是否已开启 FlClash（星流默认在前台打开 FlClash 时自动隐藏胶囊，退回桌面即恢复）。\n"
                        + "4. 点右上角齿轮进入设置，可修改图标、卡片样式与界面配色。",
                12.6f, ui.sub, false);
        guideTv.setLineSpacing(0, 1.38f);
        guideBody.addView(guideTv);

        addCollapsibleDrawer(envGuideCard, "使用说明", "点击展开", guideBody, true, guideDrawerOpen,
                open -> guideDrawerOpen = open);
        root.addView(envGuideCard);

        return ui.wrapWithAmbientStage(this, scroll);
    }

    private interface BoolObserver {
        void onToggle(boolean open);
    }

    private LinearLayout buildSpeedPod(String label, boolean isUpload) {
        LinearLayout pod = new LinearLayout(this);
        pod.setOrientation(LinearLayout.VERTICAL);
        int pH = dp(13);
        int pV = dp(12);
        pod.setPadding(pH, pV, pH, pV);
        pod.setBackground(ui.podBg(this, ui.coui ? 12 : 18));

        TextView lb = ui.text(this, label, 11.5f, ui.sub, true);
        lb.setSingleLine(true);
        pod.addView(lb);

        TextView val = ui.text(this, "—", 20.5f, ui.text, true);
        val.setSingleLine(true);
        val.setEllipsize(TextUtils.TruncateAt.END);
        if (Build.VERSION.SDK_INT >= 21) {
            val.setFontFeatureSettings("tnum");
        }
        val.setPadding(0, dp(4), 0, 0);
        pod.addView(val);

        if (isUpload) {
            upSpeedVal = val;
        } else {
            downSpeedVal = val;
        }
        return pod;
    }

    private TextView buildHealthChip(LinearLayout parentRow, String name, boolean rightGap) {
        LinearLayout chip = new LinearLayout(this);
        chip.setOrientation(LinearLayout.HORIZONTAL);
        chip.setGravity(Gravity.CENTER_VERTICAL);
        chip.setPadding(dp(11), dp(8.5f), dp(10.5f), dp(8.5f));
        chip.setBackground(ui.podBg(this, ui.coui ? 11 : 14));

        TextView nameTv = ui.text(this, name, 12.2f, ui.text, true);
        nameTv.setSingleLine(true);
        chip.addView(nameTv, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView stateTv = ui.text(this, "● 检测中", 11.2f, ui.sub, true);
        stateTv.setSingleLine(true);
        chip.addView(stateTv);

        parentRow.addView(chip, Ui.equalCol(this, rightGap));
        return stateTv;
    }

    private View buildBentoActionTile(Drawable iconDrawable, String titleStr,
                                      String subStr, TextView customSubTv,
                                      View.OnClickListener click) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.HORIZONTAL);
        tile.setGravity(Gravity.CENTER_VERTICAL);
        int pH = dp(13.5f);
        int pV = dp(13.5f);
        tile.setPadding(pH, pV, pH, pV);
        tile.setBackground(ui.cardBg(this));

        ImageView iconBox = new ImageView(this);
        iconBox.setImageDrawable(iconDrawable);
        iconBox.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        int boxSize = dp(38);
        int boxPad = dp(9.5f);
        iconBox.setPadding(boxPad, boxPad, boxPad, boxPad);
        iconBox.setBackground(ui.roundRing(ui.accentSoft, dp(ui.coui ? 10 : 13),
                Math.max(1, dp(0.8f)), ui.accentBorder));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(boxSize, boxSize);
        ilp.rightMargin = dp(10.5f);
        tile.addView(iconBox, ilp);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);

        TextView t1 = ui.text(this, titleStr, 14.2f, ui.text, true);
        t1.setSingleLine(true);
        t1.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(t1);

        TextView t2 = customSubTv != null ? customSubTv : ui.text(this, subStr == null ? "" : subStr, 11f, ui.sub, false);
        t2.setSingleLine(true);
        t2.setEllipsize(TextUtils.TruncateAt.END);
        t2.setPadding(0, dp(2), 0, 0);
        col.addView(t2);

        tile.addView(col, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        tile.setOnClickListener(v -> {
            Ui.performClickHaptic(v);
            if (click != null) click.onClick(v);
        });
        return tile;
    }

    private TextView buildEnvPill(String text) {
        TextView tv = ui.text(this, text, 11.4f, ui.text, true);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        tv.setPadding(dp(10), dp(6.5f), dp(10), dp(6.5f));
        tv.setBackground(ui.podBg(this, 10.5f));
        return tv;
    }

    private void addCollapsibleDrawer(LinearLayout parent, String title, final String rightSummary,
                                      final View bodyView, final boolean dynamicExpandText,
                                      boolean initialOpen, final BoolObserver observer) {
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(2), dp(13), dp(2), dp(13));

        TextView titleTv = ui.text(this, title, 14.6f, ui.text, true);
        header.addView(titleTv);

        String initRight = (dynamicExpandText && initialOpen) ? "点击收起" : rightSummary;
        final TextView rightTv = ui.text(this, initRight, 12.2f, ui.sub, false);
        rightTv.setSingleLine(true);
        rightTv.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        rightTv.setGravity(Gravity.END);
        rightTv.setPadding(dp(10), 0, dp(4), 0);
        header.addView(rightTv, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        final ImageView chev = new ImageView(this);
        int chevPx = dp(15);
        chev.setImageDrawable(Icons.chevronDown(this, ui.sub, chevPx));
        chev.setRotation(initialOpen ? 180f : 0f);
        header.addView(chev, new LinearLayout.LayoutParams(chevPx, chevPx));

        bodyView.setVisibility(initialOpen ? View.VISIBLE : View.GONE);
        header.setOnClickListener(v -> {
            Ui.performTickHaptic(v);
            boolean open = bodyView.getVisibility() != View.VISIBLE;
            bodyView.setVisibility(open ? View.VISIBLE : View.GONE);
            if (observer != null) observer.onToggle(open);
            chev.animate()
                    .rotation(open ? 180f : 0f)
                    .setDuration(180L)
                    .setInterpolator(new DecelerateInterpolator())
                    .start();
            if (dynamicExpandText) {
                rightTv.setText(open ? "点击收起" : rightSummary);
            }
        });

        parent.addView(header);
        parent.addView(bodyView);
    }

    private static String compactModelName() {
        String mfr = Build.MANUFACTURER == null ? "" : Build.MANUFACTURER.trim();
        String mdl = Build.MODEL == null ? "Android" : Build.MODEL.trim();
        if (mdl.toLowerCase().startsWith(mfr.toLowerCase())) {
            return mdl;
        }
        return (mfr + " " + mdl).trim();
    }

    private static String compactDisplayRom() {
        String disp = Build.DISPLAY == null ? "" : Build.DISPLAY.trim();
        if (disp.isEmpty()) return "Android " + Build.VERSION.RELEASE;
        return disp.length() > 22 ? disp.substring(0, 22) : disp;
    }

    private Bitmap roundedRectBitmap(Bitmap src, int size, float radiusPx) {
        if (src == null || size <= 0) return null;
        try {
            Bitmap scaled = Bitmap.createScaledBitmap(src, size, size, true);
            Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(out);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            RectF rect = new RectF(0f, 0f, size, size);
            canvas.drawRoundRect(rect, radiusPx, radiusPx, paint);
            paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
            canvas.drawBitmap(scaled, 0, 0, paint);
            if (scaled != src) scaled.recycle();
            return out;
        } catch (Throwable t) {
            return null;
        }
    }

    private void setHeroLiveBadge(String label, int stateKind) {
        if (heroLiveBadge == null) return;
        int fg;
        int bg;
        int border;
        if (stateKind == STATE_OK) {
            fg = ui.dark ? 0xFF4ADE80 : 0xFF15803D;
            bg = ui.dark ? 0x2E34D399 : 0x2622C55E;
            border = ui.dark ? 0x5834D399 : 0x4D22C55E;
        } else if (stateKind == STATE_WARN) {
            fg = ui.dark ? 0xFFFBBF24 : 0xFFB45309;
            bg = ui.dark ? 0x2CFBBF24 : 0x22F59E0B;
            border = ui.dark ? 0x52FBBF24 : 0x48F59E0B;
        } else if (stateKind == STATE_ERR) {
            fg = ui.dark ? 0xFFF87171 : 0xFFDC2626;
            bg = ui.dark ? 0x2CF87171 : 0x20EF4444;
            border = ui.dark ? 0x52F87171 : 0x45EF4444;
        } else {
            fg = ui.sub;
            bg = ui.chip;
            border = ui.dark ? 0x22FFFFFF : 0x18131624;
        }
        heroLiveBadge.setText("● " + label);
        heroLiveBadge.setTextColor(fg);
        heroLiveBadge.setBackground(ui.roundRing(bg, dp(99), Math.max(1, dp(0.8f)), border));
    }

    private void setMatrixState(TextView tv, String label, int stateKind) {
        if (tv == null) return;
        int fg;
        if (stateKind == STATE_OK) {
            fg = ui.dark ? 0xFF4ADE80 : 0xFF16A34A;
        } else if (stateKind == STATE_WARN) {
            fg = ui.dark ? 0xFFFBBF24 : 0xFFD97706;
        } else if (stateKind == STATE_ERR) {
            fg = ui.dark ? 0xFFF87171 : 0xFFDC2626;
        } else {
            fg = ui.sub;
        }
        tv.setText("● " + label);
        tv.setTextColor(fg);
    }

    private void openAppOrToast(String pkg, String appLabel) {
        try {
            Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
            if (launch != null) {
                startActivity(launch);
            } else {
                Toast.makeText(this, "当前设备未安装 " + appLabel, Toast.LENGTH_SHORT).show();
            }
        } catch (Throwable ignored) {
        }
    }

    private void openApp(String pkg) {
        try {
            Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
            if (launch != null) startActivity(launch);
        } catch (Throwable ignored) {
        }
    }

    private void openAppDetails(String pkg) {
        try {
            Intent detail = new Intent(
                    android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.fromParts("package", pkg, null));
            detail.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(detail);
        } catch (Throwable t) {
            Toast.makeText(this, "无法打开应用详情页", Toast.LENGTH_SHORT).show();
        }
    }

    private void showRestartDialog() {
        if (!isAlive()) return;
        dismissActiveDialog();
        final String[] titles = {
                "重启系统界面与 FlClash",
                "仅重启系统界面",
                "仅重启 FlClash"
        };
        final String[] descs = {
                "首次启用或更新模块后使用",
                "重载权限放行与停止代理转发",
                "重新连接星河岛"
        };
        activeDialog = ui.showOptionsDialog(
                this,
                "快捷重启",
                "需要 Root 权限",
                titles,
                descs,
                0,
                which -> {
                    if (which == 0) {
                        runRootRestart(true, true);
                    } else if (which == 1) {
                        runRootRestart(true, false);
                    } else {
                        runRootRestart(false, true);
                    }
                });
    }

    private void runRootRestart(final boolean sysui, final boolean flclash) {
        new Thread(() -> {
            try {
                StringBuilder cmd = new StringBuilder();
                cmd.append("if [ \"$(id -u 2>/dev/null)\" != \"0\" ]; then exit 13; fi; ");
                if (flclash) {
                    cmd.append("am force-stop ").append(IslandModule.FLCLASH).append(" >/dev/null 2>&1; ");
                }
                if (sysui) {
                    cmd.append("(killall ").append(IslandModule.SYSTEMUI)
                            .append(" >/dev/null 2>&1 || pkill -9 -f ").append(IslandModule.SYSTEMUI)
                            .append(" >/dev/null 2>&1 || kill -9 $(pidof ").append(IslandModule.SYSTEMUI)
                            .append(") >/dev/null 2>&1); ");
                }
                cmd.append("exit 0");

                Process p = Runtime.getRuntime().exec(new String[]{"su", "-c", cmd.toString()});
                try {
                    p.getOutputStream().close();
                } catch (Throwable ignored) {
                }
                ByteArrayOutputStream errBos = new ByteArrayOutputStream();
                try (InputStream es = p.getErrorStream()) {
                    byte[] buf = new byte[512];
                    int n;
                    while ((n = es.read(buf)) > 0) {
                        if (errBos.size() < 1024) {
                            errBos.write(buf, 0, n);
                        }
                    }
                } catch (Throwable ignored) {
                }
                try (InputStream is = p.getInputStream()) {
                    byte[] buf = new byte[256];
                    while (is.read(buf) > 0) {
                        // drain stdout
                    }
                } catch (Throwable ignored) {
                }
                final int exitCode = p.waitFor();
                final String errMsg = new String(errBos.toByteArray(), StandardCharsets.UTF_8).trim();
                if (exitCode != 0) {
                    final String targetPkg = flclash ? IslandModule.FLCLASH : IslandModule.SYSTEMUI;
                    handler.post(() -> {
                        if (!isAlive()) return;
                        dismissActiveDialog();
                        String detail = "未获得 Root 授权（退出码 " + exitCode + "）"
                                + (errMsg.isEmpty() ? "。" : "：" + errMsg + "\n")
                                + "请在 Magisk / KernelSU / APatch 中为本模块开启超级用户权限，或前往应用详情页手动强行停止。";
                        activeDialog = ui.showActionDialog(this, "未获得 Root 权限", detail,
                                "知道了", "应用详情", () -> openAppDetails(targetPkg));
                    });
                    return;
                }

                handler.post(() -> {
                    if (!isAlive()) return;
                    Ui.LiveSnapshot.clear();
                    if (!flclash && sysui) {
                        Toast.makeText(this, "正在重载系统界面作用域…", Toast.LENGTH_SHORT).show();
                    }
                });
                if (flclash) {
                    handler.postDelayed(() -> {
                        if (!isAlive()) return;
                        openApp(IslandModule.FLCLASH);
                        handler.postDelayed(() -> refreshStatus(true), 1500L);
                    }, sysui ? 1800L : 400L);
                } else if (sysui) {
                    handler.postDelayed(() -> {
                        if (isAlive()) refreshStatus(true);
                    }, 1800L);
                }
            } catch (Throwable t) {
                final String targetPkg = flclash ? IslandModule.FLCLASH : IslandModule.SYSTEMUI;
                handler.post(() -> {
                    if (isAlive()) {
                        dismissActiveDialog();
                        activeDialog = ui.showActionDialog(this, "未获得 Root 权限",
                                "无法调起 su 进程（" + t.getMessage() + "）。请在 Root 管理器中为本模块开启超级用户权限，或前往应用详情页手动强行停止。",
                                "知道了", "应用详情", () -> openAppDetails(targetPkg));
                    }
                });
            }
        }, "HoshiNoCapsule-restart").start();
    }
}
