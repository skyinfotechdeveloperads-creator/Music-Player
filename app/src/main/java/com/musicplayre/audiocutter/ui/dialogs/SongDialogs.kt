package com.musicplayre.audiocutter.ui.dialogs

import android.text.format.DateUtils
import android.view.animation.CycleInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.view.children
import androidx.core.view.isVisible
import com.musicplayre.audiocutter.models.Song
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.repository.LibraryRepository
import com.musicplayre.audiocutter.utils.Animations

/** Song option sheet and the dialogs opened from it. */
class SongDialogs(private val context: ComponentActivity, private val library: LibraryRepository) {

    enum class Option { QUEUE, PLAYLIST, ALBUM, ARTIST, FAVOURITE, SHARE, DETAILS }

    private val density = context.resources.displayMetrics.density

    fun showOptions(song: Song, onRemove: (() -> Unit)? = null, onOption: (Option) -> Unit) {
        val (dialog, view) = create(R.layout.sheet_song_options, sheet = true)
        if (onRemove != null) {
            view.findViewById<View>(R.id.option_remove).apply {
                isVisible = true
                setOnClickListener {
                    dialog.dismiss()
                    onRemove()
                }
            }
        }
        val favourite = view.findViewById<TextView>(R.id.option_favourite)
        favourite.setText(
            if (library.isFavourite(song)) R.string.song_remove_favourite else R.string.song_add_favourite
        )
        mapOf(
            R.id.option_queue to Option.QUEUE,
            R.id.option_playlist to Option.PLAYLIST,
            R.id.option_album to Option.ALBUM,
            R.id.option_artist to Option.ARTIST,
            R.id.option_favourite to Option.FAVOURITE,
            R.id.option_share to Option.SHARE,
            R.id.option_details to Option.DETAILS
        ).forEach { (id, option) ->
            view.findViewById<View>(id).setOnClickListener {
                dialog.dismiss()
                onOption(option)
            }
        }
        view.findViewById<View>(R.id.option_dismiss).setOnClickListener { dialog.dismiss() }
        (view as ViewGroup).children.forEachIndexed { i, child -> Animations.fadeIn(child, 60L + i * 25L, 10f) }
        dialog.show()
    }

    fun showAddToPlaylist(song: Song) = showAddToPlaylist(listOf(song))

    fun showAddToPlaylist(songs: List<Song>) {
        val (dialog, view) = create(R.layout.dialog_add_playlist)
        val items = view.findViewById<LinearLayout>(R.id.playlist_items)
        val playlists = library.playlists()

        addPlaylistRow(items, context.getString(R.string.playlist_create_new), showIcon = true) {
            dialog.dismiss()
            showCreatePlaylist(songs)
        }
        playlists.forEach { playlist ->
            items.addView(divider())
            addPlaylistRow(items, playlist.name, showIcon = false) {
                val added = library.addToPlaylist(playlist.name, songs)
                toast(context.getString(if (added) R.string.playlist_added else R.string.playlist_already, playlist.name))
                dialog.dismiss()
            }
        }
        if (playlists.size > MAX_VISIBLE_PLAYLISTS) {
            view.findViewById<View>(R.id.playlist_scroll).layoutParams.height =
                ((MAX_VISIBLE_PLAYLISTS + 1) * 32.5f * density).toInt()
        }
        dialog.show()
    }

    fun showCreatePlaylist(songs: List<Song> = emptyList(), onCreated: (String) -> Unit = {}) {
        showNameDialog(R.string.playlist_create_title, R.string.playlist_create, "") { name ->
            library.createPlaylist(name, songs)
            val message = if (songs.isEmpty()) R.string.playlist_created else R.string.playlist_added
            toast(context.getString(message, name))
            onCreated(name)
        }
    }

    fun showRenamePlaylist(oldName: String, onRenamed: (String) -> Unit = {}) {
        showNameDialog(R.string.playlist_rename_title, R.string.playlist_save, oldName) { name ->
            onRenamed(name)
            library.renamePlaylist(oldName, name)
        }
    }

    private fun showNameDialog(title: Int, action: Int, initial: String, onName: (String) -> Unit) {
        val (dialog, view) = create(R.layout.dialog_create_playlist)
        view.findViewById<TextView>(R.id.create_playlist_title).setText(title)
        val input = view.findViewById<EditText>(R.id.create_playlist_name)
        input.setText(initial)
        input.setSelection(initial.length)
        val cancel = view.findViewById<View>(R.id.create_playlist_cancel)
        val confirm = view.findViewById<TextView>(R.id.create_playlist_confirm)
        confirm.setText(action)
        Animations.pressable(cancel)
        Animations.pressable(confirm)

        val submit = {
            val name = input.text.toString().trim()
            when {
                name.isEmpty() -> shake(input)
                initial.isNotEmpty() && name == initial -> dialog.dismiss()
                !name.equals(initial, ignoreCase = true) && library.hasPlaylist(name) -> {
                    shake(input)
                    toast(context.getString(R.string.playlist_exists))
                }
                else -> {
                    dialog.dismiss()
                    onName(name)
                }
            }
        }
        cancel.setOnClickListener { dialog.dismiss() }
        confirm.setOnClickListener { submit() }
        input.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_DONE) submit()
            action == EditorInfo.IME_ACTION_DONE
        }
        dialog.show()
        input.requestFocus()
        input.postDelayed({
            context.getSystemService(InputMethodManager::class.java).showSoftInput(input, InputMethodManager.SHOW_IMPLICIT)
        }, 250)
    }

    fun showDetails(song: Song) {
        val (dialog, view) = create(R.layout.dialog_song_details)
        view.findViewById<TextView>(R.id.details_title).text = song.title
        view.findViewById<TextView>(R.id.details_body).text = context.getString(
            R.string.song_details_format, song.artist, song.album, DateUtils.formatElapsedTime(song.duration / 1000)
        )
        view.findViewById<View>(R.id.details_close).apply {
            Animations.pressable(this)
            setOnClickListener { dialog.dismiss() }
        }
        dialog.show()
    }

    private fun create(layout: Int, sheet: Boolean = false): Pair<OverlayDialog, View> {
        val dialog = OverlayDialog(context, layout, sheet)
        return dialog to dialog.content
    }

    private fun addPlaylistRow(parent: LinearLayout, name: String, showIcon: Boolean, onClick: () -> Unit) {
        val row = LayoutInflater.from(parent.context).inflate(R.layout.item_playlist_option, parent, false)
        row.findViewById<TextView>(R.id.playlist_name).text = name
        row.findViewById<View>(R.id.playlist_icon).isVisible = showIcon
        row.setOnClickListener { onClick() }
        parent.addView(row)
    }

    private fun divider() = View(context).apply {
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, density.toInt().coerceAtLeast(1))
        setBackgroundResource(R.color.background_dark)
    }

    private fun shake(view: View) {
        view.translationX = 0f
        view.animate().translationX(6 * density).setDuration(360)
            .setInterpolator(CycleInterpolator(3f))
            .withEndAction { view.translationX = 0f }
            .start()
    }

    private fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    private companion object {
        const val MAX_VISIBLE_PLAYLISTS = 6
    }
}
