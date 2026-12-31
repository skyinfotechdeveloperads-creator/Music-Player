package com.musicplayre.audiocutter.adapters

import android.annotation.SuppressLint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.isInvisible
import androidx.recyclerview.widget.RecyclerView
import com.musicplayre.audiocutter.models.Song
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.utils.AppTheme
import com.musicplayre.audiocutter.ui.components.SongArtworkView
import com.musicplayre.audiocutter.utils.ArtworkLoader

class QueueAdapter(
    private val artwork: ArtworkLoader,
    private val onClick: (Int) -> Unit,
    private val onRemove: (Int) -> Unit
) : RecyclerView.Adapter<QueueAdapter.Holder>() {

    private var songs: List<Song> = emptyList()
    private var current = -1

    @SuppressLint("NotifyDataSetChanged")
    fun submit(newSongs: List<Song>, currentIndex: Int) {
        songs = newSongs
        current = currentIndex
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(LayoutInflater.from(parent.context).inflate(R.layout.item_queue, parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val song = songs[position]
        val playing = position == current
        holder.title.text = song.title
        holder.artist.text = song.artist
        holder.title.setTextColor(
            AppTheme.color(holder.itemView.context, if (playing) R.color.accent_pink else R.color.white)
        )
        holder.image.playing = playing
        artwork.load(holder.image, song.id)
        holder.itemView.setOnClickListener { onClick(position) }
        holder.remove.isInvisible = playing
        holder.remove.setOnClickListener { onRemove(position) }
    }

    override fun getItemCount() = songs.size

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val image: SongArtworkView = view.findViewById(R.id.queue_image)
        val title: TextView = view.findViewById(R.id.queue_title)
        val artist: TextView = view.findViewById(R.id.queue_artist)
        val remove: View = view.findViewById(R.id.queue_remove)
    }
}
