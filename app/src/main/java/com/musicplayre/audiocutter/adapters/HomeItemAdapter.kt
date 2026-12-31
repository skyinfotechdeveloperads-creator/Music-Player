package com.musicplayre.audiocutter.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.annotation.LayoutRes
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.musicplayre.audiocutter.R

/** Shows a shimmer placeholder for each item until [submit] is called. */
class HomeItemAdapter<T>(
    @LayoutRes private val layout: Int,
    private val placeholderCount: Int,
    private val bind: (View, T) -> Unit
) : RecyclerView.Adapter<HomeItemAdapter.Holder>() {

    private var items: List<T>? = null

    /** Updates only the playback state of an item. */
    var bindPlayback: ((View, T) -> Unit)? = null

    /** Configures a newly created item. */
    var onCreate: ((View) -> Unit)? = null

    fun submit(newItems: List<T>) = update(newItems)

    fun showLoading() = update(null)

    fun refreshPlayback(matches: (T) -> Boolean) {
        items?.forEachIndexed { index, item -> if (matches(item)) notifyItemChanged(index, PAYLOAD_PLAYBACK) }
    }

    private fun update(newItems: List<T>?) {
        val oldCount = itemCount
        items = newItems
        val shared = minOf(oldCount, itemCount)
        notifyItemRangeChanged(0, shared)
        if (itemCount > oldCount) notifyItemRangeInserted(oldCount, itemCount - oldCount)
        if (itemCount < oldCount) notifyItemRangeRemoved(itemCount, oldCount - itemCount)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(LayoutInflater.from(parent.context).inflate(layout, parent, false).also { onCreate?.invoke(it) })

    override fun onBindViewHolder(holder: Holder, position: Int, payloads: MutableList<Any>) {
        val item = items?.get(position)
        val playback = bindPlayback
        if (item != null && playback != null && payloads.contains(PAYLOAD_PLAYBACK)) playback(holder.itemView, item)
        else onBindViewHolder(holder, position)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val current = items
        val loading = current == null
        holder.content.isInvisible = loading
        holder.shimmer.isVisible = loading
        if (current != null) {
            bind(holder.itemView, current[position])
            bindPlayback?.invoke(holder.itemView, current[position])
        }
    }

    override fun onViewRecycled(holder: Holder) {
        holder.content.animate().cancel()
        holder.content.scaleX = 1f
        holder.content.scaleY = 1f
    }

    override fun getItemCount(): Int = items?.size ?: placeholderCount

    class Holder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val content: View = itemView.findViewById<View>(R.id.item_content).apply { defaultFocusHighlightEnabled = false }
        val shimmer: View = itemView.findViewById(R.id.item_shimmer)
    }

    private companion object {
        const val PAYLOAD_PLAYBACK = "playback"
    }
}
