# CampusKit 3.0 架构审计

截至 2026-12-01，本地 `main`、本地 `origin/main` 与 GitHub 的 `refs/heads/main` 均指向 `5a87c9e`，审计开始时工作区干净。该提交更新发布核验记录，Beta 代码基线为标签 `v2.6.1-beta.2` 所指的 `af81046`。下文的分发状态来自仓库清单和历史核验记录。项目入口见 [CampusKit](https://github.com/shynekoo/CampusKit)。

首要技术债务是构建与发版约定散落在脚本、Manifest 拼装、产物报告、上传指引和文档中。AAR 的手工接入和用水源码靠参数选入，让一个可安装的 APK 仍有可能缺失发布所需功能。第二项是 Activity 同时处理布局、异步回调、进程内状态与存储，尤其是 `TimetableActivity`。第三项是 JVM 和静态守卫覆盖较多，关键系统回调与覆盖升级仍依赖真机。迁移先建立可重放的发布基线，再按页面替换界面。

## 代码边界

| 目录 | 经 Git 跟踪的 Java 源 | 职责与实际依赖 |
| --- | ---: | --- |
| `client/core/src` | 51 | 独立 JVM 规则层。课程与周次、HTML/PDF 文本解析、评价模型、会话规则、水控状态、诊断脱敏和更新清单等。Android 与用水实现调用它。 |
| `client/android/src` | 81 | 主应用。Activity 与 Page 原生编程式建树，包含网络客户端、系统入口、偏好和文件持久化。Manifest 登记组件，`res/raw` 包含教务脚本和许可证。 |
| `client/fieldtest/src` | 7 | 两套平台的正常用水控制及其适配器。启用 `--field-water` 才编译，并补登记两项 Activity。和 Android 主应用同包编译，扫码入口按构建标识选择控制页。 |
| `client/core/test` | 1 | `CoreTests.main` 聚合 JVM 断言。 |
| `client/androidTest/src`、`client/fieldtestTest/src` | 9、2 | 设备测试辅助类。Python 的 `--device-tests` 打入专用测试包。迁移时核对测试入口与结果收集方式。 |

应用为单 APK，客户端直连学校与第三方服务。Java 基线包含原生 WebView、支付宝 SDK、相机、文档选择器、安装器及桌面组件。仓库端统计实现已删除，旧 APK 和线上统计资源的独立状态见 [已知问题](../known-issues.md) 与 [安全约束](../security.md)。

## 业务和迁移边界

| 功能 | 源码核对点 | 需要保留的用户行为 |
| --- | --- | --- |
| 今日与周课表 | `TimetableActivity`、`MainShell`、`MainNavigator`、`WeekBoard`、`TimetableStore`、`TimetableBackup` | 三 tab、返回顺序、今日定时局部刷新、多课表、编辑配色和背景、教务导入、无损备份与当前课表恢复。三种桌面组件由 `ScheduleWidget*` 读取当前课表并刷新。 |
| 教务查询、学业与导入 | `EduClient`、`EduVault`、`EduQueryActivity`、`EduResultActivity`、`AcademicStatusActivity`、`EduTimetableReader` | 保持会话和失效处理、学分树及明细、导入事务和教学数据解析。需网页的入口沿用受限 WebView。 |
| 学生评价 | `EvaluationActivity`、`EvaluationFormActivity`、`EduEvaluation`、`EduEvaluationForm` | 原生列表和答题，分页去重、已评答案只读、暂存与确认提交、回读与不确定结果的判定。复用现有解析和写入语义。 |
| 慧生活 | `LifeLoginActivity`、`LifeAuthApi`、`LifeSessionVault`、`LifeDeviceApi`、`LifeWaterActivity` | 授权回调、本地会话、扫码与设备确认、用水及订单状态恢复。 |
| 趣智校园 | `AccountVault`、`SmsAccountApi`、`QzxyAlipayActivity`、`ScanActivity`、`UseCodeActivity`、`WaterActivity`、`WaterControl` | 登录、扫码及相册识别、使用码、支付宝交接与用水。设备识别与发起用水分离，写操作超时进入待核实。 |
| 更新与账号/隐私 | `AccountActivity`、`PrivacyActivity`、`MoreActivity`、`UpdateCheck`、`ApkProvider` 和 core 的 `Update*` | 本机数据清除、分发源与预览开关分别保存，预览默认关闭。下载前后保留现有校验及用户发起安装；安装器只获单次访问授权。 |
| 诊断 | `DiagRedact`、`DiagEvent`、`DiagCatalog`、`Diag`、`DiagFiles`、`DiagActivity`、`DiagReportActivity` | 基础诊断默认暂停，脱敏、轮转、过期清理、筛选和系统文档导出在分发包内可用。详细内部事件显式启用，历史协议探测实现与入口已移除。 |

## 构建、分发及测试

- `bootstrap_android.py` 准备 SDK 36 / Build Tools 36.0.0。`build_preview.py` 使用 Java 8 字节码，文档记录本地 JDK 24，测试 CI 配 JDK 21。脚本生成 Manifest 与 `BuildFlags`，手工汇入支付宝 AAR 的类及对应资源和组件，使用 AAPT2、javac、D8（API 28）、ZIP 合包、zipalign、apksigner，输出已签 APK 和 `.build.json`。当前入口依赖 Windows SDK 工具命名。
- SHA-256 校验覆盖 ZXing 3.5.3、支付宝 SDK 15.8.42、PDFBox-Android 2.0.27.0 的 AAR 与解包 JAR，以及 Bouncy Castle 1.87 三个 JAR。当前没有活跃的 PDFBox/BC 调用路径，纯 Java PDF 文本解析类与 APK 依赖是两回事。现有 APK 仍随包携带相关 JAR 内容与 PDFBox assets。许可证、分发边界和风险声明见 [第三方组件](../../client/THIRD_PARTY.md)。
- 基础 Manifest 是 `io.qzxy.lite.preview`、正式版 `2.6.0 / 236`、minSdk 28、targetSdk 36。GitHub 与国内下载站的 Beta 清单记录 `2.6.1-beta.2 / 238`，Gitee Beta 记录 `2.6.0-beta.18 / 235`。正式和 Beta 各三份清单。已安装包按整数 `versionCode` 升级，后续正式版须覆盖已发布 Beta。用户分发使用签名产物，签名身份以既有发行包为准。见 [构建与发布](../build-and-release.md)。
- `docs-ci.yml` 管 Python/JVM、隐私、UI、WebView、源码守卫和文档检查。`security.yml` 管 Gitleaks 增量阻断与历史基线、Java CodeQL 无构建扫描。打包前扫描源码，打包后扫描 APK，并检查 DEX 中用水与已删除功能边界。发布入口复扫签名 APK、查构建形态与六份清单，工具不足记 UNVERIFIED。正向与失败注入分别由 `test_release_check.py` 和 `test_publish_gate.py` 验证闸门行为。附带 JS 解析测试与设备辅助类应纳入迁移覆盖盘点，现有默认发布门禁以脚本实际调用清单为准。

## 本地数据兼容合同

- 用同应用身份覆盖旧包，保留 app 私有目录、偏好命名空间、存储键及默认值。核对课表索引、旧默认课表、多课表/背景、外观、更新源与预览开关、诊断设置、首次公告和清除本机数据的范围。`TimetableBackup` 格式为 `CampusKit.timetable` v1，继续通过系统文档接口读写并校验。旧备份样本应含课程、背景、配色、备注及损坏文件。
- `AccountVault`、`EduVault`、`LifeSessionVault`、`PendingUseVault` 及 `SessionCipher` 共同约束凭据和待核实记录的读写。保留既有 Keystore 密钥身份、加密封装、命名和出错行为。凭据与会话留在现有保护边界，`allowBackup=false`，避免通过 Compose 保存状态、备份或日志复制。测试覆盖升级后可读、密钥/密文异常、重新登录和注销清理。
- 待核实记录与课表都按升级后可继续读写验收。取消 UI 协程或杀进程后，未确认请求仍需核实。公开证据仅记录用例结果，用合成资料覆盖编解码，真实账户与设备由授权测试者验证。

## 文档差异及跟进

| 差异 | 本轮采用的判据 |
| --- | --- |
| `architecture.md` 将正式包概括为只读且排除 field；构建文档部分标题称用水为预览。 | `check_release.py:check_build_shape` 要求两个分发渠道都具备 `campus_release` 和 `field_water_build=true`。 |
| `architecture.md` 称教务密码不落盘。 | `EduVault.save` 在保存账号流程中写入 Keystore 保护的加密凭据。以保存流程和清除行为为兼容边界。 |
| `modules.md` 的总览计数与 Git 跟踪范围冲突，且把评价表单写作学校 Web 容器。 | 计数按本页目录范围。评价表单、提交、结果合并均由 Java 原生页面实现。 |
| `ui-navigation.md` 写 377 个静态锚点。 | 本轮脚本输出 385。 |
| `AGENTS.md` 和构建文档出现 Beta 自动发布，且预览 tag 有旧约定。 | 跟踪的 workflow 只有测试与安全扫描，`publish.py` 只校验并打印上传计划。历史记录里的版本 tag 固定源码和 APK，`preview` 承担固定清单入口，后续保持两个角色。外部自动化配置待发布者核实。 |
| 交接页保留 Beta CDN 未核实记录，构建文档旧包清理节仍提及 Beta.1。 | 根目录 `AGENT-HANDOFF.md` 在 `5a87c9e` 补记国内站 Beta.2 整包回下载和验签。GitHub 仅由资产 API 摘要核对，公开 CDN 直链仍待核实。旧清理节按历史阅读。 |
| `client/THIRD_PARTY.md` 同时说 PDF 导入已移除并以现在时描述该路径。 | 源码保留纯 Java 解析器，现有导入链走教务网页，PDFBox/BC 包内容仍须先纳入构建等效对照。 |

后续按 [Gradle 计划](02-gradle-plan.md) 建样本和比对矩阵，再按 [Kotlin 与 Compose 计划](03-kotlin-compose-plan.md) 逐页切换。真机覆盖安装、教务实际提交、支付宝授权回调、真实支付和出水、线上分发与 Gradle APK 等效性进入后续验收。已知安全残留和许可披露沿用 [安全约束](../security.md) 与 [许可文档](../licensing.md)。

## 本轮实跑记录

构建配置（7）、探测删除（20）、诊断隐私（692）、WebView（5）、UI 契约（385）、源码敏感信息及其规则（16）、发布一致性（13）、上传闸门（6）脚本均返回 0。诊断文件脚本返回 0 且报告 6650 项断言通过，同时 JDK 报告访问本机 SDK JAR 的异常，G0 需在干净环境复核。core JVM 脚本及隔离目录重试均因 javac 写 class 失败而未完成，1509 仅是历史基线。仓库文档同步检查报告无代码改动。
