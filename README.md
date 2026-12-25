# Hoshi no Capsule

[![Release](https://img.shields.io/badge/Release-v55-4C6DF7?style=flat-square)](https://github.com/941550/HoshiNoCapsule/releases)
[![LSPosed](https://img.shields.io/badge/LSPosed-API%20102-7C3AED?style=flat-square)](#安装与使用)
[![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026--36)-0284C7?style=flat-square)](#安装与使用)
[![Offline](https://img.shields.io/badge/Network%20%26%20Permissions-Zero%20(零权限纯离线)-2E9E5B?style=flat-square)](#隐私与零权限说明)

**Hoshi no Capsule** 是一款面向 **FlClash** 与 **星河岛（AstraIsland / 星流）** 的轻量 LSPosed 模块。无需修改或重签名 FlClash 安装包，即可将前台通知中的实时上下行网速推送到星河岛状态栏胶囊与展开卡片。支持 11 款可选徽章、状态栏胶囊三种显示模式与高速变色、右侧副岛网速进度环、三套展开卡片样式、文字水平位置微调、后台暂停代理以及息屏暂停更新。

## 主要功能

- **状态栏胶囊与副岛进度环**：支持「下载速率」「上传 + 下载速率」「上传速率」三种模式；双速率模式提供「挖孔对称居中」与「紧凑贴边」两种对齐方式，速率达到 `≥ 1.0 MB/s` 时高亮主题色；退居右侧副岛时可按实时网速点亮外圈进度环（闲置自动隐藏，可在设置中开关）。
- **三套展开卡片与位置微调**：
  - **紧凑单行（`GenericCard`）**：显示当前节点名、实时上下行速率与暂停按钮。
  - **详情仪表盘（`DetailsCard`）**：显示运行时长，支持「全部显示（上传 · 下载 · CPU · 内存）」或「上传 + 下载」，配底部通栏暂停按钮。
  - **双栏大字卡（`MirrorCard`）**：左中右三列大字显示上传速率、节点名与下载速率（可选显示 CPU · 内存底注），浅色模式下也易于阅读。
  - **整卡居中与水平调节**：支持按整卡宽度居中对齐标题，提供 `0.00%–100.00%` 位置滑块与 `‹ / ›` 步进微调。
- **11 款徽章与 4 套主题色**：内置「云鹤衔星」「九尾星狐」「沧溟云龙」「琉璃灵蝶」「金鸾流火」5 款珐琅风徽章、「星轨脉冲」「星芒灵猫」「跃迁星漩」「花火狐面」「幻星团子」5 款随主题色变色的矢量徽章及 FlClash 原生图标，支持滑动切换与大图查看；提供星河蓝、星云紫、极光青、樱花粉 4 套配色及 Miux / COUI 两种圆角风格。
- **免应用列表权限直连**：由 `SystemUI` 核验星流宿主协议状态，即使禁止 FlClash 读取应用列表、开启空白通行证或用 HMA 隐藏星流，也能正常连接上岛。
- **低占用与息屏休眠**：息屏期间停止跨进程推送与采样，网速静止时自动拉长保活间隔，模块退回后台后自动清空界面位图缓存。
- **零权限纯本地运行**：不申请 `INTERNET`、`REQUEST_INSTALL_PACKAGES` 等任何权限，不含联网请求或统计代码。

## 安装与使用

### 环境要求

- Android 8.0 及以上（API 26–36）
- 已激活 **LSPosed** 框架（`libxposed API 102`）
- 已安装 **星流**（`com.astraflow.tool`）与 **FlClash**（`com.follow.clash`）

### 快速上手

1. 在 [Releases 页面](https://github.com/941550/HoshiNoCapsule/releases) 下载并安装 `HoshiNoCapsule-55.apk`。
2. 在 **LSPosed 管理器** 中启用模块，作用域勾选 **系统界面**（`com.android.systemui`）与 **FlClash**（`com.follow.clash`）。
3. 打开 **Hoshi no Capsule**，点击 **快捷重启** 重启系统界面与 FlClash。
4. 在 FlClash 开启代理即可上岛；进入模块「设置」可调整徽章、排版与配色，修改实时生效。

## 隐私与安全说明

- **零权限声明**：`AndroidManifest.xml` 不声明任何权限。
- **跨进程广播校验**：亮灭屏与字号配置广播使用 `RECEIVER_NOT_EXPORTED` 非导出接收器；模块、`SystemUI` 与 `FlClash` 之间的定向广播通过 `IpcAuth` 校验系统 `PendingIntent` 创建者包名与 UID 白名单。

## 目录结构

| 路径 | 说明 |
| --- | --- |
| `src/com/hoshinocapsule/IslandModule.java` | LSPosed 模块入口（libxposed API 102）与常量定义 |
| `src/com/hoshinocapsule/IpcAuth.java` | 跨进程广播发送方包名与 UID 校验 |
| `src/com/hoshinocapsule/SysUiHook.java` | `SystemUI` 进程：投送权限放行、暂停转发与配置缓存 |
| `src/com/hoshinocapsule/FlClashHook.java` | `FlClash` 进程：前台通知服务启动、更新与停止监听 |
| `src/com/hoshinocapsule/Bridge.java` | 星河岛会话投送、宽度平衡、副岛进度环与息屏休眠 |
| `src/com/hoshinocapsule/MainActivity.java` | 模块首页：实时速率、进程状态与快捷操作 |
| `src/com/hoshinocapsule/SettingsActivity.java` | 模块设置页：实时预览台、徽章选择、排版配置与更新日志 |
| `src/com/hoshinocapsule/Ui.java` / `Icons.java` | 界面组件、主题配色与徽章绘制/缓存管理 |
| `make_res.py` / `pack_apk.py` / `r8-rules.pro` | 无 Gradle 本地编译打包脚本与 R8 规则 |

## 从源码编译

只需本机装有 **JDK 11+** 与 **Python 3**，无需 Android Studio 或 Android SDK：

```bash
bash build.sh
# 输出：HoshiNoCapsule-55.apk
```

## 更新日志

- **v55**：修复禁止 FlClash 读取应用列表、开启空白通行证或用 HMA 隐藏星流后误报「未装星流」的问题；减少后台内存采样开销与静止心跳唤醒，退后台自动释放徽章缓存。
- **v54**：新增退居右侧副岛时的外圈网速进度环及开关（闲置自动隐藏）；FlClash 后台改为单张 `128×128` 徽章缓存；桌面图标改用 WebP，缩减安装包体积；背景动画静止 15 秒自动休眠。
- **v53**：将亮灭屏等系统广播改为非导出接收器；模块、`SystemUI` 与 `FlClash` 之间的广播交互增加发送方包名与 UID 校验。
- **v52**：移除在线更新相关代码与全部权限声明，改为纯本地离线运行。
- **v51**：修复徽章转盘两侧渐变色差与滑动中切换外观偶发回跳的问题；调整系统字体或显示大小后自动重算胶囊与卡片文字居中位置。
- **v50**：徽章选择改为横向滑动转盘，支持长按看大图，新增云鹤、星狐、云龙、灵蝶、金鸾 5 款徽章；修复锁屏偶发掉岛问题，支持星流重启后自动重连。
- **v49**：修复双栏大字卡因宿主模板限制不显示实时网速的问题，改为左中右三列显示上传、节点名与下载速率。
- **v48**：新增双栏大字卡展开样式，改善浅色模式下文字偏暗的问题；双速率胶囊新增「紧凑贴边」对齐选项；省电模式下自动暂停背景动画。
- **v47**：设置页预览台支持点击展开/收起并接入 FlClash 实时网速；新增花火狐面、幻星团子两款徽章。
- **v45**：水平位置重置增加确认弹窗，并将 `‹ / ›` 微调键改为右侧独立按钮，减少误触。
- **v44**：修复切换深浅模式、圆角风格与主题色时页面跳回顶部和闪屏的问题。
- **v43**：重做首页与设置页玻璃卡片布局，使用帮助与更新日志改为折叠列表。
- **v42**：优化双速率胶囊左右宽度平衡，网速达 `1 MB/s` 时高亮主题色；位置滑块增加中线吸附震动与长按步进。
- **v41**：设置项改为单行弹出菜单，重做文字位置拖动条样式。
- **v40**：展开卡片标题改为按整卡宽度居中，支持 `0%–100%` 水平位置调节。
- **v39**：新增星芒灵猫、跃迁星漩图标，设置页加入实时预览区域。
- **v38**：强杀 FlClash 后超时自动清理残留胶囊；关闭代理时显示「已暂停」收起动画；支持 `SystemUI` 缓存外观配置。

## 作者

- **歪包喵**
