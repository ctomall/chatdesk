# 签名材料

正式版 `com.ctomall.chatdesk` 使用独立的签名证书。`release.p12` 和 `credentials.properties` 只保存在本机，并由 CI Secrets 以环境变量注入；不要提交到仓库。

同一包名的每个版本都必须使用同一证书，否则 Android 安装器会拒绝覆盖安装。

