package com.example.buzzai

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.widget.PopupMenu
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.example.buzzai.databinding.FragmentHomeBinding
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Vitrin: afişler yana kaydırılır, sayfanın rengi ortadaki afişe göre değişir. */
class HomeFragment : PageFragment() {

    override val showsNavigation = true

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    private val studio by lazy { ViewModelProvider(requireActivity())[StudioViewModel::class.java] }
    private val brand by lazy { ViewModelProvider(requireActivity())[BrandViewModel::class.java] }

    private val adapter = PosterAdapter { position ->
        if (position == binding.pager.currentItem) tryPoster() else binding.pager.currentItem = position
    }
    private val posterColors = mutableMapOf<String, PageColors>()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setUpPager()
        binding.btnTry.setOnClickListener { tryPoster() }
        binding.btnRetry.setOnClickListener { studio.refreshDesigns() }
        binding.btnSector.setOnClickListener { chooseSector() }
        binding.tvBrand.setOnClickListener { (activity as MainActivity).openTab(R.id.navProfile) }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                studio.refreshDesigns()
                studio.refreshCredits()
                launch { studio.library.collectLatest { showPosters(); readColors(it.designs) } }
                launch {
                    brand.brand.collect {
                        binding.tvBrand.text = it.name.ifBlank { "BuzzAI" }
                        showPosters()
                    }
                }
                launch {
                    studio.credits.collect {
                        binding.tvCredits.isVisible = it != null
                        binding.tvCredits.text = "Bugün ${it?.remaining} hakkın var"
                    }
                }
            }
        }
    }

    private fun setUpPager() {
        binding.pager.adapter = adapter
        binding.pager.offscreenPageLimit = 1
        // Yandaki afişlerin kenarı görünsün
        (binding.pager.getChildAt(0) as RecyclerView).apply {
            val side = resources.getDimensionPixelSize(R.dimen.poster_side)
            setPadding(side, 0, side, 0)
            clipToPadding = false
        }
        binding.pager.setPageTransformer { page, offset ->
            page.rotation = offset.coerceIn(-1f, 1f) * 4
            (1 - 0.07f * abs(offset).coerceAtMost(1f)).let { page.scaleX = it; page.scaleY = it }
        }
        binding.pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageScrolled(position: Int, offset: Float, offsetPixels: Int) = showColors(position, offset)
            override fun onPageSelected(position: Int) {
                showPoster(position)
                // Kaydırmadan atlandıysa ara adımlar bildirilmez; açı ve renk burada tamamlanır
                binding.pager.post {
                    val pager = _binding?.pager ?: return@post
                    if (pager.scrollState != ViewPager2.SCROLL_STATE_IDLE) return@post
                    pager.requestTransform()
                    showColors(pager.currentItem, 0f)
                }
            }
        })
    }

    private fun showPosters() {
        val all = studio.library.value.designs
        val sectors = all.map { it.sector }.distinct()
        // Vitrin ilk açılışta işletmenin kendi sektörüyle başlar
        val sector = (studio.shownSector ?: brand.brand.value.sector).takeIf { it in sectors }
        val posters = all.filter { sector == null || it.sector == sector }

        showEmpty(all.isEmpty())
        binding.btnSector.text = sector ?: ALL_SECTORS
        binding.btnSector.isVisible = sectors.size > 1
        val position = posters.indexOfFirst { it.title == studio.shownPoster }.coerceAtLeast(0)
        adapter.submit(posters)
        if (binding.pager.currentItem != position) binding.pager.setCurrentItem(position, false)
        showPoster(position)
        showColors(position, 0f)
    }

    private fun showEmpty(isEmpty: Boolean) {
        val library = studio.library.value
        binding.pager.isVisible = !isEmpty
        binding.tvTitle.isVisible = !isEmpty
        binding.layoutBottom.isVisible = !isEmpty
        binding.layoutEmpty.isVisible = isEmpty
        binding.btnRetry.isVisible = library.failed
        binding.tvEmpty.text = when {
            library.isLoading -> "Tasarımlar yükleniyor"
            library.failed -> "Tasarımlar açılamadı. İnternet bağlantını kontrol et."
            else -> "İlk tasarımlar hazırlanıyor. Çok yakında burada."
        }
    }

    private fun showPoster(position: Int) {
        val poster = adapter.designs.getOrNull(position) ?: return
        studio.shownPoster = poster.title
        binding.tvTitle.text = poster.title
        binding.tvPosition.text = "${position + 1} / ${adapter.designs.size}"
        binding.tvPosition.contentDescription = "${adapter.designs.size} tasarımdan ${position + 1}."
        binding.btnTry.isEnabled = poster.available
        binding.btnTry.text = if (poster.available) "Ürünümle dene" else "Kontenjan doldu"
    }

    /** Parmakla kaydırırken renk iki afişin arasında akar. */
    private fun showColors(position: Int, offset: Float) {
        if (_binding == null) return
        val here = colorsAt(position) ?: return
        val next = colorsAt(position + 1) ?: here
        setColors(here.blend(next, offset), animate = false)
    }

    private fun colorsAt(position: Int) = adapter.designs.getOrNull(position)?.let { posterColors[it.imageUrl] }

    private suspend fun readColors(posters: List<Design>) {
        for (poster in posters) {
            if (poster.imageUrl in posterColors) continue
            posterColors[poster.imageUrl] = colorsOf(poster.imageUrl) ?: continue
            if (adapter.designs.getOrNull(binding.pager.currentItem) == poster) showColors(binding.pager.currentItem, 0f)
        }
    }

    private fun chooseSector() {
        val sectors = listOf(ALL_SECTORS) + studio.library.value.designs.map { it.sector }.distinct()
        PopupMenu(requireContext(), binding.btnSector).apply {
            sectors.forEach { menu.add(it) }
            setOnMenuItemClickListener {
                showSector(it.title.toString())
                true
            }
            show()
        }
    }

    fun showSector(sector: String) {
        studio.shownSector = sector
        studio.shownPoster = null
        showPosters()
    }

    private fun tryPoster() {
        val poster = adapter.designs.getOrNull(binding.pager.currentItem)?.takeIf { it.available } ?: return
        studio.select(poster)
        openOnTop(StudioFragment())
    }

    override fun onDestroyView() {
        super.onDestroyView()
        binding.pager.adapter = null
        _binding = null
    }

    private companion object {
        const val ALL_SECTORS = "Bütün sektörler"
    }
}
