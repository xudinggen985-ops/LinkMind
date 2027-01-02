package com.linkmind.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.Color

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun BatchBookmarksDialog(links:List<SavedLink>,categories:List<Category>,en:Boolean,cleanup:Boolean,close:()->Unit,apply:(Set<String>,String,List<String>)->Unit) {
    fun t(a:String,b:String)=if(en)b else a
    var days by remember {mutableIntStateOf(90)}
    var query by remember {mutableStateOf("")}
    var selected by remember {mutableStateOf(emptySet<String>())}
    var mode by remember {mutableStateOf(if(cleanup)"delete" else "append")}
    var tags by remember {mutableStateOf(emptySet<String>())}
    var confirm by remember {mutableStateOf(false)}
    val source=remember(links,days,cleanup){if(cleanup)inactiveBookmarks(links,days)else links}
    val shown=remember(source,query){searchLinks(source,query,"全部")}
    AlertDialog(onDismissRequest=close,title={Text(if(cleanup)t("智能清理","Review inactive bookmarks")else t("批量编辑","Batch edit"))},
        text={Column(verticalArrangement=Arrangement.spacedBy(5.dp)){
            if(cleanup){
                Text(t("从收藏或最近一次访问起计算，自动排除置顶和稍后阅读；仅列出候选，不会自动删除。","Based on saved date or last visit. Pinned and reading-list items are excluded; nothing is deleted automatically."),style=MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){listOf(30,90,180).forEach { d->FilterChip(days==d,{days=d;selected=emptySet()},{Text("$d "+t("天","days"))})}}
            } else {
                FlowRow(horizontalArrangement=Arrangement.spacedBy(5.dp)){
                    listOf("append" to t("新增分类","Add categories"),"move" to t("移动分类","Move"),"delete" to t("删除","Delete")).forEach{(key,label)->FilterChip(mode==key,{mode=key},{Text(label)})}
                }
            }
            if(mode!="delete") FlowRow(horizontalArrangement=Arrangement.spacedBy(5.dp)){
                categories.forEach { c->FilterChip(c.name in tags,{tags=if(c.name in tags)tags-c.name else tags+c.name},{Text(c.name,maxLines=1)}) }
                if(mode=="move" && tags.isEmpty())Text(t("未选择分类时移动到未分类。","No selection moves into Uncategorized."),style=MaterialTheme.typography.bodySmall)
            }
            OutlinedTextField(query,{query=it},Modifier.fillMaxWidth(),singleLine=true,label={Text(t("筛选网址","Filter bookmarks"))})
            Row(verticalAlignment=Alignment.CenterVertically){
                Text(t("已选 ${selected.size} 项","Selected ${selected.size}"),Modifier.weight(1f))
                TextButton({selected=selected+shown.map{it.url}}){Text(t("全选结果","Select all"))}
                TextButton({selected=emptySet()}){Text(t("取消全选","Clear"))}
            }
            LazyColumn(Modifier.heightIn(max=260.dp).fillMaxWidth()){
                items(shown,key={it.url}){l->Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    Checkbox(l.url in selected,{checked->selected=if(checked)selected+l.url else selected-l.url})
                    Column(Modifier.weight(1f)){
                        Text(l.displayName,maxLines=1,overflow=TextOverflow.Ellipsis)
                        Text(l.url.hostName(),style=MaterialTheme.typography.bodySmall,maxLines=1)
                        if(cleanup)Text(if(l.lastVisit==0L)t("尚未记录访问","No recorded visits")else java.text.DateFormat.getDateInstance().format(java.util.Date(l.lastVisit)),style=MaterialTheme.typography.labelSmall)
                    }
                }}
                if(shown.isEmpty())item{Text(t("没有符合条件的网址","No matching bookmarks"))}
            }
        }},confirmButton={TextButton(enabled=selected.isNotEmpty() && (mode!="append" || tags.isNotEmpty()),onClick={if(mode=="delete")confirm=true else apply(selected,mode,tags.toList())}){Text(t("应用","Apply"))}},dismissButton={TextButton(close){Text(t("取消","Cancel"))}})
    if(confirm)AlertDialog(onDismissRequest={confirm=false},title={Text(t("删除 ${selected.size} 个收藏？","Delete ${selected.size} bookmarks?"))},text={Text(t("可以在撤销历史中恢复。","You can restore them from undo history."))},confirmButton={TextButton({confirm=false;apply(selected,"delete",emptyList())}){Text(t("确认删除","Delete"))}},dismissButton={TextButton({confirm=false}){Text(t("取消","Cancel"))}})
}

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun MergeCategoriesDialog(cats:List<Category>,en:Boolean,close:()->Unit,apply:(String,String)->Unit){
    fun t(a:String,b:String)=if(en)b else a
    var source by remember {mutableStateOf("")}
    var target by remember {mutableStateOf("")}
    AlertDialog(onDismissRequest=close,title={Text(t("合并分类","Merge categories"))},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
        Text(t("将来源分类中的网址和关键词合并到目标分类，来源分类会被移除。","Move bookmarks and keywords into the target; remove the source category."))
        Text(t("来源分类","Source"))
        FlowRow(horizontalArrangement=Arrangement.spacedBy(5.dp)){cats.forEach{c->FilterChip(source==c.name,{source=c.name;if(target==source)target=""},{Text(c.name)})}}
        Text(t("目标分类","Target"))
        FlowRow(horizontalArrangement=Arrangement.spacedBy(5.dp)){cats.filterNot{it.name==source}.forEach{c->FilterChip(target==c.name,{target=c.name},{Text(c.name)})}}
    }},confirmButton={TextButton(enabled=source.isNotBlank()&&target.isNotBlank()&&source!=target,onClick={apply(source,target)}){Text(t("确认合并","Merge"))}},dismissButton={TextButton(close){Text(t("取消","Cancel"))}})
}
@Composable internal fun UndoHistoryDialog(entries:List<ChangeEntry>,en:Boolean,close:()->Unit,undo:(ChangeEntry)->Unit){
    fun t(a:String,b:String)=if(en)b else a
    AlertDialog(onDismissRequest=close,title={Text(t("撤销历史","Undo history"))},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
        Text(t("保留最近 15 次管理操作。如相关收藏或分类已再次修改，将拒绝覆盖。","Keeps up to 15 management actions. Undo refuses to overwrite later conflicting changes."),style=MaterialTheme.typography.bodySmall)
        if(entries.isEmpty())Text(t("暂无记录","No changes yet"))
        entries.forEach { e->Row(verticalAlignment=Alignment.CenterVertically){
            Column(Modifier.weight(1f)){
                Text(e.label)
                Text(java.text.DateFormat.getDateTimeInstance().format(java.util.Date(e.at)),style=MaterialTheme.typography.bodySmall)
            }
            TextButton({undo(e)}){Text(t("撤销","Undo"))}
        };HorizontalDivider()}
    }},confirmButton={TextButton(close){Text(t("关闭","Close"))}})
}
