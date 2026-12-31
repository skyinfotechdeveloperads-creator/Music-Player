package com.musicplayre.audiocutter.ui.dialogs

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.StringRes
import com.musicplayre.audiocutter.activities.MainActivity
import com.musicplayre.audiocutter.models.Album
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.utils.MusicPlayer

/** Popup with play next, add to queue and add to playlist for a whole album. */
class AlbumMenu(private val activity: MainActivity, private val album: Album) {

    private val density = activity.resources.displayMetrics.density

    fun show(anchor: View, offsetX: Float = 0f, offsetY: Float = 0f) {
        val inflater = LayoutInflater.from(activity)
        val container = FrameLayout(activity)
        val panel = inflater.inflate(R.layout.popup_songs_menu, container, false) as LinearLayout
        panel.setBackgroundResource(R.drawable.bg_album_menu)
        panel.elevation = 6 * density
        panel.clipToOutline = true
        panel.setPadding(0, dp(7f), 0, dp(7f))
        container.clipChildren = false
        container.clipToPadding = false
        container.setPadding(dp(8f), dp(4f), dp(8f), dp(12f))
        container.addView(panel, FrameLayout.LayoutParams(dp(152f), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.END))

        val popup = PopupWindow(container, dp(168f), ViewGroup.LayoutParams.WRAP_CONTENT, true).apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            isOutsideTouchable = true
            animationStyle = R.style.MusicPopupAnimation
        }
        container.setOnClickListener { popup.dismiss() }

        fun item(@StringRes label: Int, action: () -> Unit) {
            val row = inflater.inflate(R.layout.item_popup_option, panel, false)
            row.setPadding(dp(13.5f), 0, dp(8f), 0)
            row.findViewById<TextView>(R.id.popup_label).setText(label)
            row.setOnClickListener {
                popup.dismiss()
                action()
            }
            panel.addView(row)
        }

        item(R.string.album_play_next) {
            MusicPlayer.playNext(activity, album.songs)
            toast(if (album.isArtist) R.string.artist_next_added else R.string.album_next_added)
        }
        item(R.string.album_add_queue) {
            MusicPlayer.appendToQueue(activity, album.songs)
            toast(R.string.song_queued)
        }
        item(R.string.album_add_playlist) { activity.songDialogs.showAddToPlaylist(album.songs) }

        popup.showAsDropDown(anchor, dp(8f + offsetX), dp(offsetY), Gravity.END)
    }

    private fun toast(@StringRes text: Int) = Toast.makeText(activity, text, Toast.LENGTH_SHORT).show()
    private fun dp(value: Float) = (value * density).toInt()
}
