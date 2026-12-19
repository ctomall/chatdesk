# v1.0.2 发布基准核验

- 原包：chatdesk-prototype/deliverables/v1.0.2/chatdesk-prototype-v1.0.2.apk
- 包名 com.ctomall.chatdesk.prototype；版本1.0.2；code1000002。
- APK SHA256 84f5ee5963b1d29d6624cef98afb19265dc023807777c5a5bbf36723fad0933c，与发布清单一致。
- 以下APK资源与现存原型源码的SHA256逐项一致：
  - assets/www/app.js：8e3103500394b9557c1eaa6a13126fb9f6fee12d3af2e127ebaef22cf9d3147d
  - assets/www/styles.css：b4a1fbc009a8a278ba395d4cebacc7c4a0b48441d004ff1108757ad19cbc647e
  - assets/www/index.html：e1478ae7626bbb99aeef60bcc68aaab3ec89077230ddf339e5d476e3f247ed4d
- 模拟器emulator-5554与正式包并存安装；已获取原型首页home.png。初次启动UIAutomator短暂无法取得root，加载后重新读取成功；WebView树较浅，未把树读不到认作页面无控件。
- 其它原版页面截图/逐页对照尚未完成，本文件不代表全量视觉验收。

# 当前改动验证

原八项附件面板已还原布局与颜色，组件测试断言八标签、4×2几何顺序、八个动作回调和取消确认；现有整体76项测试通过（build/v102-attachments-test.log）。系统相机与相册已接发送前待确认路径，但尚未做设备拍照/权限/账号切换全链路验收；暂未发布任何新版APK。
