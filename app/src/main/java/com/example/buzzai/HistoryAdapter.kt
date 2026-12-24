package com.example.buzzai

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.example.buzzai.databinding.ItemHistoryBinding

class HistoryAdapter(private val onItemClick: (String) -> Unit) : RecyclerView.Adapter<HistoryAdapter.HistoryViewHolder>() {

    private var items: List<String> = emptyList()

    fun submit(newItems: List<String>) {
        if (newItems == items) return
        items = newItems
        notifyDataSetChanged()
    }

    class HistoryViewHolder(val binding: ItemHistoryBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        HistoryViewHolder(ItemHistoryBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: HistoryViewHolder, position: Int) {
        val uri = items[position]
        val isVideo = ImageStore.isVideo(uri)
        Glide.with(holder.binding.ivHistoryItem).load(uri).centerCrop().into(holder.binding.ivHistoryItem)
        holder.binding.ivVideoBadge.isVisible = isVideo
        holder.binding.root.contentDescription = if (isVideo) "Video ${position + 1}" else "Tasarım ${position + 1}"
        holder.binding.root.setOnClickListener { onItemClick(uri) }
    }

    override fun getItemCount() = items.size
}
