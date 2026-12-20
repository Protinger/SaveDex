package com.savedex.app.sprites

data class SpriteKey(
    val species: Int,
    val form: Int,
    val shiny: Boolean,
    val female: Boolean,
)

data class SpriteDownloadState(
    val running: Boolean = false,
    /** Images processed so far, including the failed ones. */
    val done: Int = 0,
    val total: Int = 0,
    val failed: Int = 0,
    val cachedBytes: Long = 0,
)
