package com.musicplayre.audiocutter.adapters

import android.annotation.SuppressLint
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.musicplayre.audiocutter.models.Song
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.ui.components.SongArtworkView
import com.musicplayre.audiocutter.ui.components.WaveformView
import com.musicplayre.audiocutter.utils.Animations
import com.musicplayre.audiocutter.utils.ArtworkLoader

/** Playlist songs that can be dragged into a new order. */
class PlaylistSongAdapter(
    private val artwork: ArtworkLoader,
    private val onSongClick: (Song) -> Unit,
    private val onMoreClick: (Song) -> Unit,
    private val onDragStart: (RecyclerView.ViewHolder) -> Unit
) : RecyclerView.Adapter<PlaylistSongAdapter.Holder>() {

    private val items = mutableListOf<Song>()
    private var currentId: Long? = null
    private var isPlaying = false
    private var waveformEnabled = true

    val songs: List<Song> get() = items.toList()

    @SuppressLint("NotifyDataSetChanged")
    fun submit(newSongs: List<Song>) {
        items.clear()
        items += newSongs
        notifyDataSetChanged()
    }

    fun move(from: Int, to: Int) {
        items.add(to, items.removeAt(from))
        notifyItemMoved(from, to)
    }

    fun setPlayback(songId: Long?, playing: Boolean, waveform: Boolean) {
        if (songId == currentId && playing == isPlaying && waveform == waveformEnabled) return
        val previous = currentId
        currentId = songId
        isPlaying = playing
        waveformEnabled = waveform
        setOf(previous, songId).forEach { id ->
            val position = items.indexOfFirst { it.id == id }
            if (position >= 0) notifyItemChanged(position, PAYLOAD_PLAYBACK)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val holder = Holder(LayoutInflater.from(parent.context).inflate(R.layout.item_playlist_song, parent, false))
        holder.drag.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_DOWN) onDragStart(holder)
            false
        }
        holder.content.setOnClickListener { songAt(holder)?.let(onSongClick) }
        holder.content.setOnLongClickListener {
            songAt(holder)?.let(onMoreClick)
            true
        }
        holder.more.setOnClickListener { songAt(holder)?.let(onMoreClick) }
        return holder
    }

    private fun songAt(holder: Holder): Song? = items.getOrNull(holder.bindingAdapterPosition)

    override fun onBindViewHolder(holder: Holder, position: Int, payloads: MutableList<Any>) {
        if (payloads.contains(PAYLOAD_PLAYBACK)) bindPlayback(holder, items[position], animate = true)
        else onBindViewHolder(holder, position)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val song = items[position]
        holder.title.text = song.title
        holder.artist.text = song.artist
        artwork.load(holder.image, song.id)
        bindPlayback(holder, song, animate = false)
    }

    private fun bindPlayback(holder: Holder, song: Song, animate: Boolean) {
        val current = song.id == currentId
        holder.image.playing = current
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

    override fun getItemCount() = items.size

    class Holder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val content: View = itemView.findViewById(R.id.item_content)
        val drag: View = itemView.findViewById(R.id.song_drag)
        val image: SongArtworkView = itemView.findViewById(R.id.song_image)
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
