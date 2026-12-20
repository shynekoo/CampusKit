# 模块清单

按实际 source set 和职责整理，完整类清单见相应源码目录。

## client/core — 平台无关规则（56 个文件，JVM 可测）

| 组 | 类 | 职责 |
| :-- | :-- | :-- |
| 导航/状态 | `MainNavigator`、`RefreshDecision`、`TodayDynamic`、`ClockRedraw`、`SessionCheck` | tab 返回栈、今日就地刷新判定、会话检查去抖与错误隔离 |
| 课程模型 | `Course`、`CourseJsonMapper`、`TimetableIndex`、`BoardFit`、`TimetablePalette`、`TermDate`、`ClassTimes`(android 侧) | 课程无损映射、周次索引、屏幕自适应、调色板、开学日期 |
| 课表解析 | `TimetablePdfParser`、`TimetableWebCourseParser`、`EduTableColumns`、`EduTimetable` | 教务网页表格与 PDF 表格解析 |
| 登录/会话 | `AccountSession`、`LoginCoordinator`、`LoginPersistence`、`SessionCipher`、`SmsLoginProtocol`、`EduLoginProtocol`、`EduSite` | 登录状态、凭据加密、协议字段与 RSA |
| 设备/用水 | `DeviceProfile`、`DeviceQr`、`Life798Qr`、`WaterChannel`、`WaterEvents`、`WaterOrder`、`UseSession`、`PendingUse`、`FieldStartGate`、`FieldTestGuard`、`Money` | 二维码、用水状态机、待核实、金额、field 边界 |
| 使用码 | `UseCode` | 8 位使用码（5+3）解析与校验 |
| 更新 | `UpdateManifest`、`UpdateUrls`、`ReleaseVersion`、`UpdateChannel` | 更新清单必填字段校验、HTTPS 逐跳重定向策略、版本名规范（`X.Y.Z` / `X.Y.Z-beta.N` / 四段兼容）与双渠道挑选（按 `versionCode` 取大） |
| 安全策略 | `TrustedUrlPolicy`、`SnapshotPolicy`、`DiagPolicy` | WebView 准入、敏感页快照、诊断默认关 |
| 诊断 | `DiagRedact`、`DiagEvent`、`DiagCatalog` | 字段白名单与脱敏、行格式与解析、事件中文文案 |
| 教务学业 | `EduAcademic` | 学生学业情况：GPA/统计/去重学分树解析（含 `appendTo` 层级还原与 `jdkcsx` 端点分流），课程明细 JSON 解析（`parseCourses`） |
| 教务评价 | `EduEvaluation`、`EduEvaluationForm` | 列表与统计解析：教学班/课程/教师/学时类型、状态码 `-1/0/1` 归一（`stateOf`）、`withState` 分组、`counts`、分页（`pageCount`/`rowCount`/`of`）；问卷片段按学校 `xspj_display.js` 的选择器读成题目/选项（`parse`，切片按**兄弟边界**——线上片段 `<div>` 不闭合，按嵌套切会把 11 题读成 2 题），并把作答还原成学校那套 `modelList[i].xspjList[j].childXspjList[k]` 请求体（每行必带 `pjzbxm_id`/`pfdjdmb_id`/`zsmbmcb_id`，表级再带一个 `pjzbxm_id`，并按必填项是否全答写 `pjzt`）；成败先按学校回话严格分类（`outcome`），最终以回读的 `tjzt` 为准 |
| 其他 | `DailyQuote`、`AlipayWaterLink`、`PickupCodeLinks` | 文案、跳转链接、协议辅助 |

测试：`client/core/test/.../CoreTests.java` —— 当前工作区实跑 1509 项断言（含 `jdkcsx` 课程端点分流与诊断脱敏），涵盖上述状态机、解析与策略。

## client/android — Compose 界面、旧 View 回退与平台适配

默认 Gradle 构建用 `src-kotlin` 的 Compose 宿主渲染主界面、更新日志、设置、教务原生展示、评价、诊断、账号、扫码、设备和授权。更新日志读取 `AppChangelog`，隐私和公告读取 `LegalText`，诊断从 `Diag` 读取已脱敏记录。外观页的课表预览和课表专用控件继续复用原有 View。

| 组 | 代表文件 | 职责 |
| :-- | :-- | :-- |
| 主屏 | `TimetableActivity`、`ComposeMain`、`ComposeToday`、`MainShell`、`AnimatedNavBar`、`MotionSpec`、`UiTokens`、`Page`、`CardLayer`、`Theme` | 三 Tab、今日课况和校园服务入口、选中态与状态保存、旧 View 回退、页面返回和主题 |
| 课表 UI | `ComposeWeek`、`WeekBoard`、`CourseAdapter`、`CoursePickers`、`CourseWeeks`、`ScheduleInfo`、`ScheduleWidget*`（三种） | Compose 周视图与日程、共用重叠课程分组、旧周视图、课程编辑和桌面组件 |
| 诊断 | `Diag`、`DiagFiles`、`DiagActivity`、`DiagReportActivity`、`ComposeDiagnostics` | 事件 API、开关、崩溃兜底、轮转、Compose 筛选与故障报告、系统文件选择器导出 |
| 共用界面 | `CampusComposeRenderer`、`CampusTheme`、`CampusCard`、`K4Page`、`K5Page` | 生命周期与保存状态、主题与卡片、原有 Activity 操作接入 |
| 账号与凭据 | `AccountActivity`、`AccountVault`、`EduVault`、`LifeSessionVault`、`AccountProfile`、`AccountInfoActivity` | 登录入口、加密存储、账号资料 |
| 教务 | `EduClient`、`EduLoginActivity`、`EduQueryActivity`、`EduResultActivity`、`EduPortalActivity`、`EduTimetableImportActivity`、`EduTables`、`EduTimetableReader`、`AcademicActivity`、`AcademicStatusActivity`、`EvaluationActivity`、`EvaluationFormActivity` | 教务会话、查询、导入、学业情况页（学分树 + 点击展开课程明细）、评价列表与答题页（Compose 读取既有模型，暂存、提交确认及回读由 Java Activity 处理） |
| 慧生活/水控 | `LifeLoginActivity`、`LifeDeviceActivity`、`LifeDeviceApi`、`LifeAuthApi`、`LifeDeviceProfile`、`DeviceDetails`、`DeviceLookup`、`ScanActivity`、`QrDecoder`、`WaterApi` | 登录、设备资料（只读）、扫码、订单状态 |
| 趣智校园 | `SmsAccountApi`、`UseCodeApi`、`UseCodeActivity`、`QzxyAlipayActivity`、`AlipayLogin` | 使用码、支付宝授权登录；充值/收银不在应用内，只把设备交给支付宝 |
| 更新/隐私/其他 | `UpdateCheck`、`AppChangelog`、`ChangelogActivity`、`ApkProvider`、`PrivacyActivity`、`NoticeActivity`、`StatisticsActivity`（只读汇总页，入口为账号页版本号的隐藏手势）、`LegalText`、`LegalView`、`NoticeDialog`、`FeedbackActivity`、`MoreActivity`、`AppearanceActivity`、`SchoolSiteActivity`、`TimetableWebActivity`、`OrangeCatActivity`、`WebBack`、`HttpForm`、`ColorDialog` | 应用内更新（正式 + 预览两条清单，开关在「更多」页、状态存 `update-v1` 偏好）、更新日志（`AppChangelog` 内置数据 + `ChangelogActivity` 展开式卡片页，离线、无网络）、数据与隐私页、使用公告（页面 + 首次启动弹窗，共用 `LegalText` 文案与 `LegalView` 排版）、外观、网页容器（含内置橘猫快跑小游戏）、网络与弹窗 |

## client/fieldtest — 用水控制（7 个文件，`--field-water` 时整组编入）

Gradle 中由 `campus` source set 接入原目录。基础应用仍使用 `client/android/src` 和 `client/android/res`，纯 Java 规则映射为 `:core`。只读形态排除用水实现，设备测试代码只在内部形态编入。见 [构建与发布](build-and-release.md)。

`WaterActivity`、`WaterControl`、`LifeWaterActivity`、`LifeWaterProtocol`、`LifeDeviceHttp`、`LifeVersion`、`LifeDiagnostics`。**正式版按 `--field-water` 构建，因此这 7 个文件全部在正式包内**（扫码跳转支付宝依赖其中的 `WaterActivity` / `LifeWaterActivity`）；不带该开关的只读构建才不含整组。构建脚本对控制路由与两个 dex 类型描述符做出现/缺失双向断言。

设备请求的传输只走 `LifeDeviceHttp`（不跟随重定向、15s 超时、应答上限 1 MiB），正常开启 / 结束用水不依赖任何实验代码。

## 已删除：实验性协议探测

探测实现、诊断菜单入口与 `client/fieldtest/experimental` 源集已删除，构建脚本也不再接受 `--experimental-probe`。
用水页的诊断菜单只剩「复制诊断信息」与「读取设备状态（只读）」两项。`build_preview.py` 仍断言 dex 中
`LifeProtocolProbe` 与 `dev/mode/start` 必须为 0，`scripts/test_probe_boundary.py` 守住源码与开关。经过见 [`known-issues.md`](known-issues.md)。

## 测试入口

| 脚本 | 检查内容 |
| :-- | :-- |
| `scripts/test_core.py` | core 源码 JVM 编译 + `CoreTests`（当前工作区实跑 1509 项） |
| `scripts/test_build_config.py` | 7 项诊断开关检查（含 `DIAG_BASIC` 恒开） |
| `scripts/test_diag_privacy.py` | 692 项诊断隐私守卫（调用点字段/文案、已移除入口、导出路径） |
| `scripts/test_diag_files.py` | 5 组 `DiagFiles` 实跑场景（轮转、1 MB 封顶、行序连续、超限裁剪、清空、7 天清理） |
| `scripts/test_webview_policy.py` | WebView 导航 HTTPS 守卫（当前 6 处，含橘猫快跑本地页的站外跳转拦截；学生评价改成原生后不再有第 7 处） |
| `scripts/test_ui_contract.py` | UI 静态守卫，覆盖取课入口、诊断页、使用公告和旧统计入口清理 |
| `statistics/` | uniCloud 使用统计后端、数据库配置生成器和本机看板 |

## 改动时的落点建议

- 新规则 → `core` + `CoreTests`；新界面 → `android` + UI 契约锚点。
- 新接口 → 在对应 `*Api` / `*Client` 类中，复用 `HttpForm` 的超时/体积上限/重定向策略，不新开裸连接。
- 新页面 → 继承 `Page`，在 `AndroidManifest.xml` 注册（`exported=false`），涉及返回快照时覆写 `allowPageSnapshot()`。
