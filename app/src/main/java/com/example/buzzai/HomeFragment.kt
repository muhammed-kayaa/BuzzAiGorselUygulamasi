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
import androidx.core.widget.NestedScrollView
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import com.google.android.material.button.MaterialButton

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

    private fun goToStudio(concept: Concept) {
        // Yeni konsepte geçince eski fotoğraf, ayarlar ve sonuç da temizlenir
        ViewModelProvider(requireActivity())[StudioViewModel::class.java].selectConcept(concept)

        Toast.makeText(requireContext(), "${concept.title} konsepti seçildi!", Toast.LENGTH_SHORT).show()

        if (activity is MainActivity) {
            (requireActivity() as MainActivity).simulateNavigationClick(R.id.custom_nav_create)
        }
    }
}