package com.musicplayre.audiocutter.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.recyclerview.widget.RecyclerView
import com.musicplayre.audiocutter.models.Song
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.ui.components.WaveformView
import com.musicplayre.audiocutter.utils.Animations

/** Numbered song list shown on the album screen. */
class AlbumSongAdapter(
    private val songs: List<Song>,
    private val onSongClick: (Int) -> Unit,
    private val onMoreClick: (Song) -> Unit
) : RecyclerView.Adapter<AlbumSongAdapter.Holder>() {

    private var currentId: Long? = null
    private var isPlaying = false
    private var waveformEnabled = true
    private var numberWidth = 0

    fun setPlayback(songId: Long?, playing: Boolean, waveform: Boolean) {
        if (songId == currentId && playing == isPlaying && waveform == waveformEnabled) return
        val previous = currentId
        currentId = songId
        isPlaying = playing
        waveformEnabled = waveform
        setOf(previous, songId).forEach { id ->
            val position = songs.indexOfFirst { it.id == id }
            if (position >= 0) notifyItemChanged(position, PAYLOAD_PLAYBACK)
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val holder = Holder(LayoutInflater.from(parent.context).inflate(R.layout.item_album_song, parent, false))
        if (numberWidth == 0) {
            val context = parent.context
            val density = context.resources.displayMetrics.density
            val widest = holder.number.paint.measureText(context.getString(R.string.album_track_number, songs.size))
            numberWidth = maxOf((19.5f * density).toInt(), (widest + 6 * density).toInt())
        }
        holder.number.updateLayoutParams { width = numberWidth }
        holder.artist.updateLayoutParams<ViewGroup.MarginLayoutParams> { marginStart = numberWidth }
        return holder
    }

    override fun onBindViewHolder(holder: Holder, position: Int, payloads: MutableList<Any>) {
        if (payloads.contains(PAYLOAD_PLAYBACK)) bindPlayback(holder, songs[position], animate = true)
        else onBindViewHolder(holder, position)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val song = songs[position]
        holder.number.text = holder.itemView.context.getString(R.string.album_track_number, position + 1)
        holder.title.text = song.title
        holder.artist.text = song.artist
        holder.content.setOnClickListener { onSongClick(position) }
        holder.content.setOnLongClickListener {
            onMoreClick(song)
            true
        }
        holder.more.setOnClickListener { onMoreClick(song) }
        bindPlayback(holder, song, animate = false)
    }

    private fun bindPlayback(holder: Holder, song: Song, animate: Boolean) {
        val current = song.id == currentId
        holder.waveform.animate = current && isPlaying && waveformEnabled
        val highlight = holder.playing
        highlight.animate().cancel()
        if (animate && current) {
            if (!highlight.isVisible) highlight.alpha = 0f
            highlight.isVisible = true
            highlight.animate().alpha(1f).setDuration(300).setInterpolator(Animations.smooth).withEndAction(null).start()
        } else if (animate && highlight.isVisible) {
            highlight.animate().alpha(0f).setDuration(220).withEndAction {
                highlight.isVisible = false
                highlight.alpha = 1f
            }.start()
        } else {
            highlight.alpha = 1f
            highlight.isVisible = current
        }
    }

    override fun onViewRecycled(holder: Holder) {
        holder.waveform.animate = false
    }

    override fun getItemCount() = songs.size

    class Holder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val content: View = itemView.findViewById(R.id.item_content)
        val number: TextView = itemView.findViewById(R.id.song_number)
        val title: TextView = itemView.findViewById(R.id.song_title)
        val artist: TextView = itemView.findViewById(R.id.song_artist)
        val more: View = itemView.findViewById(R.id.song_more)
        val playing: View = itemView.findViewById(R.id.song_playing)
        val waveform: WaveformView = itemView.findViewById(R.id.song_waveform)
    }

    private companion object {
        const val PAYLOAD_PLAYBACK = "playback"
    }
}
