# Agent 交接

供任意 Agent 接手时快速对齐现状。以**当前代码、Git 记录、实测结果**为准；流程见仓库根 [`../AGENTS.md`](../AGENTS.md)。

> 本文档只记录**现状与结论**。逐轮排查过程、请求形态试验与调试细节属开发期材料，不入公开仓库；需要时从 Git 历史查对应提交。

## 一、现状快照（2026-12-05，2.7.1 正式版）

| 项 | 值 |
| :-- | :-- |
| 技术栈 | Java、Kotlin、Jetpack Compose、Material 3 与 Gradle，保留旧 View 回退与 Python 校验脚本 |
| 使用统计 | 支付宝云独立测试集合已部署。生产端点、完整平台验收和 Beta 条件见 [使用统计](usage-statistics.md) |
| 线上正式版 | **2.9.0 / versionCode 2015**（tag `v2.9.0`，源码 `f6a8fe8`）；GitHub、国内下载站已发布，Gitee 仍为 2.7.1 |
| 发布分支 | `main` |
| 线上最新包 | 2.9.0 正式 APK，20,027,038 B，`sha256 1ab61da6…f02759` |
| 2.7.1 真机验收 | 维护者确认通过 |
| 线上预览 | 国内下载站与 Gitee 为 2.9.1-beta.5（2034）；GitHub 无 `preview` 清单 |
| 核心断言 | 实测见本文第三节；UI 契约 499 锚点、诊断隐私 692 项、WebView 5 处 |
| GitHub 登录 | `gh auth login` 已登录 `shynekoo`（ADMIN，repo scope）；按 AGENTS.md，push / tag / Release 仍需用户逐次确认 |

### 分发现状的三处已知限制

1. **WorkBuddy 下载站**：2027-01-02 已重新发布，提供 2.9.0 正式版与 2.9.1-beta.5 预览清单。
2. **预览清单按渠道各一份**：`beta.json`（WorkBuddy）/ `beta-github.json` / `beta-gitee.json`，仅 `url` 不同。客户端比的是清单里的 `versionCode`，**只传包不传清单等于没发**。
3. **预览通道默认关闭**：用户必须在「更多 → 更新渠道」选定来源并打开「接收预览版更新」，否则读不到预览清单。

## 二、已解决问题的结论（不再复述过程）

| 问题 | 结论 |
| :-- | :-- |
| 学生评价页面在 WebView 里装不起来 | 学校那个页面是**片段页**，依赖菜单壳文档的全局变量与脚本。改为原生列表 + 原生答题页，不再加载网页 |
| 问卷片段读出的题目数远少于实际 | 片段不闭合自身 `<div>`。切片改为按「同类开始标签」的平铺边界，不按嵌套计数 |
| 写端点回「参数异常」 | 请求体必须与学校页面同构：三层身份字段与表级字段都要回填，未作答的题目不发答案字段，多选重复同名字段故走字符串拼装而非 `Map` |
| 提交后界面无反应 | 回话明确成功即生效；回读列表只作旁证与诊断，`UNKNOWN` 不吞掉已确认的成功 |
| 已评条目点开没有当时选的答案 | 已提交行的 HTML 没有表单控件，答案在只读展示节点里。解析器新增只读题型 `SHOWN`，`body()` 永不写它的答案字段 |
| 学生评价卡片点开即缩回 | 折叠结束时写入 `WRAP_CONTENT`（-2）被 `Math.max(0, …)` 钳成 0。高度原样写回，勿再加钳制 |
| 评价列表漏课 | 列表接口会分页，`evaluations()` 按 `totalPage` 循环取页并跨页去重 |
| 更新渠道缺境内分发点 | 增加 Gitee 渠道，公开仓库 `gitee.com/sun-heyue/CampusKit`，两个固定 tag `release` / `preview`；默认仍是 WorkBuddy |
| 同名附件重传后清单不更新 | 必须先传新件、再删旧件；Gitee 删除接口要带 `release_id`，用 `access_token` 查询参数而非 `Authorization` 头 |
| 预览包安装报「解析软件包时出现问题」 | 上传了签名**前**的中间产物。只发 `delivery/科信小助手-<version>.apk`，上传前 `apksigner verify -v` 要看到 `Verifies` |
| 出包缺少用水功能 | 构建必须带 `--field-water`；中间产物已改名 `unsigned-aligned.apk` 防误传 |

架构与安全相关的结论分别在 [`architecture.md`](architecture.md)、[`security.md`](security.md)，不在本文重复。

## 三、验证状态（如实）

**已执行**：见下方命令与计数；`2.6.0` APK 已构建并通过 v2+v3 验签；产物级 DEX 路由边界扫描通过；Gitee 与 GitHub 的清单与 APK 已用匿名链路回读核对。

**`2.6.1-beta.2` 发布核对（2026-12-01）**：国内下载站 `beta.json`、`update.json` 与 APK 直链实测 200，
清单里的 `bytes` / `sha256` 与实际文件一致；GitHub 侧用 API 读到的资产服务端摘要
（`sha256:c51ee3aa…`）与本地逐字节一致，`preview` 的 `beta.json` 摘要（`5355afd3…`）与本地一致；
tag `v2.6.1-beta.2` 指向提交 `af81046`。**本机到 `release-assets.githubusercontent.com` 的 TLS 握手超时
（代理受限），公网 CDN 直链未实测**——这一项要在真机上或正常网络里复核。

**`2.6.1-beta.7` 发布核对（2026-12-02）**：GitHub Release `v2.6.1-beta.7` 的三个附件经 API 回读，
APK 服务端摘要 `sha256:79071e44…b35f4a`、13,807,348 B 与本地签名产物逐字节一致；`preview` 的 `beta.json`
已指向 `2.6.1-beta.7`（1915），摘要 `df44b75f…`；tag 指向提交 `ad3b2b0`。本机代理对 `github.com` 的
release 下载仍返回 502 / `RemoteDisconnected`，公网 CDN 直链未实测，上传后的公共 URL 回读记 UNVERIFIED。
Gitee 缺发布令牌记 DEFERRED；国内下载站仍为 beta.4（该目录绑定的应用属于另一个账号），本轮未改动。

**构建环境注意**：Gradle 构建必须用仓库自带 `tools/gradle-g1-jdk/jdk-17.0.12`。系统 PATH 若指向 JDK 24，
`:core:check` 会在创建 `Test` 任务时报 `Type T not present`，与代码无关。

**`2.7.1-beta.1` 发布核对（2026-12-03）**：三渠道清单均指向 `2.7.1-beta.1`（1959），APK 13,856,500 B、
`sha256 0e2e8c7e…3f76c`。WorkBuddy 站点 `beta.json` 与 APK 直链实测 200（长度一致），`update.json` 仍为
2.7.0；GitHub `preview` 的 `beta.json` 与 APK 经 API 回读一致（公网 CDN 直链本机代理未实测）；Gitee
`preview` 的 `beta.json` 回读一致、APK 直链 200。该版只含隐藏入口与内部细节，更新日志未列入口。

**`2.9.0-beta.1` 发布核对（2026-12-20）**：合并 PR #8（橘猫快跑）、#11 / #12（跳一跳云上微缩校园与黑白棋子）后发布，仅国内渠道。APK 16,619,088 B、`sha256 95811603…2cddf3`，源码提交 `4ceeef7`；WorkBuddy 站点 `beta.json` 与 APK 直链实测 200，长度与 SHA-256 一致，`update.json` 仍为 2.8.0。GitHub / Gitee 未同步。

**`2.9.0-beta.2` 发布核对（2026-12-20）**：今日页新增「橘猫快跑」卡片（内置单文件网页版，`OrangeCatActivity` 全屏 WebView），仅发布国内渠道。APK 20,027,038 B、`sha256 30baad24…96cd53`，源码提交 `81237d6`；WorkBuddy 站点 `beta.json` 与 APK 直链实测 200，长度与 SHA-256 一致，`update.json` 仍为 2.8.0。GitHub / Gitee 未同步。构建时 `games/orange-cat-run/` 的页面与三首背景乐合成 `assets/orange-cat-run/index.html`（约 4.6 MB）。

**`2.9.0-beta.3` 发布核对（2027-01-01）**：橘猫快跑改为横屏触屏体验——`OrangeCatActivity` 在 Manifest 固定 `sensorLandscape`，游戏页竖握时提示旋转、触屏设备横屏全屏，关卡提示与底部「跳跃 / 躺下 / ⚡ 冲刺」均改为可点触屏按钮。APK 20,027,038 B、`sha256 8fcaa9c7…4a1f51`，版本代码 2010，源码提交 `62ee80b`；`gate=passed`、v2/v3 验签通过。仅发布国内渠道：WorkBuddy 站点 `beta.json` 与 APK 直链实测 200，长度与 SHA-256 一致，`update.json` 仍为 2.8.0；GitHub / Gitee 未同步。

**`2.9.0-beta.4` 发布核对（2027-01-01）**：橘猫快跑改为沉浸式全屏（隐藏状态栏与导航栏、去掉根视图 inset 留边、铺满含挖孔区域，`onResume` / 获焦时重新收起系统栏），并默认显示在今日首页课程卡片正下方（旧布局缺该卡片时自动补进一次）。APK 20,027,038 B、`sha256 846d1d1a…ce1dbc`，版本代码 2014，源码提交 `043358d`；`gate=passed`、v2/v3 验签通过。仅发布国内渠道：WorkBuddy 站点 `beta.json` 与 APK 直链实测 200，长度与 SHA-256 一致，`update.json` 仍为 2.8.0；GitHub / Gitee 未同步。

**`2.9.0` 正式版发布核对（2027-01-01）**：2.8.0 之后的首个正式版，包含内置「橘猫快跑」、跳一跳焕新与今日页四列布局等改动。APK 20,027,038 B、`sha256 1ab61da6…f02759`，版本代码 2015，源码提交 `f6a8fe8`，tag `v2.9.0`；`gate=passed`、v2/v3 验签通过。GitHub Release 上传 `campuskit-2.9.0.apk`、`build.json`、`update.json`，服务端资产摘要与本地一致（本机 `releases/latest/download/update.json` 直链网络不通，公网直链未实测）；另补传 v2.8.0 Release 缺失的 `update.json`，修复 GitHub 正式渠道此前 404。国内下载站 `update.json` 与 APK 直链实测 200，长度与 SHA-256 一致；`beta.json` 仍为 2.9.0-beta.4。Gitee 本轮延后，仍为 2.7.1。

**`2.9.1-beta.1` 发布核对（2027-01-02）**：全面换用液态玻璃样式——新增 `LiquidGlass.kt`（页面底色光晕 `liquidBackdrop`、半透明高光描边卡片 `liquidGlass`），今日、课表、设置、成绩、教务与更新日志等页面套用；关闭毛玻璃时退回不透明。APK 20,027,038 B、`sha256 a34a594b…405a2c`，版本代码 2018，源码提交 `e371ac2`；`gate=passed`、v2/v3 验签通过。Gitee 发布 PASS（含远端清单复核）；国内下载站 `beta.json` 与 APK 直链实测 200，下载回读 SHA-256 一致，`update.json` 仍为 2.9.0；GitHub 无 `preview` Release，本轮 DEFERRED。

**`2.9.1-beta.2` 发布核对（2027-01-02）**：液态玻璃升级为 AGSL 着色器——`LiquidGlass.kt` 用 `RuntimeShader` 计算光斑并为卡片边缘做折射与高光（Android 13+，低版本退回纯色/半透明）；新增 `GlassPress.kt`，今日页卡片与设置项按下回弹、指尖光晕与触觉反馈。APK 20,027,038 B、`sha256 7bf2dc04…71a0f`，版本代码 2022，源码提交 `913e7f6`；`gate=passed`、v2/v3 验签通过。Gitee 发布 PASS（含远端清单复核）；国内下载站 `beta.json` 与 APK 直链实测 200，下载回读 SHA-256 一致，`update.json` 仍为 2.9.0；GitHub 无 `preview` Release，本轮 DEFERRED。

**`2.9.1-beta.3` 发布核对（2027-01-02）**：`LiquidGlass.kt` 去掉 v3 的 AGSL 折射着色器，改回彩色光晕底色与半透明高光描边卡片（`glassPress` 按压动效与设置项触觉反馈保留）。APK 20,027,038 B、`sha256 c4b3ac54…2a22a44`，版本代码 2026，源码提交 `bb6a0e2`；`gate=passed`、v2/v3 验签通过。Gitee 发布 PASS（含远端清单复核）；国内下载站 `beta.json` 与 APK 直链实测 200，下载回读 SHA-256 一致，`update.json` 仍为 2.9.0；GitHub 无 `preview` Release，本轮 DEFERRED。

**`2.9.1-beta.4` 发布核对（2027-01-02）**：`ComposeToday.kt` 默认首页改为固定坐标排布（今日课程 4×2，下方缴费、用水、扫码，以及 cap / room / parcel / eval / globe / school / check / score / cat / torch），只保留已注册入口；`DashboardGrid.kt` 拖动中卡片叠加 90% 不透明底色并把卡片阴影改为 0，避免半透明表面透出白块。APK 20,027,038 B、`sha256 cdad8de3…dae348aef`，版本代码 2030，源码提交 `83c895c`；`gate=passed`、v2/v3 验签通过。Gitee 发布 PASS（含远端清单复核）；国内下载站 `beta.json` 与 APK 直链实测 200，下载回读 SHA-256 一致，`update.json` 仍为 2.9.0；GitHub 无 `preview` Release，本轮 DEFERRED。

**`2.9.1-beta.5` 发布核对（2027-01-02）**：`ComposeToday.kt` 今日课程卡分列显示时间与课程信息并突出当前/下一节课，倒计时直接更新；`ComposeMain.kt` 底部标签切换时保持文字大小稳定，跨页点击直接高亮目标页；`GlassPress.kt` 减轻按压缩放。APK 20,027,038 B、`sha256 d357618d…60acbc9b`，版本代码 2034，源码提交 `18ab19f`；`gate=passed`、v2/v3 验签通过。Gitee 发布 PASS（含远端清单复核）；国内下载站 `beta.json` 与 APK 直链实测 200，下载回读 SHA-256 一致，`update.json` 仍为 2.9.0；GitHub 无 `preview` Release，本轮 DEFERRED。

**隐藏汇总页（2026-12-03）**：汇总页不再单独出内部包，随正式 / 预览包一起编译；入口只在账号页底部
版本号连点五次（`StatsGate`），不写进更新日志、发行说明或应用内文案。默认端点为现有统计函数，读取需
本机填写只读令牌（云端 `STATS_READ_SHA256`）。`scripts/build_internal_stats.py` 与 `statsInternal` 开关已删除。

**未执行（不得标记通过）**：

- 真机验收清单 [`real-device-acceptance.md`](real-device-acceptance.md) 全部待勾选；
- 真实支付 / 用水出水、支付宝 SDK 真机回调、MobSF 扫描、签名轮换、旧版覆盖升级；
- **学生评价的提交成功路径**目前只有代码路径与静态证据，未代用户真实提交。

## 四、接手第一步

开始时用 `git status` 确认已有改动并保留它们。**不要**执行 `git checkout .` 或 `git reset --hard`。从下方索引按任务查阅相关章节，再按 [开发工作流](../AGENTS.md#1-开发工作流) 直接执行。收尾集中检查 diff、文档和测试，验证范围见 [测试与 CI](../AGENTS.md#4-测试与-ci)。

Beta 开发任务完成后默认运行 [统一发布入口](build-and-release.md#日常-beta-快速发布)。签名和闸门通过后发布到可用渠道，真机验收在下载后进行。正式版仍须提前完成完整真机验收。

Gradle 默认构建和 Beta 自动化的启用状态见 [G3 验证记录](migration/08-g3-result.md)。Beta.3 真机验收以维护者确认和 [G2.1 记录](migration/07-beta3-acceptance.md) 为依据。

## 五、文档索引

[架构](architecture.md) · [模块](modules.md) · [诊断日志](diagnostics.md) · [构建与发布](build-and-release.md) · [安全约束](security.md) · [UI 与导航](ui-navigation.md) · [数据接口](data-interfaces.md) · [开源许可](licensing.md) · [已知问题](known-issues.md) · [安全审计：网络/SDK](security-audit-network-sdk.md) · [安全审计：支付/用水](security-audit-payment-water.md) · [真机验收](real-device-acceptance.md) · [返回手势](back-gesture.md) · [变更日志](../CHANGELOG.md)
