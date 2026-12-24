package com.example.buzzai

import android.animation.ValueAnimator
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.buzzai.databinding.ActivityMainBinding
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val studio by lazy { ViewModelProvider(this)[StudioViewModel::class.java] }

    private var selectedTab = R.id.navHome
    private var shownColors = PageColors.DEFAULT
    private var colorAnimation: ValueAnimator? = null
    private var pageHasNavigation = true
    private var isTyping = false

    private val tabs: Map<TextView, () -> Fragment> by lazy {
        mapOf(
            binding.navHome to { HomeFragment() },
            binding.navHistory to { HistoryFragment() },
            binding.navProfile to { ProfileFragment() }
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Zemin hep açık renk olduğu için sistem simgeleri hep koyu
        val bars = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.main) { view, insets ->
            val edges = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime()
            )
            view.setPadding(edges.left, edges.top, edges.right, edges.bottom)
            isTyping = insets.isVisible(WindowInsetsCompat.Type.ime())
            updateBars()
            insets
        }

        // Ekran dönünce seçili sekme unutulmasın
        selectedTab = savedInstanceState?.getInt(KEY_SELECTED_TAB) ?: selectedTab
        tabs.keys.forEach { tab -> tab.setOnClickListener { openTab(tab.id) } }
        binding.tvStudioStrip.setOnClickListener {
            supportFragmentManager.fragments.last { !it.isHidden }.openOnTop(StudioFragment())
        }
        markTab()
        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction().replace(R.id.fragment_container, HomeFragment()).commitNow()
            val brand = ViewModelProvider(this)[BrandViewModel::class.java]
            if (brand.shouldWelcome()) supportFragmentManager.fragments.last().openOnTop(BrandFragment.welcome())
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                // Üretim sonucu hangi sayfada olursa olsun haber verilsin
                launch { studio.messages.collect { Toast.makeText(this@MainActivity, it, Toast.LENGTH_LONG).show() } }
                launch { studio.state.collect { updateBars() } }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_SELECTED_TAB, selectedTab)
    }

    fun openTab(id: Int) {
        if (selectedTab == id && supportFragmentManager.backStackEntryCount == 0) return
        selectedTab = id
        markTab()
        // Üstte açılan sayfalar yeni sekmenin altında kalmasın
        supportFragmentManager.popBackStackImmediate(null, FragmentManager.POP_BACK_STACK_INCLUSIVE)
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, tabs.entries.first { it.key.id == id }.value())
            .commit()
    }

    private fun markTab() = tabs.keys.forEach { 
        it.isSelected = it.id == selectedTab
        it.alpha = if (it.isSelected) 1f else 0.75f
    }

    /** Görünen sayfa rengini ve menüsünü bildirir. */
    fun showPage(colors: PageColors, showsNavigation: Boolean, animate: Boolean) {
        pageHasNavigation = showsNavigation
        updateBars()

        colorAnimation?.cancel()
        val from = shownColors
        if (!animate || from == colors) return paint(colors)
        colorAnimation = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 250
            addUpdateListener { paint(from.blend(colors, it.animatedFraction)) }
            start()
        }
    }

    private fun paint(colors: PageColors) {
        shownColors = colors
        binding.main.setBackgroundColor(colors.background)
        colors.paint(binding.tvStudioStrip)
        colors.paint(binding.bottomNav)
    }

    private fun updateBars() {
        val hasBars = pageHasNavigation && !isTyping
        binding.bottomNav.isVisible = hasBars

        val state = studio.state.value
        val unfinished = state.isGenerating || (state.design != null && state.inputUri != null && state.resultUri == null)
        binding.tvStudioStrip.isVisible = hasBars && unfinished
        binding.tvStudioStrip.text = if (state.isGenerating) "${state.generatingTitle} hazırlanıyor" else "${state.title} yarım kaldı, devam et"
    }

    private companion object {
        const val KEY_SELECTED_TAB = "selected_tab"
    }
}
