package com.ctomall.chatdesk

import android.content.Context
import org.json.JSONArray

/** Local-only composer aids for real Wupp chats: persistent drafts, quick replies, message search. */
object WuppLocalTools {
    private val defaults = listOf(
        "好的，稍后回复你。",
        "收到，谢谢！",
        "我现在不方便，晚点联系你。",
        "位置发我一下，我过去找你。"
    )

    private fun draftPrefs(context: Context) = context.getSharedPreferences("wupp_drafts", Context.MODE_PRIVATE)
    private fun quickPrefs(context: Context) = context.getSharedPreferences("wupp_quick_replies", Context.MODE_PRIVATE)

    fun getDraft(context: Context, chatJid: String): String = draftPrefs(context).getString("draft:$chatJid", "").orEmpty()

    fun setDraft(context: Context, chatJid: String, text: String) {
        val editor = draftPrefs(context).edit()
        if (text.isEmpty()) editor.remove("draft:$chatJid") else editor.putString("draft:$chatJid", text)
        editor.apply()
    }

    fun getQuickReplies(context: Context): List<String> {
        val raw = quickPrefs(context).getString("items", null) ?: return defaults
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }
        }.getOrNull() ?: defaults
    }

    fun saveQuickReplies(context: Context, replies: List<String>) {
        val arr = JSONArray()
        replies.map { it.trim() }.filter { it.isNotEmpty() }.distinct().forEach { arr.put(it) }
        quickPrefs(context).edit().putString("items", arr.toString()).apply()
    }

    fun resetQuickReplies(context: Context) {
        quickPrefs(context).edit().remove("items").apply()
    }

    fun searchMessages(messages: List<WuppMessage>, data: WuppData, query: String): List<WuppMessage> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return messages
        return messages.filter { m ->
            val sender = when {
                m.fromMe -> data.ownProfile.pushName.ifBlank { "我" }
                else -> m.senderName.ifBlank { data.names[m.senderJid].orEmpty() }.ifBlank { data.contacts[m.senderJid]?.name.orEmpty() }
                    .ifBlank { wuppShortJid(m.senderJid) }
            }
            listOf(m.text, m.caption, m.fileName, sender, m.mimeType, m.msgType).any { it.lowercase().contains(q) }
        }
    }
}
