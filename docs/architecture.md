# 架构总览

> 业务与平台入口使用 Java。主界面、更新日志、设置、教务原生展示、评价、诊断、账号、扫码、设备和授权在原有 Activity 内使用 Kotlin 与 Compose。默认用 Gradle 的 `:core` 与 `:app` 编译。Python 保留发布辅助、验证和旧构建回退入口。见 [构建与发布](build-and-release.md)。

## 一句话

单 APK。平台无关规则由 `core` 实现，校园业务从手机直连学校与平台官方接口。独立的使用统计由 Kotlin 模块、支付宝云函数和本机看板组成。Gradle 编译四种构建形态，签名脚本只处理正式和 Beta 发行候选，继续使用原发行证书。

## 分层

```
┌─────────────────────────────────────────────────────────┐
│ client/android  (Java / Kotlin / Compose)                    │
│   Activity / Page / View / 主题 / 平台 SDK 适配           │
│   TimetableActivity, EduClient, LifeDeviceApi, UpdateCheck │
└───────────────┬─────────────────────────────────────────┘
                │ 纯 Java 调用，无 Android 依赖
┌───────────────▼─────────────────────────────────────────┐
│ client/core  (Java)                       │
│   会话 / 协议解析 / 状态机 / 导航 / 课程模型 / 决策规则     │
│   MainNavigator, Course, RefreshDecision, TrustedUrlPolicy│
│   UseSession, PendingUse, UpdateManifest, 4_000_000 上限  │
└───────────────┬─────────────────────────────────────────┘
                │ javac --release 8 → JVM 断言 (CoreTests)
┌───────────────▼─────────────────────────────────────────┐
│ scripts/*.py                                             │
│   Gradle 默认，Python 支持签名、验证、发布和应急构建  │
└─────────────────────────────────────────────────────────┘

```

- `client/core` 不 import Android 类，可单独在 JVM 上编译测试（`scripts/test_core.py`）。
- `client/android` 持有 Activity、View、平台 API；需要把规则下沉时加入 `core` 并补断言，不在 Activity 里堆业务状态。
- 更新日志的 Compose 内容位于 `client/android/src-kotlin`。原 `ChangelogActivity` 继续接收入口和返回事件，页面独立持有 Compose 的生命周期与保存状态，读取原 `AppChangelog`、`Theme` 和 `UiTokens`。
- K2 的四个 Activity 通过 `SettingsPage` 接入共用的 Compose 生命周期宿主。渠道、预览更新、主题偏好、数据清除与确认由原 Java 入口处理。Compose 订阅界面刷新，首次启动仍调用原 `NoticeDialog`。
- 主界面复用同一个 Compose 生命周期宿主。`TimetableActivity` 和 `MainNavigator` 持有周次、导航与返回状态，Compose 保存各 Tab 的滚动位置。课表详情、编辑、导入导出和备份通过原 Java 对话框执行，共用 `TimetableStore` 与桌面组件更新路径。
- 主界面首次进入或从保存状态重建时直接显示。真正切换 Tab 才播放过渡，课表内的横向拖动由周次组件处理。
- K4 的 Compose 页面通过 `K4Page` 读取加载、提示与业务结果。教务请求和评价写入由原 Activity 管理，保留会话、请求代次、确认和回读。诊断页面继续从 `Diag` 读取已脱敏记录，通过原确认与系统文件选择器执行清空、复制或导出。
- `K5Page` 在现有账号、扫码、设备和授权 Activity 中提供 Compose 布局。Compose 读取显示状态并调用原操作监听器。相机 Surface、敏感表单输入和系统确认仍由原组件处理。
- `CampusTheme` 按有效调色板复用 Material 3 配色。`CampusCard` 为教务、评价、诊断及 K5 页面共用；K4 操作栏在窄屏和大字体下换行。
- 诊断日志另分三层：`core/DiagRedact`（字段白名单与脱敏）、`core/DiagEvent` / `DiagCatalog`（行格式与文案）、
  `android/Diag`（开关、崩溃兜底、写盘）与 `android/DiagFiles`（轮转）。规则在 core 里由 JVM 断言锁住，
  存储与页面在 android 里。详见 [`diagnostics.md`](diagnostics.md)。
- `client/fieldtest` 是用水控制代码的独立 source set。Python 正式与 Beta 启用 `--field-water`，Gradle 对应 `campusRelease` 与 `campusBeta`。只读形态排除该源码集，产物检查确认边界。

## 数据流（不公开请求细节）

```
用户 → 原生 View → core 规则/协议 → HTTPS 官方接口（教务 / 慧生活 / 趣智校园）
                              └→ 支付 SDK（支付宝收银台 / 免密）
凭据 → AccountVault / LifeSessionVault / EduVault → Android Keystore + AES-256-GCM → 应用私有目录
更新 → 更新渠道（WorkBuddy 默认 / GitHub / Gitee 可选，更多页选）→ 对应 update.json（正式）/ beta.json（预览，开关打开时才读）→ UpdateManifest 校验 → 各渠道候选按 versionCode 取大 → 下载 → 字节数+SHA-256+包身份校验 → 用户点安装
诊断 → Diag.event（白名单字段）→ 队列 → files/diag/*.log（256 KB × 4，7 天）→ 诊断页 / 导出 / 故障报告
```

平台接口只写架构约束，具体域名/路径与请求头实现在源码里查；接口分类见 [`data-interfaces.md`](data-interfaces.md)，安全约束见 [`security.md`](security.md)。

## 关键不变量（改动时不要破坏）

- **业务直连**：教务、课表、支付和用水不通过统计服务。使用统计只处理随机安装标识、应用版本与渠道、启动计数和时间，采用独立的网络与存储边界，见 [使用统计](usage-statistics.md)。
- **凭据本地加密**：密钥由 Keystore 保护；教务密码只在查询过程中提交给学校，不落盘。
- **支付不碰凭据**：充值走支付宝官方收银台；用水控制仅 field-test source set 存在。
- **不盲重试**：扣费/设备控制请求超时进「待核实」，先查服务端订单状态。
- **覆盖安装**：包名 `io.qzxy.lite.preview` 与签名身份保持稳定，versionCode 单调递增。
- **版本命名**：正式版 `X.Y.Z`，预览版 `X.Y.Z-beta.N`（N 从 1 起），四段 `X.Y.Z.W` 只对旧清单与已安装包只读兼容；新旧只比 `versionCode`，正式版必须能覆盖此前的 Beta。
- **测试先行**：core 规则改动先补 `CoreTests`；UI 结构改动先补 `scripts/test_ui_contract.py`；WebView 改动先补 `scripts/test_webview_policy.py`。
- **发布闸门**：`scripts/test_secrets.py` 在打包前无条件运行、打包后复查产物（dex / assets / native 库），扫描不通过就不出包；
  它守的是「仓库里不出现签名盐与凭据」，不是业务正确性，所以不与上面几条等同对待。

## 文档归属表（Git Diff 提示映射依据）

| 改动路径 | 需检查的文档 |
| :-- | :-- |
| `client/core/**` | `architecture.md`、`modules.md`、`data-interfaces.md` |
| `client/android/**` | `modules.md`、`ui-navigation.md`、`data-interfaces.md` |
| `**/Diag*.java`、`**/Diag*Activity.java` | `diagnostics.md`、`security.md` |
| `client/fieldtest/**`、`AndroidManifest.xml` | `modules.md`、`security.md` |
| `LICENSE`、`client/THIRD_PARTY.md`、`client/android/res/raw/*_license.txt` | `licensing.md`、`build-and-release.md` |
| `scripts/build_preview.py`、`scripts/*.py` | `build-and-release.md`、`known-issues.md` |
| `delivery/update/**` | `build-and-release.md`、`CHANGELOG.md` |
| 任何行为变更 | `CHANGELOG.md`（未发布段） |

提示机制实现见 `scripts/check_doc_sync.py`；约定见仓库根 `AGENTS.md`。

## 相关文档

[模块清单](modules.md) · [诊断日志](diagnostics.md) · [构建与发布](build-and-release.md) · [安全约束](security.md) · [UI 与导航](ui-navigation.md) · [数据接口](data-interfaces.md) · [开源许可](licensing.md) · [已知问题](known-issues.md) · [Agent 交接](agent-handoff.md)
