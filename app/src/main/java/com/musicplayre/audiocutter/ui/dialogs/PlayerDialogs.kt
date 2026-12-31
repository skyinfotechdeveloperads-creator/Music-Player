package com.musicplayre.audiocutter.ui.dialogs

import android.os.SystemClock
import android.view.LayoutInflater
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.musicplayre.audiocutter.adapters.QueueAdapter
import com.musicplayre.audiocutter.listeners.PlaybackListener
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.utils.Animations
import com.musicplayre.audiocutter.utils.ArtworkLoader
import com.musicplayre.audiocutter.utils.MusicPlayer

/** Dialogs for the player actions and other icon actions. */
class PlayerDialogs(private val activity: ComponentActivity) {

    data class Item(
        val label: String,
        val selected: Boolean? = null,
        val arrow: Boolean = false,
        val keepOpen: Boolean = false,
        val onClick: () -> Unit
    )

    private val density = activity.resources.displayMetrics.density
    private val inflater = LayoutInflater.from(activity)

    fun showList(title: String, items: List<Item>) {
        val dialog = OverlayDialog(activity, R.layout.dialog_list)
        val view = dialog.content
        view.findViewById<TextView>(R.id.list_dialog_title).text = title
        val container = view.findViewById<LinearLayout>(R.id.list_dialog_items)
        items.forEach { item ->
            val row = inflater.inflate(R.layout.item_popup_option, container, false)
            row.layoutParams.height = dp(36)
            row.findViewById<TextView>(R.id.popup_label).apply {
                text = item.label
                textSize = 13f
            }
            row.findViewById<View>(R.id.popup_arrow).isVisible = item.arrow
            val radio = row.findViewById<View>(R.id.popup_radio)
            if (item.selected != null) {
                radio.isVisible = true
                radio.isSelected = item.selected
            }
            row.setOnClickListener {
                if (item.keepOpen) {
                    radio.isSelected = !radio.isSelected
                    Animations.pop(radio)
                } else {
                    dialog.dismiss()
                }
                item.onClick()
            }
            container.addView(row)
        }
        if (items.size > MAX_ROWS) {
            view.findViewById<View>(R.id.list_dialog_scroll).layoutParams.height = dp(36 * MAX_ROWS)
        }
        dialog.show()
    }

    fun showSheet(items: List<Item>) {
        val dialog = OverlayDialog(activity, R.layout.sheet_options, sheet = true)
        val view = dialog.content
        val container = view.findViewById<LinearLayout>(R.id.sheet_items)
        items.forEachIndexed { i, item ->
            val row = inflater.inflate(R.layout.item_sheet_option, container, false)
            row.findViewById<TextView>(R.id.sheet_label).text = item.label
            row.findViewById<View>(R.id.sheet_arrow).isVisible = item.arrow
            row.setOnClickListener {
                dialog.dismiss()
                item.onClick()
            }
            container.addView(row)
            Animations.fadeIn(row, 60L + i * 30L, 10f)
        }
        view.findViewById<View>(R.id.sheet_dismiss).setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    fun showTimer() {
        val remaining = MusicPlayer.sleepTimerEnd - SystemClock.elapsedRealtime()
        val title = if (MusicPlayer.sleepTimerEnd > 0) {
            activity.getString(R.string.action_timer) + " · " +
                activity.getString(R.string.timer_remaining, ((remaining + 59_999) / 60_000).toInt())
        } else {
            activity.getString(R.string.action_timer)
        }
        val items = mutableListOf(
            Item(activity.getString(R.string.timer_off), selected = !MusicPlayer.hasSleepTimer) {
                MusicPlayer.setSleepTimer(0)
                toast(activity.getString(R.string.timer_cleared))
            }
        )
        listOf(5, 10, 15, 30, 45, 60).forEach { minutes ->
            items += Item(activity.getString(R.string.timer_minutes, minutes)) {
                MusicPlayer.setSleepTimer(minutes)
                toast(activity.getString(R.string.timer_set, minutes))
            }
        }
        items += Item(activity.getString(R.string.timer_end_of_song), selected = MusicPlayer.sleepAfterSong) {
            MusicPlayer.sleepAtEndOfSong()
            toast(activity.getString(R.string.timer_set_song))
        }
        showList(title, items)
    }

    fun showQueue() {
        if (MusicPlayer.current == null) {
            toast(activity.getString(R.string.queue_empty))
            return
        }
        val dialog = OverlayDialog(activity, R.layout.dialog_queue, sheet = true)
        val list = dialog.content.findViewById<RecyclerView>(R.id.queue_list)
        val artwork = ArtworkLoader(activity)
        val adapter = QueueAdapter(artwork, { MusicPlayer.playAt(it) }, { MusicPlayer.removeFromQueue(it) })
        val manager = LinearLayoutManager(activity)
        list.layoutManager = manager
        list.adapter = adapter
        list.itemAnimator = null
        adapter.submit(MusicPlayer.songs, MusicPlayer.currentIndex)
        manager.scrollToPositionWithOffset(MusicPlayer.currentIndex, 0)
        val listener = object : PlaybackListener {
            override fun onPlaybackChanged() = adapter.submit(MusicPlayer.songs, MusicPlayer.currentIndex)
        }
        MusicPlayer.addListener(listener)
        dialog.onDismiss = {
            MusicPlayer.removeListener(listener)
            artwork.shutdown()
        }
        dialog.content.findViewById<View>(R.id.queue_dismiss).setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    fun showLyricsEditor(initial: String, onSave: (String) -> Unit) {
        val dialog = OverlayDialog(activity, R.layout.dialog_lyrics_edit)
        val input = dialog.content.findViewById<EditText>(R.id.lyrics_input)
        input.setText(initial)
        dialog.content.findViewById<View>(R.id.lyrics_cancel).setOnClickListener { dialog.dismiss() }
        dialog.content.findViewById<View>(R.id.lyrics_save).setOnClickListener {
            onSave(input.text.toString().trim())
            dialog.dismiss()
        }
        dialog.show()
    }

    private fun toast(text: String) = Toast.makeText(activity, text, Toast.LENGTH_SHORT).show()
    private fun dp(value: Int) = (value * density).toInt()

    private companion object {
        const val MAX_ROWS = 9
    }
}
