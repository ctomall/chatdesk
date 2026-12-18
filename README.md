# ChatDesk 2.2.0 · Android 本机工作台

[GitHub Releases](https://github.com/ctomall/chatdesk/releases/latest) · [v2.2.0 更新说明](release-notes/v2.2.0.md)

Android 8.0 及以上，包名 `com.ctomall.chatdesk`，versionCode `2002000`。原生 2.0.2 / 2.0.3 / 2.1.0 可在 **工具 → 在线更新** 检查升级，或直接覆盖安装，不要卸载。旧的独立 Bridge 和 WebView 原型是不同应用。

## 功能

- **聊天**：本机联系人、会话记录、搜索、快捷回复插入、文字/图片/文件分享。记录仅存本机，分享需在目标应用确认。
- **通话**：数字键盘、特别关注、联系人拨号、系统拨号器入口、回电日程。只打开系统应用，不模拟通话或接通状态。
- **更新**：文字近况、背景选择、全屏查看、编辑、删除和系统分享。
- **工具**：草稿、常用语、目录/推广/问候/离开素材、主题、在线升级和原生桥离线诊断。
- 原版交互动效、本地数据格式和签名继续保留。无预置联系人、无假回执、无假登录；尚未接入真实 WhatsApp、AI 或云同步。

## 构建与发布

JDK 17、Android SDK 36、Node.js 22。`./gradlew :app:testDebugUnitTest :app:assembleRelease`，配置签名后运行 `node tools/make-release.mjs`。更新 [version.properties](version.properties) 与 `release-notes/v<版本>.md`，推送同版本 tag，[发布任务](.github/workflows/release.yml) 会测试、签名并生成 GitHub Release 与 `update.json`。应用核对清单、摘要、包名、版本与签名后交给 Android 系统安装器。

签名与密钥仅保存在本机 `signing/` 或 CI Secrets，见[签名说明](signing/README.md)。[旧版验证记录](docs/QA.md) 仅对应 2.0.x。

Wupp v1.1.2 的 Rust 原生库按需加载，仅查询离线状态，不初始化账号；许可见 [Wupp MIT](app/src/bridge/assets/Wupp-MIT.txt)。
