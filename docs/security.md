# 安全约束（架构级）

> 仅记录必要的架构与安全约束。不公开我方凭据、用户数据、私有网络调试记录与签名材料。仍然存在的第三方客户端常量单独登记在「已知残留风险」一节，不视为本项目的秘密。详细审计证据见 [`security-audit-network-sdk.md`](security-audit-network-sdk.md) 与 [`security-audit-payment-water.md`](security-audit-payment-water.md)。

## 数据与凭据

| 数据 | 处理方式 |
| :-- | :-- |
| 水控 / 教务登录凭据 | 应用私有目录，AES-256-GCM 加密，密钥由 Android Keystore 保护；只在请求对应官方接口时使用 |
| 教务查询密码 | 仅在查询过程中提交学校教务系统；不写入加密存储、不经第三方服务器 |
| 课表与设置 | 应用私有目录，`allowBackup=false`，只在用户手动导出时生成备份 |
| 诊断信息 | 运行期默认关，用户主动开启；只写白名单字段（无自由文本、无 SDK 原文、无请求正文），私有目录、不联网；导出与复制读的是同一份已脱敏内容 |
| 支付 | 交给支付宝官方 SDK 与收银台；应用不接触支付凭据 |

权限仅 4 项：网络访问、网络状态、相机（扫码）、安装 APK（更新，用户确认）。未申请定位 / 通讯录 / 短信 / 存储 / 蓝牙。

## 诊断日志的安全边界

- **字段白名单**：只有 `DiagRedact` 列出的键能进文件；未知键在写入时被丢弃（不是先记录再擦除）。
  没有 `message` / `body` / `text` 一类能承载自由文本的字段，课程名、成绩、请求体没有入口。
- **异常只留类型与安全堆栈**：`类名.方法名(文件:行号)`，≤12 帧，异常消息不写入。
- **SDK 原文不再入库**：2.5.8 移除了 `Log.setupLogCallback` 接入。回调是否回来、状态码是几，
  改用结构化事件表达（`AUTH auth.returned status=9000`）。
- **不联网、不上传**：没有任何上报代码；文件在 `files/diag/`，导出由用户通过系统文件选择器决定去向。
- **默认关**：`DiagPolicy.ENABLED_BY_DEFAULT = false`，只有显式 `"on"` 才记录；关闭后连普通事件都不写。
- **发布版只带基础事件**：`DIAG_BASIC` 恒开；逐帧/逐请求的细节事件由 `--diagnostics` 编入。
- 静态守卫 `scripts/test_diag_privacy.py` 检查调用点字段键、模块/代码/原因文案、已移除入口与导出路径；
  值层面的脱敏由 `CoreTests` 断言。详见 [`diagnostics.md`](diagnostics.md)。

## 网络安全边界

- **HTTPS only**：manifest `usesCleartextTraffic=false`；应用自身连接禁用自动重定向，逐跳校验 HTTPS、跳数上限、环路与跨主机 query 清理（`UpdateUrls`）；WebView 准入统一走 `TrustedUrlPolicy`（scheme + host + port）。
- **固定依赖**：ZXing / PDFBox / Bouncy Castle / 支付宝 AAR 以 SHA-256 锁定，构建时校验；手工合并 AAR。
- **WebView**：5 处 WebView 页面全部 HTTPS-aware（由 `test_webview_policy.py` 静态守卫）；禁混合内容；拦截导航与新窗口；`addJavascriptInterface` 零命中。学生评价**不使用 WebView**：问卷片段由 `EduEvaluationForm` 当纯文本读出来，题目与选项在原生控件上渲染，因此这条链路不引入任何网页执行环境。
- **评教的写入边界**：`EduClient.checkPath()` 只按名字放行五个 `/xspjgl/` 端点（列表查询、评价情况统计、问卷片段、暂存、提交）。写端点只接收 `EduEvaluationForm.body()` 按读者实际选择拼出的请求体：应用不预填、不代选、不批量代评，提交前必须由读者在二次确认框里确认，且只提交当前这一个教学班。评语只存在内存里，不写盘、不进诊断。

## 使用统计

新模块在使用公告明确同意后才生成和上报随机安装标识。支付宝云测试与生产数据分开，数据库拒绝客户端直接访问，管理接口只向本机看板返回汇总。上报不携带账号、教务、支付、位置、设备标识或页面数据。应用代码不记录请求体和请求头，平台日志的内容和保留能力仍待核实。

旧版客户端仍可能向原统计地址发请求；服务端是否停用、何时删除 D1，见
[`known-issues.md`](known-issues.md) 的「统计服务下线」。匿名上报可能被伪造。限流、事件去重和停写配置见 [使用统计](usage-statistics.md)。

## 支付与用水控制

- 扣费 / 设备控制请求**不自动重发**：断连或超时进入 `RECONCILE`「待核实」，恢复后先查服务端订单状态，不盲目重试（`UseSession`）。
- 支付/用水**只信服务端结果**，不采信客户端 SDK 回调作为交易成功依据。
- 命令发出前持久化待核实记录（`PendingUse`），进程被杀 / Activity 销毁后恢复进核实流程。
- 重复点击 / 并发 start 由状态机 + 单次请求 + UI 门控拦截（core 断言覆盖）。
- **正式包包含用水控制，因此也包含 `client/fieldtest` 整个 source set**：正式版按 `--field-water` 构建，`WaterActivity` / `LifeWaterActivity` 在包内（这是扫码跳转支付宝所必需）。只读构建（不带 `--field-water`）不含该 source set，构建后 DEX 扫描 7 条控制路由 occurrence 全为 0。两种形态的差异是产物级检查，不是源码声明。fieldtest 中的实验性入口不在发布构建里（见 [`known-issues.md`](known-issues.md)）。
- 支付宝 exported 回调 Activity 属 SDK 类，有请求号校验；App 不以其回调判定成功。

## 已知残留风险（2026-11-21 公开仓库审计）

这一节记录**仍存在、且已知无法在本仓库内消除**的问题。写在这里不是「已解决」，是「不许再假装没看见」。

### R1 慧生活支付宝授权串（`AlipayLogin.AUTH_INFO`）

- **定性**：慧生活客户端里的固定常量，由多个固定字段与其签名拼接而成，`sign` 是**他们的**应用私钥对前面那些固定字段做的 RSA2 签名。它随官方 APK 分发，任何对官方安装包做静态分析的人都拿得到，**不是本项目的秘密，也不是本项目的凭据**。
- **能力边界**：只能以「慧生活798」的名义发起一次授权，拿回**授权人自己**账号的 `auth_code`；不能换取他人身份，不能绕过用户在支付宝里的确认。危害是冒用他方 appid 的合规风险与品牌混淆，不是用户数据泄露。
- **为什么没删**：删源码不会让它失效（官方包里同样存在），却会让慧生活登录整条链路停摆，连带未登录用户无法使用用水功能。在拿到「慧生活服务端/H5 发起授权」的可行路径之前，删除只是把风险换成不可用，并不减少泄露面。
- **唯一真正的处置**：慧生活轮换应用私钥并移除客户端硬编码。本项目无法单方面吊销。
- **待验证的替代方案**：若慧生活提供 HTTPS 授权入口（由其服务端生成授权串并跳转支付宝），即可移除此常量且保留功能。该入口存在性**未验证**，不作实现。

### R2 趣智校园请求签名盐（源码已删，风险仍在，继续跟踪）

- **源码侧已删除**：持有该常量的两个签名类已从仓库移除，它们在应用中**没有调用方**（充值入口早在 1.4.x 移除），只被测试引用。
- 该盐值此前已随公开发布的 APK 扩散，删除源码**不能**使已泄露的副本失效；但继续把它留在仓库里没有任何收益。
- **分发面清理（2026-11-21）**：GitHub `preview` 删除 12 个、Gitee `preview` 删除 7 个带盐旧预览包，两个渠道的 `preview` 现只剩 `2.6.0-beta.18` 与清单；正式版 Release 与两个 `preview` Release 本身均保留。**这只是停止继续分发，不等于材料失效**——此前下载过的人手里仍然有可用的值。
- **仍然带盐的地方**（明列，避免误以为已清干净）：
  - 8 个正式版 Release 的 APK（`v2.5.0` … `v2.5.8.1`，以及作为当前正式源的 `v2.5.9`）——保留是版本记录与更新渠道的需要；
  - 14 个 tag 的源码归档（见 R4）；
  - 绝大多数历史提交（见 R4）；
  - 下载站目录里仍在提供的 11 个旧 APK（重发布时可剔除，`2.5.9` 必须留到正式版换代）。
- `2.6.0-beta.18`（235）起产物不再包含该值，类集合比对确认只少了这两个签名类。
- **不得重新引入**：`scripts/test_secrets.py` 对这两个盐值做硬阻断，源码或 APK 里出现即构建失败；产物扫描不通过时 `build_preview.py` 会删掉刚签好的 APK，避免「构建失败但文件还在」被误传。
- **是否仍被服务端接受：未验证，按仍然有效对待**。该盐用于趣智平台充值类请求签名，本项目自 1.4.x 起已无充值入口、也不再发起该类请求，因此**没有**在不触发真实交易的前提下验证服务端是否仍接受该签名的手段，也不应为此做测试。在趣智方面轮换签名密钥之前，一律按「仍然可用」处理。
- **整改状态：未完成，不得勾销**。上面的源码删除、预览包清理与硬阻断只降低继续扩散，**不构成该风险的整改完成**；真正的关闭条件是对方轮换密钥，或确认该签名体系已下线。在此之前的任何一次「文档已清理」都不改变本条的跟踪状态。

### R3 会话 token 进入 `alipays://` 深链（`AlipayWaterLink`）

- 用水跳转需把会话票据放进 `alipays://` 深链的 query。`alipays` 是隐式 scheme，注册同名 scheme 的应用可以截获整条 URI。
- 这是平台协议决定的，改格式功能就坏。现有约束：任何路径都不打印该 URI（`DiagRedact` 白名单 + `test_diag_privacy.py` 守卫），不放入剪贴板、不做分享。

### R4 旧 tag 的源码归档与 Git 历史（2026-11-21 决定：不重写）

- GitHub 的 `archive/refs/tags/<tag>.zip`、`…/tar.gz` 与 Gitee 的同类归档**不是我们上传的资产**，无法删除；它们按 tag 指向的提交现场打包。全部 tag（含 `preview`）都指向删除动作之前的提交，因此归档里仍有那两行常量。
- Git 历史同样：绝大多数历史提交含该值，只有执行删除的那一个提交是干净的。
- **为什么不重写**：值早已在公开 APK 里，重写历史不能让任何一份已下载的副本失效；代价却是全部提交哈希改变、tag 作废、Release 与 tag 的关联需重建、Gitee 必须同步（只清一边等于没清）。收益接近零、破坏面极大，故不改写、不强制推送。
- **若将来仍要清**：先做完整仓库备份（`git bundle --all` + `clone --mirror`），再按文本替换重写，随后重建全部 tag、逐个 Release 重新挂载资产、Gitee 同步重推，最后全渠道复核。

### R5 Bouncy Castle 漏洞（2026-12-01 升级到 1.87，风险关闭）

1.72 受 CVE-2023-33202（`PEMParser` 解析构造的 ASN.1 触发 OOM，1.73 修复）与 CVE-2025-8916
（`PKIXCertPathReviewer` 对名称约束无上限分配，1.79 修复）影响。已把 `bcprov` / `bcpkix` / `bcutil`
统一升到 **1.87**（jdk15to18），SHA-256 重新固定，构建时逐个校验。

**可达性**：教务 PDF 导入在 2.1.1 已删除，当前 `client/` 没有任何 `com.tom_roush` / `org.bouncycastle`
引用；两个 CVE 依赖的类在本项目没有调用点，因此升级前的实际风险是不可达而非可利用。升级后静态核对
PDFBox `classes.jar` 引用的 34 个 BC 类型在 1.87 中全部存在，构建、签名与全部测试通过。

**遗留**：PDFBox 与 BC 仍作为无用依赖打进 APK（实际增量约 720 KB，6,203,327 B 中的全部体积差）。移除它属于构建范围变更，
已立项但不属于本轮执行范围。详见 [`build-and-release.md`](build-and-release.md) 末节「后续构建优化」。

### R6 仍在线的安装包与 Git 历史核查（2026-12-01）

逐包下载后做的核对（探测与统计按 dex 字符串计数，敏感信息按 `scripts/test_secrets.py --apk`）：

| 位置 | 版本 | SHA-256（前 12 位） | 实验探测 | 统计代码 | 禁用常量 |
| :-- | :-- | :-- | :-- | :-- | :-- |
| GitHub `v2.6.0` | 2.6.0 / 236 | `8658a047ab3a` | 含 | 含 | 通过 |
| GitHub `preview` | 2.6.1-beta.1 / 237 | `f83e4d747ca2` | 无 | 含（构建期地址为空，不发请求） | 通过 |
| Gitee `release` | 2.6.0 / 236 | `8658a047ab3a` | 含 | 含 | 通过 |
| Gitee `preview` | 2.6.0-beta.18 / 235 | `e6e674bb5ccf` | 含 | 含 | 通过 |
| WorkBuddy 下载站 | 2.6.0 与 2.6.1-beta.1 | 同上 | 同上 | 同上 | 通过 |
| GitHub `v2.6.1-beta.2` + 下载站 | 2.6.1-beta.2 / 238 | `c51ee3aa6ced` | 无 | 无 | 通过（上传后回下载复核） |

结论与处置：

- **唯一带探测的公开正式版是 2.6.0**。它在代码里就带着那个入口，无法通过改清单修掉；只能由 2.6.1 正式版替换。2.6.1 正式版未发布，等确认。
- 2.6.1-beta.1 已是无探测的包，但还带统计代码（该构建没有配置服务地址，运行期一个请求都不发）；2.6.1-beta.2 起两者都没有。
- Gitee 上的 2.6.0-beta.18 属于「早于 2.6.0 正式版的预览包」，按清理规则应下架；本轮按发布者要求暂不处理 Gitee。
- **Git 历史**：`scripts/test_secrets.py` 扫过 3141 个历史文本 blob，命中只有同一组充值签名盐 / 共享密钥（167 + 2 处，分布在 `RechargeSignature.java`、`CoreTests.java`、`analysis/recharge-integration.md` 与两份旧发布说明），**没有私钥、没有平台令牌**。本文与日志只描述位置与处置，不写密钥原文。
- **历史中的 5 个 1.x APK**（`delivery/CampusKit-1.0.0/1.0.7/1.2.1/1.3.0/1.4.0.apk`）的 dex 里仍有已删除的签名盐，扫描为 1–3 项命中。它们只能靠重写历史移除；按 R4 的决定不做重写。
- **tag 的源码归档**：`v2.5.0`–`v2.6.0` 与 `preview` 的源码树含探测实现（符合 MPL-2.0 的源码可得要求，保留）；`v1.x` 不含。
  `preview` 标签仍指向 2.6.0-beta.2（218）的提交，与实际分发的 APK 不是同一份源码——所以分发与文档一律引用
  **版本 tag**（`v2.6.1-beta.2`），`preview` 只当清单入口用；不改 `preview` 的指向，避免已装用户读到不一致的源码地址。

### 已检查并确认「不需要改」的项

- 学校名称、教务接口路径、趣智/支付宝的 appId 与域名：公开信息，保留。
- `sharecode`（更新清单下载码）：设计上就要公开，无凭据价值；它只是下载入口。

## 应用内更新

`UpdateManifest` 要求 `version` / `versionCode` / `notes` / `url` / `bytes` / `sha256` 字段合法且 `sha256` 小写 64 位；下载必须 HTTPS、逐跳受控，落地前校验字节数与 SHA-256，并比对 APK 包名 / versionCode / 签名身份（比对逻辑存在，具体指纹值不记录在文档）。最后一步必须由用户点「安装」。

- 更新渠道（WorkBuddy / GitHub / Gitee，更多页选）只决定「从哪个主机读清单」，**不构成权限提升**：三处清单都过同一套 `UpdateManifest` 校验，GitHub 的 `sharecode` 不存在、WorkBuddy 的也不因换渠道而泄露。GitHub Release 资产会 302 到带签名 query 的 CDN，Gitee 会 302 到 `gitee.com/…/attach_files/…` 再 302 到 `foruda.gitee.com/…?token=…&ts=…`；`UpdateUrls` 保留 Location 自带的参数，但剥掉与上一跳同名（如 `sharecode`）的参数，防止查询参数跨 host 泄漏；逐跳 HTTPS、跳数上限与防环保持不变。Gitee 的 token 是服务端签发的临时下载凭据，只在那一跳内有效，不来自也不写入本地存储。
- 预览通道（`beta.json`）**不降低任何一项**：同一份 `UpdateManifest` 校验、同一套逐跳 HTTPS 策略、同一套字节数 / SHA-256 / 包名 / versionCode / 签名证书比对都在下载链路上，与渠道无关；清单缺字段、指向明文 HTTP、或包里任何一项对不上，一律删除下载而不安装。

- 版本名只用于显示与分渠道，**新旧一律由 `versionCode` 决定**（`core/UpdateChannel`）。不比较字符串，因此不存在「`2.10` 比 `2.9` 旧」这类误判。
- 渠道开关只影响「是否读取预览清单」，不构成权限提升：关闭后即使已安装预览版，也不会被推回更旧的正式版（候选必须严格大于当前 `versionCode`）。
- 构建期另有一道：`scripts/build_preview.py` 拒绝 `versionCode` 不高于已发布清单的产物，避免产出装不上的包。

## 自动安全扫描与上传前闸门（2026-11-22 P0 整改）

- **CI（push / PR / 每周）**：`.github/workflows/security.yml` 跑两类检查。Gitleaks 增量扫描只看本次提交，发现新泄漏即阻断；全历史扫描的结果作 SARIF 产物供人工核对，历史趣智盐（R2）继续保持「未解决」，不因建基线而标记修复。CodeQL 用 `build-mode: none` 分析 Java（security-extended 查询集），不迁移 Gradle；实际覆盖第一方 `.java` 源码，**不覆盖**编译期生成代码与反编译第三方源码（配置中排除）。`docs-ci.yml` 另跑全部 Python 测试入口与守卫元测试；所有第三方 Action 固定完整 commit SHA。
- **敏感信息守卫**：`scripts/test_secrets.py` 保留禁用字面量摘要阻断，新增常见令牌前缀（GitHub/GitLab/npm/JWT/Bearer/AWS/腾讯云等）与通用敏感字段赋值形态；慧生活 `AUTH_INFO` 仍只告警、不阻断、不删除（R1）。`--untracked` 覆盖新增未入库文件，`--dir` 覆盖 dex/jar 等构建中间产物，`--json` 供脚本读取。测试占位值与元测试夹具有精确说明的豁免，不用宽泛忽略。`scripts/test_secrets_rules.py` 注入假凭据验证规则没有失灵。
- **发布一致性**：`scripts/check_release.py` 校验 APK 包名 / versionCode / 签名证书 / 字节数 / SHA-256、六份清单的跨渠道一致性、正式与 Beta 的 versionCode 隔离、以及清单 URL 文件名版本是否与声明一致（旧包重发）。同时核对**构建形态**：`mode=campus_release`、`field_water_build=true`、`experimental_probe_build=false`、`diagnostics_detail=false`、渠道标记一致——「这个包不含实验代码与内部诊断」由 `.build.json` 机读，不靠发布者记忆。结果三态：**PASS / FAIL / UNVERIFIED**；网络或工具不可用时记 UNVERIFIED，不伪造 PASS。确实发不了的渠道用 `--defer <清单> --defer-reason <原因>` 声明，记 `DEFERRED`（既非 PASS 也非 UNVERIFIED，理由必填），不允许把清单改成新版本假装已上传。
- **上传前阻断**：`.build.json` 写入 `gate.status` 与 `skip_tests`；`--skip-tests` 产物的 gate 为 skipped，只能内部调试。`scripts/publish_gate.py` 在上传前独立读取 gate、复扫 APK 敏感信息、调用发布一致性校验，任一 FAIL/UNVERIFIED/缺结果即返回非零。`scripts/publish.py` 是唯一发布入口，先过闸门才打印上传计划（dry-run）；闸门未过时**不输出任何上传指令**。本项目发布跨 GitHub/Gitee/下载站无法原子提交，失败时停止并保留闸门状态 JSON，修复后以相同版本重跑闸门续传，不回滚已上传渠道（回滚会让旧版重新可见）。
- **边界（如实记录）**：闸门只在发布者走 `scripts/publish.py` 时强制；绕过它直接调 `gh` / sites / Gitee API 的上传不受本闸门约束。CI 在发布后运行，只能补充复核，不能替代上传前阻断。CI 无 Android SDK 与签名密钥，不构建、不验签最终产物——这部分只在出包机器上验证。`test_diag_files.py` 在 CI 缺 SDK 时仍按设计 SKIP（不是 PASS），出包时才升为硬失败。

## 快照与页面

敏感页面通过 `SnapshotPolicy` deny-list 不进入返回动画快照，离开时清除残留；教务密码页设置 `FLAG_SECURE`。`Page.allowPageSnapshot()` 默认读策略，新页面涉及敏感内容时须显式处理。

## 文档红线

- 不写 Token、密码、Cookie、密钥口令、签名指纹、真实账号/学号/手机号、私有网络调试记录或调试截图。
- 审计文档中只写「结论 + 证据位置（类名/行号）+ 未验证项」，不贴真实响应体。
- `docs/screenshots/` 是 README 使用的界面截图，保持原样；新增截图前确认无账号、余额、姓名等敏感信息。
