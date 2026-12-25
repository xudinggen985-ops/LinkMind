package com.linkmind.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * V1.x-compatible SharedPreferences storage boundary.
 * Keep the persisted JSON shape stable while the V2.0 UI is decomposed.
 */
fun loadLinks(context: Context): MutableList<SavedLink> {
    val raw = context.getSharedPreferences("linkmind", Context.MODE_PRIVATE)
        .getString("links", "[]") ?: "[]"
    val arr = JSONArray(raw)
    return MutableList(arr.length()) { i ->
        val o = arr.getJSONObject(i)
        SavedLink(
            o.optString("url"), o.optString("title"), o.optString("description"),
            if (o.optJSONArray("categories") != null) {
                val a = o.getJSONArray("categories")
                List(a.length()) { j -> a.optString(j) }.filter { it.isNotBlank() }
            } else o.optString("category").split("|").filter { it.isNotBlank() }.ifEmpty { listOf("未分类") },
            addedAt = o.optLong("addedAt", System.currentTimeMillis()), pinned = o.optBoolean("pinned", false), note=o.optString("note"), labels=o.readLabels(), trained=o.optBoolean("trained")
        )
    }
}
fun saveLinks(context: Context, links: List<SavedLink>) {
    val arr = JSONArray()
    links.forEach { arr.put(JSONObject().put("url", it.url).put("title", it.title)
        .put("description", it.description).put("categories", JSONArray(it.categories)).put("addedAt", it.addedAt).put("pinned", it.pinned).details(it)) }
    context.getSharedPreferences("linkmind", Context.MODE_PRIVATE).edit().putString("links", arr.toString()).apply()
}
fun loadCategories(context: Context): MutableList<Category> {
    val raw = context.getSharedPreferences("linkmind", Context.MODE_PRIVATE).getString("categories", null)
    if (raw == null) return mutableListOf(
        Category("学习", listOf("课程", "教程", "学习", "考试", "文档", "study", "tutorial")),
        Category("设计", listOf("设计", "插画", "字体", "配色", "作品集", "design", "illustration")),
        Category("科技", listOf("技术", "软件", "人工智能", "AI", "开发", "technology", "software")),
        Category("娱乐", listOf("游戏", "电影", "音乐", "视频", "game", "movie", "music"))
    )
    val arr = JSONArray(raw)
    return MutableList(arr.length()) { i ->
        val o = arr.getJSONObject(i)
        Category(o.getString("name"), o.getString("keywords").split("|").filter { it.isNotBlank() }, o.optString("symbol"), o.optString("color"))
    }
}
fun saveCategories(context: Context, categories: List<Category>) {
    val arr = JSONArray()
    categories.forEach { arr.put(JSONObject().put("name", it.name).put("keywords", it.keywords.joinToString("|")).put("symbol", it.symbol).put("color", it.color)) }
    context.getSharedPreferences("linkmind", Context.MODE_PRIVATE).edit().putString("categories", arr.toString()).apply()
}
