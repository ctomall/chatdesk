# ChatDesk v4.42.0 · v1.0.2 基准接入验看版交付

状态：已按用户要求推送并发布到 GitHub Release（非草稿、非预发布，已进入正式更新通道）：<https://github.com/ctomall/chatdesk/releases/tag/v4.42.0>。
日期：2026-12-19。基准：已发布 `chatdesk-prototype` v1.0.2。

## 1. 交付物

| 项 | 值 |
|---|---|
| 线上 APK | GitHub Release 资产 `chatdesk-v4.42.0.apk`（本地副本 `deliverables/v4.42.0/chatdesk-v4.42.0.apk`） |
| 大小 | 57,883,374 bytes |
| SHA-256 | `3116f4e1dd1f011adf28faa52b3759394957dcf631e23edb2c2dca7bdcb2de06`（与 GitHub Release 的 `update.json` 一致） |
| 包名 / 版本 | `com.ctomall.chatdesk` · 4.42.0 · versionCode 4042000 |
| 签名 | 与正式版相同：证书 SHA-256 `3244bed00f94b2a772e79e12c6d7042bb33bffb3b80c96fbce9bd053a9ace34e`（V3） |
| 原生库 | `arm64-v8a` 与 `x86_64` 自有 `libchatdesk_bridge.so`；无 Wupp / whatsbridge 命名条目 |
| 发布 | GitHub Release `v4.42.0`，2026-12-19T09:47:47Z，非草稿、非预发布；资产 `chatdesk-v4.42.0.apk` + `update.json` |
| Actions | run [50470617759](https://github.com/ctomall/chatdesk/actions/runs/50470617759) attempt 2 成功（attempt 1 因 Maven Central HTTP 429 失败，`--failed` 重跑成功） |
| 覆盖安装 | 模拟器实际用线上 `chatdesk-v4.42.0.apk` `adb install -r` 覆盖 v4.41.0 成功；`versionName=4.42.0`、`versionCode=4042000` |

安装：应用内 **工具 → 在线更新 → 检查更新 → 一键升级**，或 `adb install -r deliverables/v4.42.0/chatdesk-v4.42.0.apk`。后续版本应继续使用更高的 versionCode。

说明：本地最先构建并交付查看的 `deliverables/v4.42.0/chatdesk-v4.42.0-preview.apk`（SHA-256 `558BFEB4…96E9E`）与 CI 重新构建的线上资产大小相同但哈希不同；**以 GitHub Release 的 `chatdesk-v4.42.0.apk` 和上表 SHA-256 为准**。

## 2. 基准核对

- v1.0.2 原型 APK（`chatdesk-prototype/deliverables/v1.0.2`）版本 1.0.2 / 1000002，SHA-256 `84f5ee5963b1d29d6624cef98afb19265dc023807777c5a5bbf36723fad0933c`。
- 原型 APK 内 `app.js` / `styles.css` / `index.html` 与现存原型源码 hash 一致（`docs/evidence/v102-baseline/RESOURCE_VERIFICATION.md`）。
- 原型以独立包名 `com.ctomall.chatdesk.prototype` 与正式版并存，未覆盖正式数据。
- 原版五页实机截图与层级：`docs/evidence/v102-baseline/v102-baseline-pages/01-home.png` … `05-tools.png`（模拟器 1170×2532 同尺寸）。

## 3. 这版做到哪里

### 已接通 / 已实现

| 原入口或页面 | 状态与实现 |
|---|---|
| 底部四栏 | 保留四槽原位置与选中胶囊；因通话/近况尚未接入 WhatsApp，名称分别标明「本机通话」「本机近况」，不把系统拨号记录/本机文字冒充 WhatsApp 通话或动态 |
| 聊天列表 / 搜索 / 已归档 / 新建会话 | 列表来自自有桥缓存与历史事件，不再用原型演示联系人；搜索覆盖真实会话与缓存消息；无缓存/未连接有空态提示；新建面板保留原层级，支持已有会话、显式 WhatsApp 目标与本机记录分离 |
| 聊天页 | 本机与 WhatsApp 共用 `ChatPageShell` 的顶部/消息区/输入栏；原样式：日期标签、点阵背景、左右气泡、时间与勾号；头像资料入口、呼叫与更多菜单位于原位置 |
| 输入栏 | 表情 → 消息输入 → 附件 → 相机，外侧麦克风/发送；表情 28 项与快速回复仅插入当前输入框；发送按钮与键盘发送共用同一命令 |
| 发送与回执 | 文本、图片、视频、文件、音频、位置、联系人名片、投票通过 `ChatBridgePort` → `NativeChatBridgePort` → 现有 JNI；测试用可控回放。只有桥接纳并建立待发气泡后才清草稿；失败气泡保留可重发；回执事件更新同一气泡，不使用固定延时假已读 |
| 草稿 | 按会话 canonical key 保存；断线/点发送被拒绝时保留草稿；切换账号时聊天页整棵子树重新 key，草稿、待发附件、临时弹窗不跨账号 |
| 4 × 2 附件面板 | 文档、相机、相册、目录、快速回复、位置、联系人、投票；四列两行位置、颜色与原版一致；取消/无权限/离开页面不外发；临时副本清理不删除用户原文件；待发项绑定账号+会话快照 |
| 相机 | 输入栏与附件面板共用系统拍照流程（FileProvider 临时目录）；拍照 → 系统确认 → 聊天内预览 → 点发送才调用一次图片发送 |
| 位置 / 联系人 / 投票 | 定位显式请求并标注旧位置/精度；联系人只读取用户选择的单个联系人并预览；投票表单校验后调用现有创建投票接口；未接入参加投票/票数 |
| 媒体气泡 | 图片/音频/视频/文件/贴纸支持下载、播放/打开/重试；区分可下载、下载中、失败可重试、资料不可用、本地文件丢失；下载请求按会话+消息关联 |
| 资料页 | 复刻原版大头像、姓名/标识/标签、分享/搜索圆按钮（整块可点击，包含文字）、分组操作行；右上角恢复原版资料选项菜单（分享名片/搜索聊天内容/拉黑解除/举报）。未知头像、在线状态、签名、共同群组如实标注，不编造 |
| 更多菜单 | 恢复原版顺序与锚定位置：添加到联系人、搜索、举报、拉黑/解除、静音通知/取消、新建群组、更多；搜索只查当前账号此聊天的本机缓存 |
| 会话操作 | 归档/置顶/静音、拉黑/解除、阻断状态查询通过现有 JNI 与事件；成功才更新本机状态，失败保持原状态；等待期间禁用，真正断线立即解除等待 |
| 稳定性 | 普通发送失败不把整页判为未连接；重启后中断的发送标为发送失败并可手动重发；后台保存有顺序门；不自动重复发送结果未知的消息 |

### 仅保留原入口 / 明确未接入（不做伪成功）

- 呼叫按钮：保留原位置，提示「WhatsApp 通话尚未接入，不会拨打系统电话」。
- WhatsApp 动态（Updates）、真实来电、群组创建/管理、举报、添加到系统通讯录、备注、列表管理、聊天锁定、通知设置、影音可见度、共同群组读取：保留入口位置并说明未接入，或使用了本地/系统真实动作。
- 目录：原位置保留，提示未接入；快速回复/常用语、问候/离开文案等仅本机工具。
- 头像/资料图片上传、参加投票/票数、视频内置播放器/转码、未下发历史媒体找回：仍不支持。
- 「本机通话」「本机近况」仍是本机数据：系统拨号记录与本机文字，不会上传或伪造成 WhatsApp 数据。

### 允许的可见差异

真实空态/错误提示、未读与真实数据、发送确认与安全说明、能力限制文案，以及为诚实标注而改的「本机通话 / 本机近况」标签，属于已批准计划允许的差异；没有为了视觉对照保留原型的演示联系人、假来电、假已读、假指标。

## 4. 验证记录

### 4.1 自动化回归

- 命令：`.\gradlew.bat :app:testDebugUnitTest --console=plain`
- 结果：**17 个测试类、90 项，0 failures / 0 errors / 0 skipped**（`app/build/test-results/testDebugUnitTest`）。
- 覆盖：桥事件契约、缓存变换、发送/回执、七类附件派发、失败重发、账号隔离（迟到结果不写新账号）、草稿隔离、下载重试、四个测试桥 UI 集成路径（原始输入栏/附件/菜单/会话流程）、资料页不编造在线状态、未接入口等。

### 4.2 模拟器设备交互

运行于 `pocket2(AVD) - 16`（1170×2532，Android 16；使用独立调试包 `com.ctomall.chatdesk.debug` + 测试包，不覆盖正式版数据；可控测试桥，不登录 WhatsApp）。

| 测试 | 结果 | 关键实际点击 |
|---|---|---|
| `OriginalConversationDeviceTest` | OK | 实际聊天页 → 更多菜单 → 搜索/关闭 → 附件 → 4×2 八项存在 → 快速回复 → 返回 → 相机（系统 camera2 打开）→ 取消（外发 0）→ 再拍照 → 系统快门/确认 → 聊天内图片预览（外发仍 0）→ 发送按钮 → 端口恰好 1 次 Image 发送 → 确认框消失、同一行气泡显示已发送 |
| `PeerDetailsDeviceTest` | OK | 资料页 → 「分享」「搜索」可见可点（点「搜索」打开「搜索此聊天」）→ 关闭；验证了整块可点与右上资料选项菜单存在 |

两项合计 **OK (2 tests)**，`am instrument` 实测耗时约 43 秒。设备截图见 `docs/evidence/v102-runtime/v102-evidence`，说明见同目录 `DEVICE_TEST.md`。测试截图前等待稳定帧（Compose 语义树就绪早于窗口首帧真正绘制；系统相机退场也有动画），每张截图生成后均核对过尺寸与内容。

### 4.3 构建与安装检查

- `.\gradlew.bat :app:assembleRelease --console=plain` → BUILD SUCCESSFUL（含 lintVitalRelease）。
- `aapt2 dump badging` → `package: name='com.ctomall.chatdesk' versionCode='4042000' versionName='4.42.0'`，minSdk 26 / targetSdk 34。
- `apksigner verify --print-certs` → V3 签名，证书 SHA-256 与正式版一致（见上）。
- 模拟器 `adb install -r` 覆盖既有 4.41.0 成功，`dumpsys package` 确认 versionName 4.42.0 / versionCode 4042000。
- APK 内自有库：`lib/arm64-v8a/libchatdesk_bridge.so` 21,302,688 bytes；`lib/x86_64/libchatdesk_bridge.so` 24,890,544 bytes。没有 `wupp` / `whatsbridge` 命名条目。

### 4.4 视觉对照

同尺寸 1170×2532，`docs/evidence/v102-compare/side-by-side/`：

| 对照图 | 原版 | 新版 |
|---|---|---|
| `01-home-compare.png` | `v102-baseline-pages/01-home.png`（演示联系人） | `v102-compare/new/01-home.png`（首次安装真实空态；原四栏、搜索、已归档、FAB 均在） |
| `02-chat-compare.png` | `02-chat.png`（演示会话） | `v102-compare/new/03-chat.png`（可控桥、无消息空态；头图/呼叫/更多/点阵/输入栏布局一致） |
| `03-attachments-compare.png` | `03-attachments.png`（原 WebView 面板部分超出底缘已在该截图 `attachment-visibility.txt` 标注，不作为完整可见验收） | `v102-compare/new/04-attachments.png`（4×2 八项、标题「发送」；原版异常未归咎新版） |
| `04-peer-compare.png` | `04-peer.png`（演示 Nora） | `v102-compare/new/05-peer.png`（真实未知字段标注、右上更多、分享/搜索圆按钮；无假「在线/已添加联系人」） |
| `05-tools-compare.png` | `05-tools.png`（演示指标） | `v102-compare/new/02-tools.png`（用本机真实计数替代演示指标；分组顺序一致，「常用语」沿用 4.x 命名） |

差异说明与逐页观察见 `docs/evidence/v102-compare/README.md`。

### 4.5 发布后验证

- 推送：`git push origin main`（`d499707`、`62ec148`、`a457984`）并推送 tag `v4.42.0`（`a457984`）。
- GitHub Actions：run `50470617759` 第一次在「Build, test and sign APK」因 Maven Central 429 失败；`gh run rerun --failed` 后 attempt 2 成功，job `155735361561`（UTC 09:42:36–09:47:50）。
- GitHub Release：`v4.42.0` 已发布（`isDraft=false`, `isPrerelease=false`），资产：
  - `chatdesk-v4.42.0.apk` — 57,883,374 bytes，SHA-256 `3116f4e1dd1f011adf28faa52b3759394957dcf631e23edb2c2dca7bdcb2de06`
  - `update.json` — versionCode `4042000`、versionName `4.42.0`、上述 apk 名与哈希
- 重新从 GitHub Release 下载线上 APK 并独立核对：`aapt2` → 4.42.0 / 4042000；`apksigner` → V3 证书 SHA-256 `3244bed0…ce34e`；SHA-256 与 `update.json` 一致。
- **旧版实测发现更新**：模拟器用 `adb install -r -d` 装回 4.41.0 正式版后启动，工具页自动出现「发现新版本 v4.42.0 / 点击查看更新说明并一键升级」，进入详情页显示「当前 v4.41.0 · 55.20 MB · 2026-12-19」与检查/下载/校验/安装四步。截图与层级：`docs/evidence/v4.42.0-release/01-update-found.png|xml`、`02-update-detail.png|xml`。
- 随后用线上 4.42.0 资产在模拟器覆盖安装 4.41.0 成功，包信息 versionName 4.42.0 / versionCode 4042000。

## 5. 没有验证的

1. **没有真实已登录 WhatsApp 账号。** 配对/登录、真实网络收发送达、真实已读、真实相册/文件/联系人、真实定位与真实媒体下载/播放都未在本环境验证；本报告中的发送/回执来自可控测试桥回放，不能等同于 WhatsApp 网络验收。
2. 相机在模拟器虚拟摄像头上验证，不是实体手机；没有真机/弱网/长时后台稳定性验证。
3. 原版 v1.0.2 的附件面板在当前模拟器 WebView 上本来就出现底部超界（已在基线记录中标注），所以附件版式对照以已核验一致的原版源码（`openAttachSheet` 4×2 八项）与新版本实际截图对照，而不是把那张截断的原版截图当作正确标本。
4. 视觉对照仅覆盖浅色主题、默认字号、该模拟器尺寸；深色/大字号/键盘弹出/横屏未逐页截图。

## 6. 代码与提交

- 工作目录：`C:\Users\sdkmgj\Documents\deepseek-harness\default-workspace\chatdesk-native`。
- 本次续作修正：资料页「分享/搜索」整块点击（设备测试暴露）、资料页右上角资料选项菜单、聊天页按账号重新 key 防止草稿/待发附件跨账号、设备测试截图稳定帧与唯一测试服务 ID、版本断言更新等。
- 实现提交：`d499707`（`Restore v1.0.2 conversation baseline and bridge wiring (v4.42.0 preview)`）；文档提交 `62ec148`；发布说明提交 `a457984`（tag `v4.42.0` 所指）。
- 交付 APK 未入库（`deliverables/` 被 `.gitignore` 忽略），位于本机仓库旁。
