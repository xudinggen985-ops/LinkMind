package com.linkmind.app

/**
 * Core persisted domain models shared by the UI, import/export, classification,
 * health checks and future V2.0 features.
 *
 * Keep defaults backward-compatible with V1.x JSON records.
 */
data class Category(
    val name: String,
    val keywords: List<String>,
    val symbol: String = "",
    val color: String = ""
)

data class SavedLink(
    val url: String,
    val title: String,
    val description: String,
    val categories: List<String>,
    val addedAt: Long = System.currentTimeMillis(),
    val pinned: Boolean = false,
    val note: String = "",
    val labels: List<String> = emptyList(),
    val trained: Boolean = false
)
