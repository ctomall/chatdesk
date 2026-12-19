# ChatDesk 自有 Rust 协议桥改造（方向纠正）

日期：2026-12-18

## 结论

用户明确要求：**不是接入 Wupp，而是借鉴 Wupp 与 whatsapp-rust 的交互方式，改造 ChatDesk 自己的 WhatsApp Rust 协议桥与前端的交互方式。**

因此 v2.4.0–v3.4.0 中把 Wupp v1.1.2 的预编译 `libwhatsbridge_rs.so` 及其 JNI/身份直接打包进 ChatDesk 的做法，仅能作为交互参照原型，**不能作为最终 ChatDesk 协议桥，也不再走正式升级通道**。

## 已执行的纠正动作

- GitHub 上 `v2.4.0` 至 `v3.4.0` 共 11 个 Wupp 参照原型发布已改为 **prerelease** 并取消 Latest 指针。
- `repos/ctomall/chatdesk/releases/latest` 已恢复为 **v2.3.0**（纯本机工作台，不含 Wupp 桥）。旧正式用户不会被自动升级到 Wupp 包装版。
- 新任务树 `tree-19cd48bacdfc534d`「ChatDesk 自有 Rust 协议桥改造」接管目标；旧树中依赖 Wupp 桥的后续功能（P4b/P5b2/P6c/P7）暂停，不再继续堆叠。
- 目标已改为：自有 Rust crate + 自有 JNI/事件协议 + 自有资源与前端契约，基于公开的 `whatsapp-rust` 库；不打包 Wupp 二进制、不引用 Wupp 代码/身份。

## 当前耦合点审计（待移除）

| 位置 | 现状 | 处置 |
| --- | --- | --- |
| `app/src/bridge/jniLibs/{arm64-v8a,armeabi-v7a,x86_64}/libwhatsbridge_rs.so` | Wupp v1.1.2 预编译库，共约 47 MB | 由自有 `libchatdesk_bridge.so` 替换，最终 APK 不得包含 `libwhatsbridge_rs.so` |
| `app/src/main/java/com/wa/bridge/whatsbridge/*.kt` | Wupp 包名、`Whatsbridge` JNI 声明与 `NativeBridgeCallback` | 改为 `com.ctomall.chatdesk.bridge.ChatDeskNativeBridge` 等自有类型 |
| `app/src/bridge/assets/Wupp-MIT.txt`、sourceSet `bridge`、applicationIdSuffix `.bridge`、versionNameSuffix `-wupp112` | Wupp 身份/资源/构建变体 | 删除 Wupp 资产与后缀；参考库许可说明仅保留第三方声明，不再作为 Wupp 打包 |
| `WuppBridgeManager` / `WuppDataStore` / `Wupp*Screen` 等 13 个文件 | 前端以 Wupp 事件名/状态和命名组织 | 改为 ChatDesk 自有 bridge 契约与状态流，界面标识/交互由 ChatDesk 自己定义 |
| README、release-notes v2.4.0–v3.4.0、审计文档 | 把 Wupp bridge 包装版描述成正式功能 | 顶部标注为参照原型/已弃用；正式说明以自有桥版本为准 |

## 目标架构

1. **自有 Rust crate**：计划位于 `chatdesk-native/rust/chatdesk-bridge`，crate 名 `chatdesk-bridge`，`cdylib` 输出 `libchatdesk_bridge.so`。依赖公开的 `whatsapp-rust`（MIT）与 SQLite 存储，只学习 Wupp 的连接/事件/限流交互模式，不复制 Wupp 实现。
2. **自有 JNI 边界**：包名 `com.ctomall.chatdesk.bridge`，类 `ChatDeskNativeBridge`；Rust 导出 `Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_*`。每个入口有明确生命周期/线程契约与错误码，JNI 层只做参数转换与投递，不在 UI 线程阻塞。
3. **自有事件协议**：统一信封 `{"schema":1,"type":"...","payload":{...}}`；事件类型与载荷由 ChatDesk 定义，例如 `bridge.state`、`pairing.qr`、`pairing.code`、`message.received`、`message.status`、`sync.batch`、`error`。前端只消费信封，不依赖 Wupp 的内部事件名。
4. **前端单向数据流**：`ChatDeskBridge` 接口 → 事件/命令层 → 不可变状态 reducer → Compose UI。借鉴 Wupp 的：单伴随会话、事件驱动解耦、连接/配额/限流状态显式化、媒体有界并发与失败重试、隐私开关集中管理；界面与状态命名、资源、交互按 ChatDesk 自有设计实现。
5. **分阶段迁移**：先自有桥核心（初始化、QR/配对码、连接状态、文本收发、断开/退出），再按单版本单能力迁移历史同步、媒体、投票/回执、联系人/群组/频道、状态、会话管理、隐私与通话；每步独立测试与发布。

## 验收口径（v4.0.0 自有桥首个版本）

- APK 的 `lib/` 中不再有 `libwhatsbridge_rs.so`；`assets/` 不再包含 Wupp 资产；源码/JNI 符号无 `com.wa.bridge.whatsbridge`。
- 自有 `libchatdesk_bridge.so` 能导出并加载自己的 JNI 符号；Rust crate 不依赖 Wupp 任何源码或二进制。
- 前端连接/配对/状态/文本收发走自有 `ChatDeskBridge` 契约；核心单元测试与 Robolectric 回归通过。
- 构建脚本可复现，记录 Rust/NDK 版本、crate 版本、目标 ABI 与 `.so` 哈希。
- 真实账号扫码/配对与收发仍以本人手机联网验证为准；无头模拟器不能直连时如实标注，不宣称已验证。

## 下一步（立即）

1. 在 `chatdesk-native/rust/chatdesk-bridge` 创建自有 crate，先用 `whatsapp-rust` 的公开 `Bot`/`Client` API 实现最小连接状态机与自有 JNI 导出。
2. 用本机 NDK 编译至少 x86_64（模拟器）与 arm64-v8a（真机）产物，检查导出符号与依赖。
3. 前端替换 Wupp JNI 声明为自有 `ChatDeskBridge`，用自有事件信封重接连接页与文本收发；通过“APK 无 Wupp .so/包名”检查后再发布 v4.0.0。

## 首轮落地进展（Round 13，尚未发布）

- 新增自有 Rust crate：`rust/chatdesk-bridge`（包名 `chatdesk-bridge`，动态库 `libchatdesk_bridge.so`），仅依赖公开的 `whatsapp-rust`（MIT，`hanzalaramz/whatsapp-rust` rev `3aedaa…`）与 SQLite 存储、`tokio`、`jni`、`serde_json`；没有引用 Wupp 源码或二进制。
- `src/lib.rs` 定义自有 JNI 包 `com.ctomall.chatdesk.bridge.ChatDeskNativeBridge` 与自有回调 `BridgeEventListener.onEvent(type, envelopeJson)`，实现首批入口：`nativeVersion`、`nativeInit`、`nativeConnect`、`nativeRequestPairCode`、`nativeDisconnect`、`nativeShutdown`、`nativeIsConnected`、`nativeIsLoggedIn`、`nativeOwnJid`、`nativeSendTextMessage`。事件信封为 `{"schema":1,"type":"...","payload":{...}}`。
- 自有事件类型首批：`bridge.state`、`pairing.qr`、`pairing.code`、`message.received`、`message.sent`、`bridge.error`。
- 新增 Android 侧自有契约：`app/src/main/java/com/ctomall/chatdesk/bridge/BridgeEventListener.kt`、`ChatDeskNativeBridge.kt`、`ChatDeskBridgeContract.kt`（纯 Kotlin 解析/不可变 reducer，不依赖 Wupp 类型）；尚**未**接入现有连接页/主管理类。
- 构建脚本：`rust/chatdesk-bridge/build-android.ps1`（本机 NDK 29、Rust 1.100.0、MSYS2 MinGW 作为 Windows 宿主链接器；目标 `x86_64-linux-android`、`aarch64-linux-android`）。
- 已验证：`cargo check --offline --target x86_64-linux-android` 通过；x86_64 release 动态库构建成功（22,224,688 bytes，SHA-256 `fd8f0a3c243441e705339cc74e99d987773405898f4e15b561a056305681f2f9`），`llvm-nm` 显示 10 个自有 JNI 符号，无 `Java_com_wa_bridge` 符号。Kotlin 契约解析/reducer 新增 3 项 Robolectric 测试通过。
- arm64-v8a release 动态库也已构建成功（19,029,536 bytes，SHA-256 `3c599911580d1937b495b5c1f4d3e847efcf4be30e37232d2024883ac3302e0a`），`llvm-nm` 验证同一套 10 个 `Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_*` 导出符号、无 `Java_com_wa_bridge` 符号。两份产物暂存于本机 `rust/chatdesk-bridge/prebuilt/`（已 gitignore，尚未打进 APK）。
- 下一步：把自有库装入新的非 Wupp 构建，重写连接与文本收发前端主链路并移除 Wupp `.so`/包名；再发布 v4.0.0。

## Round 14 落地：自有桥前端接入与 Wupp 移除（v4.0.0）

- 已删除 `app/src/bridge`（3 个 Wupp `.so`、`Wupp-MIT.txt`、bridge 清单）、`app/src/main/java/com/wa/bridge/whatsbridge`、全部 13 个 `Wupp*.kt` 与旧 Wupp 测试；`app/build.gradle.kts` 移除 bridge sourceSet/sourceSet release 注入/`testBuildType`/`-wupp112` 变体。main/test 源码中 `Wupp|whatsbridge|com.wa.bridge` 引用数为 0（历史 docs 与 release notes 保留背景说明）。
- 新增前端 `ChatDeskBridgeManager.kt`（自有事件 → 不可变状态/reducer + 本机会话缓存 `chatdesk_bridge_ui.json`，发送中/已发送/失败状态）、`ChatDeskBridgeData.kt`（纯缓存变换）与 `ChatDeskBridgeScreens.kt`（连接页二维码/手机号配对码、真实会话列表、文本聊天详情）。`BridgeCard`、设置说明、`Store.kt`/`ChatDeskApp.kt` 路由均切换到自有桥类型；新增 `ChatDeskBridgeCacheTest` 2 项与契约测试 3 项，共 11 项测试通过。
- 自有 `libchatdesk_bridge.so` 已放入 `app/src/main/jniLibs/{arm64-v8a,x86_64}`（git 跟踪）。官方 v4.0.0 APK 52,694,206 bytes，SHA-256 `64e25ab73d4fd9cebbbef7cc7a66bc5c2783baa0b63f7ad1c3e6029506f796df`（Actions run `50300414809`；本地构建哈希 `8c69d90d…`）；`lib/` 仅含自有 `libchatdesk_bridge.so` 与 AndroidX 基础库，`assets/` 无 Wupp 条目，官方 APK 内 `wupp|whatsbridge` 命名条目为 0；v2/v3 签名与旧版证书一致，zipalign 通过；v2.3.0 官方更新器实测发现 v4.0.0。
- Android 16 x86_64 headless 模拟器（glassx-smoke）安装并启动 v4.0.0，从设置 → 连接 WhatsApp 进入 ChatDesk 真实连接页：显示 `ChatDesk 自有协议桥`、`chatdesk-bridge/0.1.0`、`正在连接` / `companion session started`，进程保持存活无 FATAL/UnsatisfiedLink。无可用外网，未显示二维码、未完成真实配对。证据：`docs/evidence/v4.0.0-own-bridge-emulator.png`（1080×2400，SHA-256 `8315a6c340b4a2c2a7ff2bf513dc8b97aa5461d40241954faeb1c54cfc911de3`）。
- 仍待：本版本只覆盖连接/配对/文本收发；历史同步、媒体、投票、回执、联系人、群组/频道、状态、隐私、通话与搜索等需在自有桥上逐项迁移；armv7 暂缺；真实扫码/手机号配对与收发需本人手机验证。

## Round 15：自有桥消息回执与断开事件（v4.1.0）

- Rust `rust/chatdesk-bridge/src/lib.rs`：注册 `on_event_for(&[EventKind::Receipt, EventKind::Disconnected])`；Receipt 的 Delivered/Read/Played/Sender 映射为自有 `message.receipt` 事件（ids/status/chatJid/senderJid/timestamp），其他回执类型忽略；Disconnected 发出 `bridge.state`（state=disconnected + 原因）并清除 connected 标志。
- 重新构建自有动态库：x86_64 22,229,040 bytes SHA-256 `77e06a85535196c28464604606b4849eb0cdbe110801f348bcce7a44987ab828`；arm64-v8a 19,032,352 bytes SHA-256 `b1d2eaaf1a0bbe0cc372b1f76563475c225337914390639fec1ae1ce98c0717b`；JNI 符号与无 Wupp 引用属性不变。
- 前端 `ChatDeskBridgeContract.kt` 新增 `ChatDeskBridgeEvent.Receipt`；`ChatDeskBridgeData.applyReceipt` 对本人消息按 SENDING<SENT<DELIVERED<READ<PLAYED 只升不降；`ChatDeskBridgeManager` 消费回执并持久化；聊天气泡显示已送达/已读/已播放。
- 测试：契约新增 receipt 解析/状态断开；缓存新增回执升级/不降级/忽略未知与对方消息测试；全套 12 项通过。
- **v4.1.0 正式发布**：Actions run `50301999497` 成功；官方 APK 52,698,558 bytes，SHA-256 `5acd9352c89fbebce7d8bdd221f7f9ef966f0d28ee9cc30a4fde8f5c49b93aa4`（本地构建 `f193b532…`）；v2/v3 签名、zipalign 通过；官网 APK lib 仅含新版自有 `libchatdesk_bridge.so`（arm64 19,032,352 / x86_64 22,229,040），`wupp|whatsbridge` 命名条目 0；v4.0.0 官方更新器实测发现 v4.1.0。

## Round 16：自有桥消息反应、编辑与撤回（v4.2.0）

- Rust 新增 `nativeSendReaction(chatJid, messageId, fromMe, senderJid, emoji)`（`wa::MessageKey` + `client.send_reaction_raw`；群聊/状态带 participant）、`nativeEditMessage(chatJid, messageId, newText)`（`MessageId::new` + `MessageRef::new(..., true)` + `EditRequest`）、`nativeRevokeMessage(chatJid, messageId)`（`revoke_message_raw(jid, id, RevokeType::Sender)`）；仅成功返回 JNI true，失败发自有 `bridge.error`。
- 新库：x86_64 22,694,704 bytes SHA-256 `40cca347a99d2f50fe2d95c226eeec47520bb4817538188abeac8ee71da044a1`；arm64-v8a 19,426,976 bytes SHA-256 `63d5ecb4147ebc837cfd732c96fb4d19c838d37c4d4e8d122a62468313255e4a`；`llvm-nm` 各 13 个自有 JNI 导出（含 Edit/Revoke/SendReaction），无 Wupp 符号。
- 前端 `ChatDeskNativeBridge` 新增 3 个包装；`ChatDeskLine` 新增 reaction/edited/deleted；`ChatDeskBridgeCacheOps` 新增 `applyLocalReaction/applyLocalEdit/applyLocalRevoke`（仅本人消息可改，保留原文本供本机灰色显示，更新会话预览）；`ChatDeskBridgeManager` 新增 `sendReaction/editMessage/revokeMessage`（成功才更新缓存，失败 Toast）；聊天详情点击气泡打开操作面板/编辑/撤回确认对话框。
- 测试：缓存新增本地反应/编辑/撤回与“不改对方消息”测试，全套 13 项通过。尚未处理入站反应/编辑/撤回事件。
- **v4.2.0 正式发布**：Actions run `50303665729` 成功；官方 APK 53,573,822 bytes，SHA-256 `04775d4c243d08ddd12bd931ce1486544519e177238253868af22b5cdb28701b`（本地构建 `807fe105…`）；v2/v3 签名、zipalign 通过；官方 APK lib 仅含新版自有 `libchatdesk_bridge.so`（arm64 19,426,976 / x86_64 22,694,704），`wupp|whatsbridge` 命名条目 0；v4.1.0 官方更新器实测发现 v4.2.0。

## Round 17：入站表情/编辑/撤回（前后端成对设计，v4.3.0）

- 按用户要求“前端和协议桥一块设计开发”：同一版本同时定义 Rust 事件产出、Kotlin 事件契约、缓存 reducer 和界面渲染，不让前后端各自解释不同字段。
- Rust `on_message` 解析 `base.reaction_message`（key.id/text）→ `message.reaction`；`protocol_message.edited_message`（key.id + text_content）→ `message.edited`；`protocol_message.type == REVOKE`（key.id）→ `message.revoked`；命中后直接 return，不再发出空文本 `message.received`。
- 前端契约新增 `Reaction/Edited/Revoked` 事件；缓存新增 `applyRemoteReaction/Edit/Revoke`（仅更新目标消息，撤回清空表情、预览改“此消息已撤回”，已撤回不被迟到编辑/表情复活）；复用现有气泡渲染展示表情、“已编辑”、“此消息已撤回”。
- 新库：x86_64 22,704,176 bytes SHA-256 `03888769d139645c490c149465024a526ba75bc8508ae3714e826d906966f877`；arm64-v8a 19,435,680 bytes SHA-256 `aa41fccac7f73d7b56b2403257056e9f59619827679b679beb4d5417d35e198c`；仍 13 个自有 JNI 导出、无 Wupp 符号。
- 测试：新增三事件解析 + 远端反应/编辑/撤回缓存测试（含撤回后不复活），全套 14 项通过。

## Round 18：真机会话显示修复与主界面融合（v4.4.0）

- 真机反馈（截图证据）：自有桥已连接 `256766432426:32@s.whatsapp.net`，真实会话列表仅有 `70760223740145@lid` 一条 `[UNSUPPORTED]`；主 ChatDesk 列表仍“还没有会话”。原因：①主列表只渲染本机工作台，真实桥会话仅在二级“真实会话”屏；②未实现历史同步，只显示连接后事件；③入站文本提取用了外层 `ctx.message`，包裹消息返回 None 而落入 UNSUPPORTED；④非文本/其他协议消息也落入 UNSUPPORTED 且生成空文本会话。
- 修复：①`TabScreens.ChatsTab` 读取 `ChatDeskBridgeManager.cache.threads`，新增“真实 WhatsApp”分区 + `BridgeThreadRow`（真实标记/时间/预览）点击进入 `Screen.BridgeChat`；空状态提供“连接 WhatsApp”；本机工作台会话仍在“本机工作台”分区。②Rust `on_message` 改用 `base = get_base_message()` 的 `text_content()`，按 image/video/audio/document/sticker/location/contact 设置 msgType，其他 protocol 控制消息直接忽略。③缓存对非文本生成中文 `[图片]/[视频]/[语音/音频]/[文件]/[贴纸]/[位置]/[联系人]/[暂不支持的消息]` 预览并写入气泡文本；加载旧缓存时迁移 `[UNSUPPORTED]`/空入站文本为 `[暂不支持的旧消息]`。
- 新库：x86_64 22,704,304 bytes SHA-256 `743e4adc1c9336bf339b01577da93a6bfc22b1a3c72e6dd040db31febac77fb3`；arm64-v8a 19,436,064 bytes SHA-256 `01b8e915fc747ae8e45ffc20711c4accc9e7df63abba7684f2bd298b211ebc92`。
- 测试：缓存新增非文本中文预览测试，全套 15 项通过。仍无历史同步；旧版误判消息原文无法从缓存恢复，需后续历史同步或对方重发。
- **v4.4.0 正式发布**：Actions run `50306737018` 成功；官方 APK 53,616,190 bytes，SHA-256 `14b13c6683b6a5d3c13a7cdd05af2dd981048f67a719369fcc82cf1bfaa25c7d`（本地构建 `19f2a858…`）；v2/v3 签名、zipalign 通过；官方 APK lib 仅含新版自有 `libchatdesk_bridge.so`（arm64 19,436,064 / x86_64 22,704,304），`wupp|whatsbridge` 命名条目 0；v4.3.0 官方更新器实测发现 v4.4.0。

## Round 19：自有桥历史同步（v4.5.0）

- 用户真机反馈旧聊天不出现（v4.4.0 只显示连接后事件/旧缓存）后，本轮接入 `whatsapp-rust` 历史同步事件并与前端同版本交付。
- Rust 新增 `on_event_for(&[EventKind::HistorySync])`：`LazyHistorySync.get()` → `sync.conversations`；读取 `Conversation.id/new_jid/name/display_name/archived/pinned/unread_count/last_msg_timestamp` 与 `HistorySyncMsg.message` 的 `WebMessageInfo`；从 `key.remote_jid/from_me/id/participant`、`web.participant/push_name/message_timestamp`、`base.text_content()`/`message_kind` 生成消息；跳过 `is_control_message` 与空 UNSUPPORTED；发 `history.progress` 与逐会话 `chat.history`（含消息数组）。
- 前端：`ChatDeskBridgeEvent.ChatHistory/HistoryProgress` 解析；`ChatDeskBridgeCacheOps.applyHistory` 合并名称/归档/置顶/未读/最近时间/消息，按 id 去重、排序、每会话最多 800 条，非文本中文预览；`ChatDeskThread` 新增 archived/pinned/unread；`ChatDeskBridgeManager.historyProgress`；主列表显示进度，主列表与真实会话页随 cache 刷新；入站/发送 pending 保留线程归档置顶未读并累加未读。
- 新库：x86_64 22,838,064 bytes SHA-256 `1b312c982bab3377ea701d3c2ddb64f8dec5c861bc7e87519711c294d2b8b704`；arm64-v8a 19,542,944 bytes SHA-256 `55053b9158c16996b35bcd5569dc78645f1b13e09cba9293275b13dbd3f3345f`。
- 测试：新增 `chat.history`/`history.progress` 解析；新增历史合并/去重/元数据/图片预览测试，全套 16 项通过。真实历史下发依赖本人手机与 WhatsApp，自动化环境未验证；媒体正文下载、投票、联系人头像、群管理、状态与通话仍待。
- **v4.5.0 正式发布**：Actions run `50308421391` 成功；官方 APK 53,848,254 bytes，SHA-256 `cd6e0987f4e566b5f4e9327a820774360bbb526c44afdb4506896e576291317d`（本地构建 `8c15bd27…`）；v2/v3 签名、zipalign 通过；官方 APK lib 仅含新版自有 `libchatdesk_bridge.so`（arm64 19,542,944 / x86_64 22,838,064），`wupp|whatsbridge` 命名条目 0；v4.4.0 官方更新器实测发现 v4.5.0。

## Round 20：自有桥真实图片发送（v4.6.0）

- 继续“前端和协议桥一块设计开发”：同版本增加 Rust 图片上传发送 JNI、前端图片选择/预览/状态与本地缓存字段。
- Rust 新增 `nativeSendImage(chatJid,filePath,caption,mimeType)`：`std::fs::read` → `client.upload(data, whatsapp_rust::wacore::download::MediaType::Image, whatsapp_rust::UploadOptions::default())` → `ImageOptions{caption,mimetype}` + `whatsapp_rust::media::image_message` → `client.send_message(jid,message)`；成功发 `message.sent`（kind=IMAGE）返回消息 ID；失败发 `bridge.error`。
- 新库：x86_64 23,024,688 bytes SHA-256 `f87bcf3ddbaec600ff02d809ad8d72ae6418e47881952d0f9c2d201c2a47f476`；arm64-v8a 19,697,440 bytes SHA-256 `8c7b9325d201b2e222a16700032f89aa8851f3b0bbf0a3438f581dcc406e73bf`；各新增 `nativeSendImage`（共 14 个自有 JNI 导出）。
- 前端 `ChatDeskNativeBridge.sendImage`；`ChatDeskLine` 新增 msgType/mediaPath；`appendPendingImage` 生成带本地路径的 PENDING 图片气泡；`ChatDeskBridgeManager.sendImage` 成功后保留本地图片并 mark SENT/FAILED；`ChatDeskBridgeScreens` 图片按钮、OpenDocument image/*、`cache/chatdesk_out` 复制、caption、Bitmap 预览气泡、失败保留预览。
- 测试：缓存新增待发图片预览/成功后保留路径/失败状态测试，全套 17 项通过。本轮不含入站图片下载，视频/语音/文件发送仍待。
- **v4.6.0 正式发布**：Actions run `50309938348` 成功；官方 APK 54,198,718 bytes，SHA-256 `29ead873a446cd4d0f20ce8a4a9883f7cdf7ea53bc74ea1aeec0c681c983f258`（本地构建 `a9ada3f5…`）；v2/v3 签名、zipalign 通过；官方 APK lib 仅含新版自有 `libchatdesk_bridge.so`（arm64 19,697,440 / x86_64 23,024,688），`wupp|whatsbridge` 命名条目 0；v4.5.0 官方更新器实测发现 v4.6.0。

## Round 21：在线更新免 GitHub API 修复（v4.7.0）

- 真机反馈截图：ChatDesk v4.4.0 build 4004000 在线更新显示“GitHub API 暂时受限（HTTP 403）”。原因：旧 `UpdateController.fetchLatest` 直接 GET `api.github.com/repos/.../releases/latest`，共享出口 IP 被 GitHub 未认证 API 限流，与 Release 是否存在无关。
- 修复：新增 `fetchLatestFromManifest` 为主路径，从 `https://github.com/ctomall/chatdesk/releases/latest/download/update.json` 取清单（已含 versionName/versionCode/packageName/apkAsset/sha256/sizeBytes/notes/publishedAt），APK 直链固定为 `https://github.com/ctomall/chatdesk/releases/download/v{name}/{apkAsset}`；旧 API 逻辑重命名 `fetchLatestViaApi` 仅作回退；403/429 文案改为“GitHub 暂时限流”；更新页说明同步。
- 运行不涉及 Rust 库改动；全套 17 项测试通过。旧版 v4.4.0–v4.6.0 更新器仍是 API 路径，遇 403 时需从浏览器/Release 页手动覆盖安装一次 v4.7.0。
- **v4.7.0 正式发布**：Actions run `50311468430` 成功；官方 APK 54,198,718 bytes，SHA-256 `8f64672eec5d14a6c96186900014af18fdfc8c0064843f846740493d0615747a`（本地构建 `57238900…`）；v2/v3 签名、zipalign 通过。新更新器探针（v4.7.0 源码副本）在真实网络下返回 `state=up_to_date latest=4.7.0 code=4007000 url=https://github.com/ctomall/chatdesk/releases/download/v4.7.0/chatdesk-v4.7.0.apk`，验证主路径直接读取 release-latest 资产而不访问 API。

## Round 22：主列表回归原样式（v4.8.0）

- 真机截图（CtomaII 会话已送达 55866；主列表出现“真实 WhatsApp · 2 个会话 · 自有协议桥”标题、每行“真实”标签，以及裸 LID `70760223740145@lid` + `[暂不支持的旧消息]`）→ 用户问“怎么和之前不一样了”。这是 v4.4.0 为让真实桥会话在主列表可见而临时加入的分区/标签，以及旧版 UNSUPPORTED 缓存占位。
- 修复：`ChatsTab` 去掉“真实 WhatsApp”/“本机工作台”分区标题和 `BridgeThreadRow` 的“真实”chip；真实桥线程使用与原 `ChatRow` 一致的视觉行自然排入；空状态回归原标题/按钮；底部说明改“本机存储 · 本机记录不会发送到网络 · WhatsApp 消息经自有协议桥收发”。主列表过滤 `[暂不支持的旧消息]` 占位线程（真实会话子页保留）；`shortBridgeJid` 与 `ingest` 对无名称 `@lid` 使用“联系人 …后6位”回退（如“联系人 …740145”）。
- 测试：新增 LID 友好回退名测试，全套 18 项通过。Rust/桥库与 v4.7.0 更新器未改。
- **v4.8.0 正式发布**：Actions run `50313497335` 成功；官方 APK 54,198,718 bytes，SHA-256 `a76c39eedc83ead549a46984844a54ce315dd4970f0c915c719fd65e3dd8bd2a`（本地构建 `be6ee7f9…`）；v2/v3 签名、zipalign 通过；APK `wupp|whatsbridge` 命名条目 0；v4.7.0 官方更新器（免 API 直连 manifest）实测发现 v4.8.0。

## Round 23：自有桥入站图片下载与预览（v4.9.0）

- 前端与桥同版本成对实现：Rust 在图片 `on_message` 中把原始 `wa::Message` 存入 `MEDIA_MESSAGES`（最多 300 条，按消息 ID）；新增 `nativeDownloadImage(chatJid,messageId,outPath)`：读取 `image_message` 的 direct_path/media_key/file_sha256/file_enc_sha256/file_length → `DownloadParams::encrypted(... MediaType::Image)` → `client.download(&params, DownloadLimits::default())` → 写文件 → 发自有 `media.downloaded`；失败发 `bridge.error`。
- 新库：x86_64 23,413,552 bytes SHA-256 `c5dc2358aacb9ef9acc1310b197ca342e643779d20c6e8179d5d349a53bb80fa`；arm64-v8a 20,022,560 bytes SHA-256 `913bb34b4b4476a165a68e62231671a3246dd371fe5c1385bcaded5ab3acb79c`；新增 `nativeDownloadImage`（共 15 个自有 JNI 导出）。
- 前端：契约新增 `MediaDownloaded` 与解析；缓存 `applyMediaDownloaded` 为图片行附加 `mediaPath`；Manager `downloadImage` 生成 `chatdesk_media/img_<hash>_<ts>.jpg` 调用原生、成功后保存缓存、失败删临时文件并 Toast；气泡在未下载图片上提示“点按可下载图片”，操作对话框增加“下载图片”；下载成功后已有 `BitmapFactory` 本地预览直接显示。
- 测试：新增 `media.downloaded` 解析与下载路径附加/未知消息忽略测试，全套 19 项通过。只支持入站本会话图片；历史图片（未缓存原消息）及其他媒体待后续。
- **v4.9.0 正式发布**：Actions run `50315196789` 成功；官方 APK 54,915,262 bytes，SHA-256 `1773dc1580dbc33ea9b95c949ad7988e68216773080b2c59cf68b7e5414a77bc`（本地构建 `724f1c02…`）；v2/v3 签名、zipalign 通过；官方 APK lib 仅含新版自有 `libchatdesk_bridge.so`（arm64 20,022,560 / x86_64 23,413,552），`wupp|whatsbridge` 命名条目 0；v4.8.0 免 API 更新器实测发现 v4.9.0。

## Round 24：自有桥真实文件发送（v4.10.0）

- Rust 新增 `nativeSendDocument(chatJid,filePath,fileName,mimeType,caption)`：`std::fs::read` → `client.upload(data, MediaType::Document, UploadOptions::default())` → `DocumentOptions{mimetype,file_name,caption}` + `whatsapp_rust::media::document_message` → `client.send_message`；成功 `message.sent`（kind=DOCUMENT）返回 ID，失败 `bridge.error`。
- 新库：x86_64 23,419,952 bytes SHA-256 `754c2db6d237051b846dcabb5498c3285268baabb5357fff5025a6801f073034`；arm64-v8a 20,037,536 bytes SHA-256 `79a5a7f200b7482be0160abee70dafbd1af16d5810089173ac8d1a6571a9979c`；新增 `nativeSendDocument`（共 16 个自有 JNI 导出）。
- 前端 `ChatDeskNativeBridge.sendDocument`；`ChatDeskLine` 新增 fileName/mimeType/fileSize；`appendPendingDocument` + Manager `sendDocument`；`ChatDeskBridgeScreens` 回形针选择任意文件（OpenableColumns 读显示文件名、MIME、大小）、`cache/chatdesk_out/doc_*` 复制、caption、文件卡片（doc 图标/文件名/大小/MIME/说明）、PENDING→SENT/FAILED；编辑按钮仅对 TEXT 启用。
- 测试：新增文件元数据/成功/失败缓存测试，全套 20 项通过。本轮仅发送文件，不含入站文件下载，视频/语音发送待后续。

## Round 25：视觉还原（v4.11.0）

- 用户反馈：“列表页和聊天页面和之前原型版不一样，为什么要私自更改视觉集合样式呢？”复盘：v4.0 起为快速接通自有桥，另写了简化版 `ChatDeskBridgeChatDetailScreen`/`BridgeThreadRow`（描边气泡、无头像顶部栏、无点阵壁纸、输入图标外置等），未沿用原 ChatDesk 原型设计系统；v4.8.0 只去掉了标签/分区，聊天页与列表细节仍未对齐。
- 修复：`BridgeThreadRow` 逐项对齐原 `ChatRow`；新增 `ChatDeskBridgeVisualChat.kt` → `ChatDeskBridgeStyledChatDetailScreen`，`ChatDeskApp` 路由切换；`ChatScreens.chatDots` 改为 internal 复用。新页沿用原 `DsAvatar`/`chatBg`+点阵壁纸/`dayChip`/17·4dp 圆角 `bubbleMe`/`bubbleThem` + shadow(1.dp)/右下角元数据/24dp 输入胶囊 + 46dp `fab` 发送圆钮/未连接 BlockedBar；保留文本、回执、表情/编辑/撤回、图片下载、图片发送、文件发送、文件卡片缓存逻辑。
- 测试 20 项通过；Rust 库未改（16 JNI 导出）。v4.10.0 已发布文件发送；v4.11.0 为视觉修正版本。后续改动视觉前先对照原原型并征求确认。
- **v4.11.0 正式发布**：Actions run `50318243923` 成功；官方 APK 54,954,434 bytes，SHA-256 `b44e9973ef482bef8a01af80eb2c14fa0ce657d6df22ac68db10cf52693fbc88`（本地构建 `ec237104…`）；v2/v3 签名、zipalign 通过；官方 APK lib 仅含自有 `libchatdesk_bridge.so`（arm64 20,037,536 / x86_64 23,419,952），`wupp|whatsbridge` 命名条目 0；v4.10.0 免 API 更新器实测发现 v4.11.0。模拟器安装启动成功并截主列表 `docs/evidence/v4.11.0-main-list.png`（空状态原生视觉）；聊天页细节需真机连接后目视对比。

## Round 26：自有桥联系人姓名回填（v4.12.0，不改视觉）

- 严格落实“视觉以原型为准，不擅自改”：本版只增加姓名数据，无任何 UI 布局/颜色/字号改动。
- Rust `HistorySync` 处理读取 `sync.pushnames: Vec<Pushname>`（`id/pushname`），过滤空值，发自有 `contacts.names` `{names:[{jid,name}]}`。新库：x86_64 23,421,232 bytes SHA-256 `81a0133ad85080a1694e9ddabf51a212602e48455469c21019b504b9220630c1`；arm64-v8a 20,038,176 bytes SHA-256 `02609802af06e31a513e22045bcdc74b66799bdbcc761cfdf6dd5c295f94aa9f`；JNI 仍 16 个。
- 前端：契约 `ContactName/ContactNames` 解析；`ChatDeskBridgeCache.contactNames`（带默认值，兼容旧缓存）；`applyContactNames` 更新映射/线程回退名/旧消息 senderName；`isFallbackName` 识别空/“联系人 …”/“群组 ”/“+号码”/含@/“等待消息…”；`ingest` 对已有回退名优先用新入站 `senderName` 升级、已有真实名不覆盖、已知映射补 senderName；`applyHistory` 优先非回退的真实会话名与已知映射；Manager 消费 `ContactNames` 保存缓存。
- 测试：新增 `contacts.names` 解析、入站真实 push_name 升级回退名、映射回填 LID 线程/旧消息/后续消息 3 项，全套 22 项通过。不含头像/资料页/业务名。
- **v4.12.0 正式发布**：Actions run `50319959175` 成功；官方 APK 54,972,098 bytes，SHA-256 `4c47d9ff16b90d0ee140f4fbeff5af6dc8916dfcc3df286d81932ba202ff44b4`（本地构建 `7e2c300b…`）；v2/v3 签名、zipalign 通过；官方 APK lib 仅含新版自有 `libchatdesk_bridge.so`（arm64 20,038,176 / x86_64 23,421,232），`wupp|whatsbridge` 命名条目 0；v4.11.0 免 API 更新器实测发现 v4.12.0。

## Round 27：修复同一联系人双会话 LID/PN 分裂（v4.13.0，不改视觉）

- 用户真机截图：主列表出现两个同名 Ctomall（388999 / 6688896，各自未读 1；蓝/紫头像），聊天页只显示其中一个。诊断：同一联系人有 `@lid` 与 `@s.whatsapp.net` 两个 JID，前端 cache 按 `chatJid` 分线程；v4.12 用 pushname 将两条都命名为 Ctomall 后暴露。
- Rust：`HistorySync` 读 `phone_number_to_lid_mappings`（pn_jid/lid_jid）发 `identity.mappings` `{mappings:[{jid:PN,altJid:LID}]}`；`on_message` 计算 `chatAltJid`（私聊 fromMe=`source.recipient_alt`，入站=`source.sender_alt`，群聊空）并放进 `message.received`。新库：x86_64 23,439,408 bytes SHA-256 `627240766d4d992cfe418ab506dd7516c408ae410c455e25e615d97a8118f21a`；arm64-v8a 20,045,728 bytes SHA-256 `8d9cf83c15948a1a309466fd70004e6d0e5b457f7ee9cc3aa53b97c36cdc21f2`；JNI 仍 16 个。
- 前端：`ChatDeskBridgeCache.jidAliases`；`canonical()`；`applyIdentityMappings()` 以 PN 为主键归并线程（旧 alias/已有映射优先），合并消息按 id 去重、按时间排序、takeLast(800)、改 chatJid 主键；未读相加、置顶/归档/最新预览/时间及真实姓名保留，联系人名映射同步；`reconcileSameNameDirectThreads()` 仅合并“真实姓名完全相同 + 一个 PN + 一个 LID”的旧重复线程，`loadCache()`、`ingest`、`applyContactNames` 调用；`mark/updateLine/applyReceipt/applyLocal* /applyRemote* /applyHistory` 用 canonical 解析，旧 LID 的回执/编辑/撤回/下载仍命中合并后消息。
- 测试：contract 扩展 identity.mappings + chatAltJid 解析；cache 新增 2 项（PN+LID 合并/未读/旧 LID 事件；旧同名双线程归并、异名不合并），全套 24 项通过。视觉零改动。限制：同名回退仅处理 PN+LID 同名一对，极端同名不同人可能需后续联系人资料确认；显式映射优先。
- **v4.13.0 正式发布**：Actions run `50321735609` 成功；官方 APK 55,006,658 bytes，SHA-256 `438ae2dd64836a52a419fb7007a0c98efabf3318cd03bce5faeff6df1abec20f`（本地构建 `bc0d681d…`）；v2/v3 签名、zipalign 通过；官方 APK lib 仅含新版自有 `libchatdesk_bridge.so`（arm64 20,045,728 / x86_64 23,439,408），`wupp|whatsbridge` 命名条目 0；v4.12.0 免 API 更新器实测发现 v4.13.0。

## Round 28：语音录制与音频发送（v4.14.0，不改原型视觉）

- 继续“只换数据源不改原型视觉”：接通 v4.11.0 原型 Composer 的 mic 按钮，不调整现有布局/颜色/字号；语音内容沿用原气泡圆角/配色/阴影。
- Rust 新增 `nativeSendAudio(chatJid,filePath,mimeType,durationSeconds:jint)`：`client.upload(data, MediaType::Audio, UploadOptions::default())` → `AudioOptions{mimetype: audio/mp4, duration_seconds, ptt: Some(false)}` + `whatsapp_rust::media::audio_message` → `send_message`；成功发 `message.sent` kind=AUDIO 返回 ID；失败 `bridge.error`。新库：x86_64 23,460,656 bytes SHA-256 `1f4f1770be5db6c9b97f448fd0831554354cdbec1c5289f2075d33c1b6b9b707`；arm64-v8a 20,044,320 bytes SHA-256 `b965ce6ba8617c749cec29310e6f13d52bec160dbcf8bcf569507b33afeb7938`；JNI 17 个。
- 前端：`AndroidManifest` 加 `RECORD_AUDIO`；`ChatDeskBridgeVisualChat` 用 `MediaRecorder`（MIC/MPEG_4/AAC/44100/96000）录到 `cache/chatdesk_out/voice_<ts>.m4a`，运行时权限 `RequestPermission`，再点/有录音时点发送：停止、release、计算 `duration=(elapsed+500)/1000 coerceAtLeast 1`，成功文件调用 Manager.sendAudio，失败删文件 Toast；`DisposableEffect` 退出释放并删除未发录音；按钮图标按 draft 非空或 recording!=null 显示 send，否则 mic。`ChatDeskLine.durationSeconds`；`appendPendingAudio` 生成 AUDIO 行（`[语音] m:ss`、audio/mp4、SENDING）；bubble 新增 AUDIO 卡片（沿用原气泡样式）；Manager `sendAudio` 成功后 mark SENT/FAILED 并保留时长/路径。
- 测试：新增 `bridgeAudioDuration` 与待发语音元数据/成功/失败测试，全套 25 项通过。限制：`MediaType::Audio`+`ptt=false`+m4a，不是 OGG/Opus PTT 语音条；入站语音不下载/播放；真机录音上传待用户验证。
- **v4.14.0 正式发布**：Actions run `50323423977` 成功；官方 APK 55,027,930 bytes，SHA-256 `7e0edc24c1c6c6383666de26a88617ac5fd56a655e200f87961886b76ea3e615`（本地构建 `be9a2b27…`）；v2/v3 签名、zipalign 通过；官方 APK lib 仅含新版自有 `libchatdesk_bridge.so`（arm64 20,044,320 / x86_64 23,460,656），`wupp|whatsbridge` 命名条目 0；v4.13.0 免 API 更新器实测发现 v4.14.0。

## Round 29：入站语音下载与播放（v4.15.0，不改原型视觉）

- Rust：`on_message` 存储条件扩展为 `image_message.is_set() || audio_message.is_set()`（仍 `MEDIA_MESSAGES` 最多300按ID）；历史/实时音频投影 `durationSec=audio.seconds`；新增 JNI `nativeDownloadAudio(chatJid,messageId,outPath)`：`audio_message` 取 direct_path/media_key/file_sha256/file_enc_sha256/file_length，`ptt==Some(true)` 选 `MediaType::Ptt` 否则 `Audio`，`DownloadParams::encrypted` + `client.download(DownloadLimits::default())`，写 `out`；成功 `media.downloaded` 带 `kind:"AUDIO"`，失败 `bridge.error`。新库：x86_64 23,472,944 bytes SHA-256 `9122f0ef9563068c0f301d44b7fdf9413157ce51bc33e107f02bd377a024bb60`；arm64-v8a 20,056,352 bytes SHA-256 `faef6af487c12374c4147f2c4332f8619cab0807d4b6fff2a1577b1fbb391952`；JNI 18 个。
- 前端：契约 `ChatDeskIncomingMessage.durationSeconds`（`durationSec`）；`ingest/applyHistory` 音频预览 `[语音] m:ss` 与 `durationSeconds`；Manager `downloadAudio` 输出 `voice_<hash>_<ts>.ogg` 成功 `applyMediaDownloaded`，失败清理；`VisualAudioContent` (`MediaPlayer` setDataSource/prepare/start/pause/seekTo(0) on completion/error listener/release；`DisposableEffect(path)` 释放；播放中“停止”、完成复位、失败“无法播放此音频”)；音频卡片沿用原气泡圆角/配色/阴影，未下载显示“点按可下载语音”、有文件显示“播放/停止”；操作面板增加“下载语音”。
- 测试：contract voice durationSec；cache 新增 incoming audio 时长/预览/下载路径、history audio 时长预览，全套 26 项通过。限制：仅本会话内存暂存音频可下载，历史语音无原始消息；保存扩展名 `.ogg`，非 OGG/Opus 容器能否播放取决于 MediaPlayer；无波形/进度条/后台播放/音频焦点管理；真实下载播放待手机验证。
- **v4.15.0 正式发布**：Actions run `50325094258` 成功；官方 APK 55,056,606 bytes，SHA-256 `524b7c3f1ab1e92876be2dcaa97c416210862e15b6a9007f0c40d24226973147`（本地构建 `79927f61…`）；v2/v3 签名、zipalign 通过；官方 APK lib 仅含新版自有 `libchatdesk_bridge.so`（arm64 20,056,352 / x86_64 23,472,944），`wupp|whatsbridge` 命名条目 0；v4.14.0 免 API 更新器实测发现 v4.15.0。

## Round 30：入站文件下载与打开（v4.16.0，不改原型视觉）

- Rust：存储条件扩展 `image || audio || document`；历史/实时投影 `document_message` 的 `fileName/mimeType/fileSize`；新增 `nativeDownloadDocument(chatJid,messageId,outPath)`：取 direct_path/media_key/file_sha256/file_enc_sha256/file_length → `DownloadParams::encrypted(...MediaType::Document)` → `client.download(DownloadLimits::default())` → 写 `out`；成功 `media.downloaded`（kind=DOCUMENT、fileSize），失败 `bridge.error`；JNI 19 个。新库：x86_64 23,492,784 bytes SHA-256 `2f184f10bd741ef3074d7e93d9fe754df09a2e4388508455755d216e22c5327a`；arm64-v8a 20,071,200 bytes SHA-256 `de6599c78e29d296abdc70c803bdc8b503f5c8a86533607aa4746220c8d6fceb`。
- 前端：契约新字段；ingest/history 真实文件预览与元数据；Manager `downloadDocument` 安全文件名输出 `chatdesk_media/doc_<hash>_<ts>_<safeName>`、成功 `applyMediaDownloaded`/失败清理；文件卡片沿用原气泡样式，显示真实文件名/大小/MIME、“打开”/“已下载 · 点按用其他应用打开”/“点按可下载文件”；操作面板加“下载文件”；`openBridgeDocument` 用 `FileProvider.getUriForFile(context, authority, file)` + `Intent(ACTION_VIEW)` setDataAndType(mime) + `FLAG_ACTIVITY_NEW_TASK|FLAG_GRANT_READ_URI_PERMISSION` + `ClipData.newRawUri`，异常 Toast；`file_paths.xml` 仅加 `<files-path name="chatdesk_media" path="chatdesk_media/" />`。
- 测试：contract 文件元数据；cache 文件入站元数据/`[文件] 文件名` 预览/下载路径/历史文件预览；全套 27 项通过。限制：仅本会话暂存文档可下载；历史文件无原消息；未做大小/类型限制/缩略图/分享按钮；打开依赖系统有匹配 MIME 应用；真实下载打开需手机验证。
- **v4.16.0 正式发布**：Actions run `50326895288` 成功；官方 APK 55,092,882 bytes，SHA-256 `7e1a102d252e83fde9f5d3e7f065ad7b86319b2d1765a54ed9cc7785e619a341`（本地构建 `1a75fad6…`）；v2/v3 签名、zipalign 通过；官方 APK lib 仅含新版自有 `libchatdesk_bridge.so`（arm64 20,071,200 / x86_64 23,492,784），`wupp|whatsbridge` 命名条目 0；v4.15.0 免 API 更新器实测发现 v4.16.0。

## Round 31：视频上传与发送（v4.17.0，不改原型视觉）

- Rust 新增 `nativeSendVideo(chatJid,filePath,caption,mimeType,durationSeconds:jint)`：`client.upload(data, MediaType::Video, UploadOptions::default())` → `VideoOptions{caption,mimetype,duration_seconds}` + `media::video_message` → `send_message`；成功 `message.sent(kind=VIDEO)` 返回 ID；失败 `bridge.error`。新库：x86_64 23,513,904 bytes SHA-256 `2f2ad29512008a0d5b11e9a37bd7b1c018e0bfc6e6974a7c5241d2c2ee550fcf`；arm64-v8a 20,086,432 bytes SHA-256 `71e2e622b2dfa5044bad317803130b06f1b2911836de91dfd74db78ff11895fa`；JNI 20 个。
- 前端：不新增按钮/不改布局；`documentPicker` 选中的 `picked.mime.startsWith("video/")` 时用 `MediaMetadataRetriever(METADATA_KEY_DURATION)` 取秒（ceil，≥1）→ `manager.sendVideo`，否则仍 `sendDocument`；`appendPendingVideo` + Manager `sendVideo`（SENDING→SENT/FAILED，保留路径/时长/MIME/说明，空说明 `[视频] m:ss` 或 `[视频]`）；bubble 新增 VIDEO 分支：本地视频卡片沿用气泡样式，点按 `openBridgeDocument`（FileProvider+ACTION_VIEW，mime video）；收到的视频/历史仍显示 `[视频]`，无下载按钮。
- 测试：cache 新增待发视频元数据/时长/成功/失败及无时长兜底测试，全套 28 项通过。限制：无缩略图、不转码、无内置播放器；仅发送视频，入站视频/GIF/贴纸/位置/投票等未做。
- **v4.17.0 正式发布**：Actions run `50328419266` 成功；官方 APK 55,130,390 bytes，SHA-256 `31b6818e539020882a0d5caa7ac6215aaca8aa18c80e731211ca9ceb8c356e49`（本地构建 `1585c3f8…`）；v2/v3 签名、zipalign 通过；官方 APK lib 仅含新版自有 `libchatdesk_bridge.so`（arm64 20,086,432 / x86_64 23,513,904），`wupp|whatsbridge` 命名条目 0；v4.16.0 免 API 更新器实测发现 v4.17.0。

## Round 32：入站视频下载与外部播放（v4.18.0，不改原型视觉）

- Rust：存储条件加 `|| base.video_message.is_set()`；history/on_message `durationSec` 改为 audio.seconds 或 video.seconds；新增 `nativeDownloadVideo(chatJid,messageId,outPath)`：取 video_message direct_path/media_key/file_sha256/file_enc_sha256/file_length → `DownloadParams::encrypted(...MediaType::Video)` → `client.download(DownloadLimits::default())` → 写 `out`；成功 `media.downloaded(kind=VIDEO)`；失败 `bridge.error`。新库：x86_64 23,531,440 bytes SHA-256 `074e9663246363f75ce849a2ecf8369e2dc306db12b162481f94ac43b1721bd0`；arm64-v8a 20,110,752 bytes SHA-256 `f1bcceb35b402711346005f6e9481c08dc1895256f13c5b22ff7cbdcc7064738`；JNI 21 个。
- 前端：ingest/history 预览 VIDEO 时长 `[视频] m:ss`；Manager `downloadVideo` 输出 `chatdesk_media/video_<hash>_<ts>.mp4`、成功 `applyMediaDownloaded`/失败清理 Toast；未下载视频气泡显示“点按可下载视频”、操作面板加“下载视频”；下载后有媒体路径即走既有 VIDEO 卡片（沿用气泡样式 + openBridgeDocument 的 FileProvider/ACTION_VIEW 外部播放）。
- 测试：cache 新增入站视频时长/预览/下载路径附加/历史视频时长/无时长兜底，全套 29 项通过。限制：仅本会话暂存视频可下载；历史视频/GIF/缩略图/转码/内置播放器未做；真实下载外部播放待手机验证。
- **v4.18.0 正式发布**：Actions run `50329903808` 成功；官方 APK 55,180,690 bytes，SHA-256 `8e61ab566d18520c1dd38e55271e4aa1f206323c2ff78b821b7f3ad07b515d04`（本地构建 `81f8ef21…`）；v2/v3 签名、zipalign 通过；官方 APK lib 仅含新版自有 `libchatdesk_bridge.so`（arm64 20,110,752 / x86_64 23,531,440），`wupp|whatsbridge` 命名条目 0；v4.17.0 免 API 更新器实测发现 v4.18.0。

## Round 33：本地未读徽标修复（v4.19.0，不改原型视觉）

- 现象：此前已点开 Ctomall 真实聊天后，主列表仍显示未读数字（v4.12 截图两个 Ctomall 各 unread 1；此前未读只增不清）。
- 修复：`ChatDeskBridgeCacheOps.markThreadRead`（canonical 别名 → 目标线程 unread=0，其它线程不变，幂等）；`ChatDeskBridgeManager.activeChatJid` + `setActiveChat/clearActiveChat`；`MessageReceived` 入站后若聊天页正在查看该 canonical 会话则清除本地未读（仍保留消息/预览/回执逻辑）；`ChatDeskBridgeStyledChatDetailScreen` 用 `DisposableEffect(chatJid)` 进入 `setActiveChat`、离开 `clearActiveChat`。
- 仅清本机未读徽标，不发送 WhatsApp 已读回执；无任何视觉样式改动；Rust 库未改（21 JNI）。测试：cache 新增 1 项（清零/其它线程保留/重复读取幂等/LID 别名清零），全套 30 项通过。
- **v4.19.0 正式发布**：Actions run `50331210950` 成功；官方 APK 55,180,694 bytes，SHA-256 `b6b8f88e9c64d0d0008f8af8e8eabfec0eeee53425287c3a2efb040741403dce`（本地构建 `d4ab66c9…`）；v2/v3 签名、zipalign 通过；官方 APK lib 仅含自有 `libchatdesk_bridge.so`（arm64 20,110,752 / x86_64 23,531,440），`wupp|whatsbridge` 命名条目 0；v4.18.0 免 API 更新器实测发现 v4.19.0。

## Round 34：入站贴纸下载与预览（v4.20.0，不改原型视觉）

- Rust：存储条件加 `|| base.sticker_message.is_set()`；新增 `nativeDownloadSticker(chatJid,messageId,outPath)`：`sticker_message` 取 direct_path/media_key/file_sha256/file_enc_sha256/file_length → `DownloadParams::encrypted(...MediaType::Sticker)` → `client.download(DownloadLimits::default())` → 写 `out`；成功 `media.downloaded(kind=STICKER)`，失败 `bridge.error`。新库：x86_64 23,527,856 bytes SHA-256 `2e7c8581923466f3f72c23d8ea98e9ff07091b96414700bbcb732434f0b1fd27`；arm64-v8a 20,108,320 bytes SHA-256 `69878403362d14b64030659f9bf67e3129661406782e96b74e84a827add5d5f2`；JNI 22 个。
- 前端：`applyMediaDownloaded` 按 msgType 补兜底文本；Manager `downloadSticker` 输出 `chatdesk_media/sticker_<hash>_<ts>.webp`、成功 `applyMediaDownloaded`/失败清理 Toast“贴纸下载失败”；未下载贴纸气泡提示“点按可下载贴纸”、操作面板“下载贴纸”；VisualBridgeBubble STICKER 分支：未下载 `[贴纸]`，有本地文件 `BitmapFactory.decodeFile` 显示（max 140dp、Fit、圆角12dp）。
- 测试：cache 新增 STICKER 占位→下载保留类型/文本/路径，全套 31 项通过。限制：仅本会话暂存贴纸可下载；静态首帧；发送贴纸/动画/商店/收藏未做；真机待验证。
- **v4.20.0 正式发布**：Actions run `50332625786`（首次 attempt 1 的 Build 步骤卡住约 12 分钟无进展，已取消并 rerun attempt 2 成功；本地测试/构建/签名正常）；官方 APK 55,177,110 bytes，SHA-256 `b3463767c10e813cdc705cfa36a596f1c5fb6d8992716a68a912baffd26889e3`（本地构建 `ed429f03…`）；v2/v3 签名、zipalign 通过；官方 APK lib 仅含新版自有 `libchatdesk_bridge.so`（arm64 20,108,320 / x86_64 23,527,856），`wupp|whatsbridge` 命名条目 0；v4.19.0 免 API 更新器实测发现 v4.20.0。

## Round 35：入站位置/联系人卡片（v4.21.0，不改原型视觉）

- Rust：history/on_message 新增 location_message（name/address/degrees_latitude/degrees_longitude）与 contact_message（display_name + vcard 首个 TEL 冒号后值去空格）投射字段：`locationName/locationAddress/latitude/longitude/contactName/contactPhone`；JNI 仍 22 个。新库：x86_64 23,554,608 bytes SHA-256 `d2496a31853715efe22b4a23cfd8905330aea4c5a0401d36a2cdeeaf4ca794ae`；arm64-v8a 20,108,960 bytes SHA-256 `cb304778e81f4474356fddb50adf88e7ed34d9c052a606589484a69505beb860`。
- 前端：`ChatDeskIncomingMessage` 新增 6 个字段及解析；`ChatDeskLine` 新增对应字段；`ingest/applyHistory` 位置/联系人预览带名字；VisualBridgeBubble 新增 LOCATION/CONTACT 卡片（沿用 field 底色/圆角/accent 图标）；`openBridgeLocation` 用 `geo:lat,lng?q=lat,lng(label)` ACTION_VIEW；`openBridgeContactDialer` 用 `tel:` ACTION_DIAL（仅打开拨号盘，不拨出）；失败 Toast。父气泡点击仍打开原消息操作面板（空白处）。
- 测试：contract 位置/联系人解析；cache 入站位置/联系人预览、无名称兜底、坐标/电话保留、历史预览；全套 33 项通过。限制：仅入站显示，不支持发送位置/联系人；不读通讯录；vCard 只取首个 TEL；地图/拨号依赖系统应用。
- **v4.21.0 正式发布**：Actions run `50336398286`（attempt 1 Build 步骤再次卡住，取消后 rerun attempt 2 成功）；官方 APK 55,203,862 bytes，SHA-256 `66433f8ec4fede34d89e0af1f93b213122a1d19d619d51a794f79c919324a32e`（本地构建 `9fbafab3…`）；v2/v3 签名、zipalign 通过；官方 APK lib 仅含新版自有 `libchatdesk_bridge.so`（arm64 20,108,960 / x86_64 23,554,608），`wupp|whatsbridge` 命名条目 0；v4.20.0 免 API 更新器实测发现 v4.21.0。

## Round 36：失败消息手动重发（v4.22.0，不改原型视觉）

- 缓存新增 `markRetrying(cache,chatJid,id)`：canonical 解析；只允许 fromMe、!deleted、status=FAILED → SENDING、failure=""；保留 id/正文/本地路径/MIME/时长/fileName；其它返回原 cache。
- Manager `retryMessage(chatJid,line)`：要求 connected；支持 TEXT/IMAGE/DOCUMENT/VIDEO/AUDIO；markRetrying 无变化则直接返回；媒体原文件不存在 Toast 拒绝；根据 msgType 调既有 `ChatDeskNativeBridge.sendTextMessage/sendImage/sendDocument/sendVideo/sendAudio`，媒体 caption 排除占位文本；成功 `mark(...SENT,serverId)`（替换 local id），失败 `mark(...FAILED,failure="重发失败")`+Toast。
- 气泡操作面板：`target.fromMe && status==FAILED && !deleted` 显示“重发”按钮；无其他视觉改动；Rust 库未改（22 JNI）。测试：cache 新增 1 项（失败→SENDING 清 failure、保留 id 与媒体字段、成功后替换服务器 ID、非 FAILED/入站消息不可重试），全套 34 项通过。限制：服务器已收到但客户端超时的情况下重发可能重复；不做服务端去重。
- **v4.22.0 正式发布**：Actions run `50340065026` attempt 1 成功；官方 APK 55,203,862 bytes，SHA-256 `5656eb302146578773a9cebb1226563fc7b919499f394851a1dbff9a324a0ac3`（本地构建 `2ac2882e…`，55,220,246 bytes）；v2/v3 签名、zipalign 通过；官方 APK lib 仅含自有 `libchatdesk_bridge.so`（arm64 20,108,960 / x86_64 23,554,608），`wupp|whatsbridge` 命名条目 0；v4.21.0 免 API 更新器实测发现 v4.22.0。

## Round 37：发送当前位置（v4.23.0，不改原型视觉）

- Rust 新增 `nativeSendLocation(chatJid,lat:jdouble,lng:jdouble,name:JString)`：校验纬度/经度范围；`wa::message::LocationMessage::default()` 设 degrees_latitude/degrees_longitude/name（空则“我的位置”）；`wa::Message.location_message = whatsapp_rust::protobuf::MessageField::some(location)`；`client.send_message(jid,msg)`；成功 `message.sent(kind=LOCATION)` 返回 ID，失败 `bridge.error`。新库：x86_64 23,545,264 bytes SHA-256 `63314b793874fd995b1a24cef3d1943b6e496552d9825318599c420d32035752`；arm64-v8a 20,133,536 bytes SHA-256 `d4b8d4b347aec32b28c5f689a5318c55b4075a02e08b250b83552a6ac718cbf4`；JNI 23 个。
- 前端：Manifest 新增 ACCESS_COARSE/FINE_LOCATION；VisualChat 右上角“更多”改为 `showMenu`，`AlertDialog("会话选项")` 提供连接状态/发送当前位置；`RequestMultiplePermissions` → `requestCurrentLocation`（API30+ `LocationManager.getCurrentLocation(provider,null,context.mainExecutor){finish}`，精确权限+GPS 可用选 GPS 否则 NETWORK；无 provider/旧系统回退 GPS/NETWORK/PASSIVE 的 lastKnown 最新；null 时 Toast 不发送）；`sendCurrentLocation` 检查权限后执行。
- 缓存/经理：`appendPendingLocation` 生成 LOCATION 自发 `[位置] 我的位置` SENDING 行（保留 locationName/lat/lng）；Manager `sendLocation` 调原生，成功 mark SENT 换服务器 ID/失败 FAILED+Toast；`retryMessage` set 新增 LOCATION 且无需本地媒体文件；发送后位置气泡走已存在的 LOCATION 卡片/地图。
- 测试：cache 新增 1 项待发位置字段/预览/FAILED→SENDING 重试保留坐标/成功服务器 ID 保留坐标/空名称回退；全套 35 项通过。限制：无地址反地理编码、手动选点、实时共享；后台不定位；真机 GPS/权限/对方接收待验证。
- **v4.23.0 正式发布**：Actions run `50341733848` attempt 1 成功；官方 APK 55,227,338 bytes，SHA-256 `215bc0a647e9123b2daee75134aaf51dfbc790fb3dd773f39e641736fc7fefe4`（本地构建 `50e3392e…`）；v2/v3 签名、zipalign 通过；官方 APK lib 仅含新版自有 `libchatdesk_bridge.so`（arm64 20,133,536 / x86_64 23,545,264），`wupp|whatsbridge` 命名条目 0；v4.22.0 免 API 更新器实测发现 v4.23.0。

## Round 38：发送联系人名片（v4.24.0，不改原型视觉）

- Rust 新增 `nativeSendContact(chatJid,displayName,phone)`：名称 trim 非空校验；vCard3.0（BEGIN/VERSION:3.0/FN/TEL;TYPE=CELL（有号码时）/END）；`wa::message::ContactMessage::default()` 设 display_name/vcard；`wa::Message.contact_message = whatsapp_rust::protobuf::MessageField::some(contact)`；`client.send_message`；成功 `message.sent(kind=CONTACT)` 返回 ID；失败 `bridge.error`。新库：x86_64 23,579,696 bytes SHA-256 `8545f422b8c315be60c2dabc96503c1ad5bd5c0add97cf768c42f25e63a755d8`；arm64-v8a 20,145,952 bytes SHA-256 `1041565851ae5e4ca56ecfd8be2238d5fd1ca721fa9e8c32558de30ed6ec1672`；JNI 24 个。
- 前端：`readPickedContact` 查询系统选择器 URI 的 DISPLAY_NAME 与 Phone.CONTENT_URI（CONTACT_ID 条件，runCatching 读不到号码则空）；`PickContact()` launcher 在 IO 读取后 `manager.sendContact`；不声明 READ_CONTACTS；菜单新增“发送联系人名片”；`appendPendingContact` 生成自发 CONTACT 行（空名返回原 cache）；`sendContact` 成功 SENT 换服务器 ID/失败 FAILED Toast；`retryMessage` set 新增 CONTACT 且无需媒体文件；发送后联系人气泡复用 v4.21.0 CONTACT 卡片。
- 测试：cache 新增 1 项待发名片字段/预览/失败重试保留姓名号码/成功服务器 ID/空名拒绝/仅姓名兜底；全套 36 项通过。限制：单联系人基础 vCard，无头像/邮箱/多号码；号码依赖系统临时 URI 授权；vCard 未转义特殊字符；真机待验证。
- **v4.24.0 正式发布**：Actions run `50343171948` attempt 1 成功；官方 APK 55,278,158 bytes，SHA-256 `3255b7174852b1362ef32c2fb6c06c75405fd7f4dd4d29a55e832178acc85047`（本地构建 `bacdcf30…`）；v2/v3 签名、zipalign 通过；官方 APK lib 仅含新版自有 `libchatdesk_bridge.so`（arm64 20,145,952 / x86_64 23,579,696），`wupp|whatsbridge` 命名条目 0；v4.23.0 免 API 更新器实测发现 v4.24.0。

## Round 39：创建投票与投票卡片（v4.25.0，不改原型视觉）

- Rust：`message_kind` 在 CONTACT 后加 POLL（poll_creation_message/v2/v3.is_set）；history/on_message 投射 poll.name、options[].option_name、selectable_options_count → `pollQuestion/pollOptions/pollSelectable`；新增 `nativeSendPoll(chatJid,question,optionsText,selectableCount:jint)`：split lines trim 过滤空，校验 question 非空且 options>=2，selectable=max(1) clamp len；`client.polls().create(&jid,&question,&options,selectable).await`；Ok(created) 取 `created.send_result().message_id` 发 `message.sent(kind=POLL)` 返回 ID；Err → `bridge.error("send poll failed: ...")` 返回 null。新库：x86_64 23,615,024 bytes SHA-256 `6f63931601b9ef6acf9edf692814341af22845473aa7f4e7e864915f2f319a36`；arm64-v8a 20,155,680 bytes SHA-256 `b470f6fb29c8224b89aa25c64160ca55179edd383163227d9690fe20ee4402a5`；JNI 25 个。
- 前端：契约新 poll 字段（pollOptions JSONArray→List）；`ChatDeskLine` 同字段；`ingest/applyHistory` 预览 `[投票] 问题` 并保留字段；`appendPendingPoll` 清理/校验/夹取并生成自发 POLL 行；Manager `sendPoll` 成功 SENT 换服务器 ID、失败 FAILED+Toast；retryMessage set 加 POLL 且无需媒体文件；会话选项加“创建投票”→AlertDialog（pollQuestion/pollOptionsText/pollMultiple，选项每行一个，≥2，单选或多选最多两项），确认调用 sendPoll 并清空；VisualBridgeBubble 新增 POLL 分支：poll 图标、问题、单选/多选说明、编号选项、提示到 WhatsApp 客户端投票。
- 测试：contract 投票解析；cache 新增 pending poll 校验/清理/夹取/预览/失败重试保留/成功ID/入站历史投票展示，全套 37 项通过。限制：仅创建+展示，不支持投票/票数/关闭/测验正确答案；多选最多两项；入站仅展示创建消息选项；真机待验证。
- **v4.25.0 正式发布**：Actions run `50344809798` attempt 1 成功；官方 APK 55,329,870 bytes，SHA-256 `c717c64ee4c6bed5b25dd6ea0c15347db7f32c821684495c7e94eb30edbfa034`（本地构建 `e3b28637…`，55,346,254 bytes）；v2/v3 签名、zipalign 通过；官方 APK lib 仅含新版自有 `libchatdesk_bridge.so`（arm64 20,155,680 / x86_64 23,615,024），`wupp|whatsbridge` 命名条目 0；v4.24.0 免 API 更新器实测发现 v4.25.0。

## Round 40：私聊真实已读回执（v4.26.0，不改原型视觉）

- Rust 新增 `nativeMarkRead(chatJid,idsText)`：ids lines trim filter；空返回 JNI_TRUE；chat `@g.us`/`status@broadcast` → bridge.error not supported + JNI_FALSE；get client/jid；`client.mark_as_read(&jid,None,&refs).await`（库内 privacy gate）；Ok → `message.read_sent {chatJid,count}` + JNI_TRUE；Err → bridge.error + JNI_FALSE。新库：x86_64 23,690,928 bytes SHA-256 `d75a9c48b851a5ed6333518904d3e301a009d04f9cd168ddef37ebd4a5e8cc69`；arm64-v8a 20,237,344 bytes SHA-256 `8b9c3b94c6f5f1fc9cc61637cf9262a9e0247e3ca3c0ddebdb68fb6c53b76eca`；JNI 26 个。
- 前端：`ChatDeskThread.unreadIds`；`ingest` 入站追加、自发送不追加；各 appendPending* 保留 unreadIds（edit replace_all）；`markThreadRead` 清空；`mergeThreads` 并集；`applyHistory` 保留旧 ids if unread>0。Manager `sendReadReceipts`（connected、非群聊/status、clean ID distinct take200、native.markRead，失败 Toast）；`setActiveChat` 取 canonical key 旧 unreadIds → markThreadRead/save → sendReadReceipts；MessageReceived 在 active canonical 私聊时本地清零并对新入站事件 id 发 read receipt。
- 测试：cache 新增 1 项 unreadIds 累积/自发送不追加/pending 保留/清空/别名并集；全套 38 项通过。限制：仅私聊 read；群聊/status、played 未做；旧缓存未读无 ID 不补发；隐私以 WhatsApp 为准；真机待验证。
- **v4.26.0 正式发布**：Actions run `50346678699` attempt 1 成功；官方 APK 55,487,690 bytes，SHA-256 `ee34d499a9d296574c923a04374c13b2c7eacf8bb7b64a176338be26d0dc0b37`（本地构建 `82b59dc1…`，55,504,074 bytes）；v2/v3 签名、zipalign 通过；官方 APK lib 仅含新版自有 `libchatdesk_bridge.so`（arm64 20,237,344 / x86_64 23,690,928），`wupp|whatsbridge` 命名条目 0；v4.25.0 免 API 更新器实测发现 v4.26.0。

## Round 41：历史媒体可下载（v4.27.0，不改原型视觉）

- 问题：v4.9–v4.20 的图片/语音/文件/视频/贴纸下载依赖 `MEDIA_MESSAGES`，此前只在实时 `on_message` 写入；历史同步消息仅进前端缓存，点按历史媒体下载必定 native 失败。
- Rust：`HistorySync` 循环中媒体类型（image/audio/document/video/sticker）把原始 `wa::Message`（`(*message).clone()`）按消息 id 存入 `MEDIA_MESSAGES`；历史插入规则 `if map.len() < 500 || map.contains_key(&id)`；实时 on_message 阈值 `300 → 500`。新增无 JNI（仍 26）。新库：x86_64 23,693,616 bytes SHA-256 `7154faa18900be52f8dedfe39685ce879c37acedeb9aafa1527d72c2d61bdeb6`；arm64-v8a 20,238,752 bytes SHA-256 `43b24f255ddbc3f2a8547b71a81b1007ba3c4ee6145cebb21c5779cdbb16c2cd`。
- 前端未改，既有历史媒体下载按钮→nativeDownload*→media.downloaded→本地展示/播放/打开链路直接生效。测试：既有 38 项通过（无法在 JVM 单测驱动原生 HistorySync；需真机验证）。限制：仅本次连接实际下发 HistorySync 中的媒体原始消息；进程内存表重启需重新同步；历史上限 500 新 ID 超限跳过；实时超限清空重填；不持久化原始媒体消息（密钥隐私）。
- **v4.27.0 正式发布**：Actions run `50348014968` attempt 1 成功；官方 APK 55,490,382 bytes，SHA-256 `6e2c27c79bb5d7b3b59cf5640d2bebff7507f20747bc5a62a8fca2e414af48fa`（本地构建 `f5bdc8ca…`，55,506,766 bytes）；v2/v3 签名、zipalign 通过；官方 APK lib 仅含新版自有 `libchatdesk_bridge.so`（arm64 20,238,752 / x86_64 23,693,616），`wupp|whatsbridge` 命名条目 0；v4.26.0 免 API 更新器实测发现 v4.27.0。

## Round 42：群聊已读回执（v4.28.0，不改原型视觉）

- Rust 新增 `nativeMarkGroupRead(chatJid,entriesText)->jint`：要求 `@g.us`；split lines `split_once('|')`、过滤空 ID/含@ ID/解析 sender Jid 失败/空；空返回0；`client.mark_as_read(&jid,Some(&sender),&[id]).await` 逐条；计 sent，末次错误记录；sent>0 发 message.read_sent {chatJid,count}；有错发 bridge.error partial failure。新库：x86_64 23,701,424 bytes SHA-256 `ecf375e33d258629c75ec92343d96f317e2333606264ae0b94539a3363561271`；arm64-v8a 20,247,968 bytes SHA-256 `b63108223013e3676d3f0023be2ae709ab0fdd60d79f1dbbcc5452baee0e1e72`；JNI 27 个。
- 前端：`ChatDeskNativeBridge.markGroupRead(chatJid,List<Pair<id,sender>>)`；`readReceiptEntries` 以 canonical 缓存中的入站未撤回消息解析 sender（过滤 local/缺失/自发）；Manager sendReadReceipts 群聊 entries.take(100) 异步调用，sent<size 时 Toast 部分失败；setActiveChat/活跃入站触发沿用既有路径；状态不发送。
- 测试：cache 新增群聊回执条目解析/去重/忽略 local 缺失/排除自发与撤回/DM自发为空，全套 39 项通过。限制：逐条发送每次最多100；旧无ID/无sender不补发；played未做；真实群已读待验证。
- **v4.28.0 正式发布**：Actions run `50349816498`（attempt 1 Build 再次卡住，取消后 rerun attempt 2 成功）；官方 APK 55,498,190 bytes，SHA-256 `9a2d5aa5374f59e0bff40d9246fc71e0ab91119b9c05365fdddb7629dc0f67c8`（本地构建 `1efcbdfc…`，55,514,574 bytes）；v2/v3 签名、zipalign 通过；官方 APK lib 仅含新版自有 `libchatdesk_bridge.so`（arm64 20,247,968 / x86_64 23,701,424），`wupp|whatsbridge` 命名条目 0；v4.27.0 免 API 更新器实测发现 v4.28.0。

## Round 43：语音已播放回执（v4.29.0，不改原型视觉）

- Rust `nativeMarkPlayed(chatJid,messageId,senderJid)`：校验 id 非空；sender 空 None / 非空 parse Jid；`client.mark_as_played(&jid,sender_opt.as_ref(),&[id.as_str()]).await`；Ok `message.played_sent {chatJid,messageId}` JNI_TRUE；Err bridge.error JNI_FALSE。新库：x86_64 23,717,936 bytes SHA-256 `d46f9b1638154f6881ca8766cc2f31347c43606ab3a2e133861a217f2cb35ecc`；arm64-v8a 20,265,760 bytes SHA-256 `82ec4273b13ecfd4de3c5d0fc9f38d5c3edd650cdea00de723fd31b5b3803b34`；JNI 28 个。
- 前端：`ChatDeskLine.playedSent`；`playedReceiptTarget(cache,chatJid,id)`（canonical；排除空/local/缺失/fromMe/deleted/playedSent/msgType!=AUDIO；群聊要求 sender，私聊 sender=""）；`markPlayedSent`（updateLine 幂等设 true）；Manager `markPlayed` 连接时取 target，异步 Native.markPlayed，成功 markPlayedSent+save，失败 Toast；`VisualAudioContent(...,onPlayed)` OnCompletionListener 完整结束调用 onPlayed，VisualBridgeBubble 增 onAudioPlayed，screen 传 manager.markPlayed(chatJid,it)。
- 测试：cache 新增 played 资格/群 sender/幂等/排除自发local缺失图片/重试不影响 playedSent，全套 40 项通过。限制：仅 App 内完整播放对方语音；视频不外发 played；超时重播可能重发；真机待验证。
- **v4.29.0 正式发布**：Actions run `50352742170` attempt 1 成功；官方 APK 55,547,470 bytes，SHA-256 `006da6dd39350e7e11a897f3c812ce54bd2a311a9c3bee94ece27124142e7a13`（本地构建 `f844ad50…`）；v2/v3 签名、zipalign 通过；官方 APK lib 仅含新版自有 `libchatdesk_bridge.so`（arm64 20,265,760 / x86_64 23,717,936），`wupp|whatsbridge` 命名条目 0；v4.28.0 免 API 更新器实测发现 v4.29.0。

## Round 44：真实聊天草稿本地保留（v4.30.0，不改原型视觉）

- 缓存 `ChatDeskBridgeCache.drafts`（默认 emptyMap）；`setDraft(cache,chatJid,text)`：canonical key；existing；value=text.take(4000)；同值返回原 cache；value.isBlank() 且 existing 非空→remove；空白且本来为空→原 cache；不同会话独立。
- Manager `saveDraft`；VisualChat draft `rememberSaveable(chatJid)` 初始取 `manager.cache.drafts[canonical]`；`latestDraft by rememberUpdatedState(draft)`；现有 `DisposableEffect(chatJid)` onDispose 增加 `manager.saveDraft(chatJid,latestDraft)`；发送文字/选择图片文件后 draft 清空，离开即清除草稿；其余模态不影响文字草稿。
- 测试：cache 新增 1 项草稿分会话保存/更新/同值幂等/LID-PN canonical 共享/空白清除/清除不影响其它会话/4000 上限，全套 41 项通过。限制：仅离开聊天页时落盘（进程在聊天页被杀可能丢最后输入）；只存文字；无草稿列表/搜索/同步；Rust 未改（28 JNI）。

## 结项总览（v4.0.0 – v4.30.0）

- 自有协议桥：纯自有 Rust crate `chatdesk-bridge` + 自有 JNI 包 `com.ctomall.chatdesk.bridge` + 自有 `{"schema":1,"type","payload"}` 事件信封；基于 `whatsapp-rust`（MIT）与自研投影/缓存/UI，不链接或打包 Wupp 二进制/代码/包名/身份；APK lib 仅自有 `libchatdesk_bridge.so` 两 ABI + AndroidX，`wupp|whatsbridge` 命名条目 0。
- 已交付能力：自有桥连接/配对码/QR/登录态；文本收发；入站解包与媒体类型识别；回执（已送达/已读/已播放；群聊与私聊已读）；表情回应/编辑/撤回（本地与远端）；历史同步（会话/名称/媒体元数据）与联系人 pushname 回填；LID/PN 重复线程合并；图片/语音/文件/视频的发送与入站下载/本地展示/播放/打开；视频与语音录制发送（audio/mp4 普通音频）；贴纸下载与静态预览；位置入站地图卡片与当前位置发送；联系入站卡片/拨号与名片发送；创建投票/投票卡片；失败消息重发；未读本地清零与真实已读/played 回执；草稿本地保留；免 GitHub API 在线更新与标签固定 APK URL。
- 验证：41 项 JVM/Robolectric 测试（Contract 3 / Cache 32 / FullWorkspace 6）；每个正式版本均经 GitHub Actions 构建/测试/签名发布，下载官方 APK 核对 update.json 大小/SHA-256、v2/v3 签名、证书 SHA-256、zipalign 与无 Wupp 命名条目；上一正式版更新器逐一实测发现新版本；Rust 导出 28 个自有 JNI。
- 最新正式版：v4.30.0（4030000），官方 APK 55,547,470 bytes，SHA-256 `9c31c2d096b5d220e6bfc63e1c68e7a6f8390a0dadebadd913f346c959e3222a`，Actions run `50354352059`；v4.29.0 更新器实测发现；模拟器主列表截图见 `docs/evidence/v4.11.0-main-list.png`。
- 真机验证边界：真实账号的扫码/配对码、收发、历史下发、媒体下载/播放、位置、联系人、投票、群聊已读/played 等依赖 WhatsApp 服务与本人手机；自动化覆盖编译、契约/缓存/回归测试、签名与发布完整性；文档中逐项列明仍需真机确认的限制。
- 后续可选增强（不阻塞本次改造目标）：群组管理/资料、头像与资料页、投票内投票/票数、OGG/Opus PTT 语音、视频缩略图/内置播放器、状态/通话等；继续遵守“视觉以原原型为准，改样式前先确认”。
- **v4.30.0 正式发布**：Actions run `50354352059` attempt 1 成功；官方 APK 55,547,470 bytes，SHA-256 `9c31c2d096b5d220e6bfc63e1c68e7a6f8390a0dadebadd913f346c959e3222a`（本地构建 `1802ca01…`）；v2/v3 签名、zipalign 通过；官方 APK lib 仅含新版自有 `libchatdesk_bridge.so`（arm64 20,265,760 / x86_64 23,717,936），`wupp|whatsbridge` 命名条目 0；v4.29.0 免 API 更新器实测发现 v4.30.0。

## v4.31.0：功能入口可见性改造①——首页发起 WhatsApp 私聊（不改整体视觉）

- 新目标 `goal-1795a42a-c385-465a-864b-2409ccf4e0a9`，计划 `docs/CHATDESK_FEATURE_ACCESS_PLAN.md`；本版本对应 v431-home-new-chat。
- Rust 新 JNI `nativeResolvePhone(requestId, rawPhone): Boolean`（第29个）：校验 requestId；单号码格式规范化（可带 +、空格、-、括号，必须 7–15 位数字且不以 0 开头）；非法→`contact.resolved(invalid)`；client 不存在→offline；`client.contacts().is_on_whatsapp(&[pn_jid]).await`；Ok 结果 is_registered→registered（jid=pn_jid 或查询 jid，altJid=lid 可选，isBusiness），contact_error→error；明确未注册→not_registered；Err→error；全部带 requestId/phone/jid/altJid/message。新库：x86_64 24,125,872 bytes SHA-256 `1f831663119ef4302e97f22adbdbf826614a0dabb6e878618aac135e036e304e`；arm64-v8a 20,343,072 bytes SHA-256 `80f19137f83ea393e5f12d7a9b6ff923a553b0981939a1e8c589b5fe6bc6db20`。
- 契约：`ChatDeskContactResolution`；`ContactResolved`；parse/reduce 新事件；Manager `contactResolution`、`resolvePhone`（连接/格式前置检查，requestId）、`clearContactResolution`、`openVerifiedChat`（只接受 registered PN，若 altJid 为 LID 则显式 applyIdentityMappings，返回 canonical，不创建线程）；threadName 兜底 cache.contactNames。
- UI：`ChatDeskNewSessionSheet` + `SheetKind.NewSession`；TabScreens“＋”及空态按钮打开该面板；面板已连接时搜索（`ChatDeskNewChatPolicy.candidates`）、手机号输入、核验状态；未连接/连接中引导连接；本机记录按钮打开原 ContactPickerSheet；“新建本机记录”路径 Robolectric 验证。
- 身份/账号：删除 `reconcileSameNameDirectThreads` 及调用；`applyOwnJid` 同账号保留、首次补写、不同非空账号重置全部界面缓存；State 与 ingest 使用；测试改为同名 PN/LID 保持分离直到显式映射；新增账号切换清空测试；文案更新（真实会话空态/设置原生桥说明/帮助/主列表空态）。
- 测试：全套45项通过（Contract4/Cache33/SessionAccess2/FullWorkspace6）。限制：真实 `is_on_whatsapp` 核验与主动发出第一条消息待本人在已配对账号验证；本轮未做附件面板/媒体直接操作（v4.32/v4.33）；非官方风险提示不变。
- **v4.31.0 正式发布**：Actions run `50421085719` attempt 1 成功；官方 APK 56,053,710 bytes，SHA-256 `c9b70bd6af03eaaf274c9a0a29e12917b98b13b4e5e953dfb40e3078497cfbfe`（本地构建 `99a3b356…`，56,053,710 bytes）；v2/v3 签名、zipalign 通过；官方 APK lib 仅含新版自有 `libchatdesk_bridge.so`（arm64 20,343,072 / x86_64 24,125,872），`wupp|whatsbridge` 命名条目 0；v4.30.0 免 API 更新器实测发现 v4.31.0。模拟器（emulator-5554）安装启动实测：空态点“新建会话”→新面板显示“发 WhatsApp 消息/尚未连接/去连接 WhatsApp/仅记在本机/新建本机记录”；真实坐标点击“新建本机记录”进入原本机联系人面板（截图/UI dump 存 `docs/evidence/v4.31.0/`）。已连接/号码核验状态面板未在模拟器实测（无测试账号）。

## v4.32.0：功能入口可见性改造②——统一附件面板（不改整体视觉）

- 新增 `ChatDeskAttachPolicy.kt`：`ChatDeskPendingAttachment.Media/Contact/Location`；摘要（图片/视频/文件、名片、位置时间/精度/超过10分钟标“上次已知位置”/未知时间）；`blockReason`（离线/空名/空路径/无坐标）。
- 新增 `ChatDeskBridgeAttachUi.kt`：`BridgeAttachAction`（Image/Video/File/Location/Contact/Poll）；`BridgeAttachmentPanel`（ModalBottomSheet 同原样式，2×3 文字+图标磁贴，收件人姓名，取消/拒绝提示）；`BridgeSendConfirmDialog`（收件人+摘要+取消/发送）。
- VisualChat：状态 `showAttachmentPanel`/`pendingAttachment`；回形针→`showAttachmentPanel=true`，描述改为“发送附件：图片、视频、文件、位置、联系人、投票”；图片快捷键保持；新增 videoPicker（`video/*`→Read duration→pending VIDEO）；documentPicker 永远 pending DOCUMENT（不再按 MIME 自动变视频）；contact→pending Contact；finishLocation→pending Location（lat/lng/time/accuracy）；`onAttachAction` 统一六动作并供原会话选项三旧入口复用；`confirmPendingAttachment` 只在确认后调 manager.send* 并在媒体发送后清 draft；投票确认补离线检查；`LaunchedEffect(connected)` 断开时关面板并丢待发；草稿在取消/拒绝选择器时保留。
- 测试：AttachmentPolicy 4项（摘要/路由/名片/定位新旧/阻止原因）+ AttachmentUi 2项（六标签与逐项 OnClick 路由、确认框取消不触发 confirm/发送触发 confirm）全过；全套 51 项。Rust 未改（仍29 JNI）。
- 限制：面板仅在已连接 WhatsApp 聊天页显示；emulator-5554 无已登录测试账号，未取得已连接面板模拟器截图；真实选图/选视频/联系人读取/定位确认/发送待本人手机验证；文字与语音发送没有新增加确认。
- **v4.32.0 正式发布**：Actions run `50422239909` attempt 1 成功；官方 APK 56,053,706 bytes，SHA-256 `5ddf3eafeb07de90e06f659c6347362af23b916474b23333fb636a3d1cf8c632`（本地构建 `892d0ffd…`，56,070,090 bytes）；v2/v3 签名、zipalign 通过；APK lib arm64 20,343,072 / x86_64 24,125,872，`wupp|whatsbridge` 命名条目 0；v4.31.0 免 API 更新器实测发现 v4.32.0。emulator-5554 安装启动冒烟：versionName 4.32.0 / code 4032000，首页与“新建会话”仍正常显示（docs/evidence/v4.32.0-emulator-smoke.xml）。已连接六磁贴面板/确认框以 Robolectric Compose 测试验证，未在模拟器实测真实发送。

## v4.33.0：功能入口可见性改造③——媒体气泡直接下载、失败重试与不可用说明

- Rust：`MEDIA_MESSAGES` 由 id 改为 `chatJid\u{1f}id`；`MEDIA_CHAT_ALIASES` 记录当前连接显式 PN↔LID（history mappings 先于 conversations 填充），`media_chat_keys`/`canonical_media_chat`/`lookup_media_message`；`build_and_spawn` 开新客户端前清空两个缓存（账号/重连隔离）；新增第30个 JNI `nativeMediaAvailable(chatJid,messageId)`；五个下载 JNI 改用 `emit_media_failure` → `media.failed {chatJid,messageId,kind,reason,message}`（unavailable/offline/error），成功仍 media.downloaded。新库：x86_64 23,811,504 bytes SHA-256 `fb5aa64e8116e5ff5812ee5f11a157c8f708b64e4c13da438c6672b4f1adf7ea`；arm64-v8a 20,352,928 bytes SHA-256 `0e754f6ce6551a66c6f181bcc80c0480a6b5211b0334715b70a7a9a6ba499ab5`。
- Contract：`MediaFailed` + parse/reduce（不置 error/disconnected）。Manager：`mediaTasks`/`mediaAvailability`、`refreshMediaAvailability`、统一 `startMediaDownload`（五类、任务键 canonicalChat␟id、DOWNLOADING去重、成功 applyMediaDownloaded+清任务、失败默认原因/具体事件、离线标记失败不崩状态）、`downloadMedia`；原 downloadImage/Audio/Document/Video/Sticker 兼容委托；账号切换清空媒体状态；MediaDownloaded 事件也清任务/标 available。
- UI：`ChatDeskMediaPolicy`（presentation：READY/CHECKING/DOWNLOADABLE/DOWNLOADING/FAILED/UNAVAILABLE；大小格式化；本地缺失“重新下载”/不可用文案）；`VisualMediaActionBar`（下载+大小、加载、错误+重试、不可用纯文字）；VisualBridgeBubble 新参数 mediaUi/onDownloadMedia，在气泡底部显示动作条并移除旧“点按可下载”提示；IMAGE 分支仅当本地文件存在时预览；AUDIO hint 使用状态；DOCUMENT 未就绪 hint 使用状态；screen `LaunchedEffect(chatKey,pendingMediaIds)` 调 refreshMediaAvailability；`file_paths.xml` 加 cache-path chatdesk_out（仅该子目录）。
- 测试：新增 contract media.failed（5个contract）、MediaPolicyTest 4、MediaUiTest 1（动作条下载+大小→点击→重试→不可用无按钮）；全套57项通过。限制：未在已登录设备真实下载；原始媒体缓存进程重启/重连清空；无取消/百分比；视频外部播放。
- **v4.33.0 正式发布**：Actions run `50423554448` attempt 1 成功；官方 APK 55,772,146 bytes，SHA-256 `d82aff5907a29d26a2ef6b9597273d211144cea9eb768ccb069398f8e253840f`（本地构建 `508146ab…`，55,772,146 bytes）；v2/v3 签名、zipalign 通过；官方 APK lib 仅含新版自有 `libchatdesk_bridge.so`（arm64 20,352,928 / x86_64 23,811,504），`wupp|whatsbridge` 命名条目 0；v4.32.0 免 API 更新器实测发现 v4.33.0。emulator-5554 安装启动冒烟通过（versionName 4.33.0 / code 4033000，首页正常，docs/evidence/v4.33.0-emulator-smoke.xml）；无已登录账号，媒体气泡下载/播放/打开以 Robolectric/Compose 测试验证，未做真机下载验收。

## v4.34.0：功能入口可见性改造④——草稿预览、真实归档与最终说明一致性（收尾）

- 列表：新 `ChatDeskThreadListPolicy`（draftPreview 去首尾/折叠空白/前缀“草稿：”/80字上限；archivedCount 排除 legacy；visibleThreads 过滤 legacy、archived 匹配、搜索 name/lastText/draft/jid、按时间倒序）；`ChatsTab` `archivedOnly` 状态；默认不显示 archived，归档行点击切换视图，count/“全部会话”返回/空态；`BridgeThreadRow` 原预览位优先 draftPreview（accentInk/SemiBold），时间/线程不变；搜索包含草稿。
- 状态/文案：聊天页 `online=false`、副标题“自有协议桥已连接”；菜单“本机记录全部标为已读”；删除列表菜单/联系人面板“新建群组”及本机联系人群组按钮；删除设置中限时消息/账户安全/两步验证/关联新渠道的假入口；隐私设置已读回执/在线状态标“本机偏好”并说明不更改 WhatsApp；BridgeCard、连接页版本/风险、设备关联文案更新为当前能力并指向指南。
- 指南：`Specs` FEATURE_META 加 bridgeGuide；`FeatureScreen` 路由 `BridgeGuideFeature`（新文件）；ToolsTab 加“了解 ChatDesk→功能与用法”；指南五块与真实按钮“去聊天列表/查看连接状态”。
- 测试：新增 ThreadListPolicyTest3（草稿预览/真实归档视图计数与搜索隔离/草稿不改消息时间并恢复上一条）；FullWorkspace 增加归档空态往返与指南检查；全套60项通过（Contract5/Cache33/SessionAccess2/AttachmentPolicy4/AttachmentUi2/MediaPolicy4/MediaUi1/ThreadList3/Full6）。Rust 未改（30 JNI）。限制：归档仅来自 HistorySync、无 App 内归档动作；草稿仅离页落盘/列表80字摘要；已连接/真实归档/草稿状态由策略与Compose测试覆盖，模拟器仅离线空态与指南实测。
- **v4.34.0 正式发布**：Actions run `50424805281` attempt 1 成功；官方 APK 55,772,146 bytes，SHA-256 `8dcaa3d335cc6507783f78bba84cbc5cf029d14a319f0e5bb1562009a4b90dac`（本地构建 `a074f7ae…`，55,788,530 bytes）；v2/v3 签名、zipalign 通过；APK lib arm64 20,352,928 / x86_64 23,811,504，`wupp|whatsbridge` 命名条目 0；v4.33.0 免 API 更新器实测发现 v4.34.0。emulator-5554 安装后实测默认空态与“已归档”真实空态（截图 docs/evidence/v4.34.0/02-archived-empty.png、ui dump），指南页以 FullWorkspaceTest Compose 验证（模拟器操作期间其他前台应用取得焦点，未取得指南模拟器截图）。v4.31→v4.34 四项任务全部完成。

## v4.35.0：前端功能接协议桥①——真实会话归档/置顶/静音

- 新目标 `goal-3dd69af1-bbed-4020-b772-646981864b54`；Timeline `tree-856b9ac89306d14a`；v435-chat-actions。
- Rust 第31个 JNI `nativeChatAction(requestId, chatJid, action): Boolean`：支持 archive/unarchive/pin/unpin/mute/unmute；调 `client.chat_actions()` 对应方法（archive_chat(&jid,None)、unarchive_chat(&jid,None)、pin_chat/unpin_chat/mute_chat/unmute_chat）；成功 event `chat.action_result {requestId,chatJid,action,ok:true,message:""}`；后端错误 event ok=false message=`WhatsApp 未确认此操作：…`；参数/JID/未连接 event ok=false 并返回 false；不使用 bridge.error。新库：x86_64 24,996,528 bytes SHA-256 `84d5ba04b5ef5028aade8ef09450199f1c73200763e6832a329d5334301a8090`；arm64-v8a 21,136,032 bytes SHA-256 `32c8046d7c12e94ff52f0e03b8fb284a93afc65f2bf731f6d7c9cca7b5983efa`。
- 契约：`ChatActionResult` parse/reduce不置错。缓存：`ChatDeskThread.muted` 默认 false；所有 pending 构造保留 muted；applyHistory 保留 old muted；mergeThreads muted 取或；`applyChatAction` 仅修改 archived/pinned/muted（pinned 1/0）并保持置顶优先排序，其它字段不变；未知/缺失/重复 no-op。`ChatDeskThreadListPolicy.visibleThreads` 排序置顶优先再时间倒序。
- Manager：`pendingChatActions`（requestId→canonical jid），`performChatAction` 校验+去重+异步 JNI；`ChatActionResult` 分支匹配 pending，ok且chat匹配→applyChatAction+save+Toast 成功文案，失败→Toast 后端消息并保持原状态，过期/未知 requestId 忽略；账号切换清 pending。`ChatDeskActionPolicy.options(thread)` 按 archived/pinned/muted 给正向/反向按钮与成功文案。
- UI：VisualChat 会话选项弹窗改可滚动，加“会话管理（WhatsApp）”三按钮（禁用条件 actionBusy、等待文案、说明），保留原连接与发送内容按钮；BridgeThreadRow 预览行显示“置顶”/bell-off 静音图标；Guide 更新归档/置顶/静音真实操作说明。
- 测试：新增 Contract chat.action_result、ActionPolicyTest2、Cache applyChatAction；全套64项通过（Contract6/ActionPolicy2/Cache34/SessionAccess2/AttachmentPolicy4/AttachmentUi2/MediaPolicy4/MediaUi1/ThreadList3/FullWorkspace6）。限制：真机未登录账号未实测后端 chat_actions；静音无限期；历史静音状态未解析；无超时取消。
- **v4.35.0 正式发布**：Actions run `50447045737` attempt 1 成功；官方 APK 57,759,986 bytes，SHA-256 `b114607ee085417dc48567b2bcd38dad4c4a2f9821a3693ba98eaaa6cbb77177`（本地构建 `ae2cd285…`，57,759,986 bytes）；v2/v3 签名、zipalign 通过；官方 APK lib arm64 21,136,032 / x86_64 24,996,528，`wupp|whatsbridge` 命名条目 0；v4.34.0 免 API 更新器实测发现 v4.35.0。待继续：v4.36 拉黑/解除接入 blocking、v4.37 资料/状态等后端能力。

## v4.36.0：前端功能接协议桥②——真实私聊拉黑/解除（blocking API）

- Rust 第32、33个 JNI：`nativeBlockContact(requestId, chatJid, block:jboolean)`：校验 requestId + 私聊 PN/LID（`@s.whatsapp.net`/`@lid`），否则 event `contact.block_result` ok=false 返回 false；client/JID 错误 event false；`client.blocking().block/unblock(&jid)`；Ok 发 `contact.block_result {requestId,chatJid,action:"block"|"unblock",ok:true,message:""}`，Err event ok=false message `WhatsApp 未确认此操作：…`，均不用 bridge.error。`nativeBlockingState(requestId, chatJid)`：私聊校验；`runtime().spawn` 调 `client.blocking().is_blocked(&jid)`；Ok `contact.block_state {requestId,chatJid,blocked,ok:true,message:""}`，Err ok=false blocked=false + `无法确认拉黑状态：…`。新库：x86_64 24,739,888 bytes SHA-256 `595d2a2c5121c633b898df5a4bb0c4a50c763c2678614c2a6925090a9c0ba074`；arm64-v8a 21,182,112 bytes SHA-256 `d9fa4b088cc39988748c31f330ef85c432dab6253d7320e776b7d4aabe465816e`。
- Contract：`BlockResult`/`BlockState` 解析，reduce 不改 connected/phase；Kotlin wrapper blockContact/blockingState。缓存：`ChatDeskThread.blocked` 默认 false；pending 构造/applyHistory/mergeThreads 保留（合并取或）；`applyBlockState` 只改目标线程 blocked；同值/未知 no-op；不改消息草稿未读置顶归档静音。
- Manager：`pendingBlockRequests: Map<requestId,PendingBlockRequest(chatJid,action query|block|unblock)>`；`refreshBlockState` 仅已连接私聊且该会话无 pending，异步 nativeBlockingState；`performBlockAction` 校验私聊+已连接+无 pending，异步 nativeBlockContact；`BlockResult` 仅匹配 pending 非 query：成功 applyBlockState(action=="block")+save+Toast，失败 Toast 保持原状；`BlockState` 仅匹配 pending query：成功 applyBlockState(blocked)+save，失败 Toast；账号切换清空 pending。`ChatDeskActionPolicy.blockOption(thread)` 给 block/unblock 文案/成功文案。UI：会话选项“隐私（WhatsApp）”按钮动态、等待/查询文案、仅私聊显示、离线禁用；打开菜单 `LaunchedEffect(showMenu,chatKey,connected)` 调 refreshBlockState；列表行“已拉黑”红字；指南更新。
- 测试：新增 Contract block events（7）、ActionPolicy blockOption（3）、Cache applyBlockState（35）；全套67项通过。限制：真实 blocking/映射查询待真机；仅私聊；is_blocked 需 LID/PN 映射，失败提示且不猜测；本地联系人标记仍仅本地。
- **v4.36.0 正式发布**：Actions run `50447927807` attempt 1 成功；官方 APK 57,536,114 bytes，SHA-256 `2e5446e3655ec137c3ee0c28690ca4e99e33ce1f8f75b766d35b861ca0c9addf`（本地构建 `f4fb89a2…`，57,536,114 bytes）；v2/v3 签名、zipalign 通过；官方 APK lib arm64 21,182,112 / x86_64 24,739,888，`wupp|whatsbridge` 命名条目 0；v4.35.0 免 API 更新器实测发现 v4.36.0。待继续：v4.37 资料/状态等后端能力。

## v4.37.0：前端功能接协议桥③——真实推送名称与个性签名（profile API）

- Rust 第34、35个 JNI：`nativeSetPushName(requestId,name):Boolean`：trim；空 requestId/name → profile.push_name_result ok=false 返回 false；client 不存在 event ok=false 返回 false；`client.profile().set_push_name(&name).await`；Ok(Synced)→ok true syncPending false message 已更新并同步；Ok(SyncPending{..})→ok true syncPending true message pending；Ok(_)→ok true syncPending true 未确认；Err→ok false message `WhatsApp 未确认资料更新：…`。`nativeSetAboutText(requestId,text):Boolean`：trim；空 requestId false event；client none event false；空文本 clear_text_status，非空 set_text_status(&text,None,TextStatusExpiry::Never)；Ok→profile.about_result ok true cleared/message；Err→ok false message。顶层显式 `use whatsapp_rust::{PushNameOutcome, TextStatusExpiry}`（Prelude 未导出）。新库：x86_64 24,890,544 bytes SHA-256 `a081af498ce0322d97a40a05e9c07d199b2255584db17fc1a80d105213f4b207`；arm64-v8a 21,302,688 bytes SHA-256 `1d13c8e58a9aeecf8935f618e48e497d223966370c47138815df398f31c69e19`。
- Contract：`PushNameResult {requestId,name,ok,syncPending,message}`、`AboutResult {requestId,ok,cleared,message}`；parse events `profile.push_name_result`/`profile.about_result`；reduce 仅 lastEventType。`ChatDeskProfilePolicy`/`ChatDeskProfileUi`；Manager `profileUi`、`setPushName`/`setAboutText`（空名本地拒绝；未连接提示；pending 去重；requestId 匹配；派发失败清理；账号切换重置）；ProfileSheet 新增真实资料区与结果提示；Settings AccountDetail 文案、Guide 新增资料块。测试新增 Contract2、ProfilePolicy3、FullWorkspace ProfileSheet 检查；全套71项通过。限制：真实 profile 接口待真机；不读取现有值；SyncPending 不自动重试；About 固定永久；头像图片/WhatsApp 状态/联系人详情未接入。
- **v4.37.0 正式发布**：Actions run `50448691797` attempt 1 成功；官方 APK 57,817,842 bytes，SHA-256 `5939396905bdf9fda185167244f194e5044ccf14db47caf19d83b9221f795750`（本地构建 `ef48bb19…`，57,834,226 bytes）；v2/v3 签名、zipalign 通过；官方 APK lib arm64 21,302,688 / x86_64 24,890,544，`wupp|whatsbridge` 命名条目 0；v4.36.0 免 API 更新器实测发现 v4.37.0。本轮新目标 v4.35→v4.37 三项任务全部完成。

## v4.38.0：日常可用（选 A）第一步——主流程稳定性修复

- 新目标 `goal-3f08c90c-fc8d-40d5-ad92-7a0d3e83acaa`；Timeline `tree-1640315d3e5ec35e`；v438-core-stability。只修稳定性，不加功能、不改视觉、Rust 未动（35 JNI）。
- `ChatDeskEventEnvelope.reduce` 的 `Failure` 分支由 `phase=error,connected=false` 改为仅 `message=event.message,lastEventType="bridge.error"`；普通操作错误不再导致输入栏消失/误断开；连接生命周期仍由 `bridge.state` 控制。Contract 测试更新（`bridge.error` 后仍 connected/phase connected/loggedIn true，message 保留；`bridge.state logged_out` 仍断开）。
- `ChatDeskBridgeCacheOps.recoverInterruptedSends`：启动 loadCache 包装迁移；只将自发、未撤回、id `local-` 且 status SENDING 的行改 FAILED/failure 说明“发送已中断，未确认是否到达；重发可能重复”；幂等；不改线程/草稿/收到消息/SENT 服务器 ID。新增 Cache 测试 36。
- Manager 超时：`performChatAction` 20s 清除 pending + Toast；`refreshBlockState` 20s 清 query + Toast；`performBlockAction` 20s 清 pending + Toast；`setPushName`/`setAboutText` 20s 清对应 pending、设 ok=false 与超时消息并 Toast；`startMediaDownload` 30s 将 DOWNLOADING 任务置 FAILED“下载超时，请重试”；晚到成功仍 applyMediaDownloaded/清任务，晚到失败不覆盖非 DOWNLOADING 状态。新增 `import kotlinx.coroutines.delay`。
- 测试：全套72项通过（Contract8/Action3/Cache36/Profile3/Session2/AttachmentPolicy4/AttachmentUi2/MediaPolicy4/MediaUi1/ThreadList3/Full6）。限制：未真机验证弱网/超时；超时阈值固定；发送调用本身无前端超时；无自动重试。下一步 v4.39 简化主页/本机入口。
- **v4.38.0 正式发布**：Actions run `50454527472` attempt 1 成功；官方 APK 57,834,226 bytes，SHA-256 `cde592fd83f72d4fe8d4fb34dec61ceef650d5423f5537a4c9f3ede5d4714934`（本地构建 `8d049833…`）；v2/v3 签名、zipalign 通过；APK lib 与 v4.37 相同（arm64 21,302,688 / x86_64 24,890,544），`wupp|whatsbridge` 命名条目 0；v4.37.0 免 API 更新器实测发现 v4.38.0。下一步仍为 v4.39 减少界面混淆与真机验收。

## v4.39.0：日常可用（选 A）第二步——主页聚焦 WhatsApp，收拢本机入口

- `BottomNav` 只渲染 `Chats`、`Tools`；进入 Calls/Updates 子页时 Tools 保持 active；`CallsTab` 标题改“本机通话记录”+返回 Tools；`UpdatesTab` 标题改“本机近况”+返回 Tools；Calls 空态说明为系统拨号而非 WhatsApp 通话。
- `ToolsTab` 新增分组“本机工作台（非 WhatsApp）”：本机近况→switchTab(Updates)、本机通话记录→switchTab(Calls)，明确副标题。
- `ChatsTab` 移除顶部 camera/StatusComposer 本机近况入口；空态“还没有 WhatsApp 会话”+新说明；列表本机记录前加“本机记录 · 仅保存在本机，不会发送”/搜索时“本机记录搜索结果 · 仅在本机，不会发送”标题；WhatsApp 线程位于本机记录之前；原卡片/行样式不变。
- Guide 更新底部入口说明与不支持项；FullWorkspaceTest 更新空态文字并新增底部导航（工具存在、通话/更新不存在）与 Tools 本机工作台检查；全套72项通过。Rust 未改（35 JNI）。限制：真机视觉/使用待用户确认；本机记录仍在主列表带分隔标题；WhatsApp 通话与 Status/动态仍未支持。
- **v4.39.0 正式发布**：Actions run `50455320789` attempt 1 成功；官方 APK 57,834,226 bytes，SHA-256 `4857fa800590de208f42dc31c464d16a15a3c799e49f6e2161fe8e577302cbdd`（本地构建 `990e1b64…`）；v2/v3 签名、zipalign 通过；APK lib 与 v4.38 相同（arm64 21,302,688 / x86_64 24,890,544），`wupp|whatsbridge` 命名条目 0；v4.38.0 免 API 更新器实测发现 v4.39.0。emulator-5554 实测：首页底部两 Tab“聊天/工具”、空态“还没有 WhatsApp 会话”；Tools 下滑看到“本机工作台（非 WhatsApp）”及本机近况/本机通话记录（截图 `docs/evidence/v4.39.0/01-home-two-tabs.png`、`02-tools-local-workspace.png`）。待用户本人真机验收主流程。

## v4.40.0：稳定性补丁（界面同 v4.39）

- 新 `ChatDeskSaveGate`（@Synchronized next()/isLatest(token)）；Manager `save()` 领 token，锁内仅 isLatest 时写文件，避免 Dispatchers.IO 并发保存乱序导致旧快照覆盖新状态。测试 `ChatDeskSaveGateTest`。
- Manager `State` 分支重写为块：当 event.phase != "connected" 时立即清空 pendingChatActions/pendingBlockRequests；profileUi 的 pushName/about pending 置 false、ok=false 并设置“连接已断开…结果未确认；重连后可重新提交”；mediaTasks 中 DOWNLOADING → FAILED(“连接已断开，请重试”)；随后保留 ownJid 变更处理（首绑/切号重置）。普通 `bridge.error` 仍不改连接状态（v4.38）。
- 测试：SaveGate1 + 原有72项 = 73项全过。Rust 未改（35 JNI）。未真机验证，等待用户按 docs/REAL_DEVICE_CHECKLIST.md 实测。
- **v4.40.0 正式发布**：Actions run `50456084219` attempt 1 成功；官方 APK 57,834,226 bytes，SHA-256 `64ab6c63078617ccaf4724d3aad26e2f06424b5011ef948083ec01388e480e01`（本地构建 `cacb3a66…`）；v2/v3 签名、zipalign 通过；APK lib 与 v4.39 相同（arm64 21,302,688 / x86_64 24,890,544），`wupp|whatsbridge` 命名条目 0；v4.39.0 免 API 更新器实测发现 v4.40.0。首次下载被传输截断（9,169,920 bytes），重下完整并核对清单一致。仍待用户真机反馈。
