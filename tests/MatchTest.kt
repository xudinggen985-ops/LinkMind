data class Category(val name: String, val keywords: List<String>)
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

fun main() { val c = listOf(Category("A", listOf("★★★AI", "★ai", "★★教程", "普通")), Category("B", listOf("AI"))); val m = matches("AI 教程 普通", "AI", "https://ai.example", c); check(m.map { it.score } == listOf(9,1)); check(classify("none", "", "", c) == listOf("未分类")); println("PASS") }