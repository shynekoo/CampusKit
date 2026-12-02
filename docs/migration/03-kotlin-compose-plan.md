# 第二条实施线 · Kotlin 与 Compose

首个 Compose 页面采用离线「更新日志」，随后迁移只读页面、主壳和课表，最后处理账号、写操作及设备交接。复杂度集中在生命周期、跨应用回调及历史状态兼容。K1 基于现有 Gradle 构建及 Beta.3 发行验收实施，[G3 自动化](08-g3-result.md)的剩余工作独立跟进。

## 架构落点

- 继续采用 `:core` 和 `:app`。在 app 的现有包下增加 Kotlin 源目录及 `ui/theme`、按功能分组的 `ui`、按实际需要增加的 `data` 适配代码。页面依赖其状态持有者及少量平台入口，状态持有者通过仓储或窄适配接口调用现有 Java API。规则层依赖方向继续朝 `:core`。由 Activity 或应用级简单工厂组装依赖，等实际跨功能共享需求出现再提取模块。
- 直接复用 `Course`、`CourseJsonMapper`、`TimetableIndex`、`BoardFit`、`MainNavigator`、`RefreshDecision`、`EduEvaluation*`、`TrustedUrlPolicy`、`SnapshotPolicy`、`SessionCipher`、`UpdateManifest`、`UseSession`、`PendingUse` 和诊断脱敏规则。先确认 Java 空值、异常和可变性，通过 Kotlin 适配层把平台类型归一。针对业务上有收益的状态建模才逐个转 Kotlin，并保留原有测试。
- 新的 Compose screen、主题、状态持有者和异步适配用 Kotlin。逐步把 `TimetableActivity` 的界面状态移给 `HomeViewModel`、`ScheduleViewModel` 或只读状态持有者。将 `TimetableStore` 包进课表仓储，将 `EduClient` 包进教务仓储或适配器。保持 `AccountVault`、`EduVault`、`LifeSessionVault`、`PendingUseVault` 和两套交易链的 Java 实现，兼容数据就地读取。简单离线页直接绑定数据，无需每页建立仓储和 ViewModel。
- 可恢复的数据查询采用不可变 `UiState` 与 `StateFlow`，Compose 按生命周期收集。阻塞 I/O 移到有界工作线程，处理过期响应和并发刷新。ViewModel 只保存可序列化、无敏感信息的导航/筛选状态。凭据、支付参数、待核实记录继续由原组件承载，提交与设备控制保持串行、防连点和结果核实。系统跳转从用户意图发起，消费结果与新状态关联，旋转、重组和重新收集都不会重触发。
- Kotlin 2.x 与 `org.jetbrains.kotlin.plugin.compose` 采用相同版本，Compose / Material3 用固定 BOM，Lifecycle、Activity、协程和测试依赖另行固定。K1 开始前用旧 SDK 范围做依赖候选构建，检查完整图的 min/compile SDK、D8/Kotlin 元数据和 JDK/Gradle 兼容性。AGP 8.13.2 文档声明支持 Kotlin 2.3 字节码，具体 KGP/BOM/AndroidX 版本留待候选验证选定。延续 [依赖校验方案](02-gradle-plan.md)。 [Compose 编译器设置](https://developer.android.com/develop/ui/compose/setup-compose-dependencies-and-compiler) · [AGP 8.13](https://developer.android.com/build/releases/agp-8-13-0-release-notes)

## 共存、设计系统与行为

保留现有 Activity 名称、Intent contract 和调用方，在一个页面内部从 `Page` 接入有生命周期所有者的 Compose 宿主。先验证现有基类与 AndroidX ViewTree lifecycle/saved state 的装配，必要时用 `ComponentActivity` 将宿主限定在迁移页面并显式桥接旧 `Page` 的返回和快照策略。转场期间持有一套导航状态。同屏部分迁移用 `ComposeView`，随页面生命周期释放组成；Compose 中的确需 Android View 可用 `AndroidView`，明确创建、更新和释放。 [Android 渐进迁移策略](https://developer.android.com/develop/ui/compose/migrate/strategy)

| 设计项 | 实施与验收 |
| --- | --- |
| 主题 | 从 `Theme`、`UiTokens`、`MotionSpec` 读取现有值，映射到 Material3 的 `ColorScheme`、Typography、Shapes 与统一间距。Compose 与旧 View 读同一设置。保持自动/浅/深及原有主题选择，课表配色、网格与背景走自己的设置，后续再评估动态壁纸色。 |
| 组件 | 优先用 Material3 的按钮、应用栏、列表项、开关和对话框，保留危险操作的确认。课表坚持可读的周视图，狭屏及大字号提供可访问的课程列表入口，用稳定键保留位置和焦点。正文满足 4.5:1 对比度，触控目标至少 48dp，TalkBack 校验顺序、选择状态和错误提示。 |
| 主壳与 Insets | 三 tab 仍为今日、课表、趣智校园，根层统一消费状态栏、底栏、挖孔和 IME Insets。保留不同 tab 的滚动与周次，按现有行为处理校园记录子层及回到今日。先用 `MainNavigator` 做单一事实源；多 Compose 页面形成独立返回栈时再评估 Navigation Compose。 |
| 返回与快照 | 三键、边缘手势、屏内返回共用同一动作。先处理当前页弹窗、网页内部历史或子层级，再交给宿主，核对手势取消与完成。迁移期保留 `Page` / `CardLayer` / `WebBack`，敏感页面继续拒绝不合适的快照。API 35+ 在符合条件时交系统预测式返回，旧系统沿用本地动效。 |
| 动效与性能 | 从 `MotionSpec` 的 tab 渐变、周次整屏位移和展开动效起步。减少动画时直接到终态。课表换周、快速连点、过期回调、重建与滚动恢复分别验收，确认后台页移出读屏树。记录旧/新冷启动、切 tab 和周视图滑动的同机对照与掉帧，明显回归先修再切默认。 |

**持续使用系统组件的场景**包括 `ScanActivity` 的 Camera/SurfaceView 及 ZXing 本地解码、教务或学校网页的 WebView 和导航策略、支付宝 SDK 和外部 Intent、桌面 `AppWidgetProvider` / `RemoteViews`、Android Keystore、系统文档选择器、安装器与 `ApkProvider`。可先 Compose 化外层导航和可交互 UI。更换 Camera、Glance、存储引擎、网络库或包管理方式各有独立验收收益与风险，留给确有需求的后续变更。

## 可独立交付的迁移阶段

每个阶段保留已通过的构建变体和发布闸门。以旧版行为、合成夹具及真机为验收证据。通过前用内部开关或现有入口选择旧实现，默认切换与删除旧实现分步。发布后的回退用同签名、更高 `versionCode` 修复包并保留已产生数据。

| 阶段 | 前置、范围和步骤 | 风险及验收 | 回退方式 |
| --- | --- | --- | --- |
| K1 工具链与离线试点 | 基于已验收的 Gradle Beta.3，引入锁定的 Kotlin/Compose/Material 3。复用 `ChangelogActivity` 和 `AppChangelog`。CodeQL 改为编译后抽取 Java 和 Kotlin，保留 Gitleaks。 | 验证变体、Manifest、离线入口、展开、主题、旋转、低版本和安全扫描。 | Gradle 用 `-PlegacyChangelog=true` 恢复旧日志页，Python 回退直接使用旧 View。 |
| K2 低风险页面 | K1 通过后迁移公告、隐私、设置和外观页的显示，再接现有设置写入代码。入口涉及 `NoticeActivity`、`PrivacyActivity`、`MoreActivity`、`AppearanceActivity`。清除数据、更新开关、导出/确认动作继续调用原实现。 | 偏好误覆盖、权限确认与返回。旧/新页面交替操作后核对所有设置和清除用例。 | 各页面切回旧宿主并继续读同一数据。 |
| K3 今日、主壳与课表 | K2 后，先迁移三 tab 容器与今日只读内容，再将 `WeekBoard` 作为过渡互操作组件。按顺序替换周视图、编辑/导入与备份界面。涉及 `TimetableActivity`、`MainShell`、`AnimatedNavBar`、`WeekBoard`、`TimetableStore` 和三种 widget。 | 滚动/周切换竞态、尺寸、时钟刷新的副作用、多课表数据。过旋转/分屏/字体/减弱动效、编辑冲突、旧备份恢复、桌面刷新及同机性能对照。 | 按子功能恢复旧 View，仓储继续按原格式读写。 |
| K4 教务与诊断 | K2 后可单独执行，先换教务结果、学业与评价列表，再换答题页。保持 `EduClient`、表单解析及既有写入回读。将诊断筛选与报告视图迁移到 Compose，保留 `Diag` 与 `DiagFiles`，对替换的静态锚点增加等价行为测试。 | 暂存/提交重复、已评只读、网页返回、导出泄漏。覆盖分页、重进页面、进程恢复、超时和未知结果、脱敏和清空，授权测试者验真实提交。 | 路由回旧教务或诊断页，复用当前会话及存储。 |
| K5 账号、扫码、用水与支付 | K1–K4 的宿主/数据模式稳定后，先做只读资料页和状态显示，然后逐个迁移登录、扫码外壳、设备确认。保留两平台 controller、授权桥、provider 与持久化，支付和更新入口的薄包装分批替换。 | 外部授权返回、断网、重进及进程死亡、未知订单、未完成后重入。两平台真机验收，确认回调仍由系统正确分发、状态能核实、操作无重复和误启动，旧包可覆盖升级。 | 逐入口恢复旧 Activity。已有交易与待核实记录继续走原恢复链。 |
| K6 清理与交付 | 前述页面在 Beta 和正式渠道验收后，核查所有 Manifest/Intent/反射/外部回调、测试、文档引用。再删已替代 View、过渡入口及过期测试，保留仍在用的 Java 和平台组件。工具链或死依赖另作独立变更。 | 删除被间接调用的代码，测试失去保护。重新执行 Gradle 等效性中的关键项、升级、真机与发布矩阵，保留许可和版本源码追溯能力。 | 恢复最后一组已通过验收的页面/适配器，使用可安装的前进修复版本。 |

每个阶段交付前更新 [架构](../architecture.md)、[模块](../modules.md)、[UI 与导航](../ui-navigation.md) 或对应领域文档及变更日志。覆盖升级可用、返回一致、用户数据兼容和发布可回退后，再推进下一阶段。

## K1 实施记录

- Gradle 固定 Kotlin 和 Compose Compiler 2.3.10、Compose BOM 2025.10.01（Compose 1.9.4、Material 3 1.4.0）。Compose 宿主沿用原有入口和返回行为，使用现有主题色、明暗模式、布局尺寸、动画开关及离线日志数据。
- Windows 四种构建变体已通过编译及 APK 检查。Beta 未签名 APK 约 13.6 MB。新增的本地绘图 JNI 与协程服务仅允许固定条目。已检查 Beta APK 和绘图库的 16 KiB 对齐。合并后的 Manifest 排除了无关启动项和附加权限。
- Android 34 模拟器已打开更新日志。按维护者要求停止后续模拟器交互检查，展开、主题切换、旋转恢复、返回手势及读屏留给手机验收。GitHub CodeQL 的 Kotlin 抽取已在分支推送后实际运行成功（`Security Scan` 作业的 CodeQL Java 与 Kotlin 任务通过）。
- 依赖锁文件曾写入 Gradle 无法解析的 `kotlin-stdlib-common:2.3.10` 条目，干净检出会以「Dependency lock state out of date」失败。该条目已移除；四种形态重新构建通过（JVM 1509 项、诊断文件 6650 项、诊断隐私 692 项、UI 385 锚点、敏感信息守卫通过），`build_gradle.py --offline --channel beta` 输出 2.6.1-beta.4 / 1903，APK 体积与修正前一致。
- CI 首次实跑暴露两处环境差异，均已修复：Ubuntu 24.04 不再把 `sdkmanager` 放入 PATH，改由 `scripts/bootstrap_android.py` 按主机平台从固定校验和清单下载 SDK；runner 预置的 `ANDROID_SDK_ROOT` 与工作流设置的 `ANDROID_HOME` 指向不同 SDK 会让 Gradle 直接失败，两个变量现统一指向 `tools/android-sdk`。另补齐 `kotlinx-coroutines` 1.8.0 的依赖校验和条目（与 Maven Central 原始文件逐字节核对后写入）。
- Beta.4 已在干净检出上用发行密钥签名（13,643,508 B，`gate=passed`），上传闸门无上传演练放行。GitHub 已发布 `v2.6.1-beta.4`（APK + 清单 + 构建报告），`preview` 指针上移到 beta.4 且只保留一份清单；国内下载站同步为 beta.4，Gitee 仍为 beta.3。同时清理公开渠道：删除 2.6.0 之前的八条正式 Release 与 beta.2/beta.3 两条预览 Release，tag 与源码归档保留。

## K2 实施记录

- 更多、外观与主题、数据与隐私、使用公告采用统一的 Material 3 页面布局，沿用既有 Activity、主题色及系统栏设置。
- 主题模式和主题色读取原 `Theme`，保存后刷新 Compose，原 `ColorDialog` 负责选色。课表专用设置继续使用原预览与控件。
- 更新渠道、预览更新开关及两种清除操作走原 Java 入口和确认流程。隐私与公告继续读取 `LegalText`，首次启动使用原 `NoticeDialog`。
- Windows 上 `./gradlew.bat --offline --dependency-verification strict :app:assembleCampusBeta` 通过。389 项静态 UI 契约、1509 项 JVM 断言和 APK 安全检查通过。实际主题切换、返回手势、首次启动公告和数据清除留待设备验收。

## K3 实施记录

- Gradle 默认启用 Compose 三 Tab、今日、账号和周课表。`MainNavigator` 继续决定选中项和返回顺序，Compose 分别保存各 Tab 的滚动位置并处理系统栏与键盘 Insets。
- 今日复用 `RefreshDecision`、`ScheduleInfo`、课程配色和原校园入口。课表支持周次选择、滑动切周、重叠课程详情和指定节次添加，窄屏与大字体切换到按天显示的日程布局。
- 课程编辑、课表管理、导入导出、备份及恢复继续使用原有对话框与 `TimetableStore`。桌面组件继续由课表偏好变更触发。可用 `-PlegacyMain=true` 一次回退主界面，Python 继续使用旧 View。
- Windows 上 `./gradlew.bat --offline --dependency-verification strict :app:assembleCampusBeta` 通过。1509 项 JVM 断言、400 项静态 UI 契约、源码敏感信息扫描和 Beta APK 的 Manifest、DEX、assets、JNI 及安全检查通过。
- 真机待验收项目包括快速切 Tab、返回手势、横竖屏与进程恢复、大字体与深色模式、滑动与点击冲突、编辑与备份回读和桌面组件刷新。

## K4 实施记录

- `AcademicActivity`、`AcademicStatusActivity`、`EduResultActivity` 默认用 Compose 展示成绩、空教室、学分树和学校网页提取结果。平时分沿用已读取的学校表格列，登录、网页、安全策略和数据查询保持原入口。
- 评价列表继续读取学校分页，Compose 分批显示各状态。答题沿用 `EduEvaluationForm` 的题型和数据，确认与回读留在 Java。无明确结果的提交锁定当前表单，用户可返回刷新列表再检查。未暂存的答案只留在当前 Activity。评语按表单面板索引收集。
- 诊断列表与故障报告使用 Compose，继续复用原有脱敏记录、日志轮转、清空确认、复制和系统文件选择器。Gradle 用 `-PlegacyK4=true` 可回退七个 Activity 的布局。
- Windows 离线严格校验下，`:app:assembleCampusBeta` 在全新隔离输出目录通过。默认目录与隔离目录的增量构建遇到 Windows DEX 文件锁。最终构建通过 1509 项 JVM 断言、426 项静态 UI 契约、702 项诊断隐私守卫、6650 项日志文件断言、敏感信息扫描和 Beta APK 形态检查。
- 真机 UNVERIFIED。待检查教务账号查询、实际平时分和空教室数据、学分树回读、评价分页与所有题型、暂存后重开、已评回看、提交状态核实、诊断复制导出及清空、主题与返回手势。本轮未执行真实评价提交。

### Beta.5 手机验收

`2.6.1-beta.5` 的候选版本代码为 1907，后续正式 `2.6.1` 预留 1908。现有本地产物已使用 1904–1906，线上更新清单在实际发布前继续指向原版本。以下为 [真机验收清单](../real-device-acceptance.md) 中与 K2–K4 相关的手机验收项目，当前均为 UNVERIFIED。用户在 Beta 下载后完成，不作为 Beta 发布前置条件。

- 覆盖安装并启动。保留旧 App 和数据，核对多课表、课程配色、账号、主题和偏好。对应 A1–A5。
- 在更多和外观页切换浅色、深色及主题色，重启后检查保存结果。检查公告、隐私页和清除确认框，确认框可用取消完成验收。对应 U5、U+。
- 快速切换今日、课表和账号，检查滚动位置、左右切周和系统返回。打开课程详情，检查编辑入口与桌面组件刷新。对应 D3–D4、E4–E7、U2–U8。
- 进入教务，查询成绩和平时分（学校有返回时）、空教室和学业情况，展开课组核对课程明细。断网时观察错误提示和重试入口。
- 在学生评价中检查分页、筛选、可用题型和已评回看。可由测试者手动暂存后重开核对回填；提交确认框可点取消。真实提交只由测试者自行决定。对应 C2。
- 在诊断页检查默认关闭、开启后筛选及展开。用测试日志检查复制、导出、故障报告和清空确认，分享前核对脱敏。对应 G5–G17。

## K5 实施记录

- 今日先显示校园生活，向右滑动进入本周课表。课表管理在标题行最右，课表内水平滑动继续切换周次。
- 账号、登录、扫码、使用码、设备状态、慧生活用水、趣智校园支付宝交接使用 `ComposeK5`。原 Activity 继续持有控制回调及业务状态，Compose 只呈现原状态和可用操作。相机预览、敏感输入、勾选控件及系统确认框继续使用原 View 或平台对话框。
- 账号凭据、会话、权限、扫码去重、支付和用水请求、结果核实及外部回调沿用现有实现。Gradle 可用 `-PlegacyK5=true` 回退布局，Python 使用旧 View。
- `2.6.1-beta.6` 使用 1911，避开以往正式预留及本地调试形态所用编号。正式 `2.6.1` 预留 1912。真实登录、扫码、支付和用水的真机回归为 UNVERIFIED。


## K6 实施记录

- 删除 `TimetableActivity` 中无调用者的旧启动入口、账单占位布局、下拉框构造器及专用状态。仍在运行的账号检查、课表与设备业务保持原入口。Manifest、Intent、支付宝回调、相机预览、文件选择器、桌面组件和 Gradle 旧界面开关继续保留。
- 主界面复用各 Tab 的保存状态，首帧与恢复时直接显示。课表拥有自身的横向切周手势，今日和账号保留手势进入课表。`CampusTheme` 复用未变化的调色板。K4 和 K5 共用卡片；窄屏和大字体下 K4 工具栏允许换行，K5 标题保留读屏标题语义。
- 真机 UNVERIFIED。覆盖安装、账号与 Keystore、课表备份、主题与字体、横竖屏、返回、扫码及外部授权回调按 [真机验收清单](../real-device-acceptance.md) 复验。真实支付、授权、评价提交和用水由测试者决定。
- 需要回退时，保留既有 Gradle 旧界面开关和 Python View 构建。已发布用户通过原证书签名、递增版本号的前进修复覆盖安装。
- 后续界面修正把趣智校园与慧生活账号的刷新操作移到右上角，仍由原加载逻辑管理。周网格用实际视口分配节次高度，窄屏和大字体继续提供日程模式；定位图标复用原周次跳转。
