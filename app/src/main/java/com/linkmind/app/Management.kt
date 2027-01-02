package com.linkmind.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI

internal const val BOOKMARK_DAY_MS = 86400000L
internal fun validBookmarkUrl(raw: String): String? {
    val input = raw.trim()
    if (input.isEmpty() || input.any { it.isWhitespace() }) return null
    val normalized = if (input.contains("://")) input else "https://$input"
    val uri = runCatching { URI(normalized) }.getOrNull() ?: return null
    if (uri.scheme.lowercase() !in listOf("http","https") || uri.host.isNullOrBlank() || uri.rawUserInfo != null) return null
    return normalized
}
internal fun sortBookmarks(links:List<SavedLink>, sort:String):List<SavedLink> = when(sort) {
    "recent" -> links.sortedWith(compareByDescending<SavedLink>{it.pinned}.thenByDescending{it.lastVisit}.thenByDescending{it.addedAt})
    "frequent" -> links.sortedWith(compareByDescending<SavedLink>{it.pinned}.thenByDescending{it.visits}.thenByDescending{it.lastVisit})
    "oldest" -> links.sortedWith(compareByDescending<SavedLink>{it.pinned}.thenBy{it.addedAt})
    "newest" -> links.sortedWith(compareByDescending<SavedLink>{it.pinned}.thenByDescending{it.addedAt})
    else -> links
}
internal fun inactiveBookmarks(links:List<SavedLink>,days:Int,now:Long=System.currentTimeMillis()) =
    links.filter { !it.pinned && !it.readLater && maxOf(it.addedAt,it.lastVisit) <= now-days*BOOKMARK_DAY_MS }
internal fun changedCategories(link:SavedLink, selected:List<String>, append:Boolean):SavedLink {
    val next=(if(append) link.categories+selected else selected).distinct().filterNot { it=="未分类" }.ifEmpty {listOf("未分类")}
    return link.copy(categories=next,trained=if(next.toSet()==link.categories.toSet())link.trained else false)
}
internal fun mergeCategories(links:List<SavedLink>,cats:List<Category>,source:String,target:String):Pair<List<SavedLink>,List<Category>> {
    require(source!=target)
    val src=cats.first { it.name==source }; val dst=cats.first{it.name==target}
    return links.map { l-> if(source in l.categories) l.copy(categories=l.categories.map { if(it==source)target else it }.distinct(),trained=false) else l } to cats.filterNot { it.name==source }.map { if(it.name==target)dst.copy(keywords=(dst.keywords+src.keywords).distinct()) else it }
}
internal fun bookmarkHtml(links:List<SavedLink>,categories:List<Category>):String {
    fun esc(s:String)=s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\"","&quot;")
    return buildString {
        append("<!DOCTYPE NETSCAPE-Bookmark-file-1>\n<META HTTP-EQUIV=\"Content-Type\" CONTENT=\"text/html; charset=UTF-8\">\n<TITLE>LinkMind</TITLE>\n<H1>LinkMind</H1>\n<DL><p>\n")
        val groups=(categories.map{it.name}+links.flatMap{it.categories}+listOf("未分类")).distinct()
        groups.forEach { group ->
            val items=links.filter { group in it.categories || (group=="未分类" && it.categories.isEmpty()) }
            if(items.isNotEmpty()) {
                append("  <DT><H3>").append(esc(group)).append("</H3>\n  <DL><p>\n")
                items.forEach { l -> if(validBookmarkUrl(l.url)!=null) {
                    append("    <DT><A HREF=\"").append(esc(l.url)).append("\" ADD_DATE=\"").append(l.addedAt/1000).append("\">").append(esc(l.displayName)).append("</A>\n")
                    val intro=l.displayIntroduction.ifBlank { l.note }
                    if(intro.isNotBlank()) append("    <DD>").append(esc(intro)).append("\n")
                } }
                append("  </DL><p>\n")
            }
        }
        append("</DL><p>\n")
    }
}
internal fun SavedLink.toJson()=JSONObject().put("url",url).put("title",title).put("description",description).put("categories",JSONArray(categories)).put("addedAt",addedAt).put("pinned",pinned).details(this)
internal fun JSONObject.toSavedLink():SavedLink {
    val a=optJSONArray("categories")
    val cats=if(a==null)listOf("未分类") else List(a.length()){a.optString(it)}.filter{it.isNotBlank()}.ifEmpty{listOf("未分类")}
    return SavedLink(optString("url"),optString("title"),optString("description"),cats,optLong("addedAt"),optBoolean("pinned"),optString("note"),readLabels(),optBoolean("trained"),optString("alias"),optString("introduction"),optBoolean("readLater"),optLong("lastVisit"),optInt("visits"))
}
private fun Category.toJson()=JSONObject().put("name",name).put("keywords",JSONArray(keywords)).put("symbol",symbol).put("color",color)
private fun JSONObject.toCategory():Category {
    val a=optJSONArray("keywords")?:JSONArray()
    return Category(optString("name"),List(a.length()){a.optString(it)},optString("symbol"),optString("color"))
}
private fun JSONArray.objects()=List(length()){getJSONObject(it)}
internal data class ChangeEntry(val label:String,val at:Long,val beforeLinks:List<SavedLink>,val afterLinks:List<SavedLink>,val beforeCats:List<Category>,val afterCats:List<Category>) {
    fun json()=JSONObject().put("label",label).put("at",at).put("bl",JSONArray(beforeLinks.map{it.toJson()})).put("al",JSONArray(afterLinks.map{it.toJson()})).put("bc",JSONArray(beforeCats.map{it.toJson()})).put("ac",JSONArray(afterCats.map{it.toJson()}))
    companion object {
        fun from(o:JSONObject)=ChangeEntry(o.getString("label"),o.getLong("at"),o.getJSONArray("bl").objects().map{it.toSavedLink()},o.getJSONArray("al").objects().map{it.toSavedLink()},o.getJSONArray("bc").objects().map{it.toCategory()},o.getJSONArray("ac").objects().map{it.toCategory()})
    }
}
internal fun changeEntry(label:String,old:List<SavedLink>,next:List<SavedLink>,oldCats:List<Category>,nextCats:List<Category>):ChangeEntry? {
    val a=old.associateBy{it.url}; val b=next.associateBy{it.url}
    val urls=(a.keys+b.keys).filter{a[it]!=b[it]}.toSet()
    val c=oldCats.associateBy{it.name}; val d=nextCats.associateBy{it.name}
    val names=(c.keys+d.keys).filter{c[it]!=d[it]}.toSet()
    if(urls.isEmpty() && names.isEmpty())return null
    return ChangeEntry(label,System.currentTimeMillis(),old.filter{it.url in urls},next.filter{it.url in urls},oldCats.filter{it.name in names},nextCats.filter{it.name in names})
}
internal fun undoChange(entry:ChangeEntry,links:List<SavedLink>,cats:List<Category>):Pair<List<SavedLink>,List<Category>>? {
    val keys=(entry.beforeLinks+entry.afterLinks).map{it.url}.toSet()
    val names=(entry.beforeCats+entry.afterCats).map{it.name}.toSet()
    fun SavedLink.withoutUsage()=copy(lastVisit=0,visits=0)
    val current=links.filter{it.url in keys}.associateBy{it.url}
    if(current.mapValues{it.value.withoutUsage()}!=entry.afterLinks.associateBy{it.url}.mapValues{it.value.withoutUsage()} ||
        cats.filter{it.name in names}.associateBy{it.name}!=entry.afterCats.associateBy{it.name})return null
    val restored=entry.beforeLinks.map { l-> current[l.url]?.let { l.copy(lastVisit=it.lastVisit,visits=it.visits) }?:l }
    // Do not remove a newly-created category if another bookmark now references it.
    val removedNames=entry.afterCats.map{it.name}.toSet()-entry.beforeCats.map{it.name}.toSet()
    if(links.any{it.url !in keys && it.categories.any{c->c in removedNames}})return null
    return (links.filterNot{it.url in keys}+restored).sortedByDescending{it.addedAt} to (cats.filterNot{it.name in names}+entry.beforeCats)
}
internal fun readChanges(ctx:Context):List<ChangeEntry> = runCatching {
    JSONArray(ctx.getSharedPreferences("management_history",0).getString("entries","[]")).objects().map{ChangeEntry.from(it)}
}.getOrDefault(emptyList())
internal fun saveChanges(ctx:Context,entries:List<ChangeEntry>) {
    val kept=entries.take(15).toMutableList()
    var raw=JSONArray(kept.map{it.json()}).toString()
    while(raw.length>4_000_000 && kept.size>1){kept.removeAt(kept.lastIndex);raw=JSONArray(kept.map{it.json()}).toString()}
    ctx.getSharedPreferences("management_history",0).edit().putString("entries",raw).apply()
}
