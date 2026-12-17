# AGENT-HANDOFF · 科信小助手（CampusKit）接手指南

> 最新接手入口：[docs/agent-handoff.md](docs/agent-handoff.md)。以下保留 2026-12-01 的交接记录；不要将旧版构建、发布或架构说明当成现状。

供任意版本、任意 Agent 接手时快速对齐现状。原则：**以当前仓库代码和技术文档为准，不凭记忆推断**。
本文只写现状与硬约束；逐轮排查过程不入库，需要时查 Git 历史与 [`CHANGELOG.md`](CHANGELOG.md)。

## 一、项目概况

- 河北工程大学科信学院学生的第三方 Android 校园助手：教务（课表 / 成绩 / 学业情况 / 空教室 / 学生评价）+ 校园生活（慧生活798 用水、趣智校园余额与使用码、取件与官网快捷入口）。
- 单 APK、无后端、无 Gradle：Java + 原生 View，Python 脚本调官方 `aapt2` / `d8` / `zipalign` / `apksigner` 出包。
- 仓库里没有任何服务端代码：匿名统计功能已整体删除（客户端、构建参数、`server/analytics-worker/`、测试与文档）。
- 模块：`client/android`（界面）、`client/core`（不依赖 Android 的规则层）、`client/fieldtest`（用水控制 source set，`--field-water` 时整组编入，**正式版即带该开关，故这组文件在正式包内**）、`scripts`（构建 / 断言 / 发布辅助）、`docs`（技术文档）、`delivery`（发布说明与更新清单）。
- Android 9.0+（API 28），targetSdk 36。**权限 4 项**：网络、网络状态、相机（扫码）、安装 APK。
- 第三方：ZXing 3.5.3、PDFBox-Android 2.0.27.0、Bouncy Castle 1.87、支付宝 SDK 15.8.42，版本与 SHA-256 固定在构建脚本。

## 二、当前状态

| 项 | 值 |
| :-- | :-- |
| 线上正式版 | **2.6.0 / 236**（tag `v2.6.0`） |
| 线上预览 | **2.6.1-beta.2 / 238**（tag `v2.6.1-beta.2`，GitHub + 国内下载站）；Gitee 仍是 2.6.0-beta.18 / 235，本轮按发布者要求不处理 |
| 本地待发布 | 无。`2.6.1-beta.2` 已发布，**等真机验收通过后再决定是否出正式版** |
| 当前分支 | `main`，已提交并推送（本轮安全整改 + Beta 发布） |
| 断言 | core 1509 · build_config 7 · probe_boundary 20 · diag_privacy 692 · diag_files 6650 · webview 5 · ui_contract 385 · secrets_rules 16 · release_check 11 · publish_gate 6 |

三处发布限制（WorkBuddy 站点账号不匹配、预览清单按渠道各一份、预览通道默认关闭）与各问题的历史结论见
[`docs/agent-handoff.md`](docs/agent-handoff.md)。安全边界与已知残留风险见 [`docs/security.md`](docs/security.md)。

### 本轮发布（2026-12-01）

| 项 | 值 |
| :-- | :-- |
| 版本 / tag | `2.6.1-beta.2` / `v2.6.1-beta.2`（预发布） |
| 源码提交 | `af81046`（tag 直接指向该提交，非分支 tip 的移动引用） |
| APK | `campuskit-2.6.1-beta.2.apk` · 6,203,327 B · `sha256 c51ee3aa…30ed7c1` |
| 构建形态 | `--field-water --beta`，`mode=campus_release`，`gate=passed`，`minSdk 28`，无实验探测、无统计、无内部诊断 |
| 渠道 | 国内下载站（已发布，页面与清单 200）；GitHub（版本 tag 的 Release + `preview` 清单入口） |
| 核对 | 下载站 `beta.json` 与 APK 直链实测 200；**回下载整包后 SHA-256 与清单逐字节一致**，`apksigner` 验签通过、证书指纹与 2.6.0 相同；GitHub 资产以 API 服务端摘要核对，`sha256` 与本地一致 |
| 未核对 | 本机到 `release-assets.githubusercontent.com` 的 TLS 握手超时（代理受限），**公网 CDN 直链未实测**，需在真机或正常网络复核 |

闸门命令（可复现）：`python scripts/publish.py --channel beta --version 2.6.1-beta.2 --defer beta-gitee.json --defer-reason "Gitee 本轮不处理"`。

## 三、发版前必做（用户明确要求，缺一不可）

1. 构建 APK 并跑断言；写 `delivery/update/update.json`（`version` / `versionCode` / `notes` / `url` / `bytes` / `sha256`）。
2. GitHub 同步：`git push`、tag `vX.Y.Z`、建 Release 上传 APK、更新 README 的版本信息。
3. 下载站同步：新 APK 放进 `delivery/update/`，`update.json` 更新，重新发布站点。
4. 发布后核对线上页面与直链均返回 200。
5. 同步更新 `CHANGELOG.md` 与本文档的状态、遗留问题；核对版本号与 Git 提交；验证文档链接。

预览版按 `docs/build-and-release.md` 构建，清单按渠道各写一份，**只传包不传清单等于没发**。

## 四、遗留与风险

1. **真机验收是发布硬门槛**：`docs/real-device-acceptance.md` 未全部勾选前不得发布。
2. **预览通道默认关闭**：用户须自选渠道并打开「接收预览版更新」。
3. **实验性协议探测已删除**：探测实现、诊断菜单入口、`client/fieldtest/experimental` 源集与 `--experimental-probe` 开关都已移除；用水页诊断菜单只剩两项只读操作。`build_preview.py` 仍断言 dex 中 `LifeProtocolProbe` 与 `dev/mode/start` 为 0，`scripts/test_probe_boundary.py` 守住源码。GitHub 与下载站的旧包已清到 2.6.0 基线，Gitee 本轮未处理；2.6.0 本身仍带该入口，只能由 2.6.1 正式版替换。
4. **统计功能已删除，服务端未下线**：线上 Worker / D1 / secret / cron 仍在，删除需要 Cloudflare 凭据；顺序与核对点见 [`docs/known-issues.md`](docs/known-issues.md)。**未完成，不得记作已解决。**
5. **PDFBox 与 Bouncy Castle 是死依赖**：2.1.1 删除 PDF 导入后没有调用点，但仍随包分发约 720 KB（BC 已升到 1.87，CVE 关闭）。清理已立项，做法与验收标准见 [`docs/build-and-release.md`](docs/build-and-release.md) 末节「后续构建优化」。
6. **Git 历史不可回滚的残留**：历史提交与 5 个 1.x APK 仍含已删除的充值签名盐；按 `docs/security.md` R4 的决定不重写历史。文档与日志只描述位置与处置，不写密钥原文。
7. **构建开关**：**正式版与预览版都必须带 `--field-water`**（不带会静默产出缺用水控制的只读包，2.5.5 / 2.5.7 就是这样丢过扫码跳转）；发布闸门现在会读 `.build.json` 的 `mode` / `field_water_build` / `experimental_probe_build` / `diagnostics_detail` 直接阻断形态不对的包。`--diagnostics` 只用于内部排障，产出与正式版同名，误传会污染更新通道。
8. **Gitee 渠道未更新（本轮明确延后）**：`preview` 仍是 2.6.0-beta.18，本地 `beta-gitee.json` 停在 2.6.1-beta.1 且未上传；发布闸门用 `--defer beta-gitee.json --defer-reason …` 显式记账，报告里是 `DEFERRED`，不是 PASS。ETA 取决于发布者何时提供令牌。
9. **签名**：`tools/keys/` 下的密钥与口令不进仓库；换签名会让已装用户无法覆盖安装。
10. **不要用 `git checkout .` / `reset --hard` 清工作区**，先确认有没有 WIP。

## 五、文档索引

| 文档 | 用途 |
| :-- | :-- |
| [`AGENTS.md`](AGENTS.md) | 开发流程、测试入口、文档红线、许可证维护（**权威**） |
| [`docs/agent-handoff.md`](docs/agent-handoff.md) | 现状快照、已解决问题的结论、分发现状 |
| [`docs/architecture.md`](docs/architecture.md) | 分层、数据流、不变量、文档归属 |
| [`docs/modules.md`](docs/modules.md) | core / android / fieldtest 模块清单 |
| [`docs/data-interfaces.md`](docs/data-interfaces.md) | 数据来源分类、入口类、写操作边界 |
| [`docs/security.md`](docs/security.md) | 安全架构、残留风险登记（R1–R4） |
| [`docs/build-and-release.md`](docs/build-and-release.md) | 构建开关、版本号规则、发布清单、CI |
| [`docs/real-device-acceptance.md`](docs/real-device-acceptance.md) | 真机验收清单（全部待勾选） |
| [`client/THIRD_PARTY.md`](client/THIRD_PARTY.md) | 第三方组件与许可证 |

---

*最后更新：2026-11-21 · 依据 `main` 当前提交与实跑断言*
