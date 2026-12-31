package com.musicplayre.audiocutter.adapters

import android.annotation.SuppressLint
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.musicplayre.audiocutter.models.LyricLine
import com.musicplayre.audiocutter.R

class LyricsAdapter(private val onLineClick: (LyricLine) -> Unit) :
    RecyclerView.Adapter<LyricsAdapter.Holder>() {

    private var lines: List<LyricLine> = emptyList()
    var active = -1
        private set

    @SuppressLint("NotifyDataSetChanged")
    fun submit(newLines: List<LyricLine>) {
        lines = newLines
        active = -1
        notifyDataSetChanged()
    }

    fun setActive(position: Int): Boolean {
        if (position == active) return false
        val old = active
        active = position
        if (old in lines.indices) notifyItemChanged(old)
        if (position in lines.indices) notifyItemChanged(position)
        return true
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(LayoutInflater.from(parent.context).inflate(R.layout.item_lyric, parent, false) as TextView)

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val line = lines[position]
        val selected = position == active
        holder.text.text = line.text
        holder.text.textSize = if (selected) 15f else 12.5f
        holder.text.setTextColor(
            ContextCompat.getColor(holder.text.context, if (selected) R.color.white else R.color.song_artist)
        )
        holder.text.setOnClickListener { onLineClick(line) }
    }

    override fun getItemCount() = lines.size

    class Holder(val text: TextView) : RecyclerView.ViewHolder(text)
}
