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
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** 模块桌面首页：实时监控双进程状态与网速、快捷重启 SystemUI/FlClash 以及安全云更新（全模块唯一联网功能）。 */
public class MainActivity extends Activity {
    public static final String PACKAGE = IslandModule.PACKAGE;
    public static final String ACTION_STATUS = IslandModule.ACTION_STATUS;
    public static final String ACTION_QUERY = IslandModule.ACTION_QUERY;

    private static final int C_OK = 0xFF2E9E5B;
    private static final int C_WARN = 0xFFE08A00;
    private static final int C_ERR = 0xFFD93025;
    private static final int C_GREY = 0xFF8A8A8F;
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
        sendQueryTo(IslandModule.SYSTEMUI, subscribe, false);
        sendQueryTo(IslandModule.FLCLASH, subscribe, true);
    }

    private void sendQueryTo(String targetPkg, boolean subscribe, boolean includeIslandPrefs) {
        try {
            Intent query = new Intent(ACTION_QUERY);
            query.setPackage(targetPkg);
            query.putExtra("subscribe", subscribe);
            if (includeIslandPrefs) {
                query.putExtra("capsule_mode", Ui.getCapsuleMode(this));
                query.putExtra("card_style", Ui.getCardStyle(this));
                query.putExtra("dashboard_metrics", Ui.getDashboardMetrics(this));
                query.putExtra("dashboard_icon", Ui.getDashboardIcon(this));
                query.putExtra("accent_key", Ui.getAccent(this));
                query.putExtra("center_card_text", Ui.isCenterCardText(this));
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
        activeDialog = ui.showLoadingDialog(this, "正在更新", "正在下载并校验 v" + checkInfo.versionName + " 安装包…");
        UpdateChecker.download(this, checkInfo, info -> {
            if (!isAlive()) return;
            if (UpdateChecker.MSG_STAGED_SELF_UPDATE.equals(info.message)) {
                dismissActiveDialog();
                activeDialog = ui.showLoadingDialog(this, "正在静默安装",
                        "正在覆盖安装 v" + checkInfo.versionName + "，完成后将自动重新打开…");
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
        setStatus(sysuiStatus, "检测中…", C_GREY);
        setStatus(flClashStatus, "检测中…", C_GREY);
        setStatus(islandStatus, "检测中…", C_GREY);
        if (speedTitle != null) speedTitle.setText("当前网速");
        if (speedLine != null) speedLine.setText("—");
        if (hint != null) hint.setText("正在查询 SystemUI 与 FlClash 运行状态…");
    }

    private void refreshStreamVersion() {
        String streamVersion = Ui.versionOf(this, IslandModule.ASTRAFLOW);
        if (streamVersion == null) {
            setStatus(streamStatus, "未安装", C_ERR);
        } else {
            setStatus(streamStatus, streamVersion, C_OK);
        }
    }

    private void afterTimeout() {
        if (!isAlive()) return;
        if (!gotSysUi) {
            setStatus(sysuiStatus, "未生效", C_ERR);
        }
        if (!gotFlClash) {
            boolean installed = Ui.versionOf(this, IslandModule.FLCLASH) != null;
            setStatus(flClashStatus, installed ? "未运行 / 未加载" : "未安装", installed ? C_WARN : C_ERR);
            setStatus(islandStatus, "等待 FlClash", C_GREY);
            if (hint != null) {
                hint.setText(installed
                        ? "未收到 FlClash 进程响应。请打开 FlClash；若已打开仍无反应，请在 LSPosed 中勾选「系统界面」与「FlClash」作用域并点左上角快捷重启。"
                        : "当前设备尚未安装 FlClash（com.follow.clash）。");
            }
        }
    }

    private void applyState(String state, int sysui, String text, String title, Boolean running) {
        if (sysui == 1) {
            gotSysUi = true;
            setStatus(sysuiStatus, "已就绪", C_OK);
        } else if (sysui == 0) {
            gotSysUi = true;
            setStatus(sysuiStatus, "未生效", C_ERR);
        }

        if (state == null && text == null && running == null) {
            return;
        }

        gotFlClash = true;
        boolean proxyOn = running != null ? running : (text != null && !text.trim().isEmpty());
        setStatus(flClashStatus, proxyOn ? "代理运行中" : "Hook 已就绪", C_OK);

        if ("READY".equals(state)) {
            setStatus(islandStatus, "已连接", C_OK);
        } else if ("WAITING".equals(state)) {
            setStatus(islandStatus, "等待星河岛", C_WARN);
        } else if ("NOT_INSTALLED".equals(state)) {
            setStatus(islandStatus, "未检测到星流", C_ERR);
        } else if ("REJECTED".equals(state)) {
            setStatus(islandStatus, "权限被拒", C_ERR);
        } else {
            setStatus(islandStatus, state == null ? "未知" : state, C_GREY);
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

        // 顶栏：清爽左右对称双按钮（左：快捷重启，右：设置）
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

        // 头部：圆形图标 + 模块名 + 版本号
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setGravity(Gravity.CENTER_HORIZONTAL);
        hero.setPadding(0, dp(4), 0, dp(14));

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_launcher);
        int ls = dp(96);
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

        TextView name = ui.text(this, "Hoshi no Capsule", 26f, ui.accent, true);
        name.setGravity(Gravity.CENTER);
        name.setPadding(0, dp(12), 0, 0);
        hero.addView(name, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        String myVer = Ui.versionOf(this, getPackageName());
        TextView ver = ui.text(this, "v" + (myVer == null ? IslandModule.VERSION_NAME : myVer),
                13f, ui.sub, false);
        ver.setGravity(Gravity.CENTER);
        ver.setPadding(0, dp(6), 0, 0);
        hero.addView(ver, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        root.addView(hero);

        // 运行状态（点击卡片也可手动立即刷新）
        root.addView(ui.sectionTitle(this, "运行状态"));
        LinearLayout statusCard = ui.card(this);
        sysuiStatus = addRow(statusCard, "SystemUI", "系统界面 Hook（放行星河岛投送权限 & 代发停止）", true);
        flClashStatus = addRow(statusCard, "FlClash", "前台服务通知网速监听", true);
        islandStatus = addRow(statusCard, "星河岛", "SDK 内容投送会话状态", true);
        streamStatus = addRow(statusCard, "星流", "星河岛宿主（" + IslandModule.ASTRAFLOW + "）", false);
        statusCard.setOnClickListener(v -> {
            refreshStatusNow();
            Toast.makeText(this, "已重新检测运行状态", Toast.LENGTH_SHORT).show();
        });
        refreshStreamVersion();
        root.addView(statusCard);

        // 当前网速
        LinearLayout speedCard = ui.card(this);
        speedTitle = ui.text(this, "当前网速", 13f, ui.sub, false);
        speedCard.addView(speedTitle);
        speedLine = ui.text(this, "—", 20f, ui.text, true);
        speedLine.setPadding(0, dp(4), 0, 0);
        speedCard.addView(speedLine);
        hint = ui.text(this, "正在查询 SystemUI 与 FlClash 运行状态…", 12f, ui.sub, false);
        hint.setPadding(0, dp(6), 0, 0);
        hint.setLineSpacing(0, 1.15f);
        speedCard.addView(hint);
        root.addView(speedCard, Ui.lp(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(12), 0));

        // 设备信息
        root.addView(ui.sectionTitle(this, "设备信息"));
        LinearLayout deviceCard = ui.card(this);
        addInfo(deviceCard, Build.MANUFACTURER + " " + Build.MODEL, "设备型号", true);
        addInfo(deviceCard, Build.VERSION.RELEASE + "（API " + Build.VERSION.SDK_INT + "）", "Android 版本", true);
        addInfo(deviceCard, Build.DISPLAY, "系统版本号", true);
        addInfo(deviceCard, "v" + (myVer == null ? IslandModule.VERSION_NAME : myVer), "模块版本", false);
        root.addView(deviceCard);

        // 使用说明
        root.addView(ui.sectionTitle(this, "使用说明"));
        LinearLayout helpCard = ui.card(this);
        TextView helpTv = ui.text(this,
                "1. 在 LSPosed 中启用本模块，作用域勾选「系统界面」与「FlClash」。\n"
                        + "2. 首次安装或更新模块后，点左上角重启图标一键重启系统界面与 FlClash。\n"
                        + "3. 可在右上角「设置」中随时切换展开卡片样式、胶囊与卡片图标、胶囊速率模式及文字居中，即时生效。\n"
                        + "4. 展开星河岛卡片可查看当前配置名并直接点击「暂停 / 停止」后台静默关闭代理。",
                14f, ui.text, false);
        helpTv.setLineSpacing(0, 1.25f);
        helpCard.addView(helpTv);
        root.addView(helpCard);

        // 底部快捷按钮
        if (Ui.versionOf(this, IslandModule.FLCLASH) != null) {
            root.addView(ui.primaryButton(this, "打开 FlClash", v -> openApp(IslandModule.FLCLASH)),
                    Ui.lp(LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT, dp(16), 0));
        }
        root.addView(ui.primaryButton(this, "检查更新", v -> checkUpdate(true)),
                Ui.lp(LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT, dp(10), 0));
        if (Ui.versionOf(this, IslandModule.ASTRAFLOW) != null) {
            root.addView(ui.primaryButton(this, "打开星流", v -> openApp(IslandModule.ASTRAFLOW)),
                    Ui.lp(LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT, dp(10), 0));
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

    private TextView addRow(LinearLayout parent, String name, String desc, boolean divider) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(12), 0, dp(12));

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        left.addView(ui.text(this, name, 17f, ui.text, true));
        TextView d = ui.text(this, desc, 12f, ui.sub, false);
        d.setPadding(0, dp(3), 0, 0);
        left.addView(d);
        row.addView(left);

        TextView status = ui.text(this, "", 14f, C_GREY, true);
        status.setGravity(Gravity.END);
        status.setPadding(dp(8), 0, 0, 0);
        row.addView(status);

        parent.addView(row);
        if (divider) {
            parent.addView(ui.dividerView(this));
        }
        return status;
    }

    private void addInfo(LinearLayout parent, String value, String label, boolean divider) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(0, dp(10), 0, dp(10));
        col.addView(ui.text(this, value == null ? "—" : value, 16f, ui.text, true));
        TextView l = ui.text(this, label, 12f, ui.sub, false);
        l.setPadding(0, dp(3), 0, 0);
        col.addView(l);
        parent.addView(col);
        if (divider) {
            parent.addView(ui.dividerView(this));
        }
    }

    private void setStatus(TextView tv, String text, int color) {
        if (tv == null) return;
        tv.setText(text);
        tv.setTextColor(color);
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
