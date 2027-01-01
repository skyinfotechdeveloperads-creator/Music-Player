package com.musicplayre.audiocutter.ui.screens

import android.view.animation.AnimationUtils
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DefaultItemAnimator
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.musicplayre.audiocutter.activities.MainActivity
import com.musicplayre.audiocutter.ads.NativeAdSize
import com.musicplayre.audiocutter.ads.NativeAdSlot
import com.musicplayre.audiocutter.ads.NativeAds
import com.musicplayre.audiocutter.adapters.PlaylistSongAdapter
import com.musicplayre.audiocutter.listeners.PlaybackListener
import com.musicplayre.audiocutter.models.PlaylistEntry
import com.musicplayre.audiocutter.models.Song
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.repository.LibraryRepository
import com.musicplayre.audiocutter.ui.dialogs.PlaylistDialogs
import com.musicplayre.audiocutter.utils.Animations
import com.musicplayre.audiocutter.utils.ArtworkLoader
import com.musicplayre.audiocutter.utils.MusicPlayer

/** Playlist page with play all, shuffle and reorderable songs. */
class PlaylistDetailScreen(
    private val activity: MainActivity,
    private val host: FrameLayout,
    private var name: String,
    private val allSongs: List<Song>
) : PlaybackListener {

    private val root = LayoutInflater.from(activity).inflate(R.layout.view_playlist_detail, host, false)
    private val density = activity.resources.displayMetrics.density
    private val library = LibraryRepository(activity)
    private val artwork = ArtworkLoader(activity)
    private val dialogs = PlaylistDialogs(activity)
    private val byId = allSongs.associateBy { it.id }
    private val title: TextView = root.findViewById(R.id.playlist_title)
    private val actions: View = root.findViewById(R.id.playlist_actions)
    private val empty: View = root.findViewById(R.id.playlist_empty)
    private val list: RecyclerView = root.findViewById(R.id.playlist_songs)
    private val adapter = PlaylistSongAdapter(artwork, ::playSong, ::showSongOptions) { touchHelper.startDrag(it) }
    private val touchHelper: ItemTouchHelper = ItemTouchHelper(DragCallback())
    private val observer = library.observePlaylists { if (!saving) reload() }
    private var saving = false
    private var closed = false
    private var nativeAd: NativeAdSlot? = NativeAds.bind(null, root.findViewById(R.id.playlist_ad), NativeAdSize.SMALL, false)

    private val back = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() = close()
    }

    init {
        root.findViewById<View>(R.id.playlist_back).setOnClickListener { close() }
        root.findViewById<View>(R.id.playlist_more).setOnClickListener {
            dialogs.showOptions(PlaylistEntry(name, adapter.songs, 0), allSongs) { name = it }
        }
        val playAll: View = root.findViewById(R.id.playlist_play_all)
        playAll.setOnClickListener { MusicPlayer.playAll(activity, adapter.songs, false) }
        val shuffle: View = root.findViewById(R.id.playlist_shuffle)
        val shuffleIcon: View = root.findViewById(R.id.playlist_shuffle_icon)
        shuffle.setOnClickListener {
            shuffleIcon.animate().rotationBy(360f).setDuration(450).setInterpolator(Animations.smooth).start()
            MusicPlayer.playAll(activity, adapter.songs, true)
        }
        val add: View = root.findViewById(R.id.playlist_add)
        add.setOnClickListener { dialogs.showAddSongs(name, allSongs) }
        listOf(playAll, shuffle, add).forEach { Animations.pressable(it) }

        list.layoutManager = LinearLayoutManager(activity)
        list.adapter = adapter
        list.itemAnimator = DefaultItemAnimator().apply { supportsChangeAnimations = false }
        list.layoutAnimation = AnimationUtils.loadLayoutAnimation(activity, R.anim.layout_rise)
        touchHelper.attachToRecyclerView(list)
        reload()
    }

    fun show() {
        host.addView(root, host.indexOfChild(host.findViewById(R.id.bottom_panel)))
        activity.onBackPressedDispatcher.addCallback(activity, back)
        MusicPlayer.addListener(this)
        onPlaybackChanged()
        root.alpha = 0f
        root.translationX = 40 * density
        root.animate().alpha(1f).translationX(0f).setDuration(300).setInterpolator(Animations.smooth).start()
        list.scheduleLayoutAnimation()
    }

    fun close() {
        if (closed) return
        closed = true
        back.remove()
        nativeAd?.destroy()
        library.stopObserving(observer)
        MusicPlayer.removeListener(this)
        activity.onPlaylistClosed(this)
        root.animate().cancel()
        root.animate().alpha(0f).translationX(40 * density).setDuration(220).setInterpolator(Animations.smooth)
            .withEndAction {
                host.removeView(root)
                artwork.shutdown()
            }.start()
    }

    private fun reload() {
        if (closed) return
        val playlist = library.playlist(name)
        if (playlist == null) {
            close()
            return
        }
        title.text = playlist.name
        val songs = playlist.songIds.mapNotNull { byId[it] }
        adapter.submit(songs)
        actions.isVisible = songs.isNotEmpty()
        list.isVisible = songs.isNotEmpty()
        empty.isVisible = songs.isEmpty()
        nativeAd = NativeAds.bind(nativeAd, root.findViewById(R.id.playlist_ad), NativeAdSize.SMALL, songs.isNotEmpty())
    }

    private fun playSong(song: Song) {
        if (MusicPlayer.current?.id == song.id) {
            MusicPlayer.toggle()
            return
        }
        val songs = adapter.songs
        MusicPlayer.play(activity, songs, songs.indexOfFirst { it.id == song.id })
    }

    private fun showSongOptions(song: Song) {
        activity.showSongOptions(song) {
            library.removeFromPlaylist(name, song)
            Toast.makeText(activity, R.string.playlist_song_removed, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onPlaybackChanged() {
        val current = MusicPlayer.current
        adapter.setPlayback(current?.id, MusicPlayer.isPlaying, library.waveformEnabled)
        val bottom = ((if (current != null) 92f else 16f) * density).toInt()
        if (list.paddingBottom != bottom) list.setPadding(0, 0, 0, bottom)
    }

    private inner class DragCallback : ItemTouchHelper.SimpleCallback(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0) {
        private var moved = false

        override fun isLongPressDragEnabled() = false

        override fun onMove(rv: RecyclerView, from: RecyclerView.ViewHolder, to: RecyclerView.ViewHolder): Boolean {
            adapter.move(from.bindingAdapterPosition, to.bindingAdapterPosition)
            moved = true
            return true
        }

        override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) = Unit

        override fun onSelectedChanged(viewHolder: RecyclerView.ViewHolder?, actionState: Int) {
            super.onSelectedChanged(viewHolder, actionState)
            if (actionState == ItemTouchHelper.ACTION_STATE_DRAG && viewHolder != null) {
                viewHolder.itemView.setBackgroundResource(R.color.surface_dark)
                viewHolder.itemView.animate().scaleX(1.02f).scaleY(1.02f).setDuration(150).start()
            }
        }

        override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
            super.clearView(recyclerView, viewHolder)
            viewHolder.itemView.setBackgroundResource(R.color.background_dark)
            viewHolder.itemView.animate().scaleX(1f).scaleY(1f).setDuration(150).start()
            if (moved && !closed) {
                moved = false
                saving = true
                val shown = adapter.songs.map { it.id }
                val hidden = library.playlist(name)?.songIds.orEmpty().filter { it !in byId }
                library.setPlaylistSongs(name, shown + hidden)
                saving = false
            }
        }
    }
}
