# CampusKit 3.0 · G3 默认构建与发布切换

**PASS · 本地默认构建切换。** Windows 上的 Gradle 构建及自动化已可验证。**UNVERIFIED · GitHub Ubuntu 实跑和新签名产物的无上传演练。** Beta 自动发布保留关闭状态，G3 尚未完成线上验收。

G3 在 `refactor/gradle-g1` 实施，基线提交为 `d5f968dccb2d5e810da96788e071b1adbcf5bd9b`。维护者确认 G0–G2 和 Beta.3 手机验收已完成。本轮以 GitHub/Gitee 已发行 Beta.3（1902）为升级基线，不重复 G2 的真机、覆盖安装和功能等效性测试。项目仍为 Java 与原生 Android View。

## 默认构建和版本

- **PASS · 默认入口。** 本机使用 Wrapper 8.13、AGP 8.13.2、Oracle JDK 17.0.12+8、Android API 36 与 Build-Tools 36.0.0。Ubuntu 工作流固定 Temurin 17.0.12+7。直接运行 Wrapper 默认构建 `campusRelease`。Gradle 输出未签名 APK，发行入口 `scripts/build_gradle.py` 调用 Gradle、在受控主机签名并写同批报告。
- **PASS · 统一版本。** 根目录 `release-versions.json` 由 Gradle 与 Python 回退编译器共同读取，正式与 Beta 分别维护版本和说明。当前候选为 Beta.4（1903）、正式 2.6.1（1904），都未发布。Gradle 签名前校验仓库六份清单及 GitHub 线上正式/预览清单的递增规则。
- **PASS · 固定输入。** 临时空目录下载并验证七项现有依赖，包括从固定 PDFBox AAR 提取的 JAR。两条构建链共用 `gradle/legacy-dependencies.sha256`。Gradle 继续使用原有 lockfile 和 strict dependency verification。未升级第三方依赖。

## 本地执行记录

| 项目 | 状态 | 证据 |
| --- | --- | --- |
| Gradle 四种 APK | PASS | `:core:check` 和四个 `:app:assemble…` 退出 0。Release/Beta 保留正常用水，只读包排除用水实现，内部包使用原有隔离包名和设备测试入口。APK 核对组件、权限、DEX、资源表、PDFBox assets 和 JNI 边界。 |
| Beta.4 无上传构建 | PASS | `publish_beta.py --preflight` 通过，`build_gradle.py --offline --channel beta --output <隔离目录>` 输出 2.6.1-beta.4 / 1903 的未签名候选。锁状态修正后重新通过，体积不变。 |
| 正式版无上传构建 | PASS | `build_gradle.py --offline --channel release --output <隔离目录>` 输出 2.6.1 / 1904 的未签名候选，正式变体的产物检查通过。 |
| Python 回退出包 | PASS | 在临时检出使用 G3 配置执行原测试、编译、打包和对齐。在读取签名材料前停止，未签 Beta.4 产物的包名、1903 版本码和敏感信息扫描通过。 |
| JVM / Python / 隐私与静态守卫 | PASS | JVM 原断言 1509 项，诊断文件 6650 项，诊断隐私 692 项，构建形态 7 项，实验探测删除守卫 20 项，WebView 5 项，UI 385 锚点，敏感信息规则元测试 16 项。 |
| 发布一致性 / 上传闸门 / Gradle 发行入口 | PASS | 分别通过 17、6、9 项。覆盖非法版本、拒绝 PR/手动触发发布、缺签名配置或报告、摘要错配、实验探测标记、APK 敏感信息、远端阻断和延期状态。 |
| 工作流静态检查 | PASS | `actionlint` 1.7.12 检查全部工作流通过。已核对普通 CI 权限、Beta 触发与依赖、受保护环境、第三方 Action 固定 SHA，Python 源码语法通过。 |
| 历史 PDF 夹具 | FAIL | 延续 G0/G2 的首项教师字段不匹配，保留原断言。本轮未重跑此历史夹具。 |
| GitHub Ubuntu CI、Gitleaks / CodeQL 的本轮远端执行 | UNVERIFIED | 本地使用 Windows，无可用 WSL 发行版或 Docker。变更未推送，GitHub runner 尚未实跑本轮工作流。 |
| 正式和 Beta 新产物的签名出包 | UNVERIFIED | 本轮未用发行密钥生成新包。签名分支要求干净且可追溯的源码检出。 |
| 新签名校验器的公开样本 | PASS | 匿名下载已发行 Beta.3，已知 APK 摘要及原发行证书的 v2/v3 验证通过。 |
| 签名发布闸门无上传演练 | PASS | 使用已发行的 Beta.3 APK 和隔离的测试报告演练，实际 APK 检查及发布闸门放行到 `PREPARED`，未调用上传命令。用一次性证书签出的 APK 因证书不匹配被阻断。Beta.4 发行签名仍待确认后演练。 |

## 发布、停用与回退

- **PASS · 静态隔离。** 普通分支推送与 PR 使用 Ubuntu 只读作业构建四个未签名 APK。Beta 真实发布仅接受主仓库版本 tag，要求已通过安全扫描的 `main` 提交、成功的本次 CI 和 `campuskit-beta` 发行环境。手动触发仅执行无上传步骤。
- **PASS · GitHub 发布环境。** 已配置 `campuskit-beta`，仅允许 `v*-beta.*` 类型为 tag 的部署，并要求仓库维护者审核。已启用 Beta tag 更新及删除保护。通过 GitHub API 回读确认。固定 `preview` Release 目前可更新。
- **BLOCKED · 首次 GitHub 发布。** 自动发布开关仍未启用。当前为公开个人仓库，没有已登记的签名 runner，也没有可将 runner 限制到受信任发布工作流的组织 runner group。工作流要求匹配专用组，单独设置同名标签不会调度签名。复用现有 Windows 主机的方案是将专用 runner 接入只允许维护者写入的私有发布控制仓库，云端继续承担公开 CI。该方案需另行确认，签名材料留在现有主机。先验证可信提交上的 CI 和当批签名的无上传演练，再单独申请启用。
- **DEFERRED · Gitee 与国内站。** 自动化仅写 GitHub。版本 Release 先存同批 APK、报告、清单，验证草稿后公开，再更新固定 `preview` 清单并按客户端入口远端回读。中途失败保留状态记录与既有版本资产；其他渠道延期不会报告成功。
- **PASS · 正式版入口切换。** 正式版使用 `--channel release --sign`，继续独立走授权、版本 tag、原闸门及三正式、三预览清单校验。实际正式版分发及线上回读为 **UNVERIFIED**。
- **回退。** 关闭自动发布开关并停止在途作业。经批准可用受控 Windows 环境运行 `python scripts/build_preview.py --field-water`，预览再加 `--beta`，版本从同一 JSON 读取。继续走原发布闸门和渠道规则；已发布同版本 APK 保留，新修复按递增编号出包。

## 阶段出口

K1 尚未达到本轮验收条件。先在获准推送的开发分支上跑通 Ubuntu 构建及安全检查，再确认签名隔离方案、用当批发行候选完成无上传演练。首次启用和真实发布单独确认。Gitee 和国内下载站延期不影响 G3 验收。命令和回退步骤见 [构建与发布](../build-and-release.md)。
