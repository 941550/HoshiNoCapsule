package com.hoshinocapsule;

import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface;

/** LSPosed 入口：在系统界面放行投送权限并中转配置与静默暂停，在 FlClash 进程里把实时网速投送上星河岛。 */
public class IslandModule extends XposedModule {
    public static final String TAG = "HoshiNoCapsule";
    public static final String PACKAGE = "com.hoshinocapsule";
    public static final String FLCLASH = "com.follow.clash";
    public static final String ASTRAFLOW = "com.astraflow.tool";
    public static final String SYSTEMUI = "com.android.systemui";
    public static final String PERM_PUBLISH =
            "com.astraflow.tool.island.permission.PUBLISH_ACTIVITY";

    public static final String ACTION_STATUS = "com.hoshinocapsule.STATUS";
    public static final String ACTION_QUERY = "com.hoshinocapsule.QUERY";
    public static final String ACTION_CONFIG = "com.hoshinocapsule.CONFIG";
    public static final String ACTION_SYNC_REQ = "com.hoshinocapsule.SYNC_REQ";
    public static final String ACTION_RELAY_STOP = "com.hoshinocapsule.RELAY_STOP";
    public static final String KEY_HOST_PROTO = "host_proto";
    public static final String KEY_HOST_VER = "host_ver";
    public static final String KEY_BRIDGE_VER = "bridge_ver";
    public static final String KEY_LAST_RESULT = "last_result";
    public static final String META_HOST_PROTOCOL = "com.astraisland.HOST_PROTOCOL";

    /** 模块统一版本号（清单与界面共用）。 */
    public static final int VERSION_CODE = 61;
    public static final String VERSION_NAME = "61";

    @Override
    public void onPackageReady(XposedModuleInterface.PackageReadyParam param) {
        if (!param.isFirstPackage()) {
            return;
        }
        String pkg = param.getPackageName();
        if (!SYSTEMUI.equals(pkg) && !FLCLASH.equals(pkg)) {
            return;
        }
        log(4, TAG, "ready pkg=" + pkg + " api=" + getApiVersion()
                + " fw=" + getFrameworkName() + "/" + getFrameworkVersion());
        try {
            if (SYSTEMUI.equals(pkg)) {
                SysUiHook.install(this, param.getClassLoader());
            } else {
                FlClashHook.install(this, param.getClassLoader());
            }
        } catch (Throwable t) {
            log(6, TAG, "install failed pkg=" + pkg, t);
        }
    }
}
