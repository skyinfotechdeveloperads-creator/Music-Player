package com.musicplayre.audiocutter.ui.dialogs

import android.annotation.SuppressLint
import android.content.ContentUris
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.drawable.GradientDrawable
import android.provider.MediaStore
import android.util.Size
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.musicplayre.audiocutter.models.LibraryCategory
import com.musicplayre.audiocutter.models.PlayerTheme
import com.musicplayre.audiocutter.models.SongSort
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.repository.LibraryRepository
import com.musicplayre.audiocutter.repository.SongRepository
import com.musicplayre.audiocutter.ui.components.BottomNavTab
import com.musicplayre.audiocutter.ui.screens.PlayerThemePreview
import com.musicplayre.audiocutter.utils.Animations
import com.musicplayre.audiocutter.utils.AppTheme
import com.musicplayre.audiocutter.utils.AudioPermission
import com.musicplayre.audiocutter.utils.MusicPlayer
import java.util.Collections
import kotlin.math.abs

/** Dialogs used by the settings pages. */
class SettingsDialogs(private val activity: ComponentActivity) {

    private val library = LibraryRepository(activity)
    private val density = activity.resources.displayMetrics.density
    private val inflater = LayoutInflater.from(activity)

    fun <T> showChoice(title: String, options: List<T>, selected: T, label: (T) -> String, onPick: (T) -> Unit) {
        val dialog = OverlayDialog(activity, R.layout.dialog_choice)
        dialog.content.findViewById<TextView>(R.id.choice_title).text = title
        val items = dialog.content.findViewById<LinearLayout>(R.id.choice_items)
        options.forEach { option ->
            val row = inflater.inflate(R.layout.item_popup_option, items, false)
            row.layoutParams.height = dp(31)
            row.findViewById<TextView>(R.id.popup_label).apply {
                text = label(option)
                textSize = 12.5f
            }
            val radio = row.findViewById<View>(R.id.popup_radio)
            radio.isVisible = true
            radio.isSelected = option == selected
            row.setOnClickListener {
                dialog.dismiss()
                if (option != selected) onPick(option)
            }
            items.addView(row)
        }
        dialog.show()
    }

    fun showAccent(onPicked: () -> Unit) {
        val dialog = OverlayDialog(activity, R.layout.dialog_accent)
        val view = dialog.content
        val palette = AppTheme.palette(activity)
        var chosen = library.accent
        val title = view.findViewById<TextView>(R.id.accent_title)
        val grid = view.findViewById<GridLayout>(R.id.accent_grid)
        val shades = view.findViewById<LinearLayout>(R.id.accent_shades)
        val ok = view.findViewById<TextView>(R.id.accent_ok)
        val white = ContextCompat.getColor(activity, R.color.white)

        val swatches = (0 until FAMILIES).map { family ->
            ImageView(activity).apply {
                setImageResource(R.drawable.ic_check)
                scaleType = ImageView.ScaleType.CENTER_INSIDE
                setPadding(dp(6), dp(6), dp(6), dp(6))
                isClickable = true
                isFocusable = true
                grid.addView(this, GridLayout.LayoutParams().apply {
                    width = dp(22)
                    height = dp(22)
                    setMargins(dp(9), dp(6), dp(9), dp(6))
                })
                Animations.pressable(this)
            }
        }
        val shadeViews = (0 until SHADES).map {
            ImageView(activity).apply {
                setImageResource(R.drawable.ic_check)
                scaleType = ImageView.ScaleType.CENTER
                isClickable = true
                isFocusable = true
                shades.addView(this, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
            }
        }
        fun refresh() {
            val family = chosen / SHADES
            swatches.forEachIndexed { i, swatch ->
                val selected = i == family
                swatch.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(palette[i * SHADES])
                    if (selected) setStroke(dp(1) + 1, white)
                }
                swatch.imageAlpha = if (selected) 255 else 0
            }
            shadeViews.forEachIndexed { i, shade ->
                shade.setBackgroundColor(palette[family * SHADES + i])
                shade.imageAlpha = if (chosen % SHADES == i) 255 else 0
            }
            title.setTextColor(palette[chosen])
            ok.backgroundTintList = ColorStateList.valueOf(palette[chosen])
        }
        swatches.forEachIndexed { i, swatch ->
            swatch.setOnClickListener {
                chosen = i * SHADES + chosen % SHADES
                refresh()
            }
        }
        shadeViews.forEachIndexed { i, shade ->
            shade.setOnClickListener {
                chosen = chosen / SHADES * SHADES + i
                refresh()
            }
        }
        refresh()
        view.findViewById<View>(R.id.accent_cancel).setOnClickListener { dialog.dismiss() }
        ok.setOnClickListener {
            dialog.dismiss()
            if (chosen != library.accent) {
                library.accent = chosen
                onPicked()
            }
        }
        dialog.show()
    }

    fun showPlayerTheme(onPicked: () -> Unit) {
        val dialog = OverlayDialog(activity, R.layout.dialog_player_theme)
        val view = dialog.content
        view.clipToOutline = true
        val pager = view.findViewById<ViewPager2>(R.id.theme_pager)
        val name = view.findViewById<TextView>(R.id.theme_name)
        val dots = view.findViewById<LinearLayout>(R.id.theme_dots)
        val themes = PlayerTheme.entries
        val previews = arrayOfNulls<Bitmap>(themes.size)

        val adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
                val page = FrameLayout(parent.context).apply {
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                }
                page.addView(ImageView(parent.context).apply {
                    scaleType = ImageView.ScaleType.FIT_CENTER
                }, FrameLayout.LayoutParams(dp(158), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER))
                return object : RecyclerView.ViewHolder(page) {}
            }

            override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
                val image = (holder.itemView as FrameLayout).getChildAt(0) as ImageView
                image.setImageBitmap(previews[position])
                image.contentDescription = activity.getString(themes[position].label)
            }

            override fun getItemCount() = themes.size
        }
        pager.adapter = adapter
        pager.offscreenPageLimit = 1
        val list = pager.getChildAt(0) as RecyclerView
        val side = dp(60)
        list.setPadding(side, 0, side, 0)
        list.clipToPadding = false
        list.overScrollMode = View.OVER_SCROLL_NEVER
        list.itemAnimator = null
        pager.setPageTransformer { page, position ->
            val offset = abs(position).coerceAtMost(1f)
            val scale = 1f - 0.18f * offset
            page.scaleX = scale
            page.scaleY = scale
            page.alpha = 1f - 0.3f * offset
        }

        val dotViews = themes.map {
            View(activity).also { dot ->
                dots.addView(dot, LinearLayout.LayoutParams(dp(4), dp(4)).apply { marginEnd = dp(4) })
            }
        }
        fun select(position: Int) {
            name.setText(themes[position].label)
            dotViews.forEachIndexed { i, dot ->
                val active = i == position
                dot.updateLayoutParams { width = dp(if (active) 10 else 4) }
                dot.background = GradientDrawable().apply {
                    cornerRadius = 2 * density
                    setColor(ContextCompat.getColor(activity, if (active) R.color.white else R.color.divider_gray))
                }
            }
        }
        pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) = select(position)
        })
        val initial = library.playerTheme.ordinal
        pager.setCurrentItem(initial, false)
        select(initial)

        var open = true
        dialog.onDismiss = { open = false }
        val app = activity.applicationContext
        Thread {
            val song = MusicPlayer.current?.takeUnless { it.isRadio } ?: if (AudioPermission.isGranted(app)) {
                try { SongSort.TITLE.apply(SongRepository(app).loadSongs()).firstOrNull() } catch (e: SecurityException) { null }
            } else null
            val artwork = song?.let {
                try {
                    app.contentResolver.loadThumbnail(
                        ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, it.id), Size(400, 400), null
                    )
                } catch (e: Exception) { null }
            }?.let { if (it.config == Bitmap.Config.HARDWARE) it.copy(Bitmap.Config.ARGB_8888, false) else it }
            val order = themes.indices.sortedBy { abs(it - initial) }.toMutableList()
            val renderNext = object : Runnable {
                override fun run() {
                    if (!open || activity.isDestroyed || order.isEmpty()) return
                    val i = order.removeAt(0)
                    previews[i] = PlayerThemePreview.render(activity, themes[i], song, artwork)
                    adapter.notifyItemChanged(i)
                    if (i == initial) Animations.fadeIn(pager, offsetDp = 6f)
                    pager.postDelayed(this, 16)
                }
            }
            activity.runOnUiThread(renderNext)
        }.start()

        view.findViewById<View>(R.id.theme_set).setOnClickListener {
            library.playerTheme = themes[pager.currentItem]
            dialog.dismiss()
            onPicked()
        }
        dialog.show()
    }

    @SuppressLint("ClickableViewAccessibility", "NotifyDataSetChanged")
    fun showCategories(onSaved: () -> Unit) {
        val dialog = OverlayDialog(activity, R.layout.dialog_categories)
        val view = dialog.content
        val list = view.findViewById<RecyclerView>(R.id.categories_list)
        val items = library.libraryCategories.toMutableList()
        lateinit var touch: ItemTouchHelper

        val adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
                val row = inflater.inflate(R.layout.item_category, parent, false)
                val holder = object : RecyclerView.ViewHolder(row) {}
                row.findViewById<View>(R.id.category_handle).setOnTouchListener { _, event ->
                    if (event.actionMasked == MotionEvent.ACTION_DOWN) touch.startDrag(holder)
                    false
                }
                row.setOnClickListener {
                    val index = holder.bindingAdapterPosition
                    if (index == RecyclerView.NO_POSITION) return@setOnClickListener
                    val item = items[index]
                    if (item.tab == BottomNavTab.HOME) {
                        Toast.makeText(activity, R.string.library_categories_home, Toast.LENGTH_SHORT).show()
                        return@setOnClickListener
                    }
                    items[index] = item.copy(visible = !item.visible)
                    val check = row.findViewById<View>(R.id.category_check)
                    check.isSelected = !item.visible
                    Animations.pop(check)
                }
                return holder
            }

            override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
                val item = items[position]
                holder.itemView.findViewById<TextView>(R.id.category_label).setText(item.tab.label)
                holder.itemView.findViewById<View>(R.id.category_check).isSelected = item.visible
            }

            override fun getItemCount() = items.size
        }
        list.layoutManager = LinearLayoutManager(activity)
        list.adapter = adapter
        touch = ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0) {
            override fun onMove(rv: RecyclerView, from: RecyclerView.ViewHolder, to: RecyclerView.ViewHolder): Boolean {
                val a = from.bindingAdapterPosition
                val b = to.bindingAdapterPosition
                Collections.swap(items, a, b)
                adapter.notifyItemMoved(a, b)
                return true
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {}
        })
        touch.attachToRecyclerView(list)

        view.findViewById<View>(R.id.categories_reset).setOnClickListener {
            items.clear()
            items += LibraryCategory.defaults
            adapter.notifyDataSetChanged()
        }
        view.findViewById<View>(R.id.categories_cancel).setOnClickListener { dialog.dismiss() }
        view.findViewById<View>(R.id.categories_ok).setOnClickListener {
            dialog.dismiss()
            if (items != library.libraryCategories) {
                library.libraryCategories = items
                onSaved()
            }
        }
        dialog.show()
    }

    private fun dp(value: Int) = (value * density).toInt()

    private companion object {
        const val FAMILIES = 8
        const val SHADES = 4
    }
}
