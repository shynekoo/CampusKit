# CampusKit 3.0 · G1 并行 Gradle 构建

基线为 `5a87c9e`，开发分支为 `refactor/gradle-g1`，原四份规划与 G0 记录继续保留。升级起点为已发行的 `2.6.1-beta.2 / 238`，本轮构建产物只用于 G1 静态对照。

**G1 完成。** Windows 上使用 Gradle Wrapper 通过严格依赖校验并生成四种未签名 APK。原 Python 链在隔离副本生成同样四种形态。本轮未发现新增未解决的测试失败。

## 工程结构与工具链

- 根项目使用 Gradle Wrapper 8.13、AGP 8.13.2，在 Windows 上使用 Oracle JDK 17.0.12。Android 编译目标为 Java 8，`:core` 用 `--release 8`。Android SDK 的 compile/target 为 36，min 为 28，SDK Build Tools 指定 36.0.0。Gradle 与 AGP 版本组合见 [Android 官方兼容表](https://developer.android.com/build/releases/agp-8-13-0-release-notes)。
- `:core` 映射 `client/core/src` 与 `client/core/test`。`:core:check` 运行原 `CoreTests.main`，失败会使 Gradle 任务失败。`:app` 复用 `client/android/src`、`res`、Manifest 和原测试/用水目录。Gradle 的辅助 Java 类与派生的构建输入分别位于 `gradle/src` 和 `build/app/legacy-inputs`。
- 构建输出位于根 `build/app/outputs/apk/`。由 Gradle 单独生成候选版本，四种默认值与 G0 矩阵一致。可用 `-Pg1.<变体>.versionName=<值>`、`-Pg1.<变体>.versionCode=<值>` 指定对照输入，沿用 Python 校验函数，版本代码须高于当前已分发上限。

| 变体 | 标记（用水 / 设备测试 / 基础诊断 / 详细诊断） | 默认对照版本 | 应用 ID |
| --- | --- | --- | --- |
| `campusRelease` | T / F / T / F | `2.6.2 / 239` | `io.qzxy.lite.preview` |
| `campusBeta` | T / F / T / F | `2.6.2-beta.1 / 240` | `io.qzxy.lite.preview` |
| `readonlyDebug` | F / F / T / F | `2.6.3 / 241` | `io.qzxy.lite.preview` |
| `campusInternal` | T / T / T / T | `2.6.4 / 242` | `io.qzxy.lite.accounttests` |

内部设备测试形态移除互联网权限，登记既有 instrumentation。APK 的名称和组件由构建后检查核验。原 Python 构建、生产签名和线上更新清单保持原有入口。

## 依赖与闸门

应用依赖继续使用本地 SHA-256 固定的 ZXing 3.5.3、支付宝 SDK 15.8.42、PDFBox-Android 2.0.27.0 与 Bouncy Castle 1.87。派生 JAR 逐字节复制原依赖的 class 条目，沿用 Python 构建仅由 D8 读取类、APK 不引入 JAR 服务注册信息的行为。支付宝由 Gradle 兼容类把 SDK 的三个字符串 ID 转接到原资源，组件来自现有 Manifest。PDFBox 的 assets 继续由原 AAR 提取。Gradle 依赖校验与 Wrapper 校验独立于这些本地文件摘要。

Gradle `assemble` 先执行原 JVM 断言及 Python 源码、诊断、WebView、UI 和探测边界守卫。打包后复用旧水控 DEX 边界检查，独立检查 Manifest、设备测试类并复扫 APK。G1 APK 均为未签名样本，发布仍由现有 Python 签名与闸门控制。Android SDK 路径和 classpath 分隔符的诊断测试适配同时支持 Windows 与 Linux。

`gradle/verification-metadata.xml` 固定从官方源解析的构建工具、插件传递依赖和元数据，项目锁文件记录已解析的配置。app 的四条运行 classpath 使用同一个 `:core` 与同一组固定的本地应用 JAR。已核对官方 Wrapper JAR SHA-256，源码守卫对该路径按精确摘要校验，普通 JAR 和改动过的 Wrapper 仍会被拦下。

## 复现命令

先设置 JDK 17 的 `JAVA_HOME` 与 Android SDK 位置，准备 [第三方清单](../../client/THIRD_PARTY.md) 所列本地输入。在 Windows 执行以下命令，Linux 可将入口换为 `bash ./gradlew`。

```powershell
.\gradlew.bat :core:check :app:assembleCampusRelease :app:assembleCampusBeta :app:assembleReadonlyDebug :app:assembleCampusInternal
```

Python 侧按 [G0 基线矩阵](04-g0-baseline.md) 在隔离副本使用同版参数，使用一次性本地签名。G1 APK 和既有发行 APK 的签名身份是两项独立的证据。

首轮 AGP 初始化补装了本机 SDK 的 Platform-Tools 37.0.3。G1 随后关闭 AGP 的自动 SDK 安装并改由作者显式准备。Gradle 8.13 使用缓存中的预校验官方发行包。资源路径保留选项在 AGP 8.13.2 可用，升级到 AGP 9 前需重新核对资源包形态。

## Windows 双构建对照

| 形态 | Python | Gradle | Gradle 字节数 | APK 边界 |
| --- | --- | --- | ---: | --- |
| `campusRelease` | PASS | PASS | 6,023,106 | 两项用水 Activity，基础诊断，四项权限。 |
| `campusBeta` | PASS | PASS | 6,023,086 | 用水与基础诊断同正式形态，Beta.1 候选版本元数据正确。 |
| `readonlyDebug` | PASS | PASS | 6,061,326 | 34 项 Activity，无用水控制实现。用此包运行 campus 形态核验会被拒绝。 |
| `campusInternal` | PASS | PASS | 6,043,514 | 四项 Activity、三项权限、一个 instrumentation，测试类与详细诊断在内部构建编入。 |

最终 Gradle 命令额外使用 `--offline --dependency-verification strict`，退出 0。四个候选的 `zipalign -c 4` 均通过，独立验签均因候选尚未签名而返回非零。四种 APK 均通过产物敏感信息复扫，均无历史探测类。

四对 APK 的 applicationId、候选版名、版本代码、min/target SDK、权限、组件和 queries 对应。解析后的 Manifest 树中，AGP 新增 `extractNativeLibs=false`，两边均无 JNI。33 个 Android 资源条目路径一一对应，112 个 assets 内容逐字节一致。DEX 定义对照未发现原有业务或第三方具名类缺失。Gradle 侧的 `BuildConfig` 与编译器合成类存在差异，APK 还包含 AGP 构建和版本控制元数据。

## 自动化测试

| 检查 | 结果 |
| --- | --- |
| Gradle `:core:coreAssertions` 与 Python `test_core.py` | PASS，各 1509 项 JVM 断言。 |
| Python 构建配置、探测删除守卫 | PASS，分别 7 项、20 项。 |
| Python 诊断隐私、诊断文件 | PASS，分别 692 项、6650 项。Gradle 要求 SDK，诊断文件测试实跑。 |
| Python WebView、UI 守卫 | PASS，分别 5 项、385 个锚点。 |
| 敏感信息及规则元测试 | PASS，源码/未跟踪文件扫描、规则元测试 16 项和四个候选 APK 扫描。官方 Wrapper、篡改样本与其他路径 JAR 的边界检查通过。 |
| 发布一致性与上传闸门测试 | PASS，分别 13 项、6 项。使用既有发行夹具，四个 G1 APK 只走候选验证。 |
| 两个 Node 解析测试 | PASS，各四组。 |
| 旧 PDF 字形夹具 | FAIL，沿用 G0 已记录的教师字段不匹配，断言未改动。 |
| Linux 完整构建、Android 设备测试、覆盖安装及设备端真实交接 | UNVERIFIED。本机实跑为 Windows，Linux AAPT2 已补官方制品摘要。 |

独立 Python 回归复跑在 JDK 24 下执行。Windows 上的 Gradle 离线回归使用 JDK 17，分发和调试候选均通过原有源码与 APK 验证。

## G2 的验证范围

Windows 并行构建、现有回归和候选静态对照已满足启动 G2 的条件。Linux 完整构建随 G2 补验。

在受控发布签名环境从 Beta.2 / 238 做真实覆盖升级，在 API 28、35、36 代表机型验证课表、备份、Keystore、账号、待核实订单、授权跳转与回调。对同源的已签候选重复验证 APK 签名、产物 SHA-256、报告绑定与发布闸门。G0 已知的历史 PDF 字形夹具教师字段差异继续记 FAIL，现有断言原样保留。
