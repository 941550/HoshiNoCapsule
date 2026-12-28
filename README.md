# Hoshi no Capsule

[![Release](https://img.shields.io/badge/Release-v61-4C6DF7?style=flat-square)](https://github.com/941550/HoshiNoCapsule/releases)
[![LSPosed](https://img.shields.io/badge/LSPosed-API%20102-7C3AED?style=flat-square)](#安装与使用)
[![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026--36)-0284C7?style=flat-square)](#安装与使用)
[![Offline](https://img.shields.io/badge/Permissions-Zero%20(无权限纯本地)-2E9E5B?style=flat-square)](#权限与许可说明)

**Hoshi no Capsule** 是一个把 **FlClash** 前台通知网速显示到 **星流 · 星河岛（AstraIsland）** 的 LSPosed 模块。无需修改或重签名 FlClash 安装包，启用作用域后即可在状态栏胶囊、副岛和展开卡片上查看实时上下行网速，并支持从卡片直接停止代理。

## 功能说明

- **状态栏胶囊与副岛进度环**：支持「下载速率」「上传 + 下载速率」「上传速率」三种模式；双速率模式可选「挖孔对称居中」或「紧凑贴边」，网速达到 `1.0 MB/s` 时高亮主题色；退至副岛时可按网速显示外圈进度环（闲置自动隐藏，可在设置中关闭）。
- **三种展开卡片**：
  - **紧凑单行（`GenericCard`）**：显示当前节点名、上下行速率与行内停止按钮。
  - **详情仪表盘（`DetailsCard`）**：显示运行时长，可选「全部显示（上传 · 下载 · CPU · 内存）」或「上传 + 下载」，配底部通栏停止按钮。
  - **双栏大字卡（`MirrorCard`）**：左中右三列显示上传速率、节点名与下载速率（可选显示 CPU · 内存）。
- **锁屏显示与外观**：支持设置锁屏显示方式（完整显示 / 仅显示标题 / 锁屏隐藏）；内置 5 款固定配色徽章、5 款随主题色变化的圆形图标以及 FlClash 原生图标；提供 4 套主题色、深浅色切换及 Miux / COUI 两种圆角风格，设置页顶部可实时预览。
- **兼容受限环境与低占用**：由 `SystemUI` 协助核验星流协议版本，禁止 FlClash 读取应用列表、开启空白通行证或用 HMA 隐藏星流时仍可正常连接；亮屏超时自动回收被杀后台的残留胶囊，息屏期间自动解除超时并暂停推送与采样。

## 安装与使用

### 环境要求

- 已激活 **LSPosed**（`libxposed API 102`）
- 已安装支持通信协议 `v8` 的 **星流**（`com.astraflow.tool`，星河岛宿主需 Android 15+）与 **FlClash**（`com.follow.clash`）

### 使用步骤

1. 在 [Releases](https://github.com/941550/HoshiNoCapsule/releases) 下载并安装 `HoshiNoCapsule-61.apk`。
2. 在 **LSPosed** 中启用模块，勾选 **系统界面**（`com.android.systemui`）和 **FlClash**（`com.follow.clash`）。
3. 打开 **Hoshi no Capsule**，点击 **快捷重启** 重启系统界面与 FlClash（未授权 Root 时可直接从弹窗跳转应用详情页手动强行停止）。
4. 在 FlClash 开启代理即可上岛。

### 常见问题

- **首页显示「已连接 / 正在显示网速」，但在 FlClash 里看不到胶囊？**
  星流默认开启了「进入对应应用时隐藏」，位于 FlClash 前台界面时胶囊会自动隐藏，退回桌面或切到其他应用即可看到；也可在星流「显示场景与动效」中关闭该开关。
- **提示「星流中已关闭显示」？**
  打开星流，进入「星河岛 → 外部应用接入」，开启 FlClash 的显示开关即可。
- **更新星流或模块后未上岛？**
  打开模块点击一次「快捷重启」重新加载系统界面与 FlClash 即可恢复。

## 目录结构

| 路径 | 说明 |
| --- | --- |
| `src/com/hoshinocapsule/IslandModule.java` | LSPosed 模块入口与常量 |
| `src/com/hoshinocapsule/IpcAuth.java` | 内部广播发送方包名与 UID 校验（含内存缓存） |
| `src/com/hoshinocapsule/SysUiHook.java` | `SystemUI` 权限放行、停止兜底转发与配置缓存 |
| `src/com/hoshinocapsule/FlClashHook.java` | `FlClash` 前台通知服务与通知取消监听 |
| `src/com/hoshinocapsule/Bridge.java` | 星河岛会话连接、卡片构建与息屏休眠 |
| `src/com/hoshinocapsule/MainActivity.java` | 模块首页：速率、状态检查与快捷重启 |
| `src/com/hoshinocapsule/SettingsActivity.java` | 设置页：预览台、图标选择、排版与日志 |
| `src/com/hoshinocapsule/Ui.java` / `Icons.java` | 界面组件、主题配色与图标绘制 |
| `make_res.py` / `pack_apk.py` / `build.sh` | 本地编译与 APK 打包脚本 |
| `sdk/astraisland-sdk-0.2.0.aar` / `NOTICE.md` | 星河岛公开接入库与版权声明 |

## 从源码编译

需要 **JDK 11+** 与 **Python 3**，无需 Android Studio 或 Android SDK：

```bash
bash build.sh
# 输出：HoshiNoCapsule-61.apk
```

## 权限与许可说明

- `AndroidManifest.xml` 不声明任何权限，不包含任何联网或统计代码。
- 本项目集成的星河岛 SDK（`astraisland-sdk-0.2.0.aar`）受 PolyForm Noncommercial License 1.0.0 约束，仅限非商业用途，详见 [NOTICE.md](NOTICE.md)。

## 更新日志

- **v61**：补齐强杀后台后的胶囊超时清理（`DismissPolicy.afterMillis`）与 `NotificationManager.cancel` 监听；停止按钮改为优先走通知原生 `PendingIntent` 避免抢前台焦点；新增锁屏显示设置与无 Root 跳转应用详情；增加广播 UID 内存缓存并精简安装包体积。
- **v60**：精简应用内界面文案、图标说明与更新日志，补充前台自动隐藏等常见说明及 SDK 版权声明文件 `NOTICE.md`。
- **v59**：移除展开卡片标题前置空格居中与位置滑块，恢复默认左对齐；简化横屏胶囊文字，统一停止按钮样式与「已停止」收起提示。
- **v58**：修复滑隐胶囊后息屏可能提示「信息可能已过时」的问题；补齐重连后的在岛核对与星流「外部应用接入」关闭提示；仪表盘四格网速保留一位小数，同步更新预览台样式。
- **v57**：更新官方 `astraisland-sdk-0.2.0` 接入库，支持通信协议 `v8`。
- **v56**：修复更新星流或限制应用列表读取后一直停在「同步宿主中」的问题；去掉星流版本号重复的 `v` 前缀，细化协议不兼容提示。
- **v55**：解决禁止 FlClash 读取应用列表或使用 HMA 隐藏星流后误报未安装的问题；降低空闲时的后台采样频率。
- **v54**：新增退至副岛时的外圈网速进度环及开关；缩减后台图标缓存与安装包体积。
- **v53**：内部广播增加发送方包名与 UID 校验。
- **v52**：删除在线更新代码与全部权限声明，改为纯本地运行。
- **v50**：新增云鹤、星狐、云龙、灵蝶、金鸾 5 款徽章与横向选择栏，支持星流重启后自动重连。

## 作者

- **歪包喵**
