# CampusKit 3.0 · G0 旧构建基线

执行日期 2026-12-01。**覆盖升级起点固定为已发行的 `2.6.1-beta.2 / 238`。** G2 从这个同签名 APK 安装并准备数据，再覆盖安装更高 `versionCode` 的候选包。历史正式版 `2.6.0 / 236` 用于补充比较发行身份、旧 SDK 和安全整改前后的差异。

## Git、版本与工具链

- 本地 `main`、`origin/main` 与远端 `refs/heads/main` 均为 `5a87c9e`。本地和远端的 `v2.6.1-beta.2` 标签都解引用到 `af81046`。`af81046..5a87c9e` 只改交接、构建和已知问题文档。正式版 `v2.6.0` 指向 `8dc2541`。启动时没有已暂存或已修改的跟踪文件，首轮三份规划为已有未跟踪文件。
- 本轮发布对照范围为国内下载站及 GitHub。两者的正式清单均为 `2.6.0 / 236`，Beta 清单均为 `2.6.1-beta.2 / 238`。
- 环境为 Windows、Python 3.14.6、JDK 24.0.2、Node 24.18.0、Android SDK 36、Build Tools 36.0.0。Android Java 编译及 core 测试继续用 Java 8 目标。旧链通过 AAPT2、javac、D8、zipalign、apksigner 依次完成构建。保留原 SHA-256 校验的 ZXing 3.5.3、Alipay SDK 15.8.42、PDFBox-Android 2.0.27.0 与 Bouncy Castle 1.87 三组件。许可见 [第三方清单](../../client/THIRD_PARTY.md)。
- 旧链命令使用 `5a87c9e` 的隔离副本、复制的工具与依赖、临时签名身份和本地样本版本。历史发行文件只做只读核验或复制为测试夹具。新样本 APK 与历史发行 APK 的签名身份分开验收。

## 四种现行构建形态

从隔离副本根执行。Windows 上设置 `PYTHONUTF8=1`，确认 `java`、`javac` 与 SDK 实际指向所记录的工具链。所有命令均运行默认测试，不使用 `--skip-tests` 或放宽版本规则的参数。标记顺序为 `WATER_CONTROL` / `DEVICE_TESTS` / `DIAG_BASIC` / `DIAGNOSTICS`。

| 形态 | 本轮命令参数（接在 `python scripts/build_preview.py` 后） | 标记 | 编译和 Manifest | 产物合同 |
| --- | --- | --- | --- | --- |
| 正式形态 | `--field-water --version-name 2.6.2 --version-code 239` | T/F/T/F | Android + core + 生成源码 + field。主包名，增加两项非导出用水 Activity。 | `delivery` 下为命名 APK 与 `.build.json`，`channel=release`、`mode=campus_release`。本轮使用本地签名，属隔离样本。 |
| Beta 形态 | `--field-water --beta --version-name 2.6.2-beta.1 --version-code 240` | T/F/T/F | 源码、组件与权限同正式形态，保持覆盖升级身份合同。 | 同上，`channel=beta`，版本名符合 Beta 规则。本轮使用本地签名。 |
| 只读调试 | `--version-name 2.6.3 --version-code 241` | F/F/T/F | Android + core + 生成源码。主包名，基础 Manifest，无两项用水 Activity 和控制实现。 | 命名 APK 与报告，模式 `scan_device_profile_and_order_query_readonly`，即使 gate 显示测试通过也由发布形态闸门阻断。 |
| 内部诊断和设备测试 | `--field-water --diagnostics --device-tests --version-name 2.6.4 --version-code 242` | T/T/T/T | 另编两组设备测试。测试 Manifest 移除互联网权限与常规 Activity 清单，登记两项用水 Activity、显式测试宿主页及 instrumentation。保留原 provider 与 widget 声明。 | `client/build/preview/account-tests.apk`，`io.qzxy.lite.accounttests`。脚本在写分发报告前返回，缺少已验证发布报告。只开 `--diagnostics` 会走普通报告路径，`diagnostics_detail=true` 由发布闸门阻断。 |

分发形态基础 Manifest 合同包括 `INTERNET`、`ACCESS_NETWORK_STATE`、`CAMERA` 和 `REQUEST_INSTALL_PACKAGES`，安装器 provider 非导出，允许授权 URI，桌面组件三项。签名前扫描源码，并在 DEX 断言用水边界和已删除探测缺席。签名后复扫 DEX、资源、assets 与 native 库。上传前使用 `publish.py` 调用 `publish_gate.py` 复扫 APK，核对渠道、证书、版本、字节数、摘要、构建形态与报告。历史协议探测保持已删除，正常用水和默认暂停的基础诊断保留。报告的 `gate.status` 代表构建测试记录，发布需要独立复核。详见 [发布流程](../build-and-release.md) 与 [安全约束](../security.md)。

### 隔离构建结果

四次复现均串行运行，各命令退出 0，全部完成原脚本门禁、Java 编译、打包、临时签名与 APK 复扫。最初一次试跑有隔离目录内的并发输出冲突，正式记录使用新的隔离目录逐一重跑。下列 PASS 表示旧链构建与静态 APK 对照通过。

| 形态 | 构建 | APK 字节数 | 静态对照 |
| --- | --- | ---: | --- |
| 正式 | PASS | 6,453,183 | 用水控制在 DEX，基础诊断保留，内部诊断标志关闭，无设备测试入口与探测类。 |
| Beta | PASS | 6,453,183 | 与正式形态采用相同发布源码边界。报告渠道为 `beta`。 |
| 只读 | PASS | 6,428,607 | 两项用水 Activity 与控制实现缺席。构建报告记录只读模式。 |
| 内部 | PASS | 6,473,663 | 四项 BuildFlags 均启用，内部测试 instrumentation 在包，探测类缺席，设备测试 APK 无分发报告。真机运行仍为 UNVERIFIED。 |

实际 Manifest、DEX 定义、组件与库计数、摘要和报告绑定结果记录在本轮隔离证据文件 `apk-baseline.json`。四个样本另行运行对齐和 APK 敏感信息复扫，均退出 0。三个普通构建的 APK 摘要及大小均匹配各自报告，`gate.status=passed`。内部包实际包含四项 Activity、一个 instrumentation、三项权限，与发行包的 36 项 Activity、四项权限相区别。本地隔离样本使用临时签名，其签名身份与 Beta.2 不同，无法用于覆盖发行包。

## 原始发行 APK 对照

| APK | 版本与 SDK | 签名和包形态 | 字节数与 SHA-256 |
| --- | --- | --- | --- |
| Beta.2（升级起点） | `io.qzxy.lite.preview`，`2.6.1-beta.2 / 238`，min 28 / target 36 | `apksigner verify --verbose --print-certs` 通过。默认按 API 28 起报告 v3，扩大验签范围至 API 24 时核实 v2、v3 均存在。两项用水 Activity 在包，探测类和设备测试类缺席。报告与 APK 匹配，`gate.status=passed`。 | 6,203,327 · `c51ee3aa6ced7e594cda75138126f26a3c47e195b1b2264a81b7fb2d630ed7c1` |
| 历史正式 2.6.0 | 同 applicationId，`2.6.0 / 236`，min 24 / target 36 | 同一发行证书，默认范围报告 v2、v3。两项用水 Activity 在包，含已知历史探测残留。旧报告缺现行 gate。 | 5,486,527 · `8658a047ab3a5c31a38b7c73d4ed1a5e5a5c357d401ba84c3fa0314478f589b7` |

两包各有 36 项 Activity、一个 provider、三个 receiver、四项权限、一个 DEX、112 个 assets 条目和零 JNI 条目。核对为 APK 实测，优先于文档的通用 v2/v3 表述。签名比较只记录发行证书一致性。本地另存的 `2.7.0-beta.1 / 219` 也能验签，版本代码低于升级起点，并有历史探测残留。文件名和语义版本都不能替代 APK 元数据核验。

Beta.2 报告列出的 183 个输入都与当前原工作区文件字节一致。隔离 Git 检出改变了其中 81 个文本文件的原始字节，按 CRLF/LF 归一后 183 个输入均与原工作区相同。重新构建的正式形态与 Beta.2 具有相同 DEX 字节、相同 assets 内容，以及除版本字段外相同的 Manifest 树。部分 `res/raw` 文本随换行变化，ZIP 条目压缩尺寸有差异。构建原报告的输入字节、封装工具和签名环境需要与功能基线分别保留。

### Gradle 回归时的同源对照

- 使用同一源码和构建形态，记录实际 Manifest 的 ID、SDK、权限、queries、组件及属性。版本按试验对照方案归一。合并结果逐项比对，重点核对授权回调、安装 provider、widget、导出组件与内部测试入口。
- 按实际 DEX 定义检查两套用水入口、基础诊断、设备测试和禁止的实验代码。再比 ZIP 中资源、资源表、PDFBox assets、JNI 及第三方类清单。允许工具链造成的封装差异，权限面与业务入口差异必须解释并验收。
- 对已签包独立计算 APK SHA-256 与字节数并与报告、该渠道清单相互绑定。校验发行证书和 API 28 起所需签名方案、校验 `mode` / `field_water_build` / `experimental_probe_build` / `diagnostics_detail` / `channel` 与本次测试回执。字节等同仅用来确认同一个分发制品。

## 测试执行记录

在隔离副本用仓库原测试入口执行。源码工作树与 SDK 原目录均无需写入。

| 测试 | 状态 | 证据 |
| --- | --- | --- |
| `test_core.py` | PASS | 原脚本退出 0，1509 项。原工作区源码配本轮独立 `-d` 再编一次，产出 83 个 class，同样 1509 项。 |
| `test_build_config.py` | PASS | 7 项。 |
| `test_diag_files.py` | PASS | `QZXY_REQUIRE_SDK=1`，6650 项，无上轮 JAR 访问异常。 |
| `test_diag_privacy.py` | PASS | 692 项。 |
| `test_probe_boundary.py` | PASS | 20 项。 |
| `test_webview_policy.py` | PASS | 5 项。 |
| `test_ui_contract.py` | PASS | 385 个静态锚点。 |
| `test_secrets.py` | PASS | 工作区扫描，退出 0。 |
| `test_secrets_rules.py` | PASS | 16 项。Windows 首跑将子进程输出强设 UTF-8、父进程按 GBK 读取而失败，改为统一 `PYTHONUTF8=1` 后通过。 |
| `test_release_check.py` | PASS | 13 项。隔离副本补入原始 Beta.2 APK 与报告再跑通过，首次因缺夹具退出 1。 |
| `test_publish_gate.py` | PASS | 6 项。首次缺同一发行夹具，复制后通过。 |
| `test_edu_pages.js` | PASS | 4 组，退出 0。 |
| `test_web_extract.js` | PASS | 4 组，退出 0。 |
| `WebCourseCheck.java` | PASS | 原 Java 辅助入口编译并退出 0。 |
| `PdfParserCheck.java`（历史 PDF 字形夹具） | FAIL | 编译通过，使用本机忽略目录旧夹具运行，退出 1，`Course mismatch at 0`。只输出不匹配字段名的诊断确认首行差异为教师字段，原断言保持原样。当前教务课表入口走网页导入。旧夹具及实际课程字段未复制或披露。 |
| 旧正式版现行本地发布复核 | FAIL | `check_release.py --channel release --local`。历史报告的 gate 缺失为 UNVERIFIED，探测形态检查为 FAIL。该样本仅用于历史对照。 |
| Beta.2 本地发布闸门（国内下载站与 GitHub） | PASS | `publish_gate.py --channel beta --version 2.6.1-beta.2` 采用原发布记录的渠道范围。报告、APK 复扫、签名和范围内清单一致性均通过。 |
| Beta.2 线上一致性（国内下载站与 GitHub） | PASS | `check_release.py --channel beta --remote` 按本轮范围运行，两处发布清单及 APK 通过只读核对。 |
| 正式渠道线上一致性（国内下载站与 GitHub） | PASS | `check_release.py --channel release --remote`，范围内的清单和 APK 只读校验通过。 |
| 设备 instrumentation、真机清单 | UNVERIFIED | `adb devices` 为空。APK 形态验证与运行时覆盖升级是独立证据。 |
| Gitleaks / CodeQL、历史完整扫描 | UNVERIFIED | 现有 CI 工作流继续负责，未运行该工作流。 |

第一轮 javac 异常已经消除于本轮可重现环境。同一 JDK、同一工作区源码指向新输出目录可编可跑，现有 class 输出目录与 SDK JAR 的常规属性可读。第一轮同时有写 class 和读取 SDK JAR 的拒绝记录，证据指向旧执行访问环境，无法回溯确认当时有无具体文件锁。业务断言和脚本均原样执行。

## G1 与 G2 准入

**G1** 从当前旧链报告和 APK 获取对照，保留 Java、原生 View、版本语义和 Python 路线。先建 Wrapper 与 `:core`，接入原 `CoreTests.main` 和静态门禁，再映射 `:app`、只读构建、campus 正式/Beta 和内部变体。先比较未签产物 Manifest、DEX、资源和依赖，保留独立输出路径。Windows 与 Linux 上验证构建工具及锁定，现有 Python 回归继续通过。CI 无签名构建不得得到可发布报告。为每个包写下允许和禁止的组件、权限与代码存在性断言。

**G2** 需要经过受控签名后的同源对照与真实升级。以 Beta.2 / 238 预置多课表和历史备份、外观与更新偏好、合成或授权账号、widget 和待核实状态，分别覆盖到更高代码的 Beta 与正式候选，在 API 28 与 API 35/36 真机上读写验证。保留密钥身份、数据格式、用户授权与不重复写入。验证错签、低版本、损坏包、旧报告与新 APK 混配、缺用水、混入探测或内部测试、跳过测试都会被阻断。完成项目 [真机验收](../real-device-acceptance.md) 后才允许进入发布决策。失败时切回原构建器，已对外版本的恢复采用相同签名和更高版本代码。

**G0 基线完成，具备启动 G1 并行构建的条件。** 当前有效发布测试通过且四种形态可复现。历史 PDF 夹具的不一致仍作为独立失败保留，涉及该旧解析路径或移除 PDF 依赖的变更需复核。缺少设备使 Beta.2 同签名覆盖安装、Keystore、待核实记录恢复及系统交接保持 UNVERIFIED，这些都属于 G2 通过条件。下一轮从 [Gradle 迁移计划](02-gradle-plan.md) 的 G1 开始，先搭建独立输出的 Java core 回归，再做只读与正式形态的未签产物比对。
