package com.linkmind.app

import org.json.JSONArray

enum class Shelf { ALL, LATER, PINNED }

fun List<SavedLink>.onShelf(shelf: Shelf) = when(shelf) {
    Shelf.ALL -> this
    Shelf.LATER -> filter { it.later }
    Shelf.PINNED -> filter { it.pinned }
}

fun previewMerge(existing: List<SavedLink>, incoming: JSONArray): Pair<Int,Int> {
    val keys = existing.mapTo(hashSetOf()) { it.url.linkKey() }
    val added = (0 until incoming.length()).count { i ->
        val url = incoming.optJSONObject(i)?.optString("url").orEmpty()
        require(url.startsWith("https://") || url.startsWith("http://"))
        keys.add(url.linkKey())
    }
    return added to incoming.length() - added
}
