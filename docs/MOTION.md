# ChatDesk 交互动效规范（v2.0.2）

原生版把散落在各组件里的时长和弹簧收敛到 `DsMotion`（`app/src/main/java/com/ctomall/chatdesk/Motion.kt`），避免每个控件各用一套节奏。

## 1. Tokens

| Token | 值 | 用途 |
| --- | --- | --- |
| `TINT_MS` | 110ms | 按压着色淡入/淡出 |
| `FOCUS_MS` | 190ms | 搜索框背景、边框、图标着色 |
| `TOGGLE_MS` | 200ms | 开关轨道颜色 |
| `SCREEN_FADE_MS` | 180ms | 页面/底部 Tab 交叉淡入 |
| `TOAST_ENTER_MS` / `TOAST_EXIT_MS` | 180ms / 150ms | Toast 淡入淡出与缩放 |
| `THEME_SWEEP_MS` | 620ms | 主题切换径向光波 |
| `PressSpring` | stiffness 1100, dampingRatio 0.62 | 按下时快速确认 |
| `ReleaseSpring` | stiffness 480, dampingRatio 0.56 | 松手时柔和回落 |
| `ThumbSpring`（Dp） | stiffness 720, dampingRatio 0.60 | 开关滑块拉伸与归位 |
| Toast 滑入弹簧 | stiffness 560, dampingRatio 0.68 | 提示条入场 |

## 2. 组件行为

- **全局可点控件（`pressClickable`）**：按下缩小到控件自己的目标比例（按钮 0.955、图标按钮 0.88、FAB 0.90、行 0.992），松开由松手弹簧带回 1.0；同时叠加 110ms 的低透明度按压着色，再叠加系统原生 ripple。按压着色在背景之后、内容之下绘制，不遮文字；不改变测量尺寸，不造成列表回流。
- **Button / FAB**：主按钮、强调按钮、危险按钮用浅色/深色对比 tint，FAB 用背景对比色 tint，Ghost 只用淡强调色；无底色按钮保持透明，不会出现实心块。
- **Switch**：轨道颜色在 200ms 内过渡；按下滑块宽 22dp→27dp，按压锚定在轨道右侧/左侧；松手由 `ThumbSpring` 归位，不突兀跳变。
- **SearchField**：`onFocusChanged` 驱动背景 `field → surface`、边框强调色、图标着色与 1.08× 轻微放大，全部 190ms 淡入；失焦平滑还原。键盘输入与 onSearch 行为不变。
- **页面/Tab**：`Crossfade` 180ms 交叉淡入，旧页面淡出同时新页面淡入，不引入方向性硬切。
- **Toast**：入场 fade + 弹性上滑 + 轻微 scale-in；退出 fade + 下滑 + scale-out。`lastToast` 记忆让退出内容在动画期间保持，不会先变空再消失。
- **保留的旧动效**：抽屉/对话框使用 Material 默认进出场；主题切换光波保留 620ms；通话脉冲、近况进度、消息已读 tick 和徽标入场继续工作。

## 3. 无障碍与降级

- 所有动效只改变绘制层（`graphicsLayer`/颜色/绘制）或表单焦点颜色，不改变点击目标的位置，不重新布局。
- Compose 的动画会跟随 Android 系统 animator duration scale；系统设为 0 或开发者选项关闭动画时，弹簧和淡入立即完成。
- 颜色变化同时伴随边框/图标/描边或滑块位置，不仅依赖颜色传达状态；控件语义、contentDescription 与可点击区域在重构后保持可访问。
- Toast 仍显示 2.4 秒；退出动画 150ms 不阻塞下一次交互。

## 4. 性能

- `pressClickable` 只读取 `isPressed` 状态切换，动画由 `animateFloatAsState`/`animateColorAsState` 在绘制阶段插值；没有每帧修改业务状态。
- 行列和按钮不新增 `weight`、测量或布局动画，列表滚动路径保持稳定。
- 页面切换时旧内容短暂保留至淡出完成，随后按 Compose 生命周期释放。
