package com.ctomall.chatdesk

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.core.view.WindowCompat
import java.text.DateFormat
import java.util.Date

fun openExternal(context:Context,url:String,store:ChatDeskStore) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url))) }
        .onFailure { store.showToast("没有可用的浏览器") }
}

@Composable
fun ChatDeskApp(store:ChatDeskStore,updateController:UpdateController,onExit:()->Unit) {
    val dark=when(store.theme){"dark"->true; "light"->false; else->isSystemInDarkTheme()}
    ChatDeskTheme(dark) {
        val c=dsColors
        val activity=LocalContext.current as? Activity
        val view=LocalView.current
        SideEffect {
            activity?.window?.let { w ->
                w.statusBarColor=c.bg.toArgb(); w.navigationBarColor=c.navBg.toArgb()
                WindowCompat.getInsetsController(w,view).apply {
                    isAppearanceLightStatusBars=!dark
                    isAppearanceLightNavigationBars=!dark
                }
            }
        }
        BackHandler { if(store.page=="草稿") onExit() else store.goBack() }
        Surface(Modifier.fillMaxSize(),color=c.bg) {
            Column {
                Crossfade(store.page,Modifier.weight(1f),animationSpec=tween(DsMotion.SCREEN_FADE_MS),label="page") { page ->
                    when(page) {
                        "在线更新" -> UpdateScreen(store,updateController)
                        "工具" -> Tools(store,updateController)
                        else -> Library(store,page)
                    }
                }
                if(store.page !in listOf("在线更新","旧版归档")) {
                    NavigationBar(containerColor=c.navBg,windowInsets=WindowInsets(0)) {
                        for((name,icon) in listOf("草稿" to "pencil","常用语" to "bolt","工具" to "tools")) {
                            NavigationBarItem(store.page==name,{store.page=name},
                                icon={AppIcon(icon)},label={Text(name)},
                                colors=NavigationBarItemDefaults.colors(indicatorColor=c.accentSoft,selectedIconColor=c.accentInk,selectedTextColor=c.accentInk,unselectedIconColor=c.text2,unselectedTextColor=c.text2))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Library(store:ChatDeskStore,kind:String) {
    val archived=kind=="旧版归档"
    var query by rememberSaveable(kind){ mutableStateOf("") }
    var editing by rememberSaveable(kind){ mutableStateOf<String?>(null) }
    var text by rememberSaveable(kind){mutableStateOf("")}
    var deleting by remember {mutableStateOf(false)}
    val all=if(archived) store.archive.mapIndexed { i,t -> Entry("old$i",kind,t,0) } else store.entries.filter { it.kind==kind }
    val shown=all.filter { it.body.contains(query.trim(),true) }
    val c=dsColors
    val clipboard=LocalClipboardManager.current
    val context=LocalContext.current
    fun edit(e:Entry?){ editing=e?.id ?: ""; text=e?.body.orEmpty() }
    Column(Modifier.fillMaxSize()) {
        DsTopBar(if(kind=="草稿") "ChatDesk" else kind,large=!archived,onBack=if(archived) ({store.goBack()}) else null) {
            if(!archived && all.isNotEmpty()) DsIconButton("plus","新建$kind",{edit(null)},background=c.accentSoft,tint=c.accentInk)
        }
        Text(if(archived) "仅显示可识别的旧版自写文字，原记录不变。" else "本机$kind  ·  ${all.size} 条",color=c.text2,fontSize=13.sp,modifier=Modifier.padding(start=20.dp,bottom=14.dp))
        if(all.isNotEmpty()) DsSearchField(query,{query=it},Modifier.padding(horizontal=16.dp),"搜索$kind")
        if(shown.isEmpty()) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top=48.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                if(all.isNotEmpty()) {
                    DsEmptyState("search","未找到匹配内容","请更换关键词或清空搜索。")
                    DsTextButton("清空搜索",{query=""})
                } else if(!archived) {
                    DsEmptyState(if(kind=="草稿") "pencil" else "bolt","还没有$kind",if(kind=="草稿") "先写下要说的话，再通过系统分享给对方。\n保存草稿不会发送消息。" else "保存经常使用的文字，随时复制或分享。")
                    DsButton("新建$kind",{edit(null)},kind=ButtonKind.Accent,icon="plus")
                }
            }
        } else LazyColumn(contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            items(shown,key={it.id}) { e ->
                DsCard(Modifier.fillMaxWidth()) {
                    Column {
                        Text(e.body,color=c.text,fontSize=16.sp,lineHeight=24.sp,maxLines=5,overflow=TextOverflow.Ellipsis)
                        if(!archived) Text(DateFormat.getDateTimeInstance(3,3).format(Date(e.time)),color=c.text2,fontSize=12.sp,modifier=Modifier.padding(top=8.dp))
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.End) {
                            DsIconButton("copy","复制",{clipboard.setText(AnnotatedString(e.body));store.showToast("已复制")})
                            DsIconButton("share","分享",{
                                val send=Intent(Intent.ACTION_SEND).apply { type="text/plain"; putExtra(Intent.EXTRA_TEXT,e.body) }
                                runCatching { context.startActivity(Intent.createChooser(send,"分享文字")) }.onFailure {store.showToast("无法打开分享面板")}
                            })
                            DsIconButton(if(archived) "doc" else "pencil",if(archived) "查看" else "编辑",{edit(e)})
                        }
                    }
                }
            }
        }
    }
    editing?.let { id ->
        if(deleting) AlertDialog(onDismissRequest={deleting=false},title={Text("删除这条$kind？")},text={Text("删除后无法恢复。")},confirmButton={TextButton({store.remove(id); deleting=false; editing=null}){Text("确认删除",color=c.danger)}},dismissButton={TextButton({deleting=false}){Text("取消")}})
        else AlertDialog(onDismissRequest={editing=null},title={Text(if(archived) kind else if(id.isEmpty()) "新建$kind" else "编辑$kind")},text={
            Column {
                OutlinedTextField(text,{if(it.length<=10000) text=it},readOnly=archived,modifier=Modifier.fillMaxWidth(),minLines=4,maxLines=9,placeholder={Text("输入文字")})
                if(id.isNotEmpty() && !archived) DsTextButton("删除",{deleting=true},color=c.danger)
            }
        },confirmButton={TextButton({store.save(if(archived) "草稿" else kind,text,id.takeIf{!archived && it.isNotEmpty()});editing=null;query="";store.showToast("已保存到本机")},enabled=text.isNotBlank()){Text(if(archived) "另存为草稿" else "保存")}},dismissButton={TextButton({editing=null}){Text("取消")}})
    }
}

@Composable
private fun Tools(store:ChatDeskStore,controller:UpdateController){
    val c=dsColors
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom=24.dp)) {
        DsTopBar("工具",large=true)
        if(BuildConfig.BUILD_TYPE!="bridge") DsSettingsRow("refresh","在线更新","ChatDesk ${BuildConfig.VERSION_NAME} · GitHub Releases",{store.page="在线更新";controller.check(true)})
        if(store.archive.isNotEmpty()) DsSettingsRow("archive","旧版归档","${store.archive.size} 条文字，按需另存为草稿",{store.page="旧版归档"})
        DsSectionHeading("外观")
        Row(Modifier.fillMaxWidth().padding(horizontal=16.dp).horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            for((k,v) in listOf("system" to "跟随系统","light" to "浅色","dark" to "深色")) DsButton(v,{store.appearance(k)},kind=if(store.theme==k) ButtonKind.Accent else ButtonKind.Soft,small=true)
        }
        if(BuildConfig.BUILD_TYPE!="debug") {
            DsSectionHeading("设备诊断")
            BridgeCardWrapper()
        }
        DsSectionHeading("关于 ChatDesk")
        Text("版本 ${BuildConfig.VERSION_NAME} · ${BuildConfig.VERSION_CODE}\n草稿和常用语仅保存在此设备。未连接即时通信服务。分享需在目标应用中确认。",color=c.text2,fontSize=14.sp,lineHeight=22.sp,modifier=Modifier.padding(horizontal=20.dp))
    }
}

@Composable private fun BridgeCardWrapper(){ Box(Modifier.padding(horizontal=16.dp)){BridgeCard()} }
