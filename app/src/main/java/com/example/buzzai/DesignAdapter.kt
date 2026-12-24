package com.example.buzzai

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.example.buzzai.databinding.ItemDesignBinding

/** Vitrindeki referans tasarımlar. */
class DesignAdapter(private val onClick: (Design) -> Unit) :
    ListAdapter<Design, DesignAdapter.DesignViewHolder>(DesignDiff) {

    inner class DesignViewHolder(private val binding: ItemDesignBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(design: Design) {
            Glide.with(binding.ivDesign).load(design.imageUrl).centerCrop().into(binding.ivDesign)
            binding.tvDesignTitle.text = design.title
            binding.tvDesignFull.isVisible = !design.available
            binding.ivDesign.alpha = if (design.available) 1f else 0.4f
            binding.root.setOnClickListener { onClick(design) }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        DesignViewHolder(ItemDesignBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: DesignViewHolder, position: Int) = holder.bind(getItem(position))

    private object DesignDiff : DiffUtil.ItemCallback<Design>() {
        override fun areItemsTheSame(a: Design, b: Design) = a.id == b.id
        override fun areContentsTheSame(a: Design, b: Design) = a == b
    }
}
