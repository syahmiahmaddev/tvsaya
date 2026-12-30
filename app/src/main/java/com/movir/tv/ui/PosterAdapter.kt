package com.movir.tv.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions
import com.movir.tv.R
import com.movir.tv.data.MediaItem
import java.util.Locale

class PosterAdapter(
    private var items: List<MediaItem> = emptyList(),
    private val onItemClick: (MediaItem) -> Unit,
    private val onItemFocused: ((MediaItem) -> Unit)? = null
) : RecyclerView.Adapter<PosterAdapter.PosterVH>() {

    fun submitList(newItems: List<MediaItem>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PosterVH {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_poster_card, parent, false)
        return PosterVH(view)
    }

    override fun onBindViewHolder(holder: PosterVH, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class PosterVH(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val posterImage: ImageView = itemView.findViewById(R.id.posterImage)
        private val rankBadge: TextView = itemView.findViewById(R.id.rankBadge)
        private val ratingBadge: TextView = itemView.findViewById(R.id.ratingBadge)
        private val posterTitle: TextView = itemView.findViewById(R.id.posterTitle)
        private val watchProgressBar: ProgressBar = itemView.findViewById(R.id.watchProgressBar)

        fun bind(item: MediaItem) {
            posterTitle.text = item.displayTitle

            if (item.rankNumber in 1..10) {
                rankBadge.visibility = View.VISIBLE
                rankBadge.text = "#${item.rankNumber}"
            } else {
                rankBadge.visibility = View.GONE
            }

            if (!item.resumeBadge.isNullOrBlank()) {
                ratingBadge.visibility = View.VISIBLE
                ratingBadge.text = item.resumeBadge
                ratingBadge.setTextColor(ContextCompat.getColor(itemView.context, R.color.text_primary))
            } else if (item.voteAverage > 0.0) {
                ratingBadge.visibility = View.VISIBLE
                ratingBadge.text = String.format(Locale.US, "★ %.1f", item.voteAverage)
                ratingBadge.setTextColor(ContextCompat.getColor(itemView.context, R.color.accent_gold))
            } else {
                ratingBadge.visibility = View.GONE
            }

            if (item.progressPercent > 0) {
                watchProgressBar.visibility = View.VISIBLE
                watchProgressBar.progress = item.progressPercent
            } else {
                watchProgressBar.visibility = View.GONE
            }

            Glide.with(itemView.context)
                .load(item.posterUrl)
                .transition(DrawableTransitionOptions.withCrossFade(200))
                .centerCrop()
                .into(posterImage)

            itemView.setOnClickListener { onItemClick(item) }
            itemView.setOnFocusChangeListener { v, hasFocus ->
                v.animate()
                    .scaleX(if (hasFocus) 1.09f else 1.0f)
                    .scaleY(if (hasFocus) 1.09f else 1.0f)
                    .translationZ(if (hasFocus) 12f else 0f)
                    .setDuration(140)
                    .start()
                if (hasFocus) {
                    onItemFocused?.invoke(item)
                }
            }
        }
    }
}
