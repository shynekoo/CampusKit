# 变更日志

本项目所有值得注意的变更记录。格式参照 [Keep a Changelog](https://keepachangelog.com/zh-CN/1.1.0/)，按版本倒序。

## 当前状态

| 项 | 值 |
| :-- | :-- |
| 当前正式版 | **2.8.0**（versionCode `1999`，2026-12-15）；GitHub、国内下载站已上线，Gitee 暂未同步 |
| 上一版正式版 | 2.7.1（`1972`，2026-12-05） |
| 最新预览版 | 国内下载站 **2.9.0-beta.3**（`2010`，见 [beta.json](delivery/update/beta.json)）；GitHub / Gitee 本轮未同步 |
| 后续构建 | 见 [版本配置](release-versions.json) |
| 当前产物 | [GitHub Release](https://github.com/shynekoo/CampusKit/releases/tag/v2.8.0) · 16,288,227 B · `sha256 a1d02c45…b08175` |
| 最新预览产物 | 下载地址、文件大小和 SHA-256 见对应渠道清单 |
| 更新清单 | 正式 `update.json` / `update-github.json` / `update-gitee.json`；预览 `beta.json` / `beta-github.json` / `beta-gitee.json` |
| 版本规则 | 正式 `X.Y.Z`、预览 `X.Y.Z-beta.N`；`versionCode` 全局递增且不复用 |

**历史口径**（查旧账按这里，不要从下面的历史段落反推）：

- `2.5.8.1`（`209`）因四段版名使旧客户端解析失败、收不到更新，已由 2.5.9 取代；另有同名开发包（`199`，`6406500`），未发版。
- `2.5.8.2`–`2.5.8.9`、`2.5.10`–`2.5.13-beta.2`、`2.6.0-beta.*` 均为开发或预览迭代，各自未建 tag；功能最终并入 2.5.8 与 2.6.0。
- 更早版本的发布说明见 [`delivery/release-*.md`](delivery/)。

---

## [2.8.0] - 2026-12-15

- 重做首页、课表与校园服务界面：今日页卡片支持四列自由布局，可拖动并调整尺寸。
- 加入液态玻璃底栏、深色模式，以及可调节的动效与触觉反馈。
- 优化成绩与学业进度图表、设置页和桌面课表组件。
- 优化今日页小卡片排版：图标与文字居中，网址不再折行。

tag `v2.8.0`，`versionCode 1999`；GitHub Release 与国内下载站已上线同一批签名 APK，Gitee 本轮未同步。
源码：https://github.com/shynekoo/CampusKit/tree/v2.8.0

## [2.7.1] - 2026-12-05

- 新增小游戏跳一跳（测试版）

## [未发布]
- 跳一跳改用黑白棋子，单局达到 100 分解锁白棋。移除橘猫，缩小局内角色，调整擦边翻落与坠落遮挡。

- 跳一跳采用六套云上校园场景、全新棋子与机器人、校园物件平台及专属动作。支持时间、季节、随机或手动选景，补充画质和帧率选项。
- 可在暂停菜单查看成绩与精准落地率，在结算页预览、保存或分享本局明信片。原成绩和皮肤记录继续使用，精准落地率从本版本开始统计。

- 新增网页小游戏「橘猫快跑」（`games/orange-cat-run/`）：HTML5 Canvas 跑酷，支持闯关、无尽跑、30 秒、极限赛与三种 Boss，内置三首可切换背景乐；浏览器直接打开即可游玩。
- 今日页新增「橘猫快跑」卡片：应用内置单文件网页版（页面与背景乐在构建时合并进安装包），点按全屏打开，离线可玩，进度保存在本机。
- 橘猫快跑改为横屏触屏体验：进入后锁定横屏，竖握手机时提示旋转；底部「跳跃 / 躺下 / ⚡ 冲刺」均可触屏点按，界面与关卡提示全部改为触屏文案。
- 橘猫快跑进入后改为沉浸式全屏：隐藏状态栏与导航栏，内容铺满整屏（含挖孔区域），去掉四周留边；系统栏可临时划出并自动收回。
- 橘猫快跑默认显示在今日首页：默认排在今日课程卡片正下方，旧版本保存过布局的用户升级后自动补进一次。
- 今日页竖卡和大方卡的图标与文字整体居中，官网竖卡不再折行显示网址。带查询摘要的卡片将图标和标题并排显示。
- 今日首页支持四列自由布局、拖动、尺寸选择和本地恢复。课程卡增加倒计时和详情，底栏支持拖动切换与重复点击回顶。
- 更新课表、账号、教务、校园服务、设置和小游戏菜单的排版，增加成绩分布、学业进度、外观及动效偏好。

- 跳一跳暂时隐藏橘猫皮肤，旧装备回退到棋子。棋子蓄力用柔和滑哨，机器人用电子充能音。音效切换移至游戏右上角，返回面板显示分数及继续、重开、退出。机器人单局最高分 200 解锁，累计得分达到 1000 且最高分未达标时赠送。幽灵台可站立时间缩短至 3 秒。

- 跳一跳细化橘猫毛色和造型，新增蓄力台面回弹、音效和返回菜单。

- 跳一跳橘猫重做连续表面、尖耳、猫脸、四爪与毛色条纹，采用高清分向图集，修正起跳朝向并在腾空期间锁定朝向。

- 跳一跳重做书堆、器材箱、配重及各类特殊台的主体模型，按画布大小载入平台贴图。
- 「跳一跳」加入可前滚翻的默认棋子和橘猫皮肤，本机最高分达 100、200 分分别解锁机器人和橘猫。幽灵台的可站立时间调整为 3.5 秒。

- 「跳一跳」加入实验滑台、实训分度转台和实验仪器箱，平台图集升级为每格 224 像素。

- 「跳一跳」修正机器人下落到目标台面前被台体挡住双脚的问题。

- 「跳一跳」修正落地时角色与台面的绘制、蹦床支撑高度及脚底阴影，并提高角色动画清晰度。

- 「跳一跳」更新巡检机器人动作及书摞、砝码和弹簧座模型，砝码使用圆形落地判定。

- 「跳一跳」重绘蓄力聚拢粒子和普通跳台造型。
- 「跳一跳」强化蓄力粒子和光环，收紧贴边落地，新增三种普通跳台造型。
- 「跳一跳」新增蓄力进度光环与聚拢粒子，细化跳台台面、底座和下方庭院地面。
- 「跳一跳」略微缩短跳距，重绘机器人头盔、平台阴影与分层校园远景。
- 「跳一跳」加入固定物理步长、粒子精灵图、双脚落地判定和离台后的短暂松手机会，并减少岔路。
- 「跳一跳」使用线性蓄力距离，优化机器人分面护甲、起跳伸展、落地回弹和普通跳台表面。
- 「跳一跳」按蓄力独立计算跳距，随机抽取各跳台类型，延长幽灵台可踩与预警时间，并细化机器人与圆形跳台。
- 「跳一跳」随机生成开局与后续路线，落地显示本次得分，并细化机器人动作、头盔与跳台光影。
- 「跳一跳」加入昼夜变化与校园远景，补全冰面、移动、传送、旋转、幽灵和蹦床的造型及反馈。
- 「跳一跳」重做机器人与普通、弹簧、易碎跳台的造型，增加蓄力、落地与碎裂反馈。
- 「今日 → 小游戏」新增离线小游戏「跳一跳」，支持长按蓄力、中心落点连击和本机最高分。
- 修复账号页版本号的交互反馈。

- 新增使用统计的测试接入。使用公告说明处理范围，用户可选择是否参与。开发者可在本机查看活跃安装实例、启动趋势及版本分布。
- 统计云函数增加只读令牌：`health` 与 `summary` 接受 `STATS_READ_SHA256`，`cleanup` 仍只认管理员令牌。

## [2.7.0] - 2026-12-03

Per aspera ad astra.\
历经风雨，终见繁星。\
界面整体换成 Material 3：今日、课表、账号、更多、更新日志、外观、教务、成绩、评价、诊断、扫码全部重绘。\
新增课表海盐蓝绿、落日橘粉配色与悬浮玻璃底栏

### 开发记录

- 切换「今日」「课表」「账号」时，新页内容沿底栏顺序从左侧或右侧滑入并淡入。
- 从其他周定位到本周时播放横向切周动画。
- 账号页和扫码页参照「意见反馈」排版，放大返回按钮下方的标题。扫码操作各自整行居中。

- 慧生活和趣智校园账号页将大标题放在返回按钮下方。扫码页将大标题放在返回按钮下方，操作居中，趣智校园的使用码单独占一行。
- 外观默认使用悬浮玻璃底栏和海盐蓝绿配色，保留已有外观设置。

- 课表切周松手后平滑归位，周次和日期随页面过渡，保留纵向阅读位置。学业情况加大子级标题左侧的留白。

- 课表左右拖动时同时显示当前周与相邻周。四套课程配色改为纵向列表并展示色带，悬浮底栏改用半透明玻璃样式。

- 「课表外观」新增海盐蓝绿和落日橘粉配色，切换时保留课程原有颜色编号与自定义设置。「应用主题」新增贴底与悬浮底栏选项。

- 课表右上角使用三横线管理图标。加大账号页标题，调低慧生活和趣智校园账号与扫码页的内容位置，并突出成绩查询的学年和学期入口。

- 慧生活和趣智校园的账号刷新改为右上角图标。周课表按首帧可用高度排满所有节次，空间不足时仍可滚动；周次栏加入定位到本周的图标，移除空周提示。

- K6 清理主界面的闲置 View 辅助代码。Tab 首次打开或状态恢复时直接显示，课表独占左右切周手势。教务、评价、诊断和账号设备页复用 Material 3 卡片，窄屏与大字体下教务和诊断的工具栏允许换行。保留仍可调用的旧 View 回退。

- 统一 Beta 发布入口。`beta_release.py` 一条命令覆盖提交、构建、签名、闸门、推送、tag、Release 上传与清单同步，并支持 `prepare` / `publish` 两阶段（授权短语为版本名）。远端资产校验优先走渠道 API，清单比对在 CDN 滞后时自动重试，不再把缓存旧内容当成发布失败；已同步清单的版本重跑入口不再被自身记录阻断。
- 修复今日页右滑与账号页左滑进入课表。两处统一由主导航识别，横向拖动至少 48dp 后松手切换，纵向滚动继续交给当前页面。
- 成绩查询不再显示「网页成绩与平时分」入口，避免与结果页重复。
- 空教室查询把周次、星期、节次三项决定结果的条件放大为主操作区，教学楼、场地类型、校区降为次要文字入口；查询逻辑与取值不变。
- 学业情况的节点展开加入动画，时长与更新日志一致；折叠上层节点时其余条目平滑归位，系统关闭动画时仍直接跳到终态。
- 校园生活移到今天的课上方，今日页右滑进入本周课表，课表管理放在右上角。
- 账号、扫码、使用码、设备状态和支付交接使用统一的 Compose 页面。保留原有输入校验、权限和授权回调、用水确认及状态核实。为 K5 预览 `2.6.1-beta.6` 分配 1911；后续预览 `2.6.1-beta.7` 使用 1915，正式 `2.6.1` 顺延到 1916。
- 日常 Beta 一次授权后完成构建、签名与发布，真机验收在下载后进行。GitHub 和 Gitee 独立核验、同步和续传，两个渠道使用同一签名 APK。
- 为 K2–K4 手机覆盖安装验收分配 `2.6.1-beta.5`（1907）；该轮预留的 1908 已被后续预览占用，正式版号以 [版本配置](release-versions.json) 为准。
- 教务查询结果、学业情况、学生评价和诊断迁移到 Material 3。成绩结果保留学校提供的平时分等列，学分树继续按需加载课程。评价保留暂存、只读回看和提交确认，提交状态不明时从列表回读后再打开。诊断支持按等级和模块查阅、展开及导出。
- 主界面的今日、课表、账号和三项底部导航迁移到 Material 3。今日突出课况与常用入口，课表支持滑动切周、窄屏与大字体日程布局，保留原有课表编辑、导入导出、备份和桌面组件。
- 「更多」「外观与主题」「数据与隐私」及「使用公告」采用 Material 3，统一分组、间距与排版。主题选择立即生效并沿用现有存储，预览更新和清除数据继续经原有确认流程。
- 「更多 → 更新日志」使用 Compose 与 Material 3 绘制，沿用离线数据、应用主题和返回行为，并保存旋转前的展开与滚动状态。旧 View 保留作本地回退。
- Gradle 接管正式和 Beta 的 APK 编译，两条构建链共用版本配置。普通 GitHub CI 构建并校验四种无签名 APK；Beta 自动化等待无上传演练和首次启用批准。旧 Python 构建保留作回退。
- 修正依赖锁状态：移除 Gradle 无法解析的 `kotlin-stdlib-common:2.3.10` 锁条目。此前干净检出会以「Dependency lock state out of date」失败；修正后四种形态与未签名发行入口重新通过，APK 体积与修正前一致。
- 修复普通 CI 在 Ubuntu 上的失败：Android SDK 改由 `scripts/bootstrap_android.py` 按主机平台下载，`ANDROID_HOME` 与 runner 预置的 `ANDROID_SDK_ROOT` 统一指向同一 SDK，并补齐 `kotlinx-coroutines` 1.8.0 的依赖校验和条目。推送后四个未签名 APK 与全部守卫在远端通过，CodeQL 的 Kotlin 抽取正常。
- 整理公开渠道：GitHub Releases 只保留 `v2.6.0`、`v2.6.1-beta.4` 与 `preview` 指针三个条目，删除 2.6.0 之前的八条正式版和 beta.2/beta.3 两条预览版 Release（tag 与源码保留，`preview` 里的旧 beta.1 APK 也已删除）。Release 标题统一改成与 tag 同名的版本号，功能说明只写在正文。
- 精简 Agent 开发流程。按任务查阅资料，集中检查改动，普通开发只运行相关测试，构建、安全敏感和发布改动继续执行完整验证。
- 线上发布复核按各渠道对应入口分别校验清单和 APK，修复 GitHub 线上清单误与国内站清单比较的问题。
- 准备 Gradle 构建的 Beta.3 手机验收版本，保留发行签名、正常用水和原发布检查。
- 修正发布闸门的清单选择。默认渠道明确延期时，仍对参与发布的渠道执行 APK、签名及摘要校验。
- 增加 Gradle G1 并行构建，复用 Java 与原生 View，生成正式形态、Beta 形态、只读和内部四类未签名对照包。Python 构建继续负责发布。
- Gradle 接入现有 JVM 断言、源码守卫和 APK 扫描，并校验本地依赖摘要。诊断文件测试适配平台类路径和外部 Android SDK。

## [2.6.1-beta.2] - 2026-12-01（预览版）

安全审计整改的第一版可分发产物。tag `v2.6.1-beta.2`，`versionCode 238`，
`sha256 c51ee3aa6ced7e594cda75138126f26a3c47e195b1b2264a81b7fb2d630ed7c1`，6,203,327 B。
已发布到 GitHub Releases 与国内下载站；Gitee 本轮按发布者要求不处理（清单记为延后，不是已发布）。
正式版仍是 2.6.0，待真机验收通过后再决定。

### 删除

- **实验性协议探测**：`LifeProtocolProbe`、诊断菜单入口 `LifeProbeEntry`、`client/fieldtest/experimental` 源集与
  `--experimental-probe` 构建开关全部删除。用水页「诊断…」菜单只剩「复制诊断信息」「读取设备状态（只读）」。
  正常扫码、设备详情、开启/结束用水与订单查询走 `LifeDeviceHttp`，未改动。
- **匿名使用统计**：客户端 `AnalyticsPreferences` / `AnalyticsReporter`、core 的 `AnalyticsDay` / `AnalyticsRequest` /
  `AnalyticsReply`、构建参数 `--analytics-endpoint` 与 `BuildFlags.ANALYTICS_ENDPOINT`、`server/analytics-worker/`、
  `scripts/test_analytics.py`、`docs/analytics.md` 与诊断目录里的 `ANALYTICS` 模块全部移除。
  老版本遗留的 `analytics-v1` 偏好（同意开关、随机标识、待删除标记）在 `App.onCreate` 清空，
  「清除全部本机数据」仍覆盖它；本地诊断日志保持不变。

### 变更

- **最低版本 Android 9（API 28）**：`AndroidManifest.xml` 的 `minSdkVersion` 24 → 28，D8 `--min-api` 与构建报告
  `min_sdk` 同步。删除只服务 API 24–27 的分支：`getLongVersionCode()` 的旧接口回退、`WebView.getCurrentWebViewPackage`
  的 `<26` 分支、`setImportantForAutofill` 与 `setTooltipText` 的 `>=26` 判断、`areAnimatorsEnabled` 的倍率回退。
  应用内更新的签名校验（包名 / versionCode / 证书指纹比对）原样保留。
- 守卫改为「删除后仍成立」：`scripts/test_probe_boundary.py` 检查探测类、入口、源集、开关都不存在，
  同时保留 `build_preview.py` 对 dex 的 `LifeProtocolProbe` / `dev/mode/start` 必须为 0 的断言。
- **Bouncy Castle 1.72 → 1.87**：`bcprov` / `bcpkix` / `bcutil` 换成 jdk15to18 1.87，SHA-256 重新固定。
  1.72 受 CVE-2023-33202（1.73 修复）与 CVE-2025-8916（1.79 修复）影响；升级后两者都关闭。
  可达性核查：教务 PDF 导入在 2.1.1 已删除，`client/` 没有任何 `com.tom_roush` / `org.bouncycastle`
  引用，两个 CVE 涉及的类没有调用点；升级后静态核对 PDFBox 引用的 34 个 BC 类型在 1.87 中全部存在。
  代价是 APK 增加约 720 KB（依赖目前是死代码，移除列入后续计划）。

### 记录（部分实施）

- 打包安全：单一依赖清单驱动编译与打包输入、逐个 SHA-256、目录多余 JAR 直接失败、签名口令走
  `apksigner --ks-pass env:`、异常日志只记阶段与退出码。**方案，未实施。** 见 `docs/build-and-release.md`。
- 发布流程：**每版本唯一 tag 已落地**（本次 `v2.6.1-beta.2`，`preview` 退为固定清单入口）；发布说明记录
  源码提交 / versionCode / SHA-256；上传后从公开链接重新下载核对**已实现**（`check_release.py --remote`）。
  `main` 的必过检查仍未配置。见 `docs/build-and-release.md`。
- **发布闸门加固**：`check_release.py` 新增构建形态断言（`mode=campus_release`、`field_water_build=true`、
  `experimental_probe_build=false`、`diagnostics_detail=false`、渠道标记一致），任一不符即阻断；新增
  `--defer <清单> --defer-reason <原因>`：本轮确实发不了的渠道记 `DEFERRED`，既不算 PASS 也不算
  UNVERIFIED，且不写原因直接参数报错。两个闸门元测试改为版本无关并覆盖上述用例（11 + 6 项）。

### 核查

- **在线安装包**：GitHub / Gitee / 下载站逐个下载核对，2.6.0（`8658a047…`）仍带探测，2.6.1-beta.1（`f83e4d74…`）
  无探测但仍带统计代码（构建期地址为空，不发请求），Gitee 的 2.6.0-beta.18（`e6e674bb…`）两者都有。
  四个包的敏感信息扫描均通过。见 [`docs/security.md`](docs/security.md) R6。
- **Git 历史与 tag**：3141 个历史文本 blob 只命中同一组已删除的充值签名盐 / 共享密钥，无私钥、无平台令牌；
  `v2.5.0`–`v2.6.0` 与 `preview` 的源码树含探测实现（按 MPL 保留）。按决定不重写历史。
- **残留**：仓库内已无统计 / 探测引用；本地过期的生成目录（`client/build/licencecheck`、`client/build/probe*`）已清除；
  文档死链 0 条。

### 验证

- `test_core` 1509、`test_build_config` 7、`test_probe_boundary` 20、`test_diag_privacy` 692、`test_diag_files` 6650、
  `test_webview_policy` 5、`test_ui_contract` 385、`test_secrets_rules` 16、`test_release_check` 11、
  `test_publish_gate` 6、`test_secrets`（源码 + beta.2 产物）全过。
- 构建验证：`build_preview.py --field-water --beta --version-name 2.6.1-beta.2 --version-code 238` 编译、签名、
  验签通过，预检全过（`gate.status=passed`）；签名证书与 2.6.0 相同（`13b96892…4209`），可覆盖安装；
  产物 `minSdkVersion=28`、`versionCode=238`，dex 中
  `LifeProtocolProbe` 0、`dev/mode/start` 0、`AnalyticsReporter` 0、`AnalyticsPreferences` 0，BC 版本串为 1.87。
- 产物形态：`mode=campus_release`、`field_water_build=true`、`experimental_probe_build=false`、
  `diagnostics_detail=false`；APK 清单无 `instrumentation` / `debuggable` / `testOnly`，包名 `io.qzxy.lite.preview`。
- 发布闸门：`publish.py --channel beta --version 2.6.1-beta.2 --defer beta-gitee.json --defer-reason …` 通过
  （构建闸门、APK 敏感信息复扫、一致性、构建形态全部 PASS，Gitee 记 `DEFERRED`）。
- **未做 / 未验证**：真机安装与覆盖升级、真实扫码与出水/结束、Android 9 最低机型；线上统计资源未删除（缺凭据）；
  Gitee 按发布者要求本轮不动。真机清单见 [`docs/real-device-acceptance.md`](docs/real-device-acceptance.md)。

---

## [未发布] 安全整改 P0（仓库与发布链，不改变任何应用行为）

本段记录的是开发流程与自动化改造，**不影响已发布 APK、应用功能、协议或 UI**，不构成新版本。

### 新增

- `scripts/test_secrets.py`：保留已知禁用字面量摘要阻断，新增常见平台令牌与通用敏感字段形态检测；慧生活 R1 授权串仍只告警。新增 `--untracked`（未入库新文件）、`--dir`（dex/jar 中间产物）、`--all-files` 与 `--json`（供脚本读取）。测试占位值与元测试夹具用逐条说明的精确豁免。
- `scripts/test_secrets_rules.py`：注入假凭据与协议常量，验证守卫不漏报也不误报（16 项）。
- `.github/workflows/security.yml` + `.github/codeql-config.yml`：Gitleaks 增量阻断 + 全历史基线（SARIF 产物，历史盐不标为已修复）、CodeQL `build-mode: none` 分析 Java（security-extended；排除反编译源码）。push/PR/每周触发，Action 固定 commit SHA。
- `scripts/check_release.py`：APK 包名 / versionCode / 签名证书 / 字节数 / SHA-256 与六份清单一致性、渠道版本隔离、旧包重发检测；三态 PASS/FAIL/UNVERIFIED，支持本地与线上。
- `scripts/publish_gate.py`：上传前阻断；`.build.json` 的 `gate.status` 与 `skip_tests` 决定能否发布，复扫 APK 敏感信息并调用一致性校验。
- `scripts/publish.py`：唯一发布入口，闸门未过不输出任何上传指令；闸门通过只打印计划（dry-run），不执行上传。
- `scripts/test_release_check.py`、`scripts/test_publish_gate.py`：一致性与闸门的正常/异常注入测试。

### 变更

- `scripts/build_preview.py`：正常构建把全部适用测试（含 UI 契约与守卫元测试）记入 `.build.json.gate`；`--skip-tests` 产物标记 `gate.status=skipped`，仍可构建调试但被发布闸门阻断；产物扫描失败时连同旧 `.build.json` 一起删除。
- `.github/workflows/docs-ci.yml`：4 个 Action 固定 commit SHA，新增守卫元测试步骤。

### 验证

- 12 个测试入口全部通过（原有 1554 core 断言 / 6650 诊断 / 717 隐私 / 388 UI 锚点等保持不变；新增 16 + 8 + 5 项）。
- 失败注入：新增未跟踪文件与 dex 中间产物的假令牌被拦截；清单 SHA-256 改动、旧 APK 冒充新版、`--skip-tests` 产物、缺 gate 状态均触发阻断。
- 实际构建：正常构建 `gate.status=passed`；`--skip-tests` 构建 `gate.status=skipped` 且发布闸门返回非零。测试产物已删除，未提交、未推送、未发布。

### 限制（未解决）

- GitHub Actions 无 Android SDK 与签名密钥，CI 只补充复核，不能替代上传前闸门。
- 闸门只在发布者走 `scripts/publish.py` 时强制；直接调上传接口不受约束。
- Gitleaks 全历史命中是已知 R2 风险，继续跟踪，不因建基线而标记修复。

---

## [已发布预览] 2.6.1-beta.1 — 实验性协议探测移出发布包（versionCode 237）

**产物**：`delivery/科信小助手-2.6.1-beta.1.apk`，5,482,431 B，
`sha256 f83e4d747ca2df19250ceea6e9b0f61f2b3b77969f03aae9d5be9f500507289e`；v2 + v3 签名，证书与 2.6.0 一致，可覆盖安装。

### 修复

- **正式包不再包含实验性协议探测**：`2.3.6` 起，用水页设备详情 →「诊断…」里的「协议探测（会尝试开启一次）」一直在正式包里，会真的向设备发一次带控制效果的开启请求（`cnt=1`），可能产生实际用水与扣费。
  - 设备请求的传输拆成 `LifeDeviceHttp`（不跟随重定向、15s 超时、应答上限 1 MiB），正常开启 / 结束用水只依赖它。
  - 探测类与探测菜单移入 `client/fieldtest/experimental`，默认不参与编译；只有 `--experimental-probe` 的本地隔离构建才编入。
  - 正式与预览包的菜单只剩「复制诊断信息」「读取设备状态（只读）」两项。

### 构建与守卫

- `build_preview.py` 对产物做**双向断言**：发布包必须不含 `LifeProtocolProbe` 与 `dev/mode/start`，`--experimental-probe` 时必须含——开关传了没编进去、忘传却漏进去，都会直接失败。
- 新增 `scripts/test_probe_boundary.py`（22 项）：探测类只许在隔离目录、正常用水不引用它、正式菜单无探测文案、构建脚本保留双向断言。已并入 CI 与出包预检。
- 未改 tag、Release 与历史：`v2.6.0` 的源码归档仍完整可取，MPL-2.0 义务不受影响。

### 验证

- `test_core` 1554、`test_ui_contract` 388、`test_build_config` 7、`test_probe_boundary` 22、`test_diag_privacy` 717、`test_diag_files` 6650、`test_webview_policy` 5、`test_analytics` 77（+18）、`test_secrets`（源码 + 产物扫描）全过。
- 产物核对：`classes.dex` 中 `LifeProtocolProbe` 0 处、`dev/mode/start` 0 处；`LifeDeviceHttp`、`WaterActivity`、`LifeWaterActivity` 与开启 / 结束两条控制路径均在。
- 实验源集另行做过 `javac` 编译校验（不打包、不发布），确认隔离实现仍可编译。
- **未做**：真机扫码与真实出水/结束由发布者自测；不向真实设备发送任何探测请求。

### 发布状态（2026-11-21 21:2x）

| 渠道 | 状态 |
| :-- | :-- |
| GitHub `preview` | 已上线：`campuskit-2.6.1-beta.1.apk` + `beta.json`，清单与 APK 均 200，字节数与哈希一致 |
| 国内（WorkBuddy 下载站） | 已上线：`beta.json` 200（809 B），APK 200 / 5,482,431 B |
| Gitee `preview` | **本次未上传**（本机无令牌）；线上清单仍为 beta.18，仓库内 `beta-gitee.json` 已按 237 写好，拿到令牌后可直接传 |

---

## [2.6.0] — 2026-11-21 · 学生评价进原生、更新渠道可选、协议改 MPL-2.0

**产物**：`delivery/科信小助手-2.6.0.apk`，5,486,527 B，`sha256 8658a047ab3a5c31a38b7c73d4ed1a5e5a5c357d401ba84c3fa0314478f589b7`；
v2 + v3 签名，证书 `13b96892…d4209`（与 2.5.9 一致，可覆盖安装）。发布说明见
[`delivery/release-2.6.0.md`](delivery/release-2.6.0.md)。

构建：`python scripts/build_preview.py --field-water --version-code 236`，manifest 真源 `2.6.0` / `236`，
`channel=release`，用水控制编入（`WaterActivity`、`LifeWaterActivity` 在列）。

### 新增

- **学生评价（教务）**：教务里新增入口，原生列表显示**未评 / 已评 / 暂存**三种状态，可按状态筛选，
  翻页取全本学期教学班；原生答题页支持**单选、多选、十级制、主观题**，可**暂存**、**提交**，
  已评可**回看答案**。此前三版（`2.5.10`–`2.6.0-beta.2`）走「把学校页面搬进 WebView」，定位与提交
  都依赖页面时机；`2.6.0-beta.3` 起改为原生列表 + 原生答题页，学校只作为接口。
- **更新渠道（更多）**：可选 **国内（WorkBuddy，默认）/ GitHub / Gitee**，三渠道各读两份清单；
  新增 **「接收预览版更新」开关，默认关闭**，关着时只看正式清单。

### 改进

- **版本号规则**：统一为 `X.Y.Z`（正式）与 `X.Y.Z-beta.N`（预览），`build_preview.py` 的
  `check_version_name()` 在构建期强制校验，四段号直接失败。四段号（`2.5.6.11` / `2.5.8.1`）曾两次
  让更新清单解析失败、用户收不到更新，这类包现在发不出来。`versionCode` 仍为唯一比较依据。
- **开源协议 MIT → MPL-2.0**：自有源码加 SPDX 标识，历史 MIT 存档留在 `docs/legacy/LICENSE-MIT.txt`；
  App 内「更多 → 开源许可」显示**本机版本号**与**对应源码地址**（MPL-2.0 §3.2 的分发义务）。
- **仓库与产物**：删掉早已无调用方的趣智签名常量，新增 `test_secrets.py` 作为发布闸门（打包前扫源码、
  打包后扫 dex / assets / 资源表 / native）；功能边界未变——慧生活登录与用水、教务、课表、成绩、
  应用内更新均保持原行为。

### 内部

- `test_ui_contract` 的版本守卫改成「低于线上失败、等于线上要求同名」：发版后这棵树正好停在
  `manifest == update.json`，原规则（必须严格大于）在每次发版完成后都会误报。预览清单同理：
  只有预览版名高于正式版时，才要求它的 `versionCode` 也高于正式版。
- 匿名活跃统计仍为可选且**未启用**（`ANALYTICS_ENDPOINT` 为空串，开关置灰、不发出任何请求）。

### 发布状态

| 渠道 | 状态（2026-11-21 15:05，三渠道均核对到 200） |
| :-- | :-- |
| GitHub `v2.6.0`（Latest） | 已上线：`kexin-xiaozhushou-2.6.0.apk` + `update.json`；清单经下载回读核对 |
| 国内（WorkBuddy 下载站） | 已上线：`update.json` 与 `campuskit-2.6.0.apk?sharecode=…` 均 200，5,486,527 B，哈希与产物一致 |
| Gitee `release` tag | 已上线：新 APK + `update.json` 先传、旧同名附件后删（`204`）；直链 200、5,486,527 B、哈希一致 |

**国内站三次上传失败的根因**：`delivery/update/` 里堆了 146 MB 历史 APK（30 个），上传包过大后两次报
`ECONNRESET` / `UND_ERR_HEADERS_TIMEOUT`。把历史包移到 `delivery/_apk-archive/`（本地保留，不进站点），
只剩 `2.6.0` 与 `2.5.9` 两只、站点降到 11 MB，第三次上传成功。**以后发版后顺手归档旧包**。

---

## [已发布预览 · 2026-11-21] — 2.6.0-beta.18：安全整改后的重新出包（versionCode 235）

`2.6.0-beta.17`（234）是在删除签名盐**之前**打包的，dex 里仍带该值，且已经发到 GitHub / Gitee 的
`preview`。同号重发不会推送给已安装用户（versionCode 不增长），因此递增到 235 重新出包。

- 从删除该常量之后的 HEAD 构建，`--beta --field-water`（用水控制 `WaterActivity` / `LifeWaterActivity` 在包内）。
- 产物 `delivery/科信小助手-2.6.0-beta.18.apk`，5,486,527 B，`sha256 e6e674bb…707bf3e`；
  v2 + v3 签名，证书指纹与历史各版一致（`CN=QZXY Local Preview`，`13b96892…d4209`），可覆盖安装。
- **产物扫描通过**：`test_secrets.py --apk` 无命中；与 beta.17 的 dex 比对，类集合 879 → 877，
  **只少了与该常量相关的两个类，无新增类**；两侧内嵌 URL 各 53 条、完全一致。
- 测试：`test_core` 1554、`test_ui_contract` 388、`test_build_config` 7、`test_diag_privacy` 717、
  `test_diag_files` 6650、`test_webview_policy` 5、`test_analytics` 77（+18）、`test_secrets` 通过。
- **发布状态（2026-11-21 14:10）**：GitHub 与 Gitee 的 `preview` 均已上线 235。
  - GitHub：APK `campuskit-2.6.0-beta.18.apk` + 同名 `beta.json`（678 B），直链 206 正常。
  - Gitee：同一 APK + `beta.json`，完整下载 5,486,527 B / 5.5 s，SHA-256 与清单一致；旧 `beta.json`
    附件先新后删，未出现清单 404（同名附件下直链会固定解析到最早的一份，因此必须删旧件）。
  - 国内渠道（WorkBuddy 站点）**未发布**：`SITES_ACCOUNT_MISMATCH`，该目录绑定的应用属另一账号，
    线上仍是 beta.5 / 222。仓库内三份清单已改为 235，等账号切回后可直接重发布。
  - 正式版清单（两渠道 `update.json`）未动，仍为 2.5.9 / 210。
- 真机安装、慧生活登录与实际扫码在本机**未做**（用户明确说自行测试）；只做到签名、对齐、清单解析与包内类比对。

## [仓库维护] 2026-11-21 — 公开面分层与提交防护

不是版本，只记录仓库维护决定。

- 公开文档按用途分层：`README.md` 介绍产品，`docs/` 说明架构与维护约束，`docs/security.md` 记录真实风险与整改状态，本文件只记变更与修复结果。
- 公开仓库不再保留内部研究记录与调试脚本；构建、断言与发布脚本全部保留。已发布版本对应的源码、许可证与第三方署名不受影响。
- `test_secrets.py` 增加提交前检查：真实凭据、个人数据、本机路径、实验产物与调试材料，并配允许清单避免误判正常源码、技术文档与测试用例。
- 安全整改状态以 `docs/security.md` 的 R1–R4 为准，本文件不再重复。
- 无功能变更、无业务代码改动。

---

## [已发布预览] 2.6.0-beta.13 – beta.15 — 学生评价收尾（versionCode 230–232）

三轮预览各修一个问题，最终行为进入 2.6.0。

- **beta.13（230）**：答题页加飘字反馈——未答完不发请求；暂存成功飘「已暂存」、提交成功飘「已完成提交」，并自动返回列表。同时修掉回填时把行标识截断导致学校判「参数异常」的问题。
- **beta.14（231）**：提交后改用列表页带来的行标识回读状态（此前用的是表单里另一个标识，永远匹配不到，于是成功后既不飘字也不返回）；已评题目改为只读展示当时填写的答案，不产生任何请求字段——学校对已提交的行本就不再接受修改。
- **beta.15（232）**：提交是否成功以学校回话为准，回读列表只作旁证，仅当读到「仍是暂存」时才判定未完成；「更多」页隐藏匿名统计入口（能力与「数据与隐私」里的删除入口保留）；更新渠道首项显示名改为「国内」，存储键不变，老用户的选择不受影响。
- 三轮验证：`test_core` 1587–1594、`test_ui_contract` 371–377、`test_diag_privacy` 716–717、`test_diag_files` 6650、`test_webview_policy` 5、`test_build_config` 7 全绿；产物已发 GitHub 与 Gitee `preview`，国内站因发布账号不匹配停在 beta.5。

## [已发布预览] 2.6.0-beta.10 — 评教接口按真实请求样本重做（versionCode 227）

- 读表单与提交只发学校页面自身下发的那一种请求形态，不再按猜测的接口形状发参数；识别不了的题型显式记为不支持并阻止提交，页面说明原因。
- 提交后回读列表确认状态；回话成功但学校只记了暂存时如实说明；超时或断网不重发，先查状态。提交只在用户手动选完并二次确认后才发，不代填、不批量。
- `test_core` / `test_ui_contract` / `test_diag_privacy` 全绿；已发 GitHub 与 Gitee `preview`。

## [已发布预览] 2.6.0-beta.7 – beta.9 — 评价页结构与 Gitee 渠道（versionCode 224–226）

- **beta.7（224）**：评价页先呈现学校返回的结构，再决定是否拒绝；更新渠道增加 Gitee。
- **beta.8（225）**：修正列表与答题入口的层级，避免只看到空白容器。
- **beta.9（226）**：Gitee 渠道接通，清单与直链核对通过。
- 这三轮的接口写法已由 beta.10 起重做取代，以 2.6.0 的实现为准。

---

## [2.5.9] - 2026-11-20（versionCode 210，已发布）

> 修复趣智校园扫码无法跳转使用的bug，如果给您带来的不好的体验，非常抱歉。
> 同时修复四段版本号导致检查不到更新的问题。
> 发布公告见 [`delivery/release-2.5.9.md`](delivery/release-2.5.9.md)。

### 修复

- **趣智校园扫码后不跳转支付宝**：2.5.7 发版（commit `2575dd8`）未传 `--field-water`，产出只读构建，
  `BuildFlags.WATER_CONTROL=false`，`ScanActivity.showCode()` 的支付宝跳转分支在编译期被移除；2.5.8 延续。
  本版重建为用水版，扫码后恢复跳转，与 2.5.6 及之前一致。使用码为同期独立功能，与本问题无关。
- dex 水控类命中由 1 / 1 / 0 恢复为 `WaterControl` 4、`WaterActivity` 100、`LifeWaterProtocol` 3。
- manifest 版本真源同步为 210 / 2.5.9；`FIELD_VERSION_NAME` 与发布逻辑未改，构建时显式传版本号。
- **检查不到更新**：`UpdateManifest.VERSION` 正则原只允许 2–3 段，四段版名（2.5.8.1 / 2.5.6.11）被判无效而静默跳过。
  正则放宽到 `{1,3}` 段并补 4 条断言；本版清单用三段版名 2.5.9，旧客户端也能解析并提示升级。

### 测试

- `test_core` 1333 / `test_build_config` 7 / `test_diag_privacy` 634 / `test_diag_files` 6650 /
  `test_webview_policy` 5 / `test_ui_contract` 240 全绿；APK v2 / v3 验签 true。
- 真机扫码跳转由发布者确认可用；真实出水/关水/账单未对生产服务测试。

## [2.5.8] - 2026-11-19（versionCode 208，已发布）

> 自 2.5.7（197）之后第一次正式发版，把 2.5.8.1–2.5.8.9 这一串开发迭代合并成一个版本号。
> 发布公告见 [`delivery/release-2.5.8.md`](delivery/release-2.5.8.md)，
> 线上清单 `delivery/update/update.json` 与本版同步更新，App 内更新日志已登记 2.5.8。

### 本版包含（2.5.7 之后累计，按用户能感知的顺序）

- **界面**：常驻主界面 + 会移动的底栏胶囊；Tab 切换的淡入淡出与位移；切页后回到原来的滚动位置；
  跨周跳转改为整屏滑页（落地帧就是目标周）；课表圆角默认 20dp。
- **学业情况**：每个课组可展开看课程明细（含成绩、学分、修读状态），汇总补上未通过与计划外通过；
  修复「右侧有学分、点开却说没有课程记录」（计划外课组走错端点）与父行误展开。
- **更新日志**：更多 → 更新日志，按版本卡片展示新增 / 优化 / 修复，离线可读。
- **使用公告 / 数据与隐私**：两份文本按实际行为重写（教务密码加密存储、不提供充值、四个网络端点），
  移除从未使用的 `ACCESS_WIFI_STATE`，权限由 5 项降到 4 项。
- **诊断日志**：正式版也带诊断页（默认关）；结构化事件、失败原因分类、崩溃记录、导出与故障报告。
  详见下一节。
- **安全**：2.5.8.1 的整改（见下方对应段落）。

### 运行日志与故障诊断重构

> 目标不是「把日志显示出来」，而是让「课表加载失败」能被定位到登录、网络、解析还是渲染。
> 旧的 `Diag` 是自由拼接的一句话，只能说「登录没成功」；新的是固定格式的结构化事件，能说
> 「登录成功 → 请求超时 2011ms → 加载失败：NETWORK_TIMEOUT」。

### 新增
- **结构化事件**：`core/DiagEvent` 固定行格式（`日期 时间.毫秒 等级 [模块] 事件代码 trace=… thread=… 字段=值`），
  `core/DiagCatalog` 提供事件与原因的中文文案；`Diag.event(level, module, code, key, value…)` 取代自由字符串。
- **字段白名单**（`core/DiagRedact`）：只有白名单键能进文件，未知键在写入时丢弃；没有 `message` / `text` / `body`
  一类自由文本字段。异常只留类型与安全堆栈（`类名.方法名(文件:行号)`，≤12 帧，不含异常消息）。
- **四级日志**：`INFO` / `WARN` / `ERROR` / `CRASH`；`DEBUG` / `VERBOSE` 不进文件。
- **失败原因分类**：`NETWORK_TIMEOUT`、`DNS`、`TLS`、`HTTP_STATUS`、`PARSE`、`SESSION_EXPIRED`、`AUTH_REJECTED`、
  `CAPTCHA`、`VERIFY` 等稳定代码，按异常因果链判断（`SocketTimeoutException` 被 `IOException` 包住也算超时）。
- **模块接入（只读，不改控制流）**：教务登录（读页 / 取公钥 / 提交 / 拿会话四阶段）、课表（候选端点、尝试次数、
  解析、写入、本机存储损坏）、网络（路由、HTTP 状态、耗时、超时）、慧生活（唤起 / 回调 / 服务端码）、支付宝
  （`status` 9000/6001）、趣智（接口拒绝 / 解析）、更新（检查 / 下载 / 大小 / 摘要 / 包身份校验）。
- **存储**：`DiagFiles` 轮转——当前 `diag.log` + `diag.1..3.log`，单文件 256 KB、总量约 1 MB、历史保留 7 天；
  写入走 512 行有界队列 + 单写线程，队列满时记 `DIAG log.lost`；清空同时清队列与全部文件。
- **崩溃捕获**：`App.onCreate` 即安装 `UncaughtExceptionHandler`；崩溃记录同步、有界落盘后把异常原样交回系统
  处理器；重启后日志页仍能读到 `CRASH` 与堆栈。
- **诊断页重做**（`DiagActivity`）：开关、记录状态与大小、等级/模块筛选、可展开的记录（字段 + 堆栈）、
  单条复制、按筛选复制、UTF-8 导出（系统文件选择器，不申请存储权限）、清空二次确认、每次 40 条分页。
- **故障报告**（`DiagReportActivity`）：版本、Android 版本、机型、所选模块、用户描述、最近 ≤200 条脱敏记录、
  最近一次异常；只在本机生成，用户主动导出。
- **正式版可用**：`BuildFlags.DIAG_BASIC` 恒为 `true`，诊断页对所有构建开放，运行期默认关；`--diagnostics`
  只额外编入细节事件（手势逐帧、页面打开、渲染结果）。SDK 原文日志回调**彻底移除**。

### 修复
- **超限遗留文件不再被整体归档**：上次退出时若 `diag.log` 已超过 256 KB（一次超长写入，或旧版本留下的文件），
  轮转只是把它改名为 `diag.1.log`，归档文件本身就超限，四文件「约 1 MB」的上限随之失效。现在启动时与单次写入
  超过上限时都只保留末尾 256 KB 再落盘，单文件上限在任何时刻都成立。
- 新增 `scripts/test_diag_files.py`：用 JDK 直接驱动 `DiagFiles`（不需要真机）验证轮转、1 MB 封顶、行号连续、
  超限裁剪、单次超长写入截尾、清空连历史一起删、7 天清理；上面这条问题就是它先跑出来的。

### 安全
- 旧 `maskCode` / `maskChain` / `maskSdk` 与 `Log.setupLogCallback` 接入全部删除：不再依靠正则擦除已记录的内容，
  而是让敏感值没有入口。`Diag.activity` 调用点若写错键名，值会被静默丢弃，不会落盘。
- 新增 `scripts/test_diag_privacy.py`：检查每个调用点的字段键、模块/代码/原因文案、已移除入口是否复活、
  导出必须 `ACTION_CREATE_DOCUMENT` + UTF-8、清单不得新增存储权限。

### 验证
- `test_core` **1329**（新增 51 项：格式往返、白名单、脱敏语料、堆栈、原因分类、文案）、`test_build_config` **7**、
  `test_diag_privacy` **634**、`test_diag_files`（5 组场景实跑）、`test_webview_policy` **5**、
  `test_ui_contract` **240**（新增 27 个诊断页锚点），全绿。
- 产物：`delivery/科信小助手-2.5.8.apk`，5 420 922 B，SHA-256 `ac40b21dfad29e1c2f6e985bec8762ec5244ba31564b497e87f7001f4410d806`；
  `aapt2 dump badging` 实测 `versionCode=208` / `versionName=2.5.8`，权限 4 项；`apksigner` v2 / v3 均为 true；
  只读包 dex 中 7 条水控路由与 2 个水控类名命中数全为 0。
- 编译期证据：正式构建的 `Page.class` 里 `back.gesture` 出现 **0** 次，`TimetableActivity.class` 里 `render.done`
  出现 **0** 次；用 `DIAGNOSTICS=true` 单独编译同一份源码则为 **2** 次——细节事件确实只在内部包里。
  正式构建的 `Diag.class` 不含 `com.alipay.sdk.interior.Log` 引用（SDK 自身的类仍随 AAR 存在，非本应用调用）。
- **未做**：真机验收 G6–G17（开关、复现、导出、轮转、崩溃重启、长日志滚动、深色/大字号），全部标注为未执行。

---


## [2.5.8.1] - 2026-11-19（开发迭代，已并入 2.5.8；versionCode 199）

> 当时未单独发版：`update.json` 仍为 `2.5.7`，下载站与 GitHub Release 未更新；真机验收清单未勾选完成，**不得发布**。功能与整改随 2.5.8 一并发布。

### 新增
- **使用码**：8 位码，可不扫码直接开启设备；扫码页自动识别设备与订单状态，「使用码」按钮与「重新扫描」并列。
- **UI 行为静态守卫**：`test_ui_contract.py` 的锚点从 26 增至 33，防止重构时悄悄改变页面结构。
- **真机验收清单**：`docs/real-device-acceptance.md`，覆盖导航 / 手势、局部刷新、支付与用水、安装包与发布配置等分组，全部标注待验收。

### 变更（安全整改 S1–S6）
- **S1** 应用内更新：清单必须包含完整大小与 SHA-256 且走 HTTPS 才接受；校验 APK 身份；重定向限制在 HTTPS、有界且无环，跨主机时丢弃 query。
- **S2** 诊断默认关闭，需显式开启，导出前脱敏。
- **S3** 学校 WebView 导航收紧，仅允许已批准的 HTTPS 主机与端口。
- **S4** 敏感页面不进入返回动画快照。
- **S5** 支付与用水业务安全审计（详见 `docs/security-audit-payment-water.md`）。
- **S6** 教务登录 WebView 统一走 `TrustedUrlPolicy` 准入。

### 变更（架构重构 A1–A4，行为等价）
- **A1** 主导航状态机下沉到 `core`；`TimetableActivity` 逐步拆出 `CampusScreen` / `HomeScreen` / `ScheduleScreen` 三个静态嵌套类（阶段 1–3）。
- **A2** 引入带类型 `Course` 模型，JSON 字段无损映射。
- **A3** 真局部刷新：新增 `RefreshDecision`（NONE / TODAY_DYNAMIC / FULL）与 `TodayDynamic`；同日时钟 tick 就地更新今日摘要与每行状态，不再整页重建；跨天 / 切 tab 才重建，数据不一致自动回退 FULL，保留滚动位置与周次切换。
- **A4** 会话检查去抖、缓存、网络错误与登出分离。

### 修复
- 时钟触发的冗余全量重绘：仅必要时重建页面（A3）。
- 会话并发检查重复触发与错误串扰（A4）。

### 废弃 / 移除
- 无。

### 验证（本环境实际执行）
- 核心断言 1196 → 1209 →（本轮工作区）1228 项全过。
- `test_core` / `test_build_config`(5) / `test_webview_policy`(5) / `test_ui_contract`(33) 全绿。
- 三配置构建开关实测：普通 `WATER=false DIAG=false`、用水 `WATER=true DIAG=false`、诊断 `WATER=false DIAG=true`；均通过断言与 v2/v3 签名。只读版 DEX 控制路由 occurrence 全为 0。
- **真机验收未完成**，详见 `docs/real-device-acceptance.md`。

---

## [2.5.7] - 2026-11-18（线上正式版，versionCode 197）

- 新增深色主题与返回手势动画。
- 应用与课表主题色支持自定义。
- 修复课表显示异常：课名字号与行高按屏幕自动适配，窄屏不再挤成两字一行，整块高度跟随页面剩余空间。
- 安装包 5,359,482 字节，SHA-256 `33851ee1190e98b1655489bd1c7989119fc6f16cfc4fd7883dc3beae6b5728bc`。

## [2.5.6.11] - 2026-11-18（versionCode 见对应 tag）

- 账号页新增「外观与主题」，分应用主题与课表外观两页。
- 应用主题：明暗模式（自动 / 浅色 / 深色）、主题色彩（默认 / 自定义）、悬浮底栏样式、返回手势动画。
- 课表外观：课程配色（18 个色槽逐个可调）、课程文字颜色、格子圆角、格子不透明度、网格线开关；改动即时预览。
- 深色为独立挑选的灰阶，正文、卡片、对话框、状态栏同步切换。

## [2.5.6] - 2026-11-17（versionCode 177）

- **修复**慧生活入口丢失：2.5.5 误用只读构建，用水控制未编进包；本版重新带上，支付宝免密登录不变。
- 调课多段周次（`2-6周(双),11-15周`）不再被当作坏行跳过。
- 未登录自动跳对应登录页，登录完自动回原页并续跑被打断的查询。
- 校园页新增「教务系统」入口；「数据与隐私」移入「更多」。

## [2.5.3] - 2026-11-17

- 账号页新增「意见反馈」（邮箱 / QQ 群，点一下复制）与「更多」（GitHub 仓库、开源许可证）。
- 项目按 MIT 许可证开源。
- 慧生活798 登录只保留支付宝授权，去掉手机号验证码登录。

## [2.5.0] - 2026-11-16

- 开启用水固定走支付宝免密，去掉支付方式选择；设备未提供该方式时提前说明。
- 请求层按 WaterWidget 实测修正：版本头用版本名字符串、开启参数精简、吸收业务码表。
