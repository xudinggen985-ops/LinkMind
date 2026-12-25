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

import android.graphics.Paint
import android.graphics.Bitmap
import androidx.compose.foundation.gestures.*
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import java.time.*
import kotlin.random.Random

val palette=listOf(0xff89ceff,0xfff6b699,0xffadb3ff,0xff76d8c3,0xffffe096,0xffe69dc5,0xff8acfa3)
private val midnight=Color(0xff0d1328)
data class PointStar(val link:SavedLink,val group:Int,val x:Float,val y:Float)
class Atlas(val names:List<String>,val centers:List<Offset>,val stars:List<PointStar>,val colors:List<Int>,val index:Map<String,Int>)
fun makeAtlas(links:List<SavedLink>,categories:List<Category>):Atlas {
    val groups=links.flatMap { it.categories.ifEmpty {listOf("未分类")} }.distinct()
    val ids=groups.withIndex().associate {it.value to it.index}
    val custom=categories.associate {it.name to it.color}
    val colors=groups.mapIndexed { i,k->custom[k]?.takeIf {it.length==7}?.drop(1)?.toLongOrNull(16)?.or(0xff000000L)?.toInt() ?: palette[i%palette.size].toInt() }
    val cols=ceil(sqrt(groups.size*.76)).toInt().coerceAtLeast(1)
    val rows=(groups.size+cols-1)/cols
    val centers=groups.indices.map { i->
        val row=i/cols
        Offset(((i%cols)-(min(cols,groups.size-row*cols)-1)/2f)/cols,(row-(rows-1)*.5f)/rows)
    }
    val totals=links.groupingBy{it.categories.firstOrNull()?:"未分类"}.eachCount()
    val seq=IntArray(groups.size)
    val stars=links.map {l->
        val k=l.categories.firstOrNull()?:"未分类"
        val id=ids.getValue(k)
        val n=seq[id]++
        val a=n*2.399963f+id*1.3f
        val d=.36f*sqrt((n+.5f)/totals.getValue(k))
        PointStar(l,id,centers[id].x+cos(a)*d/cols,centers[id].y+sin(a)*d/rows)
    }
    return Atlas(groups,centers,stars,colors,ids)
}
private class SkyRenderer(val sky:Atlas,val en:Boolean) {
    val ink=Paint(Paint.ANTI_ALIAS_FLAG)
    val dust=Random(192).let { r->List(138) {Offset(r.nextFloat(),r.nextFloat())} }
    fun render(c:android.graphics.Canvas,w:Float,h:Float,zoom:Float,pan:Offset,chosen:PointStar?,lines:Boolean,dp:Float,beat:Float) {
        val width=w*.92f*zoom;val height=h*.84f*zoom
        val cx=w*.5f+pan.x;val cy=h*.5f+pan.y
        c.drawColor(if(lines)0xff141c31.toInt() else 0xff0b1125.toInt())
        if(!lines) dust.forEachIndexed { i,p->
            ink.color=0xffb9dfff.toInt();ink.alpha=if(i%3==0) (45+beat*85).toInt() else 55
            c.drawCircle(p.x*w,p.y*h,if(i%5==0)dp else .5f*dp,ink)
        }
        ink.strokeWidth=.65f*dp
        val r=(if(sky.stars.size<90)3.4f else if(sky.stars.size<500)2.3f else 1.5f)*dp*sqrt(zoom).coerceIn(.8f,1.6f)
        for(s in sky.stars){
            val x=cx+s.x*width;val y=cy+s.y*height
            if(x !in -24f..w+24 || y !in -24f..h+24) continue
            ink.color=sky.colors[s.group]
            if(lines || s.link.categories.size>1 || chosen===s) {
                ink.alpha=if(chosen===s)210 else 52
                s.link.categories.forEach { name->
                    sky.index[name]?.let { val anchor=sky.centers[it]
                        c.drawLine(x,y,cx+anchor.x*width,cy+anchor.y*height,ink) }
                }
            }
            if(s.link.pinned || chosen===s || (!lines && sky.stars.size<600)){
                ink.alpha=if(chosen===s)110 else if(s.link.pinned)74 else 22
                c.drawCircle(x,y,r*(if(chosen===s)4.5f else if(s.link.pinned)3f else 1.9f),ink)
            }
            ink.alpha=245
            c.drawCircle(x,y,if(s.link.pinned)r*1.4f else r,ink)
            if(chosen===s || s.link.pinned){ink.color=android.graphics.Color.WHITE;c.drawCircle(x,y,r*.65f,ink)}
        }
        ink.textSize=12*dp;ink.textAlign=Paint.Align.CENTER
        sky.names.forEachIndexed {i,name->
            if(sky.names.size>30 && zoom<2f && chosen?.group!=i)return@forEachIndexed
            val a=sky.centers[i]
            val x=cx+a.x*width;val y=cy+a.y*height-8*dp
            val label=localized(name,en).take(12)
            val half=ink.measureText(label)/2+6*dp
            ink.color=0xc916203a.toInt()
            c.drawRoundRect(x-half,y-13*dp,x+half,y+5*dp,8*dp,8*dp,ink)
            ink.color=0xffeff5ff.toInt()
            c.drawText(label,x,y,ink)
        }
    }
}

@Composable fun OrbitHub(links:List<SavedLink>,categories:List<Category>,health:Map<String,Check>,en:Boolean,close:()->Unit,open:(SavedLink)->Unit){
    BackHandler {close()}
    var page by rememberSaveable {mutableIntStateOf(0)}
    val names=if(en)listOf("Galaxy","Rewind","Insights")else listOf("收藏星图","时光回溯","收藏统计")
    val colors=remember {darkColorScheme(primary=Color(0xffa5d9ff),surface=midnight,background=midnight,onSurface=Color(0xffeaf0ff),secondaryContainer=Color(0xff27395e))}
    MaterialTheme(colorScheme=colors){
        Surface(Modifier.fillMaxSize(),color=midnight){
            Column(Modifier.systemBarsPadding().imePadding()) {
                Row(Modifier.fillMaxWidth().padding(start=14.dp,end=6.dp),verticalAlignment=Alignment.CenterVertically){
                    Text("LinkMind  /  "+if(en)"Explore" else "探索",Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
                    IconButton(close){Icon(Icons.Default.ArrowForward,if(en)"Back to bookmarks" else "返回收藏")}
                }
                TabRow(page,containerColor=midnight){names.forEachIndexed { i,title->
                    Tab(selected=i==page,onClick={page=i},text={Text(title,maxLines=1)})
                }}
                if(links.isEmpty()) Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){
                    Column(horizontalAlignment=Alignment.CenterHorizontally){CatMark(86);Text(if(en)"Save a link to light up a star" else "收藏第一个网址，点亮第一颗星")}
                } else when(page){
                    0->Galaxy(links,categories,en,open)
                    1->Rewind(links,en,open)
                    else->Insights(links,health,en)
                }
            }
        }
    }
}
@Composable private fun Galaxy(links:List<SavedLink>,categories:List<Category>,en:Boolean,open:(SavedLink)->Unit){
    fun t(z:String,e:String)=if(en)e else z
    val c=LocalContext.current
    val scope=rememberCoroutineScope()
    val g=LocalGlass.current
    var query by rememberSaveable {mutableStateOf("")}
    var lines by rememberSaveable {mutableStateOf(false)}
    val atlas by produceState<Atlas?>(null,links,categories,query){
        if(query.isNotBlank()) delay(120)
        value=withContext(Dispatchers.Default){makeAtlas(if(query.isBlank())links else searchLinks(links,query,"全部"),categories)}
    }
    val a=atlas
    var zoom by remember(a){mutableFloatStateOf(1f)}
    var pan by remember(a){mutableStateOf(Offset.Zero)}
    var size by remember {mutableStateOf(IntSize.Zero)}
    var choice by remember(a){mutableStateOf<PointStar?>(null)}
    val renderer=remember(a,en){a?.let{SkyRenderer(it,en)}}
    var note by remember {mutableStateOf("")}
    val save=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")){uri->
        if(uri!=null && a!=null)scope.launch {
            val w=size.width.coerceIn(320,1440);val k=w.toFloat()/max(1,size.width)
            val h=(size.height*k).toInt().coerceIn(320,2100)
            val p=pan*k;val z=zoom;val s=choice;val mode=lines
            val ok=withContext(Dispatchers.IO){runCatching {
                val b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
                SkyRenderer(a,en).render(android.graphics.Canvas(b),w.toFloat(),h.toFloat(),z,p,s,mode,w/390f,.5f)
                c.contentResolver.openOutputStream(uri,"wt")!!.use {check(b.compress(Bitmap.CompressFormat.PNG,100,it))}
            }.isSuccess}
            note=if(ok)t("星图已保存","Saved")else t("保存失败","Could not save")
        }
    }
    Column(Modifier.fillMaxSize()){
        Row(Modifier.padding(horizontal=14.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically){
            OutlinedTextField(query,{query=it},Modifier.weight(1f),singleLine=true,placeholder={Text(t("定位收藏","Find a star"))},shape=RoundedCornerShape(24.dp),
                trailingIcon={if(query.isNotEmpty())IconButton({query=""}){Icon(Icons.Default.Close,t("清除","Clear"))}})
            IconButton({lines=!lines}){Icon(if(lines)Icons.Default.BlurOn else Icons.Default.Hub,t("切换星座模式","Switch constellation mode"))}
            IconButton({zoom=1f;pan=Offset.Zero;choice=null}){Icon(Icons.Default.CenterFocusStrong,t("复位","Reset"))}
            IconButton({save.launch("LinkMind-Galaxy.png")},enabled=a!=null){Icon(Icons.Default.Download,t("导出星图","Export galaxy"))}
        }
        if(a==null || renderer==null){LinearProgressIndicator();return@Column}
        val dp=LocalDensity.current.density
        val twinkle=if(g.quality<2 && g.speed>0 && !lines && a.stars.size<600){
            rememberInfiniteTransition(label="sky").animateFloat(.1f,.95f,infiniteRepeatable(tween(2900),RepeatMode.Reverse),label="stars")
        }else null
        Box(Modifier.weight(1f).fillMaxWidth()){
            Canvas(Modifier.fillMaxSize().clipToBounds().onSizeChanged {size=it}
                .pointerInput(a){detectTransformGestures {center,delta,mult,_->
                    val next=(zoom*mult).coerceIn(.75f,12f)
                    val mid=Offset(size.width/2f,size.height/2f)
                    val offset=(pan+mid-center)*(next/zoom)+center-mid+delta
                    val d=next*.52f
                    pan=Offset(offset.x.coerceIn(-size.width*d,size.width*d),offset.y.coerceIn(-size.height*d,size.height*d))
                    zoom=next
                }}.pointerInput(a){detectTapGestures(onDoubleTap={zoom=1f;pan=Offset.Zero},onTap={p->
                    fun dist(s:PointStar):Float {
                        val dx=(.5f+s.x*.92f*zoom)*size.width+pan.x-p.x
                        val dy=(.5f+s.y*.84f*zoom)*size.height+pan.y-p.y
                        return dx*dx+dy*dy
                    }
                    choice=a.stars.minByOrNull {dist(it)}?.takeIf{dist(it)<(30f*dp)*(30f*dp)}
                })}){
                drawIntoCanvas {
                    val canvas=it.nativeCanvas
                    val saved=canvas.save()
                    canvas.clipRect(0f,0f,size.width.toFloat(),size.height.toFloat())
                    renderer.render(canvas,size.width.toFloat(),size.height.toFloat(),zoom,pan,choice,lines,dp,twinkle?.value?:.5f)
                    canvas.restoreToCount(saved)
                }
            }
            Text(if(a.stars.isEmpty())t("没有匹配结果","No matches")else "${a.stars.size} "+t("颗星","stars")+"   ·   "+if(lines)"Constellation" else "Universe",Modifier.align(Alignment.TopStart).padding(16.dp),style=MaterialTheme.typography.labelMedium)
        }
        val selected=choice ?: a.stars.firstOrNull()?.takeIf { query.isNotEmpty() }
        Surface(Modifier.fillMaxWidth().padding(14.dp),shape=RoundedCornerShape(22.dp),color=Color(0xff1d2945),border=BorderStroke(1.dp,Color.White.copy(.16f))){
            if(selected!=null) ListItem(headlineContent={Text(selected.link.title,maxLines=1,overflow=TextOverflow.Ellipsis)},
                supportingContent={Text(selected.link.url.hostName(),maxLines=1)},trailingContent={Icon(Icons.Default.ChevronRight,null)},
                colors=ListItemDefaults.colors(containerColor=Color.Transparent),modifier=Modifier.clickable{open(selected.link)})
            else Text(note.ifBlank { t("点星星查看网址  ·  双指缩放  ·  双击复位","Tap a star · Pinch to zoom · Double tap to reset") },Modifier.padding(17.dp),style=MaterialTheme.typography.bodySmall)
        }
    }
}

