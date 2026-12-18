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
