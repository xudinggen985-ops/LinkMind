package com.linkmind.app

import android.content.Context
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.History
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.draw.blur
import androidx.compose.ui.layout.ContentScale
import java.io.File
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import org.json.JSONArray
import org.json.JSONObject

data class Category(val name: String, val keywords: List<String>, val symbol: String = "", val color: String = "")
data class SavedLink(
    val url: String, val title: String, val description: String,
    val categories: List<String>, val addedAt: Long = System.currentTimeMillis()
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { LinkMindApp() }
    }
}

private fun loadLinks(context: Context): MutableList<SavedLink> {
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
            } else o.optString("category").split("|").filter { it.isNotBlank() }.ifEmpty { listOf("未分类") }
        )
    }
}
private fun saveLinks(context: Context, links: List<SavedLink>) {
    val arr = JSONArray()
    links.forEach { arr.put(JSONObject().put("url", it.url).put("title", it.title)
        .put("description", it.description).put("categories", JSONArray(it.categories))) }
    context.getSharedPreferences("linkmind", Context.MODE_PRIVATE).edit().putString("links", arr.toString()).apply()
}
private fun loadCategories(context: Context): MutableList<Category> {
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
private fun saveCategories(context: Context, categories: List<Category>) {
    val arr = JSONArray()
    categories.forEach { arr.put(JSONObject().put("name", it.name).put("keywords", it.keywords.joinToString("|")).put("symbol", it.symbol).put("color", it.color)) }
    context.getSharedPreferences("linkmind", Context.MODE_PRIVATE).edit().putString("categories", arr.toString()).apply()
}
private fun keyword(raw: String): Pair<String, Int> {
    val stars = raw.takeWhile { it == '★' || it == '*' }.length.coerceIn(1, 3)
    return raw.trimStart('★', '*').trim() to stars
}
private data class Match(val name: String, val score: Int, val reasons: List<String>)
private fun matches(title: String, desc: String, url: String, categories: List<Category>): List<Match> {
    val fields = listOf("Title" to title, "Description" to desc, "URL" to url)
    return categories.mapNotNull { c ->
        val hits = c.keywords.map(::keyword).filter { it.first.isNotBlank() }
            .groupBy { it.first.lowercase() }.values.map { group -> group.maxBy { it.second } }
            .mapNotNull { (word, stars) ->
                val found = fields.filter { it.second.contains(word, true) }.map { it.first }
                if (found.isEmpty()) null else (stars * 2 - 1) to ("${"★".repeat(stars)} $word (${found.joinToString()}) +${stars * 2 - 1}")
            }
        if (hits.isEmpty()) null else Match(c.name, hits.sumOf { it.first }, hits.map { it.second })
    }.sortedByDescending { it.score }
}
private fun classify(title: String, desc: String, url: String, categories: List<Category>): List<String> =
    matches(title, desc, url, categories).map { it.name }.ifEmpty { listOf("未分类") }
private suspend fun inspectPage(input: String): Triple<String, String, String> = withContext(Dispatchers.IO) {
    val normalized = if (input.startsWith("http://") || input.startsWith("https://")) input else "https://$input"
    val doc = Jsoup.connect(normalized).userAgent("Mozilla/5.0 LinkMind/1.0").timeout(12000).followRedirects(true).get()
    val title = doc.title().ifBlank { normalized }
    val desc = doc.selectFirst("meta[name=description]")?.attr("content").orEmpty()
        .ifBlank { doc.body()?.text()?.take(1200).orEmpty() }
    Triple(normalized, title, desc)
}
private fun parseBookmarkHtml(html: String): List<Pair<String, String>> {
    val doc = Jsoup.parse(html)
    val output = linkedMapOf<String, String>()
    doc.select("a[href]").forEach { a ->
        val href = a.attr("abs:href").ifBlank { a.attr("href") }.trim()
        val title = a.text().trim().ifBlank { href }
        if (href.startsWith("http://") || href.startsWith("https://")) output.putIfAbsent(href, title)
    }
    return output.map { it.key to it.value }
}

@Composable
private fun Modifier.pressBounce(): Modifier {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, spring(), label = "press")
    return this.scale(scale).pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            pressed = true
            try { waitForUpOrCancellation() } finally { pressed = false }
        }
    }
}

private fun readableOn(color: Color): Color =
    if (color.luminance() > 0.179f) Color.Black else Color.White

private fun isDarkImage(bitmap: ImageBitmap?): Boolean? = bitmap?.let { image ->
    runCatching {
        val pixels = image.toPixelMap()
        var light = 0f
        var count = 0
        for (y in 0 until image.height step maxOf(1, image.height / 16)) {
            for (x in 0 until image.width step maxOf(1, image.width / 16)) {
                light += pixels[x, y].luminance()
                count++
            }
        }
        light / count < 0.32f
    }.getOrNull()
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun LinkMindApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var links by remember { mutableStateOf(loadLinks(context).toList()) }
    var categories by remember { mutableStateOf(loadCategories(context).toList()) }
    var language by remember { mutableStateOf(context.getSharedPreferences("linkmind", 0).getString("language", "zh") ?: "zh") }
    val en = language == "en"
    fun t(zh: String, english: String) = if (en) english else zh

    var urlText by remember { mutableStateOf("") }
    var categoryName by remember { mutableStateOf("") }
    var categorySymbol by remember { mutableStateOf("") }
    var categoryColor by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var menuLink by remember { mutableStateOf<SavedLink?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val haptic = LocalHapticFeedback.current
    val keywordRows = remember { mutableStateListOf("" to 0) }
    var editingOriginalName by remember { mutableStateOf<String?>(null) }
    var searchText by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("全部") }
    var status by remember { mutableStateOf("添加网址，LinkMind 会尝试读取网页信息并自动分类。") }
    var busy by remember { mutableStateOf(false) }
    var showCategoryEditor by remember { mutableStateOf(false) }
    var manualUrl by remember { mutableStateOf("") }
    var manualTitle by remember { mutableStateOf("") }
    var manualDescription by remember { mutableStateOf("") }
    val manualCategories = remember { mutableStateListOf<String>() }
    var showManualDialog by remember { mutableStateOf(false) }
    var batchText by remember { mutableStateOf("") }
    var showBatchInput by remember { mutableStateOf(false) }
    var importStatus by remember { mutableStateOf("") }
    var editingLink by remember { mutableStateOf<SavedLink?>(null) }
    val editLinkCategories = remember { mutableStateListOf<String>() }

    fun updateLinks(newLinks: List<SavedLink>) {
        links = newLinks
        saveLinks(context, newLinks)
    }
    fun updateCategories(newCategories: List<Category>) {
        categories = newCategories
        saveCategories(context, newCategories)
    }
    fun addOne(raw: String) {
        val candidate = raw.trim()
        if (candidate.isBlank()) return
        scope.launch {
            busy = true
            status = t("正在读取网页：$candidate", "Reading page: $candidate")
            try {
                val (url, title, desc) = inspectPage(candidate)
                val matched = classify(title, desc, url, categories)
                if (links.none { it.url.equals(url, true) }) {
                    updateLinks(listOf(SavedLink(url, title, desc, matched)) + links)
                    status = t("已添加并归入：", "Added to: ") + matched.joinToString(", ")
                } else status = t("这个网址已经在收藏列表中。", "This URL is already saved.")
            } catch (_: Exception) {
                manualUrl = if (candidate.startsWith("http")) candidate else "https://$candidate"
                manualTitle = manualUrl
                manualDescription = ""
                manualCategories.clear()
                manualCategories.addAll(classify("", "", manualUrl, categories).filter { it != "未分类" })
                showManualDialog = true
                status = t("网页读取失败，请手动补充信息。", "Page could not be read. Please add its details manually.")
            } finally { busy = false }
        }
    }

    val bookmarkPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            try {
                val content = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        ?: throw IllegalStateException("Cannot read file")
                }
                val bookmarks = parseBookmarkHtml(content)
                val existing = links.toMutableList()
                var added = 0
                bookmarks.forEach { (url, title) ->
                    if (existing.none { it.url.equals(url, true) }) {
                        existing.add(0, SavedLink(url, title, "Imported from browser bookmarks", classify(title, "", url, categories)))
                        added++
                    }
                }
                updateLinks(existing)
                importStatus = t("识别到 ${bookmarks.size} 个网址，新增 $added 个；重复网址已跳过。",
                    "Found ${bookmarks.size} URLs; added $added. Duplicates skipped.")
            } catch (_: Exception) {
                importStatus = t("导入失败：请选择 HTML 格式的书签文件。", "Import failed. Please select a bookmark HTML file.")
            }
        }
    }

    val prefs = remember { context.getSharedPreferences("appearance", 0) }
    var mode by remember { mutableStateOf(prefs.getString("mode", "system") ?: "system") }
    var imageMode by remember { mutableStateOf(prefs.getString("imageMode", "full") ?: "full") }
    var hex by remember { mutableStateOf(prefs.getString("hex", "#4263EB") ?: "#4263EB") }
    var opacity by remember { mutableFloatStateOf(prefs.getFloat("opacity", 0.95f)) }
    var blur by remember { mutableFloatStateOf(prefs.getFloat("blur", 0f)) }
    var appearance by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var instructions by remember { mutableStateOf(false) }
    var autoContrast by remember { mutableStateOf(prefs.getBoolean("autoContrast", true)) }
    var scrim by remember { mutableFloatStateOf(prefs.getFloat("scrim", 0.45f)) }
    var textMode by remember { mutableStateOf(prefs.getString("textMode", "auto") ?: "auto") }
    var layout by remember { mutableStateOf(prefs.getString("layout", "A") ?: "A") }
    var density by remember { mutableStateOf(prefs.getString("density", "standard") ?: "standard") }
    var haptics by remember { mutableStateOf(prefs.getBoolean("haptics", true)) }
    var favicons by remember { mutableStateOf(prefs.getBoolean("favicons", true)) }
    var presets by remember { mutableStateOf(prefs.getString("presets", "{}") ?: "{}") }
    var presetName by remember { mutableStateOf("") }
    var backupStatus by remember { mutableStateOf("") }
    var pendingBackup by remember { mutableStateOf<JSONObject?>(null) }
    fun feedback() { if (haptics) haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
    fun removeLink(link: SavedLink) {
        val oldIndex = links.indexOfFirst { it.url == link.url }
        updateLinks(links.filterNot { it.url == link.url })
        feedback()
        scope.launch {
            val result = snackbar.showSnackbar(t("已删除收藏", "Bookmark removed"), t("撤销", "Undo"), duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed && links.none { it.url == link.url }) {
                updateLinks(links.toMutableList().apply { add(oldIndex.coerceIn(0, size), link) })
            }
        }
    }
    var showingScores by remember { mutableStateOf(setOf<String>()) }
    BackHandler(showSettings) { if (showHistory) showHistory = false else if (appearance) appearance = false else showSettings = false }
    val imageFile = remember { File(context.filesDir, "background.jpg") }
    var bitmap by remember { mutableStateOf(BitmapFactory.decodeFile(imageFile.path)?.asImageBitmap()) }
    fun appearanceJson(): JSONObject = JSONObject().put("mode", mode).put("imageMode", imageMode).put("hex", hex)
        .put("opacity", opacity).put("blur", blur).put("scrim", scrim).put("autoContrast", autoContrast)
        .put("textMode", textMode).put("layout", layout).put("density", density).put("haptics", haptics)
        .put("favicons", favicons).put("presets", presets).put("language", language)
    val exportBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            try {
                val data = JSONObject().put("format", "LinkMindBackup").put("version", 1)
                data.put("links", JSONArray().apply { links.forEach { link ->
                    put(JSONObject().put("url", link.url).put("title", link.title).put("description", link.description).put("categories", JSONArray(link.categories)))
                } })
                data.put("categories", JSONArray().apply { categories.forEach { c ->
                    put(JSONObject().put("name", c.name).put("keywords", JSONArray(c.keywords)).put("symbol", c.symbol).put("color", c.color))
                } })
                data.put("appearance", appearanceJson())
                withContext(Dispatchers.IO) {
                    if (imageFile.exists()) data.put("background", android.util.Base64.encodeToString(imageFile.readBytes(), android.util.Base64.NO_WRAP))
                    context.contentResolver.openOutputStream(uri)?.use { it.write(data.toString().toByteArray(Charsets.UTF_8)) } ?: error("Cannot write")
                }
                backupStatus = t("备份已保存，请妥善保管。", "Backup saved. Keep it private.")
            } catch (_: Exception) { backupStatus = t("备份失败", "Backup failed") }
        }
    }
    val importBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            try {
                val data = withContext(Dispatchers.IO) {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                        val out = java.io.ByteArrayOutputStream(); val buffer = ByteArray(8192)
                        while (true) { val n = input.read(buffer); if (n < 0) break; if (out.size() + n > 32_000_000) error("Too large"); out.write(buffer, 0, n) }
                        out.toByteArray()
                    } ?: error("Cannot read")
                    JSONObject(String(bytes, Charsets.UTF_8)).also {
                        require(it.optString("format") == "LinkMindBackup" && it.optInt("version") == 1)
                        require(it.getJSONArray("links").length() <= 100000 && it.getJSONArray("categories").length() <= 10000)
                    }
                }
                pendingBackup = data
            } catch (_: Exception) { backupStatus = t("无效或无法读取的 LinkMind 备份", "Invalid or unreadable LinkMind backup") }
        }
    }
    fun restoreBackup(data: JSONObject) {
        scope.launch {
            try {
                val ca = data.getJSONArray("categories")
                val restoredCategories = List(ca.length()) { i ->
                    val o = ca.getJSONObject(i); val keys = o.getJSONArray("keywords")
                    Category(o.getString("name"), List(keys.length()) { j -> keys.getString(j).replace("|", " ") }, o.optString("symbol"), o.optString("color"))
                }.filter { it.name.isNotBlank() }
                val la = data.getJSONArray("links")
                val restoredLinks = List(la.length()) { i ->
                    val o = la.getJSONObject(i); val tags = o.getJSONArray("categories")
                    val url = o.getString("url")
                    require(url.startsWith("https://") || url.startsWith("http://"))
                    SavedLink(url, o.getString("title"), o.optString("description"), List(tags.length()) { j -> tags.getString(j) }.ifEmpty { listOf("未分类") })
                }
                val decoded = withContext(Dispatchers.IO) {
                    if (data.has("background")) {
                        val bytes = android.util.Base64.decode(data.getString("background"), android.util.Base64.DEFAULT)
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                        require(bounds.outWidth in 1..2048 && bounds.outHeight in 1..2048)
                        val decodedImage = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: error("Invalid image")
                        imageFile.writeBytes(bytes); decodedImage.asImageBitmap()
                    } else null
                }
                if (decoded != null) bitmap = decoded
                // Merge category keywords and bookmark tags; preserve existing metadata for duplicates.
                val mergedCategories = (categories + restoredCategories).groupBy { it.name }.map { (_, group) ->
                    group.first().copy(keywords = group.flatMap { it.keywords }.distinct())
                }
                val mergedLinks = (links + restoredLinks).groupBy { it.url.lowercase() }.map { (_, group) ->
                    group.first().copy(categories = group.flatMap { it.categories }.distinct())
                }
                updateCategories(mergedCategories); updateLinks(mergedLinks)
                data.optJSONObject("appearance")?.let { a ->
                    mode = a.optString("mode", mode); imageMode = a.optString("imageMode", imageMode)
                    hex = a.optString("hex", hex); opacity = a.optDouble("opacity", opacity.toDouble()).toFloat().coerceIn(0f, 1f)
                    blur = a.optDouble("blur", blur.toDouble()).toFloat().coerceIn(0f, 30f)
                    scrim = a.optDouble("scrim", scrim.toDouble()).toFloat().coerceIn(0f, .85f)
                    autoContrast = a.optBoolean("autoContrast", autoContrast); textMode = a.optString("textMode", textMode)
                    layout = a.optString("layout", layout); density = a.optString("density", density)
                    haptics = a.optBoolean("haptics", haptics); favicons = a.optBoolean("favicons", favicons)
                    presets = a.optString("presets", presets); language = a.optString("language", language)
                    context.getSharedPreferences("linkmind", 0).edit().putString("language", language).apply()
                }
                backupStatus = t("恢复完成，现有收藏已保留并合并。", "Restored. Existing bookmarks were retained and merged.")
            } catch (_: Exception) { backupStatus = t("恢复失败，请确认备份完整。", "Restore failed. Check backup integrity.") }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            try {
                val decoded = withContext(Dispatchers.IO) {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                    var sample = 1
                    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 2048) sample *= 2
                    val options = BitmapFactory.Options().apply { inSampleSize = sample }
                    val b = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                        ?: error("Invalid image")
                    imageFile.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) }
                    b.asImageBitmap()
                }
                bitmap = decoded
            } catch (_: Exception) { status = t("图片读取失败", "Image could not be loaded") }
        }
    }
    LaunchedEffect(mode, imageMode, hex, opacity, blur, autoContrast, scrim, textMode, layout, density, haptics, favicons, presets) {
        prefs.edit().putString("mode", mode).putString("imageMode", imageMode).putString("hex", hex)
            .putFloat("opacity", opacity).putFloat("blur", blur).putFloat("scrim", scrim).putBoolean("autoContrast", autoContrast).putString("textMode", textMode).putString("layout", layout).putString("density", density).putBoolean("haptics", haptics).putBoolean("favicons", favicons).putString("presets", presets).apply()
    }
    val systemDark = isSystemInDarkTheme()
    val imageDark = remember(bitmap) { isDarkImage(bitmap) }
    val dark = when {
        textMode == "white" -> true
        textMode == "black" -> false
        autoContrast && imageMode == "full" && imageDark != null -> imageDark
        else -> mode == "dark" || (mode == "system" && systemDark)
    }
    val rawAccent = runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Color(0xFF4263EB))
    val accent by animateColorAsState(rawAccent, label = "accent")
    val baseScheme = if (dark) darkColorScheme() else lightColorScheme()
    // Keep the user's exact RGB hue on surfaces and buttons; only foreground text adapts.
    val surface by animateColorAsState(baseScheme.surface, label = "surface")
    val scheme = baseScheme.copy(primary = accent, onPrimary = readableOn(accent),
        primaryContainer = accent, onPrimaryContainer = readableOn(accent), surface = surface,
        secondaryContainer = accent.copy(alpha = 0.18f), onSecondaryContainer = baseScheme.onSurface)
    val readableAccent = if (dark && accent.luminance() < 0.30f) baseScheme.onSurface
        else if (!dark && accent.luminance() > 0.18f) baseScheme.onSurface else accent
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(LocalContentColor provides scheme.onBackground) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Crossfade(targetState = if (imageMode == "full") bitmap else null, label = "background") { bg ->
            if (bg != null) {
                Image(bg, null, Modifier.fillMaxSize().blur(blur.dp), contentScale = ContentScale.Crop)
                Box(Modifier.fillMaxSize().background((if (dark) Color.Black else Color.White).copy(alpha = scrim)))
            }
        }
        AnimatedContent(targetState = showSettings, label = "navigation", transitionSpec = {
            val direction = if (targetState) 1 else -1
            (slideInHorizontally(tween(260)) { it * direction / 3 } + fadeIn(tween(220))) togetherWith
                (slideOutHorizontally(tween(260)) { -it * direction / 3 } + fadeOut(tween(180)))
        }) { inSettings ->
        if (!inSettings) Scaffold(containerColor = Color.Transparent, snackbarHost = { SnackbarHost(snackbar) },
            floatingActionButton = {
                if (layout == "A") ExtendedFloatingActionButton(onClick = { feedback(); showAddDialog = true },
                    icon = { Icon(Icons.Default.Add, null) }, text = { Text(t("添加网址", "Add URL")) })
            }, topBar = {
            TopAppBar(
                title = { Text("LinkMind", style = MaterialTheme.typography.headlineSmall) },
                actions = {
                    IconButton(onClick = { showSettings = true }, modifier = Modifier.pressBounce()) {
                        Icon(Icons.Default.Settings, contentDescription = t("设置", "Settings"))
                    }

                }
            )
        }) { padding ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(top = 8.dp, bottom = 96.dp)
            ) {
                item {
                    AnimatedVisibility(imageMode == "cover" && bitmap != null) {
                        Crossfade(bitmap, label = "cover") { cover ->
                            if (cover != null) Image(cover, null, Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(16.dp)).blur(blur.dp), contentScale = ContentScale.Crop)
                        }
                    }
                }
                item {
                    if (layout == "B") {
                        Surface(shape = RoundedCornerShape(24.dp), color = accent, contentColor = readableOn(accent)) {
                            Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(t("资源库", "Library"), style = MaterialTheme.typography.labelLarge)
                                Text(links.size.toString(), style = MaterialTheme.typography.displayMedium)
                                Text(t("个收藏 · ${categories.size} 个分类", "bookmarks · ${categories.size} categories"))
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        IconButton(onClick = { feedback(); showAddDialog = true }) { Icon(Icons.Default.Link, t("添加网址", "Add URL")) }
                                        Text(t("添加", "Add"), style = MaterialTheme.typography.labelMedium)
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        IconButton(onClick = { feedback(); showCategoryEditor = true }) { Icon(Icons.Default.Folder, t("分类管理", "Categories")) }
                                        Text(t("分类", "Tags"), style = MaterialTheme.typography.labelMedium)
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        IconButton(onClick = { bookmarkPicker.launch(arrayOf("text/html", "text/*", "application/octet-stream")) }) { Icon(Icons.Default.FileUpload, t("导入", "Import")) }
                                        Text(t("导入", "Import"), style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                    } else {
                        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(t("我的收藏", "My bookmarks"), style = MaterialTheme.typography.headlineLarge)
                            Text(t("${links.size} 个网址 · ${categories.size} 个分类", "${links.size} bookmarks · ${categories.size} categories"),
                                style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    if (importStatus.isNotBlank()) Text(importStatus, style = MaterialTheme.typography.bodySmall)
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (!showAddDialog && status.isNotBlank() && !status.startsWith("添加网址，")) Text(status, style = MaterialTheme.typography.bodySmall)
                }
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(t("收藏分类", "Collections"), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                        TextButton(onClick = { feedback(); showCategoryEditor = true }) {
                            Icon(Icons.Default.Add, null); Text(t("管理分类", "Manage"))
                        }
                    }
                }
                item {
                    OutlinedTextField(searchText, { searchText = it }, modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface, RoundedCornerShape(4.dp)),
                        label = { Text(t("搜索收藏", "Search bookmarks")) }, leadingIcon = { Icon(Icons.Default.Search, null) }, singleLine = true)
                }
                item {
                    FlowRow(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)).padding(8.dp).animateContentSize(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (listOf("全部") + categories.map { it.name } + listOf("未分类")).distinct().forEach { name ->
                            FilterChip(selected = selectedCategory == name, onClick = { selectedCategory = name; feedback() }, modifier = Modifier.pressBounce(), label = {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    val category = categories.find { it.name == name }
                                    category?.color?.takeIf { Regex("#[0-9a-fA-F]{6}").matches(it) }?.let { shade ->
                                        Box(Modifier.size(10.dp).clip(RoundedCornerShape(5.dp)).background(Color(android.graphics.Color.parseColor(shade))))
                                    }
                                    Text(if (name == "全部") t("全部", "All") else listOf(category?.symbol.orEmpty(), name).filter { it.isNotBlank() }.joinToString(" "))
                                }
                            })
                        }
                    }
                }
                val shown = links.filter {
                    (selectedCategory == "全部" || selectedCategory in it.categories) &&
                        ("${it.title} ${it.url} ${it.description}".contains(searchText, true))
                }
                if (shown.isEmpty()) item {
                    Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Default.Bookmarks, null, Modifier.size(52.dp), tint = readableAccent)
                        Text(if (links.isEmpty()) t("收藏从这里开始", "Your collection starts here") else t("没有匹配的收藏", "No matching bookmarks"), style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = { if (links.isEmpty()) showAddDialog = true else { searchText = ""; selectedCategory = "全部" } }) { Text(if (links.isEmpty()) t("添加第一个网址", "Add your first URL") else t("清除筛选", "Clear filters")) }
                    }
                }
                items(shown, key = { it.url }) { link ->
                    Card(modifier = Modifier.animateItem().fillMaxWidth().combinedClickable(onClick = { showingScores = if (link.url in showingScores) showingScores - link.url else showingScores + link.url }, onLongClick = { feedback(); menuLink = link }), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = opacity.coerceIn(0f, 1f)), contentColor = MaterialTheme.colorScheme.onSurfaceVariant)) {
                        Column(Modifier.padding(if (density == "compact") 10.dp else 16.dp), verticalArrangement = Arrangement.spacedBy(if (density == "compact") 4.dp else 8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (favicons) WebsiteIcon(link.url)
                                Text(link.title, style = MaterialTheme.typography.titleMedium, maxLines = if (density == "compact") 1 else 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                IconButton(onClick = { menuLink = link }) { Icon(Icons.Default.MoreVert, t("更多", "More")) }
                            }
                            Text(link.url, style = MaterialTheme.typography.bodySmall, color = readableAccent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (link.description.isNotBlank() && density != "compact") Text(link.description, style = MaterialTheme.typography.bodySmall, maxLines = if (density == "detail") 8 else 2)
                            val scores = matches(link.title, link.description, link.url, categories)
                            if (density != "compact") TextButton(onClick = { showingScores = if (link.url in showingScores) showingScores - link.url else showingScores + link.url }) {
                                Text(t("匹配依据 · ${scores.size} 类", "Matches · ${scores.size} categories"))
                            }
                            AnimatedVisibility(density == "detail" || link.url in showingScores) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(t("仅展示自动匹配，不改变手动分类", "Automatic matches do not change manual tags"), style = MaterialTheme.typography.labelSmall)
                                    if (scores.isEmpty()) Text(t("无匹配", "No match"))
                                    scores.forEach { m -> Text("${m.name}: ${m.score} · ${m.reasons.joinToString("; ")}", style = MaterialTheme.typography.bodySmall) }
                                }
                            }
                            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                link.categories.forEach { tag ->
                                    AssistChip(onClick = { selectedCategory = tag }, label = { Text(tag) })
                                }
                                Spacer(Modifier.width(8.dp))
                                IconButton(onClick = {
                                    editingLink = link; editLinkCategories.clear(); editLinkCategories.addAll(link.categories.filter { it != "未分类" })
                                }) { Icon(Icons.Default.Edit, contentDescription = t("编辑分类", "Edit categories")) }
                                IconButton(onClick = {
                                    context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(link.url)))
                                }) { Icon(Icons.Default.OpenInBrowser, contentDescription = t("打开网页", "Open URL")) }
                                IconButton(onClick = { removeLink(link) }) {
                                    Icon(Icons.Default.Delete, contentDescription = t("删除网址", "Delete URL"))
                                }
                            }
                        }
                    }
                }
                item { Text(t("当前收藏 ${links.size} 个 · 分类 ${categories.size} 个", "${links.size} bookmarks · ${categories.size} categories"), style = MaterialTheme.typography.labelSmall, modifier = Modifier.background(MaterialTheme.colorScheme.surface.copy(alpha = 0.92f), RoundedCornerShape(8.dp)).padding(8.dp)) }
            }
        }

        else Scaffold(topBar = {
            TopAppBar(title = { Text(t("设置", "Settings")) }, navigationIcon = {
                IconButton(onClick = { showSettings = false }) { Icon(Icons.Default.ArrowBack, t("返回", "Back")) }
            })
        }) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(t("界面布局", "Home layout"), style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(layout == "A", { feedback(); layout = "A" }, { Text(t("A · 极简", "A · Minimal")) })
                    FilterChip(layout == "B", { feedback(); layout = "B" }, { Text(t("B · 科技", "B · Modern")) })
                }
                Text(t("卡片样式", "Card style"), style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("compact" to t("紧凑", "Compact"), "standard" to t("标准", "Standard"), "detail" to t("详细", "Detailed")).forEach { (v, label) ->
                        FilterChip(density == v, { density = v }, { Text(label) })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(t("触觉反馈", "Haptic feedback"), modifier = Modifier.weight(1f)); Switch(haptics, { haptics = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(t("网站图标（访问网站域名）", "Website icons (connect to site)"), modifier = Modifier.weight(1f)); Switch(favicons, { favicons = it })
                }
                OutlinedButton(onClick = { appearance = true }, modifier = Modifier.fillMaxWidth().pressBounce()) { Text(t("主题与外观", "Theme & appearance")) }
                OutlinedButton(onClick = {
                    language = if (en) "zh" else "en"
                    context.getSharedPreferences("linkmind", 0).edit().putString("language", language).apply()
                }, modifier = Modifier.fillMaxWidth().pressBounce()) { Text(t("语言：简体中文", "Language: English")) }
                HorizontalDivider()
                Text(t("数据备份与恢复", "Backup & restore"), style = MaterialTheme.typography.titleMedium)
                OutlinedButton(onClick = { exportBackup.launch("LinkMind-backup.json") }, modifier = Modifier.fillMaxWidth()) { Text(t("导出备份（JSON）", "Export backup (JSON)")) }
                OutlinedButton(onClick = { importBackup.launch(arrayOf("application/json", "text/*", "application/octet-stream")) }, modifier = Modifier.fillMaxWidth()) { Text(t("导入并合并备份", "Import and merge backup")) }
                Text(t("备份包含私人网址、分类、主题及背景图片，请妥善保管。", "Backups include private URLs, categories, themes and background images. Keep them private."), style = MaterialTheme.typography.bodySmall)
                if (backupStatus.isNotBlank()) Text(backupStatus, style = MaterialTheme.typography.bodySmall)
                HorizontalDivider()
                TextButton(onClick = { instructions = !instructions }, modifier = Modifier.fillMaxWidth()) { Text(t("使用说明", "User guide")) }
                AnimatedVisibility(instructions) {
                    Text(t("输入网址并分析；或导入浏览器 HTML 收藏夹。新建分类后输入关键词，点击星星设定 1、3、5 分权重。网址可同时属于多个分类。可搜索、手动编辑分类或删除收藏。外观设置支持背景、主题及透明度。数据保存在本机。",
                        "Enter a URL to analyze it, or import browser HTML bookmarks. Create categories and tap keyword stars for weights of 1, 3 or 5. A bookmark may have multiple categories. Search, edit categories or delete bookmarks. Appearance supports images, themes and opacity. Data is stored locally."))
                }
                HorizontalDivider()
                Text(t("开发者", "Developers"), style = MaterialTheme.typography.labelLarge)
                Text("LoneRanger_X & ChatGPT")
                Text(t("版本号", "Version"), style = MaterialTheme.typography.labelLarge)
                Text("V1.7 · Refinement — 精雕细琢")
                OutlinedButton(onClick = { showHistory = true }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.History, null); Spacer(Modifier.width(8.dp)); Text(t("开发历程", "Development history"))
                }
            }
        }
        }
        }
        pendingBackup?.let { data ->
            AlertDialog(onDismissRequest = { pendingBackup = null }, title = { Text(t("恢复备份？", "Restore backup?")) },
                text = { Text(t("将合并网址和分类，不删除现有收藏，并应用备份中的外观。", "Merge links and categories without deleting existing bookmarks, and apply the backed-up appearance.")) },
                confirmButton = { TextButton(onClick = { pendingBackup = null; restoreBackup(data) }) { Text(t("恢复", "Restore")) } },
                dismissButton = { TextButton(onClick = { pendingBackup = null }) { Text(t("取消", "Cancel")) } })
        }
        if (showAddDialog) AlertDialog(onDismissRequest = { showAddDialog = false },
            title = { Text(t("添加网址", "Add URL")) },
            text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(urlText, { urlText = it }, modifier = Modifier.fillMaxWidth(),
                        label = { Text(t("输入网址", "Enter URL")) }, placeholder = { Text("https://example.com") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), singleLine = true)
                    Button(onClick = { val raw = urlText; urlText = ""; showAddDialog = false; addOne(raw) },
                        enabled = !busy && urlText.isNotBlank(), modifier = Modifier.fillMaxWidth().pressBounce()) {
                        if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        else Text(t("分析并添加网址", "Analyze & Add URL"))
                    }
                    Text(t("自动读取网页并进行关键词分类", "Read page details and match keywords"), style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(onClick = { showAddDialog = false; bookmarkPicker.launch(arrayOf("text/html", "text/*", "application/octet-stream")) },
                        modifier = Modifier.fillMaxWidth().pressBounce()) { Text(t("导入浏览器收藏夹（HTML 文件）", "Import browser bookmarks (HTML)")) }
                    if (importStatus.isNotBlank()) Text(importStatus, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { showBatchInput = !showBatchInput }, modifier = Modifier.pressBounce()) {
                        Text(if (showBatchInput) t("收起批量导入", "Hide batch import") else t("批量导入多个网址", "Batch import URLs"))
                    }
                    AnimatedVisibility(showBatchInput) {
                        Column {
                        OutlinedTextField(batchText, { batchText = it }, modifier = Modifier.fillMaxWidth(), minLines = 3,
                            label = { Text(t("每行输入一个网址", "One URL per line")) })
                        Button(onClick = {
                            val batch = batchText.lines().map { it.trim() }.filter { it.isNotBlank() }.distinct()
                            batchText = ""; showBatchInput = false; showAddDialog = false
                            scope.launch {
                                busy = true
                                var added = 0; var fallback = 0
                                try {
                                    for (candidate in batch) {
                                        val normalized = if (candidate.startsWith("http://") || candidate.startsWith("https://")) candidate else "https://$candidate"
                                        if (links.any { it.url.equals(normalized, true) }) continue
                                        status = t("正在导入 $normalized", "Importing $normalized")
                                        val page = runCatching { inspectPage(candidate) }.getOrNull()
                                        val title = page?.second ?: normalized
                                        val desc = page?.third ?: ""
                                        if (page == null) fallback++
                                        val url = page?.first ?: normalized
                                        if (links.none { it.url.equals(url, true) }) {
                                            updateLinks(listOf(SavedLink(url, title, desc, classify(title, desc, url, categories))) + links); added++
                                        }
                                    }
                                    status = t("已导入 $added 个网址，其中 $fallback 个读取失败，已保留网址。", "Imported $added URLs; $fallback could not be read and were kept as URLs.")
                                } finally { busy = false }
                            }
                        }, enabled = !busy && batchText.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                            Text(t("逐个分析并导入", "Analyze and import one by one"))
                        }
                        }
                    }

                TextButton(onClick = {
                    manualUrl = urlText; manualTitle = ""; manualDescription = ""; manualCategories.clear()
                    showAddDialog = false; showManualDialog = true
                }) { Text(t("手动添加", "Add manually")) }
            } }, confirmButton = { TextButton(onClick = { showAddDialog = false }) { Text(t("关闭", "Close")) } })
        if (showCategoryEditor) Dialog(onDismissRequest = { showCategoryEditor = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxWidth(0.94f).fillMaxHeight(0.83f), shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.surface, tonalElevation = 6.dp) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(t("分类管理", "Manage categories"), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                        TextButton(onClick = { showCategoryEditor = false }) { Text(t("完成", "Done")) }
                    }
                    HorizontalDivider()
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(categoryName, { categoryName = it }, label = { Text(t("分类名称", "Category name")) }, modifier = Modifier.fillMaxWidth())
                                Text(t("分类图标", "Category icon"), style = MaterialTheme.typography.labelLarge)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    listOf("", "📚", "🎨", "💻", "🎵", "🏀", "🎮", "🌐", "🧠", "⭐", "📁").forEach { symbol ->
                                        FilterChip(categorySymbol == symbol, { categorySymbol = symbol }, { Text(symbol.ifBlank { t("无", "None") }) })
                                    }
                                }
                                Text(t("分类颜色", "Category color"), style = MaterialTheme.typography.labelLarge)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf("", "#E53935", "#F57C00", "#FBC02D", "#008577", "#0097A7", "#4263EB", "#D81B60", "#8754A1").forEach { shade ->
                                        FilterChip(categoryColor == shade, { categoryColor = shade }, { 
                                            if (shade.isBlank()) Text(t("默认", "Default")) else Box(Modifier.size(18.dp).clip(RoundedCornerShape(9.dp)).background(Color(android.graphics.Color.parseColor(shade))))
                                        })
                                    }
                                }
                                Text(t("关键词 · 点击星星设置权重", "Keywords · tap stars to set weight"), style = MaterialTheme.typography.labelLarge)
                                keywordRows.forEachIndexed { index, entry ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        (1..3).forEach { stars ->
                                            IconButton(onClick = { if (index in keywordRows.indices) keywordRows[index] = keywordRows[index].first to stars }, modifier = Modifier.size(36.dp)) {
                                                Icon(if (stars <= entry.second) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                                    contentDescription = t("$stars 星", "$stars stars"),
                                                    tint = if (stars <= entry.second) Color(0xFFE5A619) else MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                        OutlinedTextField(entry.first, { if (index in keywordRows.indices) keywordRows[index] = it to keywordRows[index].second },
                                            modifier = Modifier.weight(1f), singleLine = true,
                                            label = { Text(t("关键词", "Keyword")) })
                                        IconButton(onClick = {
                                            keywordRows.removeAt(index)
                                            if (keywordRows.isEmpty()) keywordRows.add("" to 0)
                                        }) { Icon(Icons.Default.Delete, contentDescription = t("移除关键词", "Remove keyword")) }
                                    }
                                }
                                TextButton(onClick = { keywordRows.add("" to 0) }) {
                                    Icon(Icons.Default.Add, null); Text(t("添加关键词", "Add keyword"))
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = {
                                        val name = categoryName.trim()
                                        if (name.isNotBlank() && name !in listOf("全部", "未分类") && categories.none { it.name == name && it.name != editingOriginalName }) {
                                            val keys = keywordRows.mapNotNull { (word, stars) ->
                                                word.trim().replace("|", " ").takeIf { it.isNotBlank() }?.let { "★".repeat(stars.coerceAtLeast(1)) + it }
                                            }
                                            val old = editingOriginalName
                                            val revised = categories.filterNot { it.name == old || it.name == name } + Category(name, keys, categorySymbol, categoryColor)
                                            updateCategories(revised)
                                            if (old != null && old != name) updateLinks(links.map { l ->
                                                l.copy(categories = l.categories.map { if (it == old) name else it }.distinct())
                                            })
                                            categoryName = ""; categorySymbol = ""; categoryColor = ""; keywordRows.clear(); keywordRows.add("" to 0); editingOriginalName = null
                                        }
                                    }) { Text(if (editingOriginalName == null) t("添加分类", "Add category") else t("保存修改", "Save changes")) }
                                    if (editingOriginalName != null) OutlinedButton(onClick = {
                                        categoryName = ""; categorySymbol = ""; categoryColor = ""; keywordRows.clear(); keywordRows.add("" to 0); editingOriginalName = null
                                    }) { Text(t("取消编辑", "Cancel")) }
                                }
                                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                                Text(t("已有分类", "Existing categories"), style = MaterialTheme.typography.titleMedium)
                                categories.forEach { c ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(listOf(c.symbol, c.name).filter { it.isNotBlank() }.joinToString(" "), style = MaterialTheme.typography.titleSmall)
                                            Text(c.keywords.joinToString("、") { raw -> val (word, stars) = keyword(raw); "${"★".repeat(stars)}$word" }.ifBlank { t("暂无关键词", "No keywords") },
                                                style = MaterialTheme.typography.bodySmall)
                                        }
                                        IconButton(onClick = {
                                            editingOriginalName = c.name; categoryName = c.name; categorySymbol = c.symbol; categoryColor = c.color
                                            keywordRows.clear()
                                            keywordRows.addAll(c.keywords.map { raw -> val (word, stars) = keyword(raw); word to stars })
                                            if (keywordRows.isEmpty()) keywordRows.add("" to 0)
                                        }) { Icon(Icons.Default.Edit, contentDescription = t("编辑", "Edit")) }
                                        IconButton(onClick = {
                                            updateCategories(categories.filterNot { it.name == c.name })
                                            updateLinks(links.map { l ->
                                                val remaining = l.categories.filterNot { it == c.name }
                                                l.copy(categories = remaining.ifEmpty { listOf("未分类") })
                                            })
                                            if (selectedCategory == c.name) selectedCategory = "全部"
                                        }) { Icon(Icons.Default.Delete, contentDescription = t("删除", "Delete")) }
                                    }
                                }

                    }
                }
            }
        }
        if (showHistory) AlertDialog(onDismissRequest = { showHistory = false }, title = { Text(t("开发历程", "Development history")) },
            text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("LinkMind · LoneRanger_X & ChatGPT", style = MaterialTheme.typography.titleMedium)
                Text(t("始于 2026年12月22日", "Started December 22, 2026"))
                listOf(
                    "V1.0" to t("从想法到现实：网址收藏与关键词分类", "From idea to reality: bookmarks and keyword classification"),
                    "V1.3" to t("多维分类：一个网址归入多个分类", "Multidimensional categories"),
                    "V1.4" to t("功能完善：双语与分类管理", "Bilingual interface and category management"),
                    "V1.5" to t("个性化探索：星级权重与背景主题", "Weighted stars and appearance"),
                    "V1.6" to t("正式启程：首个正式版本，原创图标与设置", "First official version: icon and settings"),
                    "V1.7 · Refinement" to t("精雕细琢：双布局、流畅交互与使用细节", "Refined layouts, transitions and details")
                ).forEach { (v, description) ->
                    Text(v, color = readableAccent, style = MaterialTheme.typography.titleMedium)
                    Text(description, style = MaterialTheme.typography.bodyMedium)
                    HorizontalDivider()
                }
                Text(t("从整理一个链接开始，让信息变得井然有序。", "Start with one link; make information organized."))
            } }, confirmButton = { TextButton(onClick = { showHistory = false }) { Text(t("完成", "Done")) } })
        if (appearance) AlertDialog(onDismissRequest = { appearance = false }, title = { Text(t("外观设置", "Appearance")) }, text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(t("主题模式", "Theme mode"))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf("system" to t("系统", "System"), "light" to t("浅色", "Light"), "dark" to t("深色", "Dark")).forEach { (v, label) -> FilterChip(mode == v, { mode = v }, { Text(label) }) } }
                Text(t("主题预设", "Presets"))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("#E53935" to t("红", "Red"), "#F57C00" to t("橙", "Orange"), "#FBC02D" to t("黄", "Yellow"),
                        "#008577" to t("绿", "Green"), "#0097A7" to t("青", "Cyan"), "#4263EB" to t("蓝", "Blue"),
                        "#D81B60" to t("粉", "Pink"), "#8754A1" to t("紫", "Purple")).forEach { (v, label) ->
                        FilterChip(hex.equals(v, true), { hex = v }, { Text(label) }, leadingIcon = {
                            Box(Modifier.size(16.dp).clip(RoundedCornerShape(8.dp)).background(Color(android.graphics.Color.parseColor(v))))
                        })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(autoContrast, { autoContrast = it }); Spacer(Modifier.width(8.dp))
                    Text(t("自动文字适配 · ${if (autoContrast) "已开启" else "已关闭"}", "Auto text contrast · ${if (autoContrast) "On" else "Off"}"))
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("auto" to t("自动文字", "Auto text"), "white" to t("白字", "White text"), "black" to t("黑字", "Black text")).forEach { (v, label) ->
                        FilterChip(textMode == v, { textMode = v }, { Text(label) })
                    }
                }
                Text(t("背景遮罩", "Background overlay") + " ${(scrim * 100).toInt()}%")
                Slider(scrim, { scrim = it }, valueRange = 0f..0.85f)
                OutlinedTextField(hex, { hex = it }, label = { Text(t("主题颜色 #RRGGBB", "Theme color #RRGGBB")) }, singleLine = true, isError = !Regex("#[0-9a-fA-F]{6}").matches(hex))
                Text(t("自定义取色", "Custom color"), style = MaterialTheme.typography.labelLarge)
                HsvPicker(hex, { hex = it }, en)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { FilterChip(imageMode == "full", { imageMode = "full" }, { Text(t("全屏背景", "Full background")) }); FilterChip(imageMode == "cover", { imageMode = "cover" }, { Text(t("顶部封面", "Top cover")) }) }
                Button(onClick = { picker.launch(arrayOf("image/*")) }) { Text(t("选择图片", "Choose image")) }
                TextButton(onClick = { imageFile.delete(); bitmap = null }) { Text(t("移除图片", "Remove image")) }
                Text(t("卡片不透明度", "Card opacity") + " ${(opacity * 100).toInt()}%")
                Slider(opacity, { opacity = it }, valueRange = 0f..1f)
                Box(Modifier.fillMaxWidth().height(92.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.background)) {
                    bitmap?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                    Surface(Modifier.padding(8.dp).fillMaxSize(), shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = opacity), contentColor = MaterialTheme.colorScheme.onSurfaceVariant) {
                        Column(Modifier.padding(12.dp)) {
                            Text(t("实时卡片预览", "Live card preview"), style = MaterialTheme.typography.titleSmall)
                            Text(t("透明度 ${(opacity * 100).toInt()}%", "Opacity ${(opacity * 100).toInt()}%"))
                        }
                    }
                }
                Text(t("背景模糊", "Background blur") + " ${blur.toInt()} dp")
                Slider(blur, { blur = it }, valueRange = 0f..30f)
                HorizontalDivider()
                Text(t("我的主题方案", "My theme presets"), style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(presetName, { presetName = it }, label = { Text(t("方案名称", "Preset name")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Button(onClick = {
                    val obj = runCatching { JSONObject(presets) }.getOrDefault(JSONObject())
                    obj.put(presetName.trim(), JSONObject().put("mode", mode).put("hex", hex).put("opacity", opacity)
                        .put("blur", blur).put("scrim", scrim).put("textMode", textMode).put("autoContrast", autoContrast)
                        .put("imageMode", imageMode).put("layout", layout).put("density", density))
                    presets = obj.toString(); presetName = ""
                }, enabled = presetName.isNotBlank()) { Text(t("保存当前方案", "Save current preset")) }
                val presetObject = remember(presets) { runCatching { JSONObject(presets) }.getOrDefault(JSONObject()) }
                presetObject.keys().asSequence().toList().forEach { name ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = {
                            val profile = presetObject.optJSONObject(name) ?: return@TextButton
                            mode = profile.optString("mode", mode); hex = profile.optString("hex", hex)
                            opacity = profile.optDouble("opacity", opacity.toDouble()).toFloat().coerceIn(0f, 1f)
                            blur = profile.optDouble("blur", blur.toDouble()).toFloat().coerceIn(0f, 30f)
                            scrim = profile.optDouble("scrim", scrim.toDouble()).toFloat().coerceIn(0f, .85f)
                            textMode = profile.optString("textMode", textMode); autoContrast = profile.optBoolean("autoContrast", autoContrast)
                            imageMode = profile.optString("imageMode", imageMode); layout = profile.optString("layout", layout); density = profile.optString("density", density)
                        }, modifier = Modifier.weight(1f)) { Text(name) }
                        IconButton(onClick = { val obj = JSONObject(presets); obj.remove(name); presets = obj.toString() }) { Icon(Icons.Default.Delete, t("删除方案", "Delete preset")) }
                    }
                }
                Text(t("方案保存配色和布局，背景图片独立管理。", "Presets save colors and layout; background image is managed separately."), style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = { mode = "system"; imageMode = "full"; hex = "#4263EB"; opacity = 0.95f; blur = 0f; scrim = 0.45f; textMode = "auto"; autoContrast = true; imageFile.delete(); bitmap = null }) { Text(t("恢复默认外观", "Reset appearance")) }
                if (android.os.Build.VERSION.SDK_INT < 31) Text(t("背景模糊需要 Android 12 或以上", "Blur requires Android 12 or later"))
            }
        }, confirmButton = { TextButton(onClick = { appearance = false }) { Text(t("完成", "Done")) } })
        menuLink?.let { link ->
            AlertDialog(onDismissRequest = { menuLink = null }, title = { Text(link.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                text = { Column {
                    TextButton(onClick = { menuLink = null; runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(link.url))) } }) { Text(t("打开网页", "Open URL")) }
                    TextButton(onClick = { (context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("URL", link.url)); menuLink = null }) { Text(t("复制网址", "Copy URL")) }
                    TextButton(onClick = { menuLink = null; editingLink = link; editLinkCategories.clear(); editLinkCategories.addAll(link.categories.filter { it != "未分类" }) }) { Text(t("编辑分类", "Edit categories")) }
                    TextButton(onClick = { menuLink = null; removeLink(link) }) { Text(t("删除收藏", "Delete bookmark")) }
                } }, confirmButton = { TextButton(onClick = { menuLink = null }) { Text(t("关闭", "Close")) } })
        }
        if (showManualDialog) {
            AlertDialog(
                onDismissRequest = { showManualDialog = false },
                title = { Text(t("手动添加网址", "Add URL manually")) },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(t("网页无法自动读取。请补充信息，也可以直接保留网址。", "The page could not be read. Add details or keep the URL as is."))
                        OutlinedTextField(manualUrl, { manualUrl = it }, label = { Text(t("网址", "URL")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(manualTitle, { manualTitle = it }, label = { Text(t("网页标题（可选）", "Title (optional)")) }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(manualDescription, { manualDescription = it }, label = { Text(t("备注 / 网页简介（可选）", "Notes / description (optional)")) }, minLines = 2, modifier = Modifier.fillMaxWidth())
                        Text(t("可同时选择多个分类", "Select multiple categories"))
                        categories.forEach { c ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(c.name in manualCategories, { checked -> if (checked) manualCategories.add(c.name) else manualCategories.remove(c.name) })
                                Text(c.name)
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val clean = manualUrl.trim()
                        if (clean.isNotBlank()) {
                            val normalized = if (clean.startsWith("http://") || clean.startsWith("https://")) clean else "https://$clean"
                            if (links.none { it.url.equals(normalized, true) }) {
                                updateLinks(listOf(SavedLink(normalized, manualTitle.trim().ifBlank { normalized }, manualDescription.trim(),
                                    manualCategories.toList().ifEmpty { listOf("未分类") })) + links)
                                status = t("手动保存成功。", "Saved manually.")
                            } else status = t("这个网址已经存在。", "This URL already exists.")
                            showManualDialog = false
                        }
                    }) { Text(t("保存", "Save")) }
                },
                dismissButton = { TextButton(onClick = { showManualDialog = false }) { Text(t("取消", "Cancel")) } }
            )
        }

        if (editingLink != null) {
            val target = editingLink!!
            AlertDialog(
                onDismissRequest = { editingLink = null },
                title = { Text(t("编辑网址分类", "Edit bookmark categories")) },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(target.title, style = MaterialTheme.typography.titleSmall)
                        categories.forEach { c ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(c.name in editLinkCategories, { checked ->
                                    if (checked) editLinkCategories.add(c.name) else editLinkCategories.remove(c.name)
                                })
                                Text(c.name)
                            }
                        }
                        Text(t("不选择分类时保存为未分类。", "If none are selected, it will be saved as Uncategorized."))
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        updateLinks(links.map { if (it.url == target.url) it.copy(categories = editLinkCategories.toList().ifEmpty { listOf("未分类") }) else it })
                        editingLink = null
                    }) { Text(t("保存", "Save")) }
                },
                dismissButton = { TextButton(onClick = { editingLink = null }) { Text(t("取消", "Cancel")) } }
            )
        }
    }
}
}

