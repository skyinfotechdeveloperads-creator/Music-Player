package com.musicplayre.audiocutter.adapters

import android.annotation.SuppressLint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.ui.components.SongArtworkView
import com.musicplayre.audiocutter.utils.AppTheme
import com.musicplayre.audiocutter.utils.ArtworkLoader

/** Rows used by the cutter's song, collection and creation lists. */
class CutterAdapter(
    private val artwork: ArtworkLoader,
    private val mode: Mode,
    private val onClick: (Int) -> Unit,
    private val onMore: ((Int) -> Unit)? = null
) : RecyclerView.Adapter<CutterAdapter.Holder>() {

    enum class Mode(@param:DrawableRes val action: Int, @param:DrawableRes val placeholder: Int?) {
        SONG(R.drawable.ic_scissors, null),
        ALBUM(R.drawable.ic_menu_arrow, R.drawable.ic_album_placeholder),
        ARTIST(R.drawable.ic_menu_arrow, R.drawable.ic_artist_placeholder),
        PLAYLIST(R.drawable.ic_menu_arrow, R.drawable.ic_playlist),
        CREATION(R.drawable.ic_more_dots, null)
    }

    data class Entry(val title: String, val subtitle: String?, val artworkIds: List<Long>)

    private var entries: List<Entry> = emptyList()
    private var active = -1

    @SuppressLint("NotifyDataSetChanged")
    fun submit(list: List<Entry>) {
        entries = list
        notifyDataSetChanged()
    }

    fun setActive(position: Int) {
        if (position == active) return
        val old = active
        active = position
        if (old in entries.indices) notifyItemChanged(old)
        if (position in entries.indices) notifyItemChanged(position)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val holder = Holder(LayoutInflater.from(parent.context).inflate(R.layout.item_cutter, parent, false))
        mode.placeholder?.let { holder.image.setPlaceholder(it) }
        holder.image.circular = mode == Mode.ARTIST
        holder.action.setImageResource(mode.action)
        if (onMore != null) {
            holder.action.contentDescription = parent.context.getString(R.string.songs_more)
            holder.action.setOnClickListener {
                val position = holder.bindingAdapterPosition
                if (position != RecyclerView.NO_POSITION) onMore.invoke(position)
            }
        } else {
            holder.action.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        holder.itemView.setOnClickListener {
            val position = holder.bindingAdapterPosition
            if (position != RecyclerView.NO_POSITION) onClick(position)
        }
        return holder
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val entry = entries[position]
        val current = position == active
        holder.title.text = entry.title
        holder.title.setTextColor(AppTheme.color(holder.itemView.context, if (current) R.color.accent_pink else R.color.white))
        holder.subtitle.text = entry.subtitle
        holder.subtitle.isVisible = entry.subtitle != null
        holder.image.playing = current
        if (mode == Mode.PLAYLIST || entry.artworkIds.isEmpty()) {
            holder.image.tag = null
            holder.image.setImageDrawable(null)
        } else {
            artwork.loadFirst(holder.image, entry.artworkIds)
        }
    }

    override fun getItemCount() = entries.size

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val image: SongArtworkView = view.findViewById(R.id.cutter_item_image)
        val title: TextView = view.findViewById(R.id.cutter_item_title)
        val subtitle: TextView = view.findViewById(R.id.cutter_item_subtitle)
        val action: ImageView = view.findViewById(R.id.cutter_item_action)
    }
}
