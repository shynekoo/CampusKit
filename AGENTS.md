# AGENTS.md · 科信小助手（CampusKit）开发约定

适用于所有在本仓库工作的 Coding Agent。**本文件是开发流程约定，不是架构说明书**。架构见 [`docs/architecture.md`](docs/architecture.md)，交接见 [`docs/agent-handoff.md`](docs/agent-handoff.md)。

## 日常 Beta 快速发布

- Beta 只有一条发布入口。除非用户明确要求暂缓或只构建，开发完成后运行 `python scripts/beta_release.py release <完整Beta版本> --notes "…"`，由它连续完成提交、构建、签名、检查、推送、版本 tag、Release、APK 上传和清单同步。一次授权覆盖本次版本范围，无需逐项确认。普通推送和 PR 仍只运行 CI。
- 需要先装机验收时拆成 `prepare` 和 `publish` 两步：`prepare` 只构建、签名并过闸门，打印 APK 路径与 SHA-256；验收通过后 `publish <版本> --approve <版本>`，授权短语就是版本名。两步共用同一份计划和签名包。
- Beta 通过构建、发行签名、安全扫描与发布闸门即可发布。真机验收在下载后进行，未完成记为 UNVERIFIED。GitHub 与 Gitee 独立处理，失败渠道记为 DEFERRED，不写成 PASS。
- 续传用同一版本重跑同一条命令：已上传且摘要一致的附件不重传，同名不同内容会阻断。清单类错误可能是 CDN 缓存滞后，脚本会经渠道 API 重读并重试。命令、状态含义与构建环境见 [构建与发布](docs/build-and-release.md#日常-beta-快速发布)。

## 0. 技术事实（禁止套用其他栈）

- 业务、持久化和平台入口使用 **Java**。主界面、更新日志、设置、教务原生展示、评价、诊断、账号、扫码、设备与授权页面使用 **Kotlin + Jetpack Compose + Material 3**，沿用原有 `Page` 入口和主题设置。旧 View 回退、相机、敏感表单、系统确认及桌面组件按现有职责保留。
- Gradle Wrapper 是默认 APK 编译入口，发行由 `scripts/build_gradle.py` 调用相应 Gradle 任务。两条构建链共用 `release-versions.json` 的版本配置。旧 `scripts/build_preview.py` 保留供受控回退。
- 无后端、无统计 SDK。应用依赖按 SHA-256 固定在 `tools/`，第三方清单见 [`client/THIRD_PARTY.md`](client/THIRD_PARTY.md)。Gradle 工具链与依赖校验见 [构建与发布](docs/build-and-release.md)。

## 1. 开发工作流

1. **开始**。需求明确就直接执行。任务开始时查看一次 `git status`，识别并保留已有改动。只读与任务有关的代码和文档，沿用已掌握且仍适用的上下文。涉及架构、模块或专题约束时，再查对应章节。
2. **实施**。在授权范围内连续完成最小必要修改。只更新受影响的文档段落，值得记录的变更写入 [`CHANGELOG.md`](CHANGELOG.md) 的「未发布」段，说明结果与影响范围，试错过程留在本地。省略例行计划、分析和进度说明；遇到实际阻塞或需要授权时再沟通。需求已明确就继续执行；尚未授权的提交、推送、建 tag、建 Release、发布、真实交易及其他不可逆操作，按现有权限约定先确认。
3. **收尾**。改动完成后集中检查 `git status` 和实际 diff，按第 2 节检查文档同步，按第 4 节运行适用测试，核对本次涉及的命令、路径、版本和测试结果。发现问题直接修复并重验受影响项。最终只汇报完成内容、实测结果和仍未解决或未验证的相关事项。跳过、未运行或受环境阻塞的检查均不得写成通过；涉及真机、支付、用水或升级而未实测时，明确标为未验证。

## 2. 基于 Git Diff 的文档同步提示

代码改动集中在任务收尾时运行一次。纯文档改动直接核对受影响段落、链接及引用的命令；若同一任务也改了代码，仍运行脚本。

```bash
python scripts/check_doc_sync.py                 # 检查工作区（含未跟踪文件）
python scripts/check_doc_sync.py --base origin/main   # 检查一个提交范围（CI 用法）
```

脚本按路径映射列出**可能需要更新**的文档，默认只提示、不改文件、不阻断构建。映射表在脚本顶部 `DOC_MAP`，文档归属总表在 [`docs/architecture.md`](docs/architecture.md) 末节。

**明确无需更新文档的情况**（纯格式、不改变行为、不改接口/架构/UI/安全边界）：

- 在提交信息中加入 trailer：`Docs-Not-Needed: 原因`（如 `Docs-Not-Needed: 仅调整缩进，行为不变`）；或
- 在仓库根目录创建 `.doc-sync-waiver`，内容为一行原因（用于尚未提交的工作区检查）。

脚本检测到上述声明会打印「已声明无需更新文档」及原因。**原因必须具体**，不接受空值。声明只免除文档更新，不免除测试和一致性检查。

## 3. 文档编写红线

- 内容必须以当前代码 / 实测 / Git 记录为依据，**禁止编造**。
- 安全敏感实现（支付、用水控制、登录凭据、会话、更新校验）**只写架构与安全约束**。
- **禁止写入**凭据、Token、密码、Cookie、真实用户数据、私有网络调试记录、签名密钥/口令/指纹等敏感信息。现有截图资源 `docs/screenshots/` 保持原样，不要删除或替换。
- 版本号、断言数、路径、命令必须现场核实；README 中的数字与实测冲突时以实测为准并修正 README。
- **公开信息必要性**：新增或改动任何公开文档前，先过三个问题——① 普通用户或贡献者真的需要知道吗？② 会不会暴露凭据、第三方服务内部信息，或降低滥用门槛？③ 删掉这些操作细节后，是否仍能准确说明原理、安全限制与已知问题？三条都答不上就不写进公开仓库。
- **写结论，不写配方**：公开文档只说明「是什么 / 边界在哪 / 怎么用」。请求形态试验矩阵、字段级同构说明、响应字节数与状态码对照、第三方安装包的反编译路径与行号，都不进公开文档；原理与结论保留，过程留本地。
- **删细节不等于改结论**：已知问题、残留风险、许可证义务与用户须知的风险，必须继续留在 [`docs/security.md`](docs/security.md) 与 README「使用须知」；不得因为文档变简洁而弱化披露。
- **`scripts/` 只放与构建、测试、发布相关的脚本**：针对第三方客户端的解包、注入、协议探测类工具不入库，放本地被忽略目录；确需记录方法时只写「目的 + 只读约束 + 未做未授权测试」。
- **README 面向第一次进来的普通学生**：先写「这是什么应用、能做什么、怎么下载」，安全与法律说明集中在「使用须知」一节。非官方性质说一次即可，不逐平台罗列「与 X 无隶属」；不使用「所有后果由用户承担」这类绝对免责措辞；不写未经核实的隐私或安全承诺（如「任何数据都不会发送」）。功能清单以代码为准，不列未实现项。

## 4. 测试与 CI

- **普通开发**按行为和影响面选择相关回归与守卫。core 规则、UI 结构、WebView 的改动遵循 [架构约定](docs/architecture.md) 补充相应测试。纯文档改动按第 2 节核对。
- **构建系统、安全敏感代码及发布流程**须完整执行适用验证。运行下列基础套件（从 `test_core.py` 到 `test_secrets_rules.py`），并按改动补齐构建形态、产物边界、签名、更新兼容及发布一致性和闸门验证。涉及发布校验或闸门时，运行下列发布专项测试，覆盖放行与失败路径。影响产物的改动使用对应构建入口验证；实际出包和发布仍按 [构建与发布](docs/build-and-release.md) 执行全套检查。涉及凭据、会话、支付或用水控制时，同时遵循 [安全约束](docs/security.md)。
- 专题文档中的必跑检查、CI、提交前扫描、真机验收和发布闸门继续执行。兼容性以现有契约为准，包括覆盖安装身份、版本号递增及历史版本的只读兼容。G0–G3、K1–K6 的范围和验收标准沿用原计划。

```bash
python scripts/test_core.py            # core JVM 断言（当前 1509 项）
python scripts/test_build_config.py    # 诊断构建开关 7 项
python scripts/test_probe_boundary.py  # 探测删除守卫（源码 / 入口 / 构建断言）
python scripts/test_diag_privacy.py    # 诊断隐私守卫 697 项
python scripts/test_diag_files.py      # 日志轮转/上限/清空/过期清理实跑（需 Android SDK；CI 缺 SDK 时 SKIP）
python scripts/test_webview_policy.py  # WebView 导航守卫 5 项
python scripts/test_ui_contract.py     # UI 行为静态守卫 389 锚点
python scripts/test_secrets.py         # 公开仓库红线：禁用盐值 / 凭据形态 / 被跟踪但忽略的文件
python scripts/test_secrets_rules.py   # 守卫元测试：假凭据必须被抓、协议常量不得误报
python scripts/check_release.py --channel beta --local   # 发布一致性：APK / 清单 / 签名 / 摘要（三态）
python scripts/test_release_check.py   # 一致性校验的正常与异常注入
python scripts/test_publish_gate.py    # 上传前闸门的放行与阻断验证
python scripts/test_gradle_release.py  # Gradle Beta 入口与阻断验证
python scripts/test_beta_release.py    # 日常 Beta 准备、模拟、阻断与续传
```

普通 CI 在 `.github/workflows/docs-ci.yml`，分支推送与 PR 在 Ubuntu 上执行回归、构建四种未签名形态并验证 APK。作业无发行密钥与发布权限。
`.github/workflows/security.yml` 在分支推送 / PR / 每周运行 Gitleaks 与 CodeQL。Action 固定 commit SHA，历史命中仍按已知未解决风险处理。Beta 自动化由单独工作流管理，首次启用前须完成无上传演练并获得用户明确批准。

**上传前闸门**：出包时 `.build.json.gate` 记录实际通过的检查；`--skip-tests` 产物 gate=skipped，只能调试。发布一律从 `scripts/publish.py` 进入，它先跑 `scripts/publish_gate.py`（读 gate + 复扫 APK + 一致性校验），未过不输出任何上传指令。闸门三态 PASS/FAIL/UNVERIFIED，非 PASS 一律阻断。`check_release.py --remote` 复核线上清单；网络不可用记 UNVERIFIED，不伪造 PASS。详见 `docs/build-and-release.md`。

`scripts/test_secrets.py` 是**发布闸门**而不是回归测试：`build_preview.py` 在打包前无条件调用它（`--skip-tests` 也跳不过），打包后再用 `--apk` 复查产物（dex、assets、资源表、native 库）。不通过就不出包，因此 Beta 自动发布拿不到一个带已知盐值的包。

## 5. 发布与提交

- 发版按项目发版清单执行（构建 → `delivery/update/update.json` → GitHub 同步 → 下载站 → 线上核对）；详见 [`docs/build-and-release.md`](docs/build-and-release.md)。
- 只分发通过 release gate 的同批 v2/v3 签名 APK。Gradle 发行脚本在新交付目录生成 APK、报告和更新日志。普通 Wrapper 产物用于本地或 CI 验证。
- 正式和 Beta 分别使用 `campusRelease`、`campusBeta`，两者都含正常用水控制。Python 回退时两者均须带 `--field-water`。
- 日常 Beta 的发布操作按本页开头的默认授权执行。正式版发布及其他超出该范围的 Git 提交与推送仍由用户明确确认。
- **提交前跑一次 `python scripts/test_secrets.py --staged`**：它按「材料该不该入库」判断，而不是只查敏感词——实验产物、签名材料、本机绝对路径、凭据文件与工具调用特征都在提交前拦下；工作区全量由出包流程与 CI 跑。
- 正式版须先完成完整的 [真机验收清单](docs/real-device-acceptance.md)。

## 6. 许可证维护

项目自有代码统一采用 **MPL-2.0**；例外与归属说明见 [`docs/licensing.md`](docs/licensing.md)，第三方组件见 [`client/THIRD_PARTY.md`](client/THIRD_PARTY.md)。

- 新增自有源码文件首行加 SPDX 标识：Java / Kotlin / JavaScript 用 `// SPDX-License-Identifier: MPL-2.0`，Python 用 `# SPDX-License-Identifier: MPL-2.0`（放在 shebang 与编码声明之后）。
- **不得**给第三方源码、二进制依赖、随包许可证文本添加 MPL 标识，也不得改写 `client/android/res/raw/*_license.txt` 的原文。
- 修改根目录 `LICENSE` 时同步三处：`client/android/res/raw/mpl_license.txt`（App 内全文）、`docs/licensing.md`、README 的「开源协议」章节。
- 引入新的第三方组件必须在 `client/THIRD_PARTY.md` 登记版本、许可证与分发形式；许可证不明的组件单独记录，不擅自认定。
- **每次发布都要提供该版本的源码**（MPL 3.2 的义务）：正式版用 `vX.Y.Z`，预览版用 `vX.Y.Z-beta.N`。Release 说明和下载站发布项写明版本源码地址。`preview` 是预览更新清单入口，App 内开源许可继续显示对应源码。
- 历史 MIT 存档固定放在 `docs/legacy/LICENSE-MIT.txt`，**不要**移到仓库根目录或改名成 `LICENSE`，否则会被 GitHub 误判为当前主许可证。
