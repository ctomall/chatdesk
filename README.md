# ChatDesk 原生版

按 [ChatDesk 原型 v1.0.2](https://github.com/ctomall/chatdesk-prototype/releases/tag/v1.0.2) 的界面、交互和动效，用 **Kotlin + Jetpack Compose** 原生重写的 Android 应用。

- 应用名称：**ChatDesk**
- 包名：`com.ctomall.chatdesk`
- 当前版本：`2.0.3`（versionCode `2000003`）
- 设置 → 已关联的设备 → 检查原生桥：按需加载 [Wupp v1.1.2](https://github.com/hanzalaramz/Wupp/releases/tag/v1.1.2) 的三种 ABI 原生库，仅查询离线状态，不初始化账号。许可见 [Wupp MIT](app/src/bridge/assets/Wupp-MIT.txt)。原始 universal APK 的 SHA-256 为 `72963c72385824b7bd9f303cd5cb682ad2eee7247cb4226681e3faedd3f5cfa0`。
- 下载：[GitHub Releases](https://github.com/ctomall/chatdesk/releases/latest)
- 验证与已知限制：[docs/QA.md](docs/QA.md)

> **数据边界：** 这是 v1.0.2 交互基线的**本地演示版**。联系人、消息、通话、近况和工具数据全部是本机的虚构示例；尚未接入 WhatsApp Cloud API、真实通话或 AI 后端，也不会连接个人 WhatsApp 账号。正式上线前请勿用于真实客户数据。

| 会话列表 | 会话与风险提示 | 通话 |
| --- | --- | --- |
| ![会话列表](docs/screenshots/01-chats.png) | ![风险会话](docs/screenshots/06-chat-risk.png) | ![通话](docs/screenshots/03-calls.png) |

| 更新 | 工具 | 设置（深色） |
| --- | --- | --- |
| ![更新](docs/screenshots/04-updates.png) | ![工具](docs/screenshots/05-tools.png) | ![设置深色](docs/screenshots/08-settings-dark.png) |

| 在线更新（真实 latest） | 主题设置 | 关于 |
| --- | --- | --- |
| ![在线更新](docs/screenshots/11-update-up-to-date.png) | ![主题设置](docs/screenshots/09-theme-settings.png) | ![关于](docs/screenshots/10-about.png) |

## 已还原的功能

- **聊天**：会话列表、搜索、归档入口、未读数、新建会话面板、会话详情、文本发送与送达/已读状态、表情、快速回复、附件面板、示例图片/位置、风险消息与验证说明、举报/拉黑、联系人资料与聊天设置。
- **通话**：快捷入口、呼叫联系人、数字键盘、呼叫等待→接通计时、静音/扬声器、挂断与通话记录、清除/恢复示例记录、定时/特别关注/搜索通话面板。
- **更新**：近况卡片横向列表、全屏查看与进度条、自动切换、文字近况发布和背景选择。
- **工具**：效果卡片与说明、目录、推广、快速回复管理、问候/离开消息、列表入口和在线更新入口。
- **设置**：个人资料、关联设备、账户、隐私、聊天主题（浅色/深色/跟随系统）、通知、存储、社交关联、关于与重置演示数据。
- **原生在线更新**：读取 GitHub Release 的 `update.json` 与 APK，在本机校验 SHA-256、包名、versionCode、签名证书，再打开系统安装器（用户仍需在系统界面确认）。
- **交互**：统一的按压回弹与着色、原生涟漪、开关拉伸、搜索聚焦光晕、抽屉/页面过渡、主题切换光波和 Toast 进出场；全部共用 [DsMotion 动效 token](docs/MOTION.md)，遵循系统 animator 时长缩放。屏幕阅读器语义、48dp 触控热区和深色文字对比度在重写中保留。
- **持久化**：会话、通话、近况、设置和草稿保存在本机（SharedPreferences）；关于页可重置演示数据。

## 与 v1.0.2 原型的关系

- v1.0.2 原型是 `com.ctomall.chatdesk.prototype`（Android WebView）；本项目是独立的原生实现 `com.ctomall.chatdesk`，两者可以同时安装，**不能直接覆盖升级**。
- 原生版后续版本保持相同包名与签名证书，因此在应用内 **工具 → 在线更新** 可以继续覆盖升级。
- 设计语言、文案和交互以 v1.0.2 为基线；没有接入外部服务。官方 Cloud API、后台、AI 编排和真实 AI 对话能力属于后续工作，不在本版本中。

## 工程结构

```text
app/src/main/java/com/ctomall/chatdesk/
  MainActivity.kt        Compose 入口与 update onResume
  ChatDeskApp.kt         根布局、返回栈、系统栏、主题光波
  Theme.kt               浅/深色 token 与 MaterialTheme 映射
  Motion.kt              DsMotion 时长与弹簧曲线 token
  Models.kt              @Serializable 数据模型与本地示例数据
  Store.kt               状态机、持久化、消息/通话/近况/设置动作
  Components.kt          按钮、头像、字段、开关、卡片等
  TabScreens.kt          聊天/通话/更新/工具四个 Tab
  ChatScreens.kt         会话详情、消息气泡、联系人资料
  SettingsScreens.kt     设置、子页面、功能页、关于
  MenuAndDialogs.kt      溢出菜单与确认对话框
  Sheets.kt              新建会话、附件、数字键盘、发近况等面板
  CallAndStories.kt      模拟通话、近况查看器、Toast
  UpdateController.kt    原生 GitHub Releases 更新器
  UpdateScreen.kt        在线更新页面与状态卡片
app/src/test/            JUnit + Robolectric Compose 快速验证
tools/make-release.mjs   生成 update.json 与 Release 说明
```

## 构建

环境：

- JDK 17
- Android SDK Platform 36、Build-Tools 36.0.0
- Node.js 22（仅用于生成 Release 资产）

```powershell
# 调试构建与 JVM/Robolectric UI 测试（首次会下载依赖）
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug

# 正式签名构建：先在 signing/credentials.properties 中配置本机密钥材料
.\gradlew.bat :app:assembleRelease
node tools/make-release.mjs
```

签名文件 `signing/release.p12`、`signing/credentials.properties`、`dist/` 和构建产物都已加入 `.gitignore`，不会上传。正式版使用独立于原型的签名证书；**后续更新必须沿用同一证书**，否则 Android 安装器会拒绝覆盖。

## 发布流程

1. 修改 `version.properties` 的 `VERSION_NAME` / `VERSION_CODE`。
2. 在 `release-notes/v<版本>.md` 写更新说明。
3. 提交并推送 `main`，创建并推送 `v<版本>` 标签（例如 `v2.0.1`）。
4. `.github/workflows/release.yml` 会运行测试、签名构建、生成 `update.json` 并创建 GitHub Release。

更新器会拒绝缺少有效 `update.json`/SHA-256、包名不同、versionCode 不递增或签名证书不一致的 APK。Actions Secrets：`CHATDESK_KEYSTORE_BASE64`、`CHATDESK_KEYSTORE_PASSWORD`、`CHATDESK_KEY_ALIAS`、`CHATDESK_KEY_PASSWORD`。

## 验证与已知限制

- `./gradlew :app:testDebugUnitTest`：包含版本号映射/示例数据单测，以及 Robolectric 下的 Compose 渲染、页面切换、发送消息、搜索输入、开关切换、菜单/对话框/各种底部面板测试。
- Robolectric 渲染截图位于 `app/build/native-screenshots/`；仓库 `docs/screenshots/` 中的图取自这套渲染，只用于界面验证，不代表真机运行记录。
- 本环境没有 Android 模拟器或已连接真机：系统安装器、安装未知应用设置页、真实完成覆盖安装/重启这些真机步骤仍需手动验证。
- 更新器已实测读取真实 latest 并判定版本；下载进度、校验阶段与系统安装器确认覆盖安装仍需真机验证。
- 没有接入真实 WhatsApp、通话、推送、AI、账号或云同步；本应用不声称与 WhatsApp 有关联或得到其背书。

## 许可

本仓库是内部原型工程，目前不附带对外开源许可。
