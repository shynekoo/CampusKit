# CampusKit 3.0 · G2 构建等效性与覆盖升级验证

日期为 2026-12-01。开发分支为 `refactor/gradle-g1`，HEAD 为 `5a87c9e`。沿用该分支工作区尚未提交的 G1 配置，两套构建均从本轮隔离的源码副本运行。原发布清单、发行 APK、G0/G1 文档和证据留在原处。

## 运行条件

| 检查 | 状态 | 证据 |
| --- | --- | --- |
| 两套构建入口及基线 | PASS | 原 Python 脚本、Gradle Wrapper、依赖锁和 G0 证据在场。本轮隔离输出使用独立目录。 |
| 升级起点发行包 | PASS | `2.6.1-beta.2 / 238`，applicationId 为 `io.qzxy.lite.preview`。现有本机发行签名证书已和该 APK 的单一证书在内存中完成比对。起点 APK 经 `apksigner verify` 验证 v2/v3。 |
| Android 测试设备 | UNVERIFIED | `adb devices` 列表为空。 |
| Linux 完整构建 | UNVERIFIED | WSL 可执行文件存在，但发行版列表为空，未找到 Docker 或 Podman。 |

## 对照输入与判据

| 形态 | 测试版名 / versionCode | 应用 ID | 标志（用水 / 设备测试 / 基础诊断 / 详细诊断） |
| --- | --- | --- | --- |
| `campusRelease` | `2.6.5 / 251` | `io.qzxy.lite.preview` | T / F / T / F |
| `campusBeta` | `2.6.5-beta.1 / 252` | `io.qzxy.lite.preview` | T / F / T / F |
| `readonlyDebug` | `2.6.6 / 253` | `io.qzxy.lite.preview` | F / F / T / F |
| `campusInternal` | `2.6.7 / 254` | `io.qzxy.lite.accounttests` | T / T / T / T |

测试版本只用于对照。Python 侧启用与 [G0 矩阵](04-g0-baseline.md) 相同的形态参数，并用一次性本地签名走完整原构建。Gradle 侧使用 Wrapper 8.13、AGP 8.13.2、JDK 17、SDK 36 和严格依赖校验，运行 `:core:check` 与四个 `assemble` 任务，使用 `-Pg1.<变体>.versionName` / `versionCode` 传入同一组版本。原 Python 使用 JDK 24。

## 产物与自动化

| 形态 | Python | Gradle | Gradle 未签名包字节数 | APK 边界 |
| --- | --- | --- | ---: | --- |
| `campusRelease` | PASS | PASS | 6,023,258 | 两项用水 Activity，基础诊断，四项权限。 |
| `campusBeta` | PASS | PASS | 6,023,242 | 两项用水 Activity，基础诊断，四项权限。 |
| `readonlyDebug` | PASS | PASS | 6,061,478 | 34 项 Activity，控制实现缺席。 |
| `campusInternal` | PASS | PASS | 6,043,666 | 四项 Activity、一个 instrumentation、三项权限。 |

- **PASS · 身份与 Manifest。** 四对 APK 的应用 ID、版名、版本代码及 SDK 一致，minSDK 为 28，target/compile SDK 为 36。解码后进一步对照权限、组件、导出属性、查询声明及回调筛选器，差异为 AGP 生成的 `extractNativeLibs=false`。四对 APK 的 JNI 条目均为 0。
- **PASS · DEX、依赖和资源。** 原有具名业务及依赖类均保留。两套工具链生成的合成类有所不同，Gradle 增加 `BuildConfig` 与构建、版本控制元数据。每对 APK 的 33 个 Android 资源条目路径相同，8 个原始资源和 112 个 assets 内容逐字节一致，应用依赖沿用固定 SHA-256 的原二进制输入。
- **PASS · 构建边界。** 四对生成的 BuildFlags 逐项一致。发行形态保留用水及默认暂停的基础诊断，内部细节与设备测试入口限定在内部构建，所有候选通过已删除探测的源码及产物检查。Gradle 严格依赖验证和四个 APK 守卫均通过，Python 四个原构建入口均退出 0。
- **PASS · 回归。** JVM 断言 1509 项，构建开关 7 项，探测删除 20 项，诊断隐私 692 项，文件轮转等 6650 项，WebView 5 项，UI 静态守卫 385 项，敏感信息守卫规则 16 项。发布一致性 13 项和上传闸门 6 项均通过。两个 Node 解析测试各四组通过，`WebCourseCheck` 退出 0。
- **FAIL · 历史 PDF 夹具。** 本轮使用现有夹具重跑 `PdfParserCheck`，仍在第一项课程比对退出 1，和 G0 记录一致。原断言保持原样。暂无新增自动化失败。

## 隔离签名

**PASS · 发行身份和签名方案。** G2 正式与 Beta 测试包分别为 `251` 和 `252`，均高于 `238`。两包在既有受控环境签名，与 Beta.2 的证书一致，v2/v3 验签、对齐检查和签名后 APK 扫描通过。密钥与口令留在原签名环境。签名文件保存在隔离测试目录。

**PASS · 签名后内容与发布阻断。** 两个已签测试包的 ZIP 条目内容均与各自未签包一致。将测试包路径交给本地发布闸门，并保持分发报告缺失，两次均返回非零且 `can_publish=false`。隔离证据中 `apk-comparison.txt` 保存四对包对照，`gate-validation.json` 保存签名、包身份及闸门判定，证据仅记录证书是否相同。

## 设备验收

| 测项 | 状态 | 本轮边界 |
| --- | --- | --- |
| Beta.2 覆盖安装至正式或 Beta 测试包 | UNVERIFIED | 无已连接设备，未执行安装命令。 |
| 课表、主题、偏好、账号和 Keystore 加密数据 | UNVERIFIED | 未观测升级前种子数据与升级后读写。 |
| 诊断设置、日志、数据备份及待核实记录 | UNVERIFIED | 文件和状态机自动化不能代替升级后的设备读写。 |
| 今日、教务登录与成绩、学业、评价展示 | UNVERIFIED | 无设备运行结果。 |
| 慧生活、趣智校园、扫码、相册识别、支付宝授权返回 | UNVERIFIED | 无设备回调或账号实测结果。 |
| 桌面课表组件、应用内更新及安装器 | UNVERIFIED | 已做产物组件对照，未运行跨组件交接。 |
| 返回手势、旋转、深色模式 | UNVERIFIED | 未运行界面交互。 |
| 真实支付、用水、评价提交 | UNVERIFIED | 由用户明确批准后手动执行。 |

## 现有失败与 G3 准入

**BLOCKED · G2 整体与 G3 切换。** APK 静态等效与同签名校验已通过。G2 尚缺设备实测。待以 Beta.2 / 238 为起点完成覆盖安装、数据留存、系统回调和 [真机验收](../real-device-acceptance.md) 后，再判断 G3 准入。

G2.1 改用签名 Beta.3 的下载和应用内更新流程收集上述设备证据，手机验收与发布状态在 [Beta.3 验收记录](07-beta3-acceptance.md) 跟踪。原 G2 测试包因没有发布构建报告，且其版本不对应原有发布清单，未通过发布闸门。

**PASS · Beta.3 分发和手机安装。** GitHub 与 Gitee 已发布同一份 Gradle 签名包，`versionCode=1902`，并更新各自固定预览清单。两渠道匿名回读已核对实际 APK 摘要和预览清单。用户反馈安装成功，安装前版本、是否直接覆盖、数据留存及业务回归继续为 UNVERIFIED。
