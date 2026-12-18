# ChatDesk 原生版 v2.0.2 验证记录

日期：2026-12-18（Asia/Shanghai）。以 [ctomall/chatdesk Releases](https://github.com/ctomall/chatdesk/releases) 的官方资产为准。

## 1. 发布资产

| 项目 | 结果 |
| --- | --- |
| tag / Release | `v2.0.2` · [ChatDesk 原生版 v2.0.2](https://github.com/ctomall/chatdesk/releases/tag/v2.0.2)（当前 latest，非 draft、非 prerelease） |
| 应用名 | ChatDesk |
| 包名 | `com.ctomall.chatdesk`（独立于原型的 `com.ctomall.chatdesk.prototype`） |
| versionName / versionCode | `2.0.2` / `2000002` |
| 最低 / 目标 SDK | minSdk 26 / targetSdk 34；compileSdk 36 |
| APK 大小 | **11,163,387 bytes** |
| APK SHA-256 | `45517d66ed2866e7678b0ad82aa69e5a4b6be134932c7d0eb59b62c89a89752b` |
| 官方 `update.json` 中的 sha256 是否等于下载 APK | ✅ 相等 |
| 官方 `update.json` 中的 sizeBytes 是否等于下载 APK | ✅ 相等（11,163,387） |
| `update.json` 大小 | 1,181 bytes |
| Actions 运行 | [50236205125](https://github.com/ctomall/chatdesk/actions/runs/50236205125) ✅ success（3m33s） |
| 签名方案 | APK Signature Scheme v2 ✅ / v3 ✅ |
| 签名证书 SHA-256 | `3244bed00f94b2a772e79e12c6d7042bb33bffb3b80c96fbce9bd053a9ace34e`（正式版独立证书，自 v2.0.0 起沿用） |
| 签名证书有效期 | 2026-12-18 至 2054-05-05 |

历史版本：

- `v2.0.1`（versionCode `2000001`，11,163,387 bytes，SHA-256 `5b712b0b26103fb1a358c5d3aa66af107f3e4f16a46baf799bf4804e4dc151ed`，Actions [50234084596](https://github.com/ctomall/chatdesk/actions/runs/50234084596)）：修复 Ghost 按钮被绘制为黑色背景的问题。
- `v2.0.0`（versionCode `2000000`，11,163,383 bytes，SHA-256 `cd0466ab88a7c20031f8bbba290d39a80bf2be4b3e9e06d02479bf543a5ccc92`，Actions [50233072822](https://github.com/ctomall/chatdesk/actions/runs/50233072822)）：首个原生化版本。
- **v2.0.2 是当前 latest**，新增组件交互动效再优化（详见 [MOTION.md](MOTION.md)）：统一 `DsMotion` token、按压弹簧与着色、开关滑块拉伸、搜索聚焦光晕、页面/Tab 交叉淡入、Toast 进出场。界面数据与更新校验规则未改变。

验证命令：`aapt2 dump badging`、`aapt2 dump permissions`、`apksigner verify --verbose --print-certs`、`zipalign -c 4` 均对下载的官方 v2.0.2 APK 通过。

- 应用的用户可见权限只有 `INTERNET`、`ACCESS_NETWORK_STATE`、`REQUEST_INSTALL_PACKAGES`；没有存储、相机、通讯录、电话或通知运行时权限。
- `aapt2 dump xmltree` 确认 `FileProvider` authority 为 `com.ctomall.chatdesk.fileprovider`，与更新器代码一致。
- 官方 `update.json` 包含 `apkAsset=chatdesk-v2.0.2.apk`、`versionName=2.0.2`、`versionCode=2000002`、`packageName=com.ctomall.chatdesk`、`sizeBytes=11163387`。
- GitHub `releases/latest` API 返回 `tag_name=v2.0.2`，资产为 `chatdesk-v2.0.2.apk` 与 `update.json`；最新下载 URL 返回 HTTP 200、11,163,387 bytes。
- 本地 `assembleRelease` 也能生成同包名同证书的签名 APK；官方资产由 CI 重新构建，因构建元数据差异哈希与本地构建不同属正常现象，以官方 `update.json` 和本表为准。

> 签名说明：正式版使用新的独立签名密钥（`signing/release.p12`，只保存在本机；CI 通过 Secrets 解码使用）。证书 SHA-256 见上表。后续 `com.ctomall.chatdesk` 的版本必须沿用这一证书，否则 Android 安装器会拒绝覆盖安装。

## 2. 构建与测试

环境：Windows 11，JDK 17，Gradle 8.11.1，Android Gradle Plugin 8.7.3，Kotlin 2.0.21，Compose BOM 2024.12.01，Android SDK Platform 36 / Build-Tools 36.0.0，Node.js 24。

本地命令：

```text
.\gradlew.bat :app:testDebugUnitTest :app:assembleRelease
node tools/make-release.mjs
```

本地结果（v2.0.2）：

- **10 个测试，0 failures，0 errors**：
  - `CoreLogicTest`（4 个）：tag→versionCode 单调映射、示例数据完整性、AppData JSON 往返、UpdateUiState 默认版本。
  - `NativeUiSmokeTest`（6 个）：首页渲染并打开 Nora 会话；用输入框草稿发送新消息并写入状态；菜单/底部面板/风险对话框渲染；全部 12 种底部面板逐一打开；切换隐私页的“已读回执”开关并验证状态变化、向聊天搜索框输入并验证过滤；渲染并截取 10 个主要页面。
- `assembleRelease` 成功；本地产物通过 apksigner v2/v3、zipalign、aapt2。
- GitHub Actions 在 `v2.0.2` tag 的 job 中运行测试、签名构建并发布；job 成功。官方资产校验结果见第 1 节。

测试的关键验证点：

- Compose 首页标题、底部四个 Tab、未读徽标、搜索框与 8 条示例会话；
- 打开 Nora Lin → 输入并点击发送 → 新消息进入本地消息列表、草稿清空；
- 底部面板：新建会话、发起通话、添加附件、快速回复、选择照片、表情、数字键盘、安排通话、特别关注、发布近况、个人资料、二维码，共 12 种均可组合渲染且不崩溃；
- 菜单、风险说明对话框出现与关闭；聊天、通话、更新、工具、设置、主题子页、深色设置、关于等页面成功渲染；
- 开关点击后 `readReceipts` 状态由 true 变为 false，搜索输入后 `chatSearch` 为输入文本且过滤出 Nora Lin；
- 视觉截图保存于 `docs/screenshots/`（390×844 dp、xxhdpi、Robolectric Native Graphics；测试环境无系统状态栏）。

辅助视觉/行为检查：

- Robolectric 渲染图：`01-chats`、`02-chat-nora`、`03-calls`、`04-updates`、`05-tools`、`06-chat-risk`、`07-settings`、`08-settings-dark`、`09-theme-settings`、`10-about`。已目视检查列表截断、深色主题、输入栏与底部导航位置；没有横向溢出。
- 在线更新页的“当前已是最新版本”状态另用真实 GitHub latest 数据渲染并目视确认（`docs/screenshots/11-update-up-to-date.png`），版本为 2.0.2。
- 界面使用 390dp 宽画布；窄屏未在本轮重新跑专门截图（Compose 响应式约束/可滚动区域均未硬编码到 390dp；原型的 320px 回归不可直接等同于 Compose 结果，需真机或后续补充窄屏渲染测试）。
- 滚动列表、底部导航、安全区与键盘调整仍建议在真机上走一遍。
- 动效改动由 Robolectric 组合测试确认无崩溃、交互语义保持；重建动画仅通过静态/代码审查与截帧前状态验证，**未录制真机视频验证 60fps 或逐帧观感**。

## 3. 在线更新探测

v2.0.2 发布后使用 Robolectric（SDK 34）实例化真实 `UpdateController`，调用 `check(true)` 访问 GitHub API 并读取 `update.json`：

```text
UPDATE_SCREEN_PROBE state=up_to_date version=2.0.2 code=2000002
```

- 解析了真实 Release 的 `update.json`、版本名/版本号、文件名与大小，并判定当前同版本为 `up_to_date`；“当前已是最新版本”页面正常渲染。
- 这是一次性本地探测，没有加入 CI（避免网络/API 限流让发布流程不稳定）。
- 本机 Windows 环境的 Java 直连 GitHub release-assets CDN 会连接超时；上述成功探测通过本机 HTTP 代理（`127.0.0.1:7897`，仅测试 JVM 设置）完成。Android 端使用设备自身的网络/系统代理。直连失败时界面会显示“网络超时，请稍后重试”。
- 由于当前最新就是已安装的 v2.0.2，且本环境没有真机/模拟器，**尚未在本环境实际点击完成**下载进度、校验阶段、安装未知应用设置页与系统安装器确认覆盖安装。下载与验证代码沿用 v1.0.2 的校验规则；官方 APK 已独立通过 SHA-256、包名、versionCode、v2/v3 签名和 zipalign 检查。

## 4. 未完成的真机验证

本机无 Android 模拟器（SDK 无 emulator/system image、无 AVD）或已连接 Android 设备。因此以下路径未执行：

- 在 Android 设备上打开原生 Compose 界面并验证实际帧率、键盘遮挡、系统返回手势、深浅色状态栏对比；
- 按压弹簧、开关拉伸、搜索聚焦光晕、页面交叉淡入和 Toast 进出场的逐帧观感；
- “安装未知应用”权限往返和 Android 系统 Package Installer 的真实确认；
- 从 v2.0.2 在应用内一键升级到后续版本（例如 v2.0.3）并重启确认；
- 通话接通计时、近况自动播放、主题光波等时序在真机上的观感。

建议真机验收：

1. 安装官方 `chatdesk-v2.0.2.apk`（不要尝试从 v1.0.2 原型直接覆盖，它使用不同包名），确认应用名为 ChatDesk。
2. 进入 **工具 → 在线更新**，应显示“当前已是最新版本”，页面中能看到 2.0.2 和状态步骤。
3. 逐一打开聊天/通话/更新/工具/设置，切换浅色/深色/跟随系统；发送一条消息；进入风险会话点“开始验证”确认只弹风险说明。
4. 体验本轮动效：点击按钮/底栏/列表行看按压着色与回弹；切换“已读回执”开关看滑块拉伸；聚焦搜索框看描边光晕；切换 Tab 看交叉淡入；触发 Toast 看滑入与退出。
5. 未来发布 v2.0.3 后，再走一键升级 → 允许安装未知应用 → 系统安装器确认 → 重开应用看新版本。

## 5. 边界声明

- 所有联系人、消息、电话号码、通话与近况均为虚构本地示例；没有真实 WhatsApp 账号、Cloud API、AI 模型、消息推送或云同步接入。
- 这是按 v1.0.2 视觉/交互还原的原生**本地演示版**，不是可直接投入生产的完整客服系统；正式接入官方 Cloud API 后必须重新做合规、数据保护与后端安全评审。
- App 与 WhatsApp 无隶属或背书关系。

