package com.musicplayre.audiocutter.ui.dialogs

import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.musicplayre.audiocutter.activities.MainActivity
import com.musicplayre.audiocutter.adapters.SelectSongAdapter
import com.musicplayre.audiocutter.models.PlaylistEntry
import com.musicplayre.audiocutter.models.Song
import com.musicplayre.audiocutter.models.SongSort
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.repository.LibraryRepository
import com.musicplayre.audiocutter.utils.ArtworkLoader
import com.musicplayre.audiocutter.utils.MusicPlayer

/** Actions available for a playlist. */
class PlaylistDialogs(private val activity: MainActivity) {

    private val library = LibraryRepository(activity)
    private val dialogs = PlayerDialogs(activity)

    fun showOptions(entry: PlaylistEntry, allSongs: List<Song>, onRenamed: (String) -> Unit = {}) {
        val items = mutableListOf<PlayerDialogs.Item>()
        if (entry.songs.isNotEmpty()) {
            items += item(R.string.album_play_all) { MusicPlayer.playAll(activity, entry.songs, false) }
            items += item(R.string.album_shuffle) { MusicPlayer.playAll(activity, entry.songs, true) }
            items += item(R.string.album_play_next) {
                MusicPlayer.playNext(activity, entry.songs)
                toast(activity.getString(R.string.song_queued))
            }
            items += item(R.string.album_add_queue) {
                MusicPlayer.appendToQueue(activity, entry.songs)
                toast(activity.getString(R.string.song_queued))
            }
        }
        items += item(R.string.playlist_add_songs) { showAddSongs(entry.name, allSongs) }
        items += item(R.string.playlist_rename) { activity.songDialogs.showRenamePlaylist(entry.name, onRenamed) }
        items += item(R.string.playlist_delete) { confirmDelete(entry.name) }
        dialogs.showSheet(items)
    }

    fun showAddSongs(name: String, allSongs: List<Song>) {
        val existing = library.playlist(name)?.songIds?.toSet() ?: return
        val available = SongSort.TITLE.apply(allSongs.filter { it.id !in existing })
        if (available.isEmpty()) {
            toast(activity.getString(if (allSongs.isEmpty()) R.string.home_no_songs else R.string.playlist_all_added))
            return
        }
        val dialog = OverlayDialog(activity, R.layout.dialog_add_songs, sheet = true)
        val view = dialog.content
        val done = view.findViewById<TextView>(R.id.add_songs_done)
        val artwork = ArtworkLoader(activity)
        val adapter = SelectSongAdapter(artwork) { count ->
            done.text = if (count == 0) activity.getString(R.string.dismiss)
            else activity.getString(R.string.playlist_add_count, count)
        }
        view.findViewById<RecyclerView>(R.id.add_songs_list).apply {
            layoutManager = LinearLayoutManager(activity)
            this.adapter = adapter
            itemAnimator = null
        }
        adapter.submit(available)
        view.findViewById<EditText>(R.id.add_songs_search).doAfterTextChanged { text ->
            val query = text.toString().trim()
            adapter.submit(
                if (query.isEmpty()) available
                else available.filter { it.title.contains(query, true) || it.artist.contains(query, true) }
            )
        }
        done.setOnClickListener {
            val picked = adapter.selection
            if (picked.isNotEmpty() && library.addToPlaylist(name, picked)) {
                toast(activity.getString(R.string.playlist_songs_added, picked.size))
            }
            dialog.dismiss()
        }
        dialog.onDismiss = { artwork.shutdown() }
        dialog.show()
    }

    private fun confirmDelete(name: String) {
        dialogs.showList(
            activity.getString(R.string.playlist_delete_confirm, name),
            listOf(
                item(R.string.playlist_delete_action) {
                    library.deletePlaylist(name)
                    toast(activity.getString(R.string.playlist_deleted))
                },
                item(R.string.playlist_cancel) {}
            )
        )
    }

    private fun item(@StringRes label: Int, action: () -> Unit) = PlayerDialogs.Item(activity.getString(label), onClick = action)
    private fun toast(text: String) = Toast.makeText(activity, text, Toast.LENGTH_SHORT).show()
}
