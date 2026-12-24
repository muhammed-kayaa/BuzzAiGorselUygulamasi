package com.example.buzzai

import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import android.widget.VideoView
import androidx.cardview.widget.CardView
import androidx.core.view.isVisible
import androidx.core.widget.NestedScrollView
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import kotlinx.coroutines.launch

class HomeFragment : Fragment() {

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val view = inflater.inflate(R.layout.fragment_home, container, false)

        val mainScrollView = view.findViewById<NestedScrollView>(R.id.mainScrollView)

        view.findViewById<MaterialButton>(R.id.btnUltraPlan)?.setOnClickListener {
            if (activity is MainActivity) {
                (requireActivity() as MainActivity).simulateNavigationClick(R.id.custom_nav_store)
            }
        }

        val videoPlayer = view.findViewById<VideoView>(R.id.videoPlayer)
        try {
            val videoPath = "android.resource://" + requireActivity().packageName + "/" + R.raw.tanitim_video
            videoPlayer.setVideoURI(Uri.parse(videoPath))
            videoPlayer.setOnPreparedListener { mp ->
                mp.isLooping = true
                mp.setVolume(0f, 0f)
                videoPlayer.start()
            }
        } catch (e: Exception) { e.printStackTrace() }

        // ====================================================================
        // --- YENİ: YUMUŞAK KAYDIRMA (SCROLL) İŞLEMLERİ ---
        // ====================================================================

        // 2.0 Strategy Butonu -> Trendler başlığına kaydırır
        view.findViewById<CardView>(R.id.cardStrategy)?.setOnClickListener {
            val targetView = view.findViewById<TextView>(R.id.titleTrendler)
            mainScrollView.smoothScrollTo(0, targetView.top - 50)
        }

        // AI İşletme Butonu -> İşletme başlığına kaydırır
        view.findViewById<CardView>(R.id.cardBusiness)?.setOnClickListener {
            val targetView = view.findViewById<TextView>(R.id.titleIsletme)
            mainScrollView.smoothScrollTo(0, targetView.top - 50)
        }

        // AI Kişisel Butonu -> Kişisel başlığına kaydırır
        view.findViewById<CardView>(R.id.cardPersonal)?.setOnClickListener {
            val targetView = view.findViewById<TextView>(R.id.titleKisisel)
            mainScrollView.smoothScrollTo(0, targetView.top - 50)
        }

        // ====================================================================
        // --- DİNAMİK YAPAY ZEKA (PROMPT) YÖNLENDİRMELERİ ---
        // ====================================================================

        // Kategori 1: Trendler
        view.findViewById<CardView>(R.id.cardMotionControl)?.setOnClickListener {
            goToStudio(Concept.MOTION)
        }
        view.findViewById<CardView>(R.id.cardCinematic)?.setOnClickListener {
            goToStudio(Concept.CINEMATIC)
        }

        // Kategori 2: İlham Verenler
        view.findViewById<CardView>(R.id.cardNeon)?.setOnClickListener {
            goToStudio(Concept.NEON)
        }
        view.findViewById<CardView>(R.id.cardMarble)?.setOnClickListener {
            goToStudio(Concept.MARBLE)
        }
        view.findViewById<CardView>(R.id.cardWood)?.setOnClickListener {
            goToStudio(Concept.WOOD)
        }

        // Kategori 3: AI İşletme
        view.findViewById<CardView>(R.id.cardCosmetic)?.setOnClickListener {
            goToStudio(Concept.SPLASH)
        }
        view.findViewById<CardView>(R.id.cardPodium)?.setOnClickListener {
            goToStudio(Concept.PODIUM)
        }
        view.findViewById<CardView>(R.id.cardCoffee)?.setOnClickListener {
            goToStudio(Concept.MAGIC)
        }

        // Kategori 4: AI Kişisel
        view.findViewById<CardView>(R.id.cardCyberpunk)?.setOnClickListener {
            goToStudio(Concept.CYBERPUNK)
        }
        view.findViewById<CardView>(R.id.cardAnime)?.setOnClickListener {
            goToStudio(Concept.ANIME)
        }
        view.findViewById<CardView>(R.id.cardLinkedin)?.setOnClickListener {
            goToStudio(Concept.LINKEDIN)
        }

        return view
    }

    private val studio by lazy { ViewModelProvider(requireActivity())[StudioViewModel::class.java] }
    private var selectedSector: String? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        selectedSector = savedInstanceState?.getString(KEY_SECTOR) ?: selectedSector

        val adapter = DesignAdapter { design ->
            if (design.available) {
                studio.selectDesign(design)
                openStudio("${design.title} seçildi!")
            } else {
                Toast.makeText(requireContext(), "Bu tasarımın kontenjanı doldu.", Toast.LENGTH_SHORT).show()
            }
        }
        view.findViewById<RecyclerView>(R.id.rvDesigns).apply {
            layoutManager = GridLayoutManager(requireContext(), 2)
            this.adapter = adapter
        }
        view.findViewById<View>(R.id.tvDesignsInfo).setOnClickListener {
            if (studio.library.value.failed) studio.refreshDesigns()
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                studio.refreshDesigns()
                studio.library.collect { showLibrary(view, adapter, it) }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_SECTOR, selectedSector)
    }

    private fun showLibrary(view: View, adapter: DesignAdapter, library: LibraryState) {
        // Henüz tasarım yayınlanmadıysa bölüm hiç görünmez
        view.findViewById<View>(R.id.sectionDesigns).isVisible = library.designs.isNotEmpty() || library.failed
        view.findViewById<TextView>(R.id.tvDesignsInfo).text =
            if (library.failed) "Tasarımlar yenilenemedi. Tekrar denemek için dokun."
            else "Beğendiğini seç, kendi ürününle uyarla"

        val sectors = library.designs.map { it.sector }.distinct()
        if (selectedSector !in sectors) selectedSector = null
        val shown = { adapter.submitList(library.designs.filter { selectedSector == null || it.sector == selectedSector }) }

        val chips = view.findViewById<ChipGroup>(R.id.chipGroupSectors)
        chips.isVisible = sectors.size > 1
        chips.removeAllViews()
        for (sector in listOf<String?>(null) + sectors) {
            val chip = layoutInflater.inflate(R.layout.item_sector_chip, chips, false) as Chip
            chip.id = View.generateViewId()
            chip.text = sector ?: "Tümü"
            chips.addView(chip)
            if (sector == selectedSector) chips.check(chip.id)
            chip.setOnClickListener {
                selectedSector = sector
                shown()
            }
        }
        shown()
    }

    private fun goToStudio(concept: Concept) {
        // Yeni konsepte geçince eski fotoğraf, ayarlar ve sonuç da temizlenir
        studio.selectConcept(concept)
        openStudio("${concept.title} konsepti seçildi!")
    }

    private fun openStudio(message: String) {
        Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()

        if (activity is MainActivity) {
            (requireActivity() as MainActivity).simulateNavigationClick(R.id.custom_nav_create)
        }
    }

    private companion object {
        const val KEY_SECTOR = "selected_sector"
    }
}
