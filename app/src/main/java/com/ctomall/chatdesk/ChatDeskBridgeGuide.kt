package com.ctomall.chatdesk

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * In-app functional guide added by v4.34. Lists only real entry points and separates unsupported features clearly.
 * Buttons lead to actual screens (chat list / connection); no dead placeholder buttons are rendered here.
 */
@Composable
fun BridgeGuideFeature(store: ChatDeskStore) {
    GuideBlock(
        "发消息",
        "首页右下角“＋”或空会话的“新建会话”→ 发 WhatsApp 消息：可搜索已有会话或已同步联系人，也可以输入带国家码的手机号，核验后点“开始聊天”（点发送才会真正发出）。首次使用需先在“去连接 WhatsApp”完成本人账号连接。"
    )
    Spacer(Modifier.height(10.dp))
    GuideBlock(
        "发送内容",
        "进入已连接的 WhatsApp 聊天页，点输入栏回形针：“发送内容”面板提供图片、视频、文件、位置、联系人、投票。视频与文件分开选择，“文件”不会自动改成视频。图片/视频/文件/位置/联系人会先显示收件人与内容摘要，点“发送”才会发出；取消或拒绝权限不清空草稿。投票使用“创建投票”表单创建；发出后可点按气泡里的选项投票，票数以 WhatsApp 回执为准。"
    )
    Spacer(Modifier.height(10.dp))
    GuideBlock(
        "接收媒体",
        "对方发来的图片、语音、视频、文件、贴纸直接在气泡内显示“下载”与已知大小。下载中不会重复请求；完成后原位预览、播放或用其他应用打开；失败可点“重试”，本地文件失效可“重新下载”。只有历史摘要或本次连接未获得原始媒体资料时，会明确说明“当前没有下载资料/文件已失效”，可请对方重发；应用重启或重新连接后需本次重新下发媒体。"
    )
    Spacer(Modifier.height(10.dp))
    GuideBlock(
        "草稿、归档、未读与状态",
        "聊天页未发送的文字在离开页面时保存为本机草稿，聊天列表预览位显示“草稿：…”，不改变原消息时间。已归档只显示 WhatsApp 同步中真实标记为归档的会话。在已连接聊天页右上角“会话选项”可对真实会话执行归档/取消归档、置顶/取消置顶、静音/取消静音——操作交给 WhatsApp，收到成功回执后才更新本机显示，失败会提示原因并保持原状态。私聊会话还可在同一菜单拉黑/解除拉黑：按钮会根据 whatsapp-rust 查询到的真实拉黑状态切换，操作成功后更新本机“已拉黑”标记；群聊与本机记录不支持。本机联系人资料页的“拉黑”只是本机工作台标记，不会提交给 WhatsApp。自己消息的状态分为发送中/已发送/已送达/已读/已播放/发送失败；桥已连接只表示本机协议连接正常，不代表对方在线。打开私聊/群聊会清零本地未读并按 WhatsApp 规则发送已读回执，语音在 App 内完整播放结束会发 played 回执；已读回执遵循账号隐私设置。"
    )
    Spacer(Modifier.height(10.dp))
    GuideBlock(
        "WhatsApp 资料与个性签名",
        "设置页顶部头像或“账户 → 个人资料”可打开“个人资料”面板。上半部分是本机工作台资料；下方“WhatsApp 资料（真实后端）”可提交本人账号的推送名称（对方可见的名称）和文本个性签名（About，留空提交表示清除）。提交通过自有协议桥调用 whatsapp-rust profile 接口：需要已连接，提交中按钮显示进度，成功、同步未完成或失败都会显示原因；同步未完成时名称已生效，可稍后重新提交。输入框不会读取 WhatsApp 当前值，也不会修改本机资料；头像/资料图片暂未接入。"
    )
    Spacer(Modifier.height(10.dp))
    GuideBlock(
        "本机记录与范围",
        "“仅记在本机”的新建记录只保存在这台设备，本机页的“添加内容”只通过其他应用分享，不会进入 WhatsApp 外发；本机“近况”仅保存在本机，已移到工具页的“状态与动态”。已接入自有协议桥：群组资料/建群/成员管理与群设置、联系人资料/标签/头像/在线/输入状态、隐私设置（已读回执/最后上线/头像/简介/拉群/在线）、引用回复（含入站引用）、星标、清空/删除聊天、消失消息、链接预览，以及 WhatsApp 状态查看/已看回执/表情回应/私聊回复/文本发布/状态媒体下载。当前未做或受限：语音/视频通话（单独立项）、商品目录、语音输入、图片/视频状态发布、视频/语音状态内嵌播放、共同群组读取、隐私除外名单编辑、状态过期清理与未读计数、找回 WhatsApp 未下发的历史媒体；真实账号网络验收未做。"
    )
    Spacer(Modifier.height(14.dp))
    DsButton("去聊天列表", { store.navigate(Screen.Tab(TabId.Chats)) }, Modifier.fillMaxWidth(), kind = ButtonKind.Primary, icon = "chat")
    Spacer(Modifier.height(8.dp))
    DsButton("查看连接状态", { store.navigate(Screen.Link) }, Modifier.fillMaxWidth(), kind = ButtonKind.Soft, icon = "link")
}

@Composable
private fun GuideBlock(title: String, body: String) {
    val c = dsColors
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.surface)
            .border(1.dp, c.line, RoundedCornerShape(18.dp)).padding(15.dp)
    ) {
        Text(title, color = c.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(body, color = c.text2, fontSize = 13.sp, lineHeight = 20.sp)
    }
}
