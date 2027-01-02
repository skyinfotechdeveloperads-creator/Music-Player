package com.musicplayre.audiocutter.repository

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.musicplayre.audiocutter.models.ArtistSort
import com.musicplayre.audiocutter.models.EqualizerPreset
import com.musicplayre.audiocutter.models.GridStyle
import com.musicplayre.audiocutter.models.LibraryCategory
import com.musicplayre.audiocutter.models.PlayerTheme
import com.musicplayre.audiocutter.models.ThemeMode
import com.musicplayre.audiocutter.models.Playlist
import com.musicplayre.audiocutter.models.PlaylistSort
import com.musicplayre.audiocutter.models.RepeatMode
import com.musicplayre.audiocutter.models.Song
import com.musicplayre.audiocutter.models.SongSort
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Stores favourites, playlists and song view preferences on the device. */
class LibraryRepository(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isFavourite(song: Song): Boolean = prefs.getBoolean(favouriteKey(song.id), song.isFavourite)

    fun toggleFavourite(song: Song): Boolean {
        val value = !isFavourite(song)
        prefs.edit { putBoolean(favouriteKey(song.id), value) }
        return value
    }

    fun playlists(): List<Playlist> {
        val array = JSONArray(prefs.getString(KEY_PLAYLISTS, "[]"))
        return List(array.length()) { i ->
            val item = array.getJSONObject(i)
            val ids = item.getJSONArray("songs")
            Playlist(item.getString("name"), List(ids.length()) { ids.getLong(it) })
        }
    }

    fun hasPlaylist(name: String) = playlists().any { it.name.equals(name, ignoreCase = true) }

    fun createPlaylist(name: String, songs: List<Song>) {
        savePlaylists(playlists() + Playlist(name, songs.map { it.id }.distinct()))
    }

    /** Returns false when every song is already in the playlist. */
    fun addToPlaylist(name: String, songs: List<Song>): Boolean {
        val current = playlists()
        val target = current.firstOrNull { it.name == name } ?: return false
        val added = songs.map { it.id }.distinct().filter { it !in target.songIds }
        if (added.isEmpty()) return false
        savePlaylists(current.map { if (it.name == name) it.copy(songIds = it.songIds + added) else it })
        return true
    }

    fun playlist(name: String): Playlist? = playlists().firstOrNull { it.name == name }

    fun renamePlaylist(oldName: String, newName: String) =
        savePlaylists(playlists().map { if (it.name == oldName) it.copy(name = newName) else it })

    fun deletePlaylist(name: String) = savePlaylists(playlists().filter { it.name != name })

    fun setPlaylistSongs(name: String, songIds: List<Long>) =
        savePlaylists(playlists().map { if (it.name == name) it.copy(songIds = songIds.distinct()) else it })

    fun removeFromPlaylist(name: String, song: Song) =
        savePlaylists(playlists().map { if (it.name == name) it.copy(songIds = it.songIds - song.id) else it })

    fun observePlaylists(onChange: () -> Unit): SharedPreferences.OnSharedPreferenceChangeListener {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY_PLAYLISTS) onChange()
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        return listener
    }

    fun observeFavourites(onChange: () -> Unit): SharedPreferences.OnSharedPreferenceChangeListener {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key?.startsWith(FAVOURITE_PREFIX) == true) onChange()
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        return listener
    }

    fun stopObserving(listener: SharedPreferences.OnSharedPreferenceChangeListener) =
        prefs.unregisterOnSharedPreferenceChangeListener(listener)

    private fun savePlaylists(list: List<Playlist>) {
        val array = JSONArray()
        list.forEach { playlist ->
            array.put(JSONObject().put("name", playlist.name).put("songs", JSONArray(playlist.songIds)))
        }
        prefs.edit { putString(KEY_PLAYLISTS, array.toString()) }
    }

    var gridSize: Int
        get() = prefs.getInt(KEY_GRID_SIZE, 1).coerceIn(1, 4)
        set(value) = prefs.edit { putInt(KEY_GRID_SIZE, value) }

    var gridStyle: GridStyle
        get() = GridStyle.entries.getOrElse(prefs.getInt(KEY_GRID_STYLE, 0)) { GridStyle.NORMAL }
        set(value) = prefs.edit { putInt(KEY_GRID_STYLE, value.ordinal) }

    var sort: SongSort
        get() = SongSort.entries.getOrElse(prefs.getInt(KEY_SORT, 0)) { SongSort.TITLE }
        set(value) = prefs.edit { putInt(KEY_SORT, value.ordinal) }

    var albumGridSize: Int
        get() = prefs.getInt(KEY_ALBUM_GRID_SIZE, 3).coerceIn(1, 4)
        set(value) = prefs.edit { putInt(KEY_ALBUM_GRID_SIZE, value) }

    var albumGridStyle: GridStyle
        get() = GridStyle.entries.getOrElse(prefs.getInt(KEY_ALBUM_GRID_STYLE, 0)) { GridStyle.NORMAL }
        set(value) = prefs.edit { putInt(KEY_ALBUM_GRID_STYLE, value.ordinal) }

    var albumSort: SongSort
        get() = SongSort.entries.getOrElse(prefs.getInt(KEY_ALBUM_SORT, 0)) { SongSort.TITLE }
        set(value) = prefs.edit { putInt(KEY_ALBUM_SORT, value.ordinal) }

    fun resetAlbumView() = prefs.edit {
        remove(KEY_ALBUM_GRID_SIZE)
        remove(KEY_ALBUM_GRID_STYLE)
        remove(KEY_ALBUM_SORT)
    }

    var playlistGridSize: Int
        get() = prefs.getInt(KEY_PLAYLIST_GRID_SIZE, 1).coerceIn(1, 4)
        set(value) = prefs.edit { putInt(KEY_PLAYLIST_GRID_SIZE, value) }

    var playlistSort: PlaylistSort
        get() = PlaylistSort.entries.getOrElse(prefs.getInt(KEY_PLAYLIST_SORT, 0)) { PlaylistSort.NAME }
        set(value) = prefs.edit { putInt(KEY_PLAYLIST_SORT, value.ordinal) }

    fun resetPlaylistView() = prefs.edit {
        remove(KEY_PLAYLIST_GRID_SIZE)
        remove(KEY_PLAYLIST_SORT)
    }

    var artistGridSize: Int
        get() = prefs.getInt(KEY_ARTIST_GRID_SIZE, 3).coerceIn(1, 4)
        set(value) = prefs.edit { putInt(KEY_ARTIST_GRID_SIZE, value) }

    var artistSort: ArtistSort
        get() = ArtistSort.entries.getOrElse(prefs.getInt(KEY_ARTIST_SORT, 0)) { ArtistSort.NAME }
        set(value) = prefs.edit { putInt(KEY_ARTIST_SORT, value.ordinal) }

    fun resetArtistView() = prefs.edit {
        remove(KEY_ARTIST_GRID_SIZE)
        remove(KEY_ARTIST_SORT)
    }

    var waveformEnabled: Boolean
        get() = prefs.getBoolean(KEY_WAVEFORM, true)
        set(value) = prefs.edit { putBoolean(KEY_WAVEFORM, value) }

    var repeatMode: RepeatMode
        get() = RepeatMode.entries.getOrElse(prefs.getInt(KEY_REPEAT_MODE, RepeatMode.ALL.ordinal)) { RepeatMode.ALL }
        set(value) = prefs.edit { putInt(KEY_REPEAT_MODE, value.ordinal) }

    var playerTheme: PlayerTheme
        get() {
            val fallback = if (prefs.getBoolean(KEY_CIRCULAR, false)) PlayerTheme.CIRCULAR else PlayerTheme.NORMAL
            return PlayerTheme.entries.getOrElse(prefs.getInt(KEY_PLAYER_THEME, fallback.ordinal)) { fallback }
        }
        set(value) = prefs.edit { putInt(KEY_PLAYER_THEME, value.ordinal) }

    var themeMode: ThemeMode
        get() = ThemeMode.entries.getOrElse(prefs.getInt(KEY_THEME, ThemeMode.DARK.ordinal)) { ThemeMode.DARK }
        set(value) = prefs.edit { putInt(KEY_THEME, value.ordinal) }

    /** Index into the accent palette: family * 4 + shade. */
    var accent: Int
        get() = prefs.getInt(KEY_ACCENT, 0).coerceIn(0, 31)
        set(value) = prefs.edit { putInt(KEY_ACCENT, value) }

    var autoPlay: Boolean
        get() = prefs.getBoolean(KEY_AUTO_PLAY, false)
        set(value) = prefs.edit { putBoolean(KEY_AUTO_PLAY, value) }

    var resetShuffle: Boolean
        get() = prefs.getBoolean(KEY_RESET_SHUFFLE, false)
        set(value) = prefs.edit { putBoolean(KEY_RESET_SHUFFLE, value) }

    var homeArtistStyle: GridStyle
        get() = GridStyle.entries.getOrElse(prefs.getInt(KEY_HOME_ARTIST, 0)) { GridStyle.NORMAL }
        set(value) = prefs.edit { putInt(KEY_HOME_ARTIST, value.ordinal) }

    var homeAlbumStyle: GridStyle
        get() = GridStyle.entries.getOrElse(prefs.getInt(KEY_HOME_ALBUM, 0)) { GridStyle.NORMAL }
        set(value) = prefs.edit { putInt(KEY_HOME_ALBUM, value.ordinal) }

    var libraryCategories: List<LibraryCategory>
        get() = LibraryCategory.parse(prefs.getString(KEY_CATEGORIES, null))
        set(value) = prefs.edit { putString(KEY_CATEGORIES, LibraryCategory.encode(value)) }

    var equalizerPreset: EqualizerPreset?
        get() = EqualizerPreset.entries.getOrNull(prefs.getInt(KEY_EQ_PRESET, EqualizerPreset.FLAT.ordinal))
        set(value) = prefs.edit { putInt(KEY_EQ_PRESET, value?.ordinal ?: -1) }

    var bassBoost: Int
        get() = prefs.getInt(KEY_BASS, 0).coerceIn(0, 1000)
        set(value) = prefs.edit { putInt(KEY_BASS, value) }

    var virtualizer: Int
        get() = prefs.getInt(KEY_VIRTUALIZER, 0).coerceIn(0, 1000)
        set(value) = prefs.edit { putInt(KEY_VIRTUALIZER, value) }

    /** Ids of audio files created with the cutter. */
    var creations: List<Long>
        get() = prefs.getString(KEY_CREATIONS, "").orEmpty().split(',').mapNotNull { it.toLongOrNull() }
        set(value) = prefs.edit { putString(KEY_CREATIONS, value.distinct().joinToString(",")) }

    var equalizerEnabled: Boolean
        get() = prefs.getBoolean(KEY_EQ_ENABLED, false)
        set(value) = prefs.edit { putBoolean(KEY_EQ_ENABLED, value) }

    var equalizerBands: List<Short>
        get() = prefs.getString(KEY_EQ_BANDS, "").orEmpty().split(',').mapNotNull { it.toShortOrNull() }
        set(value) = prefs.edit { putString(KEY_EQ_BANDS, value.joinToString(",")) }

    var lyricsLanguage: String
        get() = prefs.getString(KEY_LYRICS_LANGUAGE, "").orEmpty()
        set(value) = prefs.edit { putString(KEY_LYRICS_LANGUAGE, value) }

    fun customLyrics(songId: Long): String? = prefs.getString("lyrics_$songId", null)

    fun saveLyrics(songId: Long, lyrics: String) = prefs.edit { putString("lyrics_$songId", lyrics) }

    fun resetView() = prefs.edit {
        remove(KEY_GRID_SIZE)
        remove(KEY_GRID_STYLE)
        remove(KEY_SORT)
    }

    var notificationsAsked: Boolean
        get() = prefs.getBoolean(KEY_NOTIFICATIONS_ASKED, false)
        set(value) = prefs.edit { putBoolean(KEY_NOTIFICATIONS_ASKED, value) }

    var appLanguage: String
        get() = prefs.getString(KEY_APP_LANGUAGE, "").orEmpty()
        set(value) = prefs.edit { putString(KEY_APP_LANGUAGE, value) }

    var languageChosen: Boolean
        get() = prefs.getBoolean(KEY_LANGUAGE_CHOSEN, false)
        set(value) = prefs.edit { putBoolean(KEY_LANGUAGE_CHOSEN, value) }

    var permissionStepDone: Boolean
        get() = prefs.getBoolean(KEY_PERMISSION_STEP, false)
        set(value) = prefs.edit { putBoolean(KEY_PERMISSION_STEP, value) }

    var themeStepDone: Boolean
        get() = prefs.getBoolean(KEY_THEME_STEP, false)
        set(value) = prefs.edit { putBoolean(KEY_THEME_STEP, value) }

    var introStepDone: Boolean
        get() = prefs.getBoolean(KEY_INTRO_STEP, false)
        set(value) = prefs.edit { putBoolean(KEY_INTRO_STEP, value) }

    var artworkEnabled: Boolean
        get() = prefs.getBoolean(KEY_ARTWORK, true)
        set(value) = prefs.edit { putBoolean(KEY_ARTWORK, value) }

    fun backup(): String {
        val values = JSONObject()
        prefs.all.forEach { (key, value) ->
            val type = when (value) {
                is Boolean -> "boolean"
                is Int -> "int"
                is String -> "string"
                else -> return@forEach
            }
            values.put(key, JSONObject().put("type", type).put("value", value))
        }
        return JSONObject().put("app", BACKUP_ID).put("values", values).toString()
    }

    /** Replaces the stored library with a backup. Returns false when the data is invalid. */
    fun restore(data: String): Boolean {
        val restored = try {
            val root = JSONObject(data)
            if (root.optString("app") != BACKUP_ID) return false
            val values = root.getJSONObject("values")
            values.keys().asSequence().associateWith { key ->
                val entry = values.getJSONObject(key)
                when (entry.getString("type")) {
                    "boolean" -> entry.getBoolean("value")
                    "int" -> entry.getInt("value")
                    "string" -> entry.getString("value")
                    else -> return false
                }
            }.also { map ->
                (map[KEY_PLAYLISTS] as? String)?.let { json ->
                    val array = JSONArray(json)
                    for (i in 0 until array.length()) {
                        val item = array.getJSONObject(i)
                        item.getString("name")
                        val ids = item.getJSONArray("songs")
                        for (j in 0 until ids.length()) ids.getLong(j)
                    }
                }
            }
        } catch (e: JSONException) {
            return false
        }
        prefs.edit {
            clear()
            restored.forEach { (key, value) ->
                when (value) {
                    is Boolean -> putBoolean(key, value)
                    is Int -> putInt(key, value)
                    is String -> putString(key, value)
                }
            }
        }
        return true
    }

    private fun favouriteKey(id: Long) = "$FAVOURITE_PREFIX$id"

    companion object {
        const val FAVOURITE_PREFIX = "fav_"
        const val PREFS = "music_library"
        const val KEY_APP_LANGUAGE = "app_language"
        const val KEY_PLAYLISTS = "playlists"
        const val KEY_GRID_SIZE = "grid_size"
        const val KEY_GRID_STYLE = "grid_style"
        const val KEY_SORT = "sort"
        const val KEY_ALBUM_GRID_SIZE = "album_grid_size"
        const val KEY_ALBUM_GRID_STYLE = "album_grid_style"
        const val KEY_ALBUM_SORT = "album_sort"
        const val KEY_PLAYLIST_GRID_SIZE = "playlist_grid_size"
        const val KEY_PLAYLIST_SORT = "playlist_sort"
        const val KEY_ARTIST_GRID_SIZE = "artist_grid_size"
        const val KEY_ARTIST_SORT = "artist_sort"
        const val KEY_WAVEFORM = "waveform"
        const val KEY_REPEAT_MODE = "repeat_mode"
        const val KEY_CIRCULAR = "circular_player"
        const val KEY_EQ_ENABLED = "eq_enabled"
        const val KEY_EQ_BANDS = "eq_bands"
        const val KEY_LYRICS_LANGUAGE = "lyrics_language"
        const val KEY_ARTWORK = "artwork"
        const val KEY_PLAYER_THEME = "player_theme"
        const val KEY_THEME = "theme_mode"
        const val KEY_ACCENT = "accent"
        const val KEY_AUTO_PLAY = "auto_play"
        const val KEY_RESET_SHUFFLE = "reset_shuffle"
        const val KEY_HOME_ARTIST = "home_artist_style"
        const val KEY_HOME_ALBUM = "home_album_style"
        const val KEY_CATEGORIES = "library_categories"
        const val KEY_EQ_PRESET = "eq_preset"
        const val KEY_BASS = "bass_boost"
        const val KEY_VIRTUALIZER = "virtualizer"
        const val KEY_CREATIONS = "creations"
        const val KEY_NOTIFICATIONS_ASKED = "notifications_asked"
        const val KEY_LANGUAGE_CHOSEN = "language_chosen"
        const val KEY_PERMISSION_STEP = "permission_step"
        const val KEY_THEME_STEP = "theme_step"
        const val KEY_INTRO_STEP = "intro_step"
        const val BACKUP_ID = "music_player_backup"

        fun savedLanguage(context: Context): String {
            val prefs = (context.applicationContext ?: context)
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            return prefs.getString(KEY_APP_LANGUAGE, "").orEmpty()
        }
    }
}
