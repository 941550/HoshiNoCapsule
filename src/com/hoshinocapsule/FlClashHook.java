package com.hoshinocapsule;

import android.app.Application;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.Service;
import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicBoolean;

/** FlClash 进程：获取 Application 上下文，并精确跟踪前台通知服务的启动、notify 刷新、停止与销毁兜底。 */
final class FlClashHook {
    private static final AtomicBoolean INSTALLED = new AtomicBoolean(false);

    private FlClashHook() {}

    static void install(final XposedModule module, final ClassLoader classLoader) {
        if (!INSTALLED.compareAndSet(false, true)) {
            return;
        }
        try {
            Method current = Class.forName("android.app.ActivityThread", false, classLoader)
                    .getDeclaredMethod("currentApplication");
            current.setAccessible(true);
            Object app = current.invoke(null);
            if (app instanceof Application) {
                Bridge.init((Application) app, module);
                module.log(4, IslandModule.TAG, "init via currentApplication");
            }
        } catch (Throwable t) {
            module.log(5, IslandModule.TAG, "currentApplication: " + t);
        }

        try {
            Method m = Class.forName("android.app.Instrumentation", false, classLoader)
                    .getDeclaredMethod("callApplicationOnCreate", Application.class);
            module.hook(m)
                    .setId("hoshinocapsule_callApplicationOnCreate")
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        Object result = chain.proceed();
                        try {
                            Object arg = chain.getArg(0);
                            if (arg instanceof Application) {
                                Bridge.init((Application) arg, module);
                            }
                        } catch (Throwable t) {
                            module.log(6, IslandModule.TAG, "callApplicationOnCreate err", t);
                        }
                        return result;
                    });
            module.log(4, IslandModule.TAG, "hooked callApplicationOnCreate");
        } catch (Throwable t) {
            module.log(6, IslandModule.TAG, "hook callApplicationOnCreate failed", t);
        }

        // Service.startForeground(int, Notification) / (int, Notification, int)
        try {
            int n = 0;
            for (Method method : Service.class.getDeclaredMethods()) {
                if (!"startForeground".equals(method.getName())) continue;
                Class<?>[] types = method.getParameterTypes();
                if (types.length < 2 || types[0] != int.class || types[1] != Notification.class) continue;
                module.hook(method)
                        .setId("hoshinocapsule_startForeground_" + types.length)
                        .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                        .intercept(chain -> {
                            Object result = chain.proceed();
                            try {
                                Bridge.onForeground(
                                        chain.getThisObject(),
                                        (Integer) chain.getArg(0),
                                        (Notification) chain.getArg(1));
                            } catch (Throwable t) {
                                module.log(6, IslandModule.TAG, "onForeground err", t);
                            }
                            return result;
                        });
                n++;
            }
            module.log(4, IslandModule.TAG, "hooked startForeground x" + n);
        } catch (Throwable t) {
            module.log(6, IslandModule.TAG, "hook startForeground failed", t);
        }

        // 前瞻兼容兜底：若后续版本 FlClash 改用 NotificationManager.notify 刷新活跃前台通知网速，无缝衔接更新
        try {
            Method notifyMethod = NotificationManager.class.getDeclaredMethod(
                    "notify", String.class, int.class, Notification.class);
            module.hook(notifyMethod)
                    .setId("hoshinocapsule_nm_notify")
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        Object result = chain.proceed();
                        try {
                            Object tagArg = chain.getArg(0);
                            Object idArg = chain.getArg(1);
                            Object notifArg = chain.getArg(2);
                            if (idArg instanceof Integer && notifArg instanceof Notification) {
                                String tagStr = (tagArg instanceof String) ? (String) tagArg : null;
                                Bridge.onNotificationPosted(tagStr, (Integer) idArg, (Notification) notifArg);
                            }
                        } catch (Throwable t) {
                            module.log(6, IslandModule.TAG, "nm notify err", t);
                        }
                        return result;
                    });
            module.log(4, IslandModule.TAG, "hooked NotificationManager.notify");
        } catch (Throwable t) {
            module.log(5, IslandModule.TAG, "hook NotificationManager.notify failed: " + t);
        }

        // 仅在真正移除通知、停止或销毁当前前台服务实例时结束胶囊（含 onDestroy 兜底，防异常退场残留幽灵胶囊）
        for (Method method : Service.class.getDeclaredMethods()) {
            final String name = method.getName();
            if (!"stopForeground".equals(name)
                    && !"stopSelf".equals(name)
                    && !"stopSelfResult".equals(name)
                    && !"onDestroy".equals(name)) {
                continue;
            }
            final Class<?>[] types = method.getParameterTypes();
            try {
                module.hook(method)
                        .setId("hoshinocapsule_service_stop_" + name + "_" + types.length)
                        .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                        .intercept(chain -> {
                            Object result = chain.proceed();
                            try {
                                Object self = chain.getThisObject();
                                if (!Bridge.isForegroundService(self)) {
                                    return result;
                                }
                                if ("stopForeground".equals(name) && types.length == 1) {
                                    Object arg0 = chain.getArg(0);
                                    if (arg0 instanceof Boolean && !((Boolean) arg0)) {
                                        return result;
                                    }
                                    if (arg0 instanceof Integer
                                            && (((Integer) arg0) & Service.STOP_FOREGROUND_REMOVE) == 0) {
                                        return result;
                                    }
                                }
                                Bridge.onStopForeground(self, name);
                            } catch (Throwable t) {
                                module.log(6, IslandModule.TAG, "onStopForeground err", t);
                            }
                            return result;
                        });
            } catch (Throwable t) {
                module.log(6, IslandModule.TAG, "hook " + name + " failed", t);
            }
        }
    }
}
