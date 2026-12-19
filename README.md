# ChatDesk 4.40.0 · 稳定性补丁：后台保存顺序、真正断线立即结束等待（界面同 v4.39）

> v4.0.0 是方向纠正后的第一个 ChatDesk 自有协议桥版本：使用 ChatDesk 自己的 Rust crate（基于 MIT `whatsapp-rust`）、自有 JNI 与自有事件信封，移除 Wupp 预编译库、JNI 包、Wupp 前端文件与资产。当前自有桥范围：连接、二维码/配对码与文本收发；更多能力在后续版本逐项迁移。详见 [自有 Rust 桥改造说明](docs/OWN_BRIDGE_PIVOT.md)。

[GitHub Releases](https://github.com/ctomall/chatdesk/releases/latest) · [v4.40.0 更新说明](release-notes/v4.40.0.md) · [自有桥改造说明](docs/OWN_BRIDGE_PIVOT.md) · [功能入口设计方案](docs/CHATDESK_FEATURE_ACCESS_PLAN.md)

Android 8.0 及以上 · 包名 `com.ctomall.chatdesk` · versionCode `4040000`。**v4.40.0 已发布（稳定性补丁，界面同 v4.39）：** 官方 APK 57,834,226 bytes，SHA-256 `64ab6c63078617ccaf4724d3aad26e2f06424b5011ef948083ec01388e480e01`；Actions run `50456084219` 成功；v4.39.0 免 API 更新器实测发现 v4.40.0。本机缓存保存加序号门，旧保存不会覆盖新状态；真正断线时立即清掉等待中的归档/置顶/静音/拉黑/资料提交/媒体下载占用并给出重试或未确认提示，不再干等超时；普通操作失败仍不误断线。Rust 未改（35 JNI）；73 项测试通过。

## 4.40.0 · 稳定性补丁（不加功能、不改界面）

- `ChatDeskSaveGate`：每次保存领递增序号，写入锁内仅最新序号允许写，避免并发后台保存旧快照覆盖新数据。
- Manager：`bridge.state` 非 connected 时清空 pendingChatActions/pendingBlockRequests，结束 pushName/about pending 并提示结果未确认，DOWNLOADING 媒体任务转 FAILED“连接已断开，请重试”；账号切换仍清空全部运行态。
- 测试：73 项通过（新增 SaveGateTest，原 72 项回归）。

## 4.39.0 · 主页聚焦 WhatsApp（只收拢入口，不加功能）

- 底部导航：仅 `Chats`、`Tools`；Calls/Updates 作为 Tools 子页，从子页进入时 Tools 高亮；Calls 标题“本机通话记录”、Updates 标题“本机近况”，均有返回工具页按钮。
- Tools 新分组“本机工作台（非 WhatsApp）”：本机近况、本机通话记录；清楚标明仅本机/系统拨号器，非 WhatsApp 通话/状态。
- ChatsTab：去掉顶部相机（本机近况）入口；空态标题“还没有 WhatsApp 会话”；本机记录前显示仅本机说明标题。
- 指南更新本机工作台位置与不支持项；测试 72 项通过（FullWorkspace 新增底部导航与 Tools 本机分区检查）。限制：真实真机视觉/使用待用户确认，本机记录仍在主列表但已明确分隔。

## 4.38.0 · 日常稳定性修复（不增加新功能）

- Contract：`bridge.error` reduce 不再改 phase/connected/loggedIn，只记录 message/lastEventType；真正断开仍由 `bridge.state` 决定。
- Cache：`recoverInterruptedSends` 启动恢复自发本地 SENDING → FAILED（“发送已中断，未确认是否到达；重发可能重复”），幂等且保留其它状态；可 markRetrying 重发。
- Manager：会话管理 20s、拉黑查询/操作 20s、推送名称/About 20s、媒体下载 30s 超时保护；超时清理 pending 并提示，晚到回执在 pending 清理后忽略（媒体晚到成功会写回）；不改发送原生调用本身。
- 测试：72 项通过（更新 contract bridge.error 行为、新增 interrupted send recovery）。限制：真机弱网/重连体验未验证；超时阈值固定；不自动重试。

## 4.37.0 · 真实 WhatsApp 推送名称与个性签名

- Rust：`nativeSetPushName` → `profile().set_push_name`（Synced / SyncPending / error → `profile.push_name_result`）；`nativeSetAboutText` → `set_text_status(Never)` 或空白 `clear_text_status`（`profile.about_result`）；共 35 JNI，不改桥状态。
- 前端：Contract `PushNameResult`/`AboutResult`；`ChatDeskProfileUi`/`ChatDeskProfilePolicy`；Manager `profileUi`/`setPushName`/`setAboutText`，requestId 匹配与 pending 去重，账号切换重置；ProfileSheet 新增真实资料区两输入两按钮与结果提示；账户页文案澄清本机 vs WhatsApp；指南更新。测试 71 项通过。

## 4.36.0 · 真实私聊拉黑/解除接入 blocking API

- Rust：`nativeBlockContact` → `blocking().block/unblock`；`nativeBlockingState` → `blocking().is_blocked`；仅私聊 PN/LID；事件 `contact.block_result`/`contact.block_state`，不误置桥断开；共 33 JNI。
- 前端：Contract `BlockResult`/`BlockState`；`ChatDeskThread.blocked`；`applyBlockState`；Manager `pendingBlockRequests` / `refreshBlockState` / `performBlockAction`；会话选项“隐私（WhatsApp）”动态按钮与查询/等待文案；列表“已拉黑”标记；指南更新并区隔本机标记。
- 测试：67 项通过（新增 Contract block events、blockOption、applyBlockState）。限制：真实 blocking 待已配对真机；仅私聊；is_blocked 查询失败保持本地已知状态并提示。

## 4.35.0 · 会话归档/置顶/静音接入真实协议桥

- Rust `nativeChatAction(requestId, chatJid, action)` → `chat_actions().archive_chat/unarchive_chat/pin_chat/unpin_chat/mute_chat/unmute_chat`；事件 `chat.action_result {requestId, chatJid, action, ok, message}`，不误置桥断开。
- Contract `ChatActionResult`；`ChatDeskThread.muted`；`applyChatAction` 仅由 Manager 在 ok=true 后调用；`pendingChatActions` requestId→canonical jid 去重；账号切换清空 pending；列表排序置顶优先。
- UI：会话选项“会话管理（WhatsApp）”三按钮动态文案/启用状态；列表行显示置顶/静音；指南更新。测试 64 项通过（新增 ActionPolicy2、Cache chat action、Contract chat.action_result）。限制：真实后端收发待真机；静音无限期；历史静音状态未投射；无超时取消。

## 4.34.0 · 草稿预览、真实归档与说明一致性（不改整体视觉）

- 列表：`ChatDeskThreadListPolicy` 草稿预览/归档计数/可见线程过滤；`BridgeThreadRow` 原预览位显示“草稿：…”（accentInk，不改变 lastTimestamp/lastText）；搜索匹配草稿；清空草稿恢复上一条消息预览。
- 归档：`ChatsTab` `archivedOnly` 状态；默认隐藏 archived，点击“已归档”进入真实归档视图并显示数量/空态/“全部会话”返回；本机记录不进归档；旧占位不显示不计数；归档仅来自 HistorySync，无本地假归档操作。
- 状态说明：聊天头像 `online=false`，副标题“自有协议桥已连接”；菜单“本机记录全部标为已读”；隐私开关改“本机偏好”并说明不改 WhatsApp 真实回执/在线状态；移除群组/限时消息/账户安全等无执行链路占位入口。
- 指南：工具→了解 ChatDesk→功能与用法（`BridgeGuideFeature`），说明发消息/发送内容/接收媒体/草稿归档与状态/本机与暂不支持；仅“去聊天列表”“查看连接状态”两个真实按钮。更新连接卡片、连接页、设置设备关联过时文案。
- 测试：60 项通过（新增 ThreadListPolicy3；FullWorkspace 加归档空态往返与指南关键内容）。Rust 未改。

## 4.33.0 · 媒体气泡直接下载与重试（不改整体视觉）

- Rust：`MEDIA_MESSAGES` 组合键 chat␟id；`MEDIA_CHAT_ALIASES`（history 显式 mappings 填充；lookup 查当前+显式别名；canonical优先PN）；`build_and_spawn` 清空两缓存；`nativeMediaAvailable` 第30 JNI；五个下载 JNI 不再 emit bridge.error，改 `media.failed {chatJid,messageId,kind,reason,message}`（reason unavailable/offline/error）。新库 x86_64 23,811,504 bytes / arm64 20,352,928 bytes。
- 前端：Contract `MediaFailed`；Manager `mediaTasks`/`mediaAvailability`/`refreshMediaAvailability`/`downloadMedia`/统一 `startMediaDownload`；`ChatDeskMediaPolicy`+`VisualMediaActionBar`；气泡直接按钮下载+大小、下载中、重试、重新下载、不可用；收到文件并支持发送缓存 FileProvider 子目录。
- 测试：57 项通过（新增 contract media.failed、MediaPolicy4、MediaUi1）。限制：真实 CDN 媒体下载/外部打开待真机；原始媒体不持久化，重连需重新下发；无取消/百分比；视频无内置播放器。

## 4.32.0 · 统一附件面板（不改整体视觉）

- 新 `BridgeAttachmentPanel`（底部面板，2×3 带标签磁贴）、`BridgeSendConfirmDialog`、`ChatDeskAttachmentPolicy`（摘要/定位新旧/阻止原因）。
- 输入栏回形针→面板；图片快捷键保留、旧菜单保留复用动作；新增 `videoPicker`（video/*→sendVideo），documentPicker 永远 sendDocument；图片/视频/文件/联系人/位置先进入 `pendingAttachment`，确认“发送”才调用现有 manager 发送方法，取消/拒绝/返回不发送且不清草稿。
- 定位确认显示坐标、时间、精度；超过 10 分钟标为“上次已知位置，可能不是当前位置”，时间未知明确提示；投票确认离线不丢表单。
- 测试：51 项通过（新增 AttachmentPolicy 4、AttachmentUi 2）。限制：已连接面板不在本环境模拟器验收范围；真实发送待真机。

## 4.31.0 · 首页“＋”找对会话（不改整体视觉）

- 新 `ChatDeskNewSessionSheet`（`SheetKind.NewSession`）：两段式入口；未连接/连接中/已连接不同状态；已有会话与已同步姓名搜索；手机号核验状态面板（核验中/已确认→开始聊天/未注册/格式无效/离线/错误）。
- Rust `nativeResolvePhone` → `whatsapp-rust` `client.contacts().is_on_whatsapp(&[jid])`；事件 `contact.resolved`；契约 `ChatDeskContactResolution`；Manager `resolvePhone/clearContactResolution/openVerifiedChat`；requestId 过期结果不覆盖。
- 身份：删除同名启发式合并；`applyOwnJid` 账号隔离；过时文案更新。
- 测试：45 项通过（新增 contract contact.resolved、号码策略、候选搜索、同名不合并、账号隔离、Robolectric 新会话面板路径）。限制：真实号码核验/主动发送/对方回显待本人在已配对账号真机确认；不扫描通讯录、不猜国家码；账号切换会清空当前界面缓存。

## 4.30.0 · 真实聊天草稿本地保留（不改原型视觉）

- 缓存：`ChatDeskBridgeCache.drafts: Map<String,String>`；`setDraft` canonical key、空白删除、take(4000)、同值返回原 cache、其它会话不受影响。
- Manager：`saveDraft(chatJid,text)` → setDraft 变化才 save。
- 聊天页：draft 初始值取 canonical 对应草稿；`latestDraft by rememberUpdatedState(draft)`；`DisposableEffect(chatJid)` onDispose 调 `saveDraft(chatJid,latestDraft)` + clearActiveChat；发送后 draft 清空，离开时清除。
- 全套 41 项 JVM/Robolectric 测试通过（新增草稿保存/独立/幂等/canonical/空白清除/清除不影响其它/4000上限测试）。限制：仅在离开聊天页时落盘（进程仍在聊天页被杀可能丢最后输入）；只保存文字；无草稿列表/同步；Rust 未改。

## 4.29.0 · 语音已播放回执（不改原型视觉）

- Rust `nativeMarkPlayed(chatJid,messageId,senderJid)`：messageId 空 false；sender 空 → None，否则解析 Jid（非法 bridge.error/false）；`client.mark_as_played(&jid,sender_opt.as_ref(),&[id]).await`（库内隐私规则）；成功 `message.played_sent {chatJid,messageId}` 返回 true，失败 `bridge.error` 返回 false。共28个 JNI。
- 前端：`ChatDeskLine.playedSent`；`playedReceiptTarget` 仅对方/未撤回/AUDIO/未 played/非 local；群聊 sender 必须非空、私聊 sender 空；`markPlayedSent` 幂等只改合格 AUDIO；Manager `markPlayed` 连接时异步调用，成功置 playedSent 保存、失败 Toast；`VisualAudioContent` 新增 onPlayed 回调，`OnCompletionListener` 完整播放结束时调用，screen 传 `{ manager.markPlayed(chatJid,it) }`；暂停/手动停止/离开不触发。
- 全套 40 项 JVM/Robolectric 测试通过（新增资格/群sender/幂等/排除自发local缺失图片/与重试互不影响测试）。限制：仅 App 内完整播放的对方语音；视频不外发 played；超时重播可能重发；真机待验证。

## 4.28.0 · 群聊已读回执（不改原型视觉）

- Rust `nativeMarkGroupRead(chatJid, entriesText) -> jint`：仅 `@g.us`；每行 `messageId|senderJid`（过滤空/异常 ID/无效 sender）；逐条 `client.mark_as_read(&jid,Some(&sender),&[id]).await`；统计成功数，成功>0 发 `message.read_sent {chatJid,count}`，有失败发 `bridge.error("group mark read partial failure: sent n/total: err")`；返回 sent。共 27 个 JNI。
- 前端 `readReceiptEntries(cache,chatJid,ids)`：canonical、distinct、过滤 local/缺失、仅 fromMe=false && !deleted && senderJid 非空 → pairs；Manager `sendReadReceipts` 群聊分支取 entries.take(100) 调 `markGroupRead`，sent<entries.size 时 Toast 部分失败；私聊仍 `markRead`；状态不发送；`setActiveChat`/活跃消息触发路径不变。
- 全套 39 项 JVM/Robolectric 测试通过（新增群聊回执条目解析/排除自发撤回缺失/local/DM 自发测试）。限制：逐条、每次最多 100；旧无 ID/无 sender 不补发；played 未做；真实群已读需手机验证。

## 4.27.0 · 历史媒体可下载（不改原型视觉）

- Rust `HistorySync` 循环中：若 base 为 image/audio/document/video/sticker，将 `(*message).clone()` 按消息 id 写入 `MEDIA_MESSAGES`；当 `map.len() < 500 || map.contains_key(&id)` 时插入/覆盖，历史新 ID 超限跳过；实时 `on_message` 暂存阈值从 300 提升到 500。
- 前端未改；已有历史媒体下载按钮/本地展示路径直接复用既有 `nativeDownloadImage/Audio/Document/Video/Sticker` 与 `media.downloaded`。
- 测试：既有 38 项 JVM/Robolectric 通过（Rust 行为改动，JVM 单测无法驱动真实 HistorySync）；新库 x86_64 23,693,616 bytes / arm64 20,238,752 bytes；无新增 JNI。限制：仅本次连接真实下发的 HistorySync 媒体；内存表进程重启需重新同步；历史新 ID 超 500 条跳过；实时超 500 清空重填；不持久化原始媒体消息。

## 4.26.0 · 私聊真实已读回执（不改原型视觉）

- Rust `nativeMarkRead(chatJid,idsText)`：ids 按行 trim 过滤空；空返回 true；群聊/status 返回 false + bridge.error“not supported yet”；`client.mark_as_read(&jid,None,&refs).await`（库内遵循 readreceipts 隐私）；成功 `message.read_sent`（chatJid,count）返回 true；失败 `bridge.error` 返回 false。共 26 个 JNI。
- 缓存：`ChatDeskThread.unreadIds`；`ingest` 入站追加 distinct ID、自发送不追加；所有 appendPending* 保留原 unread/unreadIds；`markThreadRead` 同时清空 unread/unreadIds；`applyIdentityMappings` 合并时 unreadIds 并集；history 保留旧 unreadIds（如有）。
- Manager：`setActiveChat` 先取 canonical 线程 unreadIds → markThreadRead 保存 → `sendReadReceipts`（connected 且非群聊/status，clean ids take200，调用 native.markRead，失败 Toast“已读回执发送失败，本机仍标记已读”）；`MessageReceived` 若正在查看该 canonical 私聊，入站后本地清零并立即对这条新消息发已读；群聊仅本地清零。
- 全套 38 项 JVM/Robolectric 测试通过（新增 unreadIds 累积/自发送排除/pending 保留/清空/LID-PN 合并并集测试）。限制：仅私聊 read 回执；群聊/status、played 回执未做；旧缓存未读无 ID 不补发；隐私设置以 WhatsApp 为准；真机送达待验证。

## 4.25.0 · 创建投票与投票卡片（不改原型视觉）

- Rust：`message_kind` 新增 POLL（poll_creation_message/v2/v3）；history/on_message 投射 `pollQuestion/pollOptions/pollSelectable`；新增 `nativeSendPoll(chatJid,question,optionsText,selectableCount)`：按行解析选项去空、校验问题非空且≥2项、selectable 夹到1..=n；`client.polls().create(&jid,&question,&options,selectable).await`；成功 `created.send_result().message_id` 发 `message.sent(kind=POLL)` 返回 ID，失败 `bridge.error`。共25个自有JNI。
- 前端：契约/缓存新增 poll 字段及解析；`appendPendingPoll` 生成自发 POLL `[投票] 问题` SENDING 行（校验/清理/夹取）；`ingest/applyHistory` 预览并保存 poll 字段；Manager `sendPoll` 成功 SENT 换服务器 ID/失败 FAILED+Toast；`retryMessage` 支持 POLL；会话选项新增“创建投票”对话框（问题/多行选项/单选或多选最多两项），发送后清空；VisualBridgeBubble 新增 POLL 卡片（poll 图标、问题、单选/多选说明、编号选项、提示到 WhatsApp 客户端投票），不伪造票数。
- 全套 37 项 JVM/Robolectric 测试通过（新增投票字段解析、待发校验/清理/夹取、失败重试保留字段、成功服务器 ID、入站/历史投票卡片测试）。限制：不支持在 App 内投票/票数/关闭投票/测验正确答案；多选最多两项；入站仅展示创建选项；真机待验证。

## 4.24.0 · 发送联系人名片（不改原型视觉）

- 入口：`会话选项`对话框增加“发送联系人名片”；`ActivityResultContracts.PickContact()` 系统联系人选择器，只读取所选 URI 的 `DISPLAY_NAME` 与 `Phone.CONTENT_URI` 首选号码；不声明/申请 READ_CONTACTS；读取失败 Toast 不发送；号码读不到时发送仅姓名 vCard 并 Toast 提示。
- Rust `nativeSendContact(chatJid,displayName,phone)`：空名拒绝；vCard3.0 FN + 可选 TEL;TYPE=CELL；`wa::message::ContactMessage{display_name,vcard}` → `wa::Message.contact_message` → `client.send_message`；成功 `message.sent(kind=CONTACT)` 返回 ID，失败 `bridge.error`。共 24 个自有 JNI 导出。
- 前端：`appendPendingContact` 生成自发 CONTACT `[联系人] 姓名` SENDING 行（保留 contactName/contactPhone，空名拒绝）；Manager `sendContact` 成功 mark SENT 换服务器 ID/失败 FAILED+Toast；`retryMessage` 支持 CONTACT；发送后联系人气泡复用 v4.21.0 联系人卡片（点按仅 ACTION_DIAL 预填号码）。
- 全套 36 项 JVM/Robolectric 测试通过（新增待发联系人字段/预览/重试保留/成功服务器 ID/空名拒绝/仅姓名兜底）。限制：单联系人基础 vCard（姓名+首选号码），无头像/邮箱/多号码；未转义 vCard 特殊字符；真机读取/发送/接收待验证。

## 4.23.0 · 发送当前位置（不改原型视觉）

- 入口：聊天页右上角原“更多”按钮打开“会话选项”`AlertDialog`，含“连接状态”（跳转原连接页）与“发送当前位置”；不重排页面。
- 定位：Manifest 新增 `ACCESS_FINE_LOCATION`/`ACCESS_COARSE_LOCATION`；`RequestMultiplePermissions` 运行时申请；API30+ 用 `LocationManager.getCurrentLocation`（精确权限+GPS 可用选 GPS，否则 NETWORK；`context.mainExecutor` 回调），无可用 provider/旧系统回退 `getLastKnownLocation(GPS/NETWORK/PASSIVE)` 最新时间；取不到 Toast 不发送。
- Rust `nativeSendLocation(chatJid,lat,lng,name)`：坐标范围校验 → `wa::message::LocationMessage{degrees_latitude,degrees_longitude,name}` → `wa::Message.location_message` → `client.send_message`；成功 `message.sent(kind=LOCATION)` 返回 ID，失败 `bridge.error`。共 23 个自有 JNI 导出。
- 前端：`appendPendingLocation` 生成 `[位置] 我的位置` 的 LOCATION 自发 SENDING 行；`sendLocation` 成功 mark SENT 保留坐标/名称并换服务器 ID、失败 FAILED+Toast；`retryMessage` 支持 LOCATION 复用坐标；发送后位置卡片复用 v4.21.0 的 LOCATION 卡片与地图打开。
- 全套 35 项 JVM/Robolectric 测试通过（新增待发位置字段/预览/失败重试/成功服务器 ID/空名称兜底）。限制：不做地址反地理编码、手动选点或实时共享；后台不定位；真实 GPS/权限/对方接收需本人手机验证。

## 4.22.0 · 失败消息手动重发（不改原型视觉）

- 缓存 `ChatDeskBridgeCacheOps.markRetrying(cache, chatJid, id)`：canonical 解析别名，只允许 fromMe、未撤回、FAILED → SENDING/failure 清空；保留 ID/正文/媒体路径/MIME/时长/说明；其它状态或对方消息原样返回。
- Manager `retryMessage(chatJid,line)`：要求 connected；支持 TEXT/IMAGE/DOCUMENT/VIDEO/AUDIO；媒体复用原本地文件，排除 `[图片]`/`[文件] …`/`[视频] …` 占位作为 caption；文件不存在时 Toast 拒绝；成功 mark SENT 替换服务器 ID、失败回 FAILED（重发失败）并 Toast。
- 气泡操作面板：自发 FAILED 消息出现“重发”按钮，无布局/视觉改动。
- 全套 34 项 JVM/Robolectric 测试通过（新增失败重试重置/成功替换服务器 ID/非失败或对方消息不可重试/媒体保留路径与说明测试）。限制：服务器已收到但客户端超时的情形重发可能重复；不做服务端去重。

## 4.21.0 · 位置/联系人卡片（不改原型视觉）

- Rust：`chat.history` 与 `message.received` 新增 `locationName/locationAddress/latitude/longitude`、`contactName/contactPhone`（`contact_message.vcard` 第一个 TEL 行）；不新增 JNI 导出。
- 前端：`ChatDeskIncomingMessage`/`ChatDeskLine` 新增对应字段；`ingest/applyHistory` 预览 `[位置] 名称` 或 `[位置]`、`[联系人] 名称` 或 `[联系人]`；VisualBridgeBubble 新增 LOCATION（pin 图标/名称/地址/坐标，有坐标可点按 `geo:` 打开地图）与 CONTACT（person 图标/姓名/电话，有电话可点按 `tel:` 经 ACTION_DIAL 打开拨号盘、不自动拨出）卡片，沿用原气泡样式；失败 Toast；无发送位置/联系人入口、不读取通讯录。
- 全套 33 项 JVM/Robolectric 测试通过（新增位置/联系人事件解析、入站/历史预览与结构化字段测试）。真实入站消息、地图/拨号外部应用需手机验证。

## 4.20.0 · 入站贴纸下载与预览（不改原型视觉）

- Rust：`MEDIA_MESSAGES` 暂存条件扩展加 `sticker_message.is_set()`；新增 `nativeDownloadSticker(chatJid,messageId,outPath)`：`sticker_message` 的 direct_path/media_key/file_sha256/file_enc_sha256/file_length → `DownloadParams::encrypted(...MediaType::Sticker)` → `client.download(DownloadLimits::default())` → 写 `chatdesk_media`；成功 `media.downloaded(kind=STICKER)`，失败 `bridge.error`；共 22 个自有 JNI 导出。
- 前端：`applyMediaDownloaded` 按类型补空文本兜底；Manager `downloadSticker` 生成 `sticker_<hash>_<ts>.webp`，成功 `applyMediaDownloaded`、失败删文件 Toast“贴纸下载失败”；未下载贴纸气泡提示“点按可下载贴纸”，操作面板“下载贴纸”；下载后 VisualBridgeBubble 的 STICKER 分支用 `BitmapFactory.decodeFile` 显示贴纸（最大 140dp、Fit）；不动布局/壁纸。
- 全套 31 项 JVM/Robolectric 测试通过（新增 STICKER 占位→下载保留类型/文本/本地路径）。限制：仅本会话暂存贴纸可下载；静态首帧；不支持发送贴纸/动画/商店/收藏；真机待验证。

## 4.19.0 · 本地未读状态修复（不改原型视觉）

- 缓存 `ChatDeskBridgeCacheOps.markThreadRead(cache, chatJid)`：canonical 别名解析 → 目标线程 unread=0，其它线程不变，已为 0 时幂等返回原 cache。
- Manager 新增 `activeChatJid`、`setActiveChat(jid)`、`clearActiveChat(jid)`；`MessageReceived` 对本会话入站消息在入站后清除本地未读；聊天页进入 `DisposableEffect(chatJid)` 调用 `setActiveChat`，离开清除追踪。
- 只改本地未读徽标，不发送 WhatsApp 已读回执；全套 30 项 JVM/Robolectric 测试通过（新增本地未读清零/别名/其它线程不受影响/幂等测试）。Rust 库未改。

## 4.18.0 · 入站视频下载与外部播放（不改原型视觉）

- Rust：`MEDIA_MESSAGES` 暂存条件扩展为图片/音频/文件/视频（最多 300 条）；实时/历史 `durationSec` 对音频取 `audio.seconds`，对视频取 `video_message.seconds`；新增 `nativeDownloadVideo(chatJid,messageId,outPath)`：`video_message` 的 direct_path/media_key/file_sha256/file_enc_sha256/file_length → `DownloadParams::encrypted(MediaType::Video)` → `client.download` → 写 `chatdesk_media`，成功 `media.downloaded(kind=VIDEO)`，失败 `bridge.error`；共 21 个自有 JNI 导出。
- 前端：`ingest/applyHistory` 视频按 `durationSec` 生成 `[视频] m:ss`（0 时 `[视频]`）；Manager `downloadVideo` 生成 `video_<hash>_<ts>.mp4`、成功 `applyMediaDownloaded`、失败清理并 Toast；未下载视频气泡显示“点按可下载视频”，操作面板加“下载视频”；下载后已有视频卡片复用 `openBridgeDocument`（FileProvider 只读 URI + ACTION_VIEW）交系统播放器。
- 全套 29 项 JVM/Robolectric 测试通过（新增入站视频时长/预览/下载路径/历史视频/无时长兜底测试）。限制：仅本会话暂存视频可下载；历史视频、GIF、缩略图、内置播放器、转码等未做；真实下载/播放需手机验证。

## 4.17.0 · 视频上传与发送（不改原型视觉）

- Rust 新 JNI `nativeSendVideo(chatJid,filePath,caption,mimeType,durationSeconds)`：`client.upload(data, MediaType::Video, UploadOptions::default())` → `media::video_message(VideoOptions{mimetype,caption,duration_seconds})` → `client.send_message`；成功 `message.sent`（kind=VIDEO）返回 ID，失败 `bridge.error`。共 20 个自有 JNI 导出。
- 前端：复用原回形针选择器（`OpenDocument("*/*")`，不新增按钮/不改布局）；选中的 `video/*` 文件经 `MediaMetadataRetriever` 取时长（向上取整秒，至少1）→ Manager `sendVideo`；其余仍走 `sendDocument`。`ChatDeskLine` 复用 msgType/mediaPath/mimeType/durationSeconds；`appendPendingVideo` 生成 SENDING 视频消息，说明文字作 caption，空则 `[视频] m:ss`/`[视频]`；`mark` 成功后保留文件并更新 SENT/FAILED；视频卡片沿用原气泡样式（video 图标、时长、大小/MIME、说明、“播放”），点按卡片用 FileProvider 只读 URI + `ACTION_VIEW` 交系统应用播放，失败 Toast。
- 全套 28 项 JVM/Robolectric 测试通过（新增待发视频时长/说明/路径/MIME/成功/失败状态测试）。限制：无视频缩略图、不转码、无内置播放器；入站视频/GIF/贴纸/位置/投票等未做。

## 4.16.0 · 入站文件下载与打开（不改原型视觉）

- Rust：`MEDIA_MESSAGES` 暂存条件扩展为图片/音频/文件；实时与历史投影文件消息 `fileName/mimeType/fileSize`；新增 `nativeDownloadDocument(chatJid,messageId,outPath)`：`document_message` 的 direct_path/media_key/file_sha256/file_enc_sha256/file_length → `DownloadParams::encrypted(MediaType::Document)` → `client.download` → 写 `filesDir/chatdesk_media`，成功 `media.downloaded(kind=DOCUMENT)`，失败 `bridge.error`；共 19 个自有 JNI 导出。
- 前端：`ChatDeskIncomingMessage` 新增 fileName/mimeType/fileSize；`ingest/applyHistory` 文件真实预览 `[文件] 文件名` 并保留元数据；Manager `downloadDocument` 生成 `doc_<hash>_<ts>_<safeName>`，成功 `applyMediaDownloaded`，失败删临时文件；文件卡片显示真实文件名/大小/MIME 与“点按可下载文件”/“打开”/“已下载”；操作面板新增“下载文件”；`openBridgeDocument` 用 FileProvider 只读 URI + `ACTION_VIEW`（带 ClipData 临时授权、`FLAG_ACTIVITY_NEW_TASK`、失败 Toast）；`file_paths.xml` 新增 files-path `chatdesk_media`。
- 测试：contract 文件元数据解析；cache 入站文件元数据/真实预览/下载路径/历史文件预览，全套 27 项通过。限制：仅本会话暂存文档可下载；历史文件、大小/类型限制、视频/贴纸等未做；真实下载与打开需手机验证。

## 4.15.0 · 入站语音下载与播放（不改原型视觉）

- Rust：`MEDIA_MESSAGES` 同时暂存图片与音频原始 `wa::Message`（最多 300 条）；`message.received` / `chat.history` 音频增加 `durationSec`（`audio.seconds`）；新增 `nativeDownloadAudio(chatJid,messageId,outPath)`：按 `ptt==true` 使用 `MediaType::Ptt`，否则 `Audio`，`DownloadParams::encrypted` + `client.download(DownloadLimits::default())`，写 `filesDir/chatdesk_media`，成功 `media.downloaded`（kind=AUDIO、localPath、fileSize），失败 `bridge.error`。共 18 个自有 JNI 导出。
- 前端：`ChatDeskIncomingMessage.durationSeconds` 解析 `durationSec`；`ingest`/`applyHistory` 生成 `[语音] m:ss` 预览并保存时长；`applyMediaDownloaded` 附加本地路径；Manager `downloadAudio` 生成 `voice_<hash>_<ts>.ogg` 调用原生并更新缓存/失败清理；`VisualAudioContent` 使用 `MediaPlayer` 点按播放/暂停/停止，完成复位、错误“无法播放此音频”、`DisposableEffect` 释放；未下载语音气泡提示“点按可下载语音”，操作面板加“下载语音”。
- 全套 26 项 JVM/Robolectric 测试通过（新增 `durationSec` 解析、接收语音时长预览/下载路径附加、历史语音时长）。只支持本会话暂存音频；历史语音、波形进度条、后台/音频焦点未做。

## 4.14.0 · 语音录制与音频发送（不改原型视觉）

- 原原型 Composer 的 mic 按钮接通：`RECORD_AUDIO` 运行时权限 → `MediaRecorder`（MIC、MPEG_4、AAC、44.1kHz/96kbps）→ `cache/chatdesk_out/voice_<ts>.m4a` → 再点停止按向上取整时长发送；离开页面释放并删除未发录音；录音失败不伪造成功。
- Rust 新 JNI `nativeSendAudio(chatJid,filePath,mimeType,durationSeconds)`：`client.upload(MediaType::Audio)` → `media::audio_message(AudioOptions{mimetype:"audio/mp4",duration_seconds,ptt:false})` → `send_message`；成功 `message.sent(kind=AUDIO)` 返回 ID，失败 `bridge.error`；共 17 个自有 JNI 导出。
- 前端：`ChatDeskLine.durationSeconds`、`appendPendingAudio`（`[语音] m:ss`、SENDING、成功/失败 mark 保留时长与路径）、Manager `sendAudio`；语音气泡沿用原气泡圆角/颜色/阴影，内置 mic 图标+“语音消息 m:ss”；入站/历史语音仍占位 `[语音/音频]`，不下载不播放。
- 权限仅新增 `RECORD_AUDIO`；全套 25 项测试通过（语音时长格式、待发语音元数据/成功/失败）。普通音频消息（ptt=false、audio/mp4）非 WhatsApp OGG/Opus PTT。

## 4.13.0 · LID/PN 身份合并与重复会话自动去重（不改视觉）

- 原因：同一联系人在新版 WhatsApp 可能分别以 `@lid` 与 `@s.whatsapp.net` 身份出现，主列表按 `chatJid` 建线程导致截图中的两个 Ctomall。
- Rust：`HistorySync` 新增读 `phone_number_to_lid_mappings` 发 `identity.mappings`；`message.received` 新增 `chatAltJid`（私聊 from-me 用 `recipient_alt`、收到的用 `sender_alt`，群聊不带）；JNI 仍 16 个。
- 前端：契约 `JidAlias`/`IdentityMappings` 与 `ChatDeskIncomingMessage.chatAltJid`；缓存 `jidAliases`、`canonical()`、`applyIdentityMappings()`（优先 PN 主键合并线程、消息 re-key+按 ID 去重+按时间排序+每会话 800 条、未读相加、保留最新预览/时间/真实名/置顶归档、保留姓名映射）；`applyContactNames`/`ingest`/`loadCache` 接入同名回退归并 `reconcileSameNameDirectThreads`（仅同名真实姓名且一个 PN 一个 LID）；`mark`/`replace`/`updateLine`/`applyReceipt`/`applyLocalEdit|Revoke`/`applyRemoteEdit|Revoke`/`applyHistory` 均按 `canonical()` 解析别名。
- 测试：新增 `identity.mappings` 与 `chatAltJid` 契约解析；新增 PN+LID 合并（消息保留/去重、未读相加、旧 LID 入站/回执/编辑仍生效）与旧同名重复线程归并/异名不合并测试；全套 24 项通过。UI 未改。

## 4.12.0 · 联系人姓名回填（不改视觉）

- Rust 在 `HistorySync` 中读取 `sync.pushnames`，跳过空 JID/姓名，发自有 `contacts.names`（`names:[{jid,name}]`）；JNI 仍 16 个，无新增。
- 前端：契约 `ContactName`/`ContactNames`；`ChatDeskBridgeCache.contactNames` 持久化映射；`applyContactNames` 合并名字、升级回退线程名（“联系人 …”等）、补全旧消息发送者姓名、不覆盖真实姓名/备注；`ingest` 用 `push_name` 升级回退线程名并优先真实名；`applyHistory` 优先真实会话名/已知联系人名。
- 全套 22 项 JVM/Robolectric 测试通过（新增 3 项姓名/映射测试）。仅姓名回填，不含头像/资料页/业务名；历史未携带 pushname 时仍显示友好回退名。

## 4.11.0 · 视觉还原（列表页 / 聊天页对齐原原型）

- `TabScreens.BridgeThreadRow` 重写为原 `ChatRow` 同款：`heightIn(min=72.dp)`、`padding(16h,9v)`、50dp 头像（按 JID 固定配色）+12dp、16sp SemiBold 姓名、13.5sp 预览、11.5sp 时间、未读徽标；去掉自创底部分隔线。
- 新增 `ChatDeskBridgeVisualChat.kt` 的 `ChatDeskBridgeStyledChatDetailScreen` 并接入 `ChatDeskApp`：原 `DsAvatar`38dp 顶部栏、`c.chatBg`+`Modifier.chatDots(c)` 壁纸（`ChatScreens.chatDots` 改 internal 复用）、`dayChip` 日期胶囊、原气泡几何/配色/阴影/元数据行、原 `Composer` 胶囊与 `fab` 发送按钮、未连接 BlockedBar 风格；保留消息操作（表情/编辑/撤回/下载图片）、图片与文件选择器、文件卡片、本地预览。
- 说明：此前 v4.0–v4.9 擅自为自有桥页面另写简化样式，未沿用原型视觉，属于失误；本版起只换数据来源，不改设计语言。
- 全套 20 项 JVM/Robolectric 测试通过；Rust 库未改（仍 16 个 JNI 导出）。

## 4.10.0 · 自有桥真实文件发送

- Rust 新增 JNI `nativeSendDocument(chatJid,filePath,fileName,mimeType,caption)`：读本地文件 → `client.upload(data, MediaType::Document, UploadOptions::default())` → `DocumentOptions{mimetype,file_name,caption}` + `media::document_message` → `client.send_message`；成功发 `message.sent`（kind=DOCUMENT）返回 ID，失败发 `bridge.error`。
- 前端：回形针按钮（OpenDocument `*/*`），复制到 `cache/chatdesk_out/doc_*`，读取显示文件名/MIME/大小；`appendPendingDocument` 与 `ChatDeskLine.fileName/mimeType/fileSize`；文件卡片渲染与 PENDING→SENT/FAILED；非 TEXT 消息禁用编辑。
- 全套 20 项 JVM/Robolectric 测试通过（新增文件待发元数据/成功/失败状态测试）。真实上传发送需本人手机验证；入站文件暂为占位。

## 4.9.0 · 入站图片下载与气泡预览

- Rust：图片消息入站时按 ID 暂存 `wa::Message`（最多 300 条）；新增 JNI `nativeDownloadImage(chatJid,messageId,outPath)` 使用 `DownloadParams::encrypted(...MediaType::Image)`、`client.download(&params, DownloadLimits::default())` 下载解密并写入 `filesDir/chatdesk_media`，成功发 `media.downloaded`（含 localPath/fileSize），失败发 `bridge.error`。
- 前端：契约新增 `MediaDownloaded`；缓存新增 `applyMediaDownloaded`；`ChatDeskBridgeManager.downloadImage` 成功后更新缓存并显示本地图片；图片占位气泡显示“点按可下载图片”，操作面板增加“下载图片”。
- 全套 19 项 JVM/Robolectric 测试通过（新增 `media.downloaded` 解析与图片本地路径附加测试）。真实下载需本人手机与网络验证；仅支持本会话入站图片，旧历史图片和视频/语音/文件下载待后续。

## 4.8.0 · 主聊天列表回归原样式

- `ChatsTab` 去掉真实/本机两个分组标题与“真实”标签，`BridgeThreadRow` 与原本机 `ChatRow` 同样式自然排在主列表；空状态恢复原标题/说明/“新建联系人”按钮，底部说明改为“本机存储 · 本机记录不会发送到网络 · WhatsApp 消息经自有协议桥收发”。
- 主列表过滤旧缓存占位 `lastText == "[暂不支持的旧消息]"`（真实会话子页仍可查看）；`shortBridgeJid` 增加 `@lid` 友好显示“联系人 …后6位”；入站无 push_name 的 LID 线程使用同样友好回退名。
- 全套 18 项 JVM/Robolectric 测试通过（新增 LID 友好回退名测试）。v4.7.0 免 API 更新器保留。

## 4.7.0 · 在线更新免 GitHub API

- `UpdateController.fetchLatest` 主路径：GET `releases/latest/download/update.json` → 读取清单 versionName/versionCode/packageName/apkAsset/sha256/sizeBytes/notes/publishedAt → APK URL 固定为 `releases/download/v{versionName}/{apkAsset}`；校验逻辑保持不变；直连失败才回退旧 API 路径，并合并两者错误信息。
- 真机 v4.4.0 显示 403 是因为旧更新器请求 `api.github.com` 被共享出口限流；升级到 v4.7.0 后主路径不访问该 API。仍用旧版遇到 403 的用户需先从浏览器手动安装一次 v4.7.0。
- 更新页说明文案同步更新。全套 17 项 JVM/Robolectric 测试通过。

## 4.6.0 · 自有桥真实图片发送

- Rust 新增 JNI `nativeSendImage(chatJid,filePath,caption,mimeType)`：读本地图片 → `client.upload(MediaType::Image, UploadOptions::default())` → `media::image_message(ImageOptions{caption,mimetype})` → `client.send_message`；成功发 `message.sent`（kind=IMAGE）并返回消息 ID，失败发 `bridge.error`。
- 前端：自有桥聊天详情输入框旁新增图片按钮（系统 `OpenDocument` image/*），复制到 `cache/chatdesk_out`，当前输入作 caption；本地图片预览气泡 PENDING→SENT/FAILED，保留图片路径；`ChatDeskLine` 新增 msgType/mediaPath；入站图片仍显示 `[图片]` 占位，不做下载。
- 全套 17 项 JVM/Robolectric 测试通过（新增待发图片本地预览/发送或失败状态测试）。真实上传发送需本人手机验证。

## 4.5.0 · 自有桥历史同步与会话回填

- Rust 自有桥 `on_event_for(&[EventKind::HistorySync])`：读取 `LazyHistorySync.get()`，逐 `conversation` 解析 `HistorySyncMsg` 的 key/id/from_me/participant/push_name/message_timestamp 与文本/媒体类型；跳过 protocol/reaction 控制消息；发出自有 `chat.history` 与 `history.progress`。
- 前端：契约新增 `ChatHistory`/`HistoryProgress`；`ChatDeskBridgeCacheOps.applyHistory` 合并会话名称、归档、置顶、未读数、最近时间与消息（按 ID 去重、按时间排序、每会话 800 条）；主列表与真实会话页实时刷新，主列表显示“历史同步 xx% · 类型”。
- 全套 16 项 JVM/Robolectric 测试通过。只回填历史文本/类型占位，不下载媒体正文；真实历史同步需本人手机配对后验证。

## 4.4.0 · 主界面接入真实会话、文本解包与类型预览

- 主 ChatDesk 聊天列表新增“真实 WhatsApp”分区，直接用 `ChatDeskBridgeManager.cache.threads` 渲染真实桥会话（“真实”标记、时间、预览），点击进入 `Screen.BridgeChat` 自有聊天详情；有真实会话时不再显示空状态；本机工作台会话在同一列表的“本机工作台”分区。
- Rust 自有桥：文本提取从外层 `ctx.message` 改为 `base = get_base_message()` 的 `text_content()`，修复包裹文本被误判 `UNSUPPORTED`；`msgType` 识别 IMAGE/VIDEO/AUDIO/DOCUMENT/STICKER/LOCATION/CONTACT/TEXT；其他 protocol 控制消息不再生成空 message.received。
- 前端：非文本消息气泡/预览显示 `[图片]`等中文标签；旧缓存中的 `[UNSUPPORTED]`/空入站气泡在加载时迁移为 `[暂不支持的旧消息]`。
- 全套 15 项测试通过（新增非文本预览测试）。未接入历史同步，仍不能回填旧聊天或还原此前误判消息原文。

## 4.3.0 · 入站表情、编辑与撤回（前后端同步设计）

- Rust 自有桥：`on_message` 先识别 `reaction_message`、`protocol_message.edited_message`、`protocol_message.type == REVOKE`，分别发出 ChatDesk 自有 `message.reaction` / `message.edited` / `message.revoked` 信封，不再误当作空文本。
- 前端：`ChatDeskBridgeContract` 同步新增 Reaction/Edited/Revoked 解析与 reducer；`ChatDeskBridgeManager` 消费并持久化；`ChatDeskBridgeCacheOps.applyRemoteReaction/Edit/Revoke` 更新气泡表情、正文/“已编辑”与“此消息已撤回”，同步会话预览；迟到事件不复活已撤回消息。
- 全套 14 项 JVM/Robolectric 测试通过；真实入站事件需本人手机配对后验证。

## 4.2.0 · 自有桥消息反应、编辑与撤回

- 自有 Rust 新增 JNI `nativeSendReaction`（`send_reaction_raw`，支持私聊/群聊/自己消息）、`nativeEditMessage`（`EditRequest`，限自己文本消息）、`nativeRevokeMessage`（`revoke_message_raw` + Sender）；失败发 `bridge.error`。两份 `.so` 各导出 13 个自有 JNI 符号，无 Wupp 符号。
- 前端：点气泡打开操作面板，快捷表情回应/清除；自己的消息可编辑或确认撤回，成功后显示“已编辑/此消息已撤回/表情”，会话预览同步；发送中的临时消息禁止操作。
- 测试：新增本地反应/编辑/撤回缓存测试与回归共 13 项通过。尚未处理其他设备发来的入站反应/编辑/撤回；历史同步、媒体、投票、联系人、群组、状态、隐私、通话待后续迁移。

## 4.1.0 · 自有桥消息回执与断开事件

- 自有桥 Rust：订阅 `whatsapp-rust` Receipt/Disconnected 事件，新增自有 `message.receipt`（ids/status/chatJid/senderJid/timestamp）与 `bridge.state` 断开原因；重新构建 x86_64、arm64-v8a 自有库。
- 前端：`ChatDeskBridgeEvent.Receipt` 解析、reducer 与缓存 `applyReceipt` 只升级自己发出消息的状态（SENT→DELIVERED→READ→PLAYED），不降级、不改对方消息；聊天气泡显示“已送达/已读/已播放”；断开时自动停止输入并提示去连接。
- 全套 12 项 JVM/Robolectric 测试通过。范围仍为连接/配对/文本/回执；历史同步、媒体、投票、联系人、群组/频道、状态、隐私、搜索与通话待后续在自有桥迁移。

## 4.0.0 · 自有 Rust 协议桥核心

- 新增 `rust/chatdesk-bridge`（`chatdesk-bridge` crate → `libchatdesk_bridge.so`），只依赖公开 `whatsapp-rust`、SQLite 存储、`tokio`、`jni`、`serde_json` 等；自有 `com.ctomall.chatdesk.bridge.ChatDeskNativeBridge` 10 个 JNI 入口与 `BridgeEventListener` 回调。
- 前端自有契约 `ChatDeskBridgeContract.kt`：解析 `{"schema":1,"type":"...","payload":{...}}` 信封并 reducer 到不可变状态；新增 `ChatDeskBridgeManager`、`ChatDeskBridgeScreens.kt`（连接页、真实会话列表、聊天详情），状态与缓存仅消费自有事件。
- 移除 Wupp 参照原型的 `app/src/bridge`（3 个 `.so`、资产/清单）、`com.wa.bridge.whatsbridge`、13 个 Wupp 前端文件与对应测试；release APK 内仅 `libchatdesk_bridge.so` 与 AndroidX 基础库。
- 验证：Rust `cargo check` + x86_64/arm64-v8a release 构建成功，`llvm-nm` 验证 JNI 导出无 Wupp 符号；Kotlin 契约/reducer/缓存测试与回归共 11 项通过；release APK 的 `lib/`/`assets/` 审计无 Wupp 条目；Android 16 x86_64 headless 模拟器安装启动后进入自有桥连接页，界面显示 `chatdesk-bridge/0.1.0`、`companion session started` 且进程无崩溃（证据 [v4.0.0 模拟器截图](docs/evidence/v4.0.0-own-bridge-emulator.png)）。真实账号配对与收发未在自动化环境验证。

## 历史：Wupp 参照原型记录（已弃用，prerelease）

> v2.4.0–v3.4.0 曾把 Wupp v1.1.2 预编译桥打包进 ChatDesk 作为交互参照；这些发布已全部转为 prerelease 并取消 Latest，保留仅供查阅，不再作为正式升级目标，也不要再以它们作为协议桥实现基线。以下早期段落仅作历史记录。

## 3.4.0 · 全局搜索与备份/恢复（P6c-b1）

- 全局搜索：`WuppLocalTools.searchEverything` 搜索本机已同步消息、会话、联系人、群组/社区、频道、真实状态，按类别展示并可跳转；只读缓存，不联网。
- 备份/恢复：`WuppBackup` 导出带 `formatVersion` 的明文 JSON（会话/消息/联系人/群组/频道/状态）；系统 `CreateDocument`/`OpenDocument` 选择文件；导入先校验并弹窗确认，再 `WuppDataStore.replaceData` 替换缓存；不包含登录凭据、原生数据库、草稿、常用语、隐私开关或本机工作台数据。
- 全套 24 项 JVM/Robolectric 测试通过。仍待 P6c-b2：定时消息、多账号、输入状态发送。

## 3.3.0 · 官方分享发布状态与状态查看者（P5c2）

- 真实状态页新增“发布新状态”：文字与图片/视频通过 `ACTION_SEND` 交给官方 WhatsApp（`com.whatsapp` → `com.whatsapp.w4b` → 系统选择器）；媒体复制到 `cache/status_share_*` 经 FileProvider 临时授权；与 Wupp v1.1.2 一样不通过协议桥直接发状态，实际发布需在官方 App 确认。
- 解析 `RECEIPT` 中 `status@broadcast` 的 `READ`/`PLAYED` 查看回执，记录 `viewers: viewerJid → timestamp`；自己的状态查看器显示查看者列表/时间/人数。
- 全套 23 项 JVM/Robolectric 测试通过；真实分享发布与查看者回执需在装有官方 WhatsApp 的本人手机验证。

## 3.2.0 · 会话内搜索、草稿与常用语（P6c-a）

- 真实会话顶栏新增搜索：`WuppLocalTools.searchMessages` 按正文/说明/文件名/发送者/MIME/消息类型过滤，大小写不敏感，空结果提示；不额外请求网络。
- 每会话草稿自动保存至本机 `wupp_drafts`（`draft:<jid>`），离开返回可恢复，发送后清空；输入框旁常用语面板支持插入、添加、删除、恢复默认（`wupp_quick_replies`）。
- 定时消息、全局搜索、备份/导入、多账号与输入状态发送仍待 P6c-b。全套 22 项 JVM/Robolectric 测试通过。

## 3.1.0 · 隐私与在线设置（P6b）

- “连接 WhatsApp”页面新增“隐私与在线设置”：幽灵在线（`nativeSetGhostPresence`）与发送已读回执开关，偏好保存在 `wupp_privacy`。
- 幽灵在线在桥初始化及运行中切换时调用原生接口；不承诺服务端绝对隐身或零风控。
- 关闭“发送已读回执”后，打开真实会话与查看状态只在本机标记已读/已查看，不再调用 `nativeMarkReadManual`；开启时保持原有真实回执。已发出的回执不可撤回。
- 当前不主动发送输入/录音状态，输入提示隐藏待后续输入状态功能接入；草稿/搜索/定时/备份等仍待 P6c。全套 21 项 JVM/Robolectric 测试通过；真实隐私效果需本人手机验证。

## 3.0.0 · 真实会话管理（P6a）

- 真实会话详情新增操作条：置顶/取消置顶、静音/取消静音、归档/取消归档；调用 `nativePinChat`/`nativeMuteChat`/`nativeArchiveChat`，只在成功后更新本机；失败提示原因。
- 解析 `CHAT_META_UPDATE` 的 `PIN`/`MUTE`/`ARCHIVE` 事件；会话列表读取本机置顶排序、静音/归档标记。
- P6b/P6c 仍待：隐藏已读/输入状态、幽灵在线、草稿/常用语接入真实会话、定时消息、搜索、备份、多账号等。全套 20 项 JVM/Robolectric 测试通过；真实操作需本人手机联网验证。

## 2.9.0 · 真实状态查看、回复与反应（P5c）

- 真实会话右上角新增“真实状态”：解析 `STATUS_UPSERT` 到 `WuppStatus`，列表显示发送者、时间、文字/媒体占位、未查看标记；媒体状态复用 `MEDIA_DOWNLOAD_STATUS`/`MEDIA_DOWNLOADED`，支持图片预览、文件状态与下载。
- 深色全屏状态查看器：查看时调用 `nativeMarkReadManual("status@broadcast", sender, statusId)`；他人状态可点表情发送 `nativeSendStatusReaction`，输入文字发送 `nativeSendStatusReply`（进入与对方的聊天）；解析 `STATUS_REACTION` 更新反应显示。
- P5c 范围不含通过官方 WhatsApp 发布新状态与状态查看者列表，归 P5c2。全套 19 项 JVM/Robolectric 测试通过；真实状态收发/回执仍需本人手机联网验证。

## 2.8.0 · 群组、社区与频道（P5b）

- 真实会话右上角新增“群组与频道”，显示从 `GROUPS_SYNC_BATCH`/`NEWSLETTERS_SYNC_BATCH` 获得的本人已加入群组、社区父群与已订阅频道；支持刷新同步。
- 群资料页按需调用 `nativeGetGroupInfoJson` 读取简介、锁定/仅管理员发言、社区父群、成员数、邀请链接与成员列表；成员显示管理员/群主标识，支持手动刷新。已解析 `CHAT_META_UPDATE` 的 `GROUP_NAME`/`GROUP_ANNOUNCE` 实时更新名称与管理员发言状态。
- 频道显示名称、简介、静音与头像路径；与联系人头像一样仅解码本机路径。
- P5b 为只读同步与资料查看；群组/社区/频道管理动作（创建、改名、成员增删升降、邀请、退群、发帖）归 P5b2。全套 18 项 JVM/Robolectric 测试通过；真实群/频道同步需本人手机联网验证。

## 2.7.0 · 真实联系人与资料（P5a）

- 真实会话右上角新增“联系人”：显示本人资料卡（JID、手机号、推送名、关于、头像、用户名）与联系人列表，可搜索、查看详情。
- 连接 WhatsApp 后自动请求一次 `nativeSyncContactsAndAvatars("")` 并读取 `nativeGetOwnProfileJson`；可手动再次同步、刷新自己的资料或联系人头像 `nativeFetchFullProfilePicture`。
- 解析 `CONTACTS_SYNC_BATCH`、`PROFILE_UPDATE`（含 removed 清空头像/关于）到 `WuppContact`/`WuppProfile`；头像仅用本机路径解码显示，无头像时用姓名首字母。
- 联系人资料页可打开已有会话、刷新头像、执行真实 `nativeSetContactBlocked` 拉黑/解除拉黑并提示结果；失败不伪装成功。
- 测试：联系人/资料/拉黑/本人资料状态测试新增，全套 17 项 JVM/Robolectric 通过。真实同步与拉黑需在本人手机联网验证；无头模拟器不能直连 WhatsApp。
- 后续：群组/频道/社区、状态发布与查看等仍归 P5b/P5c。

## 2.6.0 · 真实媒体收发（P4a）

- 已连接的真实会话新增附件按钮：系统文件选择器选图片/视频/音频/文件，可带说明与引用；`nativeSendMediaMessage` 发送，本机 PENDING→SENT/FAILED 并可重试；发出前复制到应用缓存，图片即时预览。
- 收到媒体消息提供“下载媒体”按钮，调用 `nativeRequestMediaDownload`；解析 `MEDIA_DOWNLOAD_STATUS`（DOWNLOADING/FAILED/reason）与 `MEDIA_DOWNLOADED`（localPath/fileSize/mimeType/mediaType）；下载成功后图片显示预览，视频/音频/文件显示可点按的系统打开卡片。
- `FileProvider` 新增缓存/文件目录授权；本机文件仅通过临时 URI 授权给用户选择的查看应用。
- 测试：媒体字段/下载状态/下载完成/本地出站入队/失败状态与全套回归共 16 项 JVM/Robolectric 通过。真实联网媒体上传/下载仍需在本人手机验证；无头模拟器不能直连 WhatsApp。
- 后续：语音录制、应用内音视频播放器、相机、贴纸、View Once 完整流程、媒体压缩与自动下载策略。

## 2.5.0 · 真实投票（P3b）

- 已连接时，真实会话顶栏“发起投票”：问题和每行一个选项（2–12 个），可切换单选/多选，调用 `nativeSendPoll` 发送；成功后本机显示投票卡片并等待真实事件。
- 解析 `MESSAGE_UPSERT` 的 `pollOptions`/`pollSelectable`、`POLL_OPTIONS`（选项补充）与 `POLL_VOTE`（每个投票人最新选择覆盖旧值，空选择为撤回）；详情气泡显示问题、选项、票数、占比与参与人数。点击选项调用 `nativeVotePoll`：单选立即提交/再点撤回，多选勾选后提交。
- 测试：新增 poll options/votes/local poll 存储测试；全套 15 项 JVM/Robolectric 测试通过。真实投票发送与票数仍需在有网络的本人账号上验证；当前无头模拟器不能直连 WhatsApp。

## 2.4.0 · 真实协议桥 P1 + 消息只读同步 P2

- 设置 → 已关联的设备 → 连接 WhatsApp（或设置页右上角二维码图标）进入 `WuppLinkScreen`。
- 使用随包的 Wupp v1.1.2（MIT）Rust 库初始化真实会话：请求二维码/手机号配对码，监听 `QR`、`PAIR_CODE`、`CONNECTION_STATE`（`PAIRED`、`CONNECTED`、`QR_EXPIRED`、`CONNECT_FAILURE`、`RATE_LIMITED`、`LOGGED_OUT` 等），支持断开、重连与确认后退出登录。
- P2 在原生事件流上新增只读消息模型（`WuppDataStore`）：处理 `MESSAGE_UPSERT`、`MESSAGE_EDIT`、`MESSAGE_REVOKE`、`MESSAGE_REACTION`、`RECEIPT`、`CONTACTS_SYNC_BATCH`、`HISTORY_SYNC_BATCH`，持久化到 `filesDir/wupp_ui_cache.json`。连接页有“查看真实会话”入口；会话列表与会话详情只读显示文本/类型、反应、编辑/撤回标记与回执图标。真实聊天 tab 仍是本机工作台，发送、媒体、群组、通话和已读上报按审计 P3–P7 逐项实现。
- P3 核心：真实会话详情已有输入框；文本通过 `nativeSendTextMessage` 发送并支持引用回复，先显示本机 PENDING 气泡，成功后 SENT，失败保留原文、显示原因并可重试。点击消息可回复/表情反应/复制；自己的文本可编辑或确认后撤回；打开会话时通过 `nativeMarkReadManual` 发送最近 25 条来消息的手动已读回执。投票与媒体/群组等后续能力尚未完成。
- 已确认 x86_64 `.so` 导出全部 79 个 JNI 函数；应用现已声明并调用会话相关子集。
- 模拟器实测（P1）：原生库加载、`whatsapp-rust` 初始化与连接尝试成功；当前无头模拟器直连 `web.whatsapp.com` 超时，因此尚未完成真实二维码/配对码握手。超时会在界面如实显示并提供重试，不显示虚假二维码。P2 核心事件规约与只读会话 UI 已由 Robolectric 测试覆盖；真实账号历史同步需在有可用网络的手机上配对后确认。
- 非官方客户端可能违反 WhatsApp 服务条款并导致账号限流或受限，请只绑定本人账号，不用于群发或骚扰。

## 已恢复的 2.0.3 页面

- 聊天：会话列表、归档入口、未读标记、搜索、会话详情、附件分享、常用语、表情、联系人资料、安全提醒、静音/锁定/拉黑/举报（本机标记）、清空记录、复制记录。
- 通话：快捷操作、特别关注、搜索联系人、数字键盘、回电日程、拨号记录、清空记录。
- 更新：文字近况、7 种背景、全屏查看、前后切换、编辑、删除和系统分享。
- 工具：本机统计、目录、推广文案、常用语、问候/离开文案、列表、账户与设置、在线更新、Wupp 离线桥检查。
- 设置中心：设备、账户、隐私、列表、聊天/外观、活动、通知、存储、社交关联、关于、搜索设置、全部主题与交互动效。

## 与 Demo 的区别

- **没有预置数据**：联系人、会话、消息、通话和近况首次安装均为空。可新建本机联系人和文字记录。
- **没有假回执/假通话**：文字记录标记为“本机”，不显示送达/已读；拨号请求通过 `ACTION_DIAL` 交给系统拨号器，界面如实显示“已请求打开”；回电通过系统日历新建事件，由用户确认保存。
- **附件走系统分享**：图片或文件由系统文件选择器选取，经系统分享面板交给其他应用，不上传到 ChatDesk。
- **未连接的服务如实说明**：WhatsApp 登录已进入第一阶段真实接入；消息、推送、商品目录、群组、云同步等尚未接入，对应入口显示说明或本机空状态，不展示虚构内容。

## 升级兼容

保留 2.0.3 数据模型并新增本机联系人、特别关注和推广文案字段。首次运行 2.3.0 时，从 2.2.0 的 `workspace_v2` 导入联系人、会话记录、常用语、近况、草稿（合并为“本机草稿”会话）、拨号请求和问候/离开文案；同时从旧 `state_v1` 保留 2.0.3 中用户自行写入的文字记录和近况到“旧版本机记录”。不重新导入旧版 Demo 的预置示例。

## 构建与发布

JDK 17、Android SDK 36、Node.js 22。`./gradlew :app:testDebugUnitTest :app:assembleRelease`，配置原签名后运行 `node tools/make-release.mjs`。更新 [version.properties](version.properties) 和 `release-notes/v<版本>.md`，推送同版本标签，[发布任务](.github/workflows/release.yml) 执行测试、签名并生成 Release、`update.json`。应用核对清单、摘要、包名、版本及签名后交给系统安装器。

签名说明见[签名说明](signing/README.md)。[旧版验证记录](docs/QA.md) 仅对应 2.0.x。

Wupp v1.1.2 的 Rust 原生库按需加载，仅查询离线状态，不初始化账号；许可见 [Wupp MIT](app/src/bridge/assets/Wupp-MIT.txt)。
