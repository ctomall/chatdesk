package com.ctomall.chatdesk

data class SettingsItemSpec(
    val key: String,
    val icon: String,
    val title: String,
    val subtitle: String
)

val SETTINGS_ITEMS = listOf(
    SettingsItemSpec("devices", "device", "已关联的设备", "在其他设备使用 ChatDesk"),
    SettingsItemSpec("account", "key", "账户", "安全通知、更改号码"),
    SettingsItemSpec("privacy", "lock", "隐私", "拉黑的账户、限时消息"),
    SettingsItemSpec("lists", "list", "列表", "管理用户和群组"),
    SettingsItemSpec("chats", "chat", "聊天", "主题、壁纸、聊天记录"),
    SettingsItemSpec("activity", "calendar", "活动", "查看和管理活动"),
    SettingsItemSpec("notifications", "bell", "通知", "消息、群组和铃声"),
    SettingsItemSpec("storage", "storage", "存储空间和数据", "网络使用情况、自动下载"),
    SettingsItemSpec("social", "link", "社交关联", "将内容关联到更多顾客渠道"),
    SettingsItemSpec("update", "refresh", "在线更新", "从 GitHub Releases 检查升级"),
    SettingsItemSpec("about", "info", "关于 ChatDesk", "版本、开源仓库与说明")
)

fun settingsTitle(key: String): String = SETTINGS_ITEMS.firstOrNull { it.key == key }?.title ?: "设置"

data class FeatureMeta(val title: String, val icon: String)

val FEATURE_META = mapOf(
    "catalog" to FeatureMeta("目录", "catalog"),
    "promo" to FeatureMeta("推广", "megaphone"),
    "quickReplies" to FeatureMeta("快速回复", "bolt"),
    "greeting" to FeatureMeta("问候消息", "chat"),
  "away" to FeatureMeta("离开消息", "clock"),
  "bridgeGuide" to FeatureMeta("功能与用法", "info"),
  "activity" to FeatureMeta("活动", "calendar")
)
