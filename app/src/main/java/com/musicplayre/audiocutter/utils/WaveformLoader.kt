package com.musicplayre.audiocutter.utils

import android.content.ContentUris
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.provider.MediaStore
import com.musicplayre.audiocutter.models.Song
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/** Reads the loudness of a song at evenly spaced points. */
object WaveformLoader {

    fun load(context: Context, song: Song, count: Int, cancelled: () -> Boolean): FloatArray? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        return try {
            val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, song.id)
            extractor.setDataSource(context, uri, null)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return null
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION)
            else song.duration * 1000
            val decoder = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            codec = decoder
            decoder.configure(format, null, null, 0)
            decoder.start()
            val info = MediaCodec.BufferInfo()
            val levels = FloatArray(count)
            for (i in 0 until count) {
                if (cancelled()) return null
                extractor.seekTo(durationUs * i / count, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                decoder.flush()
                var level = 0f
                var outputs = 0
                var tries = 0
                while (outputs < 3 && tries++ < 40) {
                    val input = decoder.dequeueInputBuffer(TIMEOUT_US)
                    if (input >= 0) {
                        val buffer = decoder.getInputBuffer(input)!!
                        val size = extractor.readSampleData(buffer, 0)
                        if (size < 0) {
                            decoder.queueInputBuffer(input, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        } else {
                            decoder.queueInputBuffer(input, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                    val output = decoder.dequeueOutputBuffer(info, TIMEOUT_US)
                    if (output >= 0) {
                        val samples = decoder.getOutputBuffer(output)!!.order(ByteOrder.nativeOrder()).asShortBuffer()
                        var sum = 0.0
                        var n = 0
                        val limit = info.size / 2
                        var s = 0
                        while (s < limit) {
                            val v = samples.get(s).toDouble()
                            sum += v * v
                            n++
                            s += 4
                        }
                        if (n > 0) level = max(level, sqrt(sum / n).toFloat())
                        decoder.releaseOutputBuffer(output, false)
                        outputs++
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                    }
                }
                levels[i] = abs(level)
            }
            val peak = levels.maxOrNull()?.takeIf { it > 0f } ?: return null
            FloatArray(count) { (levels[it] / peak).coerceIn(0.04f, 1f) }
        } catch (e: Exception) {
            null
        } finally {
            try { codec?.release() } catch (_: Exception) {}
            extractor.release()
        }
    }

    private const val TIMEOUT_US = 5_000L
}
