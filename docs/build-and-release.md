# 构建与发布

## 日常 Beta 快速发布

Beta 只有一条发布入口：`scripts/beta_release.py`。它不重复实现构建或上传，而是调用现有的 `build_gradle.py`、`publish.py`、`publish_gate.py` 和 `beta_channels.py`，把版本校验、Gradle 构建、本地签名、APK 验签、安全闸门、Git 提交与推送、版本 tag、Release 上传和清单同步串成一次调用。开发完成后只需一句「发布 Beta.X」，执行：

```bash
python scripts/beta_release.py release 2.6.1-beta.9 --notes "这一版用户能看到的变化"
```

这一条命令覆盖提交、构建、签名、推送、tag、Release、APK 上传与清单同步，不再逐项请求确认。工作区有未提交改动时会先列出并提交，再开始构建。首次登记版本用 `--notes` 写更新日志；已有同批签名产物时用 `--delivery <交付目录>` 导入，不重复出包。

### 两个阶段

需要先装机验收时拆成两步，两步共用同一份计划、签名包与授权指纹：

```bash
python scripts/beta_release.py prepare 2.6.1-beta.9 --notes "…"          # 构建 + 签名 + 闸门
python scripts/beta_release.py publish 2.6.1-beta.9 --approve 2.6.1-beta.9
```

- `prepare` 结束时打印安装包路径、SHA-256 和下一步命令，此时没有任何远端写入。
- `publish` 的授权短语就是版本号，与 `prepare` 打印的一致；版本号或产物摘要变化都会被拒绝。
- 产物与提交记录在 `build/beta-publish/<版本>/plan.json`，`state.json` 记录各渠道状态。

### 授权边界

一次授权覆盖该版本范围内的本地提交、分支推送、版本 tag 与 Release 上传，不覆盖其他版本、历史 Release 清理或正式版发布。授权前集中展示版本名、版本号、源码提交、渠道地址和 APK 摘要。签名口令只从本机凭据管理器读取，或在本机做一次无回显输入，不写入文件、日志或仓库。

### 渠道与顺序

GitHub 与 Gitee 独立处理。同一版本的两个渠道使用同一份签名 APK，SHA-256 必须一致；每个渠道先上传 APK 与构建报告，再更新自己的 `preview/beta.json`。缺少 Gitee 令牌时该渠道记 DEFERRED，不阻塞已核验渠道。

### 失败与续传

- 状态只有 PASS / DEFERRED / UNVERIFIED，DEFERRED 不等于发布成功，不会写成 PASS。
- 用同一条命令续传：已上传且摘要一致的附件不重传，同名不同内容会被阻断，不会覆盖已发布的其他内容。
- 清单类错误可能是 CDN 缓存滞后：脚本优先通过渠道 API 读取资产并重试比对，不必手工改清单。
- GitHub 附件通过发行 API 获取下载地址，大附件分段回读。任何范围或长度异常都不会作为完整附件使用，发布仍以完整文件的字节数和 SHA-256 为准。
- 确认没有发布进程后再清理残留的 `build/beta-publish/.active` 锁。

### 构建环境

Gradle 构建使用仓库自带的 `tools/gradle-g1-jdk/jdk-17.0.12`。系统 PATH 若指向 JDK 24，`:core:check` 在创建 `Test` 任务时会报 `Type T not present`，与代码无关。

以下是逐项手工操作与 Python 回退链，仅在统一入口不可用时作为维护参考。

## 工具链（实际）

- 默认使用 Gradle Wrapper 8.13、AGP 8.13.2、JDK 17 和 Android SDK 36 / Build-Tools 36.0.0。Java 和 Kotlin 的 JVM 字节码目标为 8。Compose 页面使用 Kotlin/Compose Compiler 2.3.10 和 Compose BOM 2025.10.01。Gradle 可用 `-PlegacyChangelog=true` 回退更新日志，用 `-PlegacySettings=true` 回退 K2 四页，用 `-PlegacyMain=true` 回退 K3 主界面，用 `-PlegacyK4=true` 回退教务、评价和诊断页面。Python 回退使用旧 View。
- 旧 Windows Python 编译链使用 JDK 24 和同一 Android SDK。需要回退时用 `scripts/bootstrap_android.py` 恢复工具，再运行 `scripts/build_preview.py --field-water`；Beta 追加 `--beta`。`bootstrap_android.py` 按当前系统的 host-os 从 Google 仓库清单选包并校验和，Windows 与 Linux（GitHub CI 无预装 `sdkmanager`，两个工作流均调用它）都可用；Linux 下解包后需补执行位。回退产物须通过同一上传闸门，且仍需发布批准。
- 第三方依赖按 SHA-256 固定在 `tools/`：ZXing 3.5.3、PDFBox-Android 2.0.27.0、Bouncy Castle 1.87、支付宝 SDK 15.8.42（手工合并 AAR）。见 [`../client/THIRD_PARTY.md`](../client/THIRD_PARTY.md)。

## 默认 Gradle 构建

在 `ANDROID_HOME` 指定 SDK 路径，并安装 API 36 和 Build-Tools 36.0.0。本地直接调用 Wrapper 也可用 `local.properties`。首次构建用 Python 3.11 运行 `scripts/test_secrets.py --untracked` 和 `scripts/fetch_gradle_inputs.py`。恢复脚本只从固定 Maven 路径取文件，按 `gradle/legacy-dependencies.sha256` 验证摘要。Wrapper 分发包与外部 Gradle 依赖也执行摘要校验。 [Gradle 发布校验值](https://gradle.org/release-checksums/)

```powershell
.\gradlew.bat :core:check :app:assembleCampusRelease :app:assembleCampusBeta :app:assembleReadonlyDebug :app:assembleCampusInternal
```

Linux 可用 `bash ./gradlew` 加同一组任务。直接执行 Wrapper 默认构建 `campusRelease`，未签名 APK 输出在 `build/app/outputs/apk/`。Gradle 先跑 JVM 断言与 Python 守卫，再验证每个 APK 的身份、Manifest、DEX、资源、assets 和 JNI 边界，并复扫敏感信息。

G2.1 的 Beta.3 单独验证 Gradle 发行候选。使用 `campusBeta` 生成未签名 APK，按原发行证书 v2/v3 签名后复查，再以同一 APK、构建报告及拟发布清单运行原发布闸门。局部渠道发布时，闸门使用首个未延期渠道的清单核对 APK。全部渠道延期、活跃清单缺失或 APK 与报告不符仍会阻断。该预览的待验项目见 [Beta.3 验收记录](migration/07-beta3-acceptance.md)。

## 常用命令

日常开发按 [测试与 CI](../AGENTS.md#4-测试与-ci) 选择相关测试。涉及构建系统或发布流程的改动，按该节完成基础套件与适用的专项验证。实际出包和发布执行本页规定的完整检查。

```bash
python scripts/bootstrap_android.py            # 首次准备 SDK
python scripts/test_core.py                    # 1509 项 core 断言
python scripts/test_build_config.py            # 构建开关 7 项
python scripts/test_diag_privacy.py            # 诊断隐私 692 项
python scripts/test_diag_files.py              # 日志轮转/上限/清空/过期清理实跑（需 Android SDK）
python scripts/test_webview_policy.py          # WebView 守卫 5 项
python scripts/test_ui_contract.py             # UI 契约守卫（385 锚点）
python scripts/test_secrets.py                 # 公开仓库红线：禁用盐值 / 凭据形态 / 被跟踪但忽略的文件
python scripts/test_secrets_rules.py           # 守卫元测试：假凭据必须被抓，协议常量不得误报
python scripts/test_release_check.py           # 发布一致性：清单 / APK / 签名 / 摘要 + 失败注入
python scripts/test_publish_gate.py            # 上传前闸门：调试包与篡改产物必须阻断
python scripts/test_gradle_release.py          # Gradle 发行入口失败路径
python scripts/build_gradle.py --channel beta --output build/dist/beta-unsigned
python scripts/publish.py --channel beta --version 2.6.1-beta.2 --dry-run \
    --defer beta-gitee.json --defer-reason "Gitee 本轮不发布"   # 上传前闸门（不上传）
python scripts/check_release.py --channel beta --local    # 单独校验产物与六份清单
```

`build_preview.py` 默认调用 `test_core` / `test_build_config` / `test_probe_boundary` / `test_diag_privacy` / `test_diag_files` / `test_webview_policy` / `test_ui_contract` / `test_secrets_rules`（全部记入 `.build.json.gate`）。加 `--skip-tests` 会跳过内置测试，仅用于排障——但 `test_secrets.py` 在打包前**无条件**运行，`--skip-tests` 跳不过；打包后还会用 `--apk` 复查产物（dex、assets、资源表、native 库）。复查不通过时脚本会删掉刚签好的 APK 再退出，避免发布步骤按文件名捡到一个带盐值的包。这是 Beta 自动发布前的最后一道闸门。

`test_diag_files.py` 要用 `android.jar` 编译 `DiagFiles`。单独运行且缺 SDK 时会报告 SKIP；CI 安装 SDK 后由 Gradle 带 `QZXY_REQUIRE_SDK=1` 重跑，缺失即失败。Python 回退出包也执行此硬检查。

### 上传前闸门（必须在任何上传动作之前）

`build_gradle.py` 与回退脚本把实际跑过的检查写进 `.build.json` 的 `gate` 字段：`status=passed` 表示
全部适用测试通过，`status=skipped` 表示用了 `--skip-tests`（只能内部调试）。产物敏感信息复查不通过时
APK 与同名 `.build.json` 一起删除，避免「新 APK + 旧 gate 报告」被按文件名捡走。

发布一律从 `python scripts/publish.py --channel <beta|release> --version <版本> --dry-run` 进入：
它先调用 `scripts/publish_gate.py`，后者独立读取 gate、复扫 APK 敏感信息、调用 `check_release.py`
校验包名 / versionCode / 签名证书 / 字节数 / SHA-256 与六份清单；任一 FAIL / UNVERIFIED / 缺结果就
阻断，`publish.py` 不打印任何上传指令。闸门通过后才按「先传 APK 资产、再覆盖上传清单」的顺序执行
（脚本本身不执行上传）。跨渠道无法原子提交：某渠道失败即停止，保留闸门状态 JSON，修复后以相同版本
重跑闸门续传；不回滚已上传渠道，避免旧版重新可见。绕过 `publish.py` 直接调上传接口不受闸门约束，
这是当前架构的边界——发布者必须用统一入口。

`check_release.py` 与 `publish_gate.py` 的结果分三态：**PASS / FAIL / UNVERIFIED**。网络不通、工具缺失、
清单缺字段等一律不是 PASS；`UNVERIFIED` 退出码为 2，调用方按非零阻断。`--remote` 打开线上复核，
线上与本地清单不一致即 FAIL。线上复核使用客户端的正式及预览入口，对每个参与发布的渠道分别核对同名本地清单和 APK 摘要。显式延期的渠道记为 DEFERRED。

闸门还会核对**构建形态**（`.build.json` 可机读，不靠发布者记得命令行）：`mode` 必须是 `campus_release`、
`field_water_build` 必须是 `true`、`experimental_probe_build` 必须是 `false`、`diagnostics_detail`
必须是 `false`、`channel` 必须与本次发布渠道一致。任一项不符即 FAIL——「这个包是不是正常发布构建」因此
成为产物级可检查属性。

**某一渠道本轮确实发不了时**（如拿不到 Gitee 令牌），用 `--defer <清单名> --defer-reason <原因>` 显式声明，
而不是把清单改成新版本假装已经上传：被延后的清单在报告里记为 `DEFERRED`，**既不计入 PASS 也不计入
UNVERIFIED**，并在 `deferred` 列表里逐条列出。理由必填，`--defer` 不写原因直接参数报错——不允许
「悄悄少发一个渠道」。反过来，没声明却存在渠道差异时是 FAIL，闸门不会假装三渠道一致。

## 构建开关

Android 使用统计通过 Gradle 项目属性 `usageStatsUrl` 配置 HTTPS 地址。普通构建不配置地址，旧 Python 受控回退包不包含上报实现，测试 APK 仅指向测试集合。发行候选须先核对生产端点、隐私权利、平台额度和备份恢复，见 [使用统计](usage-statistics.md)。管理员凭据由本地看板进程持有。

汇总页随每个包一起编译，只有账号页版本号上的隐藏手势能打开（`StatsGate`），任何菜单、发行说明与更新日志都不列入口；它需要本机填写的只读令牌才能读到数字。读取端点默认内置，可用 Gradle 属性 `statsSummaryUrl` 覆盖。见 [使用统计](usage-statistics.md#隐藏汇总页)。

`scripts/build_preview.py` 的 `write_build_flags()` 生成 `BuildFlags`：

| 参数 | 效果 |
| :-- | :-- |
| 默认（不加开关） | `WATER_CONTROL=false`、`DIAGNOSTICS=false` —— 只读版，**不是发版形态**（缺用水控制，扫码跳转分支会被编译期移除） |
| `--field-water` | **正常发布的必带参数**：把 `client/fieldtest` 的用水控制整组编入；构建后校验控制路由与 `WaterActivity`/`WaterControl` 的 dex 类型描述符**全部出现**。名字里的 "field" 是历史遗留（它曾经是现场测试包），现在不带它产出的才是残缺包——2.5.5 与 2.5.7 两次都是漏了它，用户端表现为扫码后没有用水入口 |
| `--diagnostics` | 额外编入高密度诊断事件（手势、渲染、逐次请求）；基础诊断页与白名单事件在所有构建里都有 |
| （无参数） | `DIAG_BASIC = true`：诊断页存在，运行期默认关，用户主动开启 |
| `--no-diagnostics` | 显式关闭（兼容旧参数） |
| `--device-tests` | 测试 manifest 与 instrumentation |
| `--version-name X.Y.Z[-beta.N]` | 供历史验证显式覆盖；不传则读 `release-versions.json` |
| `--version-code N` | 供历史验证显式覆盖；不传则读 `release-versions.json` |
| `--beta` | 声明本次是预览版构建：名字必须是 `X.Y.Z-beta.N`，产物报告写 `"channel": "beta"` |
| `--allow-lower-version-code` | 允许 versionCode 不高于已发布清单（只用于内部构建，会打印 WARNING） |

只读版构建后，脚本验证 7 条控制路由与 field-test 类型描述符在 dex 中 occurrence **全为 0**——「不能发控制请求」是产物级可检查属性，不是口头声明。三配置（普通 / 用水 / 内部诊断）均已实测通过断言与 v2/v3 验签。

## 版本号规范（从 2.5.13 起执行）

| 用途 | 格式 | 例子 |
| :-- | :-- | :-- |
| 正式版 | `X.Y.Z` | `2.5.13` |
| 预览版 | `X.Y.Z-beta.N`，N 从 1 开始，不带前导零 | `2.5.13-beta.1` |
| 历史版（只读兼容） | `X.Y.Z.W` | `2.5.8.1`、`2.5.6.11` |

- 版本真源为根目录 `release-versions.json`，其中正式和 Beta 各有版名、编号及独立说明。Manifest 由构建注入版本。`check_version_name()` 拒绝四段名、`beta.0` 和大写后缀。
- **不按名字比新旧**：`2.10.0` 按文本排在 `2.9.0` 前面，`2.5.13-beta.2` 与 `2.5.13` 之间没有「自然顺序」。谁更新只由 `versionCode` 决定（`core/UpdateChannel`）。
- **版本名与版本代码各自独立编号**：`beta.N` 里的 N 只是同一版本内第几次预览，**不等于** versionCode；代码由发布者逐次加一。
- **分配规则**：每个发布包（正式或预览）占用一个唯一且比所有已发布包更大的整数；同一版本的全部 Beta 先占号，正式版取一个比这些 Beta 都大的号，因此**正式版总能覆盖安装此前的 Beta**。
- `check_version_code()` 读取仓库六份渠道清单。发行号必须高于已发布编号，Gradle 签名前还检查 GitHub 正式和预览线上清单。未签名构建可以重现仓库清单已登记的同名同号版本。
- 分渠道的已发布版本以线上清单与对应 Release 为准。当前 GitHub 与国内下载站的预览基线为 `2.6.1-beta.4` / 1903，Gitee 仍为 `2.6.1-beta.3` / 1902。正式版三渠道均为 `2.6.0` / 236。
- K4 的 `2.6.1-beta.5` 手机验收候选计划使用 1907，避开现有本地构建用过的 1904–1906。后续正式 `2.6.1` 预留 1908，保证正式包可以覆盖 Beta.5。已发布的更新清单保留现有版本，待实际发布后同步。
- K5 预览 `2.6.1-beta.6` 配置为 1911，后续正式 `2.6.1` 预留 1912。K5 页面可用 `-PlegacyK5=true` 回退到原布局。
- 历史 Beta.2 产物为 `delivery/科信小助手-2.6.1-beta.2.apk`（6,203,327 B，SHA-256
  `c51ee3aa6ced7e594cda75138126f26a3c47e195b1b2264a81b7fb2d630ed7c1`），`--field-water --beta`
  正常发布构建，不是设备测试或现场测试包；`minSdk 28`，dex 中探测指纹与统计代码均为 0，
  清单里没有 `instrumentation` / `debuggable` / `testOnly`。
  APK 比 beta.1 大约 720 KB，来自 Bouncy Castle 1.72 → 1.87 的升级（依赖目前无调用点，移除见文末「后续构建优化」）。
- `test_ui_contract.py` 从版本配置校验正式版本。编号等于正式渠道清单时，版名也必须相同。正式版追上后，历史 Beta 清单可保留较旧的编号。
- 包名 `io.qzxy.lite.preview` 与签名身份保持不变，覆盖安装不丢本地数据。签名材料只写约束，见本文末节。

## 双通道 × 三渠道更新清单

每个渠道各有一份正式清单和一份预览清单，字段相同：`version`、`versionCode`、`notes`、`url`、`bytes`、`sha256`；都必须指向真实存在、已按 SHA-256 与字节数核对过的 APK。

| 渠道 | 正式清单 | 预览清单 |
| :-- | :-- | :-- |
| WorkBuddy（默认） | `update.json?sharecode=…` | `beta.json?sharecode=…` |
| GitHub（可选） | `releases/latest/download/update.json` | `releases/download/preview/beta.json`（固定 `preview` tag，因 latest 排除预发布版本） |
| Gitee（可选，`gitee.com/sun-heyue/CampusKit`） | `releases/download/release/update.json`（固定 `release` tag，Gitee 没有 latest/download） | `releases/download/preview/beta.json` |

- 六个地址集中在 core 的 `UpdateSources`，测试与应用读同一份。地址常量不再放在 `UpdateCheck`。
- 清单里的 APK `url` 必须指向固定 tag/固定文件名（例：`releases/download/v2.6.1-beta.2/campuskit-2.6.1-beta.2.apk`）；**不要**用 `releases/latest/download/<带版本号的文件名>`——发新版后旧文件名在 latest 下不存在，链接会 404。
- **每个版本一个独立 tag**：正式版 `vX.Y.Z`，预览版 `vX.Y.Z-beta.N`。tag 不复用、不改指向，装包、源码提交、`versionCode`、SHA-256 因此一一对应；Release 说明里写清这四项。`preview` 只剩一个作用——**固定的清单入口**：客户端仍从 `releases/download/preview/beta.json` 读预览更新，该文件随每次发布覆盖，里面的 `url` 指向当次的版本 tag。
- GitHub Release 资产下载 302 到带签名 query 的 CDN；Gitee 先 302 到 `attach_files/…`、再 302 到 `foruda.gitee.com/…?token=…&ts=…`。`UpdateUrls` 保留 Location 自带的参数、剥掉与上一跳同名（如 `sharecode`）的参数。改动这个文件后必须跑 `test_core.py`。
- 部署顺序：先上传 APK 资产，再用同名覆盖上传清单。清单未上线期间该渠道返回 404，被当作「该渠道没有内容」静默回退，**不影响另一渠道**。
- Gitee 侧：公开仓库、固定 `release` / `preview` 两个 tag，每次发版替换 tag 内同名资产（`update.json` / `beta.json` / APK）。公开仓库的附件匿名可下（实测 302 到 `foruda.gitee.com` 后 200，无需登录），私有仓库不行。
- 未发布的测试包不得写进任何清单；`test_ui_contract.py` 会核对 beta.json 的版名格式、必填字段与 versionCode 高于正式清单。
- 已安装旧版 App 不会自动识别 GitHub / Gitee 渠道（旧包只有 WorkBuddy 地址）。若 WorkBuddy 站点不可发布，用户需手动安装一次带「更新渠道」设置的新版本。


## 维护参考 · GitHub 受保护的 tag 工作流

- 普通分支推送和 PR 只运行无签名 CI。手动运行 `Gradle Beta Release` 只做版本预检与 Ubuntu 构建演练。真实发布由主仓库推送符合 `vX.Y.Z-beta.N` 的版本 tag 触发。tag 必须与版本文件相同，指向 `main` 上已有成功 Security Scan 的提交，且本次 Ubuntu 构建及测试通过。
- 首次启用前先完成无上传演练并取得用户批准。已配置有审批保护且只接受 Beta tag 的 `campuskit-beta` 环境，并保护 Beta tag 的更新及删除。签名 runner 必须限制到受信任的发布工作流，公用 Runner 和 PR 作业不得访问该主机。当前公开个人仓库缺少这项隔离能力，保持开关关闭，签名主机隔离方案见 [G3 记录](migration/08-g3-result.md)。
- 发布主机使用专用 Windows runner 标签 `campuskit-release`。配置 JDK 17、Python、SDK 36、GitHub CLI；`CAMPUSKIT_KEYSTORE` 指向仓库外的发行密钥库，`QZXY_KS_PASS` 来自受控主机的秘密存储。密钥库和口令均留在受控主机。完成演练并获批准后才在仓库设置 `CAMPUSKIT_BETA_PUBLISH_ENABLED=true`。
- 可在干净的受控检出上完成签名演练。先运行 `python scripts/build_gradle.py --channel beta --sign --output build/dist/beta-signed`，再运行 `python scripts/publish_beta.py --delivery-dir build/dist/beta-signed --output build/dist/beta-rehearsal`。第二条只检查报告、签名、APK 与拟发布清单，输出 `state.json`，不执行任何上传。真实发布只在受保护作业调用 `--execute`。
- 作业从同一签名 APK 生成 GitHub 清单。版本 Release 先以草稿接收 APK、`build.json` 和 `beta.json`，下载复核后转为预发布，并验证匿名 APK 下载，随后更新固定 `preview/beta.json` 和复核线上入口。Gitee 与国内站记为 `DEFERRED`，正式清单不参与写入。
- 上传中断时查看 `state.json` 的 GitHub 阶段。如果版本 Release 或草稿已经存在，保留现有版本资产。复核同一批次的构建报告、摘要、tag 和源提交后，才通过原闸门完成剩余步骤。下载、指针更新或远端复核失败时，不能报告 GitHub PASS。若需停止自动发布，先关闭开关并取消在途任务，再用经过批准的 Gradle 手动流程或 Python 回退入口。

## 正式版发布清单

GitHub 的预览安装包只保留最新一份。清理前核对 `preview/beta.json` 指向的 APK 可下载，再删除旧预览 Release 的 APK 附件，保留 tag 与源码记录。

1. 在版本真源填写正式版及独立更新日志，在干净的受控检出执行 `python scripts/build_gradle.py --channel release --sign --output build/dist/stable`。用同批 APK 和报告生成三份正式清单的草稿，并保留三份 Beta 清单。将六份文件放在独立目录，运行 `python scripts/publish.py --channel release --version <版本> --delivery-dir build/dist/stable --manifests <清单目录> --dry-run`。
2. 真机验收和完整闸门 PASS 后，取得正式发版批准，再同步源码、建立与报告提交一致的 `vX.Y.Z` 和正式 Release。上传 APK、构建报告、正式更新清单并同步版本文档。正式版没有自动发布工作流。
   - **Release 说明必须写明该版本的源码**：`源码：https://github.com/shynekoo/CampusKit/tree/vX.Y.Z`。这是 MPL-2.0 第 3.2 节对分发可执行形式的要求，也是 README「每个版本都能拿到对应源码」这句的依据；App 内「更多 → 开源许可」弹窗会显示同样的地址与本机版本号。**不再写 `…/tree/preview`**——`preview` 的源码归档是最后一次上传时的提交，会与分发的 APK 脱节。
3. 下载站同步：新 APK 复制到 `delivery/update/`，`update.json` 更新为新版本，重新发布 sites 站点（目录 `delivery/update`；每次重发布需用户当次明确同意）。
4. 发布后核对线上页面与 APK 直链均返回 200。若本机网络到 `release-assets.githubusercontent.com` 不通（TLS 超时），
   用 `gh release view <tag> --json assets` 读资产的服务端 `digest` 与本地比对，并**在文档与汇报里写明「公网直链未实测」**——
   拿 API 摘要代替直链实测可以，但不能说成「直链已核对」。
5. **在 `AppChangelog.java` 顶部追加本版条目**（版本号、版本代码、发布日期、面向用户的 2–5 条说明），否则 `test_ui_contract.py` 会以「最新条目与最新正式清单不一致」失败——这是「发版忘了写更新日志」的自动拦截。**预览版不进 `AppChangelog`**：那是已发布正式版的记录，Beta 的说明来自 `beta.json` 的 `notes`。
6. 同步更新 `CHANGELOG.md` 与 [`agent-handoff.md`](agent-handoff.md)；核对版本号与对应 Git Commit；检查无敏感信息写入文档。
7. GitHub Beta 走独立工作流。其余 Beta 渠道获准后可用同一批签名产物补发，通过闸门后再按以下惯例上传。
   - `delivery/update/beta.json` 归国内站，`beta-github.json` 和 `beta-gitee.json` 分别指向各自的固定版本 Release。参与同次发布的清单除 `url` 外字段一致，`bytes` 与 `sha256` 来自同一次构建。延期渠道继续保留已上线版本的清单。
   - 固定入口的资产名为 `beta.json`。版本 Release 归档 APK、报告和渠道清单。归档与公开下载校验通过后才切换固定入口。Gitee 在删除旧清单前，按附件 ID 核验新清单。
   - 只传 APK 不传清单 = 用户端永远看不到更新：客户端读的是清单里的 `versionCode`，线上清单停在旧版就等于「已是最新」。
   - WorkBuddy 站点若因发布账号不匹配（`SITES_ACCOUNT_MISMATCH`）发不出去，预览版就先只发 GitHub + Gitee，并告知用户把「更多 → 更新渠道」切到这两个之一、同时打开「接收预览版更新」；等切回原发布账号再补发 WorkBuddy 的 `beta.json`。

分发链接的具体参数见 `README.md` 下载章节（去掉后会 403）。WorkBuddy 是默认渠道，GitHub / Gitee 是可切换的备选：换 WorkBuddy 账号后仍可切到 GitHub 继续收更新，不被站点所有权卡住；境内下载慢时切 Gitee。网络安全约束见 [`security.md`](security.md)。

## 打包安全（方案，本轮未改代码）

现状：构建脚本只对名单上的 PDF 相关依赖逐个校验 SHA-256，但编译与打包的输入是用 `glob("*.jar")` 拼出来的——
依赖目录里多放一个 JAR 不会被拦住，会直接进入 javac classpath 与 d8 输入；签名口令当前以 `--ks-pass pass:<值>`
的明文参数传给 `apksigner`，进程参数表与失败日志里都可能留下它。

建议做法：

1. **单一依赖清单**：新增机读清单（如 `tools/deps.lock.json`），每个条目记录文件名、SHA-256、以及在哪个阶段使用
   （`compile` / `package`）。javac 的 `-classpath` 与 d8 的输入都由这一份清单生成，两处不再各自遍历目录。
2. **逐个校验**：构建开始时对清单内每个文件校验 SHA-256，缺失或不符即失败；清单里没有的文件一律不作为输入。
3. **多余文件即失败**：依赖目录里出现清单外的 `*.jar`（或 AAR）时直接终止构建，并列出多余文件名，
   避免「以为没打进去、其实已经打进去」。
4. **口令走环境变量**：改用 `apksigner --ks-pass env:QZXY_KS_PASS`（必要时 `--key-pass env:…`），
   命令行与进程参数里不再出现口令；本地文件模式保留兼容，但不再拼进参数。
5. **异常日志脱敏**：构建失败只记录失败阶段（aapt2 / javac / d8 / zipalign / sign / verify）与退出码，
   不打印完整命令行、不打印环境变量值、不回显 keystore 路径以外的签名材料。
6. **验收标准**：在依赖目录多放一个 JAR 时构建必须失败；`ps` / 进程参数中看不到口令；人为制造签名失败时日志里
   没有口令文本。

## 发布流程（方案，本轮未改 CI）

现状：`main` 没有分支保护，也没有必过检查，任何人可以直接推送；CI 只跑测试与文档检查，不验证最终 APK。
**版本 tag 已按下面第 2、3 条落地**（如 `v2.6.1-beta.2`），`preview` 只保留固定清单入口的作用；
仍未落地的是分支保护与 CI 必过检查。

建议做法：

1. **把现有 CI 设为 `main` 的必过检查**：在仓库设置里为 `main` 开启分支保护，要求 `Docs & Tests` 与 `security`
   两个工作流通过后才能合并；管理员同样受约束（至少禁止直接推送）。
2. **每个版本一个唯一 tag（已执行）**：正式版 `vX.Y.Z`，预览版 `vX.Y.Z-beta.N`，tag 不复用、不改指向；
   发布说明同时写清「源码提交 SHA / versionCode / APK 的 SHA-256」。
3. **固定入口与源码链接分开（已执行）**：`preview` 继续作为应用内更新的固定清单入口（地址不变），
   但发布说明与清单里的下载链接都指向该 APK 对应的版本 tag，而不是 `preview` 的归档。
4. **上传前后各核对一次**：上传前由 `publish_gate.py` 校验签名证书、versionCode、字节数与 SHA-256（已实现）；
   上传后从公开链接重新下载 APK 与清单，重新计算 SHA-256 与字节数比对（`check_release.py --remote` 已实现下载比对，
   网络受限时如实报 UNVERIFIED，不伪造 PASS）。
5. **旧包清理**：公开渠道只保留不低于当前正式版基线的 APK；更早的安装包只保留 tag、Release 记录与源码归档，
   更新清单不得指向已删除的文件。

## 发行版命名与保留规则（2026-12-01）

- **tag 与 Release 标题完全同名**：正式版 `vX.Y.Z`，预览版 `vX.Y.Z-beta.N`。标题不追加中文名、功能摘要、括号说明或「预览版」后缀，功能说明写在 Release 正文。
- **资产名纯 ASCII**：`campuskit-<version>.apk`、`beta.json`、`build.json`、`update.json`。中文文件名会在上传时被剥离，不用。
- **每个渠道同一时间只保留**：最新正式版、当前预览版、以及 `preview` 固定入口；更旧的 Release 删除。
- **`preview` 只放一份 `beta.json`**：它是指针，`url` 指向当前预览版本的版本化 Release。不要把 APK 也传一份上去，否则同一个预览会出现两个下载入口，且旧 APK 会长期滞留在指针 Release 里。
- **预览标 `prerelease` 且 `--latest=false`**：`releases/latest` 必须始终解析到正式版，客户端和徽章都依赖这一点。
- **删 Release 保留 tag**：删掉的是展示条目，tag 与源码归档继续可下载，MPL-2.0 的「提供对应版本源码」义务不受影响。tag 指向生成该安装包的构建提交，不因后续文档提交而移动。

## 公开渠道旧包清理（2026-12-01）

规则：公开渠道只保留 **2.6.0 正式版及更新版本**；更早的 APK 与 2.6.0 的预览包移除，
tag、源码归档与发布说明保留。清单不得指向已删除的文件。

| 渠道 | 结果 |
| :-- | :-- |
| GitHub Releases | 现只保留三个条目：`v2.6.0`（正式，`kexin-xiaozhushou-2.6.0.apk` + `update.json`）、`v2.6.1-beta.4`（预览，APK + `beta.json` + `build.json`）、`preview`（仅 `beta.json` 指针，指向 beta.4）。已删除 `v2.5.0` / `v2.5.3` / `v2.5.6` / `v2.5.6.11` / `v2.5.7` / `v2.5.8` / `v2.5.8.1` / `v2.5.9` 八条 Release，以及 `v2.6.1-beta.2` / `v2.6.1-beta.3` 两条预览 Release；`preview` 里的 `campuskit-2.6.1-beta.1.apk` 一并删除。全部 tag 保留，旧版本源码仍可从 tag 取得。 |
| 下载站 | 已重新发布 `delivery/update`：`beta.json` 指向 2.6.1-beta.4，正式清单仍为 2.6.0。托管层不会因重新发布删除历史文件，更早的 APK 路径不提供安装包。 |
| Gitee | **按发布者要求暂不处理**。`preview` 里的旧附件与指向它的 `beta.json` 仍在线上；将来清理时的顺序：先传新预览 APK 与对应 `beta.json`，再删旧附件（同名附件固定解析到最早那份，必须先传新、后删旧）。 |

## 签名材料（只写约束，不写值）

签名密钥与口令不进仓库，通过本地文件或环境变量在构建时提供。文档不记录口令、密钥路径细节、证书指纹或任何签名材料值。换签名会让已装用户无法覆盖安装；保留备份由发布环境负责。

## CI

`.github/workflows/docs-ci.yml` 在分支推送和 PR 上构建四种未签名 APK，并运行 JVM 与 Python 守卫。`.github/workflows/security.yml` 继续运行 Gitleaks，CodeQL 通过 Gradle 编译抽取 Java 和 Kotlin。普通 CI 使用只读仓库权限，无发行签名材料。

## 后续构建优化（本轮不做，已立项）

1. **移除 PDFBox-Android 与 Bouncy Castle 依赖**（优先级最高）。教务 PDF 导入在 2.1.1 已删除，`client/` 中没有任何
   `com.tom_roush` / `org.bouncycastle` 引用；但 `build_preview.py` 仍把 `tools/pdfbox/` 下的 5 个文件（PDFBox AAR + `classes.jar` +
   BC 1.87 三个 jar）作为 javac classpath 与 d8 输入，使 APK 多出约 720 KB 纯死代码。
   - 做法：删掉 `pdf_hashes` / `pdf_dir` / `pdf_jars` 三处引用与对应 SHA-256 校验，`client/THIRD_PARTY.md` 同步移除条目，
     然后**重新构建并核对 dex 中不再有 `com/tom_roush`、`org/bouncycastle`**——只删脚本参数不够，d8 输入改了才算真的没进包。
   - 完成前不要顺手删 `tools/pdfbox/`：构建脚本会因缺文件直接失败，这属于「一次改完」的变更。
2. **`WaterActivity` 是死类**：`--field-water` 构建仍编入 `WaterActivity`（旧用水页，`exported=false`，源码里已无任何
   `startActivity` 指向它，实际入口是 `LifeWaterActivity`）。删除它要同时改 `FIELD_ONLY_CLASSES`、
   `check_route_boundary` 的断言与 `client/fieldtest/README` 说明，属独立变更。
3. **把 `--field-water` 改名**（如 `--with-water`）。它现在是「正常发布必带参数」，名字里的 "field" 会误导发布者
   以为可以省略（2.5.5 / 2.5.7 两次事故）。改名需要同时覆盖文档、CI 与发布脚本；过渡期可两个名字都接受并打印告警。

### 手账分支验证

Journal verification 在学期手账分支向 main 发起的 PR 中构建隔离测试包，使用临时测试密钥，运行独立人格断言，并在 Android 34 模拟器抓取书架、章节、海报与操作视频。测试 APK 与截图分别保存在 Actions 的 CampusKit-journal 和 journal-captures 产物中。不同运行的测试签名不同。流程不发布版本或改动更新清单。
