# ChatDesk 2.1.0 · Android 本机工作台

[下载签名 APK](https://github.com/ctomall/chatdesk/releases/download/v2.1.0/chatdesk-v2.1.0.apk) · [更新说明](release-notes/v2.1.0.md)

Android 8.0 及以上，包名 `com.ctomall.chatdesk`，versionCode `2001000`。原生 2.0.2 / 2.0.3 在 **工具 → 在线更新** 检查升级，或直接覆盖安装，不要卸载。独立 Bridge 和旧 WebView 原型不共用应用数据。

- 草稿和常用语：本机保存、编辑、搜索、删除、复制和系统分享。发送需在目标应用确认。本版不提供即时通信、账号登录或通话。
- 工具：主题、在线更新和设备诊断。移除了虚构会话、自动回执、占位二维码及虚构业务数据。保留旧存储；能识别的旧版自写文字在「旧版归档」按需另存，不自动导入。卸载或清除数据会删除本机内容。
- 原生桥只按需查询两个离线状态，不初始化客户端。使用 [Wupp v1.1.2](https://github.com/hanzalaramz/Wupp/releases/tag/v1.1.2) 的三种 ABI 原生库，见 [MIT 许可](app/src/bridge/assets/Wupp-MIT.txt)。原始 universal APK SHA-256：`72963c72385824b7bd9f303cd5cb682ad2eee7247cb4226681e3faedd3f5cfa0`。

## 构建和升级

JDK 17、Android SDK 36、Node.js 22。运行 `./gradlew :app:testDebugUnitTest :app:assembleRelease`，配置原签名后运行 `node tools/make-release.mjs`。详见[签名说明](signing/README.md)。不要提交密钥和密码。

发布时更新 [version.properties](version.properties) 和对应更新说明，再推送同版本的 `v` 标签。[发布任务](.github/workflows/release.yml) 执行测试、签名并生成更新清单。应用核对清单、安装包摘要、版本、包名及签名，再交由系统确认安装。

[旧版验证记录](docs/QA.md) 和旧截图仅对应 2.0.x，不代表本版功能。
