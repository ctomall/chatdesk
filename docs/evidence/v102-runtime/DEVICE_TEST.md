# Android 运行时验证（非真实 WhatsApp 网络）

测试代码：
- `app/src/androidTest/java/com/ctomall/chatdesk/OriginalConversationDeviceTest.kt`
- `app/src/androidTest/java/com/ctomall/chatdesk/PeerDetailsDeviceTest.kt`

运行于 emulator-5554（pocket2(AVD) - 16，Android 16，1170×2532），安装独立 `com.ctomall.chatdesk.debug` 及其测试包；正式 `com.ctomall.chatdesk` 的数据未被测试覆盖。测试用注入的 `ChatBridgePort` 可控回放，不登录 WhatsApp，不把测试入口带进生产包。

## 最新运行（2026-12-19 17:15–17:16 本机时区）

命令（安装 debug + androidTest APK 后）：

```
adb -s emulator-5554 shell pm clear com.ctomall.chatdesk.debug
adb -s emulator-5554 shell am instrument -w \
  -e class com.ctomall.chatdesk.OriginalConversationDeviceTest,com.ctomall.chatdesk.PeerDetailsDeviceTest \
  com.ctomall.chatdesk.debug.test/androidx.test.runner.AndroidJUnitRunner
```

结果：**OK (2 tests)，Time: 42.782 秒**。

### 1. OriginalConversationDeviceTest

使用当前这一版 `ChatDeskBridgeStyledChatDetailScreen`（真实页面组件）＋可控桥，实际点击链：

1. 聊天页输入栏已绘制（「WhatsApp 消息输入框」）。
2. 点右上原菜单（会话选项）→ 出现「添加到联系人」等原菜单项 → 点「搜索」→ 「搜索聊天内容」存在 → 截图 → 「关闭」。
3. 点输入栏附件 → 八项原布局标签全部存在（文档、相机、相册、目录、快速回复、位置、联系人、投票）→ 点「快速回复」→ 出现原底部面板说明 → 返回。
4. 点输入栏相机 → UIAutomator 断言系统 `com.android.camera2` 包实际出现 → 取消返回 → 输入框仍在，外发数 0。
5. 再次相机 → 实际点击系统 `shutter_button` → `done_button` → 回聊天出现「确认发送」对话框、图片预览 → 外发数仍为 0。
6. 点「发送」→ 测试桥端口恰好记录 1 次 `Image(...)` 发送 → 等待「确认发送」对话框消失 → 同一气泡显示「已发送」。
7. 以上每一步都截图；相机/系统确认界面也截图（`system-camera.png`、`camera-controls.xml`）。

### 2. PeerDetailsDeviceTest

`WhatsAppPeerScreen` 使用真实组件渲染目标会话：

- 「分享」「搜索」两个圆按钮与文字都在；
- 点击「搜索」文字（整块 `PressClickable`，而非只有圆）能打开「搜索此聊天」对话框；
- 关闭对话框返回；截图 `peer-details.png`、层级 `peer-details.xml`。

## 证据文件（`v102-evidence/`）

- `chat.png`：聊天页首屏（清空调试数据后的真实空态；标题/头像/呼叫/更多/点阵/原输入栏）
- `original-menu.png`：原版更多菜单锚定在右上按钮
- `chat-search.png`：当前会话缓存的搜索对话框
- `attachments.png`：4×2 八项附件面板（紧凑标题「发送」）
- `quick-replies.png`：快速回复底部面板
- `system-camera.png` / `camera-controls.xml`：系统 camera2 实际打开
- `camera-cancel.png`：取消相机后回到聊天，零外发
- `camera-preview.png`：拍照回来后的「确认发送」预览（尚未外发）
- `camera-sent-test-port.png`：点发送后同一聊天页的「已发送」气泡（端口 1 次）
- `peer-details.png` / `peer-details.xml`：资料页与层级

## 截图与测试稳定性备注

- Compose 语义树就绪可能早于窗口首帧真正绘制；`UiDevice.takeScreenshot` 若立刻调用会拿到空白/上一动画帧。测试已加稳定帧等待（`waitForIdle` → 约 900ms → `waitForIdle` → 截图），并在发送后额外等待「确认发送」对话框从语义树消失后再截 `camera-sent-test-port.png`。全部截图已人工核对非空白、内容与测试步骤一致。
- 设备测试桥的 server 消息 ID 改为递增（`device-test-media-<n>` / `device-test-server-<n>`），避免多次运行复用旧缓存时同一 LazyColumn key 重复。清空调试数据不影响用户正式版数据。
- 模拟器上的 `UiDevice.takeScreenshot` 反映物理显示；同一台模拟器被其他会话占用时可能截到别的 App。最终这一组截图在无占用时重取并核对。

## 边界（不能当作真实网络验收）

上面的断言来自可控桥回放与模拟器虚拟相机；不证明 WhatsApp 服务器真的接收/送达/已读，也不证明真机相册、联系人、定位、弱网和长时后台行为。真实账号网络收发仍需用户本人在手机上确认。
