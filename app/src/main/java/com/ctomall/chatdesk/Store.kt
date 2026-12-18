package com.ctomall.chatdesk

import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.*
import org.json.*
import java.util.UUID

// Fingerprints of the six stock replies in state_v1, not user records.
private val legacyDefaults=setOf(
    "48a1e4d0326f8d48f099d46d6bfd428d0f45db925d16e926d9b2cde6fb0acaa8",
    "0261d28115e5a3fb1fe20e4ec885e757956b219a898cc18df923fdda5adf988a",
    "95d372dad1a9e678ee9c9c9feb70562f3f98dc1655cb7c13f155f0b4d147483d",
    "487bc11b997b217570fbff81ac549211526b6f7ec41f8181a8442d11f5622c55",
    "fa37dda53878f21198d94ae8460af4a3da8a6bd70f988db90f98a21b41d62f59",
    "2fc50a274d8027364786af766d8502951e6ed06fef3ebc440c9bdc7b9c24b586"
)

data class Entry(val id:String, val kind:String, val body:String, val time:Long)
data class Person(val id:String, val name:String, val phone:String, val favorite:Boolean=false)

class ChatDeskStore(private val context:Context) {
    private val prefs = context.getSharedPreferences("workspace_v2",0)
    private val legacy = context.getSharedPreferences("chatdesk_state",0)
    var page by mutableStateOf("聊天")
    var threadId by mutableStateOf<String?>(null)
    var people by mutableStateOf(prefs.all.mapNotNull { (key, value) ->
        if (!key.startsWith("person:")) null else runCatching {
            val data = JSONObject(value as String)
            Person(key, data.getString("name"), data.optString("phone"), data.optBoolean("favorite"))
        }.getOrNull()
    }.sortedBy { it.name })
        private set

    private fun put(person:Person) {
        val json = JSONObject().put("name",person.name).put("phone",person.phone).put("favorite",person.favorite)
        prefs.edit().putString(person.id,json.toString()).apply()
        people = (people.filterNot { it.id == person.id } + person).sortedBy { it.name }
    }

    fun savePerson(name:String,phone:String,id:String?=null):String {
        val existing = people.firstOrNull { it.id == id }
        val key = existing?.id ?: "person:${UUID.randomUUID()}"
        put(Person(key,name.trim().ifBlank { phone.trim() },phone.trim(),existing?.favorite ?: false))
        return key
    }

    fun toggleFavorite(id:String) {
        people.firstOrNull { it.id==id }?.let { put(it.copy(favorite=!it.favorite)) }
    }

    fun deletePerson(id:String) {
        if(people.none { it.id==id }) return
        val edit=prefs.edit().remove(id)
        entries.filter { it.kind=="thread:$id" }.forEach { edit.remove(it.id) }
        edit.apply()
        entries=entries.filterNot { it.kind=="thread:$id" }
        people=people.filterNot { it.id==id }
        if(threadId==id) threadId=null
    }
    var theme by mutableStateOf(prefs.getString("theme",null) ?: old()?.optJSONObject("settings")?.optString("theme") ?: "system")
        private set
    private fun old() = runCatching { legacy.getString("state_v1",null)?.let { JSONObject(it) } }.getOrNull()
    val archive by lazy {
        val root = old()
        buildList<String> {
            fun extract(rows:JSONArray?, prefix:String, field:String) {
                if(rows==null) return
                for(i in 0 until rows.length()) {
                    val item=rows.optJSONObject(i) ?: continue
                    if(!item.optString("id").matches(Regex("$prefix-[a-f0-9]{8}-[a-f0-9]"))) continue
                    if(prefix=="m" && (item.optString("from")!="me" || item.optString("type","text")!="text")) continue
                    item.optString(field).takeIf { it.isNotBlank() }?.let { add(it) }
                }
            }
            root?.optJSONObject("messages")?.let { map -> map.keys().forEach { extract(map.optJSONArray(it),"m","text") } }
            extract(root?.optJSONArray("statuses"),"status","caption")
            val s=root?.optJSONObject("settings")
            val replies=s?.optJSONArray("quickReplies")
            for(i in 0 until (replies?.length() ?: 0)) {
                val t=replies!!.optString(i)
                if(t.isNotBlank() && !isLegacyDefault(t)) add(t)
            }
            for(k in listOf("greetingText","awayText")) s?.optString(k)?.takeIf { it.isNotBlank() && !isLegacyDefault(it) }?.let { add(it) }
        }
    }
    private fun isLegacyDefault(text:String):Boolean {
        val hash=java.security.MessageDigest.getInstance("SHA-256").digest(text.toByteArray())
        return UpdateController.hex(hash) in legacyDefaults
    }
    var entries by mutableStateOf(prefs.all.mapNotNull { (id,value) ->
        if(!id.startsWith("entry:")) null else runCatching {
            val obj=JSONObject(value as String)
            Entry(id,obj.getString("kind"),obj.getString("body"),obj.getLong("time"))
        }.getOrNull()
    }.sortedByDescending { it.time })
        private set
    fun save(kind:String,text:String,id:String?=null) {
        if(text.isBlank()) return
        val e=Entry(id ?: "entry:${UUID.randomUUID()}",kind,text.trim(),System.currentTimeMillis())
        prefs.edit().putString(e.id,JSONObject().put("kind",kind).put("body",e.body).put("time",e.time).toString()).apply()
        entries=listOf(e)+entries.filterNot { it.id==e.id }
    }
    fun remove(id:String){ prefs.edit().remove(id).apply(); entries=entries.filterNot{it.id==id} }
    fun appearance(value:String){ theme=value; prefs.edit().putString("theme",value).apply() }
    fun goBack(){
        if(threadId!=null) threadId=null
        else page=if(page in listOf("工具","通话","更新")) "聊天" else "工具"
    }
    fun showToast(text:String){ Toast.makeText(context,text,Toast.LENGTH_SHORT).show() }
}
