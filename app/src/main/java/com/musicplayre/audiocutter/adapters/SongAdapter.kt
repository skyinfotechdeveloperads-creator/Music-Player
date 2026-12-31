package com.musicplayre.audiocutter.adapters

import android.annotation.SuppressLint
import android.graphics.drawable.GradientDrawable
import android.graphics.Outline
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.recyclerview.widget.RecyclerView
import com.musicplayre.audiocutter.models.GridStyle
import com.musicplayre.audiocutter.models.Song
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.utils.AppTheme
import com.musicplayre.audiocutter.ui.components.SongArtworkView
import com.musicplayre.audiocutter.ui.components.WaveformView
import com.musicplayre.audiocutter.utils.Animations
import com.musicplayre.audiocutter.utils.ArtworkLoader

class SongAdapter(
    private val artwork: ArtworkLoader,
    private val onSongClick: (Song) -> Unit,
    private val onMoreClick: (Song) -> Unit
) : RecyclerView.Adapter<SongAdapter.Holder>() {

    /** When set, items are albums and artwork is looked up across each album's songs. */
    var albumArtwork: ((Song) -> List<Long>)? = null

    /** When true, items are playlists and always show the playlist icon. */
    var playlists = false

    /** When true, items are artists shown in circles. */
    var artists = false

    private var songs: List<Song>? = null
    private var columns = 1
    private var style = GridStyle.NORMAL
    private var currentId: Long? = null
    private var isPlaying = false
    private var waveformEnabled = true

    val isList: Boolean get() = columns == 1 && style == GridStyle.NORMAL

    @SuppressLint("NotifyDataSetChanged")
    fun submit(newSongs: List<Song>) {
        songs = newSongs
        notifyDataSetChanged()
    }

    /** Replaces the songs without resetting other adapters in a combined list. */
    fun replace(newSongs: List<Song>?) {
        val oldCount = itemCount
        songs = newSongs
        val shared = minOf(oldCount, itemCount)
        notifyItemRangeChanged(0, shared)
        if (itemCount > oldCount) notifyItemRangeInserted(oldCount, itemCount - oldCount)
        if (itemCount < oldCount) notifyItemRangeRemoved(itemCount, oldCount - itemCount)
    }

    @SuppressLint("NotifyDataSetChanged")
    fun showLoading() {
        songs = null
        notifyDataSetChanged()
    }

    @SuppressLint("NotifyDataSetChanged")
    fun setLayout(newColumns: Int, newStyle: GridStyle) {
        columns = newColumns
        style = newStyle
        notifyDataSetChanged()
    }

    fun setPlayback(songId: Long?, playing: Boolean, waveform: Boolean) {
        if (songId == currentId && playing == isPlaying && waveform == waveformEnabled) return
        val previous = currentId
        currentId = songId
        isPlaying = playing
        waveformEnabled = waveform
        val list = songs ?: return
        setOf(previous, songId).forEach { id ->
            val position = list.indexOfFirst { it.id == id }
            if (position >= 0) notifyItemChanged(position, PAYLOAD_PLAYBACK)
        }
    }

    override fun getItemViewType(position: Int): Int =
        if (isList) TYPE_LIST else 1 + style.ordinal * 10 + columns

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val inflater = LayoutInflater.from(parent.context)
        val holder = if (viewType == TYPE_LIST) {
            Holder(inflater.inflate(R.layout.item_song, parent, false))
        } else {
            val layout = when (style) {
                GridStyle.CARD, GridStyle.COLORED_CARD -> R.layout.item_song_card
                GridStyle.GRADIENT -> R.layout.item_song_gradient
                else -> R.layout.item_song_grid
            }
            Holder(inflater.inflate(layout, parent, false)).also { configureGrid(it) }
        }
        if (albumArtwork != null) {
            holder.image.setPlaceholder(R.drawable.ic_album_placeholder)
            holder.image.recordScale = when {
                viewType == TYPE_LIST -> 0.5f
                columns <= 2 -> 0.28f
                else -> 0.32f
            }
        }
        if (artists) {
            configureArtist(holder, viewType == TYPE_LIST)
            return holder
        }
        if (playlists) {
            holder.image.setPlaceholder(R.drawable.ic_playlist)
            holder.image.recordScale = if (viewType == TYPE_LIST) 0.36f else 0.28f
        }
        return holder
    }

    private fun configureArtist(holder: Holder, list: Boolean) {
        val density = holder.itemView.resources.displayMetrics.density
        fun dp(value: Float) = (value * density).toInt()
        val image = holder.image
        image.circular = true
        image.setPlaceholder(R.drawable.ic_artist_placeholder)
        image.recordScale = if (list) 0.45f else 0.27f
        if (list) return

        val half = dp(when (columns) { 2 -> 14f; 3 -> 11f; else -> 6f })
        holder.itemView.setPadding(half, 0, half, dp(if (columns == 4) 12f else 16f))
        image.updateLayoutParams<LinearLayout.LayoutParams> {
            marginStart = 0
            marginEnd = 0
        }
        holder.title.setTextSize(TypedValue.COMPLEX_UNIT_SP, when (columns) { 2 -> 14f; 3 -> 10.5f; else -> 9.5f })
        holder.artist.setTextSize(TypedValue.COMPLEX_UNIT_SP, when (columns) { 2 -> 12.5f; 3 -> 10f; else -> 9f })
        holder.title.gravity = Gravity.CENTER_HORIZONTAL
        holder.artist.gravity = Gravity.CENTER_HORIZONTAL
        holder.text?.setPadding(0, 0, 0, 0)
        holder.shimmerBlock?.let { block ->
            block.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(ContextCompat.getColor(holder.itemView.context, R.color.shimmer_base))
            }
            block.addOnLayoutChangeListener { v, left, _, right, _, _, _, _, _ ->
                val width = right - left
                if (width > 0 && v.layoutParams.height != width) v.post { v.updateLayoutParams { height = width } }
            }
        }
    }

    private fun configureGrid(holder: Holder) {
        val context = holder.itemView.context
        val density = context.resources.displayMetrics.density
        fun dp(value: Float) = (value * density).toInt()

        val gap = if (columns == 4) 7f else if (columns == 2) 10f else 9f
        val half = dp(gap / 2f)
        val titleSize = when (columns) { 1 -> 16f; 2 -> 14.5f; 3 -> 11f; else -> 10f }
        val artistSize = when (columns) { 1 -> 13.5f; 2 -> 12.5f; 3 -> 10f; else -> 9f }
        val inset = when (columns) { 1, 2 -> 13f; 3 -> 6f; else -> 2.5f }
        val radius = 15 * density
        val text = holder.text!!
        val image = holder.image

        holder.title.setTextSize(TypedValue.COMPLEX_UNIT_SP, titleSize)
        holder.artist.setTextSize(TypedValue.COMPLEX_UNIT_SP, artistSize)
        image.cornerRadius = radius
        image.aspectRatio = 1f
        image.recordScale = when (columns) { 1 -> 0.3f; 2 -> 0.36f; else -> 0.42f }

        val bottomGap = when (style) {
            GridStyle.NORMAL, GridStyle.CIRCULAR -> when (columns) { 1, 2 -> 15f; 3 -> 15f; else -> 17f }
            GridStyle.CARD, GridStyle.COLORED_CARD -> 10f
            GridStyle.GRADIENT -> 9f
        }
        holder.itemView.setPadding(half, 0, half, dp(bottomGap))

        when (style) {
            GridStyle.NORMAL -> text.setPadding(dp(inset), 0, dp(inset / 2f), 0)
            GridStyle.CIRCULAR -> {
                image.circular = true
                image.updateLayoutParams<LinearLayout.LayoutParams> {
                    marginStart = dp(6f)
                    marginEnd = dp(6f)
                }
                holder.title.gravity = Gravity.CENTER_HORIZONTAL
                holder.artist.gravity = Gravity.CENTER_HORIZONTAL
                text.setPadding(dp(2f), 0, dp(2f), 0)
            }
            GridStyle.CARD, GridStyle.COLORED_CARD -> {
                image.aspectRatio = 190f / 216f
                image.roundBottom = false
                image.recordOffsetY = 0.03f
                val footer = if (style == GridStyle.CARD) R.color.card_footer else R.color.card_footer_light
                text.setBackgroundColor(ContextCompat.getColor(context, footer))
                val side = dp(if (columns == 4) 6f else 9f)
                val vertical = dp(if (columns <= 2) 10f else 8f)
                text.setPadding(side, vertical, side, vertical)
                clipRounded(holder.content, radius)
            }
            GridStyle.GRADIENT -> {
                image.aspectRatio = 227f / 216f
                image.recordOffsetY = -0.1f
                val side = dp(if (columns == 4) 6f else 10f)
                text.setPadding(side, 0, side, dp(8f))
                clipRounded(holder.content, radius)
            }
        }

        holder.shimmerBlock?.background = GradientDrawable().apply {
            setColor(ContextCompat.getColor(context, R.color.shimmer_base))
            cornerRadius = if (style == GridStyle.CIRCULAR) 200 * density else radius
        }
        Animations.pressable(holder.content, 0.95f)
    }

    private fun clipRounded(view: View, radius: Float) {
        view.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, outline: Outline) =
                outline.setRoundRect(0, 0, v.width, v.height, radius)
        }
        view.clipToOutline = true
    }

    override fun onBindViewHolder(holder: Holder, position: Int, payloads: MutableList<Any>) {
        val song = songs?.get(position)
        if (song != null && payloads.contains(PAYLOAD_PLAYBACK)) {
            bindPlayback(holder, song, animate = true)
        } else {
            onBindViewHolder(holder, position)
        }
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val song = songs?.get(position)
        holder.content.isInvisible = song == null
        holder.shimmer.isVisible = song == null
        if (song == null) {
            holder.playing?.isVisible = false
            holder.waveform?.animate = false
            return
        }

        holder.title.text = song.title
        holder.artist.text = song.artist
        val album = albumArtwork
        when {
            playlists -> holder.image.setImageDrawable(null)
            album != null -> artwork.loadFirst(holder.image, album(song))
            else -> artwork.load(holder.image, song.id)
        }
        holder.content.setOnClickListener { onSongClick(song) }
        holder.content.setOnLongClickListener {
            onMoreClick(song)
            true
        }
        holder.more?.setOnClickListener { onMoreClick(song) }
        bindPlayback(holder, song, animate = false)
    }

    private fun bindPlayback(holder: Holder, song: Song, animate: Boolean) {
        val current = song.id == currentId
        holder.image.playing = current
        val highlight = holder.playing
        if (highlight != null) {
            holder.waveform?.animate = current && isPlaying && waveformEnabled
            highlight.animate().cancel()
            if (animate && current) {
                if (!highlight.isVisible) highlight.alpha = 0f
                highlight.isVisible = true
                highlight.animate().alpha(1f).setDuration(300).setInterpolator(Animations.smooth).start()
            } else if (animate && !current && highlight.isVisible) {
                highlight.animate().alpha(0f).setDuration(220).withEndAction {
                    highlight.isVisible = false
                    highlight.alpha = 1f
                }.start()
            } else {
                highlight.alpha = 1f
                highlight.isVisible = current
            }
        } else {
            val pink = AppTheme.accent(holder.itemView.context)
            val normal = if (style == GridStyle.GRADIENT) R.color.on_accent else R.color.white
            holder.title.setTextColor(if (current) pink else ContextCompat.getColor(holder.itemView.context, normal))
        }
    }

    override fun onViewRecycled(holder: Holder) {
        holder.waveform?.animate = false
        holder.content.animate().cancel()
        holder.content.scaleX = 1f
        holder.content.scaleY = 1f
    }

    override fun getItemCount(): Int = songs?.size ?: PLACEHOLDER_COUNT

    class Holder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val content: View = itemView.findViewById(R.id.item_content)
        val shimmer: View = itemView.findViewById(R.id.item_shimmer)
        val image: SongArtworkView = itemView.findViewById(R.id.song_image)
        val title: TextView = itemView.findViewById(R.id.song_title)
        val artist: TextView = itemView.findViewById(R.id.song_artist)
        val more: View? = itemView.findViewById(R.id.song_more)
        val text: View? = itemView.findViewById(R.id.song_text)
        val playing: View? = itemView.findViewById(R.id.song_playing)
        val waveform: WaveformView? = itemView.findViewById(R.id.song_waveform)
        val shimmerBlock: View? = itemView.findViewById(R.id.song_shimmer_block)
    }

    private companion object {
        const val PLACEHOLDER_COUNT = 12
        const val TYPE_LIST = 0
        const val PAYLOAD_PLAYBACK = "playback"
    }
}
