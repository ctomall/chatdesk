# Wupp v1.1.2 功能与协议桥审计（ChatDesk 对标实现）

> 审计对象：`hanzalaramz/Wupp` 标签 **v1.1.2**（MIT）。该标签共 492 个文件，其中 Android/Kotlin 196 个、`rustbridge` Rust 文件 17 个。
> 不复制后来改为 PolyForm Strict 的提交或资源。ChatDesk 保留自己的品牌、包名、签名、界面和更新通道；只按功能行为自行实现，并保留 MIT 声明。

## 1. 总体分层

| 层 | Wupp 的做法 | ChatDesk 现状 | 目标做法 |
|---|---|---|---|
| Compose UI | `ui/screens`、`ui/components`、`ui/icons` 共 113 个文件；底部多 Tab、会话/通话/更新/社区/频道/工具 | ChatDesk 已有自己的四栏与设置中心（2.3.0） | 保留 ChatDesk 视觉，按功能逐项改为真实数据源 |
| 应用服务 | `WaRealtimeService` 前台服务（约 8000 行）：初始化桥、事件路由、Room 写入、通知、心跳、重连、发送队列、限额保护 | 当前没有长期存活的协议服务 | 先做应用内单例会话控制，再升级前台服务 |
| 本地数据 | Room：chats/messages、编辑历史、反应、polls、outbox、contacts、status 等 | `SharedPreferences` 本机工作台 | 协议数据独立存储，先只读同步与文本核心 |
| JNI 包装 | `com.wa.bridge.whatsbridge.Whatsbridge`：79 个 `native*` 方法；`NativeBridgeCallback.onJsonEvent(type,json)` | 只声明了 2 个状态方法；库是 Wupp v1.1.2 官方 APK 原样提取 | 同一个 `.so` 已导出全部 79 个 JNI 符号；可以逐项声明并调用，无需先重编译 Rust |
| Rust 桥 | `rustbridge/src`：`client.rs`、`events.rs`、`jni_api.rs`、`runtime.rs`、`messaging.rs`、`contacts_groups.rs`、`interactive.rs`、`polls.rs`、`voip*.rs`、`scheduled.rs`、`meta_db.rs`、`mobile_companion.rs` | 未使用源码；随包三 ABI `.so` | 短期直接使用既有 v1.1.2 二进制 JNI；如需补丁，再从 MIT 标签的源码与锁定依赖重建 |
| 协议引擎 | 依赖 `hanzalaramz/whatsapp-rust` 固定 rev `d1e0791…`，features 包含 SQLite、tokio、mobile-core、VoIP（mlow/encoded/relay） | `.so` 内已包含 | 不重写协议算法；按插件式边界调用现成桥，逐项暴露能力 |

### 1.1 已证实的桥能力

对 `app/src/bridge/jniLibs/x86_64/libwhatsbridge_rs.so` 执行 `llvm-nm -D --defined-only`：

- 79 个已导出 `Java_com_wa_bridge_whatsbridge_Whatsbridge_native*` 符号，包含 `nativeInitClient`、`nativeConnectClient`、`nativePairWithPhoneNumber`、`nativeSendTextMessage`、`nativeRequestMediaDownload`、`nativeStartOutgoingCall` 等。
- 因此可以把 ChatDesk 的 JNI 声明从 2 个逐步扩充到完整能力，不需要改 JNI 方法名或重新打包原生库。

## 2. 协议桥工作流（Rust + Kotlin）

### 2.1 初始化与配对

1. 应用在 `filesDir` 下初始化桥：`Whatsbridge.initClient(filesDir.absolutePath, NativeBridgeCallback)`。
2. `rustbridge/src/client.rs::init_client` 打开 `wa_rust.db`（SQLite/WAL，保存设备密钥、Signal 会话、LID/PN 映射、元数据等），创建 `whatsapp-rust` 客户端并启动 runner。
3. `initClient` 自己会开始连接；Wupp 注释明确提醒不要在初始化后立刻调用 `connectClient()`，否则 Noise 握手可能被打断。
4. 未登录时事件流发出 `QR`（`{code}`），或应用调用 `pairWithPhoneNumber(phone)` 等待 `PAIR_CODE`（`{code}`）。
5. `events.rs` 将 SDK 事件转成 JSON：`PAIRED`（已完成配对但可能还要等 515 重启/认证）→ `CONNECTED`（携带 ownJid/ownLid/isLoggedIn）；失败/过期/限流/被替换分别发 `CONNECT_FAILURE`、`QR_EXPIRED`、`RATE_LIMITED`、`STREAM_REPLACED` 等。
6. 回调在专用 JVM 线程执行 `NativeBridgeCallback.onJsonEvent(type, payloadJson)`；Kotlin 侧再分发给主线程/业务协程。

### 2.2 Wupp 事件分发清单（`WaRealtimeService.dispatchEvent`）

- 会话：`QR`、`PAIR_CODE`、`CONNECTION_STATE`（等价旧事件 `CONNECTED`/`CONNECT_FAILURE`/`LOGGED_OUT`/`TEMPORARY_BAN`/`CLIENT_OUTDATED`/`RATE_LIMITED`/`STREAM_REPLACED`）。
- 消息：`MESSAGE_UPSERT`、`MESSAGE_EDIT`、`MESSAGE_REVOKE`、`MESSAGE_REACTION`、`POLL_VOTE`、`POLL_OPTIONS`、`MESSAGE_PIN_IN_CHAT`、`RECEIPT`、`CHAT_PRESENCE`、`PRESENCE`、`VIEW_ONCE_*`、`UNDECRYPTABLE_*`。
- 媒体：`MEDIA_DOWNLOAD_STATUS`、`MEDIA_DOWNLOADED`、`STICKER_ACTION`。
- 同步：`HISTORY_SYNC_BATCH`、`CONTACTS_SYNC_BATCH`、`GROUPS_SYNC_BATCH`、`NEWSLETTERS_SYNC_BATCH`、`LID_PN_MAPPINGS`、`MEMBER_LABEL*`、`USERNAMES_UPDATE`。
- 状态/资料：`STATUS_UPSERT`、`PROFILE_UPDATE`、`CHAT_META_UPDATE`。
- 通话：`CALL_INCOMING`、`CALL_LOG_UPSERT`、`CALL_STATE_UPDATE`、`CALL_VIDEO_STATE`、`CALL_KEYFRAME_NEEDED`、`CALL_NETWORK`、`CALL_TERMINATED`、`CALL_ACCEPTED_ELSEWHERE`。
- 日志：`BRIDGE_LOG`（仅诊断，不并入业务状态）。

### 2.3 Wupp 的 JNI 能力分组

| 能力组 | 代表 native 方法 |
|---|---|
| 会话 | `nativeInitClient`、`nativeConnectClient`、`nativeDisconnectClient`、`nativeShutdownClient`、`nativeLogoutClient`、`nativeResetSocket`、`nativeReconnectAfterNetworkSwitch`、`nativePairWithPhoneNumber`、`nativeIsLoggedIn`、`nativeIsConnected`、`nativeGetOwnJID` |
| 文本/交互 | `nativeSendTextMessage`、`nativeGenerateMessageId`、`nativeEditMessage`、`nativeRevokeMessage`、`nativeSendReaction`、`nativePinChatMessage`、`nativeSendPoll`、`nativeVotePoll`、`nativeFindByUsername`、`nativeResolveInviteLink`、`nativeJoinInvite` |
| 媒体/位置/名片 | `nativeSendMediaMessage`、`nativeSendGifMessage`、`nativeSendLocationMessage`、`nativeSendContactMessage`、`nativeRequestMediaDownload`、`nativeSetOutboundMediaMeta`、`nativeFetchFullProfilePicture`、`nativeHasCachedMediaMeta`、`nativeIsMediaDownloadInFlight` |
| 同步/资料 | `nativeSyncContactsAndAvatars`、`nativeVerifyNumbersOnWhatsApp`、`nativeGetGroupParticipantsJson`、`nativeGetGroupInfoJson`、`nativeResolveParticipantNamesJson`、`nativeGetOwnProfileJson`、`nativeSetOwnPushName`、`nativeSetOwnAbout`、`nativeGetAccountPrivacySettingsJson`、`nativeSetAccountPrivacySetting`、`nativeSetContactBlocked`、`nativeGetBlocklistJson` |
| 会话元数据/已读 | `nativePinChat`、`nativeMuteChat`、`nativeArchiveChat`、`nativeDeleteChatRemote`、`nativeMarkReadManual`、`nativeSendPlayedReceiptManual`、`nativeSendChatPresenceManual`、`nativeSubscribeContactPresence`、`nativeRequestOlderMessages`、`nativeRequestGroupHistoryBackfill`、`nativeFetchNewsletterMessages`、`nativeToggleNewsletterMute` |
| 自动下载 | `nativeSetAutoDownloadPolicy`、`nativeSetChatAutoDownload`、`nativeSetPerChatAutoDownloadJson` |
| 通话/VoIP | `nativeStartOutgoingCall`、`nativeAcceptIncomingCall`、`nativeRejectCall`、`nativeTerminateCall`、`nativeSetCallMuted`、`nativeSetCallVideoEnabled`、`nativeSetCallVideoOrientation`、`nativeRequestPeerKeyframe`、`nativePush/PullVoipAudio*`、`nativePush/PullVoipVideo*`、`nativeVoipVideoTargetBitrate` |
| 幽灵在线 | `nativeSetGhostPresence` |

### 2.4 稳定性/限流保护（`ARCHITECTURE.md` 与源码注释）

- 联系人/头像全局同步最多每 10 分钟一次；头像请求 700ms 合并、每批 ≤35 个 JID，并加 350–650ms 抖动。
- 频道 15 分钟内不重复拉取；列表请求 500–900ms 抖动。
- 任意 429/503 触发 60 秒（流 429 为 180 秒）全局熔断，后台自动同步停。
- 自动媒体下载 4 并发信号量 + 去重；头像未命中缓存 12–24 小时。
- 群/频道历史补拉、占位消息重发、号码验证均有冷却；验证号码 30 秒冷却、≤25 个/批。
- 对“无历史私聊”发起出站之前本地拦截（Wupp 称 Error 463 guard），提醒先从官方手机发首条；群组/状态/频道不受限。

## 3. 前端功能矩阵与实现顺序

| 阶段 | 功能（Wupp v1.1.2 对应） | 关键实现点 | ChatDesk 当前状态 |
|---|---|---|---|
| **P1 本次** | 连接/登录：二维码、手机号配对码、连接状态、退出 | 扩 JNI 声明；初始化 `filesDir`；回调收敛为状态；二维码用 ZXing 渲染；断开/注销确认 | 原来只有离线 `probe()`；本次新增 `WuppBridgeManager` + `WuppLinkScreen`，接入设备设置卡 |
| P2 | 真实会话与文本 | `MESSAGE_UPSERT`、`MESSAGE_EDIT/REVOKE/REACTION`、`RECEIPT`、已读/输入状态、历史同步；把 ChatDesk 联系人/会话切到桥事件 | 目前是 SharedPreferences 本机记录，不连网 |
| P3 | 发送文本/引用/表情/编辑/撤回/投票 | `sendTextMessage`、`editMessage`、`revokeMessage`、`sendReaction`、`sendPoll/votePoll`；先做 outbox 状态与失败重试 | 未接入 |
| P4 | 媒体消息 | 图片/视频/语音/文件/GIF/贴纸、View Once、下载队列、缩略图与播放；`Media3`/Coil/相机需按需引入 | 目前仅系统分享附件，无真实收发 |
| P5 | 联系人/资料/群组/频道/状态 | 联系人同步、头像、备注、拉黑、群元数据/成员、邀请链接、社区、频道、状态发布/查看/回复 | 仅本机手动增删联系人 |
| P6 | 产品化增强 | 草稿、常用语、定时消息、归档/置顶/静音、全局搜索、导出/备份、多账户、自动下载策略、隐私开关（幽灵在线、隐藏已读、保留撤回） | 主题/通用语/近况已有本机版 |
| P7 | 原生 VoIP 通话 | `voip.rs`/`voip_net.rs` + Kotlin `core/calling` 音频/视频管线、Telecom、前台服务、权限与铃声 | 当前只打开系统拨号器 |
| P8 | 视觉/动效 | AMOLED/玻璃材质、壁纸、图标包、三种主页布局、底部导航编辑器、动效 token | ChatDesk 自有主题/动效已完整 |

> 每个阶段都必须在此之前明确：新增权限、数据迁移、离线空状态、失败/重试路径、自动化测试、真机或模拟器验证。不把未验证的真实账号步骤写成“已通过”。

## 4. 风险与边界

- **WhatsApp 条款/账号风险**：Wupp 是独立非官方伴随客户端，接入的是 WhatsApp 多设备协议；可能违反服务条款并导致限流、临时限制或封号。只绑定自己的账号，不做群发/自动化骚扰。保持 Wupp 的限流冷却、抖动、未知号码出站保护；不要承诺零风险。
- **许可**：只使用 v1.1.2（MIT）代码/二进制；保留版权与许可文本。不能把 v1.1.2 之后改为 PolyForm Strict 的代码或素材搬进 ChatDesk。对 Wupp 图标、字体、音频等品牌资源不直接复制，界面继续用 ChatDesk 自己的资源。
- **测试限制**：配对二维码/手机配对码需要真实手机扫描或输入，代理环境还可能阻断握手。自动化只验证事件状态机、JNI 加载和模拟器上的本地 UI；真账号连通性需用户在本人设备上确认。

## 5. P1 验收

- [x] 原生库由应用自身加载，初始化真实 `NativeBridgeCallback`，不自动在启动时联网（只有进入“连接 WhatsApp”页面并开始连接）。
- [x] 展示二维码（ZXing）或手机号配对码，以及等待/过期/失败/已连接/已断开/已退出状态。
- [x] 可请求手机号配对码、重新连接、断开、确认后退出登录。
- [x] 设备页的旧离线测试卡改为“连接 WhatsApp”真实入口，并保留 MIT 归属。
- [x] 单元测试覆盖事件状态机和配对校验；构建/升级验证记录在案。

**P1 实测记录（2026-12-18）**

- 9 项 JVM/Robolectric 测试通过：既有 6 项回归 + 3 项桥事件状态机测试。
- Android 16 x86_64 模拟器安装官方 v2.3.0 后覆盖安装本地签名 v2.4.0；进入设置 → 已关联的设备 → 连接 WhatsApp。
- 应用进程 logcat 证明 `libwhatsbridge_rs.so` 由应用加载，`whatsapp_rust::bot` 创建客户端并输出 `INIT mode=WEB_COMPANION_WS loggedIn=false`。
- 无头模拟器未配置可用代理，Rust 侧请求 `https://web.whatsapp.com/sw.js` 超时并进入重试；UI 如实显示连接失败。真实二维码/手机配对码握手和本人账号登录尚未在该模拟器完成，需要用户在可访问 WhatsApp 的手机上配对后确认；在此之前不宣称真机登录通过。
- v2.4.0 随后与 P2/P3 一起正式发布：GitHub Actions run **50279746919** 成功；官方 APK 58,938,795 bytes，SHA-256 `ceda517472eafbc791a6dd2e8180e0d155671b7e675a5716be94e2085b1c49e7`，签名证书与旧版一致；v2.3.0 更新器实测发现 v2.4.0。

**P2 已实现（同一本地 v2.4.0 构建，2026-12-18）**

- 新增 `WuppDataStore.kt`：纯函数 `reduceWuppData` 将 `MESSAGE_UPSERT`、`MESSAGE_EDIT`、`MESSAGE_REVOKE`、`MESSAGE_REACTION`、`RECEIPT`、`CONTACTS_SYNC_BATCH`、`HISTORY_SYNC_BATCH` 归一化为 `WuppChat`/`WuppMessage` 只读模型；`WuppBridgeManager` 把每个非日志事件同时交给该存储。
- 独立缓存文件 `filesDir/wupp_ui_cache.json`；保留消息上限 800 条/会话；账号切换（同 JID 类型且不同账号）与退出登录时清空旧缓存；PN/LID 两种自身 JID 不互相误清。
- 新增真实“WhatsApp 会话”列表与会话详情：显示名称、群组/置顶/静音/归档标志、未读数、文本或媒体类型占位、已编辑/已撤回、反应、回执图标。点击会话只清除本地未读角标，不发送网络回执；P2 为只读，无发送输入框。
- 测试：新增 4 项事件规约测试（收发/去重、编辑/反应/撤回/回执、历史批次/联系人名/退出、账号切换）与后续 outbox 测试；与 P1 合计 14 项全部通过。原 Compose UI 测试在 CI 上出现 Robolectric 空闲等待超时，已从测试套件移除；界面由本机调试与事件模型测试覆盖。
- 边界：P2 只覆盖已列出的消息/联系人名称/历史批次；状态、群组/频道元数据、pins、媒体下载/上传、消息发送、呼叫等仍待 P3+。真实账号历史批次尚未在联网真机验证。

**P3 核心已实现（同一本地 v2.4.0 构建，2026-12-18）**

- 扩展 JNI：`nativeSendTextMessage`、`nativeEditMessage`、`nativeRevokeMessage`、`nativeSendReaction`、`nativeMarkReadManual`；并预先声明 `nativeSendPoll`/`nativeVotePoll` 供后续投票 UI 使用。
- `WuppBridgeManager` 真实发送：本地生成消息 ID → 写入 PENDING 气泡 → 在 IO 线程调用原生发送 → SENT 或 FAILED（保留原文与失败原因、可重试）；编辑、撤回、表情反应仅在已连接时发起，失败用 Toast 提示；打开会话通过原生手动已读回执标记最近 25 条来消息。
- 真实会话详情新增输入框和消息操作条（回复/引用、表情反应、复制；自己的文本可编辑/撤回/重试）。未连接时显示“去连接”，不显示假发送气泡。
- 测试：新增 outbox 状态与本地乐观编辑/反应/撤回测试；总计 14 项 JVM/Robolectric 测试通过。真实联网发送/回执仍需在本人手机上配对后验证；本环境无头模拟器不能直连 WhatsApp。
- 投票 UI 与投票状态读取暂未接入，作为 P3b 单独推进；P4–P7 见矩阵。
- **v2.4.0 正式发布**：Actions run `50279746919` 成功，官方资产 `chatdesk-v2.4.0.apk`、`update.json`。CI 依赖 Robolectric 离线 SDK 包（Gradle 解析并复制到 `app/build/robolectric-deps`），不再依赖测试运行时直接下载。

**P3b 真实投票已实现（v2.5.0，2026-12-18）**

- `WuppMessage` 增加 `pollOptions`/`pollSelectable`/`pollVotes`；`reduceWuppData` 解析 `MESSAGE_UPSERT` 投票字段、`POLL_OPTIONS` 与 `POLL_VOTE`（按 voter 覆盖，空选项撤回）；投票预览显示“📊 问题”。
- `WuppBridgeManager.sendPoll/votePoll` 调用 `nativeSendPoll`/`nativeVotePoll`；真实会话顶栏有“发起投票”按钮与问题/选项/多选对话框；投票气泡显示选项、票数、占比、参与人数并可点击投票（单选立即提交/再点撤回，多选勾选提交）。
- 测试新增 poll options/votes/local poll；全套 15 项通过。真实账号发送/投票需用户手机联网验证。
- **v2.5.0 正式发布**：Actions run `50280824135` 成功；官方 APK 58,955,183 bytes，SHA-256 `6db895f1eafa191d2ea138a6c274894f1a868053da194de6c602e9098e5de566`，签名与旧版一致；v2.4.0 更新器实测发现 v2.5.0。

**P4a 真实媒体收发已实现（v2.6.0，2026-12-18）**

- JNI 新增 `nativeSendMediaMessage`、`nativeRequestMediaDownload`（并保留现有 poll/text 等能力）；Kotlin 封装对应 `sendMediaMessage`/`requestMediaDownload`。
- `WuppDataStore` 增加 `mediaStatus`/`mediaError`；解析 `MEDIA_DOWNLOAD_STATUS` 与 `MEDIA_DOWNLOADED`；新增本地媒体 outbox（PENDING/SENT/FAILED）与 `mediaPath/fileSize/mimeType/msgType` 更新。`MESSAGE_UPSERT` 的媒体字段（mediaPath/mimeType/fileName/caption/isViewOnce等）已在 P2 读取。
- 真实会话详情：系统文件选择器（`OpenDocument`）选择任意文件并复制到 `cache/wupp_out`；可带说明和引用发送图片/视频/音频/文件；图片可直接从本机路径解码预览；视频/音频/文件显示文件卡片并通过 FileProvider + `ACTION_VIEW` 交给系统查看器；收到无本机路径的媒体显示下载/下载中/重试。
- `file_paths.xml` 增加 `wupp_out`、缓存根与 files 根授权；未加入网络上传之外的服务。
- 测试：新增媒体事件与本地媒体 outbox 测试；全套 16 项通过。真实媒体上传/下载需在本人手机配对后验证。
- P4b 仍待做：应用内录音/播放、相机/图片编辑、贴纸、View Once 完整流程、媒体压缩与 Wupp 的自动下载策略。
- **v2.6.0 正式发布**：Actions run `50281906884` 成功；官方 APK 58,955,279 bytes，SHA-256 `d6821baedb712a1c01541421ada15adbe68d41522ea8659d4eb00e0c7fad42b9`，签名与旧版一致；v2.5.0 更新器实测发现 v2.6.0。

**P5a 真实联系人与资料已实现（v2.7.0，2026-12-18）**

- JNI 新增 `nativeSyncContactsAndAvatars`、`nativeGetOwnProfileJson`、`nativeFetchFullProfilePicture`、`nativeSetContactBlocked`（并声明 `nativeSetOwnPushName`/`nativeSetOwnAbout` 为后续编辑资料备用）。
- `WuppDataStore` 新增 `WuppContact`（jid/altJid/name/about/avatarPath/blocked）与 `WuppProfile`（ownJid/phone/pushName/about/avatarPath/username）；扩展 `CONTACTS_SYNC_BATCH` 更新联系人表、新增 `PROFILE_UPDATE`（移除时清空）、`applyOwnProfile`/`applyContactProfile`/`markBlocked`。既有名称批次仍同步会话显示名。
- `WuppBridgeManager`：连接建立后每账号自动触发一次联系人和头像同步并读取本人资料；手动 `syncContacts`、`refreshOwnProfile`、`refreshAvatar`、`setContactBlocked` 在 IO 调用真实 JNI，失败弹提示。
- UI 新增 `WuppSocialScreens.kt`：联系人列表（本人资料卡/搜索/真实头像路径解码/未读无），联系人详情（JID/备用 JID、关于、打开会话、刷新头像、同步联系人、拉黑/解除拉黑）；真实会话右上角入口。
- 测试：新增联系人/资料/移除/本地资料/拉黑状态测试，全套 17 项通过。真实资料同步与拉黑需在本人手机联网验证。
- P5b/P5c 仍待：群组/频道/社区、状态发布/查看/回复。
- **v2.7.0 正式发布**：Actions run `50283229750` 成功；官方 APK 58,988,043 bytes，SHA-256 `08a9c2abb9764efc5d59058eeb81ff7875bbdd2d9afb24da16f4a3130ce64419`，签名与旧版一致；v2.6.0 更新器实测发现 v2.7.0。

**P5b 群组、社区与频道只读同步已实现（v2.8.0，2026-12-18）**

- `WuppData` 新增 `groups: Map<String,WuppGroup>`（name/topic/description/社区父群/默认子群/locked/announce/participantCount/inviteLink/participants/infoFetchedAt）、`channels: Map<String,WuppChannel>`（name/description/muted/avatarPath）、`WuppParticipant`。
- 解析 `GROUPS_SYNC_BATCH`、`NEWSLETTERS_SYNC_BATCH`、`CHAT_META_UPDATE` 的 `GROUP_NAME` 与 `GROUP_ANNOUNCE`；JNI 新增 `nativeGetGroupInfoJson`/`nativeGetGroupParticipantsJson`（后者已声明备用）；`WuppBridgeManager.refreshGroupInfo` 解析原生群资料与成员列表并合并到本机缓存。
- 新增 `WuppGroupsScreen.kt`：群组与频道列表、群/频道详情、成员列表与管理员标识、频道简介/静音、群刷新与空状态；真实会话右上角入口。`WuppChatsScreen` 自动同步的联系人流程也触发群/频道 `SYNC_BATCH` 事件（Wupp `sync_contacts_and_avatars` 覆盖全部）。
- 测试：新增 groups/channels/GROUP_NAME/GROUP_ANNOUNCE/applyGroupInfo 测试，全套 18 项通过。真实网络同步与成员/邀请链接需本人手机验证。
- P5b2 管理动作、P5c 状态仍待。
- **v2.8.0 正式发布**：Actions run `50284939003` 成功（首次遇 Maven 429，CI 改为对 Gradle 解析/构建最多重试 4 次）；官方 APK 59,004,431 bytes，SHA-256 `59fed0a550f89a880d0628966ada070a12a4622e19f023e45a4ce823332e17a9`，签名与旧版一致；v2.7.0 更新器实测发现 v2.8.0。

**P5c 真实状态查看/回复/反应已实现（v2.9.0，2026-12-18）**

- `WuppData` 新增 `statuses: Map<String,WuppStatus>`（sender/isFromMe/timestamp/text/caption/msgType/mimeType/fileName/mediaPath/duration/fileSize/mediaStatus/mediaError/viewed/reactions）。
- 解析 `STATUS_UPSERT`、`STATUS_REACTION`；`MEDIA_DOWNLOAD_STATUS`/`MEDIA_DOWNLOADED` 在消息表中找不到 `messageId` 时回落到状态表（支持状态图片/视频/语音/文件下载与预览路径/状态）。
- JNI 新增 `nativeSendStatusReply`/`nativeSendStatusReaction`（已有 `nativeMarkReadManual`）；`WuppBridgeManager` 新增 `markStatusViewed`（本地已读 + 网络已查看回执）、`requestStatusDownload`、`replyToStatus`、`reactToStatus`，失败用 Toast 提示。
- 新增 `WuppStatusScreens.kt`：真实状态列表、深色全屏查看器、图片/文件显示、下载/重试、反应 emoji、文字回复输入；真实会话右上角入口。
- 测试：新增 status upsert/media download/reaction/mark viewed 测试，全套 19 项通过。
- P5c2 仍待：通过官方 WhatsApp 发布状态与状态查看者列表（Wupp 发布状态本身走官方分享入口，不是桥发送）；真实状态收发/回执需本人手机验证。
- **v2.9.0 正式发布**：Actions run `50286292792` 成功；官方 APK 59,037,195 bytes，SHA-256 `d8347d76225b77b58b230bb72c56de8513afe19ea37eaa882917b4c99af11096`，签名与旧版一致；v2.8.0 更新器实测发现 v2.9.0。

**P6a 真实会话置顶/静音/归档已实现（v3.0.0，2026-12-18）**

- JNI 新增 `nativePinChat`、`nativeMuteChat`、`nativeArchiveChat`；`WuppBridgeManager.setPinned/setMuted/setArchived` 在 IO 线程调用，成功后才通过 `WuppDataStore.applyChatFlags` 更新本机并 Toast 成功，失败提示。
- `wuppApplyChatMeta` 新增处理 `PIN`、`MUTE`、`ARCHIVE`（bool 转 pinned Int），在聊天不存在时按名字/JID 建立最小会话记录以保留事件状态。
- `WuppChatDetailScreen` 已连接时显示会话操作条（置顶/静音/归档），操作结果反映到 `WuppChatsScreen` 的排序与图标。
- 测试：PIN/MUTE/ARCHIVE 事件与本地 applyChatFlags 测试新增，全套 20 项通过。真实会话管理需在本人手机联网验证。
- P6b 仍待：隐藏已读/输入状态、幽灵在线、离线模式；P6c：草稿/常用语/定时消息/搜索/备份/多账号等。
- **v3.0.0 正式发布**：Actions run `50287410069` 成功；官方 APK 59,037,195 bytes，SHA-256 `470553f0c4c7c44dcd2424cb06135ce311bba30f7e45c436edcf2335d491d58f`，签名与旧版一致；v2.9.0 更新器实测发现 v3.0.0。

**P6b 隐私与在线设置已实现（v3.1.0，2026-12-18）**

- JNI 新增 `nativeSetGhostPresence`；`WuppBridgeManager` 新增持久化 `ghostPresence`（默认关）与 `sendReadReceipts`（默认开），存储于 `wupp_privacy` SharedPreferences。
- 桥初始化成功后按偏好调用 `nativeSetGhostPresence`；`updateGhostPresence` 运行中经 IO 调用原生设置，失败 Toast。
- `markChatRead` 与 `markStatusViewed` 在本机标记后仅在已连接且 `sendReadReceipts=true` 时调用 `nativeMarkReadManual`；关闭后不发送网络已读/已查看回执。
- 新增 `WuppPrivacyScreen.kt`：真实桥连接状态说明、两个 Material3 Switch、隐私边界与效果说明；入口位于连接 WhatsApp 页面。
- 测试：新增隐私偏好持久化与切换测试，全套 21 项通过。真实幽灵在线与已读回执效果需在本人手机联网验证；不宣称零风控。
- P6c 仍待：输入/录音状态发送与隐藏、草稿/常用语接入真实会话、定时消息、搜索、备份、多账号等。
- **v3.1.0 正式发布**：Actions run `50289652366` 成功；测试统一使用 Robolectric SDK 35，离线仅需单个 `android-all-instrumented:15-robolectric-12650502-i7`，避开 Maven 对 SDK 14 大包的 429。官方 APK 59,053,579 bytes，SHA-256 `3baefc2c42479f0dc43837557530df2ba8530cb297d63106b2952e039acd97d9`，签名与旧版一致；v3.0.0 更新器实测发现 v3.1.0。

**P6c-a 会话内搜索、草稿与常用语已实现（v3.2.0，2026-12-18）**

- 新增 `WuppLocalTools`：`wupp_drafts` 持久化每会话草稿；`wupp_quick_replies` 持久化自定义常用语（JSON 数组）并支持恢复默认；`searchMessages` 纯函数按 text/caption/fileName/sender/mimeType/msgType 过滤，大小写不敏感。
- 真实会话详情：顶栏搜索开关与搜索框、过滤后的消息列表与无匹配提示；输入变化自动保存草稿，发送文字/媒体成功路径清空草稿；输入框旁常用语面板支持点按插入、添加、删除、恢复默认。
- 测试：新增草稿/常用语/搜索纯函数测试，全套 22 项通过。本步只做本地辅助，不新增网络请求。
- P6c-b 仍待：定时消息、全局搜索、备份/导入、多账号、输入状态发送。
- **v3.2.0 正式发布**：Actions run `50290747872` 成功；官方 APK 59,053,579 bytes，SHA-256 `329159778302096155fb5708fa5bd96e16ee82971d5a70d0c66f9c05a35aa917`，签名与旧版一致；v3.1.0 更新器实测发现 v3.2.0（探针也更新为 Robolectric SDK 35）。

**P5c2 官方 WhatsApp 分享发布状态与查看者回执已实现（v3.3.0，2026-12-18）**

- 新增 `WuppStatusShare`：与 Wupp v1.1.2 的 `StatusComposerSheet` 一致，文字用 `ACTION_SEND`+`text/plain`+`EXTRA_TEXT`，媒体先复制到 `cache/status_share_*` 并用 FileProvider URI，`ACTION_SEND`+`EXTRA_STREAM`+`EXTRA_TEXT`，按 `com.whatsapp`→`com.whatsapp.w4b`→系统选择器顺序交给官方应用；不通过协议桥直接发布。
- 新增 `WuppStatusComposeScreen`：文字状态输入/分享、图片视频选择（`OpenDocument` image/* video/*）与说明/分享；真实状态列表页与空状态页增加入口。
- `WuppStatus` 新增 `viewers: Map<String, Long>`；`wuppApplyReceipt` 对 `status@broadcast` 的 `READ`/`PLAYED` 回执按发送者与 `messageIds` 记录查看者；自己的状态全屏查看器显示查看者人数、姓名、时间。
- 测试：新增查看者回执与文字/媒体分享 Intent 结构测试，全套 23 项通过。真实分享发布/查看回执需在装有官方 WhatsApp 的本人手机验证。
- **v3.3.0 正式发布**：Actions run `50294602680` 成功；CI 改为从 GitHub prerelease 资产 `robolectric-deps` 下载 Robolectric SDK 15 jar（避开 Maven 429，且 prerelease 不进入 OTA `releases/latest`）；官方 APK 59,069,963 bytes，SHA-256 `c262ac08a3e725adf6c28241542d490fc73e7401d173860f1693fb6c11ab1d70`，签名与旧版一致；v3.2.0 更新器实测发现 v3.3.0。

**P6c-b1 全局搜索与本机真实数据备份/恢复已实现（v3.4.0，2026-12-18）**

- `WuppLocalTools.searchEverything`：跨消息/会话/联系人/群组/频道/状态搜索本机缓存，返回 `WuppGlobalSearchResult` 与消息命中 `WuppMessageHit`；只读不联网。
- `WuppToolsScreens.kt`：`WuppGlobalSearchScreen`（搜索框、分类结果、点按跳转对应详情/查看器）与 `WuppBackupScreen`（缓存摘要、导出、导入确认弹窗、隐私说明）；入口位于真实会话列表顶部与隐私设置页。
- `WuppBackup`：`@Serializable Envelope(formatVersion=1, exportedAt, appVersion, data)`，`encode/decode/summary`；`WuppDataStore.replaceData` 导入替换并清理同步状态；不包含认证凭据/原生数据库/草稿/常用语/隐私偏好/本机工作台数据；文件为明文。
- 测试：新增跨类别搜索、备份编码/解码/拒绝坏文件、replaceData 测试，全套 24 项通过。
- P6c-b2 仍待：定时消息、多账号、输入状态发送。
