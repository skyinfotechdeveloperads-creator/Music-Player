package com.musicplayre.audiocutter.activities

import android.content.Context
import android.content.Intent
import android.graphics.RenderEffect
import android.graphics.Shader
import android.media.audiofx.Equalizer
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import com.musicplayre.audiocutter.ads.InterstitialAdManager
import com.musicplayre.audiocutter.listeners.PlaybackListener
import com.musicplayre.audiocutter.models.EqualizerPreset
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.repository.LibraryRepository
import com.musicplayre.audiocutter.ui.components.KnobView
import com.musicplayre.audiocutter.ui.components.MiniPlayer
import com.musicplayre.audiocutter.ui.components.ToggleSwitch
import com.musicplayre.audiocutter.ui.components.VerticalSlider
import com.musicplayre.audiocutter.utils.Animations
import com.musicplayre.audiocutter.utils.ArtworkLoader
import com.musicplayre.audiocutter.utils.MusicPlayer
import java.util.Locale
import kotlin.math.roundToInt

class EqualizerActivity : BaseActivity(), PlaybackListener {

    private lateinit var library: LibraryRepository
    private lateinit var eq: Equalizer
    private lateinit var artwork: ArtworkLoader
    private lateinit var miniPlayer: MiniPlayer
    private lateinit var toggle: ToggleSwitch
    private lateinit var body: View
    private lateinit var presets: LinearLayout
    private lateinit var presetsScroll: HorizontalScrollView
    private lateinit var bass: KnobView
    private lateinit var virtualizer: KnobView
    private lateinit var backdrop: ImageView

    private val sliders = mutableListOf<VerticalSlider>()
    private val values = mutableListOf<TextView>()
    private var levels = mutableListOf<Short>()
    private var min = 0
    private var max = 0
    private var leaving = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MusicPlayer.init(this)
        val equalizer = MusicPlayer.equalizer
        if (equalizer == null) {
            finish()
            return
        }
        eq = equalizer
        setContentView(R.layout.activity_equalizer)
        library = LibraryRepository(this)
        artwork = ArtworkLoader(this)

        val range = eq.bandLevelRange
        min = range[0].toInt()
        max = range[1].toInt()
        val saved = library.equalizerBands
        levels = MutableList(eq.numberOfBands.toInt()) { saved.getOrNull(it) ?: 0 }

        findViewById<View>(R.id.eq_back).setOnClickListener { finish() }
        backdrop = findViewById(R.id.eq_backdrop)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            backdrop.setRenderEffect(RenderEffect.createBlurEffect(40f, 40f, Shader.TileMode.CLAMP))
        }
        body = findViewById(R.id.eq_body)
        presets = findViewById(R.id.eq_presets)
        presetsScroll = findViewById(R.id.eq_presets_scroll)
        toggle = findViewById(R.id.eq_enabled)
        toggle.offColor = ContextCompat.getColor(this, R.color.background_dark)
        bass = findViewById(R.id.eq_bass)
        virtualizer = findViewById(R.id.eq_virtualizer)

        buildBands()
        buildPresets()
        bass.setValue(library.bassBoost / 1000f)
        virtualizer.setValue(library.virtualizer / 1000f)
        bass.onChanged = { library.bassBoost = (it * 1000).roundToInt(); MusicPlayer.applyAudioEffects() }
        virtualizer.onChanged = { library.virtualizer = (it * 1000).roundToInt(); MusicPlayer.applyAudioEffects() }

        toggle.setChecked(library.equalizerEnabled)
        toggle.onChanged = { setEnabled(it) }
        applyEnabled(library.equalizerEnabled, animate = false)

        findViewById<View>(R.id.eq_reset).setOnClickListener { view ->
            view.animate().rotationBy(-360f).setDuration(450).setInterpolator(Animations.smooth).start()
            library.bassBoost = 0
            library.virtualizer = 0
            bass.setValue(0f, animate = true)
            virtualizer.setValue(0f, animate = true)
            usePreset(EqualizerPreset.FLAT)
        }

        miniPlayer = MiniPlayer(findViewById(R.id.bottom_panel), findViewById(R.id.mini_player), ::openPlayer) {}
        miniPlayer.setDocked(true)
        MusicPlayer.addListener(this)
        onPlaybackChanged()
        InterstitialAdManager.preload(this)
        if (savedInstanceState == null && library.equalizerEnabled) Animations.fadeIn(body, 60L, 14f)
    }

    override fun finish() {
        if (leaving || !::eq.isInitialized) {
            super.finish()
            return
        }
        leaving = true
        InterstitialAdManager.show(this) {
            if (!isDestroyed) super.finish()
        }
    }

    override fun onDestroy() {
        if (::miniPlayer.isInitialized) {
            MusicPlayer.removeListener(this)
            miniPlayer.release()
            artwork.shutdown()
        }
        super.onDestroy()
    }

    override fun onPlaybackChanged() {
        val song = MusicPlayer.current
        if (song == null) {
            backdrop.tag = null
            backdrop.setImageDrawable(null)
        } else if (backdrop.tag != song.id) {
            artwork.load(backdrop, song.id)
            backdrop.background = null
        }
    }

    private fun openPlayer() {
        startActivity(
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(MainActivity.EXTRA_OPEN_PLAYER, true)
        )
    }

    private fun buildBands() {
        val bands = findViewById<LinearLayout>(R.id.eq_bands)
        levels.forEachIndexed { band, level ->
            val column = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
            }
            val value = label(format(level))
            val slider = VerticalSlider(this).apply {
                setValue(toFraction(level))
                onChanged = { fraction ->
                    val newLevel = (min + fraction * (max - min)).roundToInt().toShort()
                    levels[band] = newLevel
                    value.text = format(newLevel)
                    library.equalizerBands = levels
                    if (library.equalizerPreset != null) {
                        library.equalizerPreset = null
                        highlightPreset()
                    }
                    MusicPlayer.applyAudioEffects()
                }
            }
            val hz = eq.getCenterFreq(band.toShort()) / 1000
            val name = if (hz >= 1000) "${(hz / 1000f).roundToInt()}K HZ" else "${hz}HZ"
            slider.contentDescription = name
            column.addView(value)
            column.addView(slider, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply {
                topMargin = dp(2)
                bottomMargin = dp(2)
            })
            column.addView(label(name))
            bands.addView(column, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
            sliders += slider
            values += value
        }
    }

    private fun buildPresets() {
        EqualizerPreset.entries.forEach { preset ->
            val chip = TextView(this).apply {
                setText(preset.label)
                tag = preset
                textSize = 13f
                includeFontPadding = false
                gravity = Gravity.CENTER
                setPadding(dp(11), 0, dp(11), 0)
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    if (!library.equalizerEnabled) {
                        toggle.setChecked(true, animate = true)
                        setEnabled(true)
                    }
                    usePreset(preset)
                }
                Animations.pressable(this)
            }
            presets.addView(chip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT).apply {
                marginEnd = dp(4)
            })
        }
        highlightPreset()
        presets.post {
            val selected = (0 until presets.childCount).map(presets::getChildAt).firstOrNull { it.isSelected }
            if (selected != null && selected.right > presetsScroll.width) presetsScroll.scrollTo(selected.left - dp(40), 0)
        }
    }

    private fun usePreset(preset: EqualizerPreset) {
        MusicPlayer.usePreset(preset)
        levels = library.equalizerBands.toMutableList()
        levels.forEachIndexed { i, level ->
            sliders[i].setValue(toFraction(level), animate = true)
            values[i].text = format(level)
        }
        highlightPreset()
    }

    private fun highlightPreset() {
        val current = library.equalizerPreset
        for (i in 0 until presets.childCount) {
            val chip = presets.getChildAt(i) as TextView
            val selected = chip.tag == current
            chip.isSelected = selected
            chip.setBackgroundResource(if (selected) R.drawable.bg_eq_chip else 0)
            chip.setTextColor(ContextCompat.getColor(this, if (selected) R.color.on_accent else R.color.white))
            chip.typeface = ResourcesCompat.getFont(this, if (selected) R.font.jost_medium else R.font.jost_regular)
        }
    }

    private fun setEnabled(enabled: Boolean) {
        library.equalizerEnabled = enabled
        MusicPlayer.applyAudioEffects()
        applyEnabled(enabled, animate = true)
    }

    private fun applyEnabled(enabled: Boolean, animate: Boolean) {
        val alpha = if (enabled) 1f else 0.4f
        if (animate) body.animate().alpha(alpha).setDuration(220).start() else body.alpha = alpha
        sliders.forEach { it.isEnabled = enabled }
        bass.isEnabled = enabled
        virtualizer.isEnabled = enabled
    }

    private fun label(text: String) = TextView(this).apply {
        this.text = text
        textSize = 10.5f
        includeFontPadding = false
        typeface = ResourcesCompat.getFont(context, R.font.jost_regular)
        setTextColor(ContextCompat.getColor(context, R.color.white))
        gravity = Gravity.CENTER
        maxLines = 1
    }

    private fun toFraction(level: Short) = (level - min).toFloat() / (max - min).coerceAtLeast(1)
    private fun format(level: Short) = String.format(Locale.US, "%.1f", level / 100f)
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    companion object {
        fun open(context: Context) {
            MusicPlayer.init(context)
            if (MusicPlayer.equalizer == null) {
                Toast.makeText(context, R.string.equalizer_unavailable, Toast.LENGTH_SHORT).show()
                return
            }
            context.startActivity(Intent(context, EqualizerActivity::class.java))
        }
    }
}
