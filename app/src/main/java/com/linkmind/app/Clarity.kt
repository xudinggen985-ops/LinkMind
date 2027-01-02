package com.linkmind.app

import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import android.content.SharedPreferences
import kotlinx.coroutines.*

val headings=listOf("设置","使用说明与帮助","外观与布局","收藏与分类","网址管理","个性化与交互","单词时光","数据与备份","语言","关于 LinkMind")
val headingsEn=listOf("Settings","Help & guide","Appearance","Saving & categories","Link health","Interaction","Word moments","Backups","Language","About LinkMind")
@Composable fun SettingsIndex(en:Boolean,go:(Int)->Unit){
    val icons=listOf(Icons.Default.HelpOutline,Icons.Default.Palette,Icons.Default.Bookmarks,Icons.Default.Language,Icons.Default.AutoAwesome,Icons.Default.School,Icons.Default.Backup,Icons.Default.Translate,Icons.Default.Info)
    val notes=if(en)listOf("Quick start, search, FAQ","Layout, cards, wallpaper and colors","Sharing, keywords and learning","Checks, duplicates and management","Animation, haptics and greetings","Vocabulary, progress and cache","Export, restore and local snapshots","English","V2.4") else listOf("快速入门、功能说明、常见问题","布局、卡片、壁纸与配色","分享、关键词与自学习","检测、去重与收藏管理","动画、触觉反馈与问候","词库、学习进度与缓存","导出、恢复与本机快照","简体中文","V2.4")
    listOf(1..1,2..6,7..9).forEach { group->
        Surface(shape=LinkMindPanelShape,color=MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 0.dp) {
            Column { group.forEach { n->
                val source = remember { MutableInteractionSource() }
                Row(Modifier.fillMaxWidth().clickable(interactionSource = source, indication = LocalIndication.current) {go(n)}.padding(horizontal=16.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)) {
                    Icon(icons[n-1],null,tint=if(n == 1) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    Column(Modifier.weight(1f)){
                        Text((if(en)headingsEn else headings)[n],style=MaterialTheme.typography.titleMedium.copy(fontWeight=androidx.compose.ui.text.font.FontWeight.Medium))
                        Text(notes[n-1],style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.Default.ChevronRight,null, modifier = Modifier.linkMindPressMotion(source))
                }
                if(n!=group.last)HorizontalDivider(Modifier.padding(start=54.dp))
            }}
        }
    }
}
@Composable fun Group(title:String,initial:Boolean=false,help:String="",body:@Composable ColumnScope.()->Unit) {
    var open by rememberSaveable {mutableStateOf(initial)}
    var info by remember {mutableStateOf(false)}
    if(info)AlertDialog(onDismissRequest={info=false},title={Text(title)},text={Text(help)},confirmButton={TextButton({info=false}){Text("OK")}})
    MattePanel(tint=MaterialTheme.colorScheme.surfaceContainer){
        Column(Modifier.fillMaxWidth()){
            Row(Modifier.fillMaxWidth().clickable {open=!open}.padding(horizontal=14.dp).heightIn(min=56.dp),verticalAlignment=Alignment.CenterVertically){
                Text(title,Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
                if(help.isNotEmpty())IconButton({info=true}){Icon(Icons.Default.Info,title,Modifier.size(19.dp))}
                val rotation = animateFloatAsState(if (open) 180f else 0f, spring(dampingRatio = .8f, stiffness = 480f), label = "group chevron")
                Icon(Icons.Default.ExpandMore, null, modifier = Modifier.graphicsLayer { rotationZ = rotation.value })
            }
            androidx.compose.animation.AnimatedVisibility(open) {
                Column(Modifier.fillMaxWidth().padding(start=14.dp,end=14.dp,bottom=14.dp),verticalArrangement=Arrangement.spacedBy(9.dp),content=body)
            }
        }
    }
}
@Composable fun ToneSwitch(checked:Boolean,onCheckedChange:(Boolean)->Unit) {
    val accent=MaterialTheme.colorScheme.primary
    val thumb=if(contrastInk(accent)==Color.White)Color.White else androidx.compose.ui.graphics.lerp(accent,Color(0xff211828),.82f)
    Switch(checked,onCheckedChange,colors=SwitchDefaults.colors(checkedThumbColor=thumb,checkedTrackColor=accent,uncheckedThumbColor=MaterialTheme.colorScheme.onSurfaceVariant))
}
fun localized(value:String,en:Boolean)=if(en)when(value){"未分类"->"Uncategorized";"全部"->"All";else->value} else value
fun reasonText(s:String,en:Boolean)=if(en)s else s.replace("Title","标题").replace("Description","网页简介").replace("URL","网址")
@Composable fun siteChecks(scroll:LazyListState? = null):Map<String,Check> {
    val ctx=LocalContext.current
    val prefs=remember {ctx.healthPrefs()}
    var tick by remember {mutableIntStateOf(0)}
    DisposableEffect(prefs){
        val listener=SharedPreferences.OnSharedPreferenceChangeListener { _,_->tick++ }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose {prefs.unregisterOnSharedPreferenceChangeListener(listener)}
    }
    val checks by produceState<Map<String,Check>>(emptyMap(),tick){
        delay(120)
        val next=withContext(Dispatchers.IO){prefs.all.mapValues {decodeCheck(it.value as? String)}}
        if(scroll != null && scroll.isScrollInProgress) snapshotFlow { scroll.isScrollInProgress }.first { !it }
        value=next
    }
    return checks
}
@Composable fun SiteIcon(link:SavedLink,online:Boolean,showDot:Boolean,state:SiteState,en:Boolean,onlyConfirmed:Boolean=false){
    Box(contentAlignment=Alignment.BottomEnd){
        if(online)WebsiteIcon(link.url) else Surface(Modifier.size(32.dp),shape=RoundedCornerShape(9.dp),color=MaterialTheme.colorScheme.secondaryContainer){
            Box(contentAlignment=Alignment.Center){Text(link.displayName.take(1).uppercase().ifEmpty {"·"})}
        }
        val dot=if(onlyConfirmed && state!=SiteState.OK) null else when(state){ SiteState.OK->Color(0xff22a06b);SiteState.REDIRECT->Color(0xff3b82f6); SiteState.LIMITED->Color(0xffeab308);SiteState.MISSING->Color(0xffdc2626);SiteState.RETRY->Color(0xfff97316);else->null }
        if(showDot && dot!=null)Box(Modifier.size(11.dp).background(dot,CircleShape).border(1.dp,Color.White,CircleShape).semantics { contentDescription=if(en) state.en else state.zh })
    }
}
@Composable fun HealthPage(en:Boolean,links:List<SavedLink>,checks:Map<String,Check>,dots:Boolean,compact:Boolean,setDots:(Boolean)->Unit,setCompact:(Boolean)->Unit,open:(SavedLink)->Unit){
    fun t(z:String,e:String)=if(en)e else z
    val ctx=LocalContext.current
    val p=remember {ctx.flowPrefs()}
    var active by remember {mutableStateOf(p.getBoolean("check",true))}
    var charge by remember {mutableStateOf(p.getBoolean("charge",true))}
    var wifi by remember {mutableStateOf(p.getBoolean("unmetered",true))}
    var period by remember {mutableIntStateOf(p.getInt("interval",7))}
    var foreground by remember {mutableStateOf(p.getBoolean("foregroundCheck",true))}
    var refresh by remember { mutableStateOf(false) }
    val scope=rememberCoroutineScope()
    var scheduled by remember {mutableStateOf(scheduleHealth(ctx))}
    fun set(k:String,v:Boolean){p.edit().putBoolean(k,v).apply();scheduled=scheduleHealth(ctx,true)}
    Group(t("自动检测","Automatic checks"),true,t("系统在设备空闲时分批向已收藏的公开 HTTPS 网址发送 HEAD 请求，网站可看到访问。跳过部分敏感链接。不开启跳转、不发送浏览器登录信息。","When idle, Android sends HEAD requests to saved public HTTPS pages. Sites see the requests. Some sensitive links are skipped. No redirects or browser cookies.")){
        FlowSwitch(t("自动检测网址","Check saved URLs"),active){active=it;set("check",it)}
        Text(t("仅在设备空闲且电量充足时运行，每批最多 50 条。检测会直接访问收藏的网站。","Runs when idle and battery is not low. Up to 50 links per batch. Contacts saved sites directly."),style=MaterialTheme.typography.bodySmall)
        if(!scheduled)Text(t("系统未接受任务，请重新开启。","Schedule unavailable. Toggle to retry."))
        if(active){
            FlowSwitch(t("仅限非计费网络","Unmetered network only"),wifi){wifi=it;set("unmetered",it)}
            FlowSwitch(t("后台仅充电时","Background: only while charging"),charge){charge=it;set("charge",it)}
            FlowSwitch(t("使用时自动检测","Check while in use"),foreground){foreground=it;set("foregroundCheck",it)}
            if(foreground) OutlinedButton(onClick={scope.launch {
                refresh=true
                try { runForegroundChecks(ctx,links.map { it.url }, includePending = true) } finally { refresh=false }
            }},enabled=!refresh,modifier=Modifier.fillMaxWidth()){Text(if(refresh)t("检测中…","Checking…") else t("检测及重试待复查网址","Check and retry pending URLs"))}
            Text(t("使用时分批检测，每次最多 20 条，遵循网络设置。","Checks up to 20 due links while in use, respecting network settings."),style=MaterialTheme.typography.bodySmall)
            Text(t("常规复查间隔","Regular recheck interval"))
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){listOf(3,7,14).forEach { n->
                FilterChip(n==period,{period=n;p.edit().putInt("interval",n).apply()},{Text("$n "+t("天","days"))})
            }}
        }
        FlowSwitch(t("显示网址状态点","Show link status dots"),dots,setDots)
        if(dots) Text(t("绿：正常 · 蓝：跳转 · 黄/橙：受限或待复查 · 红：疑似失效。未检测不显示。","Green: responding · Blue: redirect · Yellow/orange: restricted or retry · Red: possibly gone. Unchecked links have no dot."),style=MaterialTheme.typography.bodySmall)
        if(dots)FlowSwitch(t("紧凑模式只显示正常绿点","Show confirmed green dots in compact view"),compact,setCompact)
    }
    val groups=remember(links,checks){links.groupBy {checks[it.url]?.state?:SiteState.UNKNOWN}}
    Group(t("最近检测结果","Latest results"),true,t("连续三个不同日期返回 404 或 410 才标记为疑似失效。超时、受限和不支持 HEAD 都不会判定失效。不会自动删除收藏。","Only 404 or 410 on three distinct dates counts as possibly gone. Timeouts and blocked requests never count. Nothing is deleted.")){
        if(groups.isEmpty())Text(t("暂无网址","No links yet"))
        groups.forEach { (state,items)->
            key(state){
                var limit by remember {mutableIntStateOf(0)}
                TextButton({limit=if(limit>0)0 else 12}){Text((if(en)state.en else state.zh)+" · "+items.size)}
                items.take(limit).forEach { link->
                    Column(Modifier.fillMaxWidth().clickable {open(link)}.padding(vertical=5.dp)){
                        Text(link.displayName,maxLines=1,overflow=TextOverflow.Ellipsis)
                        Text((checks[link.url]?:Check()).label(en),style=MaterialTheme.typography.bodySmall)
                    }
                }
                if(limit in 1 until items.size)TextButton({limit+=12}){Text(t("更多","More"))}
            }
        }
    }
}

