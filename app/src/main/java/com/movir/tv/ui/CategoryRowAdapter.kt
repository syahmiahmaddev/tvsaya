package com.movir.tv.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.movir.tv.R
import com.movir.tv.data.CategoryRow
import com.movir.tv.data.MediaItem

class CategoryRowAdapter(
    private var rows: List<CategoryRow> = emptyList(),
    private val onItemClick: (MediaItem) -> Unit,
    private val onItemFocused: (MediaItem) -> Unit
) : RecyclerView.Adapter<CategoryRowAdapter.RowVH>() {

    private val sharedPool = RecyclerView.RecycledViewPool()

    fun submitRows(newRows: List<CategoryRow>) {
        rows = newRows
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RowVH {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_category_row, parent, false)
        return RowVH(view)
    }

    override fun onBindViewHolder(holder: RowVH, position: Int) {
        holder.bind(rows[position])
    }

    override fun getItemCount(): Int = rows.size

    inner class RowVH(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val titleText: TextView = itemView.findViewById(R.id.categoryTitle)
        private val cardsRecycler: RecyclerView = itemView.findViewById(R.id.cardsRecyclerView)
        private val posterAdapter = PosterAdapter(
            onItemClick = onItemClick,
            onItemFocused = onItemFocused
        )

        init {
            cardsRecycler.layoutManager =
                LinearLayoutManager(itemView.context, LinearLayoutManager.HORIZONTAL, false)
            cardsRecycler.setRecycledViewPool(sharedPool)
            cardsRecycler.adapter = posterAdapter
        }

        fun bind(row: CategoryRow) {
            titleText.text = row.title
            posterAdapter.submitList(row.items)
        }
    }
}
