# 构建与发布

## 工具链（实际）

- **Python 发布构建**使用 JDK 24（产出 Java 8 字节码）和 Android SDK 平台 36 / Build-Tools 36.0.0。
- `scripts/bootstrap_android.py`：从 Google 官方仓库下载并校验平台与 Build-Tools 到 `tools/android-sdk`。
- `scripts/build_preview.py`：编译 core + android（+ 可选 fieldtest）→ `aapt2` → `d8` → `zipalign` → `apksigner`，并写 `.build.json`（体积、SHA-256、逐文件源码哈希、权限清单）。
- 第三方依赖按 SHA-256 固定在 `tools/`：ZXing 3.5.3、PDFBox-Android 2.0.27.0、Bouncy Castle 1.87、支付宝 SDK 15.8.42（手工合并 AAR）。见 [`../client/THIRD_PARTY.md`](../client/THIRD_PARTY.md)。

## Gradle 并行验证构建

使用 JDK 17、Gradle Wrapper 8.13、AGP 8.13.2 和 Python 3。预装 Android SDK 36、Build Tools 36.0.0 与 Platform-Tools，在 `local.properties` 或 `ANDROID_HOME` 指向本机 SDK。Gradle 读取旧构建已校验的 `tools/` 应用依赖。首次执行 Wrapper 前可将 JAR 的 SHA-256 与官方发布校验值比对。 [Gradle 发布校验值](https://gradle.org/release-checksums/)

```powershell
.\gradlew.bat :core:check :app:assembleCampusRelease :app:assembleCampusBeta :app:assembleReadonlyDebug :app:assembleCampusInternal
```

Linux 可用 `bash ./gradlew` 加同一组任务。APK 输出在 `build/app/outputs/apk/`，用于本地对照。Gradle 会跑原 JVM 断言及 Python 安全与行为守卫，然后检查 APK 的组件清单、用水/测试代码边界并扫描敏感信息。G1 的命令、产物和实测范围见 [迁移记录](migration/05-g1-gradle-result.md)。发行包仍从 Python 构建与现有发布闸门进入。

G2.1 的 Beta.3 单独验证 Gradle 发行候选。使用 `campusBeta` 生成未签名 APK，按原发行证书 v2/v3 签名后复查，再以同一 APK、构建报告及拟发布清单运行原发布闸门。局部渠道发布时，闸门使用首个未延期渠道的清单核对 APK。全部渠道延期、活跃清单缺失或 APK 与报告不符仍会阻断。该预览的待验项目见 [Beta.3 验收记录](migration/07-beta3-acceptance.md)。

## 常用命令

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
python scripts/build_preview.py --field-water   # 出包（正式与预览都要带，含用水控制）
python scripts/publish.py --channel beta --version 2.6.1-beta.2 --dry-run \
    --defer beta-gitee.json --defer-reason "Gitee 本轮不发布"   # 上传前闸门（不上传）
python scripts/check_release.py --channel beta --local    # 单独校验产物与六份清单
```

`build_preview.py` 默认调用 `test_core` / `test_build_config` / `test_probe_boundary` / `test_diag_privacy` / `test_diag_files` / `test_webview_policy` / `test_ui_contract` / `test_secrets_rules`（全部记入 `.build.json.gate`）。加 `--skip-tests` 会跳过内置测试，仅用于排障——但 `test_secrets.py` 在打包前**无条件**运行，`--skip-tests` 跳不过；打包后还会用 `--apk` 复查产物（dex、assets、资源表、native 库）。复查不通过时脚本会删掉刚签好的 APK 再退出，避免发布步骤按文件名捡到一个带盐值的包。这是 Beta 自动发布前的最后一道闸门。

`test_diag_files.py` 要用 `android.jar` 编译 `DiagFiles`，所以缺少 Android SDK 时它默认只打一行
`SKIP` 并返回 0——CI 不构建、不带 SDK，这样才不会让后面的 WebView / UI / 文档检查全被连坐跳过。
出包时 `build_preview.py` 会设 `QZXY_REQUIRE_SDK=1`，把它升回硬失败，保证发布前的包一定实跑过这一项。

### 上传前闸门（必须在任何上传动作之前）

`build_preview.py` 把本次出包实际跑过的检查写进 `.build.json` 的 `gate` 字段：`status=passed` 表示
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
线上与本地清单不一致即 FAIL。

闸门还会核对**构建形态**（`.build.json` 可机读，不靠发布者记得命令行）：`mode` 必须是 `campus_release`、
`field_water_build` 必须是 `true`、`experimental_probe_build` 必须是 `false`、`diagnostics_detail`
必须是 `false`、`channel` 必须与本次发布渠道一致。任一项不符即 FAIL——「这个包是不是正常发布构建」因此
成为产物级可检查属性。

**某一渠道本轮确实发不了时**（如拿不到 Gitee 令牌），用 `--defer <清单名> --defer-reason <原因>` 显式声明，
而不是把清单改成新版本假装已经上传：被延后的清单在报告里记为 `DEFERRED`，**既不计入 PASS 也不计入
UNVERIFIED**，并在 `deferred` 列表里逐条列出。理由必填，`--defer` 不写原因直接参数报错——不允许
「悄悄少发一个渠道」。反过来，没声明却存在渠道差异时是 FAIL，闸门不会假装三渠道一致。

## 构建开关

`scripts/build_preview.py` 的 `write_build_flags()` 生成 `BuildFlags`：

| 参数 | 效果 |
| :-- | :-- |
| 默认（不加开关） | `WATER_CONTROL=false`、`DIAGNOSTICS=false` —— 只读版，**不是发版形态**（缺用水控制，扫码跳转分支会被编译期移除） |
| `--field-water` | **正常发布的必带参数**：把 `client/fieldtest` 的用水控制整组编入；构建后校验控制路由与 `WaterActivity`/`WaterControl` 的 dex 类型描述符**全部出现**。名字里的 "field" 是历史遗留（它曾经是现场测试包），现在不带它产出的才是残缺包——2.5.5 与 2.5.7 两次都是漏了它，用户端表现为扫码后没有用水入口 |
| `--diagnostics` | 额外编入高密度诊断事件（手势、渲染、逐次请求）；基础诊断页与白名单事件在所有构建里都有 |
| （无参数） | `DIAG_BASIC = true`：诊断页存在，运行期默认关，用户主动开启 |
| `--no-diagnostics` | 显式关闭（兼容旧参数） |
| `--device-tests` | 测试 manifest 与 instrumentation |
| `--version-name X.Y.Z[-beta.N]` | 覆盖 versionName；不传则用 manifest 的值 |
| `--version-code N` | 覆盖 versionCode；用水版不传时取 manifest+1 |
| `--beta` | 声明本次是预览版构建：名字必须是 `X.Y.Z-beta.N`，产物报告写 `"channel": "beta"` |
| `--allow-lower-version-code` | 允许 versionCode 不高于已发布清单（只用于内部构建，会打印 WARNING） |

只读版构建后，脚本验证 7 条控制路由与 field-test 类型描述符在 dex 中 occurrence **全为 0**——「不能发控制请求」是产物级可检查属性，不是口头声明。三配置（普通 / 用水 / 内部诊断）均已实测通过断言与 v2/v3 验签。

## 版本号规范（从 2.5.13 起执行）

| 用途 | 格式 | 例子 |
| :-- | :-- | :-- |
| 正式版 | `X.Y.Z` | `2.5.13` |
| 预览版 | `X.Y.Z-beta.N`，N 从 1 开始，不带前导零 | `2.5.13-beta.1` |
| 历史版（只读兼容） | `X.Y.Z.W` | `2.5.8.1`、`2.5.6.11` |

- 版本真源仍是 `client/android/AndroidManifest.xml` 的 `versionCode` / `versionName`。`build_preview.py` 的 `check_version_name()` 是唯一校验点：四段名、`beta.0`、`1.2.3-BETA.1`、`1.2.3.1-beta.1` 一律构建失败。
- **不按名字比新旧**：`2.10.0` 按文本排在 `2.9.0` 前面，`2.5.13-beta.2` 与 `2.5.13` 之间没有「自然顺序」。谁更新只由 `versionCode` 决定（`core/UpdateChannel`）。
- **版本名与版本代码各自独立编号**：`beta.N` 里的 N 只是同一版本内第几次预览，**不等于** versionCode；代码由发布者逐次加一。
- **分配规则**：每个发布包（正式或预览）占用一个唯一且比所有已发布包更大的整数；同一版本的全部 Beta 先占号，正式版取一个比这些 Beta 都大的号，因此**正式版总能覆盖安装此前的 Beta**。
- `check_version_code()` 在构建期读 `delivery/update/update.json` 与 `beta.json`，新包小于等于其中任一最大值直接失败——「装不上」的问题在出包时报，而不是在用户手机上报。
- 已核查的现状（2026-12-01）：线上正式版 `2.6.0` = 236；预览版 `2.6.1-beta.2` = 238
  （tag `v2.6.1-beta.2`，GitHub 与国内下载站已发布；Gitee 仍停在 `2.6.0-beta.18` = 235，本轮按发布者要求不处理）。
  下一次构建 `versionCode` 从 `239` 起。
- 本轮产物：`delivery/科信小助手-2.6.1-beta.2.apk`（6,203,327 B，SHA-256
  `c51ee3aa6ced7e594cda75138126f26a3c47e195b1b2264a81b7fb2d630ed7c1`），`--field-water --beta`
  正常发布构建，不是设备测试或现场测试包；`minSdk 28`，dex 中探测指纹与统计代码均为 0，
  清单里没有 `instrumentation` / `debuggable` / `testOnly`。
  APK 比 beta.1 大约 720 KB，来自 Bouncy Castle 1.72 → 1.87 的升级（依赖目前无调用点，移除见文末「后续构建优化」）。
- `test_ui_contract.py` 的版本守卫按「发版后这棵树正好停在 manifest == `update.json`」设计：低于线上失败，**等于线上时要求版名相同**（防只改号不改名）；预览清单只有在其版名高于正式版时才要求 `versionCode` 也更高，正式版追上来之后预览停在旧号不报错。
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


## 发布清单（用户明确要求，每次发版必须全做）

1. 构建 APK，跑核心断言；写 `delivery/update/update.json`（`version` / `versionCode` / `notes` / `url` / `bytes` / `sha256`）。
2. GitHub 同步：`git push`、`tag vX.Y.Z`、建 Release 上传 APK、更新 README（版本表 / 下载链接 / SHA-256 / 更新日志）。
   - **Release 说明必须写明该版本的源码**：`源码：https://github.com/shynekoo/CampusKit/tree/vX.Y.Z`。这是 MPL-2.0 第 3.2 节对分发可执行形式的要求，也是 README「每个版本都能拿到对应源码」这句的依据；App 内「更多 → 开源许可」弹窗会显示同样的地址与本机版本号。**不再写 `…/tree/preview`**——`preview` 的源码归档是最后一次上传时的提交，会与分发的 APK 脱节。
3. 下载站同步：新 APK 复制到 `delivery/update/`，`update.json` 更新为新版本，重新发布 sites 站点（目录 `delivery/update`；每次重发布需用户当次明确同意）。
4. 发布后核对线上页面与 APK 直链均返回 200。若本机网络到 `release-assets.githubusercontent.com` 不通（TLS 超时），
   用 `gh release view <tag> --json assets` 读资产的服务端 `digest` 与本地比对，并**在文档与汇报里写明「公网直链未实测」**——
   拿 API 摘要代替直链实测可以，但不能说成「直链已核对」。
5. **在 `AppChangelog.java` 顶部追加本版条目**（版本号、版本代码、发布日期、面向用户的 2–5 条说明），否则 `test_ui_contract.py` 会以「最新条目与 `update.json` 不一致」失败——这是「发版忘了写更新日志」的自动拦截。**预览版不进 `AppChangelog`**：那是已发布正式版的记录，Beta 的说明来自 `beta.json` 的 `notes`。
6. 同步更新 `CHANGELOG.md` 与 [`agent-handoff.md`](agent-handoff.md)；核对版本号与对应 Git Commit；检查无敏感信息写入文档。
7. **预览版另走一条**：`python scripts/build_preview.py --beta --field-water --version-name X.Y.Z-beta.N --version-code <新号>` → 把 APK 放进 `delivery/update/` → 写清单 → 建该版本的**独立 tag**（`vX.Y.Z-beta.N`）并在其上建预发布 Release 上传 APK 与 `beta.json`，再覆盖 `preview` tag 的 `beta.json` → 上传后再一次核对线上两个直链。`update.json` 与下载站首页的正式版信息此时**不动**。
   - **只认签名产物**：唯一可分发的是 `delivery/科信小助手-<version>.apk`（脚本内 `result`，已用 `tools/keys/preview.p12` 签 v2+v3 并自校验）。`client/build/preview/` 下的 `unsigned-aligned.apk` / `unsigned.apk` / `resources.apk` 都是中间文件，**未签名**，装上会报「解析软件包时出现问题」。上传前先跑一次 `apksigner verify -v <文件>` 看到 `Verifies` 再传；`bytes` / `sha256` 必须取自这一个文件。
   - **预览版必须带 `--field-water`**：预览包历史上都含用水控制（`WaterActivity` / `LifeWaterActivity`），漏掉这个开关会静默产出一个缺用水功能的包。构建后可用 `aapt2 dump xmltree --file AndroidManifest.xml <apk>` 确认两个 Activity 在列。
   - **不带 `--device-tests` 与 `--diagnostics`**：前者会改写包名、注入 instrumentation 并产出 `account-tests.apk`，后者把内部细节事件编进包。发布闸门读 `.build.json` 的 `mode` / `experimental_probe_build` / `diagnostics_detail` 三项，任一项不对就阻断（见上文「上传前闸门」）。
   - **一份 `beta.json` 服务不了三个渠道**：清单里的 `url` 必须指向该渠道自己的下载地址，所以按渠道各写一份——`delivery/update/beta.json`（WorkBuddy，带 `sharecode`）、`beta-github.json`（`github.com/shynekoo/CampusKit/releases/download/v<version>/campuskit-<version>.apk`，固定版本 tag）、`beta-gitee.json`（`gitee.com/sun-heyue/CampusKit/releases/download/preview/<ASCII 名>.apk`）。三者除 `url` 外字段完全相同，`bytes` / `sha256` 取自同一次构建的 `.build.json`。本轮确实发不了的渠道用 `--defer` 声明，不改成新版本假装已上传。
   - 上传时文件必须**叫 `beta.json`**（GitHub / Gitee 的固定资产名）：版本 tag 的 Release 里放「APK + `beta.json`」作为该版本的完整归档，再把同一份 `beta.json` 覆盖到 `preview` Release（`gh release upload preview beta.json --clobber`）。Gitee 先 `DELETE …/releases/{release_id}/attach_files/{attach_file_id}` 删旧附件（`204` 才算删掉，不要用不带 `release_id` 的路径，那会 404），再 `POST …/releases/{release_id}/attach_files` 传 APK 和 `beta.json`。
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

## 公开渠道旧包清理（2026-12-01）

规则：公开渠道只保留 **2.6.0 正式版及更新版本**；更早的 APK 与 2.6.0 的预览包移除，
tag、Release 记录、源码归档与发布说明保留。清单不得指向已删除的 APK。

| 渠道 | 结果 |
| :-- | :-- |
| GitHub Releases | 已删除 `v2.5.0` / `v2.5.3` / `v2.5.6` / `v2.5.6.11` / `v2.5.7` / `v2.5.8` / `v2.5.8.1` / `v2.5.9` 的 APK，以及 `preview` 的 `campuskit-2.6.0-beta.18.apk`；`v2.5.9` 的 `update.json` 一并删除（它指向已删 APK）。`v2.6.0` 的 APK + `update.json`、`preview` 的 2.6.1-beta.1 + `beta.json` 保留。旧直链返回 404，正式与预览清单仍 200。 |
| 下载站 | 已重新发布 `delivery/update`，页面与清单仍指向 2.6.0 / 2.6.1-beta.1。托管层不会因重新发布删除历史文件：`campuskit-2.5.9.apk` 这个路径已被替换为一段「已下架」说明文本（152 B，不是可安装包），文件名仍在但不提供旧安装包。 |
| Gitee | **本轮按发布者要求不处理**。`preview` 里的 `campuskit-2.6.0-beta.18.apk`（attachment 3777307）与指向它的 `beta.json`（attachment 3777312）仍在线上；`release` 里的 2.6.0 APK 与 `update.json` 保留。将来清理时的顺序：先传新预览 APK 与对应 `beta.json`，再删旧附件（同名附件固定解析到最早那份，必须先传新、后删旧）。 |

## 签名材料（只写约束，不写值）

签名密钥与口令不进仓库，通过本地文件或环境变量在构建时提供。文档不记录口令、密钥路径细节、证书指纹或任何签名材料值。换签名会让已装用户无法覆盖安装；保留备份由发布环境负责。

## CI

`.github/workflows/docs-ci.yml`：push / PR 时跑 Python 测试入口（含敏感信息守卫与元测试、core、构建开关、探测删除守卫、诊断、WebView、UI）+ 关键文档存在性检查 + `check_doc_sync.py` 提示（不阻断）。`.github/workflows/security.yml` 另跑 Gitleaks 与 CodeQL。CI 不构建 APK、不签名、不发布、不推送，也没有配置为 `main` 的必过检查（见下节方案）。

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
