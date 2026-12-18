package com.ctomall.chatdesk

import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.util.Date

@Composable
fun Calls(store:ChatDeskStore) {
    val context=LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    var favorites by rememberSaveable { mutableStateOf(false) }
    var number by rememberSaveable { mutableStateOf<String?>(null) }
    val contacts=store.people.filter { (!favorites || it.favorite) && (it.name.contains(query.trim(),true) || it.phone.contains(query.trim())) }
    val history=store.entries.filter { it.kind=="dial" && it.body.contains(query.trim()) }
    fun dial(value:String) {
        val digits=value.filterNot { it.isWhitespace() || it in "()-" }
        if(!digits.matches(Regex("[+]?[0-9]{1,24}"))) {
            store.showToast("请填写有效电话号码")
            return
        }
        runCatching { context.startActivity(Intent(Intent.ACTION_DIAL,Uri.fromParts("tel",digits,null))) }
            .onSuccess { number=null; store.save("dial",digits) }
            .onFailure { store.showToast("未找到系统拨号器") }
    }
    fun schedule(person:Person?) {
        val start=System.currentTimeMillis()+3600000L
        val intent=Intent(Intent.ACTION_INSERT,CalendarContract.Events.CONTENT_URI).apply {
            putExtra(CalendarContract.Events.TITLE,person?.let { "回电：${it.name}" } ?: "安排回电")
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME,start)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME,start+900000L)
        }
        runCatching { context.startActivity(intent) }.onFailure { store.showToast("未找到可编辑日程的日历应用") }
    }
    Column(Modifier.fillMaxSize()) {
        DsTopBar("通话",large=true) { DsIconButton("calendar","安排回电",{schedule(null)}) }
        DsSearchField(query,{query=it},Modifier.padding(horizontal=16.dp),"搜索姓名或号码")
        Row(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=12.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            DsButton("数字键盘",{number=""},Modifier.weight(1f),icon="keypad",small=true)
            DsButton(if(favorites) "全部联系人" else "特别关注",{favorites=!favorites},Modifier.weight(1f),kind=if(favorites) ButtonKind.Accent else ButtonKind.Soft,icon="heart",small=true)
        }
        LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(bottom=24.dp)) {
            item { DsSectionHeading(if(favorites) "特别关注" else "联系人",top=4.dp) }
            if(contacts.isEmpty()) item { DsEmptyState("person","暂无匹配联系人","在聊天页添加联系人，或使用数字键盘打开系统拨号器。") }
            items(contacts,key={it.id}) { person ->
                Row(Modifier.fillMaxWidth().padding(horizontal=10.dp,vertical=6.dp),verticalAlignment=Alignment.CenterVertically) {
                    DsIconButton("heart",if(person.favorite) "取消关注" else "关注",{store.toggleFavorite(person.id)},tint=if(person.favorite) dsColors.danger else dsColors.text3)
                    Column(Modifier.weight(1f)) {
                        Text(person.name,color=dsColors.text)
                        Text(person.phone.ifBlank { "未填写号码" },color=dsColors.text2)
                    }
                    DsIconButton("calendar","安排向${person.name}回电",{schedule(person)})
                    if(person.phone.isNotBlank()) DsIconButton("call","拨号给${person.name}",{dial(person.phone)},tint=dsColors.accentInk)
                }
            }
            if(!favorites && history.isNotEmpty()) {
                item { DsSectionHeading("最近打开拨号器")
                    Text("只记录拨号请求，不代表已接通。",Modifier.padding(horizontal=20.dp),color=dsColors.text2) }
                items(history,key={it.id}) { e ->
                    DsSettingsRow("call-out",e.body,DateFormat.getDateTimeInstance(3,3).format(Date(e.time)),{dial(e.body)},trailing={DsIconButton("delete","删除拨号记录",{store.remove(e.id)})})
                }
            }
        }
    }
    number?.let { n ->
        AlertDialog(onDismissRequest={number=null},title={Text("数字键盘")},text={Column {
            OutlinedTextField(n,{ if(it.length<=25 && it.matches(Regex("[+]?[0-9]*"))) number=it },singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Phone),label={Text("电话号码")})
            listOf("123","456","789","+0⌫").forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { key -> TextButton({
                        if(key=='⌫') number=n.dropLast(1) else if(n.length<25 && (key!='+' || n.isEmpty())) number=n+key
                    },Modifier.weight(1f)){ Text(key.toString(),style=MaterialTheme.typography.titleLarge) } }
                }
            }
        }},confirmButton={TextButton({dial(n)},enabled=n.any{it.isDigit()}){Text("打开拨号器")}},dismissButton={TextButton({number=null}){Text("取消")}})
    }
}
