package com.linkmind.app

import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.graphics.graphicsLayer
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.async
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.saveable.rememberSaveable
import android.content.Context
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import android.graphics.Bitmap
import androidx.core.view.WindowCompat
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.PushPin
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
import androidx.compose.ui.graphics.asAndroidBitmap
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
    val categories: List<String>, val addedAt: Long = System.currentTimeMillis(), val pinned: Boolean = false, val note:String="", val labels:List<String> = emptyList(), val trained:Boolean=false
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        @Suppress("DEPRECATION")
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        @Suppress("DEPRECATION")
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        val wall=lifecycleScope.async(Dispatchers.IO) {readPreview(applicationContext)}
        val data=lifecycleScope.async(Dispatchers.IO) {loadLinks(applicationContext).sortedByDescending {it.pinned} to loadCategories(applicationContext).toList()}
        setContent {
            val preview by produceState<ImageBitmap?>(null){ value=wall.await() }
            val library by produceState<Pair<List<SavedLink>,List<Category>>?>(null){ wall.await();value=data.await() }
            val startup=library
            if(startup!=null) LinkMindApp(startup,preview)
            else Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){
                preview?.let {Image(it,null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop)}
                Image(androidx.compose.ui.res.painterResource(R.drawable.launcher_art),null,Modifier.size(78.dp).clip(RoundedCornerShape(22.dp)))
            }
        }
    }
}

fun loadLinks(context: Context): MutableList<SavedLink> {
    val raw = context.getSharedPreferences("linkmind", Context.MODE_PRIVATE)
        .getString("links", "[]") ?: "[]"
    return unpackLinks(JSONArray(raw))
}
fun unpackLinks(arr:JSONArray):MutableList<SavedLink>{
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
    PinWidget.refresh(context,links)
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
private fun keyword(raw: String): Pair<String, Int> {
    val stars = raw.takeWhile { it == '★' || it == '*' }.length.coerceIn(1, 3)
    return raw.trimStart('★', '*').trim() to stars
}
data class Match(val name: String, val score: Int, val reasons: List<String>)
fun matches(title: String, desc: String, url: String, categories: List<Category>): List<Match> {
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
suspend fun inspectPage(input: String): Triple<String, String, String> = withContext(Dispatchers.IO) {
    val normalized = if (input.startsWith("http://") || input.startsWith("https://")) input else "https://$input"
    val doc = Jsoup.connect(normalized).userAgent("Mozilla/5.0 LinkMind/2.0").timeout(12000).followRedirects(true).get()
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
    val g=LocalGlass.current
    if(g.speed==0f)return this
    val scale=animateFloatAsState(if (pressed) 0.955f else 1f, spring(1f-g.bounce*.48f,520f*g.speed), label = "press")
    return this.graphicsLayer {scaleX=scale.value;scaleY=scale.value}.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            pressed = true
            try { waitForUpOrCancellation() } finally { pressed = false }
        }
    }
}

private fun readableOn(color: Color): Color =
    if (color.luminance() > 0.179f) Color.Black else Color.White

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun LinkMindApp(initial:Pair<List<SavedLink>,List<Category>>,preview:ImageBitmap?) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var links by remember { mutableStateOf(initial.first) }
    var categories by remember { mutableStateOf(initial.second) }
    var language by remember { mutableStateOf(context.getSharedPreferences("linkmind", 0).getString("language", "zh") ?: "zh") }
    val en = language == "en"
    fun t(zh: String, english: String) = if (en) english else zh

    val flow = remember { context.flowPrefs() }
    var glass by remember {mutableStateOf(runCatching{glassFrom(JSONObject(flow.getString("liquid","{}")!!))}.getOrDefault(Glass()))}
    LaunchedEffect(glass) {flow.edit().putString("liquid",glass.json().toString()).apply()}
    val low=remember { (context.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager).isLowRamDevice }
    val render=remember(glass,low){
        if(glass.quality==0)glass.copy(quality=if(low)3 else 2) else glass
    }
    var hub by rememberSaveable {mutableStateOf(false)}
    var manager by remember { mutableIntStateOf(-1) }
    var page by rememberSaveable {mutableIntStateOf(0)}
    var chooseBackup by remember {mutableStateOf(false)}
    var training by remember {mutableStateOf(true)}
    var study by remember {mutableStateOf(true)}
    var wordsVisible by remember {mutableStateOf(flow.getBoolean("wordCard",true))}
    var celebrate by remember {mutableStateOf(flow.getBoolean("celebrate",true))}
    var dots by remember {mutableStateOf(flow.getBoolean("dots",true))}
    var compactDots by remember {mutableStateOf(flow.getBoolean("compactDots",true))}
    var detailsLink by remember {mutableStateOf<SavedLink?>(null)}
    val health=siteChecks()
    val scroll=rememberLazyListState()
    val expandedFab by remember {derivedStateOf { !scroll.canScrollBackward || !scroll.lastScrolledForward }}
    LaunchedEffect(Unit){withContext(Dispatchers.IO){scheduleHealth(context)}}
    var learn by remember { mutableStateOf(flow.getBoolean("learn",true)) }
    var fast by remember { mutableStateOf(flow.getBoolean("fast",false)) }
    var stars by remember { mutableStateOf(flow.getBoolean("stars",true)) }
    var greet by remember { mutableStateOf(flow.getBoolean("greet",true)) }
    var success by remember { mutableStateOf(false) }
    var badge by remember { mutableIntStateOf(-1) }
    var high by remember { mutableIntStateOf(flow.getInt("high",links.size)) }
    var duplicate by remember { mutableStateOf<SavedLink?>(null) }
    var scan by remember { mutableStateOf(false) }
    var reset by remember { mutableStateOf(false) }
    val habits by remember(links,learn) { val snapshot=if(learn)links else emptyList();lazy { Habits(snapshot) } }
    val storePrefs = remember { context.getSharedPreferences("linkmind",0) }
    val saving=remember {java.util.concurrent.atomic.AtomicBoolean(false)}
    DisposableEffect(storePrefs) {
        val listener=android.content.SharedPreferences.OnSharedPreferenceChangeListener { _,key ->
            if(key=="links" && !saving.get()) links=loadLinks(context).toList()
            if(key=="categories") categories=loadCategories(context).toList()
        }
        storePrefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { storePrefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    var urlText by remember { mutableStateOf("") }
    var categoryName by remember { mutableStateOf("") }
    var categorySymbol by remember { mutableStateOf("") }
    var categoryColor by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var showAnniversary by remember { mutableStateOf(false) }
    var versionMessage by remember { mutableStateOf(false) }
    val easterPrefs = remember { context.getSharedPreferences("linkmind_easter", 0) }
    var versionTaps by remember { mutableIntStateOf(easterPrefs.getInt("version_taps", 0)) }
    var menuLink by remember { mutableStateOf<SavedLink?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val haptic = LocalHapticFeedback.current
    val keywordRows = remember { mutableStateListOf("" to 0) }
    var editingOriginalName by remember { mutableStateOf<String?>(null) }
    var searchText by remember { mutableStateOf("") }
    val focusSearch=remember {FocusRequester()}
    var showAllTags by remember {mutableStateOf(false)}
    val collapsed by remember {derivedStateOf {scroll.firstVisibleItemIndex>=3}}
    var searchActive by remember { mutableStateOf(false) }
    var recentTerms by remember { mutableStateOf(emptyList<String>()) }
    var recentVisits by remember { mutableStateOf(emptyList<String>()) }
    fun visit(link:SavedLink) {
        if(link.url.startsWith("https://",true)||link.url.startsWith("http://",true)) {
            runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,Uri.parse(link.url))) }.onSuccess {
                context.registerVisit(link)
                recentVisits=(listOf(link.url)+recentVisits).distinct().take(5)
                if(searchText.isNotBlank())recentTerms=(listOf(searchText.trim())+recentTerms).distinct().take(5)
            }
        }
    }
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

    var manualNote by remember { mutableStateOf("") }
    var manualTags by remember { mutableStateOf("") }
    fun updateLinks(newLinks: List<SavedLink>) {
        links = newLinks
        saving.set(true)
        try {saveLinks(context,newLinks)}finally{saving.set(false)}
    }
    fun updateCategories(newCategories: List<Category>) {
        categories = newCategories
        saveCategories(context, newCategories)
    }
    var pending by remember { mutableStateOf(emptyList<SavedLink>()) }
    fun review(items: List<SavedLink>) {
        pending = (pending + items).distinctBy { it.url.linkKey() }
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
                if (links.none { it.url.linkKey()==url.linkKey() }) {
                    if (matched == listOf("未分类") || habits.suggest(title,url,categories).keys.any { it !in matched }) {
                        status = ""
                        review(listOf(SavedLink(url, title, desc, matched)))
                        return@launch
                    }
                    updateLinks(listOf(SavedLink(url, title, desc, matched)) + links)
                    success=true
                    status = t("已添加并归入：", "Added to: ") + matched.joinToString(", ") { localized(it,en) }
                } else { duplicate=SavedLink(url,title,desc,matched);status="" }
            } catch (_: Exception) {
                manualUrl = if (candidate.startsWith("http")) candidate else "https://$candidate"
                manualNote="";manualTags=""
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
            busy = true
            try {
                val content = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        ?: throw IllegalStateException("Cannot read file")
                }
                val bookmarks = parseBookmarkHtml(content)
                val existing = links.toMutableList()
                val known = existing.mapTo(hashSetOf()) { it.url.linkKey() }
                var added = 0
                bookmarks.forEach { (url, title) ->
                    if (known.add(url.linkKey())) {
                        existing.add(0, SavedLink(url, title, "Imported from browser bookmarks", classify(title, "", url, categories)))
                        added++
                    }
                }
                val unresolved = existing.take(added).filter { l -> l.categories == listOf("未分类") || habits.suggest(l.title,l.url,categories).keys.any { it !in l.categories } }
                existing.removeAll(unresolved.toSet())
                added -= unresolved.size
                review(unresolved.reversed())
                updateLinks(existing)
                importStatus = t("识别到 ${bookmarks.size} 个网址，已自动归类 $added 个，重复网址已跳过。",
                    "Found ${bookmarks.size} URLs; auto-filed $added. Duplicates skipped.")
            } catch (_: Exception) {
                importStatus = t("导入失败：请选择 HTML 格式的书签文件。", "Import failed. Please select a bookmark HTML file.")
            } finally { busy = false }
        }
    }

    val prefs = remember { context.getSharedPreferences("appearance", 0) }
    var mode by remember { mutableStateOf(prefs.getString("mode", "system") ?: "system") }
    var imageMode by remember { mutableStateOf(prefs.getString("imageMode", "full") ?: "full") }
    var hex by remember { mutableStateOf(prefs.getString("hex", "#4263EB") ?: "#4263EB") }
    var opacity by remember { mutableFloatStateOf(prefs.getFloat("opacity", .35f)) }
    var blur by remember { mutableFloatStateOf(prefs.getFloat("blur", 0f)) }
    var appearance by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var instructions by remember { mutableStateOf(false) }
    var autoContrast by remember { mutableStateOf(prefs.getBoolean("autoContrast", true)) }
    var scrim by remember { mutableFloatStateOf(prefs.getFloat("scrim", 0.15f)) }
    var dialogOpacity by remember { mutableFloatStateOf(prefs.getFloat("dialogOpacity", 0.96f)) }
    var protection by remember { mutableStateOf(prefs.getString("protection", "both") ?: "both") }
    var outlineStrength by remember { mutableFloatStateOf(prefs.getFloat("outlineStrength", .75f)) }
    var localShade by remember { mutableFloatStateOf(prefs.getFloat("localShade", .28f)) }
    var rootSize by remember { mutableStateOf(IntSize.Zero) }
    val config = LocalConfiguration.current
    val fullRatio = if (rootSize.height > 0) rootSize.width.toFloat() / rootSize.height else config.screenWidthDp.toFloat() / config.screenHeightDp.coerceAtLeast(1)
    val coverRatio = (config.screenWidthDp - 32).coerceAtLeast(80).toFloat() / 180f
    val cropRatio = if (imageMode == "cover") coverRatio else fullRatio
    var cropSource by remember { mutableStateOf<Bitmap?>(null) }
    var cropNew by remember { mutableStateOf(false) }
    var cropSpec by remember { mutableStateOf(CropSpec(prefs.getFloat("cropZoom", 1f), prefs.getFloat("cropX", .5f), prefs.getFloat("cropY", .5f), prefs.getInt("cropRotation", 0))) }
    var textMode by remember { mutableStateOf(prefs.getString("textMode", "auto") ?: "auto") }
    var layout by remember { mutableStateOf(prefs.getString("layout", "A") ?: "A") }
    var density by remember { mutableStateOf(prefs.getString("density", "standard") ?: "standard") }
    var haptics by remember { mutableStateOf(prefs.getBoolean("haptics", true)) }
    var favicons by remember { mutableStateOf(prefs.getBoolean("favicons", true)) }
    var presets by remember { mutableStateOf(prefs.getString("presets", "{}") ?: "{}") }
    var presetName by remember { mutableStateOf("") }
    var backupStatus by remember { mutableStateOf("") }
    var withLinks by remember { mutableStateOf(true) }
    var withTheme by remember { mutableStateOf(true) }
    var withProgress by remember { mutableStateOf(true) }
    var auto by remember { mutableStateOf(flow.getBoolean("daily",false)) }
    var last by remember { mutableLongStateOf(flow.getLong("last",0L)) }
    var local by remember { mutableLongStateOf(flow.getLong("local",0L)) }
    var mergePolicy by remember {mutableIntStateOf(0)}
    var pendingBackup by remember { mutableStateOf<JSONObject?>(null) }
    fun feedback() { if (haptics) haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
    fun removeLink(link: SavedLink) {
        context.stash(listOf(link))
        val oldIndex = links.indexOfFirst { it.url == link.url }
        updateLinks(links.filterNot { it.url == link.url })
        feedback()
        scope.launch {
            val result = snackbar.showSnackbar(t("已删除收藏", "Bookmark removed"), t("撤销", "Undo"), duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed && links.none { it.url == link.url }) {
                context.erase(listOf(link))
                updateLinks(links.toMutableList().apply { add(oldIndex.coerceIn(0, size), link) })
            }
        }
    }
    var showingScores by remember { mutableStateOf(setOf<String>()) }
    BackHandler(showSettings) { if (showHistory) showHistory = false else if (appearance) appearance = false else if(page!=0)page=0 else showSettings = false }
    LaunchedEffect(status,busy){if(!busy && status.isNotEmpty()){kotlinx.coroutines.delay(2000);status=""}}
    LaunchedEffect(importStatus){if(importStatus.isNotBlank()){kotlinx.coroutines.delay(3000);importStatus=""}}
    LaunchedEffect(Unit){withContext(Dispatchers.IO){context.scanArt();context.binItems()}}
    LaunchedEffect(links.size,busy) {
        if(!flow.contains("high")) flow.edit().putInt("high",high).apply()
        if(!busy && links.size>high) {
            val reached=levels.indexOfLast { it<=links.size }
            if(reached>=0 && levels[reached]>high) if(celebrate)badge=reached
            high=links.size;flow.edit().putInt("high",high).apply()
        }
    }
    val imageFile = remember { File(context.filesDir, "background.jpg") }
    val originalFile = remember { File(context.filesDir, "background-original.jpg") }
    var bitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var initialWall by remember {mutableStateOf(true)}
    val wallpaper=bitmap ?: preview.takeIf {initialWall}
    LaunchedEffect(wallpaper){if(wallpaper!=null)android.util.Log.i("LinkMind","Wallpaper ready at "+android.os.SystemClock.elapsedRealtime())}
    LaunchedEffect(imageFile.path) {
        val loaded = withContext(Dispatchers.IO) {
            BitmapFactory.decodeFile(imageFile.path)?.also {
                it.prepareToDraw()
                if(!imageFile.previewFile(context).exists())imageFile.cachePreview(context,it)
            }?.asImageBitmap()
        }
        if (initialWall && bitmap == null && imageFile.exists()) bitmap = loaded
    }
    fun appearanceJson(): JSONObject = JSONObject().put("glass",glass.json()).put("mode", mode).put("imageMode", imageMode).put("hex", hex)
        .put("opacity", opacity).put("blur", blur).put("scrim", scrim).put("autoContrast", autoContrast)
        .put("textMode", textMode).put("layout", layout).put("density", density).put("haptics", haptics)
        .put("favicons", favicons).put("presets", presets).put("language", language).put("dialogOpacity", dialogOpacity).put("protection", protection).put("outlineStrength", outlineStrength).put("localShade", localShade).put("cropZoom", cropSpec.zoom).put("cropX", cropSpec.centerX).put("cropY", cropSpec.centerY).put("cropRotation", cropSpec.rotation)
    LaunchedEffect(auto,links,categories,busy) {
        if(auto && links.isNotEmpty() && !busy && System.currentTimeMillis()-local>=86400000L) {
            kotlinx.coroutines.delay(1200)
            val snapshot=links;val groups=categories;val level=high
            try {
                withContext(Dispatchers.IO){writeLocal(context,snapshot,groups,level)}
                local=System.currentTimeMillis();flow.edit().putLong("local",local).apply()
            } catch(_:java.lang.Exception){backupStatus=t("本地快照失败","Local snapshot failed")}
        }
    }
    fun dateLabel(time:Long)=if(time==0L)t("暂无","Never") else java.text.DateFormat.getDateTimeInstance().format(java.util.Date(time))
    val exportBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            try {
                val list=if(withLinks) (if(training)links else links.map {it.copy(trained=false)}) else emptyList()
                val groups=if(withLinks)categories else emptyList()
                val theme=if(withTheme) appearanceJson() else null
                val progress=withProgress;val includeStudy=study;val peak=high
                withContext(Dispatchers.IO) {
                    val data=packData(list,groups)
                    if(list.isNotEmpty()||groups.isNotEmpty())data.put("art",context.packArt(list,groups))
                    if(progress)data.put("high",peak)
                    if(includeStudy)data.put("study",context.studyBackup())
                    if(theme!=null) {
                        data.put("appearance",theme)
                    if (imageFile.exists()) data.put("background", android.util.Base64.encodeToString(imageFile.readBytes(), android.util.Base64.NO_WRAP))
                    if (originalFile.exists()) data.put("backgroundOriginal", android.util.Base64.encodeToString(originalFile.readBytes(), android.util.Base64.NO_WRAP))
                    }
                    val bytes=data.toString().toByteArray(Charsets.UTF_8)
                    require(bytes.size<=32000000)
                    context.contentResolver.openOutputStream(uri,"wt")?.use { it.write(bytes) } ?: error("Cannot write")
                }
                last=System.currentTimeMillis();flow.edit().putLong("last",last).apply()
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
                        require(it.optString("format") == "LinkMindBackup" && it.optInt("version") in 1..2)
                        require(it.getJSONArray("links").length() <= 100000 && it.getJSONArray("categories").length() <= 10000)
                    }
                }
                withLinks=data.getJSONArray("links").length()+data.getJSONArray("categories").length()>0
                withTheme=data.has("appearance")
                withProgress=data.has("high");study=data.has("study");training=true
                pendingBackup = data
            } catch (_: Exception) { backupStatus = t("无效或无法读取的 LinkMind 备份", "Invalid or unreadable LinkMind backup") }
        }
    }
    fun restoreBackup(data: JSONObject) {
        val policy=mergePolicy
        scope.launch {
            try {
                if(!withLinks) data.put("links",JSONArray()).put("categories",JSONArray())
                if(!training) data.getJSONArray("links").let { arr->for(i in 0 until arr.length())arr.getJSONObject(i).put("trained",false)}
                if(!withTheme) {data.remove("appearance");data.remove("background");data.remove("backgroundOriginal")}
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
                    SavedLink(url, o.getString("title"), o.optString("description"), List(tags.length()) { j -> tags.getString(j) }.ifEmpty { listOf("未分类") }, o.optLong("addedAt", System.currentTimeMillis()), o.optBoolean("pinned", false),o.optString("note"),o.readLabels(),o.optBoolean("trained"))
                }
                val decoded = withContext(Dispatchers.IO) {
                    if (data.has("background")) {
                        val bytes = android.util.Base64.decode(data.getString("background"), android.util.Base64.DEFAULT)
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                        require(bounds.outWidth in 1..2048 && bounds.outHeight in 1..2048)
                        val decodedImage = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: error("Invalid image")
                        imageFile.writeBytes(bytes);imageFile.cachePreview(context,decodedImage)
                        if (data.has("backgroundOriginal")) {
                            val orig = android.util.Base64.decode(data.getString("backgroundOriginal"), android.util.Base64.DEFAULT)
                            val ob = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                            BitmapFactory.decodeByteArray(orig, 0, orig.size, ob)
                            if (ob.outWidth in 1..4096 && ob.outHeight in 1..4096) originalFile.writeBytes(orig) else originalFile.delete()
                        } else originalFile.delete()
                        decodedImage.asImageBitmap()
                    } else null
                }
                if (decoded != null) {initialWall=false;bitmap = decoded}
                // Merge category keywords and bookmark tags; preserve existing metadata for duplicates.
                val mergedCategories = (categories + restoredCategories).groupBy { it.name }.map { (_, group) ->
                    group.first().copy(keywords = group.flatMap { it.keywords }.distinct())
                }
                val mergedLinks=links.toMutableList()
                val positions=links.mapIndexed { idx,l->l.url.linkKey() to idx }.toMap().toMutableMap()
                for (restored in restoredLinks) {
                    val k=restored.url.linkKey()
                    val idx=positions[k]
                    if(idx==null){positions[k]=mergedLinks.size;mergedLinks.add(restored)}
                    else mergedLinks[idx]=mergeOne(mergedLinks[idx],restored,policy)
                }
                if(withProgress||study) {
                    if(withProgress)high=maxOf(high,data.optInt("high",0).coerceIn(0,5000))
                    if(study)data.optJSONObject("study")?.let {context.studyRestore(it)}
                }
                if(withLinks) {
                    high=maxOf(high,mergedLinks.size)
                    updateCategories(mergedCategories); updateLinks(mergedLinks)
                    withContext(Dispatchers.IO){context.loadArt(data,restoredLinks,restoredCategories)}
                }
                flow.edit().putInt("high",high).apply()
                data.optJSONObject("appearance")?.let { a ->
                    a.optJSONObject("glass")?.let {glass=glassFrom(it)}
                    mode = a.optString("mode", mode); imageMode = a.optString("imageMode", imageMode)
                    hex = a.optString("hex", hex); opacity = a.optDouble("opacity", opacity.toDouble()).toFloat().coerceIn(0f, 1f)
                    blur = a.optDouble("blur", blur.toDouble()).toFloat().coerceIn(0f, 30f)
                    scrim = a.optDouble("scrim", scrim.toDouble()).toFloat().coerceIn(0f, .85f)
                    autoContrast = a.optBoolean("autoContrast", autoContrast); textMode = a.optString("textMode", textMode)
                    layout = a.optString("layout", layout); density = a.optString("density", density)
                    haptics = a.optBoolean("haptics", haptics); favicons = a.optBoolean("favicons", favicons)
                    presets = a.optString("presets", presets); language = a.optString("language", language)
                    dialogOpacity = a.optDouble("dialogOpacity", dialogOpacity.toDouble()).toFloat().coerceIn(.2f, 1f)
                    protection = a.optString("protection", protection); outlineStrength = a.optDouble("outlineStrength", outlineStrength.toDouble()).toFloat().coerceIn(0f, 1f)
                    localShade = a.optDouble("localShade", localShade.toDouble()).toFloat().coerceIn(0f, .8f)
                    cropSpec = CropSpec(a.optDouble("cropZoom", 1.0).toFloat().coerceIn(1f, 6f), a.optDouble("cropX", .5).toFloat().coerceIn(0f, 1f), a.optDouble("cropY", .5).toFloat().coerceIn(0f, 1f), a.optInt("cropRotation", 0))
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
                    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 4096) sample *= 2
                    val options = BitmapFactory.Options().apply { inSampleSize = sample }
                    val b = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                        ?: error("Invalid image")
                    b
                }
                cropNew = true
                cropSource = decoded
            } catch (_: Exception) { status = t("图片读取失败", "Image could not be loaded") }
        }
    }
    LaunchedEffect(mode, imageMode, hex, opacity, blur, autoContrast, scrim, textMode, layout, density, haptics, favicons, presets, dialogOpacity, protection, outlineStrength, localShade, cropSpec) {
        prefs.edit().putString("mode", mode).putString("imageMode", imageMode).putString("hex", hex)
            .putFloat("opacity", opacity).putFloat("blur", blur).putFloat("scrim", scrim).putBoolean("autoContrast", autoContrast).putString("textMode", textMode).putString("layout", layout).putString("density", density).putBoolean("haptics", haptics).putBoolean("favicons", favicons).putString("presets", presets).putFloat("dialogOpacity",dialogOpacity).putString("protection",protection).putFloat("outlineStrength",outlineStrength).putFloat("localShade",localShade).putFloat("cropZoom",cropSpec.zoom).putFloat("cropX",cropSpec.centerX).putFloat("cropY",cropSpec.centerY).putInt("cropRotation",cropSpec.rotation).apply()
    }
    val systemDark = isSystemInDarkTheme()
    val fullImage = imageMode == "full" && wallpaper != null
    val source = if (fullImage) wallpaper else null
    // The preview and final bitmap represent the same crop. A 40×40 sample grid
    // doesn't need a second full-screen contrast pass after the preview appears.
    val sampleSource=if(fullImage && initialWall && preview!=null)preview else source
    val frost=frostLayer(sampleSource,render)
    val samples by produceState<WallpaperSamples?>(null, sampleSource) {
        if(sampleSource==null)value=null
        if (sampleSource != null) value = withContext(Dispatchers.Default) {
            runCatching { WallpaperSamples(sampleSource) }.getOrNull()
        }
    }
    val imageDark = samples?.dark
    val dark = when {
        textMode == "white" -> true
        textMode == "black" -> false
        autoContrast && imageMode == "full" && imageDark != null -> imageDark
        else -> mode == "dark" || (mode == "system" && systemDark)
    }
    val rawAccent = runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Color(0xFF4263EB))
    val accent by animateColorAsState(rawAccent, label = "accent")
    val baseScheme = remember(dark){if (dark) darkColorScheme() else lightColorScheme()}
    // Keep the user's exact RGB hue on surfaces and buttons; only foreground text adapts.
    val surface by animateColorAsState(baseScheme.surface, label = "surface")
    val scheme = remember(baseScheme,accent,surface){baseScheme.copy(primary = accent, onPrimary = readableOn(accent),
        primaryContainer = accent, onPrimaryContainer = readableOn(accent), surface = surface,
        secondaryContainer = accent.copy(alpha = 0.18f), onSecondaryContainer = baseScheme.onSurface)}
    val readableAccent = if (dark && accent.luminance() < 0.30f) baseScheme.onSurface
        else if (!dark && accent.luminance() > 0.18f) baseScheme.onSurface else accent
    val overlay = (if (dark) Color.Black else Color.White).copy(alpha = scrim)
    val immersion = remember(samples,rootSize,overlay,autoContrast,textMode,protection,outlineStrength,localShade) {
        ImmersionStyle(samples,rootSize,overlay,autoContrast,textMode,protection,outlineStrength,localShade)
    }
    val topBackground = samples?.sample(androidx.compose.ui.geometry.Offset.Zero, IntSize(rootSize.width, (rootSize.height * .08f).toInt()), rootSize, overlay)
    val statusInk = if (!showSettings && topBackground != null) immersion.ink(topBackground, scheme.onBackground) else scheme.onBackground
    val activity = context as? androidx.activity.ComponentActivity
    SideEffect {
        activity?.window?.let { window ->
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = !hub && (statusInk == Color.Black || (statusInk != Color.White && statusInk.luminance() < .5f))
                isAppearanceLightNavigationBars = !dark && !hub
            }
        }
    }
    val results by produceState<List<SavedLink>>(initial.first,links,searchText,selectedCategory) {
        if(links===initial.first && searchText.isBlank() && selectedCategory=="全部"){
            value=links
            return@produceState
        }
        val data=links;val query=searchText;val filter=selectedCategory
        if(query.isNotEmpty()) kotlinx.coroutines.delay(90)
        value=withContext(Dispatchers.Default){ searchLinks(data,query,filter) }
    }
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(LocalContentColor provides scheme.onBackground, LocalImmersion provides immersion,LocalGlass provides render,LocalFrost provides if(render.quality==1)frost else null) {
        Box(Modifier.fillMaxSize().onSizeChanged { rootSize = it }.background(MaterialTheme.colorScheme.background)) {
        if(source!=null) {
            Image(source,null,Modifier.fillMaxSize().then(if(blur>0)Modifier.blur(blur.dp)else Modifier),contentScale=ContentScale.Crop)
            if(frost!=null && render.quality==2)Image(frost,null,Modifier.fillMaxSize(),alpha=glass.frost*.40f,contentScale=ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(overlay))
        }
        AnimatedContent(targetState = showSettings, label = "navigation", transitionSpec = {
            val direction = if (targetState) 1 else -1
            (slideInHorizontally(tween(glass.ms(260))) { it * direction / 3 } + fadeIn(tween(glass.ms(220)))) togetherWith
                (slideOutHorizontally(tween(glass.ms(260))) { -it * direction / 3 } + fadeOut(tween(glass.ms(180))))
        }) { inSettings ->
        if (!inSettings) Scaffold(containerColor = Color.Transparent, snackbarHost = { SnackbarHost(snackbar) },
            floatingActionButton = {
                if (!showAddDialog && (layout == "A" || (collapsed && glass.dynamic))) ImmersiveRegion(tint = accent.copy(alpha = opacity), radius = 16) {
                    TextButton(onClick = { feedback(); showAddDialog = true }, modifier = Modifier.padding(7.dp).pressBounce()) {
                        Icon(Icons.Default.Add, t("添加网址","Add URL")); androidx.compose.animation.AnimatedVisibility(glass.fab==1 || (glass.fab==0 && expandedFab)){ImmersiveText(t(" 添加网址", " Add URL"))}
                    }
                }
            }, topBar = {
                Box(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 3.dp)) {
                    ImmersiveRegion(Modifier.fillMaxWidth(), tint = if (fullImage && glass.kind==3) Color.Transparent else scheme.surface.copy(alpha = opacity), radius = 14) {
                        Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            IconButton({feedback();hub=true},modifier=Modifier.pressBounce()){Icon(Icons.Default.Hub,t("收藏星图","Galaxy"))}
                            ImmersiveText(if(collapsed && glass.dynamic && searchText.isNotBlank())searchText else "LinkMind", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f),maxLines=1,overflow=TextOverflow.Ellipsis)
                            androidx.compose.animation.AnimatedVisibility(glass.dynamic && collapsed){
                                IconButton({scope.launch {
                                    if(glass.speed==0f)scroll.scrollToItem(2)else scroll.animateScrollToItem(2)
                                    runCatching {focusSearch.requestFocus()}
                                }}){Icon(Icons.Default.Search,t("搜索收藏","Search bookmarks"))}
                            }
                            IconButton({manager=0}){Icon(Icons.Default.Checklist,t("批量管理","Organize"))}
                            IconButton(onClick = { showSettings = true }, modifier = Modifier.pressBounce()) { Icon(Icons.Default.Settings, t("设置", "Settings")) }
                        }
                    }
                }
        }) { padding ->
            LazyColumn(state=scroll,
                modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(if(density=="compact") (glass.gap*.55f).dp else glass.gap.dp), contentPadding = PaddingValues(top = 8.dp, bottom = 128.dp)
            ) {
                item {
                    AnimatedVisibility(imageMode == "cover" && wallpaper != null) {
                        Crossfade(wallpaper, label = "cover") { cover ->
                            if (cover != null) Image(cover, null, Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(16.dp)).blur(blur.dp), contentScale = ContentScale.Crop)
                        }
                    }
                }
                item {
                    if (layout == "B") {
                        ImmersiveRegion(Modifier.fillMaxWidth(), tint = accent.copy(alpha = opacity), radius = 20) {
                            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                ImmersiveText(t("资源库", "Library"), style = MaterialTheme.typography.labelLarge)
                                ImmersiveText(links.size.toString(), style = MaterialTheme.typography.displaySmall)
                                ImmersiveText(t("个收藏 · ${categories.size} 个分类", "bookmarks · ${categories.size} categories"))
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        IconButton(onClick = { feedback(); showAddDialog = true }) { Icon(Icons.Default.Link, t("添加网址", "Add URL")) }
                                        ImmersiveText(t("添加", "Add"), style = MaterialTheme.typography.labelMedium)
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        IconButton(onClick = { feedback(); showCategoryEditor = true }) { Icon(Icons.Default.Folder, t("分类管理", "Categories")) }
                                        ImmersiveText(t("分类", "Tags"), style = MaterialTheme.typography.labelMedium)
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        IconButton(onClick = { bookmarkPicker.launch(arrayOf("text/html", "text/*", "application/octet-stream")) }) { Icon(Icons.Default.FileUpload, t("导入", "Import")) }
                                        ImmersiveText(t("导入", "Import"), style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                    } else {
                        ImmersiveRegion(Modifier.fillMaxWidth(), radius = 14) {
                            Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                ImmersiveText(t("我的收藏", "My bookmarks"), style = MaterialTheme.typography.headlineLarge)
                                ImmersiveText(t("${links.size} 个网址 · ${categories.size} 个分类", "${links.size} bookmarks · ${categories.size} categories"),
                                    style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                    if (importStatus.isNotBlank()) ImmersiveRegion(tint = scheme.surface.copy(alpha = opacity)) { ImmersiveText(importStatus, Modifier.padding(8.dp), style = MaterialTheme.typography.bodySmall) }
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (!showAddDialog && status.isNotBlank() && !status.startsWith("添加网址，")) ImmersiveRegion(tint = scheme.surface.copy(alpha = opacity)) { ImmersiveText(status, Modifier.padding(8.dp), style = MaterialTheme.typography.bodySmall) }
                }
                item {
                    ImmersiveRegion(Modifier.fillMaxWidth(), tint = scheme.surface.copy(alpha = opacity), radius = 16) {
                        TextField(searchText, { searchText = it }, modifier = Modifier.fillMaxWidth().focusRequester(focusSearch).onFocusChanged { searchActive=it.isFocused },
                            placeholder = { ImmersiveText(t("搜索收藏", "Search bookmarks")) }, leadingIcon = { Icon(Icons.Default.Search, null) },
                            trailingIcon = {
                                if(searchText.isNotBlank())IconButton({searchText=""}){Icon(Icons.Default.Close,t("清空","Clear"))}
                                else TextButton({showCategoryEditor=true}){ImmersiveText(t("分类管理","Manage"))}
                            }, singleLine = true,
                            shape = RoundedCornerShape(16.dp), colors = TextFieldDefaults.colors(focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent))
                    }
                }
                if(searchActive && searchText.isBlank() && (recentTerms.isNotEmpty() || recentVisits.isNotEmpty())) item {
                    Surface(shape=RoundedCornerShape(14.dp)) {
                        Column(Modifier.padding(10.dp)) {
                            Text(t("本次搜索与访问","Searches and visits this session"),style=MaterialTheme.typography.labelMedium)
                            FlowRow { recentTerms.forEach { term->TextButton({searchText=term}){Text(term,maxLines=1)} } }
                            recentVisits.mapNotNull { url->links.find { it.url==url } }.take(3).forEach { l->TextButton({visit(l)}){Text(l.title,maxLines=1)} }
                            TextButton({recentTerms=emptyList();recentVisits=emptyList()}){ Text(t("清空记录","Clear history")) }
                        }
                    }
                }
                item {
                    ImmersiveRegion(Modifier.fillMaxWidth(), tint = scheme.surface.copy(alpha = opacity), radius = 16) {
                    FlowRow(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp).animateContentSize(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val allNames=remember(categories){(listOf("全部")+categories.map{it.name}+"未分类").distinct()}
                        val visible=if(showAllTags || allNames.size<=7)allNames else (allNames.take(5)+selectedCategory).distinct()
                        visible.forEach { name ->
                            FilterChip(selected = selectedCategory == name, onClick = { selectedCategory = name; feedback() }, modifier = Modifier.pressBounce(), label = {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    val category = categories.find { it.name == name }
                                    if(category!=null)Picture("cover:"+name,Modifier.size(21.dp).clip(RoundedCornerShape(6.dp)))
                                    category?.color?.takeIf { Regex("#[0-9a-fA-F]{6}").matches(it) }?.let { shade ->
                                        Box(Modifier.size(10.dp).clip(RoundedCornerShape(5.dp)).background(Color(android.graphics.Color.parseColor(shade))))
                                    }
                                    ImmersiveText(if (name in listOf("全部","未分类")) localized(name,en) else listOf(category?.symbol.orEmpty(), name).filter { it.isNotBlank() }.joinToString(" "))
                                }
                            })
                        }
                        if(allNames.size>7)TextButton({showAllTags=!showAllTags}){
                            ImmersiveText(if(showAllTags)t("收起","Less")else t("更多 · ${allNames.size-visible.size}","More · ${allNames.size-visible.size}"))
                        }
                    }
                }
                }
                val shown = results
                if (shown.isEmpty()) item {
                    ImmersiveRegion(Modifier.fillMaxWidth(), radius = 18) {
                        Column(Modifier.fillMaxWidth().padding(vertical = 20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            CatMark(82,if(links.isEmpty())0 else 1)
                            ImmersiveText(if (links.isEmpty()) t("收藏从这里开始", "Your collection starts here") else t("没有匹配的收藏", "No matching bookmarks"), style = MaterialTheme.typography.titleMedium)
                            TextButton(onClick = { if (links.isEmpty()) showAddDialog = true else { searchText = ""; selectedCategory = "全部" } }) { ImmersiveText(if (links.isEmpty()) t("添加第一个网址", "Add your first URL") else t("清除筛选", "Clear filters")) }
                        }
                    }
                }
                items(shown, key = { it.url },contentType={density}) { link ->
                    ImmersiveRegion(listCard=true,modifier = Modifier.then(if(glass.speed>0f)Modifier.animateItem(fadeInSpec=null) else Modifier).fillMaxWidth().slideCard(glass){action->
                        feedback()
                        when(action){
                            0->{editingLink=link;editLinkCategories.clear();editLinkCategories.addAll(link.categories.filterNot{it=="未分类"})}
                            1->updateLinks(links.map{if(it.url==link.url)it.copy(pinned=!it.pinned)else it})
                            2->detailsLink=link
                        }
                    }.combinedClickable(onClick = { if(density=="compact")visit(link) else showingScores = if (link.url in showingScores) showingScores - link.url else showingScores + link.url }, onLongClick = { feedback(); menuLink = link }), radius = 18, tint = scheme.surfaceVariant.copy(alpha = opacity)) {
                        val compact=density=="compact"
                        val detail=density=="detail"
                        val expanded=link.url in showingScores
                        Column(Modifier.then(if(glass.speed>0f && !compact)Modifier.animateContentSize(tween(glass.ms(210))) else Modifier).padding(horizontal=if(compact)12.dp else 16.dp,vertical=if(compact)0.dp else 10.dp),verticalArrangement=Arrangement.spacedBy(if(compact)0.dp else 6.dp)){
                            Row(modifier=Modifier.heightIn(min=if(compact)52.dp else 44.dp).then(if(density=="standard")Modifier.combinedClickable(onClick={visit(link)},onLongClick={menuLink=link}) else Modifier), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(Modifier.clickable {detailsLink=link}){
                                    SiteIcon(link,favicons,dots && (!compact || compactDots),health[link.url]?.state?:SiteState.UNKNOWN,en)
                                }
                                ImmersiveText(remember(link,glass.concise,expanded){cleanTitle(link,glass.concise && !expanded && !detail)}, query=searchText, style = MaterialTheme.typography.titleMedium, maxLines = if (density == "compact") 1 else 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                if (!compact && link.pinned) Icon(Icons.Filled.PushPin, t("已置顶", "Pinned"), modifier = Modifier.size(20.dp))
                                if(!compact)IconButton(onClick = { menuLink = link }) { Icon(Icons.Default.MoreVert, t("更多", "More")) }
                            }
                            if(!compact){
                            ImmersiveText(remember(link.url,detail){if(detail)link.url else link.url.hostName().removePrefix("www.").ifBlank {link.url}},query=searchText,style=MaterialTheme.typography.bodySmall,maxLines=if(detail)3 else 1,overflow=TextOverflow.Ellipsis)
                            if (link.description.isNotBlank() && (detail || expanded)) ImmersiveText(link.description, query=searchText, style = MaterialTheme.typography.bodySmall, maxLines = if (density == "detail") 8 else 2)
                            val scores = remember(link,categories,detail) { if(detail) matches(link.title, link.description, link.url, categories) else emptyList() }
                            if((detail||expanded) && link.labels.isNotEmpty()) ImmersiveText(link.labels.joinToString("  ") { "#$it" },style=MaterialTheme.typography.labelSmall)
                            if(link.note.isNotBlank() && (link.url in showingScores || density=="detail")) ImmersiveText(link.note,query=searchText,style=MaterialTheme.typography.bodyMedium)
                            if (detail) TextButton(onClick = { showingScores = if (link.url in showingScores) showingScores - link.url else showingScores + link.url }) {
                                ImmersiveText(t("匹配依据 · ${scores.size} 类", "Matches · ${scores.size} categories"))
                            }
                            if(detail)AnimatedVisibility(expanded) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    ImmersiveText(t("仅展示自动匹配，不改变手动分类", "Automatic matches do not change manual tags"), style = MaterialTheme.typography.labelSmall)
                                    if (scores.isEmpty()) Text(t("无匹配", "No match"))
                                    scores.forEach { m -> ImmersiveText("${m.name}: ${m.score} · ${reasonText(m.reasons.joinToString("; "),en)}", style = MaterialTheme.typography.bodySmall) }
                                }
                            }
                            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                link.categories.forEach { tag ->
                                    val ink=LocalContentColor.current
                                    ImmersiveText(localized(tag,en),Modifier.clip(RoundedCornerShape(10.dp))
                                        .background(ink.copy(alpha=.075f)).clickable{selectedCategory=tag}
                                        .padding(horizontal=12.dp,vertical=7.dp),style=MaterialTheme.typography.labelMedium,maxLines=1,overflow=TextOverflow.Ellipsis)
                                }
                                if(detail){
                                Spacer(Modifier.width(8.dp))
                                IconButton(onClick = {
                                    editingLink = link; editLinkCategories.clear(); editLinkCategories.addAll(link.categories.filter { it != "未分类" })
                                }) { Icon(Icons.Default.Edit, contentDescription = t("编辑分类", "Edit categories")) }
                                IconButton(onClick = {
                                    visit(link)
                                }) { Icon(Icons.Default.OpenInBrowser, contentDescription = t("打开网页", "Open URL")) }
                                IconButton(onClick = { removeLink(link) }) {
                                    Icon(Icons.Default.Delete, contentDescription = t("删除网址", "Delete URL"))
                                }
                                }
                            }
                            }
                        }
                    }
                }
                item { ImmersiveRegion(tint = scheme.surface.copy(alpha = opacity), radius = 8) { ImmersiveText(t("当前收藏 ${links.size} 个 · 分类 ${categories.size} 个", "${links.size} bookmarks · ${categories.size} categories"), style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(8.dp)) } }
            }
        }

        else Scaffold(topBar = {
            TopAppBar(title = { Text((if(en)headingsEn else headings)[page]) }, navigationIcon = {
                IconButton(onClick = { if(page!=0)page=0 else showSettings = false }) { Icon(Icons.Default.ArrowBack, t("返回", "Back")) }
            })
        }) { padding ->

            val indexScroll=rememberScrollState()
            AnimatedContent(page,label="settings page",transitionSpec={
                val dir=if(targetState==0)-1 else 1
                (slideInHorizontally(tween(glass.ms(220))){it*dir/4}+fadeIn()) togetherWith (slideOutHorizontally(tween(glass.ms(180))){-it*dir/4}+fadeOut())
            }){ section->
            Column(Modifier.fillMaxSize().padding(padding).verticalScroll(if(section==0)indexScroll else rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
            when(section){
                0->{
                if(greet) Greeting(en)
                if(wordsVisible)key(backupStatus){WordMoments(en)}
                SettingsIndex(en){page=it}
                }
                1->HelpPage(en)
                2->{
                Studio(en,glass,{glass=it},opacity,{opacity=it},{appearanceJson()}) { a->
                    glass=glassFrom(a.getJSONObject("glass"))
                    a.optString("hex").takeIf {it.matches(Regex("#[a-fA-F0-9]{6}"))}?.let {hex=it}
                    opacity=a.optDouble("opacity",.5).toFloat().coerceIn(0f,1f)
                    mode=a.optString("mode").takeIf{it in listOf("light","dark","system")}?:mode
                    density=a.optString("density").takeIf{it in listOf("compact","standard","detail")}?:density
                    layout=a.optString("layout").takeIf{it in listOf("A","B")}?:layout
                    blur=a.optDouble("blur",0.0).toFloat().coerceIn(0f,30f)
                    scrim=a.optDouble("scrim",.15).toFloat().coerceIn(0f,.85f)
                }
                Group(t("首页与卡片","Home and cards"),false){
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

                Surface(shape=RoundedCornerShape(16.dp),color=scheme.surfaceVariant.copy(alpha=opacity)){
                    Column(Modifier.fillMaxWidth().padding(14.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
                        Text("◉   LinkMind",style=MaterialTheme.typography.titleMedium)
                        if(density!="compact")Text(if(density=="detail")"https://example.org/links" else "example.org")
                        if(density=="detail")Text(t("详细模式显示简介和备注。","Detailed cards include descriptions and notes."))
                        if(density!="compact")Text(t("工具 · 学习","Tools · Study"),style=MaterialTheme.typography.labelSmall)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(t("网站图标（访问网站域名）", "Website icons (connect to site)"), modifier = Modifier.weight(1f)); ToneSwitch(favicons, { favicons = it })
                }
                }
                Group(t("主题、壁纸与文字","Theme, wallpaper and text"),false){
                OutlinedButton(onClick = { appearance = true }, modifier = Modifier.fillMaxWidth().pressBounce()) { Text(t("主题与外观", "Theme & appearance")) }
                }}
                3->{
                Group(t("系统分享","System sharing"),true,t("浏览器分享至 LinkMind。开启后，匹配明确的单个网址将直接保存。","Share from your browser. With fast saving enabled, a single clear match saves immediately.")){
                FlowSwitch(t("分享时极速收藏","Quick save on share"),fast){fast=it;flow.edit().putBoolean("fast",it).apply()}
                }
                Group(t("分类与关键词","Categories and keywords"),true){
                    Text(t("一星、二星、三星分别计 1、3、5 分。","One, two or three stars add 1, 3 or 5 points."))
                    OutlinedButton({showCategoryEditor=true}){Text(t("管理分类","Manage categories"))}
                }
                Group(t("学习偏好","Learning preferences"),false,t("只统计不同网址的手动选择。删除记录会保留收藏和分类。","Only manual decisions for distinct links count. Reset keeps links and categories.")){
                FlowSwitch(t("本地自学习分类","Learn from my choices"),learn){learn=it;flow.edit().putBoolean("learn",it).apply()}
                Text(t("仅从手动分类学习。至少 3 个不同网址、同类占比达到 75% 才推荐。关闭后暂停学习和推荐。","Only manual choices count. Suggestions require 3 distinct pages and at least 75% agreement. Turn off to pause."),style=MaterialTheme.typography.bodySmall)
                TextButton({reset=true}){Text(t("清空学习记录","Clear learning data")+" · "+links.count { it.trained })}
                }}
                4->{
                    Group(t("状态点外观","Status indicators")){
                        Dial(t("大小","Size"),glass.dot,7f,15f){glass=glass.copy(dot=it)}
                        FlowSwitch(t("显示在图标左下角","Use bottom left"),glass.leftDot){glass=glass.copy(leftDot=it)}
                    }
                    HealthPage(en,links,health,dots,compactDots,{dots=it;flow.edit().putBoolean("dots",it).apply()},{compactDots=it;flow.edit().putBoolean("compactDots",it).apply()}){detailsLink=it}
                    Group(t("重复网址","Duplicates"),true){
                OutlinedButton({scan=true},Modifier.fillMaxWidth()){Text(t("检查重复网址","Check duplicates"))}
                    }
                }
                5->{
                    MotionPanel(en,glass){glass=it}
                    Group(t("动效与触感","Motion and haptics"),true){
                FlowSwitch(t("收藏星光动画","Sparkle on save"),stars){stars=it;flow.edit().putBoolean("stars",it).apply()}
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(t("触觉反馈", "Haptic feedback"), modifier = Modifier.weight(1f)); ToneSwitch(haptics, { haptics = it })
                }
                    }
                    Group(t("问候与纪念","Greetings and milestones"),true){
                FlowSwitch(t("分时问候","Time-based greetings"),greet){greet=it;flow.edit().putBoolean("greet",it).apply()}
                        FlowSwitch(t("自动展示里程碑","Show new milestones"),celebrate){celebrate=it;flow.edit().putBoolean("celebrate",it).apply()}
                    }
                }
                6->{
                    FlowSwitch(t("在设置首页显示词卡","Show card on settings home"),wordsVisible){wordsVisible=it;flow.edit().putBoolean("wordCard",it).apply()}
                    WordMoments(en,true)
                }
                7->{
                Text(t("${links.size} 个网址 · ${categories.size} 个分类","${links.size} links · ${categories.size} categories"))
                 Group(t("导出与恢复","Export and restore"),true){
                Text(t("上次导出 · ","Last export · ")+dateLabel(last))
                     OutlinedButton({withLinks=true;withTheme=true;withProgress=true;training=true;study=true;chooseBackup=true},Modifier.fillMaxWidth()){Text(t("导出备份","Export backup"))}
                OutlinedButton(onClick = { importBackup.launch(arrayOf("application/json", "text/*", "application/octet-stream")) }, modifier = Modifier.fillMaxWidth()) { Text(t("导入并合并备份", "Import and merge backup")) }
                Text(t("备份包含私人网址、分类、主题及背景图片，请妥善保管。", "Backups include private URLs, categories, themes and background images. Keep them private."), style = MaterialTheme.typography.bodySmall)
                 }
                 Group(t("本机快照","Local snapshot"),false,t("仅在使用应用时生成。快照存放于应用内部，无法代替换机备份。","Created during use and stored privately. Export separately before uninstalling.")){
                FlowSwitch(t("每天使用时自动保存本机快照","Daily snapshot while in use"),auto){auto=it;flow.edit().putBoolean("daily",it).apply()}
                Text(t("快照含收藏、分类和进度。卸载会删除快照，换机前请导出。","Snapshots include links, categories and progress. Export before uninstalling."),style=MaterialTheme.typography.bodySmall)
                if(local>0)TextButton({scope.launch {
                    runCatching { withContext(Dispatchers.IO) {JSONObject(File(context.noBackupFilesDir,"daily.json").readText())} }
                        .onSuccess { withLinks=true;withTheme=false;training=true;study=true;withProgress=true;pendingBackup=it }
                        .onFailure {backupStatus=t("快照无法读取","Cannot read snapshot")}
                }}){Text(t("恢复快照 · ","Restore snapshot · ")+dateLabel(local))}
                 }
                if (backupStatus.isNotBlank()) Text(backupStatus, style = MaterialTheme.typography.bodySmall)
                }
                8->{
                OutlinedButton(onClick = {
                    language = if (en) "zh" else "en"
                    context.getSharedPreferences("linkmind", 0).edit().putString("language", language).apply()
                }, modifier = Modifier.fillMaxWidth().pressBounce()) { Text(t("语言：简体中文", "Language: English")) }
                }
                9->{
                    CatMark(76,if(java.time.LocalTime.now().hour in 0..5)2 else 1)
                    Text("LinkMind",style=MaterialTheme.typography.headlineMedium)
                Text(t("开发者", "Developers"), style = MaterialTheme.typography.labelLarge)
                Text("LoneRanger_X & ChatGPT")
                Text(t("版本号", "Version"), style = MaterialTheme.typography.labelLarge)
                TextButton(onClick = {
                    versionTaps++
                    easterPrefs.edit().putInt("version_taps", versionTaps).apply()
                    versionMessage = true
                    if (versionTaps >= 8) {
                        versionTaps = 0
                        easterPrefs.edit().putInt("version_taps", 0).apply()
                        showAnniversary = true
                    }
                }) { Text("V2.0.0 · Liquid") }
                AnimatedVisibility(versionMessage) {
                    Text(t("这里什么都没有", "There is nothing here."), style = MaterialTheme.typography.bodySmall)
                }
                OutlinedButton(onClick = { showHistory = true }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.History, null); Spacer(Modifier.width(8.dp)); Text(t("开发历程", "Development history"))
                }
                    Group(t("隐私说明","Privacy")){
                        Text(t("收藏与学习记录保存在本机。网页分析、图标、自动检测会访问对应网站。在线词包从 GitHub 下载。备份文件含私人信息，请妥善保存。","Bookmarks and learning stay local. Page analysis, icons and checks contact websites. Optional vocabulary uses GitHub. Keep exports private."))
                    }
                    Group(t("开源许可","Open source licenses")){
                        Text("AndroidX · Kotlin · OkHttp · Okio — Apache 2.0")
                        Text("jsoup — MIT")
                        TextButton({context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,Uri.parse("https://www.apache.org/licenses/LICENSE-2.0")))}){Text("Apache 2.0")}
                        TextButton({context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,Uri.parse("https://jsoup.org/license")))}){Text("jsoup · MIT")}
                    }
                }
                else->Unit
            }
            }
            }
        }
        }
        }
        androidx.compose.animation.AnimatedVisibility(hub,
            enter=slideInHorizontally(tween(glass.ms(265))){-it},
            exit=slideOutHorizontally(tween(glass.ms(215))){-it}){
            OrbitHub(links,categories,health,en,{hub=false},{detailsLink=it})
        }
        if(manager>=0)Organizer(manager,links,categories,en,{updateLinks(it)},{updateCategories(it)}){manager=-1}
        if(success) Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) { CatMark(58,1); SuccessBurst(en){success=false} }
        if(!success && badge>=0 && pending.isEmpty() && !showManualDialog) Badge(badge,en){badge=-1}
        if(reset) AlertDialog(onDismissRequest={reset=false},title={Text(t("清空学习记录？收藏和分类将保留。","Clear learning history? Bookmarks and categories stay."))},confirmButton={TextButton({ updateLinks(links.map { it.copy(trained=false) });reset=false }){ Text(t("清空","Clear")) }},dismissButton={TextButton({reset=false}){Text(t("取消","Cancel"))}})
        if(scan) DuplicateScan(links,en,{scan=false}) { set -> updateLinks(listOf(combine(set))+links.filterNot { it in set }) }
        duplicate?.let { incoming ->
            val old=links.firstOrNull { it.url.linkKey()==incoming.url.linkKey() }
            if(old!=null) AlertDialog(onDismissRequest={duplicate=null},title={Text(t("已经收藏过","Already saved"))},
                text={Text(listOf(old.title,old.url,old.categories.joinToString(),java.text.DateFormat.getDateInstance().format(java.util.Date(old.addedAt)),incoming.categories.joinToString()).joinToString("\n"))},
                confirmButton={TextButton({updateLinks(links.map { if(it==old)combine(listOf(old,incoming)) else it });duplicate=null;success=true}){Text(t("合并分类与备注","Merge categories and notes"))}},
                dismissButton={TextButton({editingLink=old;editLinkCategories.clear();editLinkCategories.addAll(old.categories.filterNot{it=="未分类"});duplicate=null}){Text(t("查看","View"))};TextButton({duplicate=null}){Text(t("取消","Cancel"))}})
        }
        if(chooseBackup)AlertDialog(onDismissRequest={chooseBackup=false},title={Text(t("选择备份内容","Choose backup contents"))},text={Column(Modifier.verticalScroll(rememberScrollState())){
            FlowSwitch(t("收藏、分类与标签","Links, categories and tags"),withLinks){withLinks=it}
            if(withLinks)FlowSwitch(t("分类学习记录","Training data"),training){training=it}
                FlowSwitch(t("外观与壁纸","Appearance and wallpaper"),withTheme){withTheme=it}
            FlowSwitch(t("星迹纪念","Milestones"),withProgress){withProgress=it}
            FlowSwitch(t("单词学习进度","Study progress"),study){study=it}
        }},confirmButton={TextButton({chooseBackup=false;exportBackup.launch("LinkMind-${java.time.LocalDate.now()}.json")},enabled=withLinks||withTheme||withProgress||study){Text(t("确认导出","Export"))}},dismissButton={TextButton({chooseBackup=false}){Text(t("取消","Cancel"))}})
        detailsLink?.let { l->
            AlertDialog(onDismissRequest={detailsLink=null},title={Text(l.title,maxLines=3)},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
                var checking by remember {mutableStateOf(false)}
                PictureTools(l.url,en)
                TextButton({context.pinLink(l,en)}){Text(t("添加桌面快捷方式","Pin shortcut to launcher"))}
                Text(l.url);Text((health[l.url]?:Check()).label(en))
                TextButton(enabled=!checking,onClick={checking=true;scope.launch{try{recheck(context,l.url)}finally{checking=false}}}){
                    Text(if(checking)t("检测中…","Checking…")else t("重新检测","Recheck"))
                }
                Text(l.categories.joinToString {localized(it,en)})
                if(l.description.isNotBlank())Text(l.description)
                if(l.labels.isNotEmpty())Text(l.labels.joinToString { "#$it" })
                if(l.note.isNotBlank())Text(l.note)
                matches(l.title,l.description,l.url,categories).forEach {Text(it.name+" · "+reasonText(it.reasons.joinToString(),en))}
            }},confirmButton={TextButton({visit(l);detailsLink=null}){Text(t("打开","Open"))}},dismissButton={TextButton({detailsLink=null}){Text(t("关闭","Close"))}})
        }
        pendingBackup?.let { data ->
            LaunchedEffect(data){mergePolicy=0}
            val previewState by produceState<Pair<Int,Int>?>(null,data,links){
                val current=links
                value=withContext(Dispatchers.Default){runCatching{previewMerge(current,data.getJSONArray("links"))}.getOrDefault(-1 to 0)}
            }
            AlertDialog(containerColor = scheme.surface.copy(alpha = dialogOpacity), tonalElevation = 0.dp, onDismissRequest = { pendingBackup = null }, title = { Text(t("恢复备份？", "Restore backup?")) },
                text = { Column(Modifier.verticalScroll(rememberScrollState())) {
                    val n=data.getJSONArray("links").length();val m=data.getJSONArray("categories").length()
                    if(n+m>0)FlowSwitch(t("合并 $n 个网址、$m 个分类","Merge $n links and $m categories"),withLinks){withLinks=it}
                    if(n>0 && withLinks) {
                        val tally=previewState
                        if(tally==null)LinearProgressIndicator()
                        else if(tally.first<0)Text(t("备份网址无效","Invalid links"))
                        else {
                            Text(t("预计新增 ${tally.first} 条 · 重复 ${tally.second} 条","${tally.first} new · ${tally.second} duplicates"))
                            if(tally.second>0)Choices(if(en)listOf("Merge","Keep local","Prefer backup") else listOf("合并","保留本地","优先备份"),mergePolicy){mergePolicy=it}
                        }
                    }
                    if(n>0 && withLinks)FlowSwitch(t("恢复分类学习记录","Restore training data"),training){training=it}
                    if(data.has("appearance"))FlowSwitch(t("应用外观和壁纸","Apply theme and wallpaper"),withTheme){withTheme=it}
                    if(data.has("high"))FlowSwitch(t("恢复星迹","Restore milestones"),withProgress){withProgress=it}
                    if(data.has("study"))FlowSwitch(t("恢复单词进度","Restore word progress"),study){study=it}
                } },
                confirmButton = { TextButton(enabled=(withLinks||withTheme||withProgress||study) && (!withLinks || (previewState?.first?:-1)>=0),onClick = { pendingBackup = null; restoreBackup(data) }) { Text(t("恢复", "Restore")) } },
                dismissButton = { TextButton(onClick = { pendingBackup = null }) { Text(t("取消", "Cancel")) } })
        }
        FloatingPanel(showAddDialog,{showAddDialog=false},t("添加网址","Add URL"),t("关闭","Close"),dialogOpacity,true) {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(urlText, { urlText = it }, modifier = Modifier.fillMaxWidth(),
                        label = { Text(t("输入网址", "Enter URL")) }, placeholder = { Text("https://example.com") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), singleLine = true)
                    Button(onClick = { val raw = urlText; urlText = ""; showAddDialog = false; addOne(raw) },
                        enabled = !busy && urlText.isNotBlank(), modifier = Modifier.fillMaxWidth().pressBounce()) {
                        if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        else Text(t("分析并添加网址", "Analyze & Add URL"))
                    }
                    Text(t("自动读取网页并进行关键词分类", "Read page details and match keywords"), style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(enabled = !busy, onClick = { showAddDialog = false; bookmarkPicker.launch(arrayOf("text/html", "text/*", "application/octet-stream")) },
                        modifier = Modifier.fillMaxWidth().pressBounce()) { Text(t("导入浏览器收藏夹（HTML 文件）", "Import browser bookmarks (HTML)")) }
                    if (importStatus.isNotBlank()) ImmersiveRegion(tint = scheme.surface.copy(alpha = opacity)) { ImmersiveText(importStatus, Modifier.padding(8.dp), style = MaterialTheme.typography.bodySmall) }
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
                                var added = 0; val missed = linkedMapOf<String, SavedLink>()
                                try {
                                    for (candidate in batch) {
                                        val normalized = if (candidate.startsWith("http://") || candidate.startsWith("https://")) candidate else "https://$candidate"
                                        if (links.any { it.url.linkKey()==normalized.linkKey() }) continue
                                        status = t("正在导入 $normalized", "Importing $normalized")
                                        val page = runCatching { inspectPage(candidate) }.getOrNull()
                                        val title = page?.second ?: normalized
                                        val desc = page?.third ?: ""

                                        val url = page?.first ?: normalized
                                        if (links.none { it.url.linkKey()==url.linkKey() }) {
                                            val item = SavedLink(url, title, desc, classify(title, desc, url, categories))
                                            if (item.categories == listOf("未分类") || habits.suggest(title,url,categories).keys.any { it !in item.categories }) missed[url.linkKey()] = item
                                            else { updateLinks(listOf(item) + links); added++ }
                                        }
                                    }
                                    review(missed.values.toList())
                                    status = t("已自动归类 $added 个网址。", "Auto-filed $added URLs.")
                                } finally { busy = false }
                            }
                        }, enabled = !busy && batchText.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                            Text(t("逐个分析并导入", "Analyze and import one by one"))
                        }
                        }
                    }

                TextButton(onClick = {
                    manualNote="";manualTags="";manualUrl = urlText; manualTitle = ""; manualDescription = ""; manualCategories.clear()
                    showAddDialog = false; showManualDialog = true
                }) { Text(t("手动添加", "Add manually")) }
            } }
        var coverTarget by remember {mutableStateOf<Category?>(null)}
        if (showCategoryEditor) Dialog(onDismissRequest = { showCategoryEditor = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxWidth(0.94f).fillMaxHeight(0.83f), shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = dialogOpacity), tonalElevation = 0.dp) {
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
                                            if(old!=null && old!=name){
                                                context.movePicture("cover:"+old,"cover:"+name)
                                                if(selectedCategory==old)selectedCategory=name
                                            }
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
                                        IconButton({coverTarget=c}){
                                            Picture("cover:"+c.name,Modifier.size(38.dp).clip(RoundedCornerShape(10.dp))){
                                                Icon(Icons.Default.MoreVert,t("封面与分享","Cover and share"))
                                            }
                                        }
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
        coverTarget?.let{cat->
            val list=remember(links,cat){links.filter {cat.name in it.categories}}
            AlertDialog({coverTarget=null},title={Text(cat.name)},text={Column{
                Picture("cover:"+cat.name,Modifier.fillMaxWidth().height(112.dp).clip(RoundedCornerShape(16.dp)))
                PictureTools("cover:"+cat.name,en,true)
                Text(t("仅分享此分类下的 ${list.size} 个标题与网址，请留意私人链接。","Shares ${list.size} titles and URLs only. Check for private links."))
            }},confirmButton={TextButton({shareLinks(context,list,cat.name)},enabled=list.isNotEmpty()){Text(t("分享分类","Share category"))}},
            dismissButton={TextButton({coverTarget=null}){Text(t("关闭","Close"))}})
        }
        if (showAnniversary) AnniversaryCard(en) { versionMessage = false; showAnniversary = false }
        cropSource?.let { source ->
            CropEditor(source, cropRatio, if (cropNew) CropSpec() else cropSpec, en, accent, opacity, dialogOpacity, layout, imageMode == "cover",
                onCancel = { cropSource = null }, onApply = { spec ->
                    scope.launch {
                        try {
                            val cropped = withContext(Dispatchers.IO) {
                                val b = cropBitmap(source, cropRatio, spec)
                                if (cropNew) originalFile.outputStream().use { source.compress(Bitmap.CompressFormat.JPEG, 96, it) }
                                imageFile.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 94, it) }
                                b.asImageBitmap()
                            }
                            initialWall=false;scope.launch(Dispatchers.IO){imageFile.cachePreview(context,cropped.asAndroidBitmap())};cropSpec = spec; bitmap = cropped; cropSource = null; cropNew = false
                        } catch (_: Exception) { status = t("背景裁剪失败，请重试", "Crop failed. Please try again.") }
                    }
                })
        }
        if (showHistory) AlertDialog(containerColor = scheme.surface.copy(alpha = dialogOpacity), tonalElevation = 0.dp, onDismissRequest = { showHistory = false }, title = { Text(t("开发历程", "Development history")) },
            text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("LinkMind · LoneRanger_X & ChatGPT", style = MaterialTheme.typography.titleMedium)
                Text(t("始于 2026年12月22日", "Started December 22, 2026"))
                listOf(
                    "V1.0" to t("从想法到现实：网址收藏与关键词分类", "From idea to reality: bookmarks and keyword classification"),
                    "V1.3" to t("多维分类：一个网址归入多个分类", "Multidimensional categories"),
                    "V1.4" to t("功能完善：双语与分类管理", "Bilingual interface and category management"),
                    "V1.5" to t("个性化探索：星级权重与背景主题", "Weighted stars and appearance"),
                    "V1.6" to t("正式启程：首个正式版本，原创图标与设置", "First official version: icon and settings"),
                    "V1.7 · Refinement" to t("精雕细琢：双布局、流畅交互与使用细节", "Refined layouts, transitions and details"),
                    "V1.7.1 · Immersion" to t("沉浸：全局透明度、导航栏融合、局部文字保护、背景构图、网址置顶与完整手册", "Immersive surfaces, adaptive text, wallpaper crop, pinned bookmarks and a full guide"),
                    "V1.7.2 · Word Moments" to t("单词时光：设置页词卡与纪念彩蛋", "Word moments and a hidden commemorative card")
                    ,"V1.7.3 · Refinement" to t("打磨：按需词库、壁纸性能、未匹配确认与彩蛋修复","Word packs, smoother wallpapers, unmatched link review and anniversary fix"),
                    "V1.8 · Flow" to t("流转：系统分享、去重、标签与备注、模糊搜索、本地学习、备份中心、星迹和分时问候","Share to save, duplicate review, notes, tags, fuzzy search, local learning, backups, milestones and greetings"),
                    "V1.9 · Clarity" to t("明晰：重构卡片与设置，加入可搜索手册、离线词库和自动网址检测。","Simpler cards and settings, searchable help, offline vocabulary and automatic link checks."),
                    "V2.0 · Liquid" to t("流光：玻璃主题、独立星图、时光回溯、统计、批量管理、桌面组件与手绘黑猫。","Glass themes, galaxy, rewind, insights, organizer, widgets and crayon cat.")
                ).asReversed().forEach { (v, description) ->
                    Text("●  "+v, color = readableAccent, style = MaterialTheme.typography.titleMedium)
                    Row(Modifier.height(IntrinsicSize.Min)) { Box(Modifier.width(2.dp).fillMaxHeight().background(readableAccent)); Text(description,Modifier.padding(start=12.dp),style=MaterialTheme.typography.bodyMedium) }
                    HorizontalDivider()
                }
                Origin(en)
            } }, confirmButton = { TextButton(onClick = { showHistory = false }) { Text(t("完成", "Done")) } })
        if (appearance && cropSource == null) AlertDialog(containerColor = scheme.surface.copy(alpha = dialogOpacity), tonalElevation = 0.dp, onDismissRequest = { appearance = false }, title = { Text(t("外观设置", "Appearance")) }, text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.fillMaxWidth().height(92.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.background)) {
                    bitmap?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                    Surface(Modifier.padding(8.dp).fillMaxSize(), shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = opacity), contentColor = MaterialTheme.colorScheme.onSurfaceVariant) {
                        Column(Modifier.padding(12.dp)) {
                            Text(t("实时卡片预览", "Live card preview"), style = MaterialTheme.typography.titleSmall)
                            Text(t("不透明度 ${(opacity * 100).toInt()}%", "Opacity ${(opacity * 100).toInt()}%"))
                        }
                    }
                }
Group(t("颜色与模式","Colors and mode")){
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
                OutlinedTextField(hex, { hex = it }, label = { Text(t("主题颜色 #RRGGBB", "Theme color #RRGGBB")) }, singleLine = true, isError = !Regex("#[0-9a-fA-F]{6}").matches(hex))
                Text(t("自定义取色", "Custom color"), style = MaterialTheme.typography.labelLarge)
                HsvPicker(hex, { hex = it }, en)
}
Group(t("背景图片","Wallpaper")){
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("full" to t("全屏背景", "Full background"), "cover" to t("顶部封面", "Top cover")).forEach { (target, label) ->
                        FilterChip(imageMode == target, {
                            if (imageMode != target) {
                                imageMode = target
                                if (bitmap != null) scope.launch {
                                    val loaded = withContext(Dispatchers.IO) { BitmapFactory.decodeFile((if (originalFile.exists()) originalFile else imageFile).path) }
                                    if (loaded != null) { cropNew = !originalFile.exists(); cropSource = loaded }
                                }
                            }
                        }, { Text(label) })
                    }
                }
                Button(onClick = { picker.launch(arrayOf("image/*")) }) { Text(t("选择图片并裁剪", "Choose and crop image")) }
                if (bitmap != null) TextButton(onClick = {
                    scope.launch {
                        val loaded = withContext(Dispatchers.IO) { BitmapFactory.decodeFile((if (originalFile.exists()) originalFile else imageFile).path) }
                        if (loaded != null) { cropNew = !originalFile.exists(); cropSource = loaded }
                    }
                }) { Text(t("重新调整构图", "Reframe wallpaper")) }
                TextButton(onClick = { initialWall=false;imageFile.previewFile(context).delete();imageFile.delete(); originalFile.delete(); cropSpec = CropSpec(); bitmap = null }) { Text(t("移除图片", "Remove image")) }
                Text(t("背景遮罩", "Background overlay") + " ${(scrim * 100).toInt()}%")
                Slider(scrim, { scrim = it }, valueRange = 0f..0.85f)
                Text(t("背景模糊", "Background blur") + " ${blur.toInt()} dp")
                Slider(blur, { blur = it }, valueRange = 0f..30f)
                if (android.os.Build.VERSION.SDK_INT < 31) Text(t("背景模糊需要 Android 12 或以上", "Blur requires Android 12 or later"))
}
Group(t("透明度与文字保护","Opacity and text")){
                Text(t("全局组件不透明度", "Global component opacity") + " ${(opacity * 100).toInt()}%")
                Slider(opacity, { opacity = it }, valueRange = 0f..1f)
                Text(t("弹窗不透明度", "Dialog opacity") + " ${(dialogOpacity * 100).toInt()}%")
                Slider(dialogOpacity, { dialogOpacity = it }, valueRange = .2f..1f)
                Text(t("局部文字保护", "Local text protection"), style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("none" to t("关闭", "Off"), "outline" to t("轻量阴影", "Soft shadow"), "shade" to t("局部遮罩", "Local shade"), "both" to t("同时使用", "Both")).forEach { (v, label) ->
                        FilterChip(protection == v, { protection = v }, { Text(label) })
                    }
                }
                Text(t("阴影强度", "Shadow strength") + " ${(outlineStrength * 100).toInt()}%")
                Slider(outlineStrength, { outlineStrength = it })
                Text(t("局部遮罩强度", "Local shade strength") + " ${(localShade * 100).toInt()}%")
                Slider(localShade, { localShade = it }, valueRange = 0f..0.8f)
                Text(t("局部保护不改变全屏图片清晰度；关闭后将只保留自动黑白文字。", "Local protection leaves the wallpaper clear; turning it off keeps only automatic black/white text."), style = MaterialTheme.typography.bodySmall)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ToneSwitch(autoContrast, { autoContrast = it }); Spacer(Modifier.width(8.dp))
                    Text(t("自动文字适配 · ${if (autoContrast) "已开启" else "已关闭"}", "Auto text contrast · ${if (autoContrast) "On" else "Off"}"))
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("auto" to t("自动文字", "Auto text"), "white" to t("白字", "White text"), "black" to t("黑字", "Black text")).forEach { (v, label) ->
                        FilterChip(textMode == v, { textMode = v }, { Text(label) })
                    }
                }
}
Group(t("我的方案","My presets")){
                Text(t("我的主题方案", "My theme presets"), style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(presetName, { presetName = it }, label = { Text(t("方案名称", "Preset name")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Button(onClick = {
                    val obj = runCatching { JSONObject(presets) }.getOrDefault(JSONObject())
                    obj.put(presetName.trim(), JSONObject().put("glass",glass.json()).put("mode", mode).put("hex", hex).put("opacity", opacity)
                        .put("blur", blur).put("scrim", scrim).put("textMode", textMode).put("autoContrast", autoContrast)
                        .put("imageMode", imageMode).put("layout", layout).put("density", density).put("dialogOpacity", dialogOpacity).put("protection", protection).put("outlineStrength", outlineStrength).put("localShade", localShade))
                    presets = obj.toString(); presetName = ""
                }, enabled = presetName.isNotBlank()) { Text(t("保存当前方案", "Save current preset")) }
                val presetObject = remember(presets) { runCatching { JSONObject(presets) }.getOrDefault(JSONObject()) }
                presetObject.keys().asSequence().toList().forEach { name ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = {
                            val profile = presetObject.optJSONObject(name) ?: return@TextButton
                            profile.optJSONObject("glass")?.let {glass=glassFrom(it)}
                            mode = profile.optString("mode", mode); hex = profile.optString("hex", hex)
                            opacity = profile.optDouble("opacity", opacity.toDouble()).toFloat().coerceIn(0f, 1f)
                            blur = profile.optDouble("blur", blur.toDouble()).toFloat().coerceIn(0f, 30f)
                            scrim = profile.optDouble("scrim", scrim.toDouble()).toFloat().coerceIn(0f, .85f)
                            textMode = profile.optString("textMode", textMode); autoContrast = profile.optBoolean("autoContrast", autoContrast)
                            imageMode = profile.optString("imageMode", imageMode); layout = profile.optString("layout", layout); density = profile.optString("density", density)
                            dialogOpacity = profile.optDouble("dialogOpacity", dialogOpacity.toDouble()).toFloat().coerceIn(.2f, 1f)
                            protection = profile.optString("protection", protection); outlineStrength = profile.optDouble("outlineStrength", outlineStrength.toDouble()).toFloat().coerceIn(0f, 1f)
                            localShade = profile.optDouble("localShade", localShade.toDouble()).toFloat().coerceIn(0f, .8f)
                        }, modifier = Modifier.weight(1f)) { Text(name) }
                        IconButton(onClick = { val obj = JSONObject(presets); obj.remove(name); presets = obj.toString() }) { Icon(Icons.Default.Delete, t("删除方案", "Delete preset")) }
                    }
                }
                Text(t("方案保存配色和布局，背景图片独立管理。", "Presets save colors and layout; background image is managed separately."), style = MaterialTheme.typography.bodySmall)
}
                OutlinedButton(onClick = { glass=Glass(); mode = "system"; imageMode = "full"; hex = "#4263EB"; opacity = .35f; blur = 0f; scrim = 0.15f; textMode = "auto"; autoContrast = true; dialogOpacity = .96f; protection = "both"; outlineStrength = .75f; localShade = .28f; initialWall=false;imageFile.previewFile(context).delete();imageFile.delete(); originalFile.delete(); cropSpec = CropSpec(); bitmap = null }) { Text(t("恢复默认外观", "Reset appearance")) }
            }
        }, confirmButton = { TextButton(onClick = { appearance = false }) { Text(t("完成", "Done")) } })
        menuLink?.let { link ->
            FloatingPanel(true,{menuLink=null},link.title,t("关闭","Close"),dialogOpacity) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text((health[link.url]?:Check()).label(en))
                    TextButton({menuLink=null;detailsLink=link}){Text(t("网站详情","Details"))}
                    TextButton(onClick = { menuLink = null; runCatching { visit(link) } }) { Text(t("打开网页", "Open URL")) }
                    TextButton(onClick = { (context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("URL", link.url)); menuLink = null }) { Text(t("复制网址", "Copy URL")) }
                    TextButton(onClick = { menuLink = null; editingLink = link; editLinkCategories.clear(); editLinkCategories.addAll(link.categories.filter { it != "未分类" }) }) { Text(t("编辑分类", "Edit categories")) }
                    TextButton(onClick = { menuLink = null; feedback(); updateLinks(links.map { if (it.url == link.url) it.copy(pinned = !it.pinned) else it }) }) {
                        Icon(Icons.Filled.PushPin, null); Spacer(Modifier.width(8.dp)); Text(if (link.pinned) t("取消置顶", "Unpin") else t("置顶网址", "Pin bookmark"))
                    }
                    TextButton(onClick = { menuLink = null; removeLink(link) }) { Text(t("删除收藏", "Delete bookmark")) }
                } }
        }
        if (pending.isNotEmpty() && !showManualDialog) {
            ReviewUnmatched(pending.first(), pending.size, categories, habits, en, scheme.surface.copy(alpha = dialogOpacity)) { tags, all ->
                val items = if (all) pending else pending.take(1)
                if (tags != null) {
                    val existing = links.mapTo(hashSetOf()) { it.url.linkKey() }
                    val fresh = items.filter { existing.add(it.url.linkKey()) }.map { it.copy(categories = tags,trained=learn && tags!=listOf("未分类") && (habits.suggest(it.title,it.url,categories).keys+it.categories.filterNot { c->c=="未分类" }).toSet()!=tags.toSet()) }
                    updateLinks(fresh + links); if(fresh.isNotEmpty() && pending.size==1)success=true
                    status = t("已保存 ${fresh.size} 个网址。", "Saved ${fresh.size} URLs.")
                }
                pending = pending.drop(items.size)
            }
        }
        if (showManualDialog) {
            AlertDialog(
                containerColor = scheme.surface.copy(alpha = dialogOpacity), tonalElevation = 0.dp,
                onDismissRequest = { showManualDialog = false },
                title = { Text(t("手动添加网址", "Add URL manually")) },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(manualUrl, { manualUrl = it }, label = { Text(t("网址", "URL")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(manualTitle, { manualTitle = it }, label = { Text(t("网页标题（可选）", "Title (optional)")) }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(manualDescription, { manualDescription = it }, label = { Text(t("网页简介（可选）", "Page description (optional)")) }, minLines = 2, modifier = Modifier.fillMaxWidth())
                        DetailsFields(en,manualNote,manualTags,{manualNote=it},{manualTags=it})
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
                            if(normalized.hostName().isBlank()){status=t("请输入有效网址","Enter a valid URL");return@TextButton}
                            val item=SavedLink(normalized,manualTitle.trim().ifBlank { normalized },manualDescription.trim(),manualCategories.toList().ifEmpty { listOf("未分类") },note=manualNote.trim(),labels=manualTags.toTags(),trained=learn && manualCategories.isNotEmpty())
                            if(links.none { it.url.linkKey()==normalized.linkKey() }) {
                                updateLinks(listOf(item)+links);success=true
                                status=t("手动保存成功。","Saved manually.")
                            } else duplicate=item
                            showManualDialog = false
                        }
                    }) { Text(t("保存", "Save")) }
                },
                dismissButton = { TextButton(onClick = { showManualDialog = false }) { Text(t("取消", "Cancel")) } }
            )
        }

        if (editingLink != null) {
            val target = editingLink!!
            var note by remember(target) { mutableStateOf(target.note) }
            var tags by remember(target) { mutableStateOf(target.labels.joinToString(" ")) }
            AlertDialog(
                containerColor = scheme.surface.copy(alpha = dialogOpacity), tonalElevation = 0.dp,
                onDismissRequest = { editingLink = null },
                title = { Text(t("编辑网址分类", "Edit bookmark categories")) },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(target.title, style = MaterialTheme.typography.titleSmall)
                        DetailsFields(en,note,tags,{note=it},{tags=it})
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
                        updateLinks(links.map { if (it.url == target.url) it.copy(note=note.trim(),labels=tags.toTags(),trained=if(editLinkCategories.toSet()==target.categories.toSet())it.trained else learn && editLinkCategories.isNotEmpty(),categories = editLinkCategories.toList().ifEmpty { listOf("未分类") }) else it })
                        editingLink = null
                    }) { Text(t("保存", "Save")) }
                },
                dismissButton = { TextButton(onClick = { editingLink = null }) { Text(t("取消", "Cancel")) } }
            )
        }
    }
}
}



@Composable
private fun ReviewUnmatched(item: SavedLink, count: Int, categories: List<Category>, habits: Habits, en: Boolean,
                            surface: Color, finish: (List<String>?, Boolean) -> Unit) {
    fun t(zh: String, english: String) = if (en) english else zh
    val recommendations=remember(item,habits,categories){habits.suggest(item.title,item.url,categories)}
    val selected = remember(item.url) { mutableStateListOf<String>().apply { addAll((item.categories+recommendations.keys).distinct().filterNot { it=="未分类" }) } }
    val uncategorized = listOf("未分类")
    AlertDialog(onDismissRequest = {}, containerColor = surface, tonalElevation = 0.dp,
        title = { Text(if(recommendations.isEmpty())t("未匹配到分类，手动分类吗？", "No match. Choose categories?") else t("请确认推荐分类","Review suggestions")) },
        text = { key(item.url) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if(recommendations.isNotEmpty())Text(t("根据你的习惯 · ","From your choices · ")+recommendations.entries.joinToString { "${it.key} (${it.value})" })
                if (count > 1) Text(t("还有 $count 个待处理", "$count left to review"))
                Text(item.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (item.title != item.url) Text(item.url, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                if (categories.isEmpty()) Text(t("还没有分类，可先到「管理分类」创建。", "Create a collection in Manage first."))
                categories.forEach { c ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(c.name in selected, { if (it) selected.add(c.name) else selected.remove(c.name) })
                        Text(c.name)
                    }
                }
                if (count > 1) {
                    TextButton(onClick = { finish(uncategorized, true) }) {
                        Text(t("剩余全部存入未分类", "Save all remaining as uncategorized"))
                    }
                    TextButton(onClick = { finish(null, true) }) { Text(t("取消剩余导入", "Cancel remaining")) }
                }
            }
        } },
        confirmButton = { Button(enabled = selected.isNotEmpty(), onClick = { finish(selected.toList(), false) }) {
            Text(t("保存分类", "Save selection"))
        } },
        dismissButton = {
            TextButton(onClick = { finish(null, false) }) { Text(t("跳过", "Skip")) }
            TextButton(onClick = { finish(uncategorized, false) }) { Text(t("存入未分类", "Save uncategorized")) }
        })
}
