# CampusKit 3.0 · Beta.3 手机验收

**PASS · GitHub 和 Gitee 已发布。** `2.6.1-beta.3 / 1902` 从源码提交 `d5f968dccb2d5e810da96788e071b1adbcf5bd9b` 的干净副本通过 Gradle `campusBeta` 构建。手机验收仍为 **UNVERIFIED**。

## 版本与渠道

- **PASS · 版本分配。** GitHub 已发布 Beta.2 的代码为 238，G2 正式/Beta 签名测试包为 251、252。存档中实际核对了同一 applicationId 的历史本地测试包，最高为 1901。候选使用 1902，后续要覆盖此预览的版本代码须继续递增。
- **PASS · 源码提交。** 两边的 `v2.6.1-beta.3` 均指向该构建提交，APK 中的版本控制元数据、构建报告和版本清单已核对。
- **PASS · 渠道。** GitHub 与 Gitee 的独立版本 Release 均包含 APK、`beta.json` 与构建报告，固定 `preview` 的清单均已更新和匿名回读。国内下载站延期，正式版清单未更改。 [GitHub 预览发布](https://github.com/shynekoo/CampusKit/releases/tag/v2.6.1-beta.3) · [Gitee 预览发布](https://gitee.com/sun-heyue/CampusKit/releases/tag/v2.6.1-beta.3)
- **FAIL · 已知历史测试。** PDF 字形夹具的首条记录教师字段不匹配，沿用 G2 复测结果及原断言。

## 构建和发布闸门

| 项目 | 状态 | 证据 |
| --- | --- | --- |
| Gradle 构建 | PASS | 沿用锁定工具链和输入，严格依赖验证下运行 `:core:check` 与 `:app:assembleCampusBeta`，退出 0。APK 包名为 `io.qzxy.lite.preview`。用水标志启用，内部诊断与设备测试关闭，APK 通过 Manifest、DEX 和敏感信息守卫。 |
| 发行签名 | PASS | 与 Beta.2 使用同一发行证书，v2/v3 验签、对齐和签名后复扫通过。发行 APK 为 6,031,286 字节，SHA-256 为 `b7ef26129e05dc849c05e47fb556b587407b663678a1d2aecbd3a70c3a80ecd3`。 |
| JVM、Gradle 回归和发布回归 | PASS | JVM 1509 项、诊断文件 6650 项及原 Python 守卫通过，发布一致性回归 16 项、上传闸门回归 6 项通过。两组 Node 测试入口退出 0。 |
| 源码安全扫描 | PASS | 临时索引通过 `test_secrets.py --staged`。按官方 SHA-256 验证的 Gitleaks 8.30.1 对拟提交 diff 扫描退出 0。 |
| CI | PASS | Docs & Tests、CodeQL、增量 Gitleaks 通过，CodeQL 无新增告警。全历史 Gitleaks 任务标红，提交前后为相同的 17 项历史命中。 |
| GitHub 与 Gitee 发布预检 | PASS | 用最终 APK、构建报告和两个渠道清单运行原发布闸门和 dry-run。国内站显式延期。 |
| 最终线上回读 | PASS | 两个 APK 直链及固定预览清单均匿名 GET 成功，APK 摘要与构建报告一致。 |
| 发布当日旧脚本 `--remote` | FAIL | 旧脚本把 GitHub 线上清单与延期的国内站本地清单比较。当时已对两个活跃渠道分别独立核对。 |
| 修复后双渠道 `--remote` 复测 | PASS | GitHub 和 Gitee 各自使用对应清单校验线上 APK，国内站仍为 DEFERRED。发布一致性回归 17 项通过，包括两渠道清单匹配但其中一个 APK 摘要错误时必须阻断。 |

对照 G2 的 `251`、`252` 后确认，其测试签名有效，发布报告却缺失，且版本与既有发布清单不同，因此发布闸门拒绝。Beta.3 预检修复了默认渠道显式延期时的清单定位问题，并验证活跃清单仍参与 APK 核验、摘要不符仍为 FAIL、全部延期仍为 UNVERIFIED。拟发布清单和 APK 报告均保存在隔离目录。

与 G2 Beta 候选相比，预检的 32 个 `res/` 文件和 112 个 assets 的内容一致，两包均无 JNI 文件。最终 Release 以从干净源码提交重建后的 APK 和本页所列摘要为准。

## 下载与应用内更新

手机上可直接下载签名 APK，也可在「更多 → 更新渠道」选 GitHub 或 Gitee，并启用「接收预览版更新」。与 Beta.2 同包名、同签名且版本码更高，符合覆盖安装的静态条件。 [GitHub APK](https://github.com/shynekoo/CampusKit/releases/download/v2.6.1-beta.3/campuskit-2.6.1-beta.3.apk) · [Gitee APK](https://gitee.com/sun-heyue/CampusKit/releases/download/v2.6.1-beta.3/campuskit-2.6.1-beta.3.apk)

## 手机验收清单

**PASS · 手机安装。** 用户反馈 Beta.3 已安装成功。安装起点、覆盖方式、启动和数据留存仍待确认，下表其余项目继续记为 **UNVERIFIED**。

| 测项 | 手动检查 |
| --- | --- |
| 覆盖安装与启动 | 确认安装前的 App 版本、有无卸载或清除数据，以及安装后能否进入首页。 |
| 课表、主题、偏好 | 看原有课表、历史周次、主题、背景、设置及桌面挂件是否保留。 |
| 教务 | 检查已有登录、成绩和学业情况。 |
| 学生评价 | 打开列表和详情，检查状态及已填内容。 |
| 慧生活、趣智校园 | 查看入口、设备页、扫码、相册识别和既有账号状态。 |
| 支付宝 | 检查授权页返回后 App 的导航与状态。 |
| 更新、诊断与备份 | 检查 GitHub 预览更新读取、诊断设置与日志、备份入口。 |
| 导航 | 检查返回手势、Tab 切换、旋转和深色模式。 |

本轮 Beta.3 发布与手机安装确认已收尾。其余项目保留当前实测状态。支付、设备实际用水及评价提交由用户决定并手动执行。双渠道复核已达成，正式默认切换仍待数据和业务兼容性验收。
