package com.linkmind.app

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import org.json.*
import kotlinx.coroutines.*
import java.io.File
import kotlin.math.*

import java.time.*
import android.content.Context

private fun SavedLink.whenSaved()=Instant.ofEpochMilli(addedAt).atZone(ZoneId.systemDefault())
private fun SavedLink.day()=whenSaved().toLocalDate()
private fun Context.activityPrefs()=getSharedPreferences("localVisits",0)
fun Context.registerVisit(l:SavedLink) {
    val p=activityPrefs()
    if(p.getBoolean("record",false)){
        val key=l.url
        p.edit().putInt(key,p.getInt(key,0)+1).putLong("last:"+key,System.currentTimeMillis()).apply()
    }
}
@Composable fun Rewind(links:List<SavedLink>,en:Boolean,open:(SavedLink)->Unit) {
    fun t(a:String,b:String)=if(en)b else a
    val ctx=LocalContext.current
    var choice by rememberSaveable {mutableIntStateOf(0)}
    var seed by remember {mutableIntStateOf(0)}
    var days by rememberSaveable {mutableIntStateOf(30)}
    val today=LocalDate.now()
    val items by produceState<List<SavedLink>?>(null,links,choice,seed,days) {
        val prefs=ctx.activityPrefs()
        value=withContext(Dispatchers.Default){
            when(choice){
                0->links.shuffled(kotlin.random.Random(seed)).take(8)
                1->links.sortedByDescending {it.addedAt}
                2->links.filter { val d=it.day();d.year<today.year && d.month==today.month && d.dayOfMonth==today.dayOfMonth}
                3->links.sortedBy{it.addedAt}.take(10)
                else->links.filter {max(it.addedAt,prefs.getLong("last:"+it.url,0)) < System.currentTimeMillis()-days*DAY_MS}.sortedBy {it.addedAt}
            }
        }
    }
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
        item {
            Choices(if(en)listOf("Shuffle","Timeline","On this day","First saves","Rediscover")else listOf("随机重温","时间轴","历史上的今天","最初收藏","久未打开"),choice){choice=it}
            if(choice==0)TextButton({seed++}){Text(t("换一组","Shuffle again"))}
            if(choice==4){
                Choices(listOf(30,90,180).map{"$it "+t("天","days")},listOf(30,90,180).indexOf(days)){days=listOf(30,90,180)[it]}
                Text(t("按保存时间和已记录的应用内打开时间估算，未开启记录时仅按保存时间。","Based on save dates and any recorded opens from LinkMind."),style=MaterialTheme.typography.bodySmall)
            }
        }
        val data=items
        if(data==null)item {LinearProgressIndicator()}
        else if(data.isEmpty())item {Text(t("这段时间没有符合的收藏","Nothing to revisit in this period"))}
        else itemsIndexed(data,key={_,l->l.url}) { i,l->
            val month=YearMonth.from(l.day())
            if(choice==1 && (i==0 || YearMonth.from(data[i-1].day())!=month)) Text("$month",Modifier.padding(vertical=10.dp),color=MaterialTheme.colorScheme.primary)
            Surface(Modifier.fillMaxWidth().clickable {open(l)},shape=RoundedCornerShape(17.dp),color=Color(0xff1b2742)){
                Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                    Text(l.day().toString()+"  ·  "+l.categories.joinToString {localized(it,en)},color=MaterialTheme.colorScheme.primary,style=MaterialTheme.typography.labelMedium,maxLines=1)
                    Text(l.title,maxLines=2,overflow=TextOverflow.Ellipsis)
                    Text(l.url.hostName(),style=MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

class Totals(data:List<SavedLink>,health:Map<String,Check>,val today:LocalDate){
    val days=mutableMapOf<LocalDate,Int>()
    val hours=IntArray(24)
    val months=IntArray(6)
    val states=IntArray(4)
    val domains=mutableMapOf<String,Int>()
    val tags=mutableMapOf<String,Int>()
    val previous=mutableMapOf<String,Int>()
    val recent=mutableMapOf<String,Int>()
    init{
        val now=YearMonth.from(today)
        for(l in data){
            val date=l.whenSaved()
            val d=date.toLocalDate()
            days[d]=(days[d]?:0)+1
            hours[date.hour]++
            val month=java.time.temporal.ChronoUnit.MONTHS.between(YearMonth.from(d),now)
            if(month in 0L..5L)months[5-month.toInt()]++
            val host=l.url.hostName()
            domains[host]=(domains[host]?:0)+1
            states[(health[l.url]?.state?:SiteState.UNKNOWN).bucket()]++
            for(k in l.categories.distinct()){
                tags[k]=(tags[k]?:0)+1
                val delta=today.toEpochDay()-d.toEpochDay()
                val period=if(delta in 0L..29L)recent else if(delta in 30L..59L)previous else continue
                period[k]=(period[k]?:0)+1
            }
        }
    }
}
@Composable private fun ChartPanel(title:String,content:@Composable ColumnScope.()->Unit){
    Surface(color=Color(0xff192540),shape=RoundedCornerShape(20.dp)){
        Column(Modifier.fillMaxWidth().padding(18.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
            Text(title,style=MaterialTheme.typography.titleMedium)
            content()
        }
    }
}
@Composable private fun Bars(values:IntArray,curve:Boolean=false){
    Canvas(Modifier.fillMaxWidth().height(82.dp)){
        val step=size.width/values.size
        val limit=(values.maxOrNull()?:1).coerceAtLeast(1)
        var last:Offset?=null
        values.forEachIndexed { i,v->
            val p=Offset(step*(i+.5f),size.height*(1f-v.toFloat()/limit))
            if(curve){
                last?.let {drawLine(Color(0xff89ceff),it,p,2.dp.toPx())}
                drawCircle(Color(0xffa3e9ea),4.dp.toPx(),p)
            } else drawLine(Color(0xff88d6da),Offset(p.x,size.height),p,step*.6f)
            last=p
        }
    }
}
@Composable fun Insights(links:List<SavedLink>,health:Map<String,Check>,en:Boolean){
    fun t(a:String,b:String)=if(en)b else a
    val prefs=LocalContext.current.activityPrefs()
    var track by remember {mutableStateOf(prefs.getBoolean("record",false))}
    val info by produceState<Totals?>(null,links,health){value=withContext(Dispatchers.Default){Totals(links,health,LocalDate.now())}}
    val s=info ?:run{LinearProgressIndicator();return}
    LazyColumn(contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
        item{Text("${links.size} "+t("个收藏","bookmarks")+"  /  ${s.tags.size} "+t("个分类","groups"),style=MaterialTheme.typography.headlineSmall)}
        item{ChartPanel(t("收藏热力图 · 近 91 天","Save activity · 91 days")){
            val values=remember(s){List(91){s.days[s.today.minusDays(90L-it)]?:0}}
            Canvas(Modifier.fillMaxWidth().aspectRatio(13f/7)){
                val side=size.width/13
                val peak=(values.maxOrNull()?:1).coerceAtLeast(1)
                values.forEachIndexed { i,v->
                    drawRoundRect(Color(0xff84e2cb).copy(alpha=if(v==0).09f else .3f+.7f*v/peak),Offset(i/7*side,i%7*side),androidx.compose.ui.geometry.Size(side*.84f,side*.84f),androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()))
                }
            }
            Text("${s.today.minusDays(90)} — ${s.today}   ·   ${values.sum()}",style=MaterialTheme.typography.bodySmall)
        }}
        item{ChartPanel(t("近六个月新增","Saved in six months")){
            Bars(s.months,true)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){s.months.forEachIndexed {i,v->Text("${s.today.minusMonths(5L-i).monthValue}/$v",style=MaterialTheme.typography.labelSmall)}}
        }}
        item{ChartPanel(t("分类占比 · 按标签次数","Share of category tags")){
            val tags=s.tags.entries.sortedByDescending {it.value}
            val sum=s.tags.values.sum().coerceAtLeast(1)
            Canvas(Modifier.size(120.dp).align(Alignment.CenterHorizontally)){
                var start=-90f
                tags.forEachIndexed {i,k->
                    val sweep=k.value*360f/sum
                    drawArc(Color(palette[i%7]),start,sweep,false,style=androidx.compose.ui.graphics.drawscope.Stroke(14.dp.toPx()))
                    start+=sweep
                }
            }
            tags.take(7).forEachIndexed {i,k->Text("●  "+localized(k.key,en)+"   ${k.value}   ${(k.value*100f/sum).roundToInt()}%",color=Color(palette[i%7]))}
        }}
        item{ChartPanel(t("兴趣变化 · 前30天 → 近30天","Previous → latest 30 days")){
            (s.recent.keys+s.previous.keys).sortedByDescending{abs((s.recent[it]?:0)-(s.previous[it]?:0))}.take(5).forEach {Text(localized(it,en)+"    ${s.previous[it]?:0} → ${s.recent[it]?:0}")}
            if(s.recent.isEmpty() && s.previous.isEmpty()) Text(t("最近 60 天无新增","No recent saves"))
        }}
        item{ChartPanel(t("收藏时间 · 0–23 时","Time of day · 00–23")){Bars(s.hours); Text(t("最多收藏于 ","Peak hour ")+s.hours.indices.maxByOrNull {s.hours[it]}+":00")}}
        item{ChartPanel(t("网址状态","Link health")){
            (if(en) listOf("OK","Review","Missing","Unchecked or skipped") else listOf("正常","需复查","疑似失效","未检测或跳过")).forEachIndexed{i,k->Text("● $k   ${s.states[i]}",color=dotTones[i])}
        }}
        item{ChartPanel(t("常见域名","Top domains")){
            s.domains.entries.sortedByDescending{it.value}.take(6).forEach {Text(it.key+"   ·   "+it.value)}
        }}
        item{ChartPanel(t("访问次数","Visits")){
            FlowSwitch(t("在本机记录从应用打开的次数与时间","Count opens locally from now on"),track){track=it;prefs.edit().putBoolean("record",it).apply()}
            if(track){
                val top by produceState<List<Pair<String,Int>>>(emptyList(),links) {
                    value=withContext(Dispatchers.IO){links.map{it.title to prefs.getInt(it.url,0)}.filter{it.second>0}.sortedByDescending{it.second}.take(6)}
                }
                top.forEach{Text("${it.second}  ·  ${it.first}",maxLines=1)}
            }
            TextButton({prefs.edit().clear().apply();track=false}){Text(t("清除访问记录并关闭","Clear and disable"))}
        }}
    }
}

