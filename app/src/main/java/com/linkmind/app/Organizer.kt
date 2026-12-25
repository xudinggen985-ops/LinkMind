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

import android.content.Context
import android.content.Intent
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.animation.core.*
import androidx.compose.ui.hapticfeedback.HapticFeedbackType

private val separator=Regex("""\s+(?:[|｜–—-])\s+""")
fun cleanTitle(l:SavedLink,enabled:Boolean):String {
    val full=l.title.trim().ifBlank {l.url.hostName()}
    if(!enabled || full.length<26)return full
    val result=separator.split(full).first()
    return if(result.length>=5)result else full
}
fun previewMerge(existing:List<SavedLink>,incoming:JSONArray):Pair<Int,Int> {
    val keys=existing.mapTo(hashSetOf()){it.url.linkKey()}
    val added=(0 until incoming.length()).count {i->
        val url=incoming.getJSONObject(i).getString("url")
        require(url.startsWith("https://") || url.startsWith("http://"))
        keys.add(url.linkKey())
    }
    return added to incoming.length()-added
}
fun mergeOne(current:SavedLink,other:SavedLink,policy:Int)=when(policy){
    1->current
    2->other.copy(url=current.url)
    else->combine(listOf(current,other))
}
fun Context.bin()=getSharedPreferences("linkmind_bin",0)
fun Context.binItems():List<SavedLink> {
    val prefs=bin()
    val cutoff=System.currentTimeMillis()-30*DAY_MS
    val expired=mutableListOf<String>()
    val rows=JSONArray()
    prefs.all.forEach { (url,value)->
        val obj=runCatching {JSONObject(value.toString())}.getOrNull()
        if(obj==null || obj.optLong("deleted")<cutoff)expired.add(url) else rows.put(obj)
    }
    if(expired.isNotEmpty())prefs.edit().apply{expired.forEach{remove(it)}}.apply()
    return unpackLinks(rows)
}
fun Context.stash(items:List<SavedLink>){
    val rows=packData(items,emptyList()).getJSONArray("links")
    val now=System.currentTimeMillis()
    val e=bin().edit()
    items.forEachIndexed{i,l-> e.putString(l.url,rows.getJSONObject(i).put("deleted",now).toString())}
    e.apply()
}
fun Context.erase(items:List<SavedLink>){
    val e=bin().edit()
    items.forEach { e.remove(it.url) }
    e.apply()
}
fun shareLinks(c:Context,links:List<SavedLink>,title:String) {
    val text=links.joinToString("\n\n"){it.title+"\n"+it.url}
    if(text.toByteArray().size>240000) {
        android.widget.Toast.makeText(c,"Too many links · 请分批分享",android.widget.Toast.LENGTH_SHORT).show()
        return
    }
    c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,text),title))
}
fun <T> List<T>.reordered(from:Int,to:Int):List<T>{
    if(from !in indices || from==to)return this
    return toMutableList().apply {add(to.coerceIn(0,lastIndex),removeAt(from))}
}

@Composable fun Modifier.slideCard(g:Glass,action:(Int)->Unit):Modifier {
    if(!g.swipe)return this
    val latest by rememberUpdatedState(action)
    var delta by remember {mutableFloatStateOf(0f)}
    val shown=animateFloatAsState(delta,if(g.speed==0f)snap()else spring(1f-g.bounce*.4f,850f),label="slide")
    val displacement=Modifier.offset {IntOffset((shown.value*.56f).roundToInt(),0)}
    return this.pointerInput(g.left,g.right){
        val limit=68.dp.toPx()
        detectHorizontalDragGestures(onDragCancel={delta=0f},onDragEnd={
            val pick=if(delta<0)g.left else g.right
            if(abs(delta)>=limit && pick!=3)latest(pick)
            delta=0f
        }){change,x->
            change.consume()
            delta=(delta+x).coerceIn(-limit*1.5f,limit*1.5f)
        }
    }.then(displacement)
}

@Composable private fun OrderRow(label:String,index:Int,total:Int,en:Boolean,move:(Int)->Unit) {
    var distance by remember {mutableFloatStateOf(0f)}
    val latest by rememberUpdatedState(move)
    Row(Modifier.fillMaxWidth().height(56.dp).graphicsLayer {translationY=distance;alpha=if(distance==0f)1f else .72f},
        verticalAlignment=Alignment.CenterVertically){
        Icon(Icons.Default.DragHandle,if(en)"Drag" else "拖拽",Modifier.size(44.dp).pointerInput(index,total){
            detectDragGestures(onDragCancel={distance=0f},onDragEnd={
                val to=(index+(distance/56.dp.toPx()).roundToInt()).coerceIn(0,total-1)
                distance=0f;latest(to)
            }){change,d->change.consume();distance+=d.y}
        }.padding(9.dp))
        Text(label,Modifier.weight(1f),maxLines=1,overflow=TextOverflow.Ellipsis)
        IconButton({move(index-1)},enabled=index>0){Icon(Icons.Default.KeyboardArrowUp,if(en)"Up" else "上移")}
        IconButton({move(index+1)},enabled=index<total-1){Icon(Icons.Default.KeyboardArrowDown,if(en)"Down" else "下移")}
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable fun Organizer(start:Int,links:List<SavedLink>,cats:List<Category>,en:Boolean,
                          update:(List<SavedLink>)->Unit,saveCats:(List<Category>)->Unit,close:()->Unit){
    val c=LocalContext.current
    val scope=rememberCoroutineScope()
    fun t(a:String,b:String)=if(en)b else a
    var page by remember {mutableIntStateOf(start)}
    var query by remember {mutableStateOf("")}
    var chosen by remember {mutableStateOf(setOf<String>())}
    var ask by remember {mutableIntStateOf(0)}
    var category by remember {mutableStateOf("全部")}
    var revision by remember {mutableIntStateOf(0)}
    val bin by produceState<List<SavedLink>>(emptyList(),page,revision) {if(page==2)value=withContext(Dispatchers.IO){c.binItems()}}
    val source=if(page==2)bin else links
    val rows by produceState<List<SavedLink>>(emptyList(),source,query,category){
        value=emptyList()
        if(query.isNotEmpty())delay(100)
        value=withContext(Dispatchers.Default){searchLinks(source,query,category)}
    }
    val selected=remember(source,chosen){source.filter{it.url in chosen}}
    val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")){uri->
        if(uri!=null)scope.launch {
            val result=withContext(Dispatchers.IO) {runCatching {
                val used=selected.flatMap {it.categories}.toSet()
                val json=packData(selected,cats.filter{it.name in used})
                c.contentResolver.openOutputStream(uri,"wt")!!.use {it.write(json.toString().toByteArray())}
            }.isSuccess}
            android.widget.Toast.makeText(c,if(result)t("已导出","Exported")else t("导出失败","Export failed"),0).show()
        }
    }
    fun clear(){chosen=emptySet();ask=0}
    fun toggle(l:SavedLink){chosen=if(l.url in chosen)chosen-l.url else chosen+l.url}
    val pins=remember(links){links.filter{it.pinned}}
    Dialog(close,properties=DialogProperties(usePlatformDefaultWidth=false)){
        Surface(Modifier.fillMaxWidth(.95f).fillMaxHeight(.9f),shape=RoundedCornerShape(26.dp)){
            Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                Row(verticalAlignment=Alignment.CenterVertically){
                    Text(t("整理收藏","Organize"),Modifier.weight(1f),style=MaterialTheme.typography.titleLarge)
                    IconButton(close){Icon(Icons.Default.Close,t("关闭","Close"))}
                }
                Choices(if(en)listOf("Batch","Order","Bin")else listOf("批量","排序","回收站"),page){page=it;query="";category="全部";clear()}
                if(page==1){
                    LazyColumn(Modifier.weight(1f)){
                        item {Text(t("分类 · 拖动左侧手柄","Categories · Drag handles"),color=MaterialTheme.colorScheme.primary)}
                        itemsIndexed(cats,key={_,v->"cat:"+v.name}) { i,cat->OrderRow(cat.name,i,cats.size,en){saveCats(cats.reordered(i,it))}}
                        item {Text(t("置顶网址","Pinned links"),color=MaterialTheme.colorScheme.primary)}
                        itemsIndexed(pins,key={_,v->"pin:"+v.url}){i,l->
                            OrderRow(l.title,i,pins.size,en){to->
                                val reorderedPins=pins.reordered(i,to).iterator()
                                update(links.map{if(it.pinned)reorderedPins.next()else it})
                            }
                        }
                    }
                } else {
                    if(page==2)Text(t("保留 30 天。恢复时会合并同一网址。","Kept for 30 days. Restore merges duplicate links."),style=MaterialTheme.typography.bodySmall)
                    OutlinedTextField(query,{query=it;clear()},Modifier.fillMaxWidth(),singleLine=true,placeholder={Text(t("搜索收藏","Search bookmarks"))})
                    if(page==0)LazyRow(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                        items(listOf("全部")+cats.map{it.name}){name->FilterChip(name==category,{category=name;clear()},{Text(localized(name,en))})}
                    }
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                        Text("${selected.size} / ${rows.size}",Modifier.weight(1f))
                        TextButton({chosen=if(chosen.isEmpty())rows.map{it.url}.toSet()else emptySet()}){
                            Text(if(chosen.isEmpty())t("全选","All") else t("取消选择","Clear"))
                        }
                    }
                    LazyColumn(Modifier.weight(1f)){
                        items(rows,key={it.url}) {l->
                            Row(Modifier.fillMaxWidth().clickable{toggle(l)}.padding(vertical=5.dp),verticalAlignment=Alignment.CenterVertically){
                                Checkbox(l.url in chosen,null,Modifier.padding(10.dp))
                                Column {Text(l.title,maxLines=1,overflow=TextOverflow.Ellipsis)
                                    Text(l.url.hostName(),style=MaterialTheme.typography.bodySmall)}
                            }
                        }
                    }
                    if(selected.isNotEmpty())FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                        if(page==0){
                            val pin=selected.any{!it.pinned}
                            TextButton({update(links.map{if(it.url in chosen)it.copy(pinned=pin)else it});clear()}){
                                Text(if(pin)t("置顶","Pin") else t("取消置顶","Unpin"))}
                            TextButton({ask=1}){Text(t("加分类","Tag"))}
                            TextButton({export.launch("LinkMind-selection.json")}){Text(t("导出","Export"))}
                            TextButton({ask=3}){Text(t("分享","Share"))}
                        } else {
                            TextButton({
                                val merged=links.toMutableList()
                                val slots=links.mapIndexed{i,l->l.url.linkKey() to i}.toMap().toMutableMap()
                                val valid=cats.map{it.name}.toSet()
                                selected.forEach { l->
                                    val key=l.url.linkKey()
                                    val item=l.copy(categories=l.categories.filter{it in valid}.ifEmpty{listOf("未分类")})
                                    val slot=slots[key]
                                    if(slot==null){slots[key]=merged.size;merged.add(item)}
                                    else merged[slot]=combine(listOf(merged[slot],item))
                                }
                                update(merged.toList());c.erase(selected);revision++;clear()
                            }){Text(t("恢复","Restore"))}
                        }
                        TextButton({ask=2}){Text(if(page==0)t("删除","Delete")else t("彻底删除","Erase"),color=MaterialTheme.colorScheme.error)}
                    }
                }
            }
        }
    }
    if(ask==1)AlertDialog({ask=0},title={Text(t("添加到分类","Add to category"))},text={
        LazyColumn {items(cats){cat->TextButton({
            update(links.map{if(it.url in chosen)it.copy(categories=(it.categories+cat.name).filterNot{n->n=="未分类"}.distinct())else it});clear()
        }){Text(cat.name)}}}
    },confirmButton={TextButton({ask=0}){Text(t("取消","Cancel"))}})
    if(ask>=2)AlertDialog({ask=0},title={Text("${selected.size} "+t("条收藏","bookmarks"))},
        text={Text(when{ask==3->t("将分享所选标题和网址，请检查隐私。","Share selected titles and URLs? Check for private links.")
            page==2->t("彻底删除后不可恢复。","Permanently erase? This cannot be undone.")
            else->t("移入回收站？30 天内可恢复。","Move to the bin for 30 days?")})},
        confirmButton={TextButton({
            if(ask==3)shareLinks(c,selected,t("分享收藏","Share bookmarks"))
            else if(page==2){c.erase(selected);revision++}
            else {c.stash(selected);update(links.filterNot{it.url in chosen})}
            clear()
        }){Text(t("确定","Confirm"))}},dismissButton={TextButton({ask=0}){Text(t("取消","Cancel"))}})
}

