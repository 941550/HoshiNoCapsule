# Hoshi no Capsule

[![Release](https://img.shields.io/badge/Release-v40-4C6DF7?style=flat-square)](https://github.com/941550/HoshiNoCapsule/releases)
[![LSPosed](https://img.shields.io/badge/LSPosed-API%20102-7C3AED?style=flat-square)](#安装与使用)
[![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026--36)-0284C7?style=flat-square)](#安装与使用)
[![Privacy](https://img.shields.io/badge/Telemetry-Zero%20(纯净无统计)-2E9E5B?style=flat-square)](#隐私与联网说明)

**Hoshi no Capsule** 是一款专为 **FlClash** 与 **星河岛（AstraIsland / 星流）** 打造的超轻量 LSPosed 模块（安装包仅约 `307 KB`）。它无需修改或重签名 FlClash 安装包，即可将 FlClash 前台通知中的实时上传 / 下载网速无缝投送上星河岛状态栏胶囊与展开大卡片，支持多款极光玻璃矢量图标随主题色同步换肤、展开卡片整卡宽度绝对居中与 `50.00%` 水平位置无极拖动微调、跨进程静默暂停代理、原生退场动效以及息屏零唤醒省电休眠。

## 核心特性

- **状态栏胶囊三模式 & 居中挖孔平衡**：支持在「下载速率」「上传 + 下载速率」「上传速率」三种模式间即时切换；双速率模式下自动以 `U+2007` 等宽数字空格平衡左右宽度，贴合居中挖孔屏对称视觉。
- **双展开大卡片排版 & 整卡宽度绝对居中 + `50.00%` 位置拖动条**：
  - **紧凑单行（`GenericCard`）**：清爽展示当前配置名、实时上下行速率与主题色高亮暂停按钮。
  - **详情仪表盘（`DetailsCard`）**：实时展示代理运行时长，支持「全部显示（上传 · 下载 · CPU · 内存）」与「上传 + 下载」双栏大字模式二选一，配备底部通栏单键暂停按钮。
  - **整卡宽度绝对居中 & `50.00%` 左右位置拖动条**：按整张展开卡片总宽度几何中心（默认 `50.00%`）对齐标题与副标题，不受左右图标与按钮宽度差干扰，并支持 `0.00%–100.00%` 双位小数无极拖动、`− / +` 亚像素步进微调与一键重置。
- **极光玻璃矢量徽章 & 胶囊卡片同步换肤**：内置纯代码自绘的磨砂极光玻璃 **「星轨脉冲」**、**「极光双流」**、**「星芒灵猫」**、**「跃迁星漩」** 4 款高清矢量徽章以及 **「应用图标」**（共 5 款），并在设置页内嵌实时星河岛联动预览台与可视化画廊卡片；顶部状态栏收起态胶囊（含副胶囊小圆球）与展开大卡片默认同步换肤，并与 **星河蓝 / 星云紫 / 极光青 / 樱花粉** 4 套主题色实时联动。
- **杀后台防幽灵胶囊 & 丝滑 `Outro` 退场动效**：`Service.onDestroy` 生命周期兜底配合亮屏动态 `setStaleAt` 超时保护，强杀 FlClash 后自动回收残留胶囊；关闭代理时调用星河岛原生 `Outro` 丝滑呈现「已暂停」收尾动画。
- **常驻 `SystemUI` 冷启动零丢包配置同步**：在未启动 FlClash 时修改模块设置，常驻 `SystemUI` 会自动持久化中转最新外观配置，下次 FlClash 冷启动首帧即刻对齐最新样式。
- **息屏零唤醒 & 入口级零分配短路省电**：监听系统亮灭屏广播，息屏前自动解除超时并进入零唤醒深度休眠，亮屏瞬时恢复；亮屏网速静止时在 `onForeground` 入口直接短路跳过线程池派发，待机近乎零 CPU 开销。
- **双风格界面 & 守护式 Root 静默云更新**：内置浅色 / 深色 / 跟随系统与 Miux（大圆角）/ COUI（紧凑）两套桌面与弹窗视觉体系；支持 SHA-256 完整性校验的脱离进程式 Root 静默覆盖自更新与一键双进程快捷重启。

## 安装与使用

### 环境要求

- Android 8.0 及以上系统（API 26+，已完整适配至 Android 16 / API 36）
- 已激活 **LSPosed** 框架（支持 `libxposed API 102`）
- 已安装 **星流**（`com.astraflow.tool`，星河岛宿主）与 **FlClash**（`com.follow.clash`）

### 快速上手

1. 前往 [Releases 页面](https://github.com/941550/HoshiNoCapsule/releases) 下载最新 `HoshiNoCapsule-40.apk` 并安装。
2. 打开 **LSPosed 管理器**，启用 **Hoshi no Capsule**，作用域勾选：
   - **系统界面**（`com.android.systemui`）
   - **FlClash**（`com.follow.clash`）
3. 打开桌面上的 **Hoshi no Capsule**，点击左上角**快捷重启**按钮一键重启系统界面与 FlClash。
4. 在 FlClash 中开启代理，顶部星河岛胶囊即可实时显示上下行网速；进入模块右上角「设置」可随时切换卡片样式、图标、整卡居中位置与配色，即时生效无需重启。

## 隐私与联网说明

- **后台 Hook 100% 纯本地运行**：注入 `SystemUI` 与 `FlClash` 的代码仅通过本地系统广播与星河岛本地 Binder IPC 通信，**绝不发起任何网络请求**。
- **零统计上报**：模块不含任何遥测、分析或第三方统计代码；全包唯一联网逻辑为 `UpdateChecker.java`（仅在打开模块桌面主页检查新版本或用户手动点击「下载并安装」更新包时请求云更新清单与二进制安装包，并强制校验 SHA-256）。

## 工作原理与目录结构

| 路径 | 说明 |
| --- | --- |
| `src/com/hoshinocapsule/IslandModule.java` | LSPosed 模块入口（libxposed API 102），统一维护常量与版本号 |
| `src/com/hoshinocapsule/SysUiHook.java` | `SystemUI` 进程：无损放行星河岛投送权限、代发后台静默暂停动作，并常驻缓存中转最新外观配置 |
| `src/com/hoshinocapsule/FlClashHook.java` | `FlClash` 进程：精准追踪前台通知服务启动、停止与 `onDestroy` 销毁兜底 |
| `src/com/hoshinocapsule/Bridge.java` | 星河岛会话投送、胶囊与双卡片统一换肤、整卡宽度绝对居中与百分比定位、超时防残留、`Outro` 退场动效、息屏休眠与入口短路省电 |
| `src/com/hoshinocapsule/MainActivity.java` | 模块桌面首页：双进程实时状态检测、一键快捷重启与守护式云更新交互 |
| `src/com/hoshinocapsule/SettingsActivity.java` | 模块设置页：卡片样式、仪表盘显示项、实时预览台与图标画廊、整卡居中与 `50.00%` 位置拖动条、速率模式与主题风格 |
| `src/com/hoshinocapsule/Ui.java` / `Icons.java` | 统一主题配色系统、圆角对话框组件库、顶栏细线条矢量图标与星河岛极光玻璃徽章绘制 |
| `src/com/hoshinocapsule/UpdateChecker.java` | 安全云更新：JSON 清单解析、SHA-256 校验与 `nohup` 脱离进程式 Root `pm install -S` 自更新 |
| `make_res.py` / `pack_apk.py` / `r8-rules.pro` | 零 Gradle 纯净构建链：自动生成多分辨率图标、`resources.arsc`、二进制 AXML 清单与 R8 规则 |
| `worker.js` / `publish.py` | Cloudflare Worker 云更新服务端脚本与命令行发布工具 |

## 从源码编译

仓库已内置完整的零 Gradle 编译与签名工具链，只需本机装有 **JDK 11+** 与 **Python 3**，无需安装 Android Studio 或庞大的 Android SDK，一行命令即可编译并生成 v2/v3 签名安装包：

```bash
bash build.sh
# 编译产物：HoshiNoCapsule-40.apk
```

## 近期更新日志

- **v40**：展开大卡片文字升级为按整张卡片总宽度绝对居中（消除左右图标与按钮宽度差偏移及详情仪表盘右侧虚占偏移），并新增带 `50.00%` 双位小数显示、`− / +` 微调与一键重置的「文字左右位置」无极拖动条，预览台与真实星河岛实时联动。
- **v39**：新增「星芒灵猫」与「跃迁星漩」两款极光玻璃矢量图标（共 5 款可选）；设置页全新内嵌「星河岛实时联动预览台 + 可视化图标画廊卡片」，所见即所得。
- **v38**：新增杀后台防「幽灵胶囊」自动回收机制（`Service.onDestroy` 兜底 + 亮屏动态 `setStaleAt` 超时保护）；关闭代理新增星河岛原生 `Outro`「已暂停」丝滑退场提示；新增常驻 `SystemUI` 配置中转实现 FlClash 冷启动零丢包样式同步；优化 `onForeground` 入口零分配短路省电，并将 4 套主题色同步覆盖至「紧凑单行」卡片。
- **v37**：彻底移除匿名使用统计模块及相关联网代码（全模块仅保留云更新一项联网功能）；顶部状态栏收起态胶囊（含副胶囊小圆球）与展开大卡片改为默认同步换肤所选三款图标，并精简移除设置页冗余图标开关。
- **v36**：新增息屏零唤醒休眠省电机制（锁屏期间自动暂停跨进程投送与采样，亮屏瞬时恢复）；优化展开卡片全字段空闲 IPC 去重与单线程 `Paint` 复用。
- **v35**：修复云更新下载进度弹窗闪退问题，升级后台守护式 Root 静默自更新（覆盖安装后自动重新拉起新版界面提示重启生效）。
- **v34**：修复展开卡片「应用图标」模式切换问题，并将「星轨脉冲 / 极光双流 / 应用图标」扩展为紧凑单行与详情仪表盘双样式通用。
- **v33**：重绘磨砂极光玻璃质感「星轨脉冲」与「极光双流」高清矢量徽章（随主题色实时变色）；精简仪表盘显示内容为「全部显示」与「上传 + 下载」。
- **v32**：新增「详情仪表盘」展开大卡片样式与「展开卡片文字居中」开关。
- **v30**：新增状态栏胶囊速率显示模式三选一，点选即时同步无需重启。

## 作者

- **歪包喵**
