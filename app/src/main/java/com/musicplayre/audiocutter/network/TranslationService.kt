package com.musicplayre.audiocutter.network

import android.text.Html
import android.util.Log
import com.musicplayre.audiocutter.models.Lyrics
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import org.json.JSONArray
import org.json.JSONObject

/** Translates lyric lines into the chosen language. */
object TranslationService {

    val languages = linkedMapOf(
        "" to "Original",
        "en" to "English",
        "hi" to "Hindi",
        "gu" to "Gujarati",
        "mr" to "Marathi",
        "pa" to "Punjabi",
        "es" to "Spanish",
        "fr" to "French"
    )

    fun translate(lyrics: Lyrics, language: String): Lyrics {
        if (language.isEmpty() || lyrics.isEmpty) return lyrics
        val source = lyrics.lines.map { it.text }
        val translated = try {
            translateInBatches(source, GOOGLE_BATCH) { google(it, language) }
        } catch (e: Exception) {
            Log.w(TAG, "Primary translation failed, using fallback", e)
            translateInBatches(source, FALLBACK_BATCH) { myMemory(it, language) }
        }
        return lyrics.copy(lines = lyrics.lines.mapIndexed { i, line -> line.copy(text = translated[i]) })
    }

    private fun translateInBatches(lines: List<String>, limit: Int, request: (String) -> String): List<String> {
        val translated = mutableListOf<String>()
        var batch = mutableListOf<String>()
        var length = 0
        fun flush() {
            if (batch.isEmpty()) return
            val result = request(batch.joinToString("\n")).split('\n')
            batch.forEachIndexed { i, original -> translated += result.getOrNull(i)?.trim()?.ifEmpty { null } ?: original }
            batch = mutableListOf()
            length = 0
        }
        lines.forEach { line ->
            val size = line.toByteArray().size
            if (length + size > limit) flush()
            batch += line
            length += size + 1
        }
        flush()
        return translated
    }

    private fun google(text: String, language: String): String {
        val body = get("https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=$language&dt=t&q=${encode(text)}")
        val parts = JSONArray(body).getJSONArray(0)
        return buildString { for (i in 0 until parts.length()) append(parts.getJSONArray(i).optString(0)) }
    }

    private fun myMemory(text: String, language: String): String {
        val source = sourceLanguage(text)
        if (source == language) return text
        val pair = encode("$source|$language")
        val json = JSONObject(get("https://api.mymemory.translated.net/get?q=${encode(text)}&langpair=$pair"))
        if (json.optInt("responseStatus") != 200) throw IOException(json.optString("responseDetails"))
        val result = json.getJSONObject("responseData").getString("translatedText")
        return Html.fromHtml(result.replace("\n", "<br>"), Html.FROM_HTML_MODE_LEGACY).toString()
    }

    private fun sourceLanguage(text: String): String {
        for (c in text) {
            when (Character.UnicodeBlock.of(c)) {
                Character.UnicodeBlock.DEVANAGARI -> return "hi"
                Character.UnicodeBlock.GUJARATI -> return "gu"
                Character.UnicodeBlock.GURMUKHI -> return "pa"
                else -> Unit
            }
        }
        return "en"
    }

    private fun get(address: String): String {
        val connection = URL(address).openConnection() as HttpURLConnection
        connection.connectTimeout = TIMEOUT_MS
        connection.readTimeout = TIMEOUT_MS
        connection.setRequestProperty("User-Agent", USER_AGENT)
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IOException("HTTP $code")
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private fun encode(value: String) = URLEncoder.encode(value, "UTF-8")

    private const val TAG = "TranslationService"
    private const val USER_AGENT = "Mozilla/5.0 (Linux; Android 12) AppleWebKit/537.36 Chrome/120.0 Mobile Safari/537.36"
    private const val GOOGLE_BATCH = 1200
    private const val FALLBACK_BATCH = 450
    private const val TIMEOUT_MS = 8000
}
