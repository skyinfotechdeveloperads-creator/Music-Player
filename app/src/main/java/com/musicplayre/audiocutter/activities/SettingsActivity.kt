package com.musicplayre.audiocutter.activities

import android.content.Intent
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.isVisible
import com.musicplayre.audiocutter.ads.NativeAdSize
import com.musicplayre.audiocutter.ads.NativeAdSlot
import com.musicplayre.audiocutter.ads.NativeAds
import com.musicplayre.audiocutter.models.GridStyle
import com.musicplayre.audiocutter.models.ThemeMode
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.repository.LibraryRepository
import com.musicplayre.audiocutter.ui.components.ToggleSwitch
import com.musicplayre.audiocutter.ui.dialogs.PlayerDialogs
import com.musicplayre.audiocutter.ui.dialogs.PlayerDialogs.Item
import com.musicplayre.audiocutter.ui.dialogs.SettingsDialogs
import com.musicplayre.audiocutter.utils.Animations
import com.musicplayre.audiocutter.utils.AppActions
import com.musicplayre.audiocutter.utils.AppTheme
import com.musicplayre.audiocutter.utils.MusicPlayer
import java.io.IOException

class SettingsActivity : BaseActivity() {

    private enum class Page(@param:StringRes val title: Int) {
        MAIN(R.string.settings_title),
        LOOK(R.string.settings_look),
        NOW_PLAYING(R.string.tab_now_playing),
        AUDIO(R.string.settings_audio),
        PERSONALIZE(R.string.personalize)
    }

    private lateinit var library: LibraryRepository
    private lateinit var dialogs: PlayerDialogs
    private lateinit var settingsDialogs: SettingsDialogs
    private lateinit var items: LinearLayout
    private lateinit var title: TextView
    private lateinit var scroll: ScrollView
    private var page = Page.MAIN
    private var needsReload = false
    private var animateRows = true
    private var settingsAd: NativeAdSlot? = null

    private val backupLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
        it?.let(::writeBackup)
    }
    private val restoreLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) {
        it?.let(::readBackup)
    }

    private val backToMain = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = open(Page.MAIN)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        library = LibraryRepository(this)
        dialogs = PlayerDialogs(this)
        settingsDialogs = SettingsDialogs(this)
        MusicPlayer.init(this)
        if (savedInstanceState?.getBoolean(KEY_RELOAD) == true) markReload()

        items = findViewById(R.id.settings_items)
        title = findViewById(R.id.toolbar_title)
        scroll = findViewById(R.id.settings_scroll)
        onBackPressedDispatcher.addCallback(this, backToMain)
        findViewById<View>(R.id.toolbar_back).setOnClickListener { onBackPressedDispatcher.onBackPressed() }

        val restored = savedInstanceState?.getString(KEY_PAGE)?.let(Page::valueOf)
        open(restored ?: Page.MAIN, animate = savedInstanceState == null)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_RELOAD, needsReload)
        outState.putString(KEY_PAGE, page.name)
    }

    private fun markReload() {
        needsReload = true
        setResult(RESULT_RELOAD)
    }

    private fun applyThemeChange() {
        markReload()
        recreate()
    }

    private fun open(target: Page, animate: Boolean = true) {
        page = target
        backToMain.isEnabled = target != Page.MAIN
        title.setText(target.title)
        if (animate) Animations.fadeIn(title, offsetDp = 4f)
        render(animate)
        scroll.scrollTo(0, 0)
    }

    private fun refresh() = render(false)

    override fun onDestroy() {
        settingsAd?.destroy()
        settingsAd = null
        super.onDestroy()
    }

    private fun render(animate: Boolean) {
        animateRows = animate
        settingsAd?.destroy()
        settingsAd = null
        items.removeAllViews()
        when (page) {
            Page.MAIN -> showMain()
            Page.LOOK -> showLook()
            Page.NOW_PLAYING -> showNowPlaying()
            Page.AUDIO -> showAudio()
            Page.PERSONALIZE -> showPersonalize()
        }
    }

    private fun addRow(row: View) {
        if (animateRows) Animations.fadeIn(row, 40L + items.childCount * 25L, 10f)
        items.addView(row)
    }

    private fun showMain() {
        fun add(@DrawableRes icon: Int, @StringRes title: Int, @StringRes subtitle: Int, action: () -> Unit) {
            val row = layoutInflater.inflate(R.layout.item_setting, items, false)
            row.findViewById<ImageView>(R.id.setting_icon).setImageResource(icon)
            row.findViewById<TextView>(R.id.setting_title).setText(title)
            row.findViewById<TextView>(R.id.setting_subtitle).setText(subtitle)
            row.setOnClickListener { action() }
            addRow(row)
        }
        add(R.drawable.ic_language, R.string.settings_language, R.string.settings_language_desc) {
            startActivity(LanguageActivity.fromSettings(this))
        }
        add(R.drawable.ic_setting_look, R.string.settings_look, R.string.settings_look_desc) { open(Page.LOOK) }
        add(R.drawable.ic_setting_now_playing, R.string.tab_now_playing, R.string.settings_now_playing_desc) { open(Page.NOW_PLAYING) }
        add(R.drawable.ic_setting_audio, R.string.settings_audio, R.string.settings_audio_desc) { open(Page.AUDIO) }
        add(R.drawable.ic_setting_personalizer, R.string.settings_personalizer, R.string.settings_personalizer_desc) { open(Page.PERSONALIZE) }
        add(R.drawable.ic_setting_images, R.string.settings_images, R.string.settings_images_desc, ::showImages)
        add(R.drawable.ic_setting_notification, R.string.settings_notification, R.string.settings_notification_desc, ::openNotifications)
        add(R.drawable.ic_setting_backup, R.string.settings_backup, R.string.settings_backup_desc, ::showBackup)
        add(R.drawable.ic_setting_about, R.string.settings_about, R.string.settings_about_desc, ::showAbout)
        val ad = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                val margin = (12 * resources.displayMetrics.density).toInt()
                setMargins(margin, margin, margin, margin)
            }
        }
        items.addView(ad)
        settingsAd = NativeAds.show(ad, NativeAdSize.MEDIUM)
    }

    private fun showLook() {
        section(R.string.section_theme)
        option(R.drawable.ic_opt_theme, R.string.app_theme, text(library.themeMode.label)) {
            settingsDialogs.showChoice(text(R.string.app_theme), ThemeMode.entries, library.themeMode, { text(it.label) }) {
                library.themeMode = it
                applyThemeChange()
            }
        }
        divider()
        section(R.string.section_colors)
        val row = option(R.drawable.ic_opt_color, R.string.accent_color, text(R.string.accent_color_desc)) {
            settingsDialogs.showAccent(::applyThemeChange)
        }
        row.findViewById<View>(R.id.option_arrow).isVisible = false
        row.findViewById<View>(R.id.option_color).isVisible = true
    }

    private fun showNowPlaying() {
        spacer()
        option(R.drawable.ic_opt_now_playing, R.string.player_theme, text(library.playerTheme.label)) {
            settingsDialogs.showPlayerTheme(::refresh)
        }
    }

    private fun showAudio() {
        spacer()
        option(R.drawable.ic_equalizer, R.string.action_equalizer, null, tint = true) { EqualizerActivity.open(this) }
        divider()
        switchOption(R.drawable.ic_opt_autoplay, R.string.auto_play, R.string.auto_play_desc, library.autoPlay) {
            library.autoPlay = it
        }
        divider()
        switchOption(R.drawable.ic_opt_shuffle, R.string.shuffle_mode, R.string.shuffle_mode_desc, library.resetShuffle) {
            library.resetShuffle = it
        }
    }

    private fun showPersonalize() {
        section(R.string.section_home)
        option(R.drawable.ic_nav_artist, R.string.artist_grid, text(library.homeArtistStyle.label), tint = true) {
            chooseGrid(R.string.artist_grid_title, library.homeArtistStyle) { library.homeArtistStyle = it }
        }
        divider()
        option(R.drawable.ic_nav_album, R.string.album_grid, text(library.homeAlbumStyle.label), tint = true) {
            chooseGrid(R.string.album_grid_title, library.homeAlbumStyle) { library.homeAlbumStyle = it }
        }
        divider()
        section(R.string.section_library)
        option(R.drawable.ic_opt_categories, R.string.library_categories, text(R.string.library_categories_desc)) {
            settingsDialogs.showCategories(::markReload)
        }
        divider()
    }

    private fun chooseGrid(@StringRes title: Int, current: GridStyle, onPick: (GridStyle) -> Unit) =
        settingsDialogs.showChoice(text(title), GridStyle.entries, current, { text(it.label) }) {
            onPick(it)
            markReload()
            refresh()
        }

    private fun option(
        @DrawableRes icon: Int,
        @StringRes title: Int,
        subtitle: String?,
        tint: Boolean = false,
        action: () -> Unit
    ): View {
        val row = layoutInflater.inflate(R.layout.item_option, items, false)
        row.findViewById<ImageView>(R.id.option_icon).apply {
            setImageResource(icon)
            if (tint) imageTintList = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.white))
        }
        row.findViewById<TextView>(R.id.option_title).setText(title)
        row.findViewById<TextView>(R.id.option_subtitle).apply {
            text = subtitle
            isVisible = subtitle != null
        }
        row.setOnClickListener { action() }
        addRow(row)
        return row
    }

    private fun switchOption(
        @DrawableRes icon: Int, @StringRes title: Int, @StringRes subtitle: Int, value: Boolean, onChange: (Boolean) -> Unit
    ) {
        lateinit var switch: ToggleSwitch
        val row = option(icon, title, text(subtitle)) { switch.performClick() }
        row.findViewById<View>(R.id.option_arrow).isVisible = false
        switch = row.findViewById(R.id.option_switch)
        switch.isVisible = true
        switch.contentDescription = text(title)
        switch.setChecked(value)
        switch.onChanged = onChange
    }

    private fun section(@StringRes label: Int) {
        val view = TextView(this).apply {
            setText(label)
            setTextColor(AppTheme.accent(context))
            textSize = 11f
            typeface = ResourcesCompat.getFont(context, R.font.jost_medium)
            includeFontPadding = false
            setPadding(dp(44), dp(20), dp(16), dp(2))
        }
        addRow(view)
    }

    private fun divider() {
        val view = View(this).apply {
            setBackgroundColor(ContextCompat.getColor(context, R.color.setting_divider))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).apply {
                marginStart = dp(16)
                marginEnd = dp(16)
            }
        }
        addRow(view)
    }

    private fun spacer() {
        items.addView(View(this), LinearLayout.LayoutParams(1, dp(6)))
    }

    private fun showImages() = dialogs.showList(text(R.string.settings_images), listOf(
        toggle(R.string.settings_show_artwork, library.artworkEnabled) {
            library.artworkEnabled = it
            markReload()
        }
    ))

    private fun openNotifications() {
        startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        )
    }

    private fun showBackup() = dialogs.showList(text(R.string.settings_backup), listOf(
        Item(text(R.string.settings_backup_create)) { backupLauncher.launch(BACKUP_FILE) },
        Item(text(R.string.settings_backup_restore)) { restoreLauncher.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }
    ))

    private fun writeBackup(uri: Uri) {
        val saved = try {
            contentResolver.openOutputStream(uri, "wt")?.use { it.write(library.backup().toByteArray()) } != null
        } catch (e: IOException) {
            false
        } catch (e: SecurityException) {
            false
        }
        toast(if (saved) R.string.settings_backup_saved else R.string.settings_backup_failed)
    }

    private fun readBackup(uri: Uri) {
        val data = try {
            contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
        } catch (e: IOException) {
            null
        } catch (e: SecurityException) {
            null
        }
        if (data == null || !library.restore(data)) return toast(R.string.settings_restore_failed)
        MusicPlayer.updateRepeat(library.repeatMode)
        MusicPlayer.applyAudioEffects()
        toast(R.string.settings_restored)
        applyThemeChange()
    }

    private fun showAbout() {
        val version = packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()
        dialogs.showList("${text(R.string.app_name)} $version", listOf(
            link(text(R.string.drawer_rate)) { AppActions.rate(this) },
            link(text(R.string.drawer_share)) { AppActions.share(this) },
            link(text(R.string.drawer_privacy)) { AppActions.showPrivacy(this) }
        ))
    }

    private fun link(label: String, onClick: () -> Unit) = Item(label, arrow = true, onClick = onClick)

    private fun toggle(@StringRes label: Int, value: Boolean, onChange: (Boolean) -> Unit): Item {
        var current = value
        return Item(text(label), value, keepOpen = true) {
            current = !current
            onChange(current)
        }
    }

    private fun text(@StringRes id: Int) = getString(id)
    private fun toast(@StringRes id: Int) = Toast.makeText(this, id, Toast.LENGTH_SHORT).show()
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    companion object {
        const val RESULT_RELOAD = RESULT_FIRST_USER
        private const val KEY_RELOAD = "needs_reload"
        private const val KEY_PAGE = "page"
        private const val BACKUP_FILE = "music_player_backup.json"
    }
}
