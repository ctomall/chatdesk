# ChatDesk × 自有 WhatsApp Rust 桥 · 缺口盘点与接入清单

日期：2026-12-19。基线：ChatDesk 原生 4.42.0（前端视觉基准 v1.0.2）+ 自有桥 `rust/chatdesk-bridge`，上游 `whatsapp-rust` 固定 rev `3aedaaaa5e5bb8e3963ee31d3e0f7930bbe755a0`。

> 本文件只做盘点与设计，不改前端样式。本文中的“Rust 可用”均为对本地 Cargo checkout（`whatsapp-rust` rev `3aedaaa`）公开 API 的只读核对；**没有真机联网验证过的条目都不得写成已验收**。

## 0. 实际工程位置（用户占位符对应的真实路径）

| 角色 | 真实位置 |
|---|---|
| 前端工程（Kotlin + Compose 原生） | `C:\Users\sdkmgj\Documents\deepseek-harness\default-workspace\chatdesk-native\app` |
| 前端视觉基准（v1.0.2 发布于 `chatdesk-prototype`） | `C:\Users\sdkmgj\Documents\deepseek-harness\default-workspace\chatdesk-prototype` |
| Rust 桥接工程（ChatDesk 自有 crate） | `C:\Users\sdkmgj\Documents\deepseek-harness\default-workspace\chatdesk-native\rust\chatdesk-bridge`（`src/lib.rs`，单文件 JNI） |
| 上游协议库源码（核对用） | `C:\Users\sdkmgj\.cargo\git\checkouts\whatsapp-rust-bb461fd7d44a13f6\3aedaaa`（依赖 rev 同上） |
| 本仓库 | `C:\Users\sdkmgj\Documents\deepseek-harness\default-workspace\chatdesk-native` |

## 1. 已接通（现状；35 个 JNI 导出）

| 能力组 | 已实现 | 桥接口 / 事件 |
|---|---|---|
| 连接 / 配对 | 初始化、二维码、手机号配对码、连接/断开/登出、自有 JID | `nativeInit/Connect/RequestPairCode/Disconnect/Shutdown/IsConnected/IsLoggedIn/OwnJid`；`bridge.state/pairing.qr/pairing.code` |
| 收发核心 | 文本；图片、视频、文件、音频发送；已保存消息/历史同步；联系人姓名回填；LID↔PN 映射 | `nativeSendTextMessage/SendImage/SendVideo/SendDocument/SendAudio`；`message.received/sent/contacts.names/identity.mappings/history.progress/chat.history` |
| 附加发送 | 位置、联系人名片、创建投票；表情反应、编辑、撤回、发送失败重发、单条取消/请求安全边界 | `nativeSendLocation/SendContact/SendPoll/SendReaction/EditMessage/RevokeMessage` |
| 回执 | 私聊已读、群聊逐条已读、语音已播放、发送结果 | `nativeMarkRead/MarkGroupRead/MarkPlayed`；`message.receipt` |
| 入站媒体 | 图片、语音、视频、文件、贴纸的按需下载 → 本地路径 → 预览/播放/外部打开/重试 | `nativeMediaAvailable/DownloadImage/DownloadAudio/DownloadDocument/DownloadVideo/DownloadSticker`；`media.downloaded/media.failed` |
| 会话操作 | 归档/取消归档、置顶/取消置顶、静音/取消静音；私聊拉黑/解除拉黑与状态查询 | `nativeChatAction/BlockContact/BlockingState`；`chat.action_result/contact.block_result/contact.block_state` |
| 本人资料 | 推送名称、About 文本更新/清除 | `nativeSetPushName/SetAboutText`；`profile.push_name_result/profile.about_result` |
| 号码核验 | 新建会话时核验显式输入的国际号码是否为 WhatsApp 用户 | `nativeResolvePhone`；`contact.resolved` |
| 本机数据 | 草稿、常用语、本机记录、本机近况、本机通话记录、本机联系人均为本地工作台数据（不是 WhatsApp） | 无网络接口；不要把它们冒充为 WhatsApp 能力 |

已有自动化：90 项 JVM/Robolectric 测试、2 项模拟器设备交互测试（可控测试桥回放，非真实账号网络）。

## 2. 仍显示「未接入 / 暂不支持」的入口（完整清单）

行号对应当前工作树（2026-12-19）。`✱` = 需先确认需求范围（见 §4）。

### 2.1 群组 / 社区

| ID | 前端入口（当前行为） | Rust 侧可用 API（已核对） | 需要补的桥接口 / 事件 | 范围 |
|---|---|---|---|---|
| G1 | 聊天页右上「会话选项 → 更多 → 新建群组」：提示「新建群组尚未接入，未创建群组」；`ChatDeskBridgeVisualChat.kt:775` | `groups().create_group(GroupCreateOptions)` | `nativeCreateGroup(requestId, subject, participantJidsText)` → `group.action_result {action:"create", ok, groupJid, message}` | 清楚，可直接做 |
| G2 | 资料页「群成员与群资料尚未接入」`WhatsAppPeerScreen.kt:143`；群聊目前只显示「群组 · 点击查看资料」 | `groups().fetch_metadata(jid)`, `fetch_overviews`, `list_participating` | `nativeGroupInfo(requestId, groupJid)` → `group.info_result {subject, description, participants:[{jid, phone, name, role/isAdmin}], announce, locked, ephemeral, inviteLink}`；`group.updated` 实时刷新 | 清楚，可直接做 |
| G3 | 资料页「与 <name> 建立群组」`WhatsAppPeerScreen.kt:147`：提示未接入 | `create_group`（把当前联系人作为 participants） | 复用 G1：用当前会话 JID 预填参与者 → `nativeCreateGroup` | 清楚，可直接做 |
| G4 | 资料页「添加到群组」`WhatsAppPeerScreen.kt:148`：提示未接入 | `groups().add_participants(group, participants)`；`fetch_overviews` 选择目标群 | 先 `group.list` → 选择目标群 → `nativeGroupAction(requestId, groupJid, "addParticipants", payload)` | 清楚，可直接做 |
| G5 | 群资料/群管理（改名、描述、公告、成员加入/移除/升管理员/降级/退出、邀请链接、入群审批、申请加入）——当前没有完整 UI，但协议 API 齐全 | `set_subject/set_description/set_announce/set_locked/set_ephemeral/set_membership_approval/set_member_add_mode/...`, `remove_participants/promote_participants/demote_participants/get_invite_link/get_invite_info/join_with_invite_code/leave` | 统一 `nativeGroupAction(requestId, groupJid, action, payload)` + `group.action_result`；事件 `group.updated` | UI 落点需对齐 v1.0.2 原版（不能新增样式） |
| G6 | 群成员点击后的有限资料、群内成员名/头像 | `fetch_metadata` participants、`pictures`；现有 `contact.names` 可复用 | `group.member`/`contact.info` 查询，头像下载见 P8 | 依赖 G2/P8 |

### 2.2 隐私 / 联系人 / 资料

| ID | 前端入口（当前行为） | Rust 侧可用 API（已核对） | 需要补的桥接口 / 事件 | 范围 |
|---|---|---|---|---|
| P1 | 资料页「聊天锁定」`WhatsAppPeerScreen.kt:135`：提示「本机聊天锁尚未接入」 | `chat_actions().lock_chat(jid)` / `unlock_chat(jid)`；事件 `EventKind::LockChatUpdate`；app-state schema `LOCK_CHAT` | 扩展 `nativeChatAction` 的 action：`lock` / `unlock`；前端 `ChatDeskThread` 增加 `locked` 字段、`LockChatUpdate` → `chat.locked` 事件 | 清楚，可直接做 |
| P2 | 聊天菜单「举报」`ChatDeskBridgeVisualChat.kt:772`、资料页「举报」`WhatsAppPeerScreen.kt:155`：目前只 toast | `client.send_spam_report(SpamReportRequest{message_id, message_timestamp, from_jid, group_jid, participant_jid, group_subject, spam_flow, raw_message,...})` | `nativeReportSpam(requestId, chatJid, messageId, senderJid, timestamp, raw?)` → `report.result {requestId, ok, reportId, message}` | 需确认：按“某条消息”举报还是“联系人/群”举报（协议实际需要消息） |
| P3 | 聊天菜单「添加到联系人」`ChatDeskBridgeVisualChat.kt:770`、资料页「添加到联系人」`WhatsAppPeerScreen.kt:131`：提示「系统通讯录写入尚未接入」 | `chat_actions().save_contact(jid, full_name, first_name, save_on_primary_addressbook)`、`remove_contact(jid)`；`EventKind::ContactUpdate` 同步事件 | `nativeSaveContact(requestId, jid, fullName, firstName)` → `contact.action_result`；并监听 `ContactUpdate` 更新 `blocked/saved` 状态 | 需确认：写 WhatsApp 联系人（app-state）还是写 Android 系统通讯录（后者需 `WRITE_CONTACTS` 权限与系统 UI） |
| P4 | 资料页「添加到列表」`WhatsAppPeerScreen.kt:128`、原版菜单「添加到列表」`MenuAndDialogs.kt:88`、设置「管理列表」`SettingsScreens.kt:203`：提示未接入 | `labels().view()`, `create_label(name)`, `add_chat_label(jid,labelId)`, `remove_chat_label`, `delete_label`；事件 `LabelEditUpdate/LabelAssociationUpdate` | `nativeLabelsView(requestId)` → `labels.result {labels:[{id,name,color?}]}`；`nativeLabelAction(requestId, action, chatJid, labelId, name)` → `label.action_result`；接收 `label.updated` | 需确认「列表」= WhatsApp Labels（推荐），不是自建本地标签 |
| P5 | 资料页「通知」`WhatsAppPeerScreen.kt:133`：提示「通知设置尚未接入」 | `chat_actions().mute_chat/unmute_chat` 已有；没有单独“每聊天通知开关”高层 API | 已有 mute/unmute 直接落到资料页这一行（显示静音状态），不需要新 JNI；系统通知权限仍需另做 | 需确认是“每会话静音”还是 Android 系统通知设置 |
| P6 | 资料页「影音内容可见度」`WhatsAppPeerScreen.kt:134`：提示未接入 | **未在 rev 3aedaaa 公开 API / EventKind 中找到 `media visibility` 的高层接口或事件**。不能确认单靠现成 API 可实现 | 若必须做：研究 WhatsApp app-state 的 `media_visibility` 原始 schema 并加低层调用（风险/收益需评估）；否则按 §4 选项处理 | ✱ 需确认（当前无现成协议 API） |
| P7 | 资料页「添加备注」`WhatsAppPeerScreen.kt:129`：提示未接入 | **未在 rev 3aedaaa 公开 API 中找到 contact note/notes 的写入接口** | 不太可能“真接 WhatsApp”；可作为**本机备注**真正落盘并显示在资料页（不冒充 WhatsApp） | ✱ 需确认（本地备注 vs 不做） |
| P8 | 资料页底部「头像为占位。在线状态、个性签名及认证尚未读取」`WhatsAppPeerScreen.kt:157`；列表/聊天头像全部是色块占位 | `pictures().lookup(...)`（头像/缩略图）、`presence().subscribe(jid)`/`unsubscribe`、`presence().set_available/unavailable`、`get_user_info(jid)`（Business/verified 名称等）；事件 `PictureUpdate/Presence/ChatPresence/UserAboutUpdate/ContactUpdated`；`profile().set_profile_picture/remove_profile_picture` | `nativeFetchProfilePicture(requestId,jid,kind)` + `profile.picture_result`（下载本地路径）；`nativeSubscribePresence(jid)` + `presence.updated {jid,state,lastSeen}`；`nativeFetchPeerInfo(requestId,jid)` → `contact.info_result {about, pushName, businessName, verifiedName, ...}`；`nativeSetProfilePicture(path,mime)` → `profile.picture_upload_result` | 清楚的部分可直接做；认证认证名依赖商务资料；隐私范围需确认（仅当前聊天订阅，不批量扫） |
| P9 | 资料页「群成员/群资料」与「共同群组」「拉黑群组」`WhatsAppPeerScreen.kt:143,150`：提示未接入；群组拉黑被 `isPrivateBlockTarget` 拒绝 | 成员：见 G2；共同群组：可用 `fetch_overviews/list_participating` + 元数据 participants 交集推导（无独立 `sharedGroups` API）；群拉黑：`blocking()` 只支持私聊（当前限制） | G2 的 `group.info_result`；共同群组可在 G2 之后做本地推导；群拉黑需要先确认协议是否允许（不建议伪造） | 共同群组清楚；群拉黑需确认 |
| P10 | 群聊/联系人「在线状态、最后上线」与输入中状态 | `presence` + `ChatPresence` 事件；`chatstate().send_composing/send_recording/send_paused`（出站） | `nativeSubscribePresence` + `nativeSendChatState(chatJid,state)`；事件 `presence.updated/chatstate.updated` | 需确认是否只对当前开放会话订阅（隐私/限流） |

### 2.3 消息内互动 / 内容

| ID | 前端入口（当前行为） | Rust 侧可用 API（已核对） | 需要补的桥接口 / 事件 | 范围 |
|---|---|---|---|---|
| M1 | 投票气泡底部 `ChatDeskBridgeVisualChat.kt:999`「投票仅展示问题与选项；本版本暂不支持在 ChatDesk 内投票」；指南 `ChatDeskBridgeGuide.kt:32` | `polls().vote(&PollRef, &[String])`, `vote_raw`, `aggregate_votes`, `decrypt_vote`；要保留投票创建消息的 `messageSecret` | `nativeVotePoll(requestId, chatJid, pollMessageId, senderJid, optionNamesText)` → `poll.vote_result {requestId, ok, message}`；入站 `poll_update` 聚合 → `poll.updated {chatJid, messageId, votes:[{voter,votedOptions}], tallies}`；Rust 需要像 `MEDIA_MESSAGES` 一样保留 poll 原始消息/secret | 清楚，可直接做（需谨慎处理 secret 与测试） |
| M2 | 投票参与/票数（同上） | 同上 + `polls().create()` 的 `CreatedPoll` 有 `poll_ref()` | 前端 `ChatDeskLine` 增加 `pollVotes` / `pollSelectable` / 选择状态；选项可点选，多选按 `selectableCount` 限制 | 清楚，可直接做 |
| M3 | 本机聊天的「语音输入」`ChatScreens.kt:310`：toast「语音输入尚未接入」；本机 câmera 提示 `ChatScreens.kt:317` | 不属于 WhatsApp 协议：Android `SpeechRecognizer` / 系统相机 | 与 Rust 桥无关；若纳入，走 Android 系统能力与权限 | ✱ 需确认是否属于“完全打通”范围 |
| M4 | 指南 `ChatDeskBridgeGuide.kt:52`列出的未支持消息类型：OGG/Opus 原生语音条、视频内置播放器/转码、View Once、消失消息等；`ChatDeskBridgeData.kt:711` 的 `UNSUPPORTED` 占位 | 上游消息结构有 audio/video/contextInfo/viewOnce 等；是否可做取决于解码/播放器；`whatsapp-rust` 可解析 message；没有现成“转码”能力 | 需要逐项：原生 Opus 播放、ExoPlayer/Media3 视频、view-once 显示/销毁、disappearing timer 处理等 | ✱ 其中转码/内置播放器会改前端实现，需确认是否要求本轮包含（不改视觉的前提下可以用系统播放器打开） |
| M5 | 指南未提但协议已有、当前 UI 未接的：引用回复、消息星标、清除/删除聊天、输入状态、已读隐私、链接预览开关、定时/消失消息等 | `chat_actions().star_message/unstar_message/delete_chat/clear_chat`、`SendRequest` 通用发送、`chatstate`、`set_link_previews_disabled`、`set_ephemeral` 等 | 视范围补：`nativeStarMessage` → `star.result`；`nativeDeleteChat/clearChat` 加入 chat action；`nativeSendTextMessage` 可加可选 quotedMessageId；`nativeSendChatState`；等等 | ✱ 需要确认是否必须做（用户当前未标注为「未接入」，但属于“完全打通”） |

### 2.4 附件面板与业务目录

| ID | 前端入口（当前行为） | Rust 侧可用 API（已核对） | 需要补的桥接口 / 事件 | 范围 |
|---|---|---|---|---|
| C1 | 聊天输入栏附件「目录」`ChatDeskBridgeVisualChat.kt:692`：toast「商品目录尚未接入，不会发送示例商品」；设置/工具「目录」`SettingsScreens.kt:360` 也提示未接入 | `business().get_catalog(jid, CatalogOptions)`, `get_collections`, `get_order`；`business().update_profile` 等；**未核对到高层“发送商品卡片”API**（可用通用 `SendRequest` 构造 product message，需要验证） | `nativeCatalogGet(requestId, jid)` → `catalog.result {products:[{id,title,description,price,currency,image?,...}]}`；`nativeCatalogSendProduct(requestId, chatJid, businessJid, productId)`（若通用发送可行）；还有 collections / product detail | ✱ 需确认：只看/发送某个 WhatsApp Business 账号的目录？自己必须是 Business 账号并有商品；没有商品时只能如实空态 |
| C2 | 本机「推广」「常用语」「问候消息」「离开消息」`SettingsScreens.kt` 等 | 这些当前是本机文案/工具，属于本地功能；WhatsApp 自动回复/群发不在协议 API 里 | 不需要桥接口；保持本机（不要用它们冒充 WhatsApp 自动化）；如要“自动回复”是产品新能力 | 明确不要伪造 |

### 2.5 状态 / 更新

| ID | 前端入口（当前行为） | Rust 侧可用 API（已核对） | 需要补的桥接口 / 事件 | 范围 |
|---|---|---|---|---|
| S1 | 工具「更新/本机近况」只有本地近况；指南说「WhatsApp 状态/动态」暂不支持；`CallAndStories.kt:125` 近况仅本机展示 | `status().send_text(text, background_argb, font, recipients, StatusSendOptions)`, `send_image`, `send_video`, `revoke`；入站状态可作为 `status@broadcast` 的 `Messages` 到达（当前桥 `message_kind` 未处理 status 专属字段）；无独立 `StatusUpdate` EventKind | `nativeSendStatusText/SendStatusMedia` + `status.send_result`；入站 `message.received` 扩展 `status@broadcast` → `status.updated`；`nativeStatusRevoke(messageId)`；`status.viewed`（`message.receipt` 在 own status 上） | ✱ 需确认：状态发布走协议还是调起官方 WhatsApp 分享；「更新」页是否改为 WhatsApp 状态（会与现有「本机近况」文案/入口冲突） |
| S2 | 状态查看/点赞/回复/查看者列表：无入口（当前无状态数据） | `status` API；回复/反应可用通用 send（需要验证引用/ reaction 结构）；Wupp v1.1.2 用 `nativeSendStatusReply/Reaction` 实现过 | `nativeSendStatusReply(...)`, `nativeSendStatusReaction(...)`, `nativeStatusViewers(...)`；事件 `status.reacted/updated` | ✱ 与 S1 一并确认范围与 UI 落点 |

### 2.6 通话

| ID | 前端入口（当前行为） | Rust 侧可用 API（已核对） | 需要补的桥接口 / 事件 | 范围 |
|---|---|---|---|---|
| V1 | 聊天页右上摄像头按钮 `ChatDeskBridgeVisualChat.kt:765,767`：toast「WhatsApp 通话尚未接入，不会拨打系统电话」；底部「本机通话」是系统拨号记录 | `client.voip()`：`call(peer)`, `accept(incoming)`, `reject`, `terminate`, `set_muted?`, `set_video_enabled?`, `group_call`, call link 等；事件 `EventKind::IncomingCall/MissedCall/CallEndedElsewhere`；`voip` 模块含媒体与 relay 支持（whatsapp-rust 需要相应 features/transport） | `nativeCallStart(requestId, chatJid, video)`、`nativeCallAccept/Reject/Terminate`、`nativeSetCallMute/Video` → `call.incoming/call.state/call.ended`；Kotlin 还需前台服务、音频/视频采集与播放、Telecom/通知、权限（麦克风/相机/蓝牙/音频焦点） | ✱ **必须确认**：完整语音+视频实时通话是一个独立的硬工程（且只能真机/真账号验证），工作量远大于其余条目；是否本期做、是否只做信令/通话记录、是否允许新增通话界面 |

## 3. 需要新增 / 补齐的桥接口（按批次）

### 批 1（不用等范围确认，先做）
1. `nativeChatAction`：`lock` / `unlock`（已有 `chat_actions().lock_chat/unlock_chat`）；`chat.action_result` 复用；新增 `chat.locked` 事件（`LockChatUpdate`）与 `ChatDeskThread.locked`。
2. `nativeVotePoll(requestId, chatJid, messageId, creatorJid, optionsText)` + `poll.vote_result` + `poll.updated` 聚合事件；Rust 端保留 poll message secret；Kotlin `ChatDeskLine` 增加票数/自己的投票。
3. `nativeReportSpam(requestId, chatJid, messageId, senderJid, timestampMs, groupJid?)` + `report.result`；前端聊天/资料「举报」接上（选择消息场景需要确认，先支持最新一条收到的消息为举报对象）。
4. `nativeLabelsView` + `nativeLabelAction`（`view/create/addChat/removeChat/delete`），事件 `labels.result`/`label.action_result`/`label.updated`；接资料页「添加到列表」与设置「管理列表」。
5. `nativeSaveContact`（+ `removeContact`）→ `contact.action_result`；接「添加到联系人」（WhatsApp app-state）。
6. `nativeFetchProfilePicture`、`nativeSubscribePresence`、`nativeFetchPeerInfo`、`nativeSendChatState` + 对应事件；接真实头像、在线/签名/认证、输入状态。
7. `nativeGroupInfo`、`nativeCreateGroup`、`nativeGroupAction`（add/remove/promote/demote/leave/subject/description/announce/locked/inviteLink/...）+ `group.info_result` / `group.action_result` / `group.updated`；接群资料/成员/建群/加群/退群等。
8. `nativeStarMessage`/`nativeUnstarMessage`、`nativeDeleteChat`/`nativeClearChat`（复用既有 chat_actions）以及可选引用回复参数（`quotedMessageId`）。
9. 事件补全：`GroupUpdate`、`LabelEditUpdate`、`LabelAssociationUpdate`、`LockChatUpdate`、`StarUpdate`、`DeleteChatUpdate`、`ClearChatUpdate`、`Presence`、`ChatPresence`、`PictureUpdate`、`UserAboutUpdate`、`ContactUpdate`。

### 批 2（按确认结果）
- 状态：`nativeSendStatusText/SendStatusMedia/StatusRevoke`，入站 `status@broadcast` 归一化为 `status.updated`，`status.viewed` 事件；回复/反应用通用发送构造（需先做最小验证）。
- 通话：`nativeCall*` + Kotlin 通话管线（仅当用户确认）。
- 业务目录：`nativeCatalogGet/Collections/GetOrder` + 商品发送（验证通用发送）；仅当用户确认并具备 Business 目录。
- 没有协议 API 的条目：`添加备注` → 本机真备注或不做；`影音内容可见度` → 继续研究 app-state 或不做；`语音输入` → Android SpeechRecognizer（如纳入）。

## 4. 必须先由用户确认的范围（否则不应擅自开工或假装接通）

| 编号 | 问题 | 选项 / 建议 |
|---|---|---|
| Q1 | **VoIP 语音/视频通话**做到什么程度？ | A 推荐：先不做实时媒体，仅保留入口并等单独立项；B 只做信令/通话记录；C 完整语音+视频通话（独立大工程，必须真机验证）。原按钮位置不能改。 |
| Q2 | **WhatsApp 状态/动态**的范围与落点？ | A 协议直接发布+查看+回复/反应，并在「更新」页替换本机近况入口；B 只在 ChatDesk 查看/回复，发布仍分享给官方 WhatsApp；C 仅查看。注意现有「更新」页是「本机近况」，直接替换涉及文案/入口改动。 |
| Q3 | **没有现成协议 API 的「添加备注」「影音内容可见度」**怎么处理？ | A 推荐：做成真正的本机功能并明确标注（不冒充 WhatsApp）；B 保持明确不支持提示；C 要求继续研究 WhatsApp app-state 原始 schema 后再做。 |
| Q4 | **目录 / 商业能力**是否纳入？ | A 只读取并展示某个 Business 账号的目录；B 还要在聊天里发送商品卡片；C 本轮不做。需要用户本人账号是 WhatsApp Business 且有目录数据。 |
| Q5 | **「添加到联系人」的目标**？ | A 推荐：WhatsApp app-state `save_contact`（协议联系人）；B 同时写 Android 系统通讯录（要 `WRITE_CONTACTS` 权限与系统确认）；C 只做系统通讯录。 |
| Q6 | **未标注但协议可做的能力**是否要在本轮纳入？包括引用回复、消息星标、清空/删除聊天、输入状态、已读隐私开关、消失消息、链接预览开关等。 | A 推荐：纳入“完全打通”清单，按协议能力逐项；B 只做目前显示「未接入」的条目，其余另列。 |
| Q7 | **语音输入**（本机聊天里的 toast）是否要接 Android SpeechRecognizer？它不属于 WhatsApp 协议。 | A 纳入；B 不在本轮（推荐先专注协议桥）。 |

**未确认前的默认做法**：只推进 §3 批 1 中标注“清楚”的条目（不改视觉与文案布局，新增的只是原入口背后的真实执行与状态展示）；Q1–Q7 涉及的实现不会提前硬塞；不会为任何未确认项编造假成功或假按钮。

## 5. 推进顺序（建议）

1. **批 1a**：chat lock、举报、投票（+票数）——小接口闭环，先验证新增 JNI/事件/前端接入模式。
2. **批 1b**：群组资料/成员、建群/加群/群管理；标签/列表；保存联系人；头像/在线/签名；star/clear/delete/quote 等按 Q6。
3. **批 1c**：事件补全与全部新增入口的集成测试（不可用测试桥回放冒充真实账号网络验证）。
4. **批 2**：按 Q1–Q7 的答复做状态、通话、目录、无协议 API 项。
5. 全部完成后：双 ABI 构建、签名校验、设备证据、验看 APK，更新 `V102_PREVIEW_DELIVERY.md` 与功能清单；每批不擅自发正式版本。

---
范围确认后，本文件会随实施更新状态（未接入 → 已接通 / 仅本机 / 不做）。

## 6. 范围确认结果（2026-12-19）

| 问题 | 用户确认 |
|---|---|
| Q1 VoIP | 本轮先不做实时通话，单独立项；原通话入口位置不变，仍明确未接入 |
| Q2 状态/动态 | 协议直连：查看/回复/反应 + 自己发布；「更新」页用于 WhatsApp 状态，现有本机近况入口挪到工具 |
| Q3 无协议 API 的备注/可见度 | 做成真正的本机功能，并明确标注非 WhatsApp（不冒充协议写入） |
| Q4 目录 | 本轮暂不做 |
| Q5 添加到联系人 | 写 WhatsApp 联系人（app-state `save_contact`），不写 Android 系统通讯录 |
| Q6 其他协议能力 | 全部纳入「完全打通」清单：引用回复、星标、清空/删除聊天、输入状态、已读隐私、消失消息、链接预览等 |
| Q7 语音输入 | 本轮不做，专注协议桥 |

## 7. 实施进展

### 已完成（2026-12-19，提交 `33eee35`）

- **聊天锁定**：`nativeChatAction` 增加 `lock` / `unlock`；监听 `LockChatUpdate` → `chat.lock_updated`；`ChatDeskThread.locked`；资料页「聊天锁定」行据真实状态切换（`未锁定 → 取消聊天锁定`），成功回执才改本机。
- **举报**：新增 `nativeReportSpam(requestId, chatJid, messageId, senderJid, timestampMillis, flow)` → `report.result`；调用 `client.send_spam_report(SpamReportRequest)`（MessageMenu / ContactInfo / GroupInfoReport 等 flow）。聊天菜单与资料页「举报」改用当前会话最新一条入站消息提交；没有入站消息时明确提示，不伪造成功。
- **添加到联系人**：新增 `nativeSaveContact(requestId, jid, fullName, firstName)` → `contact.action_result`；调用 `chat_actions().save_contact(...)`（WhatsApp app-state）。聊天菜单与资料页入口接通；仅接受 `@s.whatsapp.net`，LID-only 明确提示需等待号码映射。
- 桥接端口 `ChatBridgePort` / `ChatBridgeNativeBridge` / contract 解析 / Manager 事件处理同步更新；新增集成测试覆盖「锁定等待成功回执 → 成功 → 远端 unlock 事件」「举报发起参数」「保存 WhatsApp 联系人」「LID 不外发」。单元测试 **91 项通过（原 90 + 新增 1）**，debug 构建成功；x86_64 与 arm64-v8a 桥库重新编译并写入 jniLibs。

### 后续版本新增（v4.43.0）

- **投票与票数（M1/M2）已完成**：`nativeVotePoll`；Rust 内存保存 poll creation 元数据与 message secret（收到与自己创建都保存）；入站 `poll_update_message` 解密并 `aggregate_votes` → `poll.updated`；`poll.vote_result` 成功回执；`ChatDeskLine.pollVoteCounts/pollMyVotes`；气泡选项可点（单选直接投，多选弹选择框，显示票数/已选/自己的票）；发送中防重复。
- 本批与前面的聊天锁定/举报/保存联系人一起作为 **v4.43.0** 发布（versionCode 4043000，92 项单元测试通过，含 1 次 run 的投票集成回放）；发布方式与 4.42.0 相同：GitHub Release + 在线更新。

  **发布后核对（2026-12-19）**：GitHub Actions run `50474587690` attempt 1 成功；GitHub Release `v4.43.0` 非草稿、非预发布，资产 `chatdesk-v4.43.0.apk` 58,225,006 bytes、SHA-256 `601557a171179035a7ae5f1e800e10159777f82904bd4ea465ada7806b99f0ad`（与 update.json 一致），V3 签名证书与旧版一致。模拟器 4.42.0 正式版工具页实际发现「发现新版本 v4.43.0」；随后用线上 4.43.0 APK 覆盖安装成功（versionCode 4043000）。截图与层级：`docs/evidence/v4.43.0-release/01-update-found.png|xml`。

### 下一步（按序）

1. 群组（G1–G6）与标签（P4）、头像/在线/签名（P8）、presence/chatstate（P10）。
2. 其他协议能力（Q6）：引用回复、星标、清空/删除聊天、已读隐私/消失消息/链接预览等。
3. 状态/动态（S1/S2，协议直连）；备注/媒体可见度本机功能（P6/P7）。
4. 剩余测试、设备证据与验看版。

### v4.44.0 进展（2026-12-19）

- **群组 G1–G4 已接通**：`nativeGroupInfo`（群资料/成员/角色/描述/锁定/公告）→ `group.info_result`；`nativeGroupList` → `group.list_result`；`nativeCreateGroup`；`nativeGroupAction`（add/remove/promote/demote/leave/announce/locked/invitelink）→ `group.action_result`；`GroupUpdate` → `group.changed`。
- 资料页群聊：自动读取并显示群资料、群成员清单（群主/管理员标识）、群邀请链接、退出群组确认；「添加到群组」选择群列表后调用 add；「与 X 建立群组」预填参与者；聊天菜单「新建群组」走真实建群对话框。
- 单元测试 **93 项通过**（新增群组集成回放：群资料/成员、群列表、移除成员、建群、群变更刷新）；双 ABI 重编并随 **v4.44.0 / 4044000** 发布（GitHub Release + 在线更新）。
- 底层已备但下一批继续：群成员管理 UI（移除/升降管理员/公告/锁定开关）、labels、头像/在线/签名、chatstate、状态、其他协议能力。

  **v4.44.0 发布后核对（2026-12-19）**：GitHub Actions run `50475745808` attempt 1 成功；GitHub Release `v4.44.0` 非草稿、非预发布，资产 `chatdesk-v4.44.0.apk` 59,762,670 bytes、SHA-256 `4f4a41b69688ebc464a30aa5f7a225300633d979c0814368e2af546f3f8bb47c`（与 update.json 一致），V3 签名证书与旧版一致。模拟器 4.43.0 正式版工具页实际发现「发现新版本 v4.44.0」；随后用线上 4.44.0 APK 覆盖安装成功（versionCode 4044000）。证据：`docs/evidence/v4.44.0-release/01-update-found.png|xml`。

### v4.45.0 进展（2026-12-19）

- **联系资料/在线/输入状态已接通**：`nativeFetchPeerInfo` → `contact.info_result`（About、Business、认证商家名、用户名、pictureId）；`nativeSubscribePresence` → `contact.presence`（在线/离线/最后上线）；入站 `contact.about_updated`、`contact.picture_changed`、`chat.presence`；`nativeSendChatState`（composing/recording/paused），聊天输入框按 2.5 秒节流发送 composing。
- 资料页私聊会读取并显示真实签名、企业认证与在线状态；底部「在线状态、个性签名及认证尚未读取」文案已移除。单元测试 **94 项通过**；双 ABI 桥库随 **v4.45.0 / 4045000** 发布（GitHub Release + 在线更新）。
- **仍为占位**：头像图片未下载显示（仅 pictureId/更新信号）。labels、聊天状态 UI 的正在输入展示、备注/可见度本机功能、状态/动态、引用/星标/清空删除、群成员管理独立 UI 等仍待后续版本。

  **v4.45.0 发布后核对（2026-12-19）**：GitHub Actions run `50476801277` attempt 1 成功；GitHub Release `v4.45.0` 非草稿、非预发布，资产 `chatdesk-v4.45.0.apk` 60,023,410 bytes、SHA-256 `babc004a0058ccae0056dea51e19471edd0c13cf7b9b2bcc692a8d8fe72239f1`（与 update.json 一致），V3 签名证书与旧版一致。模拟器 4.44.0 正式版工具页实际发现「发现新版本 v4.45.0」；随后用线上 4.45.0 APK 覆盖安装成功（versionCode 4045000）。证据：`docs/evidence/v4.45.0-release/01-update-found.png|xml`。

### v4.46.0 进展（2026-12-19）

- **标签/列表 P4 已接通**：`nativeLabelsView` + `nativeLabelAction`（add/remove/create/delete）→ `labels.result` / `label.action_result` / `labels.changed`。资料页「添加到列表」打开真实 WhatsApp 列表对话框，可勾选/取消/新建；`LabelEditUpdate`/`LabelAssociationUpdate` 自动刷新。
- **本机备注 P7**：按用户确认做成本机真功能，`ChatDeskBridgeCache.localNotes` 持久化；资料页「添加备注」编辑保存并标明不写入 WhatsApp。
- **本机影音可见度 P6**：按用户确认做成本机 per-chat 偏好 `mediaVisibility`；关闭后图片/贴纸/视频/语音气泡显示隐藏提示，不删除文件。
- **通知行**：接入真实 `mute` / `unmute` 聊天动作，不再是未接入提示。
- 单元测试 **95 项通过**；双 ABI 桥库随 **v4.46.0 / 4046000** 发布。
- 仍待做：真实头像下载显示、设置页 labels 列表管理页、状态/动态、引用回复/星标/清空删除、群成员管理独立 UI、输入中状态展示；VoIP 单独立项；目录、语音输入本轮不做。

  **v4.46.0 发布后核对（2026-12-19）**：GitHub Actions run `50477694374` attempt 1 成功；GitHub Release `v4.46.0` 非草稿、非预发布，资产 `chatdesk-v4.46.0.apk` 60,073,070 bytes、SHA-256 `148aafd9bfa458f775c1a8247e1672cea4ef61448b8280a978b77f2939652bf2`（与 update.json 一致），V3 签名证书与旧版一致。模拟器 4.45.0 正式版工具页实际发现「发现新版本 v4.46.0」；随后用线上 4.46.0 APK 覆盖安装成功（versionCode 4046000）。证据：`docs/evidence/v4.46.0-release/01-update-found.png|xml`。

### v4.47.0 进展（2026-12-19）

- **消息星标**：`nativeStarMessage` → `chat_actions().star_message/unstar_message`；`star.result` + `message.starred`（StarUpdate）；`ChatDeskLine.starred`；消息操作对话框新增「标星 / 取消星标」，等待回执才更新。
- **清空/删除聊天**：`nativeChatAction` 增加 `clear` / `delete`；「会话选项 → 更多」新增「清空聊天记录」「删除聊天」并带确认框；成功回执后清空本机消息缓存（保留会话）或删除本机会话+消息缓存。
- 单元测试 **96 项通过**；双 ABI 桥库随 **v4.47.0 / 4047000** 发布。
- 未做：引用回复、状态/动态、已读隐私/消失消息/链接预览、群成员管理独立 UI、头像下载显示、输入中状态展示等。

  **v4.47.0 发布后核对（2026-12-19）**：GitHub Actions run `50478839051` attempt 1 成功；GitHub Release `v4.47.0` 非草稿、非预发布，资产 `chatdesk-v4.47.0.apk` 60,146,930 bytes、SHA-256 `7cc4c8d20ed84d02592428546392df5b0ae92ecb2157c663876d32783d6f736b`（与 update.json 一致），V3 签名证书与旧版一致。模拟器 4.46.0 正式版工具页实际发现「发现新版本 v4.47.0」；随后用线上 4.47.0 APK 覆盖安装成功（versionCode 4047000）。证据：`docs/evidence/v4.47.0-release/01-update-found.png|xml`。

### v4.48.0 进展（2026-12-19）

- 复用已有 `nativeGroupAction` 把群成员管理与群设置开关落到资料页：成员行可点按打开操作框（设为管理员/取消管理员/移出群组 → promote/demote/remove）；新增「仅管理员可发言」→ announce、 「仅管理员可编辑群资料」→ locked 状态行，成功回执后自动重读群资料。
- 未新增 JNI（仍 48 个）；单元回归 **96 项通过**；随 **v4.48.0 / 4048000** 发布。
- 状态/动态、引用回复、已读隐私/消失消息/链接预览、真实头像下载、输入中展示等仍待做。

  **v4.48.0 发布后核对（2026-12-19）**：GitHub Actions run `50479682090` attempt 1 成功；GitHub Release `v4.48.0` 非草稿、非预发布，资产 `chatdesk-v4.48.0.apk` 60,146,926 bytes、SHA-256 `9dc55bcfc1f73c4e56cb006805aeadd5bcc3c9f0957e2f7a7c8dbd7b9e65c2d8`（与 update.json 一致），V3 签名证书与旧版一致。模拟器 4.47.0 正式版工具页实际发现「发现新版本 v4.48.0」；随后用线上 4.48.0 APK 覆盖安装成功（versionCode 4048000）。证据：`docs/evidence/v4.48.0-release/01-update-found.png|xml`。

### v4.49.0 进展（2026-12-19）

- **引用回复（文本）已接通**：桥保留最近 300 条近期消息原文与发送者；`nativeSendTextQuoted` 用 `build_quote_context_with_info` 生成 `ContextInfo` 写入 `ExtendedTextMessage.context_info` 后发送。消息操作新增「引用回复」、输入栏上方引用条与取消、本机气泡引用摘要；`ChatDeskLine.quotedId/quotedText`。
- JNI 导出 **49 个**；单元测试 **97 项通过**；双 ABI 桥库随 **v4.49.0 / 4049000** 发布。
- 限制：仅文本引用；入站引用上下文尚未解析展示；原文只保留近 300 条。
- 状态/动态仍因 status 受众 recipient 列表解析待做；已读隐私/消失消息/链接预览、真实头像下载、输入中展示等待做。

  **v4.49.0 发布后核对（2026-12-19）**：GitHub Actions run `50480680193` attempt 1 成功；GitHub Release `v4.49.0` 非草稿、非预发布，资产 `chatdesk-v4.49.0.apk` 60,197,742 bytes、SHA-256 `9762a0fb076b511edd36f93752d225fa2b0c63745b42e86819021dc2d4390209`（与 update.json 一致），V3 签名证书与旧版一致。模拟器 4.48.0 正式版工具页实际发现「发现新版本 v4.49.0」；随后用线上 4.49.0 APK 覆盖安装成功（versionCode 4049000）。证据：`docs/evidence/v4.49.0-release/01-update-found.png|xml`。

### v4.50.0 进展（2026-12-19）

- **修复** `nativeLabelAction` 对 create/delete 强制解析空 chatJid 导致新建/删除列表失败的 bug；`add/remove` 才要求真实会话 JID。
- 设置页「管理列表」改为真实 WhatsApp Labels 展示（进入自动读取、刷新、逐项删除并等待回执、未连接如实提示），不再显示未接入占位。
- 聊天头部根据入站 `chat.presence` 显示「对方正在输入… / 正在录音…」；无事件时仍显示原连接状态。
- labels 测试扩展 create/delete 调用形状与刷新；单元回归 **97 项通过**；双 ABI 桥库随 **v4.50.0 / 4050000** 发布。
- 未做：状态/动态（受众 recipient 解析）、已读隐私/消失消息/链接预览、真实头像下载、入站引用解析等。

  **v4.50.0 发布后核对（2026-12-19）**：GitHub Actions run `50481889570` attempt 1 成功；GitHub Release `v4.50.0` 非草稿、非预发布，资产 `chatdesk-v4.50.0.apk` 60,198,770 bytes、SHA-256 `48537ee738b69970f172a29555f5c2814b28c4b6794d8a20daad16d28b4edbbf`（与 update.json 一致），V3 签名证书与旧版一致。模拟器 4.49.0 正式版工具页实际发现「发现新版本 v4.50.0」；随后用线上 4.50.0 APK 覆盖安装成功（versionCode 4050000）。证据：`docs/evidence/v4.50.0-release/01-update-found.png|xml`。

### v4.51.0 进展（2026-12-19）

- **入站引用上下文解析**：Rust 实时 `message.received` 与历史 `chat.history` 用 `MessageExt::context_info()` 读取 `stanza_id` / `quoted_message.text_content()`，payload 新增 `quotedId`、`quotedText`；Kotlin `ChatDeskIncomingMessage` 与 ingest 写入 `ChatDeskLine.quotedId/quotedText`，入站气泡同样显示引用摘要框。
- 无新增 JNI（仍 49 个）；单元测试 **97 项通过**；双 ABI 桥库随 **v4.51.0 / 4051000** 发布。
- 媒体引用的摘要文本暂空；状态/动态、已读隐私/消失消息/链接预览、真实头像下载仍待做。

  **v4.51.0 发布后核对（2026-12-19）**：GitHub Actions run `50483129601` attempt 1 成功；GitHub Release `v4.51.0` 非草稿、非预发布，资产 `chatdesk-v4.51.0.apk` 60,213,742 bytes、SHA-256 `5038dd0430e81e5cac0252803b395572ff7c0ff5af11b791d6e9253751df214e`（与 update.json 一致），V3 签名证书与旧版一致。模拟器 4.50.0 正式版工具页实际发现「发现新版本 v4.51.0」；随后用线上 4.51.0 APK 覆盖安装成功（versionCode 4051000）。证据：`docs/evidence/v4.51.0-release/01-update-found.png|xml`。

### v4.52.0 进展（2026-12-19）

- **真实 WhatsApp 隐私设置读写已接通**：`nativeFetchPrivacy` → `fetch_privacy_settings()` → `privacy.result`（ReadReceipts、Online、Last、Profile、Status、GroupAdd）；`nativeSetPrivacy` → `set_privacy_setting()` → `privacy.set_result`。
- 设置页「隐私」新增「WhatsApp 隐私（真实账号设置）」：已读回执开关（all/none）、显示在线状态开关（all/match_last_seen）、其余只读展示的可见范围、刷新；原「本机偏好」保留并标明不写 WhatsApp。
- JNI 导出 **51 个**；单元回归 **98 项通过**；双 ABI 桥库随 **v4.52.0 / 4052000** 发布。
- 未做：Last/Profile/Status/GroupAdd 编辑 UI、链接预览开关、消失消息（默认/群组）、状态/动态、真实头像下载等。

  **v4.52.0 发布后核对（2026-12-19）**：GitHub Actions run `50484003713` attempt 1 成功；GitHub Release `v4.52.0` 非草稿、非预发布，资产 `chatdesk-v4.52.0.apk` 60,356,082 bytes、SHA-256 `5e0fadc37b92018d32db2067f61e551f908e1d09ca0722fb6c36426ede5c32b5`（与 update.json 一致），V3 签名证书与旧版一致。模拟器 4.51.0 正式版（等待更新检查完成后）工具页实际发现「发现新版本 v4.52.0」；随后用线上 4.52.0 APK 覆盖安装成功（versionCode 4052000）。证据：`docs/evidence/v4.52.0-release/01-update-found.png|xml`。

### v4.53.0 进展（2026-12-19）

- **消失消息**：`nativeSetEphemeral` → 群组 `groups().set_ephemeral` / 私聊 `set_chat_disappearing_timer`；`nativeSetDefaultEphemeral` → `set_default_disappearing_mode`。资料页新增「消失消息」行（关闭/24h/7天/90天），设置页真实隐私区新增「新聊天默认消失消息」；成功回执才记录确认值，失败不覆盖。
- **链接预览**：`nativeSetLinkPreviews` → `app_state_settings().set_link_previews_disabled`；设置页开关，上游无 getter，初始如实显示「上游无读取接口 · 切换即提交」，成功后显示确认状态。
- JNI 导出 **54 个**；单元回归 **99 项通过**；双 ABI 桥库随 **v4.53.0 / 4053000** 发布。
- 未做：Profile/Status/Last/GroupAdd 编辑 UI、状态/动态（受众 recipient 列表）、真实头像下载、媒体引用摘要等。

  **v4.53.0 发布后核对（2026-12-19）**：GitHub Actions run `50485351250` attempt 1 成功；GitHub Release `v4.53.0` 非草稿、非预发布，资产 `chatdesk-v4.53.0.apk` 60,444,786 bytes、SHA-256 `16ec8a103f1d2ca59e073928a588f256bfb44274a2ee16e79a46afc55b2a250f`（与 update.json 一致），V3 签名证书与旧版一致。模拟器 4.52.0 正式版（等待更新检查完成后）工具页实际发现「发现新版本 v4.53.0」；随后用线上 4.53.0 APK 覆盖安装成功（versionCode 4053000）。证据：`docs/evidence/v4.53.0-release/01-update-found.png|xml`。

### v4.54.0 进展（2026-12-19）

- 隐私设置编辑 UI 补全：设置页「WhatsApp 隐私（真实账号设置）」新增四个可点按项：最后上线时间 `last`、头像可见范围 `profile`、个人简介可见范围 `status`、谁可以拉我入群 `groupadd`；选项 all/contacts/contact_blacklist/none，当前值打 ✓；复用 `nativeFetchPrivacy` / `nativeSetPrivacy` 与 Manager `setPrivacy`，成功回执后自动重读。
- contact_blacklist 的除外名单编辑 UI 暂未提供（有说明）。无新增 JNI（仍 54 个）；单元回归 **99 项通过**；随 **v4.54.0 / 4054000** 发布（本轮无 Rust 改动，桥库沿用 v4.53.0）。
- 未做：状态/动态（status 受众 recipient 列表）、真实头像下载、媒体引用摘要等。

  **v4.54.0 发布后核对（2026-12-19）**：GitHub Actions run `50486357730` attempt 1 成功；GitHub Release `v4.54.0` 非草稿、非预发布，资产 `chatdesk-v4.54.0.apk` 60,461,170 bytes、SHA-256 `6f0d3b10e55a824f9eeb949ba67352380c69579abb3a96d7f34285d492e99f8a`（与 update.json 一致），V3 签名证书与旧版一致。模拟器 4.53.0 正式版（等待更新检查完成后）工具页实际发现「发现新版本 v4.54.0」；随后用线上 4.54.0 APK 覆盖安装成功（versionCode 4054000）。证据：`docs/evidence/v4.54.0-release/01-update-found.png|xml`。

### v4.55.0 进展（2026-12-19）

- **真实头像查询/下载显示**：`nativeFetchAvatar` → `pictures().lookup(ProfilePictureRequest(Contact/Group, Preview))` → `avatar.result`（found/not_found/not_authorized/unchanged/error）；Manager 下载 URL 到 `filesDir/avatars/`，资料页 104dp 圆形头像显示真实图片，缺失/不可见/失败保留字母占位。聊天列表/聊天头头像仍为占位。
- **媒体引用摘要**：`quote_fields()` 在引用文本为空时按被引用消息类型生成 `[图片]/[视频]/[语音]/[文件]/[贴纸]/[位置]/[联系人]/[投票]/[消息]`，实时与历史同步都生效。
- JNI 导出 **55 个**；单元回归 **100 项通过**；双 ABI 桥库随 **v4.55.0 / 4055000** 发布。
- 真实头像下载成功路径未在真机/真实账号验证（测试仅覆盖未找到/不可见/错误不产生假头像）；状态/动态、contact_blacklist 名单编辑仍待做。

  **v4.55.0 发布后核对（2026-12-19）**：GitHub Actions run `50487425178` attempt 1 成功；GitHub Release `v4.55.0` 非草稿、非预发布，资产 `chatdesk-v4.55.0.apk` 60,544,370 bytes、SHA-256 `2ee7af1d19e7eec7c491c4051a68a437448e85b50e5f6b4a2415091ff3dffcaf`（与 update.json 一致），V3 签名证书与旧版一致。模拟器 4.54.0 正式版（等待更新检查完成后）工具页实际发现「发现新版本 v4.55.0」；随后用线上 4.55.0 APK 覆盖安装成功（versionCode 4055000）。证据：`docs/evidence/v4.55.0-release/01-update-found.png|xml`。

### v4.56.0 进展（2026-12-19）

- **WhatsApp 状态（一）：接收/查看/已看回执/表情回应/私聊回复**。桥在 on_message 中将 `status@broadcast` 独立为 `status.received`（不再建普通聊天线程），并缓存状态媒体到 MEDIA_MESSAGES；Kotlin `statusUpdates` 保存最近 100 条；更新页新增「WhatsApp 状态」卡片区（原「本机近况」保留在下方并标注仅本机）。
- 新 JNI `nativeMarkStatusViewed` → `client.mark_as_read(status@broadcast, Some(author), [id])` → `status.view_result`；成功回执后才记已看。状态表情经已有 `send_reaction_raw(status@broadcast, participant=author)`；回复状态以普通 WhatsApp 私聊发给作者（UI 明确说明非引用）。
- JNI 导出 **56 个**；单元回归 **101 项通过**；双 ABI 桥库随 **v4.56.0 / 4056000** 发布。
- 未做：状态发布（status 隐私受众 recipient 列表解析）、状态媒体查看/下载、本机近况从更新页搬走、状态过期清理、未读计数。

  **v4.56.0 发布后核对（2026-12-19）**：GitHub Actions run `50488408151` attempt 1 成功；GitHub Release `v4.56.0` 非草稿、非预发布，资产 `chatdesk-v4.56.0.apk` 60,558,194 bytes、SHA-256 `e302ccd5b24bc232cd5b572f50310fd876a007064847e81c470b9da34eda4671`（与 update.json 一致），V3 签名证书与旧版一致。模拟器 4.55.0 正式版（等待更新检查完成后）工具页实际发现「发现新版本 v4.56.0」；随后用线上 4.56.0 APK 覆盖安装成功（versionCode 4056000）。证据：`docs/evidence/v4.56.0-release/01-update-found.png|xml`。

### v4.57.0 进展（2026-12-19）

- **修复状态页可达性**：工具页新增「状态与动态」分组：「WhatsApp 状态」→ 打开更新页（TabId.Updates 此前无入口）；「本机近况（非 WhatsApp）」→ 原发布面板；本机近况卡片（若有）直接展示在工具页分组下，点按打开原 StoryViewer。
- **更新页只放 WhatsApp 状态**：移除原本机近况发布入口/卡片/说明；顶部标题「WhatsApp 状态」；在 WhatsApp 状态区下补充真实使用说明。
- 本轮仅 `TabScreens.kt` UI 改动，无 JNI/Rust 改动（仍 56 JNI，桥库沿用 v4.56.0）；单元回归 **101 项通过**；随 **v4.57.0 / 4057000** 发布。
- 未做：状态发布、状态媒体查看/下载、状态过期清理与未读计数；contact_blacklist 名单编辑（上游无读取接口）。

  **v4.57.0 发布后核对（2026-12-19）**：GitHub Actions run `50489168140` attempt 1 成功；GitHub Release `v4.57.0` 非草稿、非预发布，资产 `chatdesk-v4.57.0.apk` 60,558,194 bytes、SHA-256 `393a5e24729ac953d165f704fe7e5a01f381f2e034d0eb154ff9289f113c4614`（与 update.json 一致），V3 签名证书与旧版一致。模拟器 4.56.0 正式版（等待更新检查完成后）工具页实际发现「发现新版本 v4.57.0」；随后用线上 4.57.0 APK 覆盖安装成功（versionCode 4057000）。证据：`docs/evidence/v4.57.0-release/01-update-found.png|xml`。

### v4.58.0 进展（2026-12-19）

- **WhatsApp 文本状态发布**：新 JNI `nativeSendStatusText(requestId, text, backgroundArgb, recipientsText)` → `client.status().send_text(&text, background, FontType::SYSTEM, &recipients, StatusSendOptions::default())` → `status.sent`；文字为空/接收人为空直接拒绝并提示不会自动全体发送。
- 更新页右上 + 打开「发布 WhatsApp 状态」：状态文字 + 从本机已同步私聊会话逐项勾选接收人（明示受众为显式选择，不猜受众）；等待 WhatsApp 回执期间禁用重复提交；成功回执后把自己发布的状态卡片加入列表顶部。
- JNI 导出 **57 个**；单元回归 **102 项通过**；双 ABI 桥库随 **v4.58.0 / 4058000** 发布。
- 限制：仅文本状态；接收人只能从本机已同步会话选择（不含未同步通讯录）；服务端是否接受取决于真实账号隐私设置，仍无真实账号验收。未做：状态媒体查看/下载、过期清理、未读计数、contact_blacklist 名单编辑。

  **v4.58.0 发布后核对（2026-12-19）**：GitHub Actions run `50490287292` attempt 1 成功；GitHub Release `v4.58.0` 非草稿、非预发布，资产 `chatdesk-v4.58.0.apk` 61,823,986 bytes、SHA-256 `c7600210f12da295ff6c8c0358c0d3a15cfe9db3a83296f42303177f18ab30c7`（与 update.json 一致），V3 签名证书与旧版一致。模拟器 4.57.0 正式版（等待更新检查完成后）工具页实际发现「发现新版本 v4.58.0」；随后用线上 4.58.0 APK 覆盖安装成功（versionCode 4058000）。证据：`docs/evidence/v4.58.0-release/01-update-found.png|xml`。

### v4.59.0 进展（2026-12-19）

- **状态媒体下载与图片显示**：`manager.downloadStatusMedia(status)` → `chatPort.download("status@broadcast", id, type, out)` → Rust 已缓存的状态媒体（MEDIA_MESSAGES）→ 保存至 `filesDir/chatdesk_media/status_*`。状态详情对话框：图片/贴纸已下载则解码并以圆角 Image 显示；视频/语音显示已下载到本机的文件名；下载按钮/下载中态/失败提示完整。Manager 新增 `statusMediaPaths`、`pendingStatusMedia`，账号切换清空。
- 无新增 JNI（仍 57 个）、无 Rust 改动（桥库沿用 v4.58.0）；单元回归 **103 项通过**；随 **v4.59.0 / 4059000** 发布。
- 未做：状态过期清理、未读计数、contact_blacklist 名单编辑（上游无读取接口）；视频/语音不做内嵌播放。

  **v4.59.0 发布后核对（2026-12-19）**：GitHub Actions run `50491249321` attempt 1 成功；GitHub Release `v4.59.0` 非草稿、非预发布，资产 `chatdesk-v4.59.0.apk` 61,823,986 bytes、SHA-256 `fc096b817fe646944d7b8d08c46a7397c11f3fde588e064e118639704cddabe2`（与 update.json 一致），V3 签名证书与旧版一致。模拟器 4.58.0 正式版（等待更新检查完成后）工具页实际发现「发现新版本 v4.59.0」；随后用线上 4.59.0 APK 覆盖安装成功（versionCode 4059000）。证据：`docs/evidence/v4.59.0-release/01-update-found.png|xml`。

### v4.60.0 最终验看版（2026-12-19）

- 清理仍声称已接通能力「不支持/未接入」的过时说明（`ChatDeskBridgeGuide.kt`、`ChatDeskBridgeScreens.kt`、`SettingsScreens.kt`）；只改说明，不改布局/交互；真实保留的通话/目录/语音输入/共同群组/除外名单等提示不变。
- 最终回归 **103 项通过，0 失败**；发布包 versionName 4.60.0 / versionCode 4060000；V3 证书与旧版一致。
- **v4.60.0 发布后核对**：GitHub Actions run `50492258891` attempt 1 成功；GitHub Release `v4.60.0` 非草稿、非预发布，资产 `chatdesk-v4.60.0.apk` 61,823,986 bytes、SHA-256 `b54ca8f47b4ecdb79166a82d130f2a81e649218ced66fd3707873fe3470d9ce4`（与 update.json 一致）。模拟器 4.59.0 正式版（等待更新检查完成后）工具页实际发现「发现新版本 v4.60.0」；随后用线上 4.60.0 APK 覆盖安装成功（versionCode 4060000）。证据：`docs/evidence/v4.60.0-release/01-update-found.png|xml`。
- 最终范围矩阵、限制与验看说明：`docs/FINAL_ACCEPTANCE_V4.60.0.md`；本机验看包与副本在 `deliverables/v4.60.0/`。

注：以上“已接通”指前端入口 → Manager → 新增 JNI → `whatsapp-rust` 调用 → 事件回执路径已实现并通过可控桥测试；**没有真实已登录账号做网络验收**，真实服务器是否接受由真机校准。
