# v1.0.2 原版与新版本同尺寸对照

截图：1170×2532（pocket2(AVD) - 16，Android 16，浅色主题，默认字号）。左为 `chatdesk-prototype` v1.0.2 的已发布 APK 实物（`v102-baseline-pages/`），右为新版 4.42.0 验看版的真实运行（`new/`、`v102-runtime/v102-evidence/`）。

| 并排图 | 页面 | 新版来源 |
|---|---|---|
| `side-by-side/01-home-compare.png` | 首页空态 / 列表 | `new/01-home.png`（新装 debug 应用实际启动） |
| `side-by-side/02-chat-compare.png` | 聊天详情 | `new/03-chat.png`（`OriginalConversationDeviceTest`，可控桥、清空缓存后的真实空态） |
| `side-by-side/03-attachments-compare.png` | 发送附件面板 | `new/04-attachments.png`（同上，原输入栏打开） |
| `side-by-side/04-peer-compare.png` | 联系人资料 | `new/05-peer.png`（`PeerDetailsDeviceTest`） |
| `side-by-side/05-tools-compare.png` | 工具页 | `new/02-tools.png`（新装 debug 应用切到工具 Tab） |

对照结论（人工查看图后）：

- **相同的骨架**：四栏底部导航的位置、图标槽、选中胶囊；聊天页顶部返回/头像/名称/呼叫/更多、日期标签、点阵底、输入栏的「表情—消息—附件—相机 + 外侧麦克风/发送」；附件的 4 列 × 2 行与八项标签、色块顺序；资料页大头像、分享/搜索圆按钮、分组行；工具页分组顺序。
- **有意保留的差异**：
  - 原版是演示数据（Nora、演示消息、演示指标）；新版是真实空态/真实缓存，不塞演示联系人、假数字、假在线。
  - 底部两个尚未接入 WhatsApp 的栏位写明「本机通话」「本机近况」，不冒充 WhatsApp 通话/动态。
  - 资料页未读取的头像/在线/认证/共同群组如实显示未知或未接入，不填 Nora 式假身份；资料页新增右上角原版资料选项菜单（分享名片/搜索聊天内容/拉黑/举报）。
  - 附件面板加「发送到：<目标>」与取消/不发送说明；最近项目没有真实记录时显示「暂无最近项目」，不放四张渐变假照片。原版这里有一处 WebView 动画后停在屏幕底缘之外的已知问题（`v102-baseline-pages/attachment-visibility.txt`），不能把原版那张被截断的附件的图当作完整视觉标准；以已核验一致的原版源码结构（4×2 八项）为准。
  - 输入框占位文案「输入消息…」与状态行「自有协议桥已连接」来自真实状态；原版是「消息」「在线」。
  - 工具页把原演示指标换成「本机概览」的真实本机计数；「常用语」命名沿用 4.x（原版叫「快速回复」，附件面板仍用「快速回复」）。
- 没有给原版主页补造相机按钮（v4.39 起该按钮实际发本机近况、不是 WhatsApp 动态，已明确移除）；没有为凑「更新」标签而造假动态数据。
- 范围：浅色、默认字号、单尺寸。深色、大字号、键盘弹出、横屏未逐页截图。

原版证据：`docs/evidence/v102-baseline/v102-baseline-pages/`。新版证据与测试：`docs/evidence/v102-runtime/`。
