package com.ctomall.chatdesk

import kotlinx.serialization.Serializable

@Serializable
data class Chat(
    val id: String,
    val kind: String,
    val name: String,
    val avatar: String = "sage",
    val initials: String? = null,
    val icon: String? = null,
    val phone: String? = null,
    val subtitle: String? = null,
    val preview: String = "",
    val time: String = "",
    val unread: Int = 0,
    val risk: Boolean = false,
    val inContacts: Boolean = false,
    val muted: Boolean = false,
    val blocked: Boolean = false,
    val locked: Boolean = false,
    val reported: Boolean = false,
    val online: Boolean = false
)

@Serializable
data class Message(
    val id: String,
    val from: String,
    val text: String = "",
    val type: String = "text",
    val time: String = "",
    val status: String? = null,
    val sender: String? = null,
    val riskAction: String? = null,
    val variant: String? = null,
    val title: String? = null,
    val subtitle: String? = null
)

@Serializable
data class CallLog(
    val id: String,
    val chatId: String = "",
    val title: String = "",
    val phone: String = "",
    val dir: String,
    val time: String
)

@Serializable
data class StatusItem(
    val id: String,
    val name: String,
    val avatar: String = "sage",
    val initials: String = "",
    val icon: String? = null,
    val time: String = "",
    val bg: String = "mint",
    val glyph: String = "✦",
    val caption: String = "",
    val seen: Boolean = false
)

@Serializable
data class SettingsData(
    val theme: String = "light",
    val readReceipts: Boolean = true,
    val onlinePresence: Boolean = true,
    val notificationsMessages: Boolean = true,
    val notificationsPreviews: Boolean = true,
    val notificationsGroups: Boolean = true,
    val autoDownload: Boolean = true,
    val greetingEnabled: Boolean = true,
    val greetingText: String = "您好！感谢联系 Ctomall，请问有什么可以帮您？",
    val awayEnabled: Boolean = false,
    val awayText: String = "我们现在不在线，会在下一个工作日尽快回复您。",
    val quickReplies: List<String> = listOf(
        "好的，收到！",
        "感谢您的咨询，我们马上为您处理。",
        "方便留下您的订单号吗？",
        "您的订单已发出，请留意物流信息。"
    ),
    val favorites: List<String> = listOf("nora")
)

@Serializable
data class AppData(
    val schemaVersion: Int = 1,
    val chats: List<Chat>,
    val messages: Map<String, List<Message>>,
    val calls: List<CallLog>,
    val statuses: List<StatusItem>,
    val settings: SettingsData = SettingsData()
)

fun seedData(): AppData {
    val riskText = """
        尊敬的用户 8613800008882 您好
        系统检测到您的账号近期存在异常行为（多地区 IP 频率切换登录），并涉及泄露隐私数据，目前已被标记为【高风险账号】。

        为保障您的账号安全，请务必在【24 小时内】完成身份验证，否则系统将：
        • 限制消息发送与接收
        • 禁止加入及邀请群组
        • 暂停语音及通话功能
        • 严重情况将封锁账号

        请按下方【开始验证】进行验证，以恢复账号正常使用。
    """.trimIndent()

    val chats = listOf(
        Chat(
            id = "community-general", kind = "community", name = "Ctomall", subtitle = "General",
            avatar = "pink", icon = "users", preview = "广告已经重新投放。", inContacts = true
        ),
        Chat(
            id = "kitchen", kind = "business", name = "Spice Lane Kitchen", avatar = "biz",
            phone = "+1 (555) 010-0300", preview = "疑似冒充官方的账号验证消息", time = "09:06",
            unread = 1, risk = true
        ),
        Chat(
            id = "nora", kind = "contact", name = "Nora Lin", avatar = "coral", initials = "NL",
            phone = "+86 138 0000 4821", preview = "好，到时见。", time = "昨天", inContacts = true, online = true
        ),
        Chat(
            id = "luma", kind = "business", name = "Luma 客服中心", avatar = "biz",
            phone = "+1 (555) 010-0201", preview = "您的订单 #CD-2048 已发货。", time = "12/16"
        ),
        Chat(
            id = "ctomall-team", kind = "group", name = "Ctomall 团队", avatar = "pink", icon = "users",
            preview = "Mia：新版素材已经上传到目录。", time = "12/16", unread = 3, inContacts = true
        ),
        Chat(
            id = "self", kind = "self", name = "+86 138 0000 8882（你）", avatar = "ink", initials = "C",
            phone = "+86 138 0000 8882", preview = "好的，感谢支持！", time = "12/15", inContacts = true
        ),
        Chat(
            id = "palmgrove", kind = "business", name = "Palm Grove 度假酒店", avatar = "biz",
            phone = "+1 (555) 010-0202", preview = "您预订的园景房已确认。", time = "12/15"
        ),
        Chat(
            id = "bloom", kind = "business", name = "Bloom 家居", avatar = "biz",
            phone = "+1 (555) 010-0203", preview = "感谢咨询，最新目录已更新。", time = "12/14"
        )
    )

    val messages = mapOf(
        "community-general" to listOf(
            Message(id = "m-cg-1", from = "them", sender = "Admin", time = "23:36",
                text = "[公告] 欢迎来到 Ctomall 社群 · General。这里会同步本周活动与运营提醒。"),
            Message(id = "m-cg-2", from = "them", sender = "Admin", time = "23:38",
                text = "广告已经重新投放，本周素材已更新。")
        ),
        "kitchen" to listOf(
            Message(id = "m-kitchen-1", from = "them", time = "09:06", text = riskText, riskAction = "开始验证")
        ),
        "nora" to listOf(
            Message(id = "m-nora-1", from = "them", time = "昨天 18:42", text = "周末的行程定了吗？"),
            Message(id = "m-nora-2", from = "me", time = "昨天 18:44", text = "定了，周六下午两点见 😊", status = "read"),
            Message(id = "m-nora-3", from = "them", time = "昨天 18:45", text = "好，到时见。")
        ),
        "luma" to listOf(
            Message(id = "m-luma-1", from = "them", time = "12/16 10:08", text = "您好！您的订单 #CD-2048 已发货。"),
            Message(id = "m-luma-2", from = "me", time = "12/16 10:12", text = "谢谢，物流单号可以发我一下吗？", status = "read"),
            Message(id = "m-luma-3", from = "them", time = "12/16 10:13", text = "已通过目录卡片发送，请查收。")
        ),
        "ctomall-team" to listOf(
            Message(id = "m-team-1", from = "them", sender = "Mia", time = "12/16 09:40", text = "新版素材已经上传到目录。"),
            Message(id = "m-team-2", from = "them", sender = "Leo", time = "12/16 09:43", text = "下午三点前确认一下预览链接。"),
            Message(id = "m-team-3", from = "them", sender = "Mia", time = "12/16 09:45", text = "收到请回复 👀")
        ),
        "self" to listOf(
            Message(id = "m-self-1", from = "me", time = "12/15 17:20", text = "好的，感谢支持！", status = "read")
        ),
        "palmgrove" to listOf(
            Message(id = "m-pg-1", from = "them", time = "12/15 11:26", text = "您好，您预订的园景房已确认。"),
            Message(id = "m-pg-2", from = "them", time = "12/15 11:27", text = "入住当天请向前台出示此确认消息。")
        ),
        "bloom" to listOf(
            Message(id = "m-bloom-1", from = "them", time = "12/14 15:10", text = "感谢咨询，最新目录已更新。")
        )
    )

    val calls = listOf(
        CallLog(id = "c1", chatId = "nora", dir = "missed", time = "今天 09:42"),
        CallLog(id = "c2", chatId = "kitchen", dir = "incoming", time = "昨天 14:17"),
        CallLog(id = "c3", chatId = "luma", dir = "incoming", time = "12月16日 10:05"),
        CallLog(id = "c4", chatId = "palmgrove", dir = "missed", time = "12月15日 18:33"),
        CallLog(id = "c5", chatId = "bloom", dir = "outgoing", time = "12月15日 10:09")
    )

    val statuses = listOf(
        StatusItem(id = "s-nora", name = "Nora Lin", avatar = "coral", initials = "NL", time = "2 分钟前",
            bg = "sunset", glyph = "NL", caption = "周末的灵感板已更新"),
        StatusItem(id = "s-team", name = "Ctomall 团队", avatar = "pink", icon = "users", time = "今天 09:12",
            bg = "forest", glyph = "NEW", caption = "冬日香氛系列上新"),
        StatusItem(id = "s-luma", name = "Luma", avatar = "gold", initials = "L", time = "昨天",
            bg = "ocean", glyph = "03", caption = "订单打包中，今天发出", seen = true),
        StatusItem(id = "s-bloom", name = "Bloom 家居", avatar = "violet", initials = "B", time = "昨天",
            bg = "lilac", glyph = "✦", caption = "空间布置的三个小灵感", seen = true)
    )

    return AppData(chats = chats, messages = messages, calls = calls, statuses = statuses)
}

