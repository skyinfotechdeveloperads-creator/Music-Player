package com.musicplayre.audiocutter.models

data class LyricLine(val timeMs: Int, val text: String)

data class Lyrics(val lines: List<LyricLine>, val synced: Boolean) {

    val isEmpty: Boolean get() = lines.isEmpty()

    fun toPlainText() = lines.joinToString("\n") { it.text }

    companion object {
        private val TIMESTAMP = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")

        fun parse(raw: String): Lyrics {
            val rows = raw.replace("\r", "").split('\n')
            val timed = mutableListOf<LyricLine>()
            rows.forEach { row ->
                val stamps = TIMESTAMP.findAll(row).toList()
                if (stamps.isEmpty()) return@forEach
                val text = row.replace(TIMESTAMP, "").trim()
                if (text.isEmpty()) return@forEach
                stamps.forEach { match ->
                    val (min, sec, frac) = match.destructured
                    val millis = frac.padEnd(3, '0').take(3).toInt()
                    timed += LyricLine(min.toInt() * 60_000 + sec.toInt() * 1000 + millis, text)
                }
            }
            if (timed.isNotEmpty()) return Lyrics(timed.sortedBy { it.timeMs }, synced = true)
            return Lyrics(rows.map { it.trim() }.filter { it.isNotEmpty() }.map { LyricLine(-1, it) }, synced = false)
        }
    }
}
