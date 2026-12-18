package com.example.video

import android.content.Context

/** Spoken source language, not a translation target. */
enum class CaptionLanguage(val label: String, val tag: String?, val token: Long?) {
    AUTOMATIC("Automatic", null, null),
    HINDI("Hindi", "hi-IN", 50276L),
    ENGLISH("English", "en-US", 50259L);

    fun save(context: Context) = preferences(context).edit().putString("source_language", name).apply()

    companion object {
        private fun preferences(context: Context) = context.getSharedPreferences("video_caption_style", Context.MODE_PRIVATE)

        fun load(context: Context): CaptionLanguage {
            val latest = preferences(context).getString("source_language", null)
            return entries.firstOrNull { it.name == latest } ?: AUTOMATIC
        }
    }
}
