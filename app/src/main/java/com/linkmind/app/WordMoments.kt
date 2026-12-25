package com.linkmind.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog

import kotlinx.coroutines.*

private data class StudyWord(
    val word: String, val pos: String, val zh: String, val en: String,
    val phrase: String, val phraseZh: String, val example: String, val exampleZh: String,
    val contextZh: String, val contextEn: String, val groups: Set<String>
)
private fun w(word: String, pos: String, zh: String, en: String, phrase: String, phraseZh: String,
              example: String, exampleZh: String, sceneZh: String, sceneEn: String, vararg group: String) =
    StudyWord(word, pos, zh, en, phrase, phraseZh, example, exampleZh, sceneZh, sceneEn, group.toSet())

// Original practice examples. Categories are approximate study levels, not official exhaustive exam lists.
private val studyWords = listOf(
    w("explore","v.","探索","to investigate or discover","explore an idea","探索一个想法","We explored a new way to organize our notes.","我们探索了一种整理笔记的新方法。","谈论发现和尝试时。","When discussing discovery or trying something new.","gaokao","ielts"),
    w("achieve","v.","实现；取得","to succeed in reaching a goal","achieve a goal","实现目标","Small steps can help you achieve your goal.","小步前进可以帮助你实现目标。","描述目标和成果时。","When describing goals and results.","gaokao","ielts"),
    w("improve","v.","改善；提高","to make something better","improve a skill","提高一项技能","Reading aloud can improve your pronunciation.","朗读能改善你的发音。","谈论学习进步时。","When talking about learning progress.","gaokao"),
    w("consider","v.","考虑","to think carefully about","consider an option","考虑一个选择","Let's consider another option before we decide.","决定之前，我们再考虑一个选择吧。","做决定或提出建议时。","When making a decision or giving advice.","gaokao","ielts"),
    w("encourage","v.","鼓励","to give someone confidence or support","encourage a friend","鼓励朋友","Her teacher encouraged her to keep practicing.","她的老师鼓励她继续练习。","表达支持和鼓励时。","When expressing support or encouragement.","gaokao"),
    w("opportunity","n.","机会","a chance to do something","an opportunity to learn","学习的机会","The project gave me an opportunity to learn.","这个项目给了我一个学习的机会。","谈论机会和经历时。","When discussing opportunities and experiences.","gaokao","ielts"),
    w("challenge","n.","挑战","a difficult task or situation","face a challenge","面对挑战","Learning a new skill can be a challenge.","学习一项新技能可能是一项挑战。","描述困难和成长时。","When describing difficulties and growth.","gaokao","ielts"),
    w("connect","v.","连接；联系","to join or link things","connect ideas","联系不同观点","The diagram helps us connect these ideas.","这张图帮助我们把这些观点联系起来。","谈论联系和关系时。","When discussing connections and relationships.","gaokao"),
    w("reflect","v.","反思；反映","to think carefully about an experience","reflect on experience","反思经历","Take a moment to reflect on what you learned.","花点时间想想你学到了什么。","写作中讨论反思时。","When discussing reflection in writing.","gaokao","ielts"),
    w("creative","adj.","有创造力的","able to produce original ideas","a creative solution","有创意的解决方案","They found a creative solution to the problem.","他们找到了一个有创意的解决方案。","描述想法、作品或方法时。","When describing ideas, work or methods.","gaokao"),
    w("adapt","v.","适应；调整","to change to suit a situation","adapt to change","适应变化","Students learn to adapt to new situations.","学生们学会适应新情况。","谈论变化和适应时。","When discussing change and adjustment.","gaokao","ielts","toefl"),
    w("benefit","n.","益处；好处","an advantage or helpful effect","a benefit of reading","阅读的好处","One benefit of reading is learning new words.","阅读的一个好处是能学习新单词。","议论文中说明优点时。","When describing advantages in an essay.","gaokao","ielts"),
    w("maintain","v.","维持；保持","to keep something in good condition","maintain a habit","保持一个习惯","A simple schedule can help maintain the habit.","简单的日程安排有助于保持这个习惯。","谈论习惯或维护状态时。","When discussing habits or maintaining a condition.","gaokao","ielts","toefl"),
    w("evidence","n.","证据","information supporting a claim","strong evidence","有力的证据","The report provides evidence for the claim.","这份报告为这一说法提供了证据。","论证观点或分析资料时。","When supporting a claim or analyzing sources.","gaokao","ielts","toefl"),
    w("approach","n.","方法；途径","a way of dealing with something","a practical approach","一个实用的方法","We need a practical approach to the task.","我们需要一个处理这项任务的实用方法。","描述解决问题的方法时。","When describing a way to solve a problem.","gaokao","ielts","toefl"),
    w("analyze","v.","分析","to examine something carefully","analyze the results","分析结果","The students analyzed the results together.","学生们一起分析了结果。","学术讨论或考试写作中。","In academic discussion or exam writing.","ielts","toefl"),
    w("significant","adj.","重要的；显著的","important or noticeable","a significant change","显著的变化","The study showed a significant change.","研究显示出了显著变化。","描述重要结果或变化时。","When describing important results or changes.","ielts","toefl"),
    w("sustainable","adj.","可持续的","able to continue without exhausting resources","sustainable development","可持续发展","The city is exploring sustainable transport.","这座城市正在探索可持续的交通方式。","环境与城市发展话题中。","In environmental and urban-development topics.","ielts","toefl"),
    w("resource","n.","资源","something useful that can be used","learning resources","学习资源","The library provides useful learning resources.","图书馆提供有用的学习资源。","教育、环境或资源管理话题中。","In education, environment or resource management.","gaokao","ielts","toefl"),
    w("evaluate","v.","评估","to judge the quality or value of something","evaluate a plan","评估一项计划","We should evaluate the plan after the trial.","试行之后，我们应该评估这项计划。","评估方案或证据时。","When assessing plans or evidence.","ielts","toefl"),
    w("contribute","v.","贡献；促成","to help bring about a result","contribute to a project","为项目作贡献","Everyone can contribute to the project.","每个人都可以为这个项目作贡献。","讨论合作或影响因素时。","When discussing collaboration or influences.","gaokao","ielts","toefl"),
    w("perspective","n.","观点；视角","a particular way of thinking about something","a different perspective","不同的视角","Travel can offer a different perspective.","旅行能带来不同的视角。","比较不同观点时。","When comparing viewpoints.","ielts","toefl"),
    w("indicate","v.","表明；显示","to show or suggest","indicate a trend","表明一种趋势","The results indicate a gradual improvement.","结果表明情况在逐渐改善。","描述图表或研究结果时。","When describing charts or research findings.","ielts","toefl"),
    w("essential","adj.","必要的；至关重要的","completely necessary","an essential skill","一项必要的技能","Clear communication is an essential skill.","清晰的沟通是一项必要的技能。","强调重要性时。","When emphasizing necessity or importance.","gaokao","ielts","toefl"),
    w("complex","adj.","复杂的","made of many connected parts","a complex issue","一个复杂的问题","Climate change is a complex issue.","气候变化是一个复杂的问题。","讨论复杂问题时。","When discussing complex issues.","ielts","toefl"),
    w("identify","v.","识别；确定","to recognize or establish what something is","identify a problem","找出问题","First, identify the main problem.","首先找出主要问题。","描述分析问题的步骤时。","When outlining steps in problem analysis.","ielts","toefl"),
    w("establish","v.","建立；确立","to create or set up","establish a routine","建立一个日常习惯","She established a regular reading routine.","她养成了定期阅读的习惯。","说明建立制度或习惯时。","When describing the creation of systems or routines.","ielts","toefl"),
    w("interpret","v.","解释；理解","to explain the meaning of something","interpret the data","解读数据","Different readers may interpret the data differently.","不同的读者可能会对数据有不同的解读。","分析数据或文章时。","When analyzing data or texts.","ielts","toefl"),
    w("reliable","adj.","可靠的","able to be trusted","a reliable source","可靠的来源","Use a reliable source to check the information.","使用可靠的来源来核实信息。","评价信息来源时。","When evaluating sources of information.","gaokao","ielts","toefl"),
    w("evolve","v.","逐渐发展；演变","to develop gradually over time","evolve over time","随着时间演变","The project continued to evolve over time.","这个项目随着时间不断发展。","描述长期变化时。","When describing gradual change.","ielts","toefl")
)

private val decks = listOf("gaokao", "ielts", "toefl")
private const val packLimit = 64 * 1024
private const val packRoot = "https://raw.githubusercontent.com/xudinggen985-ops/LinkMind/linkmind-1.7.3/words/"

private fun parseDeck(bytes: ByteArray, id: String): List<StudyWord> {
    require(id in decks && bytes.size in 1..packLimit)
    val lines = bytes.toString(Charsets.UTF_8).lineSequence().filter { it.isNotBlank() }.take(201).toList()
    require(lines.size in 1..200)
    return lines.map { row ->
        val f = row.split('\t')
        require(f.size == 10 && f.all { it.isNotBlank() && it.length <= 300 } && f[0].length <= 50)
        w(f[0], f[1], f[2], f[3], f[4], f[5], f[6], f[7], f[8], f[9], id)
    }
}

private fun getDeck(dir: java.io.File, id: String, force: Boolean): List<StudyWord> {
    require(id in decks)
    val file = java.io.File(dir, "study-$id.tsv")
    val cached = runCatching { require(file.length() in 1L..packLimit.toLong()); parseDeck(file.readBytes(), id) }.getOrNull()
    if (!force && cached != null && System.currentTimeMillis() - file.lastModified() in 0L..86400000L) return cached
    return try {
        val connection = java.net.URL("$packRoot$id.tsv").openConnection() as javax.net.ssl.HttpsURLConnection
        val bytes = try {
            connection.connectTimeout = 4000
            connection.readTimeout = 5000
            connection.instanceFollowRedirects = false
            require(connection.responseCode == 200 && connection.contentLengthLong <= packLimit)
            connection.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(4096)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    require(out.size() + n <= packLimit)
                    out.write(buffer, 0, n)
                }
                out.toByteArray()
            }
        } finally { connection.disconnect() }
        val parsed = parseDeck(bytes, id)
        val tmp = java.io.File.createTempFile("deck", ".tmp", dir)
        try { tmp.writeBytes(bytes); check(tmp.renameTo(file)) } finally { tmp.delete() }
        parsed
    } catch (_: Exception) { cached.orEmpty() }
}

@Composable
fun WordMoments(en: Boolean,manage:Boolean=false) {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("word_moments", 0) }
    var group by remember { mutableStateOf(prefs.getString("group", "all") ?: "all") }
    var expanded by remember { mutableStateOf(false) }
    var selecting by remember { mutableStateOf(manage) }
    fun t(zh: String, english: String) = if (en) english else zh
    var offline by remember(group) {mutableStateOf<List<StudyWord>?>(null)}
    LaunchedEffect(group) {
        val ids=decks.filter { group=="all" || it==group }
        offline=withContext(Dispatchers.IO) { ids.flatMap { id ->
            ctx.assets.open("$id.tsv").bufferedReader().useLines { rows-> rows.map { row->
                val a=row.split('\t')
                w(a[0],a[1],a[2],a[3],a[4],a[5],a[6],a[7],a[8],a[9],id)
            }.toList() }
        } }
    }
    var online by remember { mutableStateOf(prefs.getBoolean("online", false)) }
    var retry by remember { mutableIntStateOf(0) }
    var extra by remember(group, online) { mutableStateOf(emptyList<StudyWord>()) }
    var loading by remember(group, online) { mutableStateOf(online) }
    LaunchedEffect(group, online, retry) {
        if (online) {
            loading = true
            val ids = decks.filter { group == "all" || it == group }
            val force = retry > 0
            extra = withContext(Dispatchers.IO) {
                ids.map { id -> async { getDeck(ctx.cacheDir, id, force) } }.awaitAll().flatten()
            }
            loading = false
        }
    }
    if(offline==null){LinearProgressIndicator(Modifier.fillMaxWidth());return}
    val eligible = remember(group, extra,offline) {
        (studyWords.filter { group == "all" || group in it.groups } + offline.orEmpty() + extra).distinctBy { it.word.lowercase() }
    }
    var chosen by remember(group) { mutableStateOf(prefs.getString("last_$group", prefs.getString("word", "")) ?: "") }
    var seen by remember(group) { mutableStateOf(prefs.getStringSet("seen_$group", emptySet()).orEmpty().toSet()) }
    val current = eligible.firstOrNull { it.word == chosen } ?: eligible.firstOrNull { it.word !in seen } ?: eligible.first()
    fun record(word: String, history: Set<String>) {
        chosen = word
        seen = history + word
        prefs.edit().putString("last_$group", word).putStringSet("seen_$group", seen).apply()
    }
    LaunchedEffect(group, current.word, loading) {
        if (!loading && (current.word != chosen || current.word !in seen)) record(current.word, seen)
    }
    fun refresh() {
        val history = seen + current.word
        val remaining = eligible.filter { it.word !in history }
        val options = remaining.ifEmpty { eligible.filter { it.word != current.word }.ifEmpty { eligible } }
        record(options.random().word, if (remaining.isEmpty()) emptySet() else history)
    }
    var reset by remember { mutableStateOf(false) }
    if(reset)AlertDialog(onDismissRequest={reset=false},title={Text(t("重新开始当前词库？","Restart this deck?"))},confirmButton={TextButton({record(current.word,emptySet());reset=false}){Text(t("重新开始","Restart"))}},dismissButton={TextButton({reset=false}){Text(t("取消","Cancel"))}})
    if(manage){
        val n=eligible.count {it.word in seen}
        Group(t("本轮进度","This round"),true){
            Text(t("已浏览 $n / ${eligible.size} · 剩余 ${eligible.size-n}","Seen $n / ${eligible.size} · ${eligible.size-n} left"))
            LinearProgressIndicator(progress={n.toFloat()/eligible.size},modifier=Modifier.fillMaxWidth())
            TextButton({reset=true}){Text(t("重置当前词库进度","Restart current deck"))}
            TextButton(enabled=!loading,onClick={
                online=false;retry=0;extra=emptyList()
                prefs.edit().putBoolean("online",false).apply()
                decks.forEach {java.io.File(ctx.cacheDir,"study-$it.tsv").delete()}
            }){Text(t("清除下载缓存并关闭联网","Clear cache and turn off downloads"))}
        }
    }
    ElevatedCard(modifier = Modifier.fillMaxWidth().animateContentSize(), shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(7.dp))
                Text(t("单词时光", "Word moment"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                TextButton(onClick = { selecting = !selecting }) { Text(when(group) {
                    "gaokao" -> t("高考", "Gaokao"); "ielts" -> "IELTS"; "toefl" -> "TOEFL"; else -> t("混合", "Mixed")
                }) }
                IconButton(onClick = { refresh() }) { Icon(Icons.Default.Refresh, t("换一个单词", "Refresh word")) }
            }
            AnimatedVisibility(selecting) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(t("按需下载词包", "Download word packs"), Modifier.weight(1f))
                        ToneSwitch(checked = online, onCheckedChange = {
                            online = it; retry = 0; prefs.edit().putBoolean("online", it).apply()
                        })
                    }
                    if (online) TextButton(enabled = !loading, onClick = { retry++ }) {
                        Text(t("更新词包", "Update packs"))
                    }
                    listOf("all" to t("混合词汇", "Mixed"), "gaokao" to t("高考词汇精选", "Gaokao selection"),
                        "ielts" to t("雅思词汇精选", "IELTS selection"), "toefl" to t("托福词汇精选", "TOEFL selection")).forEach { (id, label) ->
                        TextButton(onClick = { retry = 0; group = id; prefs.edit().putString("group", id).apply(); selecting = false }) { Text(label) }
                    }
                }
            }
            if (online) Text(when {
                loading -> t("正在加载词包…", "Loading packs…")
                extra.isEmpty() -> t("词包不可用，已使用内置词库", "Packs unavailable. Using built-in words.")
                else -> t("内置 + 缓存 · ${eligible.size} 词", "Built-in + cached · ${eligible.size} words")
            }, style = MaterialTheme.typography.labelSmall)
            Column(Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(vertical = 4.dp)) {
                Text(current.word, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text("${current.pos}  ${if (en) current.en else current.zh}", style = MaterialTheme.typography.bodyMedium)
                Text(if (expanded) t("点击收起", "Tap to collapse") else t("点击查看用法", "Tap for usage"), style = MaterialTheme.typography.labelSmall)
            }
            AnimatedVisibility(expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider()
                    Text(t("相关短语", "Phrase"), style = MaterialTheme.typography.labelLarge)
                    Text(current.phrase + if (en) "" else " · ${current.phraseZh}")
                    Text(t("例句", "Example"), style = MaterialTheme.typography.labelLarge)
                    Text(current.example)
                    if (!en) Text(current.exampleZh, style = MaterialTheme.typography.bodySmall)
                    Text(t("使用场景", "When to use it"), style = MaterialTheme.typography.labelLarge)
                    Text(if (en) current.contextEn else current.contextZh)
                    Text(t("精选词条：本分类 ${eligible.size} 词；非完整官方词表。", "Selection: ${eligible.size} words; not an exhaustive official list."),
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
fun AnniversaryCard(en: Boolean, onClose: () -> Unit) {
    fun t(zh: String, english: String) = if (en) english else zh
    Dialog(onDismissRequest = onClose) {
        Surface(shape = RoundedCornerShape(28.dp), tonalElevation = 8.dp, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                CatMark(78,1)
                Text("2.0   /   LIQUID",style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.primary)
                Text("LinkMind", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(t("第一个想法，也值得被收藏。", "A first idea is worth keeping."), style = MaterialTheme.typography.titleMedium)
                HorizontalDivider()
                Text(t("从一个整理网址的小念头开始，到拥有属于自己的颜色、背景与收藏空间。谢谢你一路上的想法与耐心。",
                    "From a small idea for organizing links to a space with its own colors, background and collection. Thank you for every idea along the way."),
                    style = MaterialTheme.typography.bodyMedium)
                Text("LoneRanger_X  ×  ChatGPT", style = MaterialTheme.typography.labelLarge)
                Text(t("2026 · 持续创造", "2026 · Keep creating"), style = MaterialTheme.typography.labelMedium)
                Album(en)
                TextButton(onClick = onClose) { Text(t("收好这份纪念", "Keep this moment")) }
            }
        }
    }
}
