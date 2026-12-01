# 第一条实施线 · Java / View 的 Gradle 迁移

以 [审计基线](01-inventory.md) 为合同。通过同源 APK 对照试验后再把 Gradle 接入发布。最高风险是改变已安装应用的身份或合并后的组件边界，导致升级失败、授权回调失效或正常用水入口缺失。

## 工具链与目录

首选可复现候选为 **AGP 8.13.2、Gradle Wrapper 8.13、JDK 17、compileSdk 36、Build Tools 36.0.0、minSdk 28、targetSdk 36**。AGP 8.13 的最低 Build Tools 为 35.0.0，先显式试用旧链 36.0.0，并记录 AAPT2/D8 实际由谁提供。保留 Java 8 源/目标级别及 core 的 `--release 8`，Gradle JVM 的 JDK 17 与旧 Python 出包 JDK 分开配置。首阶段在 Windows 和 Ubuntu CI 验证实际启动、资源链接和 APK 生成。AGP 9 内置 Kotlin 属于单独的工具链升级决策。 [AGP 8.13 兼容表](https://developer.android.com/build/releases/agp-8-13-0-release-notes) · [AGP 9 内置 Kotlin](https://developer.android.com/build/releases/agp-9-0-0-release-notes)

| Gradle 工程位置 | 映射 |
| --- | --- |
| 根目录 | 新建 `settings.gradle`、根构建文件、Wrapper、必要的 `gradle.properties`。集中仓库声明和版本。 |
| `:core` → `client/core` | Java Library。显式设 `main.java.srcDirs=['src']`、`test.java.srcDirs=['test']`。以 `JavaExec` 运行 `CoreTests.main`，挂到 `check`，用失败断言验证任务会真实执行。 |
| `:app` → `client/android` | Android Application。映射 `src`、`res`，PDFBox assets 由相应依赖提供或显式接入。初期从原 Manifest 派生 Gradle 专用基础 Manifest 和 campus overlay，沿用原 Manifest 作为版本默认来源。后续切换时只保留一套版本分配规则，把 Gradle 专属覆盖项显式纳入校验。 |
| `client/fieldtest/src` | 映射到 app 的 `campus` source set，同包编译。overlay 注册 `WaterActivity` 和 `LifeWaterActivity` 并复刻旧声明。 |
| `client/androidTest/src`、`client/fieldtestTest/src` | 先按设备测试构建语义接入内部变体或独立测试 APK，以设备入口实跑为验收。检查测试夹具、类路径及测试代码仅进入对应产物。 |

在 Gradle 自有的生成源码目录通过 Variant API 生成现有 `BuildFlags` 兼容类，并确保每个变体独立生成、并行无覆盖。首轮关闭 minify 和资源压缩，消除 R8 和资源剔除引入的额外变量。资源 ID 可变，名称、类型、作用与运行时引用必须对应。

## 变体与发布形态

| 变体提案 | 用水与诊断 | 用途 |
| --- | --- | --- |
| `campusRelease`、`campusBeta` | 用水有、基础诊断有且默认暂停，详细诊断与设备测试关闭 | 唯一分发形态。Beta 与正式共享 app ID 和发行签名，版本与渠道独立校验。 |
| `readonlyDebug` | 只读，基础诊断 | 调试构建，DEX 和 Manifest 检查确认无控制入口与相关实现。 |
| `campusInternal` | 用水有，内部诊断显式编入，按需要增加仅测试子变体或独立测试 APK | 使用独立 ID 和调试签名，若 provider authority 从应用 ID 派生，相应验证 URI 授权与安装器交接。 |

只启用这些组合，发布入口另设白名单。基础日志和经审计的用水状态摘要、内部详细诊断、设备测试应分别约束。`--field-water` 等效于 campus 源集。已删除的协议探测及匿名上报持续受源码、入口、Manifest、DEX 与 assets 守卫约束。若现有详情代码仅靠常量关闭，切换发布前检查最终 DEX，必要时把详情实现移入内部源码集并给发行变体提供空实现，同时保留基础事件。

## 依赖、权限与签名

1. 先维持现有版本和字节来源，固定远端坐标或沿用本地文件加 SHA-256。远端依赖使用严格的锁定和 verification metadata，覆盖实际发行、调试、测试及插件解析，校验 POM 与制品。Wrapper 固定发行包摘要并用官方校验值检查 Wrapper JAR。用经审查的 Google/Maven Central 仓库，禁止动态版本，新增传递依赖逐项核对。本地文件输入沿用显式哈希任务。 [Gradle 锁定](https://docs.gradle.org/current/userguide/dependency_locking.html) · [依赖校验](https://docs.gradle.org/current/userguide/dependency_verification.html) · [Wrapper](https://docs.gradle.org/current/userguide/gradle_wrapper.html)
2. ZXing 维持 3.5.3。支付宝 15.8.42 和 PDFBox 2.0.27.0 可以先复刻原始打包所用类和 assets，随后在同一阶段用独立变更试验完整 AAR。对照 Manifest merger report、资源、JNI、assets、DEX 和传递依赖。支付宝完整 AAR 接入时一并移除用于等效的重复手抄资源/组件，逐项批准合并差异，尤其是权限、`exported`、查询可见性、回调 intent/filter 与 launch mode。Bouncy Castle 固定原 `jdk15to18` 三组件 1.87，PDFBox/BC 移除单开阶段并证明无调用与无资源依赖。
3. 签名分发产物以 `io.qzxy.lite.preview`、既有证书、既有签名方案及可升级版本为校验条件。过渡期可由 Gradle 产未签名包，受控发布入口沿用已验证的 zipalign/签名流程。也可用 AGP 签名，经同样产物校验后切换。密钥由受控发布环境提供，构建日志与诊断产物排除签名材料。保留 `delivery/科信小助手-<version>.apk` 和同名 `.build.json` 接口。
4. 版本校验复用旧脚本的正式/Beta 命名、历史兼容、六份清单和设备升级顺序。Beta 与正式的代码统一分配。并行比对用相同版本参数，在各自输出目录保存，避免覆盖发行包。真实升级样本用新版更高代码测试。记录 v2/v3 实际验签结果、API 28 安装结果和匹配签名身份的结论，证据限制在受控环境。
5. 记录所有新增工具和依赖的版本与许可证，保留应用内原文和第三方归属。分发版本的不可变源码 tag 对应 APK 的源提交，Beta 的固定 `preview` 继续承载清单入口，保留发布页和 App 内源码地址及版本。 [许可文档](../licensing.md)

## 同源等效性与发布闸门

同一提交和参数，先比旧 Python 与 Gradle 的只读、正式、Beta、内部/设备测试产物。原始包和产物报告留受控目录，公开评审只留规范化差异与验收结论。签名后 SHA-256 用来绑定各自产物、报告和清单。构建工具和 ZIP 元数据可导致两套 APK 字节不同。

| 对照层 | 操作与通过标准 |
| --- | --- |
| Manifest | 用 SDK APK 分析工具导出并规范化 Manifest。比较 app ID、版本、SDK、权限、queries、主题、备份、预测式返回、各组件、provider authority、widget 配置、exported 和 URI 授权。逐项保存审批过的差异。 |
| 内容 | 比较 ZIP 内容、资源引用及 licenses、assets、ABI/JNI、DEX 类和关键行为守卫。发布包必须具备两条用水 Activity 和入口，探测、统计、测试代码和仅内部路径缺席。只读包验证控制实现缺席。分别对源码和最终签名 APK 运行敏感信息守卫。 |
| 升级 | 在 API 28、API 35/36 及常用机型上测旧正式→候选 Beta、旧 Beta→候选正式、同渠道升级。用授权测试账号和虚拟课表预置多课表、备份、偏好、凭据、桌面组件和待核实状态。验证不卸载、同一签名、版本合法、读写/退出/清除按原合同；加入错签名、错包名、低版本、损坏 APK 或报告错配的拒绝用例。 |
| 行为 | 完成真机清单。重点测扫码权限及恢复、两平台入口及订单核实、支付宝接手和回传、教务导入和评价、WebView 白名单、诊断导出、更新重定向/下载/拒绝/安装、导航和大字体。受控测试者执行有外部副作用的用例。 |
| 闸门 | 复用现有 Python 静态、JVM、隐私、WebView、UI、发布一致性及负例测试。关键测试跳过、SDK 缺失、旧 APK/报告互换、哈希不符、缺用水、误入内部模式一律挡住上传。参考 `QZXY_REQUIRE_SDK=1` 行为。 |

短期保留现行 `scripts/test_*.py` 入口。Gradle 输出适配每项检查实际需要的路径、SDK 和回执，后续按行为逐项迁移。由产物解析和当次测试结果生成报告，绑定提交、变体、包摘要和工具链。保留 `gate.status`、`gate.checks`、版本/大小/摘要、发布模式及用水、内部诊断、探测标识，与闸门集成测缺项和错误值。将现有 DEX 边界检查复用于上传前复核，报告字段和 APK 实际形态都须满足合同。上传前仍从 `publish.py` 进入，`publish_gate.py` 独立复扫，`check_release.py` 复核渠道一致性、线上与延期状态。

## 实施、验收与回退

首项可执行任务是 G0 的版本和构建形态基线。在独立输出目录以 `af81046` 与本次审计 HEAD 复查旧链输入，先固定 Beta.2 参数、用水/基础诊断开关和报告字段，再提取发行者已验签 APK 的规范化 Manifest、资源目录和 DEX 类存在性，准备正式、Beta、只读、内部四份预期矩阵。后续补做本地复现时，勿将同版测试包投入分发，也勿以低版本覆盖手段替代升级用例。

| 阶段 | 前置条件、范围与动作 | 风险和退出验收 | 回退 |
| --- | --- | --- | --- |
| G0 固定旧链基线 | 从本次审计提交开始，核对 `build_preview.py`、`check_release.py` 与发布清单。用同一源码冻结变体、版本、依赖与包形态的对照样本。先验证脚本和设备样本可重复。 | 原产物可能已下架或链路不可达，用发行者留档核对签名基线，记录每项可验证与待验证。留下可重放命令、合成数据和对照表。 | 保持旧链，停止切换，补齐缺失基线。 |
| G1 并行 Java 构建 | G0 后新增 Wrapper、`:core`、`:app`、源集及依赖校验。保留 Python 构建路径。先编 core、只读，再编含用水的 Java APK，开启 Windows 和 Linux 双环境检查。 | AAR、资源合并、SDK 或路径差异。无签名 PR 构建通过且结果与预期源码/资源吻合，现有测试与旧构建仍能运行。 | 回退 Gradle 文件或禁用影子任务，沿用 Python。 |
| G2 用同身份做等效验证 | G1 后接入签名环境、APK 对照、设备校验、报告和发布闸门。变体先做本地验收，随后按现有授权方式走一次 Beta，正式版独立放行。 | 签名或水控边界走偏、版本顺序、跨站发布状态不一致。上表通过，旧包升级与真机清单完成，发布负例可靠阻断。 | 发布前切回旧构建器且重新验收。发布后通过旧构建器打更高代码修复包，保留已发布资产历史。渠道部分失败时停止并修复、同版本同摘要续传。 |
| G3 工作流接入与默认切换 | G2 通过后，改 CI、发布入口及说明。先在可信提交上演练无上传产物和失败场景，再决定是否启用受保护的 Beta 自动化。正式流程继续独立审批。保留有效旧链直到 Beta、正式版各完整走通并验证回退。 | 权限扩张、产物串线或放行脚本被跳过。确认同一提交发行、逐渠道线上回读、源码链接、失败可恢复。 | 关发布任务或恢复旧构建入口，保留现行人工上传流程。 |

### GitHub Actions 设计

仓库已有 Actions 只做检查。若发布方另有 Beta 自动任务，G0 整理其触发、权限、运行器、上传目的地及审批。可为 GitHub 增加受保护的发布工作流。PR/普通 push 继续只读检查并产未签名候选报告。受信任的版本提交进入独立环境，串行分配版本与发布，签名/上传权限仅作用于发布作业，第三方 Action 固定提交 SHA。

正式版使用明确批准的分发任务。Beta 可自动构建并准备上传计划，自动上传须以真机验收、发布者明确授权和 `publish.py` 闸门通过为前提。在受保护的上传步骤绑定 APK/报告/清单摘要，先上传该版本资产再更新对应渠道清单，随后跑远端校验并保存三态记录。GitHub、Gitee、国内站各自独立，可按现有延期流程声明无法发布的渠道。无法纳入自动化的渠道沿用发布者操作。保持标签、回退及安全说明同步，阶段完成后更新受影响的主文档和变更日志。
