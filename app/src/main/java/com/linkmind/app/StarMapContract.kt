package com.linkmind.app

/**
 * Stable, UI-independent contract for the V2.1 Star Map feature.
 *
 * V2.0 deliberately defines only the data boundary. Rendering, navigation and
 * gesture handling will be implemented in V2.1 without coupling them to the
 * bookmark home screen.
 */
data class StarMapNode(
    val id: String,
    val title: String,
    val url: String,
    val categoryIds: List<String>
)

data class StarMapEdge(
    val fromNodeId: String,
    val toNodeId: String,
    val relation: Relation
) {
    enum class Relation { SHARED_CATEGORY, USER_DEFINED }
}

data class StarMapSnapshot(
    val nodes: List<StarMapNode>,
    val edges: List<StarMapEdge>
)
