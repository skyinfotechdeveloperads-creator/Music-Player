package com.musicplayre.audiocutter.adapters

import android.annotation.SuppressLint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.musicplayre.audiocutter.models.Song
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.ui.components.SongArtworkView
import com.musicplayre.audiocutter.utils.Animations
import com.musicplayre.audiocutter.utils.ArtworkLoader

/** Song list where several songs can be ticked. */
class SelectSongAdapter(
    private val artwork: ArtworkLoader,
    private val onSelectionChanged: (Int) -> Unit
) : RecyclerView.Adapter<SelectSongAdapter.Holder>() {

    private var songs: List<Song> = emptyList()
    private val selected = linkedMapOf<Long, Song>()

    val selection: List<Song> get() = selected.values.toList()

    @SuppressLint("NotifyDataSetChanged")
    fun submit(newSongs: List<Song>) {
        songs = newSongs
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(LayoutInflater.from(parent.context).inflate(R.layout.item_select_song, parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val song = songs[position]
        holder.title.text = song.title
        holder.artist.text = song.artist
        artwork.load(holder.image, song.id)
        holder.check.isSelected = song.id in selected
        holder.itemView.setOnClickListener {
            if (selected.remove(song.id) == null) selected[song.id] = song
            holder.check.isSelected = song.id in selected
            Animations.pop(holder.check)
            onSelectionChanged(selected.size)
        }
    }

    override fun getItemCount() = songs.size

    class Holder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val image: SongArtworkView = itemView.findViewById(R.id.select_image)
        val title: TextView = itemView.findViewById(R.id.select_title)
        val artist: TextView = itemView.findViewById(R.id.select_artist)
        val check: View = itemView.findViewById(R.id.select_check)
    }
}
