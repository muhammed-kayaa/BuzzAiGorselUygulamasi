package com.example.buzzai

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions
import com.example.buzzai.databinding.ItemPosterBinding

/** Vitrinde yana kaydırılan afişler. */
class PosterAdapter(private val onClick: (position: Int) -> Unit) : RecyclerView.Adapter<PosterAdapter.PosterViewHolder>() {

    var posters: List<Poster> = emptyList()
        private set

    fun submit(new: List<Poster>) {
        if (new == posters) return
        posters = new
        notifyDataSetChanged()
    }

    class PosterViewHolder(val binding: ItemPosterBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        PosterViewHolder(ItemPosterBinding.inflate(LayoutInflater.from(parent.context), parent, false)).also { holder ->
            holder.binding.cardPoster.setOnClickListener { onClick(holder.adapterPosition) }
        }

    override fun onBindViewHolder(holder: PosterViewHolder, position: Int) {
        val poster = posters[position]
        holder.binding.ivPoster.contentDescription = poster.title
        holder.binding.ivPoster.alpha = if (poster.available) 1f else 0.4f
        Glide.with(holder.binding.ivPoster).load(poster.image).centerCrop()
            .transition(DrawableTransitionOptions.withCrossFade()).into(holder.binding.ivPoster)
    }

    override fun getItemCount() = posters.size
}
