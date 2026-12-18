package com.example.video

import android.content.Context
import java.util.Locale

/** A source language. Choosing one never starts a download or selects a translation target. */
data class CaptionLanguage(val label: String, val tag: String?) {
    val base: String? get() = tag?.let { Locale.forLanguageTag(it).language }
    val isHindi: Boolean get() = base == "hi"
    val isEnglish: Boolean get() = base == "en"
    val token: Long? get() = when (base) {
        "en" -> 50259L
        else -> null
    }

    fun save(context: Context) = preferences(context).edit()
        .putString("source_language", tag ?: "AUTOMATIC").apply()

    companion object {
        val AUTOMATIC = CaptionLanguage("Automatic", null)
        val HINDI = CaptionLanguage("Hindi, India", "hi-IN")
        val ENGLISH = CaptionLanguage("English, United States", "en-US")

        fun fromTag(tag: String): CaptionLanguage? {
            val locale = Locale.forLanguageTag(tag.replace('_', '-'))
            if (locale.language.isBlank() || locale.language == "und") return null
            val normal = locale.toLanguageTag()
            if (normal == "hi-IN") return HINDI
            if (normal == "en-US") return ENGLISH
            return CaptionLanguage(locale.getDisplayName(Locale.ENGLISH).ifBlank { normal }, normal)
        }

        fun catalog(additional: List<String> = emptyList()): List<CaptionLanguage> =
            listOf(AUTOMATIC, HINDI, ENGLISH) +
                (Locale.getAvailableLocales().map { it.toLanguageTag() } + additional)
                    .mapNotNull(::fromTag).distinctBy { it.tag }
                    .filter { it != HINDI && it != ENGLISH }.sortedBy { it.label.lowercase(Locale.ROOT) }

        private fun preferences(context: Context) = context.getSharedPreferences("video_caption_style", Context.MODE_PRIVATE)

        fun load(context: Context): CaptionLanguage = when (val saved = preferences(context).getString("source_language", null)) {
            null, "AUTOMATIC" -> AUTOMATIC
            "HINDI" -> HINDI
            "ENGLISH" -> ENGLISH
            else -> fromTag(saved) ?: AUTOMATIC
        }
    }
}
