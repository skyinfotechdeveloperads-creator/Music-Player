package com.musicplayre.audiocutter.adapters

import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.recyclerview.widget.RecyclerView
import com.musicplayre.audiocutter.models.DesignBounds
import com.musicplayre.audiocutter.models.IntroPage
import com.musicplayre.audiocutter.R

class IntroPagerAdapter(private val pages: List<IntroPage>) :
    RecyclerView.Adapter<IntroPagerAdapter.PageViewHolder>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PageViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_intro_page, parent, false)
        return PageViewHolder(view)
    }

    override fun onBindViewHolder(holder: PageViewHolder, position: Int) {
        holder.bind(pages[position])
    }

    override fun getItemCount(): Int = pages.size

    class PageViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val image: ImageView = itemView.findViewById(R.id.intro_image)
        private val shadow: View = itemView.findViewById(R.id.intro_shadow)
        private val title: TextView = itemView.findViewById(R.id.intro_title)
        private val description: TextView = itemView.findViewById(R.id.intro_description)

        init {
            val width = itemView.resources.displayMetrics.widthPixels
            fun px(value: Float) = IntroPage.scale(value, width)
            title.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(47f))
            title.lineHeight = px(55f).toInt()
            description.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(27f))
            description.lineHeight = px(32f).toInt()
            (description.layoutParams as ViewGroup.MarginLayoutParams).topMargin = px(20f).toInt()
        }

        fun bind(page: IntroPage) {
            image.setImageResource(page.image)
            title.setText(page.title)
            description.setText(page.description)
            image.place(page.imageBounds)
            shadow.place(page.shadowBounds)
        }

        private fun View.place(bounds: DesignBounds) {
            val params = layoutParams as ConstraintLayout.LayoutParams
            params.matchConstraintPercentWidth = bounds.width / IntroPage.HERO_WIDTH
            params.matchConstraintPercentHeight = bounds.height / IntroPage.HERO_HEIGHT
            params.horizontalBias = bounds.x / (IntroPage.HERO_WIDTH - bounds.width)
            params.verticalBias = bounds.y / (IntroPage.HERO_HEIGHT - bounds.height)
            layoutParams = params
        }
    }
}
