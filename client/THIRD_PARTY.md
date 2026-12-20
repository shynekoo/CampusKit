# 第三方组件与许可证

本文件记录项目实际使用的第三方组件、它们的许可证与分发方式。

- 项目自身代码采用 **MPL-2.0**，见仓库根目录 [`LICENSE`](../LICENSE) 与 [`docs/licensing.md`](../docs/licensing.md)。
- 下列组件**各自适用原有许可证，不属于项目自有 MPL-2.0 的授权范围**，不得改标为 MPL。
- 组件以二进制依赖（`tools/` 下按 SHA-256 固定）或未修改的许可证原文形式进入仓库；随包附带的原文在 `client/android/res/raw/`。

| 组件 | 版本 | 许可证 | 用途 |
| :-- | :-- | :-- | :-- |
| ZXing Core | 3.5.3 | Apache-2.0 | 二维码解码 |
| PDFBox-Android | 2.0.27.0 | Apache-2.0 | 教务 PDF 课表解析 |
| Bouncy Castle（bcprov / bcpkix / bcutil） | 1.87 | MIT | PDFBox 的加密依赖（当前源码无调用点） |
| 支付宝 SDK | 15.8.42 | 官方 SDK 条款（AAR 内不含 LICENSE 文件） | 慧生活登录、充值、免密扣费 |
| Kotlin 运行库与编译工具 | 2.3.10 | Apache-2.0 | 更新日志的 Kotlin 运行库随 Gradle APK 分发；Kotlin Gradle 插件与 Compose 编译器仅用于构建 |
| AndroidX Compose、Material 3 及 AndroidX 传递依赖 | Compose BOM 2025.10.01；精确版本见 `android/gradle.lockfile` | Apache-2.0 | 更新日志的 UI、动画、生命周期和保存状态；通过 Google Maven 获取，随 Gradle APK 分发 |
| 橘猫快跑背景音乐（3 首 mp3 片段） | 曲目与来源见 `games/orange-cat-run/README.md` | 著作权归原权利人所有，不在本项目 MPL-2.0 授权范围内 | 非商业个人学习与演示素材；构建时 Base64 内嵌进 APK 的 `assets/orange-cat-run/index.html` |

K1 的 Gradle 依赖使用锁文件和 `../gradle/verification-metadata.xml` 记录版本与摘要。原上游许可条件继续适用。 [Kotlin 许可](https://github.com/JetBrains/kotlin/blob/v2.3.10/license/LICENSE.txt) · [AndroidX 许可](https://github.com/androidx/androidx/blob/androidx-main/LICENSE.txt)

G1 构建工具使用 Gradle Wrapper 8.13 和 Android Gradle Plugin 8.13.2。仓库随附 Apache-2.0 的上游 Wrapper 脚本及 JAR，并保留 JAR 内许可文本。Gradle 与 AGP 通过各自上游仓库获取，校验信息存于 `gradle/`，构建工具本身不随 APK 分发。

> 支付宝 SDK 的授权条件来自支付宝开放平台的服务条款；本仓库没有取得其开源许可证文本，**既不认定为 MPL，也不按 Apache / MIT 处理**。分发含该 SDK 的 APK 前请自行核对平台的分发要求。

## ZXing Core 3.5.3

二维码解码使用 ZXing Core，Apache License 2.0。项目：https://github.com/zxing/zxing/tree/zxing-3.5.3

构建依赖路径：tools/zxing/core-3.5.3.jar

下载：https://repo.maven.apache.org/maven2/com/google/zxing/core/3.5.3/core-3.5.3.jar

SHA-256：8d8064c1636fdaef7189dd9055c7d59950a8940a12f2293956446ec3c109fd82

最低 Android API 28（与本项目当前 minSdk 一致）。解码只在本机进行，不通过该库上传图片。

## PDFBox-Android 2.0.27.0（0.6.1 起）

PDFBox-Android 2.0.27.0（Apache-2.0），项目 https://github.com/TomRoush/PdfBox-Android 。AAR 下载地址：https://repo.maven.apache.org/maven2/com/tom-roush/pdfbox-android/2.0.27.0/pdfbox-android-2.0.27.0.aar 。将其 classes.jar 解压至 tools/pdfbox/classes.jar；构建脚本将 AAR 内 assets 一并打包。

其声明的 Bouncy Castle 依赖为 bcprov、bcpkix、bcutil 的 jdk15to18 分支，本项目固定在 **1.87**（MIT，来自 Maven Central 的 org/bouncycastle 目录），放入 tools/pdfbox。所有依赖 SHA-256 固定于 scripts/build_preview.py，构建时校验。许可证随 APK 存放于 res/raw/pdfbox_license.txt 和 res/raw/bouncycastle_license.txt。

漏洞与处置：1.72 受 CVE-2023-33202（`PEMParser` 解析构造的 ASN.1 造成 OOM，1.73 修复）与 CVE-2025-8916（`PKIXCertPathReviewer` 无上限分配，1.79 修复）影响。2026-12-01 已升级到 **1.87**，两个 CVE 均已修复。

可达性：教务 PDF 导入路径在 2.1.1 已删除（`TimetablePdfReader` 一并移除），当前 `client/` 源码没有任何 `com.tom_roush` 或 `org.bouncycastle` 的直接引用，这两个 CVE 要求的 `PEMParser` / `PKIXCertPathReviewer` 也没有调用点，因此 **实际不可达**。依赖仍随包分发（约 8 MB 的死代码），清理它需要单独的构建范围变更，列入后续计划，不在本轮改动内。升级后已做静态核对：PDFBox `classes.jar` 引用的 34 个 BC 类型在 1.87 中全部存在。

PDF 只在本机临时缓存并读取文字，读取结束删除临时文件；不上传 PDF，不存储教务密码。当前适配河北工程大学教务系统七列文字表格 PDF，图片扫描版和未支持的周次格式会提示失败。

## Alipay SDK 15.8.42（2.3.2 起）

支付宝官方 Android SDK（`com.alipay.sdk:alipaysdk-android`），用于慧生活登录页的「支付宝一键登录」。

下载：https://repo.maven.apache.org/maven2/com/alipay/sdk/alipaysdk-android/15.8.42/alipaysdk-android-15.8.42.aar

SHA-256：a6c301708b59a3a7cda843cf02e7b3b0b44afd96819f0a18890322e9868abf28

放在 `tools/alipay/`，构建时校验哈希。没有 Gradle，所以 AAR 里的三件事是手工合并的：`classes.jar` 进 javac 与 d8；`AndroidManifest.xml` 里的 6 个 Activity、`org.apache.http.legacy` 与两条权限抄进 `client/android/AndroidManifest.xml`；`res/values` 里那三条字符串抄进 `client/android/res/values/alipay_sdk.xml`，并用 `aapt2 link --extra-packages com.alipay.sdk` 生成 SDK 自己的 `R`。

授权串（`AlipayLogin.AUTH_INFO`）来自慧生活官方 3.1.5 的登录页，是**他们的** appid 与私钥签名，不是本项目的凭据，也不由本项目控制其有效期。它是客户端固定常量（随官方 APK 公开分发），因此无法被本项目「保管」或「吊销」；能改变它状态的只有慧生活轮换应用私钥。定性、危害边界与为什么暂时保留，见 `docs/security.md`「已知残留风险」。

## 许可归属需要单独记录的内容

- 支付宝 SDK 未附带许可证文本（见上表说明），其分发条件以支付宝开放平台条款为准。
- 协议与地址常量（`Life798Qr`、`PickupCodeLinks` 等）来自 `nocookies111/life-798`、`yimeifun/PickTool` 等第三方项目与真机实测，文件注释保留来源；这些常量不改变相关第三方项目的许可归属。
- 对第三方应用做静态分析或网络调试所得的代码不在本仓库中（`client/build/` 已被 `.gitignore` 排除），也不受本项目许可证覆盖。
