package com.linkmind.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import kotlin.math.*
import org.json.JSONArray
import org.json.JSONObject

fun Context.flowPrefs() = getSharedPreferences("flow", 0)
fun String.hostName() = runCatching { java.net.URI(this).host?.lowercase().orEmpty() }.getOrDefault("")
fun String.linkKey(): String = runCatching {
    val u = java.net.URI(trim())
    val scheme = u.scheme.lowercase()
    val port = if (u.port == -1 || scheme=="https" && u.port==443 || scheme=="http" && u.port==80) "" else ":${u.port}"
    val query = u.rawQuery?.split('&')?.filterNot {
        val name = it.substringBefore('=').lowercase()
        name.startsWith("utm_") || name in setOf("fbclid","gclid","msclkid")
    }?.joinToString("&").orEmpty()
    require(u.host != null && u.rawUserInfo == null)
    "$scheme://${u.host.lowercase()}$port" + u.rawPath.ifEmpty { "/" } +
        (if(query.isEmpty()) "" else "?$query") + (u.rawFragment?.let { "#$it" } ?: "")
}.getOrDefault(trim())
fun String.toTags() = split(Regex("[,，#\\s]+")).map { it.trim() }.filter { it.isNotBlank() }.distinct()
fun JSONObject.readLabels(): List<String> = optJSONArray("labels")?.let { a -> List(a.length()) { a.optString(it) } }.orEmpty()
fun JSONObject.details(l: SavedLink): JSONObject = put("note",l.note).put("labels",JSONArray(l.labels)).put("trained",l.trained).put("alias",l.alias).put("introduction",l.introduction).put("readLater",l.readLater).put("lastVisit",l.lastVisit).put("visits",l.visits)
fun combine(items: List<SavedLink>): SavedLink {
    val first = items.first()
    return first.copy(categories=items.flatMap { it.categories }.distinct().filterNot { it=="未分类" }.ifEmpty { listOf("未分类") },
        alias=items.firstNotNullOfOrNull { it.alias.takeIf(String::isNotBlank) }.orEmpty(),
        introduction=items.firstNotNullOfOrNull { it.introduction.takeIf(String::isNotBlank) }.orEmpty(),
        note=items.map { it.note }.filter { it.isNotBlank() }.distinct().joinToString("\n"),
        labels=items.flatMap { it.labels }.distinct(), pinned=items.any { it.pinned },
        trained=items.any { it.trained } && items.map { it.categories.toSet() }.distinct().size==1,
        addedAt=items.minOf { it.addedAt },readLater=items.any{it.readLater},lastVisit=items.maxOf{it.lastVisit},visits=items.maxOf{it.visits})
}

private val tokens = Regex("[a-z]{4,}|[一-鿿]{2,}")
private fun features(title:String,url:String):Set<String> {
    val keys = mutableSetOf<String>()
    val site = url.hostName()
    if(site.isNotEmpty()) keys.add("host:"+site.removePrefix("www."))
    if(title.startsWith("http",true)) return keys
    tokens.findAll(title.lowercase().take(160)).take(18).forEach {
        val word=it.value
        if(word.first() in '一'..'鿿') keys.addAll(word.windowed(2))
        else if(word !in setOf("with","from","this","that","your","home","page","https","free","about","more","website")) keys.add(word)
    }
    return keys
}
class Habits(links:List<SavedLink>) {
    private val counts=mutableMapOf<String,MutableMap<String,Int>>()
    private val totals=mutableMapOf<String,Int>()
    init {
        links.asSequence().filter { it.trained }.distinctBy { it.url.linkKey() }.take(2000).forEach { l ->
            features(l.title,l.url).forEach { key ->
                totals[key]=(totals[key]?:0)+1
                val map=counts.getOrPut(key){ mutableMapOf() }
                l.categories.distinct().forEach { map[it]=(map[it]?:0)+1 }
            }
        }
    }
    fun suggest(title:String,url:String,cats:List<Category>):Map<String,String> {
        val result=linkedMapOf<String,String>()
        val eligible = cats.mapTo(hashSetOf()) { it.name }
        data class Evidence(val category: String, val key: String, val n: Int, val total: Int)
        val evidence = features(title,url).flatMap { k ->
            val total = totals[k] ?: return@flatMap emptyList()
            counts[k].orEmpty().mapNotNull { (cat,n) ->
                if(n>=3 && n*4>=total*3 && cat in eligible && cat!="未分类") Evidence(cat,k,n,total) else null
            }
        }.sortedWith(compareByDescending<Evidence> { it.key.startsWith("host:") }
            .thenByDescending { it.n.toDouble()/it.total }.thenByDescending { it.n }.thenBy { it.category })
        for (e in evidence) result.putIfAbsent(e.category,"${e.key.removePrefix("host:")} · ${e.n}/${e.total}")
        return result
    }
}

private fun near(q:String,w:String):Boolean {
    if(abs(q.length-w.length)>1) return false
    var i=0; var j=0; var errors=0
    while(i<q.length && j<w.length) {
        if(q[i]==w[j]) { i++;j++;continue }
        if(++errors>1) return false
        if(q.length==w.length && i+1<q.length && q[i]==w[j+1] && q[i+1]==w[j]) { i+=2;j+=2 }
        else { if(q.length>=w.length)i++; if(q.length<=w.length)j++ }
    }
    return errors+q.length-i+w.length-j<=1
}
private val splitTerms=Regex("\\s+")
private val splitWords=Regex("[^a-z0-9]+")
private fun loose(q:String,s:String):Boolean {
    var i=0
    for(c in s) if(c==q[i] && ++i==q.length) return true
    return false
}
fun searchLinks(links:List<SavedLink>,query:String,filter:String):List<SavedLink> {
    val terms=query.trim().lowercase().split(splitTerms).filter { it.isNotBlank() }.take(16)
    val source=links.filter { filter=="全部" || filter in it.categories }
    if(terms.isEmpty()) return source.sortedByDescending { it.pinned }
    return source.mapNotNull { l ->
        val title=l.title.lowercase(); val display=l.displayName.lowercase(); val host=l.url.hostName()
        val labels=l.labels.joinToString(" ").lowercase(); val cats=l.categories.joinToString(" ").lowercase()
        val url=l.url.lowercase();val note=l.note.lowercase();val desc=(l.description+" "+l.introduction).lowercase()
        var score=0
        for(term in terms) {
            val q=term.removePrefix("#").removePrefix("@")
            if(q.isBlank())return@mapNotNull null
            score+=when {
                term.startsWith("#")->if(q in labels)75 else return@mapNotNull null
                term.startsWith("@")->if(q in cats)65 else return@mapNotNull null
                q==display->105
                q==title->100
                q==host->95
                display.startsWith(q)->92
                title.startsWith(q)->90
                q in display->85
                q in title->80
                q in labels->75
                q in url->70
                q in cats->65
                q in note->60
                q in desc->45
                q.length>=4 && (display.take(100)+" "+title.take(160)+" "+host).split(splitWords).any { near(q,it) }->30
                q.length>=3 && (loose(q,display.take(100)) || loose(q,title.take(120)) || loose(q,host))->20
                else->return@mapNotNull null
            }
        }
        l to score
    }.sortedWith(compareByDescending<Pair<SavedLink,Int>> { it.second }.thenByDescending { it.first.pinned }).map { it.first }
}

@Composable fun WebsiteIdentityFields(en:Boolean,shortName:String,alias:String,introduction:String,onAlias:(String)->Unit,onIntroduction:(String)->Unit) {
    OutlinedTextField(alias,onAlias,Modifier.fillMaxWidth(),label={Text(if(en)"Display name (optional)" else "备注名称（可选）")},placeholder={Text(shortName,maxLines=1)},singleLine=true)
    OutlinedTextField(introduction,onIntroduction,Modifier.fillMaxWidth(),label={Text(if(en)"Custom introduction (optional)" else "自定义简介（可选）")},minLines=2,maxLines=5)
}

@Composable fun DetailsFields(en:Boolean,note:String,tags:String,onNote:(String)->Unit,onTags:(String)->Unit) {
    OutlinedTextField(note,onNote,Modifier.fillMaxWidth(),label={ Text(if(en)"Personal note" else "个人笔记") },maxLines=5)
    OutlinedTextField(tags,onTags,Modifier.fillMaxWidth(),label={ Text(if(en)"Tags · space or comma" else "标签 · 空格或逗号分隔") },singleLine=true)
}

@Composable fun FlowSwitch(label:String,value:Boolean,set:(Boolean)->Unit) {
    Row(verticalAlignment=Alignment.CenterVertically) { Text(label,Modifier.weight(1f));ToneSwitch(value,set) }
}

class ShareActivity:ComponentActivity() {
    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        if(intent.action != Intent.ACTION_SEND) { finish();return }
        val raw=intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty().take(64000)
        val urls=Regex("""https?://[^\s<>"，。！]+""",RegexOption.IGNORE_CASE).findAll(raw)
            .map { it.value.trimEnd('.',',','、','）') }.filter { it.hostName().isNotEmpty() && Uri.parse(it).userInfo==null }
            .distinctBy { it.linkKey() }.toList()
        val en=getSharedPreferences("linkmind",0).getString("language","zh")=="en"
        val prefs=getSharedPreferences("appearance",0)
        setContent {
            val dark=when(prefs.getString("mode","system")) { "dark"->true;"light"->false;else->isSystemInDarkTheme() }
            val scheme=if(dark) darkColorScheme() else lightColorScheme()
            val accent=runCatching { Color(android.graphics.Color.parseColor(prefs.getString("hex","#4263EB"))) }.getOrDefault(scheme.primary)
            MaterialTheme(colorScheme=scheme.copy(primary=accent,onPrimary=contrastInk(accent))) {
                var index by remember { mutableIntStateOf(0) }
                if(urls.isEmpty()) AlertDialog(onDismissRequest={ finish() }, text={Text(if(en)"No web link found" else "没有找到网页链接")},confirmButton={TextButton({finish()}){Text("OK")}})
                else key(index) { SharePanel(urls[index],en,index+1,urls.size,{finish()}) {
                    if(index==urls.lastIndex) finish() else index++
                } }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class,ExperimentalLayoutApi::class)
@Composable private fun SharePanel(url:String,en:Boolean,index:Int,total:Int,close:()->Unit,next:()->Unit) {
    fun t(a:String,b:String)=if(en)b else a
    val ctx=LocalContext.current
    val prefs=ctx.flowPrefs()
    var cats by remember { mutableStateOf(loadCategories(ctx).toList()) }
    val links=remember { loadLinks(ctx) }
    var duplicate by remember { mutableStateOf(links.find { it.url.linkKey()==url.linkKey() }) }
    val choices=remember { mutableStateListOf<String>() }
    var title by remember { mutableStateOf(url) };var desc by remember { mutableStateOf("") }
    var alias by remember { mutableStateOf("") };var introduction by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") };var tags by remember { mutableStateOf("") }
    var add by remember { mutableStateOf("") };var details by remember { mutableStateOf(false) }
    var reasons by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(true) };var failed by remember { mutableStateOf(false) }
    var manual by remember { mutableStateOf(false) };var done by remember { mutableStateOf(false) }
    var learned by remember { mutableStateOf(emptyMap<String,String>()) }
    fun save() {
        if(done)return
        val current=loadLinks(ctx)
        if(!prefs.contains("high"))prefs.edit().putInt("high",current.size).apply()
        val old=current.find { it.url.linkKey()==url.linkKey() }
        if(old!=null && duplicate==null){duplicate=old;return}
        val item=SavedLink(url,title,desc,choices.toList().ifEmpty { listOf("未分类") },note=note.trim(),labels=tags.toTags(),
            trained=manual && choices.isNotEmpty() && prefs.getBoolean("learn",true), alias=alias.trim(), introduction=introduction.trim())
        val merged=if(old==null)item else combine(listOf(old,item)).copy(alias=item.alias.ifBlank { old.alias },introduction=item.introduction.ifBlank { old.introduction },trained=if(manual) item.trained else old.trained && choices.toSet()==old.categories.toSet())
        saveLinks(ctx,listOf(merged)+current.filterNot { it.url==old?.url })
        done=true
    }
    LaunchedEffect(url) {
        val page=runCatching { inspectPage(url) }.getOrNull()
        failed=page==null
        title=page?.second?:duplicate?.title?:url;desc=page?.third.orEmpty()
        if(prefs.getBoolean("learn",true)) learned=withContext(Dispatchers.Default) { Habits(links).suggest(title,url,cats) }
        val rules=matches(title,desc,url,cats).map { it.name }
        choices.addAll((rules+learned.keys+duplicate?.categories.orEmpty()).distinct().filterNot { it=="未分类" })
        busy=false
        if(total==1 && duplicate==null && !failed && rules.isNotEmpty() && learned.keys.all { it in rules } && prefs.getBoolean("fast",false))save()
    }
    ModalBottomSheet(onDismissRequest=close,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)) {
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Text("LinkMind  ·  "+t("快速收藏","Quick save")+(if(total>1)"  $index / $total" else ""),style=MaterialTheme.typography.titleLarge)
            if(done) {
                SuccessBurst(en,next)
            } else {
                Text(url,style=MaterialTheme.typography.bodySmall,maxLines=3)
                if(busy) LinearProgressIndicator(Modifier.fillMaxWidth()) else {
                    duplicate?.let { old ->
                        Text(t("已收藏 · ","Already saved · ")+old.displayName+" · "+old.categories.joinToString()+" · "+java.text.DateFormat.getDateInstance().format(java.util.Date(old.addedAt)))
                        if(old.note.isNotBlank())Text(old.note)
                    }
                    if(failed)Text(t("网页读取失败，可手动补充。","Could not load page. Add details manually."))
                    OutlinedTextField(title,{title=it},Modifier.fillMaxWidth(),label={Text(t("标题","Title"))},maxLines=2)
                    Text(if(choices.isEmpty())t("请选择分类，或存入未分类","Choose categories or save uncategorized") else t("推荐分类","Suggested collections"))
                    FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                        cats.forEach { c -> FilterChip(c.name in choices,{
                            manual=true
                            if(!choices.remove(c.name)) choices.add(c.name)
                        },{Text(c.name)}) }
                    }
                    if(learned.isNotEmpty())Text(t("根据你的习惯 · ","From your choices · ")+learned.entries.joinToString { "${it.key} (${it.value})" })
                    TextButton({reasons=!reasons}) {Text(t("匹配依据","Match details"))}
                    if(reasons) matches(title,desc,url,cats).forEach { Text(it.name+" · "+reasonText(it.reasons.joinToString(),en)) }
                    TextButton({details=!details}){Text(t("＋ 备注名称、简介、标签、新分类","＋ Display name, introduction, tags, new category"))}
                    if(details) {
                        WebsiteIdentityFields(en,shortenWebsiteName(title,url),alias,introduction,{alias=it},{introduction=it})
                        DetailsFields(en,note,tags,{note=it},{tags=it})
                        OutlinedTextField(add,{add=it},label={Text(t("新分类","New category"))},trailingIcon={
                            TextButton({
                                val name=add.trim()
                                if(name.isNotEmpty() && name !in listOf("全部","未分类") && cats.none { it.name==name }) {
                                    cats=cats+Category(name,emptyList());saveCategories(ctx,cats);choices.add(name);manual=true;add=""
                                }
                            }){Text(t("添加","Add"))}
                        })
                    }
                    Button({save()},Modifier.fillMaxWidth()) {Text(when {
                        duplicate!=null->t("合并分类与备注","Merge categories and notes")
                        choices.isEmpty()->t("存入未分类","Save uncategorized")
                        else->t("确认收藏","Save")
                    })}
                }
                Row { TextButton(close){ Text(t("取消","Cancel")) }; if(total>1)TextButton(next){Text(t("跳过","Skip"))} }
            }
        }
    }
}

@Composable fun SuccessBurst(en:Boolean,onEnd:()->Unit) {
    val context=LocalContext.current
    val stars=context.flowPrefs().getBoolean("stars",true)
    val anim=remember { Animatable(0f) }
    val end by rememberUpdatedState(onEnd)
    val ink=MaterialTheme.colorScheme.primary
    val haptic=androidx.compose.ui.platform.LocalHapticFeedback.current
    LaunchedEffect(Unit) {
        if(context.getSharedPreferences("appearance",0).getBoolean("haptics",true)) haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
        if(stars)anim.animateTo(1f,tween(450))
        delay(if(stars)350L else 600L)
        end()
    }
    Surface(shape=RoundedCornerShape(24.dp),tonalElevation=6.dp) {
        Box(Modifier.padding(horizontal=36.dp,vertical=16.dp),contentAlignment=Alignment.Center) {
            if(stars && anim.value<.75f) {
                Text("✦",color=ink,style=MaterialTheme.typography.headlineMedium)
                Canvas(Modifier.size(44.dp)) {
                    val f=anim.value
                    repeat(6) { i ->
                        val a=i*PI/3
                        drawCircle(ink.copy(alpha=(1-f)),size.width*.07f,center+Offset(cos(a).toFloat(),sin(a).toFloat())*size.width*f)
                    }
                }
            } else Text(if(en)"✓ Saved" else "✓ 已收藏",style=MaterialTheme.typography.titleMedium)
        }
    }
}
val levels=listOf(1,10,50,100,365,500,1000,5000)
private val zhNames=listOf("初次相遇","探索者","寻星者","造星者","时光旅人","星海漫游者","星系缔造者","宇宙观测者")
private val enNames=listOf("First Encounter","Explorer","Star Seeker","Star Maker","Time Traveler","Stellar Wanderer","Galaxy Architect","Cosmic Observer")
private val tones=listOf(0xffdde7f2,0xff8bcaff,0xff61e1c7,0xffc9a4ff,0xffffce83,0xff80a0ff,0xffffd367,0xff88ffdf)
private val linesZh=listOf("一次好奇，有了属于它的位置。","十次停留，十个新的方向。","那些让你驻足的光点，渐渐连成了线。","一百次发现，拼成你的世界。","把一年的每一天，都装进一颗星里。","沿着旧日的收藏，还能找到新的航线。","一千个链接，组成一座私人星系。","星空很大，你仍在发现。")
private val linesEn=listOf("A little curiosity finds a home.","Ten stops, ten new directions.","Small points of light begin to connect.","A hundred discoveries, a world of your own.","A star for every day of the year.","Old discoveries reveal new routes.","A thousand links form a galaxy of your own.","There is still more sky to explore.")
@Composable fun Badge(i:Int,en:Boolean,close:()->Unit) {
    val color=Color(tones[i])
    androidx.compose.ui.window.Dialog(onDismissRequest=close) {
        Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xff101529),color.copy(alpha=.27f).compositeOver(Color(0xff101529)))),RoundedCornerShape(28.dp)).verticalScroll(rememberScrollState()).padding(25.dp),
            horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(16.dp)) {
            Text("LINKMIND   /   00${i+1}",color=color,style=MaterialTheme.typography.labelMedium)
            Canvas(Modifier.fillMaxWidth().height(112.dp)){
                val r=kotlin.random.Random(i)
                repeat(24+i*5) { drawCircle(color.copy(alpha=r.nextFloat()),1.dp.toPx()*r.nextFloat()+1,Offset(size.width*r.nextFloat(),size.height*r.nextFloat())) }
                repeat(i+1) { n -> drawCircle(color.copy(alpha=.36f),size.height*(.12f+.046f*n),style=androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx())) }
                drawCircle(color,6.dp.toPx())
            }
            Text(if(en)enNames[i] else zhNames[i],color=Color.White,style=MaterialTheme.typography.headlineSmall)
            Text("${levels[i]} "+if(en)"bookmarks" else "个收藏",color=color)
            Text(if(en)linesEn[i] else linesZh[i],color=Color.White)
            TextButton(close){Text(if(en)"Keep this moment" else "收好这份纪念",color=color)}
        }
    }
}
@Composable fun Album(en:Boolean) {
    val high=LocalContext.current.flowPrefs().getInt("high",0)
    var open by remember { mutableStateOf(false) }
    var page by remember { mutableIntStateOf(-1) }
    TextButton({open=!open}){ Text((if(en)"✦ My stars " else "✦ 我的星迹 ")+levels.count { it<=high }+" / 8") }
    if(open) levels.forEachIndexed { i,n ->
        TextButton({page=i},enabled=n<=high) { Text(if(n>high)"✧  ???" else "✦  $n · "+if(en)enNames[i] else zhNames[i]) }
    }
    if(page>=0) Badge(page,en){page=-1}
}
@Composable fun Greeting(en:Boolean) {
    var h by remember { mutableIntStateOf(java.time.LocalTime.now().hour) }
    LaunchedEffect(Unit){while(isActive){delay(60000);h=java.time.LocalTime.now().hour}}
    val i=when(h){in 5..7->0;in 8..11->1;in 12..13->2;in 14..17->3;in 18..21->4;else->5}
    Text(if(en)listOf("Good morning. What will you discover today?","Stay curious.","Take a little break.","An afternoon for discovery.","How was your day?","The rest can wait until tomorrow.")[i]
        else listOf("早安，今天会发现什么呢？","愿你保持好奇。","午安，稍作休息吧。","午后适合探索。","晚上好，今天收获如何？","夜深了，剩下的留给明天吧。")[i],style=MaterialTheme.typography.bodySmall)
}
@Composable fun Origin(en:Boolean) {
    var taps by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxWidth().clickable { taps=(taps+1).coerceAtMost(3) }.padding(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Text("ORIGIN  ·  2026.12.22",style=MaterialTheme.typography.labelLarge)
        Text(if(en)"We started with a few favorite links. Then every color, tap and tiny detail began to matter. That is how LinkMind grew." else "最初，我们只是想把喜欢的网站整理好。后来，我们开始在意每一个颜色、每一次点击、每一个微小的细节。于是，有了今天的 LinkMind。")
        Text("LoneRanger_X  ×  ChatGPT")
        Text("✦  ".repeat(taps)+"✧  ".repeat(3-taps),color=MaterialTheme.colorScheme.primary)
        if(taps==3)Text(if(en)"Thank you for finding this little corner." else "感谢你找到这里。")
    }
}

@Composable fun DuplicateScan(links:List<SavedLink>,en:Boolean,close:()->Unit,merge:(List<SavedLink>)->Unit) {
    val groups=remember(links){ links.groupBy { it.url.linkKey() }.values.filter { it.size>1 } }
    AlertDialog(onDismissRequest=close,title={Text((if(en)"Duplicate groups · " else "重复网址组 · ")+groups.size)},
        text={Column(Modifier.verticalScroll(rememberScrollState())) {
            Text(if(en)"Merging keeps the first URL, combines notes, tags and categories, and removes the other copies." else "合并会保留首条网址，汇总备注、标签和分类，并移除其余副本。")
            groups.forEach { g->
                HorizontalDivider()
                g.forEach { Text(it.displayName+"\n"+it.url,style=MaterialTheme.typography.bodySmall) }
                TextButton({merge(g)}){Text(if(en)"Merge this group" else "合并这组")}
            }
        }},confirmButton={TextButton(close){Text(if(en)"Done" else "完成")}})
}

fun Context.studyBackup():JSONObject {
    val result=JSONObject()
    getSharedPreferences("word_moments",0).all.forEach { (k,v) ->
        if(v is Set<*>)result.put(k,JSONArray(v.toList())) else result.put(k,v)
    }
    return result
}
fun Context.studyRestore(input:JSONObject) {
    val prefs=getSharedPreferences("word_moments",0)
    val edit=prefs.edit()
    for(id in listOf("gaokao","ielts","toefl","all")) {
        val key="seen_$id"
        input.optJSONArray(key)?.let { arr-> edit.putStringSet(key,prefs.getStringSet(key,emptySet()).orEmpty()+List(minOf(10000,arr.length())) { arr.optString(it) }) }
        if(input.has("last_$id"))edit.putString("last_$id",input.optString("last_$id"))
    }
    if(input.has("group"))edit.putString("group",input.optString("group").takeIf { it in listOf("gaokao","ielts","toefl","all") }?:"all")
    edit.apply()
}
fun packData(links:List<SavedLink>,cats:List<Category>):JSONObject =
    JSONObject().put("format","LinkMindBackup").put("version",2)
        .put("links",JSONArray().apply { links.forEach { l->
            put(JSONObject().put("url",l.url).put("title",l.title).put("description",l.description).put("categories",JSONArray(l.categories)).put("addedAt",l.addedAt).put("pinned",l.pinned).details(l))
        } }).put("categories",JSONArray().apply { cats.forEach { c->
            put(JSONObject().put("name",c.name).put("keywords",JSONArray(c.keywords)).put("symbol",c.symbol).put("color",c.color))
        } })
fun writeLocal(ctx:Context,links:List<SavedLink>,cats:List<Category>,high:Int) {
    val file=java.io.File(ctx.noBackupFilesDir,"daily.json")
    val tmp=java.io.File(ctx.noBackupFilesDir,"daily.tmp")
    val content=packData(links,cats).put("high",high).put("study",ctx.studyBackup()).toString().toByteArray()
    require(content.size<=32000000)
    tmp.writeBytes(content)
    check(tmp.renameTo(file))
}

