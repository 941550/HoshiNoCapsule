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
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * 模块桌面首页（v42 紧凑视觉统一改版）：
 * - 彩色圆点胶囊运行状态卡片、等宽数字实时网速卡片、紧凑单行设备信息分组卡片
 * - 双栏紧凑快捷操作栏与带实时百分比厚胶囊进度条的安全云更新（全模块唯一联网功能）
 */
public class MainActivity extends Activity {
    public static final String PACKAGE = IslandModule.PACKAGE;
    public static final String ACTION_STATUS = IslandModule.ACTION_STATUS;
    public static final String ACTION_QUERY = IslandModule.ACTION_QUERY;

    private static final int STATE_GREY = 0;
    private static final int STATE_OK = 1;
    private static final int STATE_WARN = 2;
    private static final int STATE_ERR = 3;

    private static final long HEARTBEAT_MS = 3500L;

    private Ui ui;
    private String signature;
    private TextView sysuiStatus;
    private TextView flClashStatus;
    private TextView islandStatus;
    private TextView streamStatus;
    private TextView speedTitle;
    private TextView speedLine;
    private TextView hint;
    private Dialog activeDialog;

    private boolean gotFlClash;
    private boolean gotSysUi;
    private boolean updatePrompted = false;
    private boolean receiverRegistered = false;

    private final Handler handler = new Handler(Looper.getMainLooper());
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
            applyState(
                    intent.getStringExtra("state"),
                    intent.getIntExtra("sysui", -1),
                    intent.getStringExtra("text"),
                    intent.getStringExtra("title"),
                    intent.hasExtra("running") ? Boolean.valueOf(intent.getBooleanExtra("running", false)) : null);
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
        ui.setupStatusBar(this);
        setContentView(buildUi());
        handleJustUpdatedIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleJustUpdatedIntent(intent);
    }

    private void handleJustUpdatedIntent(Intent in) {
        if (in == null || !in.getBooleanExtra("just_updated", false)) {
            return;
        }
        in.removeExtra("just_updated");
        updatePrompted = true;
        String curVer = Ui.versionOf(this, getPackageName());
        final String vName = (curVer != null && !curVer.isEmpty()) ? curVer : IslandModule.VERSION_NAME;
        handler.postDelayed(() -> {
            if (!isAlive()) return;
            dismissActiveDialog();
            activeDialog = ui.showConfirmDialog(
                    this,
                    "更新已安装",
                    "v" + vName + " 已静默覆盖安装完成，重启系统界面与 FlClash 后即可使新版生效。",
                    null,
                    "稍后重启",
                    "立即重启生效",
                    () -> runRootRestart(true, true));
        }, 250L);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (ui == null || !new Ui(this).signature().equals(signature)) {
            recreate();
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (ui != null && !new Ui(this).signature().equals(signature)) {
            recreate();
            return;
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
        refreshStatusNow();
        handler.postDelayed(heartbeatTask, HEARTBEAT_MS);
        checkUpdate(false);
    }

    @Override
    protected void onStop() {
        super.onStop();
        handler.removeCallbacksAndMessages(null);
        sendQuery(false);
        if (receiverRegistered) {
            try {
                unregisterReceiver(receiver);
            } catch (Throwable ignored) {
            }
            receiverRegistered = false;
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
        gotFlClash = false;
        gotSysUi = false;
        resetStatus();
        refreshStreamVersion();
        sendQuery(true);
        handler.removeCallbacks(this::afterTimeout);
        handler.postDelayed(this::afterTimeout, 2200L);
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
            sendBroadcast(query);
        } catch (Throwable ignored) {
        }
    }

    private boolean isAlive() {
        if (Build.VERSION.SDK_INT >= 17 && isDestroyed()) return false;
        return !isFinishing();
    }

    private void checkUpdate(boolean manual) {
        UpdateChecker.check(this, info -> {
            if (!isAlive()) return;
            if (info.hasUpdate && (!updatePrompted || manual)) {
                updatePrompted = true;
                dismissActiveDialog();
                String notes = (info.notes != null && !info.notes.trim().isEmpty())
                        ? info.notes.trim()
                        : "包含性能优化与稳定性修复，建议立即升级。";
                activeDialog = ui.showConfirmDialog(
                        this,
                        "发现新版本 v" + info.versionName,
                        "下载后将自动校验 SHA-256 并覆盖安装",
                        notes,
                        "稍后",
                        "下载并安装",
                        () -> downloadUpdate(info));
            } else if (manual) {
                dismissActiveDialog();
                activeDialog = ui.showInfoDialog(this, "检查更新", info.message, "知道了", null);
            }
        });
    }

    private void downloadUpdate(UpdateChecker.Result checkInfo) {
        if (!isAlive()) return;
        dismissActiveDialog();
        final Ui.ProgressDialogHandle progHandle = ui.showDownloadProgressDialog(
                this,
                "正在更新 v" + checkInfo.versionName,
                "正在连接云更新服务器…");
        activeDialog = progHandle.dialog;

        UpdateChecker.download(
                this,
                checkInfo,
                (downloaded, total, stageText) -> {
                    if (isAlive()) {
                        progHandle.update(downloaded, total, stageText);
                    }
                },
                info -> {
                    if (!isAlive()) return;
                    if (UpdateChecker.MSG_STAGED_SELF_UPDATE.equals(info.message)) {
                        progHandle.switchToInstalling(
                                "正在静默安装",
                                "已完成 SHA-256 校验，正在覆盖安装 v" + checkInfo.versionName + "，完成后将自动重新打开…");
                        handler.postDelayed(() -> {
                            if (!isAlive()) return;
                            dismissActiveDialog();
                            if (UpdateChecker.openSystemInstaller(getApplicationContext())) {
                                activeDialog = ui.showInfoDialog(this, "云更新",
                                        "后台静默安装超时，已切换至系统安装器，请确认安装。", "知道了", null);
                            } else {
                                activeDialog = ui.showInfoDialog(this, "云更新",
                                        "静默安装未完成，请手动覆盖安装新版 APK。", "知道了", null);
                            }
                        }, 8000L);
                        return;
                    }
                    dismissActiveDialog();
                    activeDialog = ui.showInfoDialog(this, "云更新", info.message, "知道了", null);
                });
    }

    private void resetStatus() {
        setStatus(sysuiStatus, "检测中", STATE_GREY);
        setStatus(flClashStatus, "检测中", STATE_GREY);
        setStatus(islandStatus, "检测中", STATE_GREY);
        if (speedTitle != null) speedTitle.setText("当前网速");
        if (speedLine != null) speedLine.setText("—");
        if (hint != null) hint.setText("正在查询 SystemUI 与 FlClash 运行状态…");
    }

    private void refreshStreamVersion() {
        String streamVersion = Ui.versionOf(this, IslandModule.ASTRAFLOW);
        if (streamVersion == null) {
            setStatus(streamStatus, "未安装", STATE_ERR);
        } else {
            setStatus(streamStatus, "v" + streamVersion, STATE_OK);
        }
    }

    private void afterTimeout() {
        if (!isAlive()) return;
        if (!gotSysUi) {
            setStatus(sysuiStatus, "未生效", STATE_ERR);
        }
        if (!gotFlClash) {
            boolean installed = Ui.versionOf(this, IslandModule.FLCLASH) != null;
            setStatus(flClashStatus, installed ? "未运行" : "未安装", installed ? STATE_WARN : STATE_ERR);
            setStatus(islandStatus, "等待连接", STATE_GREY);
            if (hint != null) {
                hint.setText(installed
                        ? "未收到 FlClash 响应。请打开 FlClash；若仍无反应，请在 LSPosed 勾选「系统界面」与「FlClash」后点左上角快捷重启。"
                        : "当前设备尚未安装 FlClash（com.follow.clash）。");
            }
        }
    }

    private void applyState(String state, int sysui, String text, String title, Boolean running) {
        if (sysui == 1) {
            gotSysUi = true;
            setStatus(sysuiStatus, "已就绪", STATE_OK);
        } else if (sysui == 0) {
            gotSysUi = true;
            setStatus(sysuiStatus, "未生效", STATE_ERR);
        }

        if (state == null && text == null && running == null) {
            return;
        }

        gotFlClash = true;
        boolean proxyOn = running != null ? running : (text != null && !text.trim().isEmpty());
        setStatus(flClashStatus, proxyOn ? "代理运行中" : "已就绪", STATE_OK);

        if ("READY".equals(state)) {
            setStatus(islandStatus, "已连接", STATE_OK);
        } else if ("WAITING".equals(state)) {
            setStatus(islandStatus, "等待宿主", STATE_WARN);
        } else if ("NOT_INSTALLED".equals(state)) {
            setStatus(islandStatus, "未装星流", STATE_ERR);
        } else if ("REJECTED".equals(state)) {
            setStatus(islandStatus, "权限被拒", STATE_ERR);
        } else {
            setStatus(islandStatus, state == null ? "未知" : state, STATE_GREY);
        }

        if (speedTitle != null) {
            String cfg = (title != null && !title.trim().isEmpty()) ? ("当前网速 · " + title.trim()) : "当前网速";
            speedTitle.setText(proxyOn ? cfg : "当前网速");
        }
        if (speedLine != null) {
            String clean = text == null ? "" : text.trim();
            speedLine.setText(proxyOn && !clean.isEmpty() ? clean : "代理未开启");
        }
        if (hint != null) {
            if (!gotSysUi) {
                hint.setText("FlClash 已连接，但系统界面 Hook 尚未响应；请点左上角重启系统界面以放行星河岛投送权限。");
            } else if (proxyOn) {
                hint.setText("正在将实时上传 / 下载网速同步至星河岛胶囊与卡片。");
            } else {
                hint.setText("双进程 Hook 均已就绪，打开 FlClash 启动代理即可在星河岛看到实时网速。");
            }
        }
    }

    // ─────────────────────── 界面构建 ───────────────────────

    private int dp(float v) {
        return Ui.dp(this, v);
    }

    private View buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackground(ui.bg());
        Ui.applySystemBarsPadding(scroll);

        final int pad = dp(16);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, dp(8), pad, dp(28));
        scroll.addView(root);

        // 顶栏：左右对称双圆按钮（左：快捷重启，右：设置）
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        int iconPx = dp(20);
        int iconColor = ui.topIconColor();
        topBar.addView(ui.topIconButton(this, "快捷重启",
                Icons.restart(this, iconColor, iconPx), v -> showRestartDialog()));
        topBar.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        topBar.addView(ui.topIconButton(this, "设置",
                Icons.gear(this, iconColor, iconPx),
                v -> startActivity(new Intent(this, SettingsActivity.class))));
        root.addView(topBar);

        // 头部：圆形图标 + 模块名 + 可点选版本徽章
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setGravity(Gravity.CENTER_HORIZONTAL);
        hero.setPadding(0, dp(2), 0, dp(8));

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_launcher);
        int ls = dp(88);
        logo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        Drawable bgDrawable = logo.getDrawable();
        if (bgDrawable instanceof BitmapDrawable) {
            Bitmap src = ((BitmapDrawable) bgDrawable).getBitmap();
            Bitmap round = roundBitmap(src, ls);
            if (round != null) logo.setImageBitmap(round);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ls, ls);
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        hero.addView(logo, lp);

        TextView name = ui.text(this, "Hoshi no Capsule", 24f, ui.accent, true);
        name.setGravity(Gravity.CENTER);
        name.setPadding(0, dp(10), 0, 0);
        hero.addView(name, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        String myVer = Ui.versionOf(this, getPackageName());
        String verStr = "v" + (myVer == null ? IslandModule.VERSION_NAME : myVer);
        TextView verPill = ui.text(this, verStr, 12f, ui.accent, true);
        verPill.setPadding(dp(11), dp(3.5f), dp(11), dp(3.5f));
        verPill.setBackground(ui.roundRing(ui.accentSoft, dp(12), Math.max(1, dp(0.7f)), ui.accentBorder));
        verPill.setOnClickListener(v -> {
            Ui.performClickHaptic(v);
            checkUpdate(true);
        });
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        vlp.topMargin = dp(6);
        hero.addView(verPill, vlp);
        root.addView(hero);

        // 1. 运行状态（紧凑分组卡片 + 彩色圆点胶囊状态标）
        root.addView(ui.sectionTitle(this, "运行状态"));
        LinearLayout statusCard = ui.groupCard(this);
        sysuiStatus = addStatusRow(statusCard, "SystemUI", "放行星河岛投送权限 & 静默暂停中转", true);
        flClashStatus = addStatusRow(statusCard, "FlClash", "前台通知实时网速监听", true);
        islandStatus = addStatusRow(statusCard, "星河岛会话", "SDK 实时胶囊与卡片连接状态", true);
        streamStatus = addStatusRow(statusCard, "星流宿主", IslandModule.ASTRAFLOW, false);
        statusCard.setOnClickListener(v -> {
            Ui.performTickHaptic(v);
            refreshStatusNow();
            Toast.makeText(this, "已重新检测运行状态", Toast.LENGTH_SHORT).show();
        });
        refreshStreamVersion();
        root.addView(statusCard);

        // 2. 当前网速（等宽数字防抖动）
        LinearLayout speedCard = ui.card(this);
        speedTitle = ui.text(this, "当前网速", 12.5f, ui.sub, true);
        speedCard.addView(speedTitle);
        speedLine = ui.text(this, "—", 20.5f, ui.text, true);
        if (Build.VERSION.SDK_INT >= 21) {
            speedLine.setFontFeatureSettings("tnum");
        }
        speedLine.setPadding(0, dp(4), 0, 0);
        speedCard.addView(speedLine);
        hint = ui.text(this, "正在查询 SystemUI 与 FlClash 运行状态…", 12f, ui.sub, false);
        hint.setPadding(0, dp(5), 0, 0);
        hint.setLineSpacing(0, 1.18f);
        speedCard.addView(hint);
        root.addView(speedCard, Ui.lp(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(10), 0));

        // 3. 设备信息（与 v41 设置页统一的左标题右数值紧凑单行分组卡片）
        root.addView(ui.sectionTitle(this, "设备信息"));
        LinearLayout deviceCard = ui.groupCard(this);
        addCompactInfoRow(deviceCard, "设备型号", Build.MANUFACTURER + " " + Build.MODEL, true);
        addCompactInfoRow(deviceCard, "Android 版本", Build.VERSION.RELEASE + "（API " + Build.VERSION.SDK_INT + "）", true);
        addCompactInfoRow(deviceCard, "系统版本号", Build.DISPLAY, true);
        addCompactInfoRow(deviceCard, "模块版本", verStr, false);
        root.addView(deviceCard);

        // 4. 使用说明
        root.addView(ui.sectionTitle(this, "使用说明"));
        LinearLayout helpCard = ui.card(this);
        TextView helpTv = ui.text(this,
                "1. 在 LSPosed 中启用本模块，作用域勾选「系统界面」与「FlClash」。\n"
                        + "2. 安装或更新模块后，点左上角重启图标一键重启系统界面与 FlClash。\n"
                        + "3. 点右上角「设置」可切换卡片样式、5 款图标、50.00% 整卡居中位置及主题外观，即时生效。\n"
                        + "4. 展开星河岛大卡片可直接点「暂停」后台静默关闭代理。",
                13.5f, ui.text, false);
        helpTv.setLineSpacing(0, 1.26f);
        helpCard.addView(helpTv);
        root.addView(helpCard);

        // 5. 底部紧凑双栏快捷操作栏
        boolean hasFlClash = Ui.versionOf(this, IslandModule.FLCLASH) != null;
        boolean hasAstra = Ui.versionOf(this, IslandModule.ASTRAFLOW) != null;
        if (hasFlClash && hasAstra) {
            LinearLayout dualRow = new LinearLayout(this);
            dualRow.setOrientation(LinearLayout.HORIZONTAL);
            dualRow.addView(ui.primaryButton(this, "打开 FlClash", v -> openApp(IslandModule.FLCLASH)),
                    Ui.half(this, true));
            dualRow.addView(ui.primaryButton(this, "打开星流", v -> openApp(IslandModule.ASTRAFLOW)),
                    Ui.half(this, false));
            root.addView(dualRow, Ui.lp(LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT, dp(16), 0));

            root.addView(ui.primaryButton(this, "检查更新", v -> checkUpdate(true)),
                    Ui.lp(LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT, dp(10), 0));
        } else if (hasFlClash || hasAstra) {
            final String targetPkg = hasFlClash ? IslandModule.FLCLASH : IslandModule.ASTRAFLOW;
            final String targetLabel = hasFlClash ? "打开 FlClash" : "打开星流";
            LinearLayout dualRow = new LinearLayout(this);
            dualRow.setOrientation(LinearLayout.HORIZONTAL);
            dualRow.addView(ui.primaryButton(this, targetLabel, v -> openApp(targetPkg)),
                    Ui.half(this, true));
            dualRow.addView(ui.primaryButton(this, "检查更新", v -> checkUpdate(true)),
                    Ui.half(this, false));
            root.addView(dualRow, Ui.lp(LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT, dp(16), 0));
        } else {
            root.addView(ui.primaryButton(this, "检查更新", v -> checkUpdate(true)),
                    Ui.lp(LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT, dp(16), 0));
        }
        return scroll;
    }

    private Bitmap roundBitmap(Bitmap src, int size) {
        if (src == null || size <= 0) return null;
        try {
            Bitmap scaled = Bitmap.createScaledBitmap(src, size, size, true);
            Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(out);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            float r = size / 2f;
            canvas.drawCircle(r, r, r, paint);
            paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
            canvas.drawBitmap(scaled, 0, 0, paint);
            if (scaled != src) scaled.recycle();
            return out;
        } catch (Throwable t) {
            return null;
        }
    }

    private TextView addStatusRow(LinearLayout parent, String name, String desc, boolean divider) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(2), dp(11.5f), dp(2), dp(11.5f));

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        left.addView(ui.text(this, name, 15.8f, ui.text, true));
        TextView d = ui.text(this, desc, 11.8f, ui.sub, false);
        d.setPadding(0, dp(2), dp(8), 0);
        d.setSingleLine(true);
        d.setEllipsize(TextUtils.TruncateAt.END);
        left.addView(d);
        row.addView(left);

        TextView statusBadge = ui.text(this, "", 12f, ui.sub, true);
        statusBadge.setSingleLine(true);
        statusBadge.setGravity(Gravity.CENTER);
        statusBadge.setPadding(dp(9.5f), dp(4), dp(9.5f), dp(4));
        row.addView(statusBadge);

        parent.addView(row);
        if (divider) {
            parent.addView(ui.dividerView(this));
        }
        return statusBadge;
    }

    private void addCompactInfoRow(LinearLayout parent, String label, String value, boolean divider) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(2), dp(13.5f), dp(2), dp(13.5f));

        TextView l = ui.text(this, label, 15.5f, ui.text, false);
        row.addView(l);

        TextView v = ui.text(this, value == null ? "—" : value, 14.2f, ui.sub, false);
        v.setSingleLine(true);
        v.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        v.setGravity(Gravity.END);
        v.setPadding(dp(14), 0, 0, 0);
        row.addView(v, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        parent.addView(row);
        if (divider) {
            parent.addView(ui.dividerView(this));
        }
    }

    private void setStatus(TextView tv, String label, int stateKind) {
        if (tv == null) return;
        int fg;
        int bg;
        int border;
        if (stateKind == STATE_OK) {
            fg = ui.dark ? 0xFF34D399 : 0xFF1E8E50;
            bg = ui.dark ? 0x2634D399 : 0x182E9E5B;
            border = ui.dark ? 0x4434D399 : 0x302E9E5B;
        } else if (stateKind == STATE_WARN) {
            fg = ui.dark ? 0xFFFBBF24 : 0xFFC87600;
            bg = ui.dark ? 0x26FBBF24 : 0x18E08A00;
            border = ui.dark ? 0x44FBBF24 : 0x30E08A00;
        } else if (stateKind == STATE_ERR) {
            fg = ui.dark ? 0xFFF87171 : 0xFFD93025;
            bg = ui.dark ? 0x26F87171 : 0x16D93025;
            border = ui.dark ? 0x44F87171 : 0x2ED93025;
        } else {
            fg = ui.sub;
            bg = ui.chip;
            border = ui.dark ? 0x1EFFFFFF : 0x10000000;
        }
        tv.setText("● " + label);
        tv.setTextColor(fg);
        tv.setBackground(ui.roundRing(bg, dp(12), Math.max(1, dp(0.7f)), border));
    }

    private void openApp(String pkg) {
        try {
            Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
            if (launch != null) startActivity(launch);
        } catch (Throwable ignored) {
        }
    }

    private void showRestartDialog() {
        if (!isAlive()) return;
        dismissActiveDialog();
        final String[] titles = {
                "同时重启系统界面与 FlClash",
                "仅重启系统界面",
                "仅重启 FlClash"
        };
        final String[] descs = {
                "更新模块或首次激活作用域后一键生效",
                "重新加载 SystemUI 权限放行与暂停动作转发",
                "重新连接星河岛实时网速投送服务"
        };
        activeDialog = ui.showOptionsDialog(
                this,
                "快捷重启",
                "需要 Root 权限以重新加载模块作用域",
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
                if (flclash) {
                    cmd.append("am force-stop ").append(IslandModule.FLCLASH).append("; ");
                }
                if (sysui) {
                    cmd.append("killall ").append(IslandModule.SYSTEMUI)
                            .append(" 2>/dev/null || kill -9 $(pidof ").append(IslandModule.SYSTEMUI).append("); ");
                }
                Process p = Runtime.getRuntime().exec(new String[]{"su", "-c", cmd.toString()});
                p.waitFor();
                if (flclash) {
                    handler.postDelayed(() -> {
                        if (!isAlive()) return;
                        openApp(IslandModule.FLCLASH);
                        handler.postDelayed(this::refreshStatusNow, 1500L);
                    }, sysui ? 1800L : 400L);
                }
            } catch (Throwable t) {
                handler.post(() -> {
                    if (isAlive()) {
                        dismissActiveDialog();
                        activeDialog = ui.showInfoDialog(this, "重启失败",
                                "获取 Root 权限失败：" + t.getMessage(), "知道了", null);
                    }
                });
            }
        }, "HoshiNoCapsule-restart").start();
    }
}
