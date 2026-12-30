package com.movir.tv.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions
import com.movir.tv.R
import com.movir.tv.data.EpisodeItem

class EpisodeAdapter(
    private var episodes: List<EpisodeItem> = emptyList(),
    private val onEpisodeClick: (EpisodeItem) -> Unit
) : RecyclerView.Adapter<EpisodeAdapter.EpisodeVH>() {

    fun submitList(newEpisodes: List<EpisodeItem>) {
        episodes = newEpisodes
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): EpisodeVH {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_episode_card, parent, false)
        return EpisodeVH(view)
    }

    override fun onBindViewHolder(holder: EpisodeVH, position: Int) {
        holder.bind(episodes[position])
    }

    override fun getItemCount(): Int = episodes.size

    inner class EpisodeVH(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val still: ImageView = itemView.findViewById(R.id.episodeStill)
        private val runtime: TextView = itemView.findViewById(R.id.episodeRuntime)
        private val title: TextView = itemView.findViewById(R.id.episodeTitle)
        private val overview: TextView = itemView.findViewById(R.id.episodeOverview)

        fun bind(ep: EpisodeItem) {
            title.text = "${ep.episodeNumber}. ${ep.name}"
            overview.text = ep.overview?.takeIf { it.isNotBlank() } ?: "Stream Episode ${ep.episodeNumber}"

            if (ep.runtime != null && ep.runtime > 0) {
                runtime.visibility = View.VISIBLE
                runtime.text = "${ep.runtime}m"
            } else {
                runtime.visibility = View.GONE
            }

            Glide.with(itemView.context)
                .load(ep.stillUrl)
                .transition(DrawableTransitionOptions.withCrossFade(200))
                .centerCrop()
                .into(still)

            itemView.setOnClickListener { onEpisodeClick(ep) }
            itemView.setOnFocusChangeListener { v, hasFocus ->
                v.animate()
                    .scaleX(if (hasFocus) 1.06f else 1.0f)
                    .scaleY(if (hasFocus) 1.06f else 1.0f)
                    .translationZ(if (hasFocus) 10f else 0f)
                    .setDuration(130)
                    .start()
            }
        }
    }
}
