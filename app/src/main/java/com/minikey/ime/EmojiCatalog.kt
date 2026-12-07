package com.minikey.ime

import android.content.Context
import android.graphics.Typeface

data class EmojiEntry(val group: String, val value: String, val name: String)
object EmojiCatalog {
    @Volatile private var cached: List<EmojiEntry>? = null
    @Volatile private var cachedFont: Typeface? = null
    @Synchronized fun load(context: Context): List<EmojiEntry> {
        cached?.let { return it }
        return context.assets.open("emoji_catalog.tsv").bufferedReader(Charsets.UTF_8).useLines { lines ->
            lines.mapNotNull { line ->
                val parts = line.split('\t', limit = 3)
                if (parts.size == 3) EmojiEntry(parts[0], parts[1], parts[2]) else null
            }.toList()
        }.also { cached = it }
    }
    @Synchronized fun font(context: Context): Typeface =
        cachedFont ?: context.resources.getFont(R.font.noto_color_emoji).also { cachedFont = it }
}
