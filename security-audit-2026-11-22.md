# CampusKit（科信小助手）全面安全审计报告

- **审计日期**：2026-11-22
- **审计对象**：`shynekoo/CampusKit`，本地 `main` @ `b6707ad`，工作区干净
- **审计方式**：只读。源码/配置/脚本/Git 历史静态核验 + 无副作用测试实跑 + 远端仓库只读查询（GitHub API）
- **执行边界**：未修改任何文件；未 commit / push / tag / Release / 上传；未做真实登录、支付、评价、用水请求；未输出任何真实凭据原文
- **证据口径**：每项发现标注 `路径:行号`、触发条件、影响范围、定性（已验证 / 潜在风险 / 已有有效防护 / 无法验证）

---

## 1. 总体安全评价

**结论：应用运行期安全设计处于良好水平，仓库与发布链的可信保障存在明确短板。**

| 维度 | 评价 | 依据 |
| :-- | :-- | :-- |
| 凭据与会话本地存储 | 良好 | Keystore + AES-256-GCM + `getNoBackupFilesDir`，退出删密钥先于删文件 |
| 网络 / TLS / WebView | 良好 | 全 HTTPS、逐跳重定向校验、5/5 WebView SSL `cancel()`、零 JS Bridge |
| 支付 / 用水业务链 | 良好 | 不盲重试、服务端结果为准、状态机 + 单次发送 + 产物级 source set 隔离 |
| 敏感信息检测 | 中等偏强但范围有限 | `test_secrets.py` 有效，但只覆盖已知字面量 + 少量形态，无熵检测、不扫历史 |
| 历史泄露处置 | 弱（已知且披露） | 47 个历史 blob、旧 Release 的 `v2.5.9` APK 仍带趣智签名盐；**当前正式更新源已指向干净的 2.6.0** |
| 自动化检测 / CI | 中等 | 8 个测试入口进 CI 且全绿，但仅 advisory；分支无保护、零 secrets、无 CodeQL/Gitleaks/依赖扫描 |
| 发布闸门 | 中等 | 构建脚本闸门有效；**无 CI 级发布闸门**，main 可被直接推送，产物发布完全依赖人工 |

**最紧急风险（按处理优先级）**：

1. **P1-A**：`main` 无分支保护，CI 无 required check，任何人可直接推送并让 `docs-ci.yml` 以 "success" 背书。
2. **P1-B**：CI 不构建、不验签、不跑 `test_secrets.py --apk`，无法证明"线上 APK = 当前源码 + 全部闸门通过"。
3. **P1-C**：Bouncy Castle 1.72 存在多个已知 CVE（可达性未验证）；无自动化依赖扫描。
4. **P2-A**：趣智签名盐仍在历史 blob / tag 归档 / 旧 Release 中（**当前更新链路已切到干净的 2.6.0，不构成活跃分发风险**；仓库无法单方面吊销）。

---

## 2. 现有安全机制清单

| 机制 | 实现位置 | 本次核验结果 |
| :-- | :-- | :-- |
| 凭据加密存储 | `AccountVault.java:24-104`、`EduVault.java:118-135`、`LifeSessionVault.java:15-19`、`PendingUseVault.java:47-53` | **有效**：AndroidKeyStore AES-256/GCM/NoPadding、256-bit、`setRandomizedEncryptionRequired(true)`、随机 IV 12B + 128-bit tag、私有目录 `noBackupFilesDir`、文件大小上限 16 KB、退出先 `deleteEntry` 再删文件 |
| 凭据不进日志 | `DiagRedact` 白名单、`scripts/test_diag_privacy.py` | **有效**：717 项守卫实跑通过；应用代码 `Log.*` 零命中 |
| HTTPS 强制 | `AndroidManifest.xml:28` `usesCleartextTraffic=false`；`UpdateUrls.java:27-31`；`UpdateManifest.java:37-38` | **有效**：清单 URL 正则限定 https、禁止 `userInfo`、禁止 `..`；manifest 64 位小写 sha256 |
| 重定向逐跳校验 | `UpdateCheck.java:526-551`、`UpdateUrls.java:38-63` | **有效**：关闭自动重定向、最多 5 跳、防环、HTTPS 强制、跨主机 query 剥离（sharecode 不外泄） |
| 证书错误拒绝 | 5 处 `onReceivedSslError` 全 `handler.cancel()` | **有效**：`EduLoginActivity.java:95`、`EduPortalActivity.java:170`、`EduQueryActivity.java:153`、`SchoolSiteActivity.java:197`、`TimetableWebActivity.java:55` |
| 无 JS 原生桥 | `git grep addJavascriptInterface` | **有效**：应用代码零命中；5 处 WebView 仅 `setJavaScriptEnabled(true)` |
| 更新包身份校验 | `UpdateCheck.java:383-445` | **有效**：字节数 + SHA-256 + 包名 + versionCode + 签名证书 SHA-256 集合比对，失败删包；用户点"安装"才触发 |
| 版本单调 | `build_preview.py:159-181` | **有效**：`update.json` / `beta.json` 取最大 versionCode，小于等于即构建失败 |
| 实验性探测隔离 | `build_preview.py:67-91`、`scripts/test_probe_boundary.py` | **有效**：22 项双向断言；本次确认正式包 dex 不含 `LifeProtocolProbe` 与 `dev/mode/start` |
| 敏感信息构建闸门 | `build_preview.py:219, 383-387`、`scripts/test_secrets.py` | **有效但范围有限**：打包前无条件跑、打包后 `--apk` 复查、失败删包；实测 2.6.0 与 2.6.1-beta.1 APK 零命中 |
| 支付/用水防护 | `UseSession` / `WaterControl` / `PendingUse` | **有效**：不盲重试、服务端结果为准、命令前持久化、账户归属隔离（详见已有审计 S5） |
| CI 测试入口 | `.github/workflows/docs-ci.yml` | **有效但仅 advisory**：8 个测试脚本 + 文档存在性 + doc-sync 提示；最近 8 次 push 全 success |
| Snapshot 防泄露 | `SnapshotPolicy`、`FLAG_SECURE` | **有效（静态）**：deny-list + 离开时清残留；真机效果未验证 |

---

## 3. 漏洞与风险清单

### P1 — 高

#### P1-A main 分支无保护，CI 无必需检查

- **证据**：GitHub API `GET /repos/shynekoo/CampusKit/branches/main/protection` → **404 Branch not protected**；`docs-ci.yml` 中 doc-sync 步骤注释明确为 "advisory"；无 `CODEOWNERS`（仓库未跟踪该文件）。
- **触发条件**：有写权限者（或被盗 token）直接 push 到 main。
- **影响范围**：恶意 commit 可绕过全部本地闸门成为"已通过 CI 的 main"。由于签名私钥不在仓库/GitHub Actions（`tools/keys/preview.p12` 仅本地、CI secrets 数 = 0），攻击者**不能直接产出可安装 APK**，但可污染源码、测试、清单与下载站页面。
- **定性**：**已验证的配置缺口**。
- **修复建议**：开启分支保护，要求 `Docs & Tests` 成功 + 1 人 review，禁止 force push，要求签名 commit；把 doc-sync 从 advisory 改为独立 job（失败仅警告，不拖累主 job）。

#### P1-B 无 CI 级发布闸门，无法证明产物与源码同源

- **证据**：`.github/workflows/docs-ci.yml:3-4` 自述 "does NOT build, sign, publish"；全仓只有一个 workflow；`build_preview.py` 的闸门只在本地出包时触发；CI 不跑 `test_secrets.py --apk`，也不核对清单 `sha256` 与实际 APK。
- **触发条件**：本地 `--skip-tests` 构建（`build_preview.py:223` 跳过 7 项测试但**不跳** `test_secrets.py`）后人工上传。
- **影响范围**：一个通过敏感扫描但未通过核心/隐私/边界测试的包可被签名并发布；清单字段错误（URL 指向旧包、bytes/sha256 与实际不符）只能靠人工发现。
- **定性**：**已验证的流程缺口**（非已被利用）。
- **修复建议**：见第 5 节"发布闸门"设计——不要求 CI 持有签名私钥，改为 CI 产出**验签报告 + 清单一致性报告**，本地出包脚本读取门禁结果后才允许上传。

### P2 — 中

#### P2-A 趣智签名盐残留在历史 blob / tag 归档 / 旧 Release（当前更新链路已干净）

- **证据**：
  - `git rev-list --objects --all` + 字面量 SHA-256 比对：**1314 个唯一文本 blob 中 47 个含禁用字面量**；139 个提交全部带形态特征。
  - 本地 `delivery/科信小助手-2.5.9.apk` 经 `test_secrets.py --apk` 扫描 **3 项命中**；GitHub `v2.5.9` 资产 `kexin-xiaozhushou-2.5.9.apk` 的 SHA-256（`b022159d…`）与本地带盐文件不同，但同属 2.5.9 版本家族。
  - **修正核实**：`delivery/update/update-github.json` 的 `url` 实际为 `.../releases/download/v2.6.0/kexin-xiaozhushou-2.6.0.apk`；远端 v2.6.0 资产 SHA-256 `8658a047…` = 清单值，本地 `2.6.0.apk` 扫描零命中。**当前正式更新链路分发的已是干净包**。
  - `docs/security.md:75-88` 已如实记录 R2 未完成；`docs/known-issues.md` 说明旧版仍可下载。
- **触发条件**：用户手动下载旧 Release / 旧 tag 源码归档，或克隆仓库后从历史取该值。
- **影响范围**：趣智平台充值类请求签名；项目自 1.4.x 起已无充值入口，**无本地可利用链路**。冒用/合规风险，非本项目用户数据泄露。服务端是否仍接受**无法验证**（按红线不做真实请求）。
- **定性**：**已验证的历史残留事实 + 能力边界未验证的潜在风险**。不是活跃分发风险，但**不得视为已关闭**。
- **修复建议**：① 保持 `test_secrets.py` 硬阻断；② 不重写 Git 历史（理由见 `docs/security.md:95-100`），保留披露；③ 下载页提示不使用旧版协议探测入口已有；④ 真正关闭条件是对方轮换密钥，**不得勾销跟踪状态**。

#### P2-B `test_secrets.py` 检测面有限，存在结构性漏报

- **证据**（`scripts/test_secrets.py`）：
  - `tracked_files()` 只扫 `git ls-files`（:134-140），**未跟踪新文件不扫**；CI checkout 后文件已跟踪可覆盖，但本地新增文件在 `git add` 前是盲区。
  - `BANNED_LITERALS` 仅 3 个已知值（:42-49）；`CREDENTIAL_PATTERNS` 仅 10 条固定前缀（AWS AKIA / 阿里 LTAI / Stripe / GitHub / Slack / Google API Key）（:52-64）。**无通用熵检测**、无 Gitee/Cloudflare/企业微信 token 形态、无通用 `password/secret/token=...` 赋值检测。
  - `scan_text` 只处理 `TEXT_SUFFIXES`（:121-124）；二进制资源、图片元数据不扫。
  - `LITERAL` 最多 600 字符（:131），超长常量可能漏。
  - `KNOWN_THIRD_PARTY` 的慧生活授权串只 **NOTE 告警不阻断**（:66-69, 199-201）——这是已知并接受的风险（R1），但扫描器层面无法区分"新增泄漏"与"既有告警"。
  - `scan_apk` 跳过 `META-INF/` 签名块（:249），合理；但 `CREDENTIAL_PATTERNS` 的 `AIza` 之类规则对 dex 内宽字符/拆写常量仍可能漏。
- **触发条件**：新类型凭据以未登记形态进入代码；或未跟踪文件被直接打包。
- **影响范围**：闸门可能被绕过而不报警。
- **定性**：**已验证的检测范围限制**（非已发生泄漏）。
- **修复建议**：不重写脚本。① 增补形态规则（Gitee、Cloudflare、通用私钥/PKCS8、generic secret 赋值）；② 加**可选**高熵检测（仅对新增行，避免全仓误报）；③ 引入 Gitleaks 作为历史/全量补充（见 P2-F）；④ 出包前对 `client/build/preview` 中间产物也跑一次 `--apk` 思路的扫描。

#### P2-C 本地 189 个被忽略的历史 APK 未做系统性残留清点

- **证据**：`git status --ignored` 显示 `delivery/` 下 **189 个 APK**；抽样：`1.0.0` 命中 1 项、`2.5.9` 命中 3 项、`2.6.0` 与 `2.6.1-beta.1` 零命中。这些文件被 `.gitignore` 的 `*.apk` 排除，不在仓库、不进 CI。
- **触发条件**：手工复制某个旧 APK 到 `delivery/update/` 并发布。
- **影响范围**：带盐旧包被重新分发；`build_preview.py` 的产物复查只覆盖**刚签出的那一个**文件，不覆盖目录中其他 APK。
- **定性**：**潜在风险**。
- **修复建议**：① 发布脚本在复制 APK 前对源文件跑一次 `test_secrets.py --apk`；② 对 `delivery/update/` 全部 APK 做一次定期扫描（可复用同一脚本，多 `--apk` 参数）；③ 本地归档按项目约定保留即可，不需要删除。

#### P2-D 依赖 Bouncy Castle 1.72 有已知 CVE，且无自动化依赖漏洞扫描

- **证据**：`scripts/build_preview.py:247` 固定 `bcprov/bcpkix/bcutil-jdk15to18-1.72.jar`；NVD 查询确认 1.72 受影响于 CVE-2023-33201（<1.74 LDAP 注入）、CVE-2024-30172（<1.78 Ed25519 无限循环）、CVE-2025-8916（1.44–1.78 PKIXCertPathReviewer 资源耗尽）、CVE-2025-14813（1.59–1.80.2 G3413CTR 弱算法）、CVE-2026-15055（<1.85 PBES2 KDF 无界）。
- **可达性**：代码检索显示 BC **未被应用直接引用**（仅 PDFBox-Android AAR 内部可能使用）；应用不调用 `PKIXCertPathReviewer` / LDAP CertStore / Ed25519 / PBES2 解密。PDF 解析入口在 PDFBox-Android 内部，**具体调用链未验证**。
- **定性**：**潜在风险（可达性未验证）**，不能因"未直接 import"就判定无风险，也不能把 CVE 直接当漏洞。
- **修复建议**：① 升级到无上述 CVE 的 BC 版本（需同步验证 PDFBox-Android 兼容性与 SHA-256 固定）；② 引入免费依赖扫描（GitHub Dependabot 对无 Gradle 仓库支持有限，建议用 `dependency-review-action` + 自维护 `client/THIRD_PARTY.md` 版本清单，或 OSSF Scorecard）；③ 明确记录"不可达"的判定依据而非笼统写"已审计"。

#### P2-E `--skip-tests` 可产出绕过 7 项守卫的签名包

- **证据**：`build_preview.py:223-230`：`--skip-tests` 跳过 core / build_config / probe_boundary / diag_privacy / diag_files / webview / analytics；`test_secrets.py` 与产物复查仍在（:219, 383）。
- **触发条件**：排障构建后被误当正式包上传。
- **影响范围**：可能产物不含用水控制、含实验探测、或诊断隐私守卫失效——但敏感信息闸门仍生效。
- **定性**：**已验证的流程风险**。
- **修复建议**：`--skip-tests` 产物文件名加 `-internal` 后缀并写入 `.build.json` 的 `tests_skipped: true`；发布脚本拒绝该标记的包。

#### P2-F 无 CodeQL / Gitleaks / 依赖扫描 / Scorecard

- **证据**：远端 `.github/workflows/` 仅 `docs-ci.yml`；仓库 secrets 数 0；无 `codeql-config`、无 gitleaks 配置。
- **定性**：**已验证的检测缺口**。
- **修复建议**：全部选免费方案，见第 5 节。

### P3 — 低

#### P3-A `SmsLoginProtocol` 使用 MD5 生成请求签名字段

- **证据**：`client/core/src/io/qzxy/lite/core/SmsLoginProtocol.java:36-42`，`secret = MD5(phone前3 + phone第8-11位 + 固定串)`；调用方 `SmsAccountApi.java:33` 等。
- **触发条件**：短信登录请求。
- **影响范围**：这是**对方平台的协议要求**（固定字段拼接），不是本项目自建密码哈希；MD5 在此不是"存储密码"用途。无法在不破坏兼容性的情况下更换。
- **定性**：**已知约束，非本项目可修复漏洞**。
- **修复建议**：不改协议字段；在技术文档注明"MD5 为对接方协议要求，非凭据存储"。

#### P3-B 慧生活 `AUTH_INFO` 硬编码授权串（R1）

- **证据**：`client/android/src/io/qzxy/lite/preview/AlipayLogin.java:30`；`test_secrets.py:67-69` 仅告警。
- **定性**：**已存在的有效防护 + 已披露的剩余风险**。能力边界受限于对方平台；删除会导致登录/用水不可用（见 `docs/security.md:67-73`）。
- **修复建议**：保留披露，不做"消除扫描告警式"删除；等待 HTTPS 授权入口可行性验证。

#### P3-C Water深链会话票据（R3）

- **证据**：`AlipayWaterLink` 把会话票据放入 `alipays://` query；隐式 scheme 可被同名应用截获。
- **定性**：**平台协议决定的剩余风险**；已有约束：不打印、不进剪贴板、不分享，`test_diag_privacy.py` 守卫。
- **修复建议**：保持现状，不重复改造。

#### P3-D 快照/FLAG_SECURE 与第三方 SDK 行为真机未验证

- **证据**：`docs/known-issues.md:34-45` 列为未验证；无 adb 环境。
- **定性**：**无法验证**。
- **修复建议**：发布前真机验收清单勾选（不属本轮范围）。

---

## 4. 自动化检测覆盖表

| 检查项 | 现有实现 | 运行位置 | 误报/漏报评估 | 建议 |
| :-- | :-- | :-- | :-- | :-- |
| 已知禁用字面量 | `test_secrets.py` SHA-256 比对 | CI + 构建前 + 构建后产物 | 只认 3 个值；拆写靠拼接兜底 | 保留；增补 Gitleaks |
| 我方凭据形态 | 10 条固定前缀正则 | 同上 | 未覆盖 Gitee/CF/通用赋值、无熵检测 | 增补规则 |
| 被跟踪但忽略的文件 | `git ls-files -ci` | 同上 | 只查已跟踪，未跟踪盲区 | CI 全量 checkout 已覆盖 |
| 实验产物/签名材料入库 | 后缀/文件名黑名单 | 同上 | 改扩展名可绕 | 保留 |
| 本机绝对路径 | 3 条路径正则 | 同上 | 其他 OS/格式漏 | 可选增补 |
| Core 规则断言（1554） | `test_core.py` | CI + 构建 | 无已知误报 | 保留 |
| 构建开关（7） | `test_build_config.py` | CI + 构建 | 静态 | 保留 |
| 实验探测边界（22） | `test_probe_boundary.py` | CI + 构建 | 双向断言，强 | 保留 |
| 诊断隐私（717） | `test_diag_privacy.py` | CI + 构建 | 静态 + 值层由 core 断言 | 保留 |
| 日志轮转实跑 | `test_diag_files.py` | CI（**缺 SDK 时 SKIP**）+ 构建期强制 | CI 中恒 SKIP → 报告 green 但该项未执行 | 在 CI 明确打印 SKIP 原因，勿让人误读为通过 |
| WebView 策略（5） | `test_webview_policy.py` | CI + 构建 | 只查导航 HTTPS-aware；不查 SSL handler / JS bridge | 增补 4 类断言 |
| UI 契约（388/1025 行） | `test_ui_contract.py` | **仅 CI**；`build_preview.py` 不跑 | 构建期漏检 | 出包前补跑 |
| 统计隐私（77 + node 18） | `test_analytics.py` | CI + 构建 | 静态 + worker 测试 | 保留 |
| 文档存在性 | `docs-ci.yml:68-104` | CI | 只查存在/非空，不查内容 | 保留 |
| Doc-sync 提示 | `check_doc_sync.py` | CI（advisory）+ 本地 | 只提示不阻断，设计如此 | 保留 |
| APK 产物敏感扫描 | `test_secrets.py --apk` | **仅构建期** | 只扫当次产物 | CI 增加发布候选扫描 |
| 签名验真 | `apksigner verify --verbose` | 仅构建期 | 无 CI 复核 | 见第 5 节 |
| 清单字段一致性 | 无自动测试（部分由 `test_ui_contract.py` 版本守卫覆盖） | — | **缺口** | 新增 `test_release_manifests.py` |
| 依赖 CVE 扫描 | 无 | — | **缺口** | Dependabot / dependency-review / Scorecard |
| 密钥泄露全历史扫描 | 无（`test_secrets.py` 只扫当前树） | — | **缺口** | Gitleaks（含历史） |
| 代码语义漏洞 | 无 | — | **缺口** | CodeQL |
| 分支保护 / required checks | 无 | — | **缺口** | GitHub 设置 |

---

## 5. GitHub Actions 改造方案

### 5.1 总原则

- **不引入签名私钥到 CI**：保持 `tools/keys/preview.p12` 与口令只在本地。CI 只做"可验证的报告"，不做签名/发布。
- **全部免费**：GitHub 原生 + 官方免费 Action。
- **所有 `uses:` 固定到 40 位 commit SHA**（当前 `@v4/@v5` 是可变 tag，属供应链风险）。
- `permissions: contents: read` 保留；Gitleaks/CodeQL 需要 `security-events: write`（仅这两个 job）。

### 5.2 工作流结构（建议 4 个文件）

**A. `.github/workflows/security.yml`（新增，push + PR + schedule）**

```yaml
on:
  push: { branches: [main] }
  pull_request:
  schedule: [{ cron: '0 18 * * 1' }]   # 每周一 18:00 UTC+8 02:00
permissions: { contents: read, security-events: write }
jobs:
  gitleaks:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@< pinned SHA >  # fetch-depth: 0
      - uses: gitleaks/gitleaks-action@< pinned SHA >
        env: { GITHUB_TOKEN: ${{ secrets.GITHUB_TOKEN }} }
        # 首次接入先 --no-baseline 全历史跑一次；已知盐值按 docs/security.md R2 建立基线
        # 例外，不新增忽略规则掩盖；基线文件本身写明理由与到期复核日期
  codeql:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@< pinned SHA >
      - uses: github/codeql-action/init@< pinned SHA >
        with: { languages: java, queries: security-extended }
      - run: python scripts/bootstrap_android.py   # 或仅让 CodeQL build-mode: none 扫源码
      - uses: github/codeql-action/analyze@< pinned SHA >
  dependency-review:                 # 仅 PR
    if: github.event_name == 'pull_request'
    runs-on: ubuntu-latest
    steps:
      - uses: actions/dependency-review-action@< pinned SHA >
      - run: python scripts/check_third_party_pins.py   # 新增：核对 client/THIRD_PARTY.md 版本与 CVE 清单
```

**B. `.github/workflows/docs-ci.yml`（改造现有）**

- `uses:` 全部改 SHA；合并 doc-sync 为非阻断 job；
- 增加 `test_ui_contract.py`（已在）、把 `test_secrets.py --staged` 用于 PR 增量扫描；
- 增加 `test_release_manifests.py`（新增脚本）：核对 6 份清单的 `version`/`versionCode`/`bytes`/`sha256`/`url` 与 `.build.json`、manifest、AppChangelog 一致；`bytes` 与可下载资产的 `Content-Length` 一致；`sha256` 与实际资产一致（用 GitHub API 只读获取，不需凭据）。

**C. `.github/workflows/release-gate.yml`（新增，tag push / workflow_dispatch）**

```
触发：push tags 'v*' 与 'preview'；或手动输入版本号
权限：contents: read（不写 Release）
步骤：
  1) checkout + 全部 8 个测试
  2) test_secrets.py 全量
  3) 下载对应 Release 资产 → test_secrets.py --apk + apksigner verify --verbose
  4) 核对资产 SHA-256/字节数与清单一致；比对签名证书与仓库公布的指纹（不在文档里写指纹）
  5) 输出 job summary：PASS/FAIL 表格；FAIL 时 exit 1
结论：这是"发布门禁报告"，发布动作仍由本地签名后人工/既有 Beta 链执行；
      CI FAIL 时发布者不得上传（流程约定 + 分支保护强制）
```

**D. `.github/dependabot.yml`（新增）**

- ecosystem: `github-actions`（每周更新 action 版本，配合 SHA 固定需人工确认）；
- 无 Gradle，`maven` ecosystem 不适用，依赖 CVE 走 `dependency-review-action` + 自建清单。

### 5.3 发布闸门设计（不破坏现有 Beta 自动发布）

- **保留**：`build_preview.py` 现有闸门（敏感扫描无条件、产物复查失败删包）与 Beta 自动发布链。
- **增加失败阻断**：
  1. 本地出包成功后，`build_preview.py` 生成 `.build.json`，其中新增 `checks` 字段记录 8 项测试是否执行、`tests_skipped`、`apksigner_verified`、`sha256`。
  2. 上传前由发布流程读取 `.build.json`；任一项为 false/skip → 阻断上传。
  3. CI `release-gate.yml` 对已上传资产做独立复核；复核 FAIL → 删除或替换资产（需用户确认，不在 CI 自动删）。
- **份额外保险**：`test_ui_contract.py` 纳入 `build_preview.py` 默认测试链（当前只 CI 跑）。

### 5.4 定期扫描

- Gitleaks + CodeQL：`schedule` 每周一次；
- 依赖 CVE：Dependabot 每周 + Scorecard 每周（可选，公开仓库免费）；
- 历史泄露：Gitleaks 首次全历史 + 基线，之后增量；基线变更必须 review。

---

## 6. 实施顺序（分阶段，均为建议，本轮未执行）

| 阶段 | 修改文件 / 动作 | 预期效果 | 风险 | 验证方法 |
| :-- | :-- | :-- | :-- | :-- |
| **0. 立即（无需改代码）** | GitHub 设置：开启 main 分支保护 + required check `Docs & Tests` + 1 review + 签 commit | 阻断直推 | 需管理员权限；先确认无在途 PR | 再查 branch protection API 非 404；试推应被拒 |
| **1. 低风险、纯 CI** | 新增 `security.yml`（Gitleaks + CodeQL + dependency-review）；`docs-ci.yml` uses 改 SHA | 自动扫密钥/代码/依赖；action 供应链固定 | Gitleaks 全历史必报已知盐 → 需建基线；CodeQL 可能误报 | 先 `workflow_dispatch` 手动跑；SARIF 上传成功；已知告警有基线说明 |
| **2. 清单一致性** | 新增 `scripts/test_release_manifests.py`；接入 CI | 自动发现"清单指向旧包/hash 不符" | 需处理多渠道 6 份清单差异 | 对当前 6 份清单跑应 PASS；故意改错一份应 FAIL |
| **3. 发布闸门** | 改 `build_preview.py` 写 `.build.json.checks`；新增 `release-gate.yml`；出包链补跑 `test_ui_contract.py` | Beta 与正式版上传前均有硬阻断 | 改动构建脚本需回归 | 跑全部 9 个测试 + 一次 `--field-water --beta` 构建；故意 `--skip-tests` 应阻断发布 |
| **4. 依赖升级** | 升级 BC 至无 CVE 版本，重算 SHA-256，更新 `client/THIRD_PARTY.md` | 消除 P2-D | PDFBox-Android 兼容性需验证 | 构建 + `test_core.py` + 真机 PDF 导入（未验证项如实记录） |
| **5. 分发面核查** | 确认 `update*.json` 三渠道均指向干净的 v2.6.0（**本次已核实 GitHub 渠道如此**）；`delivery/update/` 全量 `--apk` 扫描 | 防止旧包被重新分发 | 换源影响升级链路 | 三渠道清单字段一致 + 直链 200 + 客户端覆盖升级 |

---

## 7. 不建议修改的部分

| 现有实现 | 理由 |
| :-- | :-- |
| Keystore + AES-256-GCM 凭据存储 | 参数正确（GCM/NoPadding/256/randomized IV/AAD），退出先删密钥；重复改造只增加回归风险 |
| `UpdateCheck` 下载与验签链 | 逐跳 HTTPS + 防环 + 字节数/SHA-256/包名/versionCode/签名证书比对齐全；已实跑验证 |
| 支付/用水状态机（`UseSession`/`WaterControl`/`PendingUse`） | 不盲重试、服务端结果为准、命令前持久化、账户隔离；已有 S5 审计与 core 断言 |
| WebView `handler.cancel()` 与零 JS Bridge | 5/5 已核验；无需引入额外沙箱 |
| `test_secrets.py` 的慧生活 NOTE 告警 | R1 是平台约束，删除会破坏登录/用水；"消除告警式删除"违反项目要求 |
| `SmsLoginProtocol` 的 MD5 | 对接方协议要求，不是自建密码哈希；改不了也不该改 |
| Git 历史与 tag 归档 | 值早已公开，重写收益近零、破坏面极大（见 R4） |
| 本地 189 个历史 APK 归档 | 项目约定保留；只需防止重新分发，不需删除 |
| 无 Gradle / Java 8 字节码 / 手工 AAR | 架构决策，不引入 Kotlin/Compose/Gradle |

---

## 最小可行安全升级方案（MVP）

**目标：用最小改动堵住"push 后无人把关"和"发布前无阻断"两个真问题。**

1. **开分支保护**（0 代码）：main 要求 `Docs & Tests` 通过 + 1 review + 禁 force push。
2. **加一个 `security.yml`**（约 60 行）：Gitleaks（全历史 + 基线）+ CodeQL（Java，`build-mode: none`），push/PR + 每周定时；action 全部 SHA 固定；权限 `contents: read` + `security-events: write`。
3. **加一个清单一致性测试**（约 80 行 Python，复用 `UpdateManifest` 思路）：核对 6 份清单与 `.build.json` 的字段一致性，进 CI。
4. **给 `build_preview.py` 加一行门禁**（不改业务逻辑）：`.build.json` 写 `checks_passed: true`；`--skip-tests` 时写 false；发布脚本读到 false 即拒传。现有 Beta 自动发布链完全保留。
5. **正式源核查（非换源）**：本次已核实 GitHub 正式源已指向干净的 `v2.6.0`（资产 SHA-256 与清单一致）；MVP 只需把这一校验**自动化**（阶段 2 的清单一致性测试），并确认 WorkBuddy / Gitee 两渠道同样指向 2.6.0；`beta.json` 不动，避免影响 Beta 用户。**不做主动换源动作**。

**预期结果**：push/PR 后自动跑密钥、代码、依赖、清单四类检查；发布前本地与 CI 双重阻断；不触碰签名私钥与现有 Beta 自动发布机制。全部工具免费，架构不被强制改造。

---

## 附：本次实跑测试记录

| 测试 | 结果 |
| :-- | :-- |
| `test_secrets.py` | PASS（293 文本 / 0 跟踪但忽略 / 1 已知第三方告警） |
| `test_core.py` | PASS（1554 断言） |
| `test_build_config.py` | PASS（7 配置） |
| `test_probe_boundary.py` | PASS（22 项） |
| `test_diag_privacy.py` | PASS（717 项） |
| `test_webview_policy.py` | PASS（5/5） |
| `test_analytics.py` | PASS（77 + worker 18） |
| `test_ui_contract.py` | PASS（388 UI 契约锚点） |
| `test_diag_files.py` | 未跑（需 Android SDK；CI 中按设计 SKIP，不标记为已通过） |
| APK 抽样 | 2.6.0 / 2.6.1-beta.1 零命中；2.5.9 三项命中；1.0.0 一项命中 |
| 远端 CI | 最近 8 次 push 全 success |
| 分支保护 | 未开启（404） |
| GitHub Actions secrets | 0 个 |
