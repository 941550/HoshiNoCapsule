package com.hoshinocapsule;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Dialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewParent;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.HashSet;

/**
 * 设置页（v47 恒定画幅可互动星河岛弹性预览台 + 真实节点与实时网速联动 + 六合一极光/二次元徽章船坞）：
 * - 置顶可互动「预览台」：支持点胶囊弹簧展开烟熏毛玻璃大卡、点卡片收起回胶囊、点右上角暂停演示原生 Outro 退场动效，
 *   并在 FlClash 运行时实时同步当前真实节点名称、上下行网速、运行时长与 CPU/内存（未运行时自动回退示例预览）
 * - 对称六合一液态玻璃图标船坞（星轨 / 灵猫 / 星漩 / 狐面 / 团子 / 原生）
 * - 胶囊与卡片排版整合卡（无关子项智能收起，内嵌液态开关与 50.00% 中线磁吸微震厚胶囊滑块 + 防误触重置确认弹窗）
 * - 界面与外观切换原地无缝重绘并在首帧前锁定原滚动位置与抽屉展开态，绝不跳回顶部
 */
public class SettingsActivity extends Activity {
    private static final int STEP_BP = 5; // 单次微调 0.05%（5 基点）
    private static final int SNAP_CENTER_RADIUS_BP = 18; // 手指拖动经过 50.00% ± 0.18% 时轻吸归中
    private static final long DRAG_BROADCAST_INTERVAL_MS = 80L;
    private static final long AUTO_REPEAT_INITIAL_MS = 320L;
    private static final long AUTO_REPEAT_INTERVAL_MS = 55L;
    private static final long LIVE_HEARTBEAT_MS = 3000L;

    private static final int PHASE_ACTIVE = 0;
    private static final int PHASE_OUTRO = 1;
    private static final int PHASE_STOPPED = 2;

    private static final String[][] RECENT_LOGS = {
            {"v54", "副岛实时网速负载环 & 内存纹理瘦身优化",
                    "新增星河岛原生「副岛网速负载环」及独立开关（方案 A：有音乐/计时器抢占主岛退居右侧小圆球时，外圈按 5% 防抖步进动态点亮主题色进度环，待机 < 16 KB/s 自动隐环恢复满幅徽章，并与置顶预览台实时联动）；FlClash 后台改为单槽 128×128 徽章缓存（跨进程纹理体积直降 67%）；全套桌面图标无损升级透明 WebP 大幅缩减安装包体积；磁吸徽章转盘升级双卡差量刷新，极光底幕支持预计算 dp 与 15 秒静止零功耗休眠；补齐 isFirstPackage 校验、Emoji 代理对安全裁剪与非阻塞暂停调度。"},
            {"v53", "跨进程广播身份鉴权 & 接收器权限收紧",
                    "收紧跨进程广播安全边界：系统亮灭屏与字号配置广播迁移至 RECEIVER_NOT_EXPORTED 非导出隔离接收器；SystemUI、FlClash 与模块主界面之间的全部跨进程定向广播均新增基于系统 ActivityManagerService 不可伪造 PendingIntent 凭据与 UID 白名单的双向发送方身份校验（Android 14+ 叠加 getSentFromPackage / getSentFromUid 原生核验），彻底阻断同设备其他应用伪造广播篡改配置或误触发暂停代理。"},
            {"v52", "纯离线零权限纯净版",
                    "彻底移除云端更新组件与全部权限声明，全包实现零权限申请、零网络代码 100% 纯本地离线运行。"},
            {"v51", "透明渐隐边缘 & 跨线程竞态与字号自适应修复",
                    "磁吸徽章转盘两侧升级为原生硬件级 Alpha 透明渐隐裁切（切换任意主题色与呼吸底幕均零色差），修复滑动未停稳时切换外观偶发回跳一枚徽章的问题；跨进程星河岛回调统一串行化至单工作线程并在断连时即时复位重绑；新增系统字体/显示大小变更自动重算胶囊对称与卡片 50.00% 居中留白；优化大字号下首页顶栏双胶囊自适应防挤压排版与图标静态缓存；修复 Root 静默自更新 8 秒过早误弹系统安装器的问题并新增下载包名一致性校验。"},
            {"v50", "11 款全系徽章磁吸焦点转盘 & 省电自愈打磨",
                    "全新升级「磁吸焦点转盘」左右滑动选徽章（居中自动放大、刻度微震滑到即选、支持长按或点放大鉴赏高清微雕大图），新增「云鹤衔星」「九尾星狐」「沧溟云龙」「琉璃灵蝶」「金鸾流火」五款重工掐丝珐琅徽章并完整保留五款随主题色动态换肤的经典极光/二次元徽章与原生图标（共 11 款）；桌面首页节点胶囊同步点缀当前徽章；修复锁屏撞上限流 25 秒掉岛竞态，新增星流重启自动重连自愈、退后台零延迟退订广播、返回首页零闪烁、快捷重启校验 Root 退出码及云更新取消下载与缓存自动清理。"},
            {"v49", "修复双栏大字卡实时网速与节点直显",
                    "修复星流宿主 MirrorCard 模板因中间文字覆盖比分槽位导致双栏大字卡不显示实时网速的问题：现左中右三列大号亮白主字分别直显「↑ 上传速率」「当前节点名称」「↓ 下载速率」，下方副行同步展示「CPU / 内存」（或上传/下载标签）与运行时长，并 1:1 对齐设置页预览台。"},
            {"v48", "双栏大字卡 & 紧凑贴边胶囊 & 零闪烁直显",
                    "新增「双栏大字卡」高亮展开卡片样式（原生 MirrorCard 左右大号白字呈现实时上下行速率，解决白天浅色模式下数值偏暗问题）；双速率胶囊新增「挖孔对称居中 / 紧凑贴边」右侧对齐切换并同步预览台细空白字距；从首页进入设置页第 0 帧直显真实节点零闪烁；新增省电模式极光底幕自动静止、云更新精确百分比与 3 次断流自动重试及 notify 通知刷新兼容。"},
            {"v47", "互动星河岛预览台 & 狐面/团子徽章",
                    "置顶「预览台」升级为恒定画幅顶部居中可互动舞台（支持点胶囊柔顺缓动展开烟熏毛玻璃大卡、点卡片收起回胶囊且整体尺寸恒定不跳动、点暂停演示原生 Outro 退场动效），并实时接入 FlClash 当前真实节点与上下行网速；新增「花火狐面」「幻星团子」两款二次元风矢量徽章并移除原双流图标。"},
            {"v45", "重置二次确认弹窗 & 独立磨砂微调键",
                    "点击水平位置「重置」新增极光液态玻璃二次确认弹窗（取消 / 重置），同时将重置胶囊移至左侧标题旁并升级右侧独立宽间距 ‹ / › 磨砂按键，彻底杜绝误触丢失微调位置。"},
            {"v44", "原地无缝切换外观 & 锁定滚动位置",
                    "切换深浅模式、圆角风格与主题色彩升级为原地无缝重绘，并在首帧上屏前精确锁定原滚动位置与抽屉展开状态，彻底消除切换外观自动跳回顶部与闪屏问题。"},
            {"v43", "Bento 极光棱镜液态玻璃重构",
                    "全界面升级极光棱镜液态玻璃折射材质与三色呼吸极光底幕；首页重构为一屏式 Bento 双速率仪表盘与 2×2 快捷磁贴；设置页置顶实时联动预览台、换用对称图标船坞，并将使用帮助与更新日志升级为可按版本独立展开的双重折叠磨砂胶囊抽屉。"},
            {"v42", "胶囊像素平衡 & 高速着色 & 磁吸微震",
                    "状态栏双速率胶囊升级为真像素宽度对称平衡，≥ 1.0 MB/s 高速流量自动点亮主题色；50.00% 厚胶囊滑块新增中线磁吸微震与 ‹/› 长按连续步进；云更新支持厚胶囊实时百分比进度条。"},
            {"v41", "悬浮圆角弹出菜单 & 厚胶囊滑块",
                    "设置页多选大按钮精简为单行悬浮圆角弹出菜单，50.00% 左右位置条升级为内嵌白圆点厚胶囊滑块。"},
            {"v40", "整卡宽度绝对居中 & 50.00% 位置微调",
                    "展开卡片文字按整张卡片总宽度几何中心对齐，新增 0.00%–100.00% 双位小数位置无极调节，彻底消除左右图标与按钮宽度差偏移。"},
            {"v39", "星芒灵猫 / 跃迁星漩 & 实时预览台",
                    "新增两款磨砂极光玻璃矢量徽章，设置页内嵌曜石黑星河岛实时联动预览台。"}
    };

    private static final String[][] OLDER_LOGS = {
            {"v38", "防幽灵胶囊 & Outro 丝滑退场",
                    "新增 Service.onDestroy 兜底与 setStaleAt 超时回收，关闭代理展示原生 Outro「已暂停」动效，并加入常驻 SystemUI 冷启动配置同步。"},
            {"v37", "零统计纯净版 & 默认同步换肤",
                    "彻底移除匿名统计及全部非更新联网代码；状态栏主副胶囊与展开大卡片默认同步换肤。"},
            {"v36", "息屏零唤醒休眠省电",
                    "锁屏息屏期间自动暂停跨进程投送与 CPU/内存采样，亮屏瞬时恢复，大幅降低待机开销。"},
            {"v33–35", "极光玻璃徽章 & 守护式静默自更新",
                    "重绘高清矢量极光徽章，支持双样式通用，并升级脱离进程式 Root 静默覆盖安装。"},
            {"v30–32", "详情仪表盘 & 胶囊三速率模式",
                    "新增详情仪表盘展开大卡与文字居中开关，支持下载 / 双速率 / 上传三种胶囊显示模式即时切换。"},
            {"v13–29", "早期基础架构迭代",
                    "模块定名 Hoshi no Capsule，完成双进程权限放行与后台静默暂停、4 套主题色、Miux/COUI 双风格及定制圆角弹窗体系。"}
    };

    private Ui ui;
    private String signature;
    private ScrollView mainScroll;
    private Dialog activeDialog;
    private final Handler repeatHandler = new Handler(Looper.getMainLooper());
    private final Handler liveHandler = new Handler(Looper.getMainLooper());

    // 折叠抽屉与互动预览台状态保持（切换外观或系统配置重建时保持展开项不丢失）
    private boolean helpDrawerOpen = false;
    private boolean changelogDrawerOpen = false;
    private boolean olderLogsExpanded = false;
    private final HashSet<String> openLogVers = new HashSet<String>();

    private boolean stageExpanded = false;
    private int stagePhase = PHASE_ACTIVE;
    private boolean userTouchedStage = false;
    private int stageAnimSerial = 0;
    private int builtDashTileCount = 0;
    private TextView[] stageDashTileValues;

    // 实时 FlClash 真实节点与上下行网速同步状态（未运行时自动回退示例数据）
    private boolean receiverRegistered = false;
    private boolean holdingLiveSub = false;
    private boolean liveProxyRunning = false;
    private String liveNodeTitle = "";
    private String liveRawSpeedText = "";
    private String liveUptimeText = "";
    private String liveCpuText = "";
    private String liveMemText = "";
    private String liveActionLabel = "";

    private final Runnable liveHeartbeatTask = new Runnable() {
        @Override
        public void run() {
            queryFlClashLiveStatus();
            liveHandler.postDelayed(this, LIVE_HEARTBEAT_MS);
        }
    };

    private final Runnable outroFinishTask = new Runnable() {
        @Override
        public void run() {
            if (!isAlive()) return;
            stagePhase = PHASE_STOPPED;
            refreshLivePreviewStage();
        }
    };

    private void seedLiveStateFromSnapshot() {
        if (!Ui.LiveSnapshot.hasFlClash) return;
        liveProxyRunning = Ui.LiveSnapshot.running;
        liveNodeTitle = Ui.LiveSnapshot.title;
        liveRawSpeedText = Ui.LiveSnapshot.text;
        liveUptimeText = Ui.LiveSnapshot.uptime;
        liveCpuText = Ui.LiveSnapshot.cpu;
        liveMemText = Ui.LiveSnapshot.mem;
        liveActionLabel = Ui.LiveSnapshot.actionLabel;
    }

    private final BroadcastReceiver statusReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null) return;
            if (!IpcAuth.verifyCaller(this, context != null ? context : SettingsActivity.this,
                    intent, IslandModule.FLCLASH, IslandModule.SYSTEMUI)) {
                return;
            }
            if (!intent.hasExtra("running")
                    && intent.getStringExtra("state") == null
                    && intent.getStringExtra("text") == null) {
                return; // 忽略仅来自 SystemUI 的保活回执
            }
            Ui.LiveSnapshot.updateFromStatusIntent(intent);
            seedLiveStateFromSnapshot();
            refreshLivePreviewStage();
        }
    };

    // 1. 置顶可互动预览台引用
    private FrameLayout stageInteractiveZone;
    private LinearLayout stageCapsRow;
    private LinearLayout stageMainPill;
    private FrameLayout stageSubPill;
    private SatelliteRingView stageSubPillRingView;
    private LinearLayout stageExpBox;
    private ImageView stageCapIconView;
    private ImageView stageSubPillIconView;
    private ImageView stageExpIconView;
    private TextView stageActiveTagView;
    private TextView stageCapLeftRate;
    private View stageCapCameraHole;
    private TextView stageCapRightRate;
    private FrameLayout stageExpTopHeader;
    private TextView stageExpTitleView;
    private TextView stageExpSubtitleView;
    private TextView stageExpCompactStopBtn;
    private LinearLayout stageDashTilesBox;
    private LinearLayout stageMirrorBox;
    private TextView stageMirrorTitleView;
    private TextView stageMirrorUpScoreView;
    private TextView stageMirrorDownScoreView;
    private TextView stageMirrorLeftNoteView;
    private TextView stageMirrorRightNoteView;
    private TextView stageMirrorCenterGlyphView;
    private TextView stageMirrorDetailView;
    private TextView stageHintTv;
    private TextView stageToggleBtn;

    // 2. 11 款全系徽章磁吸焦点转盘引用
    private TextView dockActiveDescTv;
    private MagneticBadgeScrollView badgeCarouselView;
    private int carouselFocusedIdx = -1;
    private long lastCarouselBroadcastElapsed = 0L;

    // 3. 排版分组行与自动折叠容器引用
    private TextView capsuleModeValueTv;
    private LinearLayout capAlignBlock;
    private TextView capAlignValueTv;
    private Ui.LiquidSwitchView satelliteRingSwitch;
    private TextView cardStyleValueTv;
    private LinearLayout dashMetricsBlock;
    private TextView dashMetricsValueTv;
    private LinearLayout centerConfigBlock;
    private Ui.LiquidSwitchView centerLiquidSwitch;
    private LinearLayout posSliderSection;
    private CapsuleSliderView posCapsuleSlider;
    private TextView posValueTv;
    private TextView posResetTv;
    private long lastDragBroadcastElapsed = 0L;

    private final Bitmap[] previewIconBitmaps = new Bitmap[Ui.DASH_ICON_KEYS.length];

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ui = new Ui(this);
        signature = ui.signature();
        setTheme(ui.activityThemeRes());
        super.onCreate(savedInstanceState);

        int restoredScrollY = 0;
        boolean autoDemoExpand = true;
        if (savedInstanceState != null) {
            autoDemoExpand = false;
            restoredScrollY = savedInstanceState.getInt("settings_scroll_y", 0);
            helpDrawerOpen = savedInstanceState.getBoolean("settings_help_open", false);
            changelogDrawerOpen = savedInstanceState.getBoolean("settings_changelog_open", false);
            olderLogsExpanded = savedInstanceState.getBoolean("settings_older_open", false);
            stageExpanded = savedInstanceState.getBoolean("settings_stage_exp", true);
            stagePhase = savedInstanceState.getInt("settings_stage_phase", PHASE_ACTIVE);
            userTouchedStage = true;
            ArrayList<String> savedVers = savedInstanceState.getStringArrayList("settings_open_vers");
            if (savedVers != null) {
                openLogVers.clear();
                openLogVers.addAll(savedVers);
            } else {
                openLogVers.add(RECENT_LOGS[0][0]);
            }
        } else {
            openLogVers.add(RECENT_LOGS[0][0]);
        }

        seedLiveStateFromSnapshot();
        ui.setupStatusBar(this);
        prepareIconBitmaps();
        setContentView(buildUi());
        if (restoredScrollY > 0) {
            Ui.restoreScrollBeforeDraw(mainScroll, restoredScrollY);
        } else if (autoDemoExpand) {
            liveHandler.postDelayed(() -> {
                if (isAlive() && !userTouchedStage && stagePhase == PHASE_ACTIVE) {
                    setStageExpanded(true, true);
                }
            }, 550L);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (mainScroll != null) {
            outState.putInt("settings_scroll_y", mainScroll.getScrollY());
        }
        outState.putBoolean("settings_help_open", helpDrawerOpen);
        outState.putBoolean("settings_changelog_open", changelogDrawerOpen);
        outState.putBoolean("settings_older_open", olderLogsExpanded);
        outState.putBoolean("settings_stage_exp", stageExpanded);
        outState.putInt("settings_stage_phase", stagePhase == PHASE_OUTRO ? PHASE_STOPPED : stagePhase);
        outState.putStringArrayList("settings_open_vers", new ArrayList<String>(openLogVers));
    }

    private boolean isAlive() {
        if (Build.VERSION.SDK_INT >= 17 && isDestroyed()) return false;
        return !isFinishing();
    }

    private void queryFlClashLiveStatus() {
        sendFlClashSubscribe(true);
    }

    private void sendFlClashSubscribe(boolean subscribe) {
        try {
            Intent query = new Intent(IslandModule.ACTION_QUERY);
            query.setPackage(IslandModule.FLCLASH);
            query.putExtra("subscribe", subscribe);
            if (subscribe) {
                Ui.attachIslandConfigExtras(this, query, Ui.getConfigTimestamp(this));
            }
            IpcAuth.attachCallerToken(this, query);
            sendBroadcast(query);
        } catch (Throwable ignored) {
        }
    }

    /** 原地无缝刷新深浅模式、圆角风格或主题色彩，在首帧绘制前锁定原滚动位置，不跳回顶部也不闪屏。 */
    private void applyAppearanceInPlace() {
        commitCarouselSelectionNow();
        final int savedScrollY = (mainScroll != null) ? mainScroll.getScrollY() : 0;
        final int savedTopPad = (mainScroll != null) ? mainScroll.getPaddingTop() : 0;
        final int savedBotPad = (mainScroll != null) ? mainScroll.getPaddingBottom() : 0;
        repeatHandler.removeCallbacksAndMessages(null);
        dismissActiveDialog();

        ui = new Ui(this);
        signature = ui.signature();
        ui.setupStatusBar(this);
        prepareIconBitmaps();
        builtDashTileCount = 0;
        stageDashTileValues = null;

        View newRoot = buildUi();
        if (mainScroll != null && (savedTopPad > 0 || savedBotPad > 0)) {
            mainScroll.setPadding(0, savedTopPad, 0, savedBotPad);
        }
        setContentView(newRoot);
        if (Build.VERSION.SDK_INT >= 20 && mainScroll != null) {
            mainScroll.requestApplyInsets();
        }
        Ui.restoreScrollBeforeDraw(mainScroll, savedScrollY);
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (!holdingLiveSub) {
            holdingLiveSub = true;
            Ui.retainLiveSubscription();
        }
        if (!receiverRegistered) {
            IntentFilter filter = new IntentFilter(IslandModule.ACTION_STATUS);
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(statusReceiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                registerReceiver(statusReceiver, filter);
            }
            receiverRegistered = true;
        }
        queryFlClashLiveStatus();
        liveHandler.removeCallbacks(liveHeartbeatTask);
        liveHandler.postDelayed(liveHeartbeatTask, LIVE_HEARTBEAT_MS);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (ui == null || !new Ui(this).signature().equals(signature)) {
            applyAppearanceInPlace();
        }
    }

    @Override
    protected void onPause() {
        commitCarouselSelectionNow();
        super.onPause();
    }

    private void commitCarouselSelectionNow() {
        if (carouselFocusedIdx >= 0 && carouselFocusedIdx < Ui.DASH_ICON_KEYS.length) {
            String targetKey = Ui.DASH_ICON_KEYS[carouselFocusedIdx];
            if (!targetKey.equals(Ui.getDashboardIcon(this))) {
                Ui.setDashboardIcon(this, targetKey);
            }
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        repeatHandler.removeCallbacksAndMessages(null);
        liveHandler.removeCallbacks(liveHeartbeatTask);
        liveHandler.removeCallbacks(outroFinishTask);
        if (holdingLiveSub) {
            holdingLiveSub = false;
            if (Ui.releaseLiveSubscription()) {
                sendFlClashSubscribe(false);
            }
        }
        if (stagePhase == PHASE_OUTRO) {
            stagePhase = PHASE_STOPPED;
        }
        if (receiverRegistered) {
            try {
                unregisterReceiver(statusReceiver);
            } catch (Throwable ignored) {
            }
            receiverRegistered = false;
        }
    }

    @Override
    protected void onDestroy() {
        liveHandler.removeCallbacksAndMessages(null);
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

    private void prepareIconBitmaps() {
        for (int i = 0; i < Ui.DASH_ICON_KEYS.length; i++) {
            String k = Ui.DASH_ICON_KEYS[i];
            if ("app".equals(k)) {
                previewIconBitmaps[i] = Icons.appIconBadgeForPreview(this, IslandModule.FLCLASH, ui.accentKey);
            } else {
                previewIconBitmaps[i] = Icons.dashboardBadge(this, k, ui.accentKey);
            }
        }
    }

    private int iconIndexOf(String key) {
        return Ui.indexOfKey(Ui.DASH_ICON_KEYS, key);
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }

    private View buildUi() {
        ScrollView scroll = new ScrollView(this);
        this.mainScroll = scroll;
        Ui.applySystemBarsPadding(scroll);

        final int pad = dp(15);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, dp(8), pad, dp(28));
        scroll.addView(root);

        // 0. 顶栏：圆形极光玻璃返回按钮 + 居中标题
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        int size = dp(40);
        bar.addView(ui.topIconButton(this, "返回",
                Icons.back(this, ui.topIconColor(), dp(20)), v -> finish()));

        TextView title = ui.text(this, "星河岛与外观设置", 17.5f, ui.text, true);
        title.setGravity(Gravity.CENTER);
        bar.addView(title, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(new View(this), new LinearLayout.LayoutParams(size, size));
        root.addView(bar, Ui.lp(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 0, dp(10)));

        // 1. 置顶可互动星河岛实时预览台
        root.addView(buildLivePreviewStage());

        // 2. 胶囊与卡片图标：对称六合一液态玻璃图标船坞
        root.addView(ui.sectionTitle(this, "胶囊与卡片图标"));
        root.addView(buildIconDockCard());

        // 3. 胶囊与卡片排版（整合速率、样式、自动折叠数据项、整卡居中开关与 50.00% 磁吸滑块）
        root.addView(ui.sectionTitle(this, "胶囊与卡片排版"));
        LinearLayout typoCard = ui.groupCard(this);

        String initCapMode = Ui.getCapsuleMode(this);
        int initCapIdx = Ui.indexOfKey(Ui.CAPSULE_KEYS, initCapMode);
        capsuleModeValueTv = createValueLabel(Ui.CAPSULE_NAMES[initCapIdx]);
        final LinearLayout capModeRow = buildDropdownRow("胶囊速率显示", capsuleModeValueTv);
        capModeRow.setOnClickListener(v -> {
            int curIdx = Ui.indexOfKey(Ui.CAPSULE_KEYS, Ui.getCapsuleMode(this));
            ui.showDropdownPopup(this, capModeRow, Ui.CAPSULE_NAMES, curIdx, idx -> {
                String chosenCap = Ui.CAPSULE_KEYS[idx];
                Ui.setCapsuleMode(this, chosenCap);
                capsuleModeValueTv.setText(Ui.CAPSULE_NAMES[idx]);
                if (capAlignBlock != null) {
                    capAlignBlock.setVisibility("both".equals(chosenCap) ? View.VISIBLE : View.GONE);
                }
                ensureStageActiveAndExpanded(false);
            });
        });
        typoCard.addView(capModeRow);

        // 仅在「上传 + 下载速率」双速率胶囊下展开右侧对齐选项（挖孔对称居中 / 紧凑贴边）
        capAlignBlock = new LinearLayout(this);
        capAlignBlock.setOrientation(LinearLayout.VERTICAL);
        capAlignBlock.addView(ui.dividerView(this));

        int initAlignIdx = Ui.indexOfKey(Ui.CAPSULE_ALIGN_KEYS, Ui.getCapsuleAlign(this));
        capAlignValueTv = createValueLabel(Ui.CAPSULE_ALIGN_NAMES[initAlignIdx]);
        final LinearLayout capAlignRow = buildDropdownRow("胶囊右侧对齐", capAlignValueTv);
        capAlignRow.setOnClickListener(v -> {
            int curIdx = Ui.indexOfKey(Ui.CAPSULE_ALIGN_KEYS, Ui.getCapsuleAlign(this));
            ui.showDropdownPopup(this, capAlignRow, Ui.CAPSULE_ALIGN_NAMES, curIdx, idx -> {
                Ui.setCapsuleAlign(this, Ui.CAPSULE_ALIGN_KEYS[idx]);
                capAlignValueTv.setText(Ui.CAPSULE_ALIGN_NAMES[idx]);
                ensureStageActiveAndExpanded(false);
            });
        });
        capAlignBlock.addView(capAlignRow);
        capAlignBlock.setVisibility("both".equals(initCapMode) ? View.VISIBLE : View.GONE);
        typoCard.addView(capAlignBlock);

        typoCard.addView(ui.dividerView(this));

        // 退居右侧副岛小圆球时的实时网速负载环开关（方案 A：闲置自动隐环 · 有网速动态亮环）
        boolean satRingEnabled = Ui.isSatelliteRingEnabled(this);
        LinearLayout satRingRow = new LinearLayout(this);
        satRingRow.setOrientation(LinearLayout.HORIZONTAL);
        satRingRow.setGravity(Gravity.CENTER_VERTICAL);
        satRingRow.setPadding(dp(2), dp(11.5f), dp(2), dp(11.5f));

        LinearLayout satRingTextCol = new LinearLayout(this);
        satRingTextCol.setOrientation(LinearLayout.VERTICAL);
        satRingTextCol.setPadding(0, 0, dp(10), 0);
        satRingTextCol.addView(ui.text(this, "副岛网速负载环", 15.2f, ui.text, false));
        TextView satRingDesc = ui.text(this, "退居右侧小圆球时外圈显示实时网速光环，待机自动隐环", 11.4f, ui.sub, false);
        satRingDesc.setPadding(0, dp(2.5f), 0, 0);
        satRingTextCol.addView(satRingDesc);
        satRingRow.addView(satRingTextCol, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        satelliteRingSwitch = new Ui.LiquidSwitchView(
                this, ui.dark, ui.dark ? ui.accent : ui.accentFill, satRingEnabled);
        satelliteRingSwitch.setOnChangeListener(checked -> {
            Ui.performTickHaptic(satelliteRingSwitch);
            Ui.setSatelliteRingEnabled(this, checked);
            ensureStageActiveAndExpanded(false);
        });
        satRingRow.setOnClickListener(v -> satelliteRingSwitch.toggle());
        satRingRow.addView(satelliteRingSwitch);
        typoCard.addView(satRingRow);

        typoCard.addView(ui.dividerView(this));

        String initCardStyle = Ui.getCardStyle(this);
        int initStyleIdx = Ui.indexOfKey(Ui.CARD_STYLE_KEYS, initCardStyle);
        cardStyleValueTv = createValueLabel(Ui.CARD_STYLE_NAMES[initStyleIdx]);
        final LinearLayout styleRow = buildDropdownRow("展开卡片样式", cardStyleValueTv);
        styleRow.setOnClickListener(v -> {
            int curIdx = Ui.indexOfKey(Ui.CARD_STYLE_KEYS, Ui.getCardStyle(this));
            ui.showDropdownPopup(this, styleRow, Ui.CARD_STYLE_NAMES, curIdx, idx -> {
                String chosen = Ui.CARD_STYLE_KEYS[idx];
                Ui.setCardStyle(this, chosen);
                cardStyleValueTv.setText(Ui.CARD_STYLE_NAMES[idx]);
                if (dashMetricsBlock != null) {
                    boolean showMetrics = "dashboard".equals(chosen) || "mirror".equals(chosen);
                    dashMetricsBlock.setVisibility(showMetrics ? View.VISIBLE : View.GONE);
                }
                if (centerConfigBlock != null) {
                    centerConfigBlock.setVisibility("mirror".equals(chosen) ? View.GONE : View.VISIBLE);
                }
                ensureStageActiveAndExpanded(true);
            });
        });
        typoCard.addView(styleRow);

        // 在「详情仪表盘」与「双栏大字卡」下均支持切换是否附带 CPU · 内存，选「紧凑单行」时自动收起
        dashMetricsBlock = new LinearLayout(this);
        dashMetricsBlock.setOrientation(LinearLayout.VERTICAL);
        dashMetricsBlock.addView(ui.dividerView(this));

        int initMetricIdx = Ui.indexOfKey(Ui.DASH_METRIC_KEYS, Ui.getDashboardMetrics(this));
        dashMetricsValueTv = createValueLabel(Ui.DASH_METRIC_NAMES[initMetricIdx]);
        final LinearLayout dashMetricsRow = buildDropdownRow("仪表盘数据项", dashMetricsValueTv);
        dashMetricsRow.setOnClickListener(v -> {
            int curIdx = Ui.indexOfKey(Ui.DASH_METRIC_KEYS, Ui.getDashboardMetrics(this));
            ui.showDropdownPopup(this, dashMetricsRow, Ui.DASH_METRIC_POPUP_NAMES, curIdx, idx -> {
                Ui.setDashboardMetrics(this, Ui.DASH_METRIC_KEYS[idx]);
                dashMetricsValueTv.setText(Ui.DASH_METRIC_NAMES[idx]);
                ensureStageActiveAndExpanded(true);
            });
        });
        dashMetricsBlock.addView(dashMetricsRow);
        dashMetricsBlock.setVisibility(
                ("dashboard".equals(initCardStyle) || "mirror".equals(initCardStyle))
                        ? View.VISIBLE : View.GONE);
        typoCard.addView(dashMetricsBlock);

        // 双栏大字卡本身为原生左右对称置中排版，仅在紧凑单行与详情仪表盘下显示水平居中微调项
        centerConfigBlock = new LinearLayout(this);
        centerConfigBlock.setOrientation(LinearLayout.VERTICAL);
        centerConfigBlock.addView(ui.dividerView(this));

        boolean centerEnabled = Ui.isCenterCardText(this);
        LinearLayout centerRow = new LinearLayout(this);
        centerRow.setOrientation(LinearLayout.HORIZONTAL);
        centerRow.setGravity(Gravity.CENTER_VERTICAL);
        centerRow.setPadding(dp(2), dp(13.5f), dp(2), dp(13.5f));

        TextView centerTitle = ui.text(this, "整卡宽度文字居中", 15.2f, ui.text, false);
        centerRow.addView(centerTitle, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        centerLiquidSwitch = new Ui.LiquidSwitchView(this, ui.dark, ui.dark ? ui.accent : ui.accentFill, centerEnabled);
        centerLiquidSwitch.setOnChangeListener(checked -> {
            Ui.performTickHaptic(centerLiquidSwitch);
            Ui.setCenterCardText(this, checked);
            if (posSliderSection != null) {
                posSliderSection.setVisibility(checked ? View.VISIBLE : View.GONE);
            }
            ensureStageActiveAndExpanded(true);
        });
        centerRow.setOnClickListener(v -> centerLiquidSwitch.toggle());
        centerRow.addView(centerLiquidSwitch);
        centerConfigBlock.addView(centerRow);

        centerConfigBlock.addView(buildCardTextPositionSlider(centerEnabled));
        centerConfigBlock.setVisibility("mirror".equals(initCardStyle) ? View.GONE : View.VISIBLE);
        typoCard.addView(centerConfigBlock);
        root.addView(typoCard);

        applyStageVisibilityImmediate();
        refreshLivePreviewStage();

        // 4. 界面与外观（单卡三行合一：原地无缝切换，绝不跳回顶部）
        root.addView(ui.sectionTitle(this, "界面与外观"));
        LinearLayout appearanceGroup = ui.groupCard(this);

        int curModeIdx = Ui.indexOfKey(Ui.MODE_KEYS, Ui.getMode(this));
        final TextView modeValTv = createValueLabel(Ui.MODE_NAMES[curModeIdx]);
        final LinearLayout modeRow = buildDropdownRow("深浅模式", modeValTv);
        modeRow.setOnClickListener(v -> {
            int idxNow = Ui.indexOfKey(Ui.MODE_KEYS, Ui.getMode(this));
            ui.showDropdownPopup(this, modeRow, Ui.MODE_NAMES, idxNow, idx -> {
                String targetMode = Ui.MODE_KEYS[idx];
                if (!targetMode.equals(Ui.getMode(this))) {
                    Ui.setMode(this, targetMode);
                    applyAppearanceInPlace();
                }
            });
        });
        appearanceGroup.addView(modeRow);
        appearanceGroup.addView(ui.dividerView(this));

        int curStyleIdx = Ui.indexOfKey(Ui.STYLE_KEYS, Ui.getStyle(this));
        final TextView uiStyleValTv = createValueLabel(Ui.STYLE_NAMES[curStyleIdx]);
        final LinearLayout uiStyleRow = buildDropdownRow("圆角风格", uiStyleValTv);
        uiStyleRow.setOnClickListener(v -> {
            int idxNow = Ui.indexOfKey(Ui.STYLE_KEYS, Ui.getStyle(this));
            ui.showDropdownPopup(this, uiStyleRow, Ui.STYLE_NAMES, idxNow, idx -> {
                String targetStyle = Ui.STYLE_KEYS[idx];
                if (!targetStyle.equals(Ui.getStyle(this))) {
                    Ui.setStyle(this, targetStyle);
                    applyAppearanceInPlace();
                }
            });
        });
        appearanceGroup.addView(uiStyleRow);
        appearanceGroup.addView(ui.dividerView(this));

        LinearLayout colorRow = new LinearLayout(this);
        colorRow.setOrientation(LinearLayout.HORIZONTAL);
        colorRow.setGravity(Gravity.CENTER_VERTICAL);
        colorRow.setPadding(dp(2), dp(13), dp(2), dp(13));
        colorRow.addView(ui.text(this, "主题色彩", 15.2f, ui.text, false), new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout dotsRow = new LinearLayout(this);
        dotsRow.setOrientation(LinearLayout.HORIZONTAL);
        dotsRow.setGravity(Gravity.CENTER_VERTICAL);
        for (int i = 0; i < Ui.ACCENT_KEYS.length; i++) {
            final String key = Ui.ACCENT_KEYS[i];
            boolean sel = key.equals(ui.accentKey);
            int dotColor = Ui.previewAccentColor(key, ui.dark);
            View dot = new View(this);
            int dotSize = dp(sel ? 25 : 21);
            dot.setBackground(ui.roundRing(
                    dotColor,
                    dotSize / 2f,
                    sel ? dp(2.2f) : Math.max(1, dp(0.7f)),
                    sel ? (ui.dark ? 0xFFFFFFFF : 0xFF131624) : 0x44FFFFFF));
            dot.setContentDescription(Ui.ACCENT_NAMES[i]);
            dot.setOnClickListener(v -> {
                Ui.performClickHaptic(v);
                if (!key.equals(ui.accentKey)) {
                    Ui.setAccent(this, key);
                    applyAppearanceInPlace();
                }
            });
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dotSize, dotSize);
            if (i > 0) dlp.leftMargin = dp(10);
            dotsRow.addView(dot, dlp);
        }
        colorRow.addView(dotsRow);
        appearanceGroup.addView(colorRow);
        root.addView(appearanceGroup);

        // 5. 其他：可展开磨砂胶囊「使用帮助」+ 双重折叠磨砂胶囊「更新日志」+ 作者
        root.addView(ui.sectionTitle(this, "其他"));
        LinearLayout otherCard = ui.groupCard(this);

        LinearLayout helpBody = new LinearLayout(this);
        helpBody.setOrientation(LinearLayout.VERTICAL);
        helpBody.setPadding(dp(1), dp(2), dp(1), dp(12));
        String[] helpItems = {
                "1. LSPosed 勾选「系统界面」与「FlClash」作用域",
                "2. 更新后点首页「快捷重启」一键重载双进程",
                "3. 置顶预览台支持点按展开/收起并同步当前真实节点与网速",
                "4. 息屏自动零唤醒休眠；全包零联网权限，100% 纯本地离线运行"
        };
        for (int i = 0; i < helpItems.length; i++) {
            TextView pill = ui.text(this, helpItems[i], 11.8f, ui.text, true);
            pill.setPadding(dp(11), dp(7.5f), dp(11), dp(7.5f));
            pill.setBackground(ui.podBg(this, 11f));
            helpBody.addView(pill, Ui.lp(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    i == 0 ? 0 : dp(6),
                    0));
        }
        addFoldRow(otherCard, "使用帮助", "点击展开", false, helpBody, true,
                helpDrawerOpen, open -> helpDrawerOpen = open);
        otherCard.addView(ui.dividerView(this));

        LinearLayout changelogBody = buildExpandableChangelogPods();
        addFoldRow(otherCard, "更新日志", "v13 – v" + IslandModule.VERSION_NAME, true, changelogBody, false,
                changelogDrawerOpen, open -> changelogDrawerOpen = open);
        otherCard.addView(ui.dividerView(this));

        LinearLayout authorRow = new LinearLayout(this);
        authorRow.setOrientation(LinearLayout.HORIZONTAL);
        authorRow.setGravity(Gravity.CENTER_VERTICAL);
        authorRow.setPadding(dp(2), dp(13.5f), dp(2), dp(13.5f));
        authorRow.addView(ui.text(this, "作者", 15.2f, ui.text, false), new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        authorRow.addView(ui.text(this, "歪包喵", 14.5f, ui.sub, false));
        otherCard.addView(authorRow);

        root.addView(otherCard);

        return ui.wrapWithAmbientStage(this, scroll);
    }

    private interface FoldObserver {
        void onChanged(boolean open);
    }

    // ─────────────────────── 方案 C：11 款全系徽章磁吸焦点转盘（居中放大 + 滑到即选 + 高清鉴赏） ───────────────────────

    private View buildIconDockCard() {
        LinearLayout card = ui.card(this);
        int padH = dp(12);
        card.setPadding(padH, dp(12), padH, dp(11.5f));
        card.setClipChildren(false);
        card.setClipToPadding(false);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(2), 0, dp(2), 0);

        head.addView(ui.text(this, "磁吸焦点转盘 (" + Ui.DASH_ICON_KEYS.length + ")", 13.8f, ui.text, true),
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT));

        String curIcon = Ui.getDashboardIcon(this);
        int initIdx = iconIndexOf(curIcon);
        carouselFocusedIdx = initIdx;

        dockActiveDescTv = ui.text(this,
                Ui.DASH_ICON_NAMES[initIdx] + " · " + Ui.DASH_ICON_DESCS[initIdx],
                11.4f, ui.accent, true);
        dockActiveDescTv.setSingleLine(true);
        dockActiveDescTv.setEllipsize(TextUtils.TruncateAt.END);
        dockActiveDescTv.setGravity(Gravity.END);
        dockActiveDescTv.setPadding(dp(8), 0, 0, 0);
        head.addView(dockActiveDescTv, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(head, Ui.lp(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 0, dp(4)));

        final int count = Ui.DASH_ICON_KEYS.length;
        final int itemW = dp(86);
        final int itemGap = dp(12);

        final LinearLayout[] dockItems = new LinearLayout[count];
        final TextView[] dockNames = new TextView[count];
        final TextView[] dockSeries = new TextView[count];

        LinearLayout trackRow = new LinearLayout(this);
        trackRow.setOrientation(LinearLayout.HORIZONTAL);
        trackRow.setGravity(Gravity.CENTER_VERTICAL);
        trackRow.setClipChildren(false);
        trackRow.setClipToPadding(false);

        for (int i = 0; i < count; i++) {
            final int idx = i;
            boolean sel = (i == initIdx);

            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setPadding(dp(5), dp(10.5f), dp(5), dp(8.5f));
            applyCarouselItemStyle(item, sel);

            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            iv.setImageBitmap(previewIconBitmaps[i]);
            int iconPx = dp(52);
            item.addView(iv, new LinearLayout.LayoutParams(iconPx, iconPx));

            TextView nm = ui.text(this, Ui.DASH_ICON_NAMES[i], 11.4f, sel ? ui.accent : ui.text, true);
            nm.setSingleLine(true);
            nm.setEllipsize(TextUtils.TruncateAt.END);
            nm.setGravity(Gravity.CENTER);
            nm.setPadding(0, dp(5), 0, 0);
            item.addView(nm);

            TextView chip = ui.text(this, Ui.DASH_ICON_SERIES[i], 9.2f, sel ? ui.accent : ui.sub, true);
            chip.setSingleLine(true);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(6.5f), dp(1.5f), dp(6.5f), dp(1.5f));
            applySeriesChipStyle(chip, sel);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            clp.topMargin = dp(3.5f);
            item.addView(chip, clp);

            dockItems[i] = item;
            dockNames[i] = nm;
            dockSeries[i] = chip;

            item.setOnClickListener(v -> {
                Ui.performClickHaptic(v);
                if (badgeCarouselView != null) {
                    badgeCarouselView.snapToIndex(idx, true, true);
                }
            });

            item.setOnLongClickListener(v -> {
                try {
                    v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                } catch (Throwable ignored) {
                    Ui.performClickHaptic(v);
                }
                showBadgeInspectModal(idx, () -> {
                    if (badgeCarouselView != null) {
                        badgeCarouselView.snapToIndex(idx, true, true);
                    }
                });
                return true;
            });

            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                    itemW, LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i < count - 1) {
                ilp.rightMargin = itemGap;
            }
            trackRow.addView(item, ilp);
        }

        final CarouselRailIndicator railIndicator = new CarouselRailIndicator(
                this,
                ui.dark ? 0x24FFFFFF : 0x16131624,
                ui.dark ? ui.accent : ui.accentFill);

        badgeCarouselView = new MagneticBadgeScrollView(
                this,
                trackRow,
                dockItems,
                itemW,
                itemGap,
                initIdx,
                new CarouselListener() {
                    @Override
                    public void onFocusChanged(int idx, boolean settled, boolean userInitiated) {
                        onCarouselFocusUpdated(idx, settled, userInitiated, dockItems, dockNames, dockSeries);
                    }

                    @Override
                    public void onScrollFraction(float fraction) {
                        railIndicator.setFraction(fraction);
                    }
                });

        card.addView(badgeCarouselView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        // 底部动态胶囊滑动指示条 + 居中提示 + 右侧「放大鉴赏」胶囊按钮
        LinearLayout bottomRow = new LinearLayout(this);
        bottomRow.setOrientation(LinearLayout.HORIZONTAL);
        bottomRow.setGravity(Gravity.CENTER_VERTICAL);
        bottomRow.setPadding(dp(2), dp(5), dp(2), 0);

        bottomRow.addView(railIndicator, new LinearLayout.LayoutParams(dp(50), dp(4.5f)));

        TextView dockTip = ui.text(this, "左右滑动居中即选 · 长按看大图", 10.4f, ui.sub, false);
        dockTip.setSingleLine(true);
        dockTip.setEllipsize(TextUtils.TruncateAt.END);
        dockTip.setGravity(Gravity.CENTER);
        dockTip.setPadding(dp(6), 0, dp(6), 0);
        bottomRow.addView(dockTip, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView zoomBtn = ui.text(this, "放大鉴赏", 10.5f, ui.accent, true);
        zoomBtn.setSingleLine(true);
        zoomBtn.setPadding(dp(8.5f), dp(3f), dp(8.5f), dp(3f));
        zoomBtn.setBackground(ui.roundRing(ui.accentSoft, dp(99), Math.max(1, dp(0.8f)), ui.accentBorder));
        zoomBtn.setOnClickListener(v -> {
            Ui.performClickHaptic(v);
            int cur = (carouselFocusedIdx >= 0 && carouselFocusedIdx < count)
                    ? carouselFocusedIdx
                    : iconIndexOf(Ui.getDashboardIcon(this));
            showBadgeInspectModal(cur, () -> {
                if (badgeCarouselView != null) {
                    badgeCarouselView.snapToIndex(cur, true, true);
                }
            });
        });
        bottomRow.addView(zoomBtn);

        card.addView(bottomRow);
        return card;
    }

    private interface CarouselListener {
        void onFocusChanged(int idx, boolean settled, boolean userInitiated);
        void onScrollFraction(float fraction);
    }

    private void updateSingleCarouselCard(int k, boolean on,
                                          LinearLayout[] dockItems, TextView[] dockNames, TextView[] dockSeries) {
        if (k < 0 || k >= dockItems.length) return;
        applyCarouselItemStyle(dockItems[k], on);
        dockNames[k].setTextColor(on ? ui.accent : ui.text);
        dockSeries[k].setTextColor(on ? ui.accent : ui.sub);
        applySeriesChipStyle(dockSeries[k], on);
    }

    private void onCarouselFocusUpdated(int idx, boolean settled, boolean userInitiated,
                                        LinearLayout[] dockItems, TextView[] dockNames, TextView[] dockSeries) {
        if (idx < 0 || idx >= Ui.DASH_ICON_KEYS.length) return;
        final int prevIdx = carouselFocusedIdx;
        boolean idxChanged = (idx != prevIdx);
        carouselFocusedIdx = idx;

        if (idxChanged) {
            if (userInitiated && badgeCarouselView != null) {
                Ui.performTickHaptic(badgeCarouselView);
            }
            // 双卡差量刷新：仅更新旧焦点与新焦点 2 张卡片，消除全量 11 卡遍历重建 Drawable 的开销
            if (prevIdx >= 0 && prevIdx < dockItems.length && prevIdx != idx) {
                updateSingleCarouselCard(prevIdx, false, dockItems, dockNames, dockSeries);
            }
            updateSingleCarouselCard(idx, true, dockItems, dockNames, dockSeries);
            if (dockActiveDescTv != null) {
                dockActiveDescTv.setText(Ui.DASH_ICON_NAMES[idx] + " · " + Ui.DASH_ICON_DESCS[idx]);
            }
            if (stagePhase != PHASE_ACTIVE) {
                liveHandler.removeCallbacks(outroFinishTask);
                stagePhase = PHASE_ACTIVE;
                applyStageVisibilityImmediate();
            }
            refreshLivePreviewStage();
        }

        long now = SystemClock.elapsedRealtime();
        String chosenKey = Ui.DASH_ICON_KEYS[idx];
        if (settled || (idxChanged && (now - lastCarouselBroadcastElapsed >= 115L))) {
            if (!chosenKey.equals(Ui.getDashboardIcon(this)) || settled) {
                Ui.setDashboardIcon(this, chosenKey);
                lastCarouselBroadcastElapsed = now;
            }
        }
    }

    private void showBadgeInspectModal(int idx, Runnable onApply) {
        if (!isAlive() || idx < 0 || idx >= Ui.DASH_ICON_KEYS.length) return;
        dismissActiveDialog();
        int activeIdx = (carouselFocusedIdx >= 0 && carouselFocusedIdx < Ui.DASH_ICON_KEYS.length)
                ? carouselFocusedIdx
                : iconIndexOf(Ui.getDashboardIcon(this));
        boolean isSelected = (idx == activeIdx);
        activeDialog = ui.showBadgeInspectDialog(
                this,
                previewIconBitmaps[idx],
                Ui.DASH_ICON_CRAFTS[idx],
                Ui.DASH_ICON_NAMES[idx],
                Ui.DASH_ICON_LORES[idx],
                isSelected,
                onApply);
    }

    private void applyCarouselItemStyle(LinearLayout item, boolean selected) {
        float r = dp(ui.coui ? 15 : 20);
        if (selected) {
            item.setBackground(ui.roundRing(ui.accentSoft, r, dp(1.6f), ui.accent));
        } else {
            item.setBackground(ui.podBg(this, ui.coui ? 15 : 20));
        }
    }

    private void applySeriesChipStyle(TextView chip, boolean selected) {
        int bg = selected ? ui.accentSoft : (ui.dark ? 0x16FFFFFF : 0x12161B2E);
        int stroke = selected ? ui.accentBorder : 0;
        chip.setBackground(ui.roundRing(bg, dp(99), stroke != 0 ? Math.max(1, dp(0.6f)) : 0, stroke));
    }

    /** 底部胶囊滑动进度指示条（随转盘滑动平滑映射当前位置）。 */
    private static final class CarouselRailIndicator extends View {
        private final Paint railPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint thumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private float fraction = 0f;

        CarouselRailIndicator(Context c, int railColor, int thumbColor) {
            super(c);
            railPaint.setStyle(Paint.Style.FILL);
            railPaint.setColor(railColor);
            thumbPaint.setStyle(Paint.Style.FILL);
            thumbPaint.setColor(thumbColor);
        }

        void setFraction(float f) {
            float cl = f < 0f ? 0f : (f > 1f ? 1f : f);
            if (Math.abs(cl - this.fraction) > 0.002f) {
                this.fraction = cl;
                invalidate();
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;
            float r = h * 0.5f;
            rect.set(0f, 0f, w, h);
            canvas.drawRoundRect(rect, r, r, railPaint);

            float thumbW = Math.max(h * 2.2f, w * 0.34f);
            float left = (w - thumbW) * fraction;
            rect.set(left, 0f, left + thumbW, h);
            canvas.drawRoundRect(rect, r, r, thumbPaint);
        }
    }

    /**
     * 方案 C 磁吸焦点转盘滚动容器：
     * - 动态对称内边距确保第 1 枚至第 11 枚徽章均可精确停靠在容器几何中心（targetScrollX = idx * stepPx）；
     * - 120fps 实时平滑插值中心放大（1.10x）与两侧柔化缩放（0.89x）及阴影高度；
     * - 接管惯性 fling 与抬手归中，零回弹抖动，滑过中心线即触发细腻刻度微震并同步置顶预览台。
     */
    private static final class MagneticBadgeScrollView extends HorizontalScrollView {
        private final LinearLayout trackRow;
        private final LinearLayout[] items;
        private final int itemW;
        private final int stepPx;
        private final int touchSlop;
        private final CarouselListener listener;

        private int currentIdx;
        private boolean initialPositioned = false;
        private boolean userDragging = false;
        private boolean flungOnUp = false;
        private float downX, downY;
        private ValueAnimator snapAnimator;

        MagneticBadgeScrollView(Context c, LinearLayout trackRow, LinearLayout[] items,
                                int itemW, int itemGap, int initialIdx, CarouselListener listener) {
            super(c);
            this.trackRow = trackRow;
            this.items = items;
            this.itemW = itemW;
            this.stepPx = Math.max(1, itemW + itemGap);
            this.currentIdx = clampIndex(initialIdx);
            this.listener = listener;
            this.touchSlop = ViewConfiguration.get(c).getScaledTouchSlop();

            setHorizontalScrollBarEnabled(false);
            setOverScrollMode(OVER_SCROLL_NEVER);
            setHorizontalFadingEdgeEnabled(true);
            setFadingEdgeLength(Ui.dp(c, 22));
            setClipChildren(false);
            setClipToPadding(false);
            addView(trackRow, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT));
        }

        private int clampIndex(int idx) {
            if (idx < 0) return 0;
            if (idx >= items.length) return items.length - 1;
            return idx;
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int w = MeasureSpec.getSize(widthMeasureSpec);
            if (w > 0) {
                int sidePad = Math.max(Ui.dp(getContext(), 10), (w - itemW) / 2);
                int topPad = Ui.dp(getContext(), 10);
                int botPad = Ui.dp(getContext(), 11);
                if (trackRow.getPaddingLeft() != sidePad || trackRow.getPaddingRight() != sidePad) {
                    trackRow.setPadding(sidePad, topPad, sidePad, botPad);
                }
            }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        }

        @Override
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            super.onLayout(changed, l, t, r, b);
            if (!initialPositioned && (r - l) > 0) {
                initialPositioned = true;
                int targetX = currentIdx * stepPx;
                scrollTo(targetX, 0);
                applyTransformsAndNotify(targetX, false, false);
            } else if (changed) {
                applyTransformsAndNotify(getScrollX(), false, false);
            }
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent ev) {
            int action = ev.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                cancelSnapAnimator();
                downX = ev.getX();
                downY = ev.getY();
                flungOnUp = false;
            } else if (action == MotionEvent.ACTION_MOVE) {
                float dx = Math.abs(ev.getX() - downX);
                float dy = Math.abs(ev.getY() - downY);
                if (dx > touchSlop && dx > dy * 0.75f) {
                    userDragging = true;
                    ViewParent p = getParent();
                    if (p != null) {
                        p.requestDisallowInterceptTouchEvent(true);
                    }
                }
            }
            return super.onInterceptTouchEvent(ev);
        }

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            int action = ev.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                cancelSnapAnimator();
                downX = ev.getX();
                downY = ev.getY();
                flungOnUp = false;
            } else if (action == MotionEvent.ACTION_MOVE) {
                float dx = Math.abs(ev.getX() - downX);
                float dy = Math.abs(ev.getY() - downY);
                if (dx > touchSlop && dx >= dy * 0.7f) {
                    userDragging = true;
                    ViewParent p = getParent();
                    if (p != null) {
                        p.requestDisallowInterceptTouchEvent(true);
                    }
                }
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                flungOnUp = false;
                boolean res = super.onTouchEvent(ev);
                boolean wasUser = userDragging;
                userDragging = false;
                if (!flungOnUp) {
                    int nearest = clampIndex(Math.round(getScrollX() / (float) stepPx));
                    snapToIndex(nearest, true, wasUser);
                }
                return res;
            }
            return super.onTouchEvent(ev);
        }

        @Override
        public void fling(int velocityX) {
            flungOnUp = true;
            float curStep = getScrollX() / (float) stepPx;
            float deltaSteps = (velocityX * 0.155f) / (float) stepPx;
            if (deltaSteps > 4.5f) deltaSteps = 4.5f;
            if (deltaSteps < -4.5f) deltaSteps = -4.5f;
            int target = clampIndex(Math.round(curStep + deltaSteps));
            snapToIndex(target, true, true);
        }

        void snapToIndex(final int targetIdx, boolean animate, final boolean userInitiated) {
            final int cleanIdx = clampIndex(targetIdx);
            cancelSnapAnimator();
            final int startX = getScrollX();
            final int targetX = cleanIdx * stepPx;
            if (!animate || Math.abs(targetX - startX) <= 1) {
                scrollTo(targetX, 0);
                currentIdx = cleanIdx;
                applyTransformsAndNotify(targetX, true, userInitiated);
                return;
            }
            long dur = Math.min(340L, Math.max(195L, 180L + Math.abs(targetX - startX) / 4L));
            snapAnimator = ValueAnimator.ofInt(startX, targetX);
            snapAnimator.setDuration(dur);
            snapAnimator.setInterpolator(new DecelerateInterpolator(1.85f));
            snapAnimator.addUpdateListener(a -> {
                int x = (Integer) a.getAnimatedValue();
                scrollTo(x, 0);
            });
            snapAnimator.addListener(new AnimatorListenerAdapter() {
                private boolean cancelled = false;

                @Override
                public void onAnimationCancel(Animator animation) {
                    cancelled = true;
                }

                @Override
                public void onAnimationEnd(Animator animation) {
                    if (!cancelled) {
                        currentIdx = cleanIdx;
                        applyTransformsAndNotify(targetX, true, userInitiated);
                    }
                }
            });
            snapAnimator.start();
        }

        @Override
        protected float getLeftFadingEdgeStrength() {
            int sx = getScrollX();
            if (sx <= 0) return 0f;
            int fade = Math.max(1, getHorizontalFadingEdgeLength());
            return sx >= fade ? 1f : (sx / (float) fade);
        }

        @Override
        protected float getRightFadingEdgeStrength() {
            int maxScroll = Math.max(0, (items.length - 1) * stepPx);
            int rem = maxScroll - getScrollX();
            if (rem <= 0) return 0f;
            int fade = Math.max(1, getHorizontalFadingEdgeLength());
            return rem >= fade ? 1f : (rem / (float) fade);
        }

        @Override
        protected void onDetachedFromWindow() {
            cancelSnapAnimator();
            super.onDetachedFromWindow();
        }

        private void cancelSnapAnimator() {
            if (snapAnimator != null) {
                snapAnimator.cancel();
                snapAnimator = null;
            }
        }

        @Override
        protected void onScrollChanged(int l, int t, int oldl, int oldt) {
            super.onScrollChanged(l, t, oldl, oldt);
            boolean userAct = userDragging || (snapAnimator != null && snapAnimator.isRunning());
            applyTransformsAndNotify(l, false, userAct);
        }

        private void applyTransformsAndNotify(int scrollX, boolean settled, boolean userInitiated) {
            int n = items.length;
            if (n == 0) return;

            for (int i = 0; i < n; i++) {
                View card = items[i];
                if (card == null) continue;
                float dist = Math.abs((scrollX - (i * stepPx)) / (float) stepPx);
                float rawFocus = 1f - Math.min(1f, dist * 0.86f);
                float focus = rawFocus * rawFocus * (3f - 2f * rawFocus);
                float scale = 0.89f + 0.21f * focus;
                float alpha = 0.70f + 0.30f * focus;
                card.setScaleX(scale);
                card.setScaleY(scale);
                card.setAlpha(alpha);
                if (Build.VERSION.SDK_INT >= 21) {
                    card.setElevation(Ui.dp(getContext(), 0.8f + 4.8f * focus));
                }
            }

            int nearest = clampIndex(Math.round(scrollX / (float) stepPx));
            currentIdx = nearest;
            if (listener != null) {
                listener.onFocusChanged(nearest, settled, userInitiated);
                int maxScroll = Math.max(1, (n - 1) * stepPx);
                float frac = Math.min(1f, Math.max(0f, scrollX / (float) maxScroll));
                listener.onScrollFraction(frac);
            }
        }
    }

    // ─────────────────────── 双重折叠磨砂胶囊「更新日志」与折叠行 ───────────────────────

    private void addFoldRow(LinearLayout parent, String title, final String rightBadgeText,
                            boolean pillStyleBadge, final View bodyView, final boolean swapTextOnOpen,
                            boolean initialOpen, final FoldObserver observer) {
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(2), dp(13.5f), dp(2), dp(13.5f));

        header.addView(ui.text(this, title, 15.2f, ui.text, false),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        String shownBadge = (swapTextOnOpen && initialOpen) ? "点击收起" : rightBadgeText;
        final TextView badgeTv;
        if (pillStyleBadge) {
            badgeTv = ui.text(this, shownBadge, 10.8f, ui.accent, true);
            badgeTv.setPadding(dp(7.5f), dp(1.5f), dp(7.5f), dp(1.5f));
            badgeTv.setBackground(ui.roundRing(ui.accentSoft, dp(99), Math.max(1, dp(0.8f)), ui.accentBorder));
        } else {
            badgeTv = ui.text(this, shownBadge, 13f, ui.sub, false);
        }
        header.addView(badgeTv);

        final ImageView chev = new ImageView(this);
        int chevPx = dp(15);
        chev.setImageDrawable(Icons.chevronDown(this, ui.sub, chevPx));
        chev.setRotation(initialOpen ? 180f : 0f);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(chevPx, chevPx);
        clp.leftMargin = dp(5);
        header.addView(chev, clp);

        bodyView.setVisibility(initialOpen ? View.VISIBLE : View.GONE);
        header.setOnClickListener(v -> {
            Ui.performTickHaptic(v);
            boolean open = bodyView.getVisibility() != View.VISIBLE;
            bodyView.setVisibility(open ? View.VISIBLE : View.GONE);
            if (observer != null) observer.onChanged(open);
            chev.animate()
                    .rotation(open ? 180f : 0f)
                    .setDuration(180L)
                    .setInterpolator(new DecelerateInterpolator())
                    .start();
            if (swapTextOnOpen) {
                badgeTv.setText(open ? "点击收起" : rightBadgeText);
            }
        });

        parent.addView(header);
        parent.addView(bodyView);
    }

    private LinearLayout buildExpandableChangelogPods() {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(1), dp(2), dp(1), dp(12));

        for (int i = 0; i < RECENT_LOGS.length; i++) {
            String[] entry = RECENT_LOGS[i];
            View pod = buildSingleLogPod(entry[0], entry[1], entry[2]);
            wrap.addView(pod, Ui.lp(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    i == 0 ? 0 : dp(7),
                    0));
        }

        final LinearLayout olderBox = new LinearLayout(this);
        olderBox.setOrientation(LinearLayout.VERTICAL);
        olderBox.setVisibility(olderLogsExpanded ? View.VISIBLE : View.GONE);
        for (String[] entry : OLDER_LOGS) {
            View pod = buildSingleLogPod(entry[0], entry[1], entry[2]);
            olderBox.addView(pod, Ui.lp(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    dp(7),
                    0));
        }
        wrap.addView(olderBox);

        final TextView toggleOlderBtn = ui.text(
                this,
                olderLogsExpanded ? "收起早期历史版本" : "展开更早历史版本（v13 – v38）",
                11.8f, ui.accent, true);
        toggleOlderBtn.setGravity(Gravity.CENTER);
        toggleOlderBtn.setPadding(dp(10), dp(8), dp(10), dp(8));
        toggleOlderBtn.setBackground(ui.podBg(this, 11f));
        toggleOlderBtn.setOnClickListener(v -> {
            Ui.performTickHaptic(v);
            boolean open = olderBox.getVisibility() != View.VISIBLE;
            olderLogsExpanded = open;
            olderBox.setVisibility(open ? View.VISIBLE : View.GONE);
            toggleOlderBtn.setText(open ? "收起早期历史版本" : "展开更早历史版本（v13 – v38）");
        });
        wrap.addView(toggleOlderBtn, Ui.lp(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                dp(8),
                0));

        return wrap;
    }

    private View buildSingleLogPod(final String ver, String shortTitle, String detail) {
        boolean isOpen = openLogVers.contains(ver);

        LinearLayout pod = new LinearLayout(this);
        pod.setOrientation(LinearLayout.VERTICAL);
        pod.setPadding(dp(10.5f), dp(8.5f), dp(10.5f), dp(8.5f));
        pod.setBackground(ui.podBg(this, 11.5f));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);

        TextView verTag = ui.text(this, ver, 10.6f, ui.accent, true);
        verTag.setSingleLine(true);
        if (Build.VERSION.SDK_INT >= 21) {
            verTag.setFontFeatureSettings("tnum");
        }
        verTag.setPadding(dp(7), dp(1.5f), dp(7), dp(1.5f));
        verTag.setBackground(ui.roundRing(ui.accentSoft, dp(99), Math.max(1, dp(0.8f)), ui.accentBorder));
        head.addView(verTag);

        TextView titleTv = ui.text(this, shortTitle, 12.2f, ui.text, true);
        titleTv.setSingleLine(true);
        titleTv.setEllipsize(TextUtils.TruncateAt.END);
        titleTv.setPadding(dp(7.5f), 0, dp(6), 0);
        head.addView(titleTv, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        final ImageView chev = new ImageView(this);
        int chevPx = dp(13);
        chev.setImageDrawable(Icons.chevronDown(this, ui.sub, chevPx));
        chev.setRotation(isOpen ? 180f : 0f);
        head.addView(chev, new LinearLayout.LayoutParams(chevPx, chevPx));

        pod.addView(head);

        final LinearLayout descWrap = new LinearLayout(this);
        descWrap.setOrientation(LinearLayout.VERTICAL);
        descWrap.setVisibility(isOpen ? View.VISIBLE : View.GONE);

        View line = ui.dividerView(this);
        descWrap.addView(line, Ui.lp(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(0.6f)), dp(6), dp(5.5f)));

        TextView descTv = ui.text(this, detail, 11.6f, ui.sub, false);
        descTv.setLineSpacing(0, 1.32f);
        descWrap.addView(descTv);

        pod.addView(descWrap);

        pod.setOnClickListener(v -> {
            Ui.performTickHaptic(v);
            boolean open = descWrap.getVisibility() != View.VISIBLE;
            if (open) {
                openLogVers.add(ver);
            } else {
                openLogVers.remove(ver);
            }
            descWrap.setVisibility(open ? View.VISIBLE : View.GONE);
            chev.animate()
                    .rotation(open ? 180f : 0f)
                    .setDuration(165L)
                    .setInterpolator(new DecelerateInterpolator())
                    .start();
        });
        return pod;
    }

    private TextView createValueLabel(String initialText) {
        TextView tv = ui.text(this, initialText, 13.8f, ui.sub, false);
        tv.setSingleLine(true);
        return tv;
    }

    private LinearLayout buildDropdownRow(String rowTitle, TextView valueTv) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(2), dp(13.5f), dp(2), dp(13.5f));

        TextView titleTv = ui.text(this, rowTitle, 15.2f, ui.text, false);
        row.addView(titleTv, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        row.addView(valueTv);

        ImageView chev = new ImageView(this);
        int chevPx = dp(16);
        chev.setImageDrawable(Icons.unfoldMore(this, ui.sub, chevPx));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(chevPx, chevPx);
        clp.leftMargin = dp(5);
        row.addView(chev, clp);
        return row;
    }

    // ─────────────────────── 50.00% 中线磁吸微震与 ‹ / › 长按连续步进厚胶囊滑块 ───────────────────────

    private View buildCardTextPositionSlider(boolean centerEnabled) {
        posSliderSection = new LinearLayout(this);
        posSliderSection.setOrientation(LinearLayout.VERTICAL);
        posSliderSection.setPadding(dp(2), dp(2), dp(2), dp(13));
        posSliderSection.setVisibility(centerEnabled ? View.VISIBLE : View.GONE);

        int initBp = Ui.getCardTextPosBp(this);

        LinearLayout headRow = new LinearLayout(this);
        headRow.setOrientation(LinearLayout.HORIZONTAL);
        headRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView posLabelTv = ui.text(this, "水平中心位置", 13.2f, ui.sub, false);
        posLabelTv.setSingleLine(true);
        headRow.addView(posLabelTv);

        // 重置胶囊移至左侧标题旁，点击弹出极光液态玻璃二次确认弹窗，杜绝误触
        posResetTv = ui.text(this, "重置", 11.2f, ui.accent, true);
        posResetTv.setSingleLine(true);
        posResetTv.setPadding(dp(8.5f), dp(2.5f), dp(8.5f), dp(2.5f));
        posResetTv.setBackground(ui.roundRing(ui.accentSoft, dp(99), Math.max(1, dp(0.8f)), ui.accentBorder));
        posResetTv.setOnClickListener(v -> {
            Ui.performClickHaptic(v);
            showResetPositionConfirmDialog();
        });
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rlp.leftMargin = dp(8);
        headRow.addView(posResetTv, rlp);

        headRow.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));

        int stepW = dp(31);
        int stepH = dp(26);

        TextView stepLeft = ui.text(this, "‹", 17.5f, ui.text, true);
        stepLeft.setGravity(Gravity.CENTER);
        stepLeft.setBackground(ui.podBg(this, 8.5f));
        attachAutoRepeatStep(stepLeft, -STEP_BP);
        headRow.addView(stepLeft, new LinearLayout.LayoutParams(stepW, stepH));

        posValueTv = ui.text(this, Ui.formatCardTextPos(initBp), 13.6f, ui.accent, true);
        posValueTv.setSingleLine(true);
        if (Build.VERSION.SDK_INT >= 21) {
            posValueTv.setFontFeatureSettings("tnum");
        }
        posValueTv.setMinWidth(dp(60));
        posValueTv.setGravity(Gravity.CENTER);
        headRow.addView(posValueTv);

        TextView stepRight = ui.text(this, "›", 17.5f, ui.text, true);
        stepRight.setGravity(Gravity.CENTER);
        stepRight.setBackground(ui.podBg(this, 8.5f));
        attachAutoRepeatStep(stepRight, STEP_BP);
        headRow.addView(stepRight, new LinearLayout.LayoutParams(stepW, stepH));

        posSliderSection.addView(headRow);

        posCapsuleSlider = new CapsuleSliderView(
                this,
                ui.dark ? 0x24FFFFFF : 0x16131624,
                ui.dark ? ui.accent : ui.accentFill,
                ui.dark ? 0x50FFFFFF : 0x34131624,
                initBp,
                (bp, finished) -> {
                    ensureCenterSwitchEnabled();
                    if (!stageExpanded || stagePhase != PHASE_ACTIVE) {
                        ensureStageActiveAndExpanded(true);
                    }
                    updatePositionReadoutUi(bp);
                    long now = SystemClock.elapsedRealtime();
                    boolean shouldBroadcast = finished || (now - lastDragBroadcastElapsed >= DRAG_BROADCAST_INTERVAL_MS);
                    Ui.setCardTextPosBp(SettingsActivity.this, bp, shouldBroadcast);
                    if (shouldBroadcast) {
                        lastDragBroadcastElapsed = now;
                    }
                    updateStageExpTextPositions();
                });
        posSliderSection.addView(posCapsuleSlider, Ui.lp(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(34), dp(6), 0));

        updatePositionReadoutUi(initBp);
        return posSliderSection;
    }

    private void attachAutoRepeatStep(final View btn, final int deltaBp) {
        final Runnable repeatTask = new Runnable() {
            @Override
            public void run() {
                if (!btn.isPressed() || isFinishing()) return;
                Ui.performTickHaptic(btn);
                long now = SystemClock.elapsedRealtime();
                boolean shouldBroadcast = (now - lastDragBroadcastElapsed >= DRAG_BROADCAST_INTERVAL_MS);
                nudgePositionBp(deltaBp, shouldBroadcast);
                if (shouldBroadcast) {
                    lastDragBroadcastElapsed = now;
                }
                repeatHandler.postDelayed(this, AUTO_REPEAT_INTERVAL_MS);
            }
        };

        btn.setOnTouchListener((v, event) -> {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                v.setPressed(true);
                v.setAlpha(0.55f);
                Ui.performTickHaptic(v);
                nudgePositionBp(deltaBp, true);
                lastDragBroadcastElapsed = SystemClock.elapsedRealtime();
                repeatHandler.removeCallbacks(repeatTask);
                repeatHandler.postDelayed(repeatTask, AUTO_REPEAT_INITIAL_MS);
                return true;
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                v.setPressed(false);
                v.setAlpha(1.0f);
                repeatHandler.removeCallbacks(repeatTask);
                Ui.setCardTextPosBp(SettingsActivity.this, Ui.getCardTextPosBp(SettingsActivity.this), true);
                lastDragBroadcastElapsed = SystemClock.elapsedRealtime();
                return true;
            }
            return false;
        });
    }

    private void ensureCenterSwitchEnabled() {
        if (centerLiquidSwitch != null && !centerLiquidSwitch.isChecked()) {
            centerLiquidSwitch.setChecked(true, true, false);
            Ui.setCenterCardText(this, true);
        }
        if (posSliderSection != null && posSliderSection.getVisibility() != View.VISIBLE) {
            posSliderSection.setVisibility(View.VISIBLE);
        }
    }

    private void nudgePositionBp(int deltaBp, boolean broadcast) {
        int cur = Ui.getCardTextPosBp(this);
        setPositionBpFromControl(cur + deltaBp, broadcast);
    }

    private void setPositionBpFromControl(int targetBp, boolean broadcast) {
        int clean = Ui.clampCardTextPosBp(targetBp);
        ensureCenterSwitchEnabled();
        if (!stageExpanded || stagePhase != PHASE_ACTIVE) {
            ensureStageActiveAndExpanded(true);
        }
        if (posCapsuleSlider != null) {
            posCapsuleSlider.setProgressBp(clean);
        }
        updatePositionReadoutUi(clean);
        Ui.setCardTextPosBp(this, clean, broadcast);
        updateStageExpTextPositions();
    }

    private void showResetPositionConfirmDialog() {
        if (!isAlive()) return;
        dismissActiveDialog();
        String curPos = Ui.formatCardTextPos(Ui.getCardTextPosBp(this));
        activeDialog = ui.showConfirmDialog(
                this,
                "重置水平位置",
                "确定将当前位置（" + curPos + "）恢复为默认的 50.00% 整卡居中吗？",
                null,
                "取消",
                "重置",
                () -> setPositionBpFromControl(Ui.DEFAULT_CARD_TEXT_POS_BP, true));
    }

    private void updatePositionReadoutUi(int bp) {
        if (posValueTv != null) {
            posValueTv.setText(Ui.formatCardTextPos(bp));
        }
        if (posResetTv != null) {
            boolean isDefault = (bp == Ui.DEFAULT_CARD_TEXT_POS_BP);
            posResetTv.setVisibility(isDefault ? View.GONE : View.VISIBLE);
        }
    }

    private static final class CapsuleSliderView extends View {
        interface Listener {
            void onChanged(int bp, boolean finished);
        }

        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint tickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint thumbShadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint thumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final float trackHeightPx;
        private final float thumbRadiusPx;
        private final float tickRadiusPx;
        private final Listener listener;
        private int progressBp;
        private boolean snappedCenterDuringTouch = false;

        CapsuleSliderView(Context c, int trackColor, int fillColor, int tickColor,
                          int initialBp, Listener listener) {
            super(c);
            this.progressBp = Ui.clampCardTextPosBp(initialBp);
            this.listener = listener;
            this.trackHeightPx = Ui.dp(c, 24);
            this.thumbRadiusPx = Ui.dp(c, 8f);
            this.tickRadiusPx = Math.max(2f, Ui.dp(c, 1.8f));

            trackPaint.setStyle(Paint.Style.FILL);
            trackPaint.setColor(trackColor);

            fillPaint.setStyle(Paint.Style.FILL);
            fillPaint.setColor(fillColor);

            tickPaint.setStyle(Paint.Style.FILL);
            tickPaint.setColor(tickColor);

            thumbShadowPaint.setStyle(Paint.Style.FILL);
            thumbShadowPaint.setColor(0x24000000);

            thumbPaint.setStyle(Paint.Style.FILL);
            thumbPaint.setColor(0xFFFFFFFF);
        }

        void setProgressBp(int bp) {
            int clean = Ui.clampCardTextPosBp(bp);
            if (this.progressBp != clean) {
                this.progressBp = clean;
                invalidate();
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            float cy = h * 0.5f;
            float r = Math.min(trackHeightPx * 0.5f, h * 0.5f);
            float top = cy - r;
            float bottom = cy + r;

            rect.set(0f, top, w, bottom);
            canvas.drawRoundRect(rect, r, r, trackPaint);

            canvas.drawCircle(w * 0.5f, cy, tickRadiusPx, tickPaint);

            float travel = Math.max(1f, w - 2f * r);
            float thumbCx = r + travel * (progressBp / 10000f);
            rect.set(0f, top, Math.min(w, thumbCx + r), bottom);
            canvas.drawRoundRect(rect, r, r, fillPaint);

            canvas.drawCircle(thumbCx, cy + 1f, thumbRadiusPx + 0.8f, thumbShadowPaint);
            canvas.drawCircle(thumbCx, cy, thumbRadiusPx, thumbPaint);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                ViewParent parent = getParent();
                if (parent != null) {
                    parent.requestDisallowInterceptTouchEvent(true);
                }
                snappedCenterDuringTouch = (progressBp == Ui.DEFAULT_CARD_TEXT_POS_BP);
                updateFromTouch(event.getX(), false);
                return true;
            } else if (action == MotionEvent.ACTION_MOVE) {
                updateFromTouch(event.getX(), false);
                return true;
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                updateFromTouch(event.getX(), true);
                snappedCenterDuringTouch = false;
                return true;
            }
            return super.onTouchEvent(event);
        }

        private void updateFromTouch(float x, boolean finished) {
            int w = getWidth();
            if (w <= 0) return;
            float r = Math.min(trackHeightPx * 0.5f, getHeight() * 0.5f);
            float travel = Math.max(1f, w - 2f * r);
            float ratio = (x - r) / travel;
            if (ratio < 0f) ratio = 0f;
            if (ratio > 1f) ratio = 1f;
            int rawBp = Ui.clampCardTextPosBp(Math.round(ratio * 10000f));

            int newBp = rawBp;
            if (Math.abs(rawBp - Ui.DEFAULT_CARD_TEXT_POS_BP) <= SNAP_CENTER_RADIUS_BP) {
                newBp = Ui.DEFAULT_CARD_TEXT_POS_BP;
                if (!snappedCenterDuringTouch) {
                    snappedCenterDuringTouch = true;
                    Ui.performTickHaptic(this);
                }
            } else {
                snappedCenterDuringTouch = false;
            }

            if (newBp != progressBp || finished) {
                progressBp = newBp;
                invalidate();
                if (listener != null) {
                    listener.onChanged(newBp, finished);
                }
            }
        }
    }

    // ─────────────────────── 置顶可互动星河岛弹性预览台（真实节点与实时网速同步） ───────────────────────

    private View buildLivePreviewStage() {
        LinearLayout stage = new LinearLayout(this);
        stage.setOrientation(LinearLayout.VERTICAL);
        int pH = dp(12.5f);
        stage.setPadding(pH, dp(10f), pH, dp(11.5f));
        int islandAccent = Icons.dashboardAccentColor(ui.accentKey);
        GradientDrawable stageBg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{blendStageTop(islandAccent), 0xFF0E1328, 0xFF12172E});
        stageBg.setCornerRadius(dp(ui.coui ? 16 : 26));
        stageBg.setStroke(Math.max(1, dp(1f)), 0x33FFFFFF);
        stage.setBackground(stageBg);
        if (Build.VERSION.SDK_INT >= 21) {
            stage.setElevation(dp(4));
        }

        // 一体化恒定高度交互舞台区：收起态胶囊固定在预览台正上方顶部居中（贴合真机状态栏挖孔位置），展开态由此向下平滑垂落展开
        stageInteractiveZone = new FrameLayout(this);
        stageInteractiveZone.setMinimumHeight(dp(162));
        stageInteractiveZone.setClipChildren(false);
        stageInteractiveZone.setClipToPadding(false);

        // 顶部栏：左侧常驻「预览台」，右侧「徽章名称 · 卡片样式」（收起胶囊居顶时自动柔顺淡出防遮挡，展开后淡入）
        LinearLayout tagRow = new LinearLayout(this);
        tagRow.setOrientation(LinearLayout.HORIZONTAL);
        tagRow.setGravity(Gravity.CENTER_VERTICAL);
        tagRow.setMinimumHeight(dp(30));
        TextView leftTag = ui.text(this, "预览台", 11.8f, 0xDCE8EEFF, true);
        tagRow.addView(leftTag, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        stageActiveTagView = ui.text(this, "", 11.5f, islandAccent, true);
        tagRow.addView(stageActiveTagView);
        stageInteractiveZone.addView(tagRow, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                dp(30),
                Gravity.TOP));

        // 展开态大卡先添加（位于底层 Z 序），收起过程中立即关闭点击拦截，绝不遮挡顶层胶囊点击
        stageExpBox = new LinearLayout(this);
        stageExpBox.setOrientation(LinearLayout.VERTICAL);
        int expPad = dp(13);
        stageExpBox.setPadding(expPad, dp(12.5f), expPad, dp(12.5f));
        stageExpBox.setBackground(ui.roundRing(0xB211131D, dp(ui.coui ? 16 : 24), Math.max(1, dp(1f)), 0x29FFFFFF));
        stageExpBox.setOnClickListener(v -> {
            if (!stageExpanded || stagePhase != PHASE_ACTIVE) return;
            Ui.performTickHaptic(v);
            userTouchedStage = true;
            setStageExpanded(false, true);
        });
        stageExpBox.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if ((r - l) != (or - ol)) {
                v.post(this::updateStageExpTextPositions);
            }
        });

        FrameLayout expTop = new FrameLayout(this);
        this.stageExpTopHeader = expTop;
        expTop.setMinimumHeight(dp(46));

        stageExpIconView = new ImageView(this);
        stageExpIconView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int expIconPx = dp(46);
        expTop.addView(stageExpIconView, new FrameLayout.LayoutParams(
                expIconPx, expIconPx, Gravity.START | Gravity.CENTER_VERTICAL));

        LinearLayout textStack = new LinearLayout(this);
        textStack.setOrientation(LinearLayout.VERTICAL);
        textStack.setClipChildren(false);
        textStack.setClipToPadding(false);

        stageExpTitleView = ui.text(this, "香港节点", 15.2f, 0xFFFFFFFF, true);
        stageExpTitleView.setSingleLine(true);
        stageExpTitleView.setEllipsize(TextUtils.TruncateAt.END);
        textStack.addView(stageExpTitleView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        stageExpSubtitleView = ui.text(this, "运行中 · 15 分钟", 12f, 0xB3E2E8F5, false);
        stageExpSubtitleView.setSingleLine(true);
        stageExpSubtitleView.setEllipsize(TextUtils.TruncateAt.END);
        stageExpSubtitleView.setPadding(0, dp(2), 0, 0);
        textStack.addView(stageExpSubtitleView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        expTop.addView(textStack, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER_VERTICAL));

        stageExpCompactStopBtn = ui.text(this, "暂停", 12.2f, 0xFFF87171, true);
        stageExpCompactStopBtn.setGravity(Gravity.CENTER);
        stageExpCompactStopBtn.setPadding(dp(13.5f), dp(5.5f), dp(13.5f), dp(5.5f));
        stageExpCompactStopBtn.setOnClickListener(v -> {
            if (!stageExpanded || stagePhase != PHASE_ACTIVE) return;
            Ui.performClickHaptic(v);
            triggerStageStopOutro();
        });
        expTop.addView(stageExpCompactStopBtn, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.END | Gravity.CENTER_VERTICAL));

        stageExpBox.addView(expTop, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        stageDashTilesBox = new LinearLayout(this);
        stageDashTilesBox.setOrientation(LinearLayout.HORIZONTAL);
        stageExpBox.addView(stageDashTilesBox, Ui.lp(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, dp(10.5f), 0));

        // 双栏大字卡（MirrorCard）1:1 真机还原预览容器：左中右三列无框通透高亮白字（↑速率 | 节点 | ↓速率）+ 底部副行
        stageMirrorBox = new LinearLayout(this);
        stageMirrorBox.setOrientation(LinearLayout.VERTICAL);
        stageMirrorBox.setGravity(Gravity.CENTER);
        stageMirrorBox.setPadding(dp(2), dp(14), dp(2), dp(14));
        stageMirrorBox.setVisibility(View.GONE);

        LinearLayout mirrorCols = new LinearLayout(this);
        mirrorCols.setOrientation(LinearLayout.HORIZONTAL);
        mirrorCols.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout leftCol = new LinearLayout(this);
        leftCol.setOrientation(LinearLayout.VERTICAL);
        leftCol.setGravity(Gravity.CENTER);
        stageMirrorUpScoreView = ui.text(this, "↑ 24.6KB/s", 15.2f, 0xFFFFFFFF, true);
        stageMirrorUpScoreView.setSingleLine(true);
        if (Build.VERSION.SDK_INT >= 21) {
            stageMirrorUpScoreView.setFontFeatureSettings("tnum");
        }
        leftCol.addView(stageMirrorUpScoreView);
        stageMirrorLeftNoteView = ui.text(this, "CPU 1.2%", 11.2f, 0xA8E2E8F5, false);
        stageMirrorLeftNoteView.setSingleLine(true);
        stageMirrorLeftNoteView.setPadding(0, dp(4), 0, 0);
        leftCol.addView(stageMirrorLeftNoteView);
        mirrorCols.addView(leftCol, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout centerCol = new LinearLayout(this);
        centerCol.setOrientation(LinearLayout.VERTICAL);
        centerCol.setGravity(Gravity.CENTER);
        centerCol.setPadding(dp(6), 0, dp(6), 0);
        stageMirrorTitleView = ui.text(this, "香港节点", 15.8f, 0xFFFFFFFF, true);
        stageMirrorTitleView.setSingleLine(true);
        stageMirrorTitleView.setEllipsize(TextUtils.TruncateAt.END);
        stageMirrorTitleView.setGravity(Gravity.CENTER);
        centerCol.addView(stageMirrorTitleView);
        stageMirrorDetailView = ui.text(this, "运行中 · 15 分钟", 11.2f, 0xBCE2E8F5, false);
        stageMirrorDetailView.setSingleLine(true);
        stageMirrorDetailView.setEllipsize(TextUtils.TruncateAt.END);
        stageMirrorDetailView.setGravity(Gravity.CENTER);
        stageMirrorDetailView.setPadding(0, dp(4), 0, 0);
        centerCol.addView(stageMirrorDetailView);
        mirrorCols.addView(centerCol, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.12f));

        LinearLayout rightCol = new LinearLayout(this);
        rightCol.setOrientation(LinearLayout.VERTICAL);
        rightCol.setGravity(Gravity.CENTER);
        stageMirrorDownScoreView = ui.text(this, "↓ 3.8MB/s", 15.2f, 0xFFFFFFFF, true);
        stageMirrorDownScoreView.setSingleLine(true);
        if (Build.VERSION.SDK_INT >= 21) {
            stageMirrorDownScoreView.setFontFeatureSettings("tnum");
        }
        rightCol.addView(stageMirrorDownScoreView);
        stageMirrorRightNoteView = ui.text(this, "内存 68MB", 11.2f, 0xA8E2E8F5, false);
        stageMirrorRightNoteView.setSingleLine(true);
        stageMirrorRightNoteView.setPadding(0, dp(4), 0, 0);
        rightCol.addView(stageMirrorRightNoteView);
        mirrorCols.addView(rightCol, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        stageMirrorBox.addView(mirrorCols, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        stageExpBox.addView(stageMirrorBox, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        FrameLayout.LayoutParams expLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP);
        expLp.topMargin = dp(34);
        stageInteractiveZone.addView(stageExpBox, expLp);

        // 收起态：主胶囊 + 右侧原有同款副岛圆徽章（置于顶层 Z 序并扩充热区，随点随开零漏触）
        stageCapsRow = new LinearLayout(this);
        stageCapsRow.setOrientation(LinearLayout.HORIZONTAL);
        stageCapsRow.setGravity(Gravity.CENTER);
        stageCapsRow.setPadding(dp(10), 0, dp(10), dp(10));

        final View.OnClickListener expandFromCapsuleClick = v -> {
            Ui.performClickHaptic(v);
            userTouchedStage = true;
            if (stagePhase != PHASE_ACTIVE) {
                liveHandler.removeCallbacks(outroFinishTask);
                stagePhase = PHASE_ACTIVE;
                stageExpanded = false;
                applyStageVisibilityImmediate();
                refreshLivePreviewStage();
                return;
            }
            if (!stageExpanded) {
                setStageExpanded(true, true);
            }
        };

        stageMainPill = new LinearLayout(this);
        stageMainPill.setOrientation(LinearLayout.HORIZONTAL);
        stageMainPill.setGravity(Gravity.CENTER_VERTICAL);
        stageMainPill.setPadding(dp(5.5f), dp(4.5f), dp(11), dp(4.5f));
        stageMainPill.setMinimumHeight(dp(30));
        stageMainPill.setBackground(ui.roundRing(0xE00A0C12, dp(20), Math.max(1, dp(0.9f)), 0x2EFFFFFF));

        stageCapIconView = new ImageView(this);
        stageCapIconView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int capIconPx = dp(23);
        LinearLayout.LayoutParams cilp = new LinearLayout.LayoutParams(capIconPx, capIconPx);
        cilp.rightMargin = dp(7);
        stageMainPill.addView(stageCapIconView, cilp);

        stageCapLeftRate = ui.text(this, "↑\u200924.6KB", 11.4f, 0xFFF5F6FA, true);
        if (Build.VERSION.SDK_INT >= 21) {
            stageCapLeftRate.setFontFeatureSettings("tnum");
        }
        stageMainPill.addView(stageCapLeftRate);

        stageCapCameraHole = new View(this);
        stageCapCameraHole.setBackground(ui.roundRing(0xFF141722, dp(6), Math.max(1, dp(0.8f)), 0x4060A5FA));
        int holePx = dp(9.5f);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(holePx, holePx);
        hlp.leftMargin = dp(8.5f);
        hlp.rightMargin = dp(8.5f);
        stageMainPill.addView(stageCapCameraHole, hlp);

        stageCapRightRate = ui.text(this, "↓\u20093.8MB", 11.4f, islandAccent, true);
        if (Build.VERSION.SDK_INT >= 21) {
            stageCapRightRate.setFontFeatureSettings("tnum");
        }
        stageMainPill.addView(stageCapRightRate);

        stageMainPill.setOnClickListener(expandFromCapsuleClick);
        stageCapsRow.addView(stageMainPill);

        stageSubPill = new FrameLayout(this);
        int subPillPx = dp(30);
        stageSubPill.setBackground(ui.roundRing(0xE00A0C12, subPillPx / 2f, Math.max(1, dp(0.9f)), 0x2EFFFFFF));
        stageSubPillRingView = new SatelliteRingView(this);
        stageSubPill.addView(stageSubPillRingView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        stageSubPillIconView = new ImageView(this);
        stageSubPillIconView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int subIconPx = dp(22);
        stageSubPill.addView(stageSubPillIconView, new FrameLayout.LayoutParams(
                subIconPx, subIconPx, Gravity.CENTER));
        stageSubPill.setOnClickListener(expandFromCapsuleClick);
        LinearLayout.LayoutParams splp = new LinearLayout.LayoutParams(subPillPx, subPillPx);
        splp.leftMargin = dp(6.5f);
        stageCapsRow.addView(stageSubPill, splp);

        stageCapsRow.setOnClickListener(expandFromCapsuleClick);

        FrameLayout.LayoutParams capsLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        stageInteractiveZone.addView(stageCapsRow, capsLp);

        stage.addView(stageInteractiveZone);

        // 底部精简互动提示与一键收起/展开胶囊按钮
        View footLine = new View(this);
        footLine.setBackgroundColor(0x1CFFFFFF);
        stage.addView(footLine, Ui.lp(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(0.7f)), dp(9), dp(7)));

        LinearLayout footRow = new LinearLayout(this);
        footRow.setOrientation(LinearLayout.HORIZONTAL);
        footRow.setGravity(Gravity.CENTER_VERTICAL);

        stageHintTv = ui.text(this, "点胶囊展开 · FlClash 未运行时显示示例", 10.5f, 0xBFE0E6FA, false);
        stageHintTv.setSingleLine(true);
        stageHintTv.setEllipsize(TextUtils.TruncateAt.END);
        footRow.addView(stageHintTv, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        stageToggleBtn = ui.text(this, "展开卡片", 10.5f, 0xFFF2F5FF, true);
        stageToggleBtn.setSingleLine(true);
        stageToggleBtn.setPadding(dp(8.5f), dp(3f), dp(8.5f), dp(3f));
        stageToggleBtn.setBackground(ui.roundRing(0x1AFFFFFF, dp(99), Math.max(1, dp(0.8f)), 0x33FFFFFF));
        stageToggleBtn.setOnClickListener(v -> {
            Ui.performClickHaptic(v);
            userTouchedStage = true;
            if (stagePhase != PHASE_ACTIVE) {
                liveHandler.removeCallbacks(outroFinishTask);
                stagePhase = PHASE_ACTIVE;
                setStageExpanded(true, true);
                return;
            }
            setStageExpanded(!stageExpanded, true);
        });
        LinearLayout.LayoutParams tblp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tblp.leftMargin = dp(8);
        footRow.addView(stageToggleBtn, tblp);

        stage.addView(footRow);
        return stage;
    }

    private void ensureStageActiveAndExpanded(boolean expand) {
        userTouchedStage = true;
        if (stagePhase != PHASE_ACTIVE) {
            liveHandler.removeCallbacks(outroFinishTask);
            stagePhase = PHASE_ACTIVE;
        }
        if (stageExpanded != expand) {
            setStageExpanded(expand, true);
        } else {
            applyStageVisibilityImmediate();
            refreshLivePreviewStage();
        }
    }

    private void triggerStageStopOutro() {
        userTouchedStage = true;
        liveHandler.removeCallbacks(outroFinishTask);
        stagePhase = PHASE_OUTRO;
        if (stageExpanded) {
            setStageExpanded(false, true, true);
        } else {
            refreshLivePreviewStage();
        }
        liveHandler.postDelayed(outroFinishTask, 1450L);
    }

    private void syncStageTouchability(boolean expInteractive) {
        if (stageExpBox != null) {
            stageExpBox.setClickable(expInteractive);
            stageExpBox.setEnabled(expInteractive);
        }
        if (stageExpCompactStopBtn != null) {
            stageExpCompactStopBtn.setClickable(expInteractive);
            stageExpCompactStopBtn.setEnabled(expInteractive);
        }
        boolean capInteractive = !expInteractive;
        if (stageCapsRow != null) {
            stageCapsRow.setClickable(capInteractive);
            stageCapsRow.setEnabled(capInteractive);
        }
        if (stageMainPill != null) {
            stageMainPill.setClickable(capInteractive);
            stageMainPill.setEnabled(capInteractive);
        }
        if (stageSubPill != null) {
            stageSubPill.setClickable(capInteractive);
            stageSubPill.setEnabled(capInteractive);
        }
    }

    private void applyStageVisibilityImmediate() {
        if (stageExpBox == null || stageCapsRow == null) return;
        final int token = ++stageAnimSerial;
        stageExpBox.animate().withEndAction(null).cancel();
        stageCapsRow.animate().withEndAction(null).cancel();
        if (stageActiveTagView != null) {
            stageActiveTagView.animate().withEndAction(null).cancel();
        }
        boolean showExp = stageExpanded && (stagePhase == PHASE_ACTIVE);
        syncStageTouchability(showExp);

        stageExpBox.setScaleX(1f);
        stageExpBox.setScaleY(1f);
        stageExpBox.setTranslationY(0f);
        stageExpBox.setAlpha(showExp ? 1f : 0f);
        // 使用 INVISIBLE 保留展开态占位高度，确保收起胶囊时预览台整体尺寸恒定不变、下方卡片零跳动
        stageExpBox.setVisibility(showExp ? View.VISIBLE : View.INVISIBLE);

        stageCapsRow.setScaleX(1f);
        stageCapsRow.setScaleY(1f);
        stageCapsRow.setTranslationY(0f);
        stageCapsRow.setAlpha(showExp ? 0f : 1f);
        stageCapsRow.setVisibility(showExp ? View.INVISIBLE : View.VISIBLE);

        if (stageActiveTagView != null) {
            stageActiveTagView.setAlpha(showExp ? 1f : 0f);
            stageActiveTagView.setVisibility(showExp ? View.VISIBLE : View.INVISIBLE);
        }
        if (token < 0) return;
    }

    private void syncStageTopPivot() {
        if (stageExpBox == null) return;
        int w = stageExpBox.getWidth();
        if (w <= 0 && stageInteractiveZone != null) {
            w = stageInteractiveZone.getWidth();
        }
        if (w > 0) {
            stageExpBox.setPivotX(w * 0.5f);
        }
        stageExpBox.setPivotY(0f);
    }

    private void setStageExpanded(boolean expand, boolean animate) {
        setStageExpanded(expand, animate, false);
    }

    private void setStageExpanded(boolean expand, boolean animate, boolean force) {
        if (animate && !force && this.stageExpanded == expand) {
            return;
        }
        this.stageExpanded = expand;
        boolean showExp = expand && (stagePhase == PHASE_ACTIVE);
        // 在第 0 毫秒立即切换触摸事件归属：收起瞬间大卡不再消费任何点击，彻底杜绝收起尾段误触透明大卡导致胶囊闪烁消失
        syncStageTouchability(showExp);
        refreshLivePreviewStage();

        if (stageExpBox == null || stageCapsRow == null || !animate) {
            applyStageVisibilityImmediate();
            if (stageExpBox != null) {
                stageExpBox.post(this::updateStageExpTextPositions);
            }
            return;
        }

        final int animToken = ++stageAnimSerial;
        stageExpBox.animate().withEndAction(null).cancel();
        stageCapsRow.animate().withEndAction(null).cancel();
        if (stageActiveTagView != null) {
            stageActiveTagView.animate().withEndAction(null).cancel();
        }

        final float topCollapseOffsetPx = -dp(34);
        final float capDropOffsetPx = dp(18);

        if (showExp) {
            boolean expWasHidden = (stageExpBox.getVisibility() != View.VISIBLE)
                    || (stageExpBox.getAlpha() <= 0.02f);
            stageExpBox.setVisibility(View.VISIBLE);
            syncStageTopPivot();
            if (expWasHidden) {
                stageExpBox.setScaleX(0.46f);
                stageExpBox.setScaleY(0.24f);
                stageExpBox.setTranslationY(topCollapseOffsetPx);
                stageExpBox.setAlpha(0f);
            }
            updateStageExpTextPositions();
            stageExpBox.post(() -> {
                syncStageTopPivot();
                updateStageExpTextPositions();
            });
            stageExpBox.animate()
                    .setStartDelay(0L)
                    .scaleX(1f)
                    .scaleY(1f)
                    .translationY(0f)
                    .alpha(1f)
                    .setDuration(820L)
                    .setInterpolator(new PathInterpolator(0.28f, 0.88f, 0.26f, 1.03f))
                    .withEndAction(null)
                    .start();

            if (stageActiveTagView != null) {
                if (stageActiveTagView.getVisibility() != View.VISIBLE) {
                    stageActiveTagView.setAlpha(0f);
                    stageActiveTagView.setVisibility(View.VISIBLE);
                }
                stageActiveTagView.animate()
                        .setStartDelay(expWasHidden ? 240L : 60L)
                        .alpha(1f)
                        .setDuration(460L)
                        .setInterpolator(new DecelerateInterpolator())
                        .withEndAction(null)
                        .start();
            }

            if (stageCapsRow.getVisibility() == View.VISIBLE && stageCapsRow.getAlpha() > 0.01f) {
                stageCapsRow.animate()
                        .setStartDelay(0L)
                        .scaleX(1.22f)
                        .scaleY(1.28f)
                        .translationY(capDropOffsetPx)
                        .alpha(0f)
                        .setDuration(420L)
                        .setInterpolator(new PathInterpolator(0.32f, 0.08f, 0.28f, 1f))
                        .withEndAction(() -> {
                            if (animToken != stageAnimSerial) return;
                            if (stageExpanded && stagePhase == PHASE_ACTIVE && stageCapsRow != null) {
                                stageCapsRow.setVisibility(View.INVISIBLE);
                                stageCapsRow.setScaleX(1f);
                                stageCapsRow.setScaleY(1f);
                                stageCapsRow.setTranslationY(0f);
                            }
                        })
                        .start();
            } else {
                stageCapsRow.setAlpha(0f);
                stageCapsRow.setVisibility(View.INVISIBLE);
            }
        } else {
            if (stageActiveTagView != null && stageActiveTagView.getVisibility() == View.VISIBLE) {
                stageActiveTagView.animate()
                        .setStartDelay(0L)
                        .alpha(0f)
                        .setDuration(280L)
                        .setInterpolator(new DecelerateInterpolator())
                        .withEndAction(() -> {
                            if (animToken != stageAnimSerial) return;
                            if ((!stageExpanded || stagePhase != PHASE_ACTIVE) && stageActiveTagView != null) {
                                stageActiveTagView.setVisibility(View.INVISIBLE);
                            }
                        })
                        .start();
            }

            boolean capsWasHidden = (stageCapsRow.getVisibility() != View.VISIBLE)
                    || (stageCapsRow.getAlpha() <= 0.02f);
            stageCapsRow.setVisibility(View.VISIBLE);
            if (capsWasHidden) {
                stageCapsRow.setScaleX(0.84f);
                stageCapsRow.setScaleY(0.84f);
                stageCapsRow.setTranslationY(capDropOffsetPx);
                stageCapsRow.setAlpha(0f);
            }
            stageCapsRow.animate()
                    .setStartDelay(capsWasHidden ? 130L : 0L)
                    .scaleX(1f)
                    .scaleY(1f)
                    .translationY(0f)
                    .alpha(1f)
                    .setDuration(660L)
                    .setInterpolator(new PathInterpolator(0.26f, 0.90f, 0.26f, 1.04f))
                    .withEndAction(null)
                    .start();

            if (stageExpBox.getVisibility() == View.VISIBLE && stageExpBox.getAlpha() > 0.01f) {
                syncStageTopPivot();
                stageExpBox.animate()
                        .setStartDelay(0L)
                        .scaleX(0.46f)
                        .scaleY(0.24f)
                        .translationY(topCollapseOffsetPx)
                        .alpha(0f)
                        .setDuration(740L)
                        .setInterpolator(new PathInterpolator(0.30f, 0.84f, 0.28f, 1f))
                        .withEndAction(() -> {
                            if (animToken != stageAnimSerial) return;
                            if ((!stageExpanded || stagePhase != PHASE_ACTIVE) && stageExpBox != null) {
                                stageExpBox.setVisibility(View.INVISIBLE);
                                stageExpBox.setScaleX(1f);
                                stageExpBox.setScaleY(1f);
                                stageExpBox.setTranslationY(0f);
                            }
                        })
                        .start();
            } else {
                stageExpBox.setAlpha(0f);
                stageExpBox.setVisibility(View.INVISIBLE);
            }
        }
    }

    private int blendStageTop(int rgb) {
        int r = Math.round(0x14 * 0.72f + ((rgb >> 16) & 0xFF) * 0.28f);
        int g = Math.round(0x1E * 0.72f + ((rgb >> 8) & 0xFF) * 0.28f);
        int b = Math.round(0x3D * 0.72f + (rgb & 0xFF) * 0.28f);
        return 0xFF000000 | ((r & 0xFF) << 16) | ((g & 0xFF) << 8) | (b & 0xFF);
    }

    private void updateStageExpTextPositions() {
        if (stageExpBox == null || stageExpTitleView == null || stageExpSubtitleView == null) {
            return;
        }
        int cardW = stageExpBox.getWidth();
        if (cardW <= 0) {
            stageExpBox.post(this::updateStageExpTextPositions);
            return;
        }
        int expPad = dp(13);
        int topW = Math.max(1, cardW - expPad * 2);
        int minLeft = dp(46 + 8);
        int rightBtnW = (stageExpCompactStopBtn != null && stageExpCompactStopBtn.getVisibility() == View.VISIBLE)
                ? (stageExpCompactStopBtn.getWidth() > 0 ? stageExpCompactStopBtn.getWidth() : dp(56))
                : 0;
        int maxRight = Math.max(minLeft + dp(24), topW - rightBtnW - dp(8));
        int availW = Math.max(dp(24), maxRight - minLeft);

        stageExpTitleView.setMaxWidth(availW);
        stageExpSubtitleView.setMaxWidth(availW);

        boolean center = Ui.isCenterCardText(this);
        if (!center) {
            stageExpTitleView.setTranslationX(minLeft);
            stageExpSubtitleView.setTranslationX(minLeft);
            return;
        }

        int posBp = Ui.getCardTextPosBp(this);
        float targetCenterInTop = (cardW * (posBp / 10000f)) - expPad;
        applyFullCardLinePosition(stageExpTitleView, targetCenterInTop, minLeft, maxRight, availW);
        applyFullCardLinePosition(stageExpSubtitleView, targetCenterInTop, minLeft, maxRight, availW);
    }

    private void applyFullCardLinePosition(TextView tv, float targetCenterInTop,
                                           int minLeft, int maxRight, int availW) {
        CharSequence cs = tv.getText();
        float naturalW = (cs == null || cs.length() == 0) ? 0f : tv.getPaint().measureText(cs.toString());
        float renderW = Math.min(naturalW, (float) availW);
        float desiredLeft = targetCenterInTop - (renderW * 0.5f);
        float maxLeft = maxRight - renderW;
        if (desiredLeft > maxLeft) desiredLeft = maxLeft;
        if (desiredLeft < minLeft) desiredLeft = minLeft;
        tv.setTranslationX(desiredLeft);
    }

    private void ensureDashTilesStructure(int count) {
        if (stageDashTilesBox == null) return;
        if (builtDashTileCount == count && stageDashTileValues != null && stageDashTileValues.length == count) {
            return;
        }
        stageDashTilesBox.removeAllViews();
        builtDashTileCount = count;
        stageDashTileValues = new TextView[count];
        String[] labels = (count == 2)
                ? new String[]{"↑ 上传", "↓ 下载"}
                : new String[]{"↑ 上传", "↓ 下载", "CPU", "内存"};
        float valSp = (count == 2) ? 14.2f : 12.2f;
        for (int i = 0; i < count; i++) {
            TextView[] holder = new TextView[1];
            View tile = buildStageTile(labels[i], "—", valSp, holder);
            stageDashTileValues[i] = holder[0];
            stageDashTilesBox.addView(tile, Ui.equalCol(this, i < count - 1));
        }
    }

    private void refreshLivePreviewStage() {
        if (stageCapIconView == null) return;
        int idx = (carouselFocusedIdx >= 0 && carouselFocusedIdx < Ui.DASH_ICON_KEYS.length)
                ? carouselFocusedIdx
                : iconIndexOf(Ui.getDashboardIcon(this));
        String iconKey = Ui.DASH_ICON_KEYS[idx];
        Bitmap bmp = previewIconBitmaps[idx];
        int islandAccent = Icons.dashboardAccentColor(ui.accentKey);
        String cStyle = Ui.getCardStyle(this);
        boolean isDash = "dashboard".equals(cStyle);
        boolean isMirror = "mirror".equals(cStyle);
        String styleDisplayName = isMirror ? "双栏大字卡" : (isDash ? "详情仪表盘" : "紧凑单行");

        int orbInset = Icons.isEnamelBadgeKey(iconKey) ? 0 : dp(1f);
        stageCapIconView.setPadding(orbInset, orbInset, orbInset, orbInset);
        stageSubPillIconView.setPadding(orbInset, orbInset, orbInset, orbInset);
        stageExpIconView.setPadding(orbInset, orbInset, orbInset, orbInset);
        stageCapIconView.setImageBitmap(bmp);
        stageSubPillIconView.setImageBitmap(bmp);
        stageExpIconView.setImageBitmap(bmp);
        stageActiveTagView.setText(Ui.DASH_ICON_NAMES[idx] + " · " + styleDisplayName);
        stageActiveTagView.setTextColor(islandAccent);

        // 解析当前真实节点与实时网速；FlClash 未运行时平滑回退示例数据
        final String activeTitle;
        final String upRaw;
        final String downRaw;
        final String dashSubText;
        final String cpuVal;
        final String memVal;
        final String stopLabel;

        if (liveProxyRunning) {
            activeTitle = (liveNodeTitle != null && !liveNodeTitle.isEmpty()) ? liveNodeTitle : "FlClash";
            String[] parts = Bridge.splitSpeed(liveRawSpeedText);
            upRaw = (parts.length > 0 && parts[0] != null && !parts[0].isEmpty()) ? parts[0] : "0B";
            downRaw = (parts.length > 1 && parts[1] != null && !parts[1].isEmpty()) ? parts[1] : "0B";
            dashSubText = (liveUptimeText != null && !liveUptimeText.isEmpty())
                    ? liveUptimeText
                    : "运行中 · 少于 1 分钟";
            cpuVal = (liveCpuText != null && !liveCpuText.isEmpty()) ? liveCpuText : "0%";
            memVal = (liveMemText != null && !liveMemText.isEmpty()) ? liveMemText : "—";
            stopLabel = (liveActionLabel != null && !liveActionLabel.isEmpty()) ? liveActionLabel : "暂停";
        } else {
            activeTitle = "香港节点";
            upRaw = "24.6KB";
            downRaw = "3.8MB";
            dashSubText = "运行中 · 15 分钟";
            cpuVal = "1.2%";
            memVal = "68MB";
            stopLabel = "暂停";
        }

        stageExpTitleView.setText(activeTitle);
        stageExpCompactStopBtn.setText(stopLabel);

        // 底部互动提示与按钮文案
        boolean showExp = stageExpanded && (stagePhase == PHASE_ACTIVE);
        if (stageToggleBtn != null && stageHintTv != null) {
            if (stagePhase == PHASE_STOPPED) {
                stageToggleBtn.setText("▶ 恢复预览");
                stageHintTv.setText("已演示暂停退场 · 点胶囊恢复预览");
            } else if (stagePhase == PHASE_OUTRO) {
                stageToggleBtn.setText("退场中…");
                stageHintTv.setText("正在演示原生 Outro「已暂停」退场…");
            } else if (showExp) {
                stageToggleBtn.setText("收起胶囊");
                stageHintTv.setText(liveProxyRunning
                        ? "点卡片收起 · 已同步当前真实节点与网速"
                        : "点卡片收起 · FlClash 未运行时显示示例");
            } else {
                stageToggleBtn.setText("展开卡片");
                stageHintTv.setText(liveProxyRunning
                        ? "点胶囊展开 · 已同步当前真实节点与网速"
                        : "点胶囊展开 · FlClash 未运行时显示示例");
            }
        }

        // 收起态胶囊内容更新（同步真机星流箭头与速率细空白字距，并实时反映挖孔对称居中 / 紧凑贴边）
        if (stageMainPill != null) {
            stageMainPill.setPadding(dp(5.5f), dp(4.5f), dp(10.5f), dp(4.5f));
        }
        stageCapRightRate.setMinWidth(0);
        stageCapRightRate.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);

        if (stagePhase == PHASE_OUTRO) {
            stageCapIconView.setVisibility(View.VISIBLE);
            stageCapLeftRate.setVisibility(View.GONE);
            stageCapCameraHole.setVisibility(View.GONE);
            stageCapRightRate.setVisibility(View.VISIBLE);
            stageCapRightRate.setText("✓ 已暂停");
            stageCapRightRate.setTextColor(0xFFF87171);
            if (stageSubPill != null) stageSubPill.setVisibility(View.GONE);
        } else if (stagePhase == PHASE_STOPPED) {
            stageCapIconView.setVisibility(View.GONE);
            stageCapLeftRate.setVisibility(View.GONE);
            stageCapCameraHole.setVisibility(View.VISIBLE);
            stageCapRightRate.setVisibility(View.VISIBLE);
            stageCapRightRate.setText("已休眠 · 点此开启");
            stageCapRightRate.setTextColor(0xFF9CA3AF);
            if (stageSubPill != null) stageSubPill.setVisibility(View.GONE);
        } else {
            stageCapIconView.setVisibility(View.VISIBLE);
            String capMode = Ui.getCapsuleMode(this);
            if (stageSubPill != null) {
                stageSubPill.setVisibility(View.VISIBLE);
                int satStep = Ui.isSatelliteRingEnabled(this)
                        ? Bridge.computeSatelliteStep(capMode, upRaw, downRaw)
                        : 0;
                if (stageSubPillRingView != null) {
                    stageSubPillRingView.setRingState(satStep > 0 ? (satStep * 0.05f) : 0f, islandAccent);
                }
                if (stageSubPillIconView != null) {
                    int targetIconPx = dp(satStep > 0 ? 17.5f : 22f);
                    FrameLayout.LayoutParams ilp = (FrameLayout.LayoutParams) stageSubPillIconView.getLayoutParams();
                    if (ilp != null && (ilp.width != targetIconPx || ilp.height != targetIconPx)) {
                        ilp.width = targetIconPx;
                        ilp.height = targetIconPx;
                        stageSubPillIconView.setLayoutParams(ilp);
                    }
                }
            }
            String upDisp = "↑\u2009" + upRaw;
            String downDisp = "↓\u2009" + downRaw;
            if ("down".equals(capMode)) {
                stageCapLeftRate.setVisibility(View.GONE);
                stageCapCameraHole.setVisibility(View.GONE);
                stageCapRightRate.setVisibility(View.VISIBLE);
                stageCapRightRate.setText(downDisp);
                stageCapRightRate.setTextColor(Bridge.isHighSpeedRate(downRaw) ? islandAccent : 0xFFF5F6FA);
            } else if ("up".equals(capMode)) {
                stageCapLeftRate.setVisibility(View.VISIBLE);
                stageCapLeftRate.setText(upDisp);
                stageCapLeftRate.setTextColor(Bridge.isHighSpeedRate(upRaw) ? islandAccent : 0xFFF5F6FA);
                stageCapCameraHole.setVisibility(View.GONE);
                stageCapRightRate.setVisibility(View.GONE);
            } else {
                stageCapLeftRate.setVisibility(View.VISIBLE);
                stageCapLeftRate.setText(upDisp);
                stageCapLeftRate.setTextColor(0xFFF5F6FA);
                stageCapCameraHole.setVisibility(View.VISIBLE);
                stageCapRightRate.setVisibility(View.VISIBLE);
                stageCapRightRate.setText(downDisp);
                stageCapRightRate.setTextColor(Bridge.isHighSpeedRate(downRaw) ? islandAccent : 0xFFF5F6FA);
                if (!"compact".equals(Ui.getCapsuleAlign(this))) {
                    if (stageMainPill != null) {
                        stageMainPill.setPadding(dp(5.5f), dp(4.5f), dp(5.5f), dp(4.5f));
                    }
                    float leftSpanPx = dp(30f) + stageCapLeftRate.getPaint().measureText(upDisp);
                    stageCapRightRate.setMinWidth(Math.round(leftSpanPx));
                    stageCapRightRate.setGravity(Gravity.CENTER);
                }
            }
        }

        // 展开态大卡内容更新（支持紧凑单行、详情仪表盘与双栏大字卡三种样式实时切换预览）
        if (isMirror) {
            if (stageExpTopHeader != null) stageExpTopHeader.setVisibility(View.GONE);
            stageDashTilesBox.setVisibility(View.GONE);
            if (stageMirrorBox != null) {
                stageMirrorBox.setVisibility(View.VISIBLE);
                stageMirrorTitleView.setText(Bridge.compactMirrorCenterTitle(activeTitle));
                stageMirrorUpScoreView.setText("↑ " + Bridge.mirrorScoreRate(upRaw));
                stageMirrorDownScoreView.setText("↓ " + Bridge.mirrorScoreRate(downRaw));
                boolean showSysNotes = !"both".equals(Ui.getDashboardMetrics(this));
                stageMirrorLeftNoteView.setVisibility(View.VISIBLE);
                stageMirrorRightNoteView.setVisibility(View.VISIBLE);
                if (showSysNotes) {
                    stageMirrorLeftNoteView.setText("CPU " + cpuVal);
                    stageMirrorRightNoteView.setText("内存 " + memVal);
                } else {
                    stageMirrorLeftNoteView.setText("上传速率");
                    stageMirrorRightNoteView.setText("下载速率");
                }
                stageMirrorDetailView.setText(dashSubText);
            }
            return;
        }

        if (stageExpTopHeader != null) stageExpTopHeader.setVisibility(View.VISIBLE);
        if (stageMirrorBox != null) stageMirrorBox.setVisibility(View.GONE);
        stageExpCompactStopBtn.setVisibility(View.VISIBLE);
        if (isDash) {
            stageExpSubtitleView.setText(dashSubText);
            stageExpCompactStopBtn.setTextColor(0xFFF87171);
            stageExpCompactStopBtn.setBackground(
                    ui.roundRing(0x3DEF4444, dp(99), Math.max(1, dp(0.8f)), 0x4DF87171));

            stageDashTilesBox.setVisibility(View.VISIBLE);
            if ("both".equals(Ui.getDashboardMetrics(this))) {
                ensureDashTilesStructure(2);
                stageDashTileValues[0].setText(Bridge.wideTileRate(upRaw));
                stageDashTileValues[1].setText(Bridge.wideTileRate(downRaw));
            } else {
                ensureDashTilesStructure(4);
                stageDashTileValues[0].setText(Bridge.compactTileRate(upRaw));
                stageDashTileValues[1].setText(Bridge.compactTileRate(downRaw));
                stageDashTileValues[2].setText(cpuVal);
                stageDashTileValues[3].setText(memVal);
            }
        } else {
            stageExpSubtitleView.setText(Bridge.cardSubtitle("↑" + upRaw, "↓" + downRaw));
            stageExpCompactStopBtn.setTextColor(islandAccent);
            stageExpCompactStopBtn.setBackground(ui.roundRing(
                    (0x33000000 | (islandAccent & 0x00FFFFFF)),
                    dp(99),
                    Math.max(1, dp(0.8f)),
                    (0x5C000000 | (islandAccent & 0x00FFFFFF))));
            stageDashTilesBox.setVisibility(View.GONE);
        }

        updateStageExpTextPositions();
    }

    /** 置顶预览台右侧副岛小圆球外圈实时进度环渲染层（1:1 对应 SDK Satellite.progress 方案 A）。 */
    private static final class SatelliteRingView extends View {
        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF arcBounds = new RectF();
        private final float insetPx;
        private float fraction = 0f;
        private int accentColor = 0xFF60A5FA;

        SatelliteRingView(Context c) {
            super(c);
            float density = c.getResources().getDisplayMetrics().density;
            float strokePx = Math.max(2f, 2.1f * density);
            this.insetPx = strokePx * 0.5f + 1.35f * density;
            trackPaint.setStyle(Paint.Style.STROKE);
            trackPaint.setStrokeWidth(strokePx);
            trackPaint.setColor(0x29FFFFFF);

            arcPaint.setStyle(Paint.Style.STROKE);
            arcPaint.setStrokeWidth(strokePx);
            arcPaint.setStrokeCap(Paint.Cap.ROUND);
            arcPaint.setColor(accentColor);
        }

        void setRingState(float frac, int color) {
            float clean = (frac <= 0f || Float.isNaN(frac)) ? 0f : Math.min(1f, frac);
            if (Math.abs(clean - this.fraction) > 0.001f || color != this.accentColor) {
                this.fraction = clean;
                this.accentColor = color;
                arcPaint.setColor(color);
                invalidate();
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (fraction <= 0f) return;
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;
            arcBounds.set(insetPx, insetPx, w - insetPx, h - insetPx);
            canvas.drawOval(arcBounds, trackPaint);
            canvas.drawArc(arcBounds, -90f, 360f * fraction, false, arcPaint);
        }
    }

    private View buildStageTile(String labelStr, String valStr, float valSp, TextView[] outValueHolder) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setPadding(dp(10.5f), dp(8.5f), dp(10.5f), dp(8.5f));
        tile.setBackground(ui.roundRing(0x16FFFFFF, dp(15), Math.max(1, dp(0.7f)), 0x12FFFFFF));

        TextView k = ui.text(this, labelStr, 10.5f, 0xA6E2E8F5, false);
        k.setSingleLine(true);
        tile.addView(k);

        TextView v = ui.text(this, valStr, valSp, 0xFFFFFFFF, true);
        v.setSingleLine(true);
        if (Build.VERSION.SDK_INT >= 21) {
            v.setFontFeatureSettings("tnum");
        }
        v.setPadding(0, dp(2f), 0, 0);
        tile.addView(v);
        if (outValueHolder != null && outValueHolder.length > 0) {
            outValueHolder[0] = v;
        }
        return tile;
    }
}
