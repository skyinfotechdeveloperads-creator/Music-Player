package com.musicplayre.audiocutter.repository

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import com.musicplayre.audiocutter.models.Lyrics
import com.musicplayre.audiocutter.models.Song
import java.io.DataInputStream
import java.io.IOException
import java.nio.charset.Charset

/** Reads lyrics saved by the user or embedded in the song file. */
class LyricsRepository(private val context: Context) {

    private val library = LibraryRepository(context)

    fun load(song: Song): Lyrics {
        val raw = library.customLyrics(song.id) ?: try {
            readEmbedded(song.id)
        } catch (e: IOException) {
            null
        } catch (e: RuntimeException) {
            null
        }
        return Lyrics.parse(raw.orEmpty())
    }

    fun save(song: Song, text: String) = library.saveLyrics(song.id, text)

    private fun readEmbedded(songId: Long): String? {
        val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, songId)
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val input = DataInputStream(stream.buffered())
            val header = ByteArray(10)
            input.readFully(header)
            if (String(header, 0, 3, Charsets.ISO_8859_1) != "ID3") return null
            val version = header[3].toInt()
            if (version !in 3..4) return null
            val size = syncSafe(header, 6)
            if (size <= 0 || size > MAX_TAG_SIZE) return null
            val tag = ByteArray(size)
            input.readFully(tag)

            var offset = 0
            if (header[5].toInt() and 0x40 != 0) {
                offset = if (version == 4) syncSafe(tag, 0) else int32(tag, 0) + 4
            }
            while (offset + 10 <= tag.size) {
                val id = String(tag, offset, 4, Charsets.ISO_8859_1)
                if (id[0] == '\u0000') break
                val frameSize = if (version == 4) syncSafe(tag, offset + 4) else int32(tag, offset + 4)
                val start = offset + 10
                if (frameSize <= 0 || start + frameSize > tag.size) break
                if (id == "USLT") return decodeUslt(tag.copyOfRange(start, start + frameSize))
                offset = start + frameSize
            }
        }
        return null
    }

    private fun decodeUslt(frame: ByteArray): String? {
        if (frame.size < 5) return null
        val encoding = frame[0].toInt()
        val charset: Charset = when (encoding) {
            1 -> Charsets.UTF_16
            2 -> Charsets.UTF_16BE
            3 -> Charsets.UTF_8
            else -> Charsets.ISO_8859_1
        }
        val wide = encoding == 1 || encoding == 2
        var i = 4
        if (wide) {
            while (i + 1 < frame.size && (frame[i].toInt() != 0 || frame[i + 1].toInt() != 0)) i += 2
            i += 2
        } else {
            while (i < frame.size && frame[i].toInt() != 0) i++
            i++
        }
        if (i >= frame.size) return null
        return String(frame, i, frame.size - i, charset).trim('\u0000', ' ', '\n')
    }

    private fun syncSafe(b: ByteArray, o: Int) =
        (b[o].toInt() and 0x7f shl 21) or (b[o + 1].toInt() and 0x7f shl 14) or
            (b[o + 2].toInt() and 0x7f shl 7) or (b[o + 3].toInt() and 0x7f)

    private fun int32(b: ByteArray, o: Int) =
        (b[o].toInt() and 0xff shl 24) or (b[o + 1].toInt() and 0xff shl 16) or
            (b[o + 2].toInt() and 0xff shl 8) or (b[o + 3].toInt() and 0xff)

    private companion object {
        const val MAX_TAG_SIZE = 16 * 1024 * 1024
    }
}
