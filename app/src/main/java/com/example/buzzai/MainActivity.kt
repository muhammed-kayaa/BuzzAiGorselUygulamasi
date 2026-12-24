package com.example.buzzai

import android.graphics.Color
import android.graphics.PorterDuff
import android.os.Bundle
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.core.view.isVisible
import android.view.ViewGroup
import android.view.View
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private var selectedNavItemId: Int = R.id.custom_nav_home

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)

            // Yazarken alt menü yer kaplamasın
            val typing = insets.isVisible(WindowInsetsCompat.Type.ime())
            findViewById<View>(R.id.bottomNav).isVisible = !typing
            findViewById<View>(R.id.fragment_container).updateLayoutParams<ViewGroup.MarginLayoutParams> {
                bottomMargin = if (typing) 0 else resources.getDimensionPixelSize(R.dimen.bottom_nav_space)
            }
            insets
        }

        setupCustomNavigation()

        // Ekran dönünce seçili sekme unutulmasın
        selectedNavItemId = savedInstanceState?.getInt(KEY_SELECTED_NAV, selectedNavItemId) ?: selectedNavItemId
        updateNavigationUI(selectedNavItemId)
        if (savedInstanceState == null) {
            loadFragment(HomeFragment())
        }

        // Üretim sonucu hangi sekmede olursa olsun gösterilsin
        val studio = ViewModelProvider(this)[StudioViewModel::class.java]
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                studio.messages.collect { Toast.makeText(this@MainActivity, it, Toast.LENGTH_LONG).show() }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_SELECTED_NAV, selectedNavItemId)
    }

    private fun setupCustomNavigation() {
        findViewById<LinearLayout>(R.id.custom_nav_home).setOnClickListener { onNavItemClicked(it.id, HomeFragment()) }
        findViewById<LinearLayout>(R.id.custom_nav_store).setOnClickListener { onNavItemClicked(it.id, StoreFragment()) }
        findViewById<LinearLayout>(R.id.custom_nav_create).setOnClickListener { onNavItemClicked(it.id, StudioFragment()) }
        // BURASI DEĞİŞTİ: Artık HistoryFragment'ı açıyor
        findViewById<LinearLayout>(R.id.custom_nav_history).setOnClickListener { onNavItemClicked(it.id, HistoryFragment()) }
        findViewById<LinearLayout>(R.id.custom_nav_profile).setOnClickListener { onNavItemClicked(it.id, ProfileFragment()) }
    }

    private fun onNavItemClicked(clickedViewId: Int, fragment: Fragment) {
        if (selectedNavItemId == clickedViewId) return

        selectedNavItemId = clickedViewId
        updateNavigationUI(selectedNavItemId)
        loadFragment(fragment)
    }

    private fun updateNavigationUI(selectedId: Int) {
        val activeColor = Color.parseColor("#FFFFFF")
        val inactiveColor = Color.parseColor("#7A7A8C")
        val createIconColor = Color.parseColor("#FFFFFF")

        resetAllNavItems(inactiveColor, createIconColor)

        when (selectedId) {
            R.id.custom_nav_home -> highlightItem(R.id.custom_nav_home, R.id.iv_nav_home, R.id.tv_nav_home, activeColor)
            R.id.custom_nav_store -> highlightItem(R.id.custom_nav_store, R.id.iv_nav_store, R.id.tv_nav_store, activeColor)
            R.id.custom_nav_create -> {
                findViewById<ImageView>(R.id.iv_nav_create).setColorFilter(activeColor, PorterDuff.Mode.SRC_IN)
            }
            R.id.custom_nav_history -> highlightItem(R.id.custom_nav_history, R.id.iv_nav_history, R.id.tv_nav_history, activeColor)
            R.id.custom_nav_profile -> highlightItem(R.id.custom_nav_profile, R.id.iv_nav_profile, R.id.tv_nav_profile, activeColor)
        }
    }

    private fun resetAllNavItems(inactiveColor: Int, createIconColor: Int) {
        val layouts = listOf(R.id.custom_nav_home, R.id.custom_nav_store, R.id.custom_nav_history, R.id.custom_nav_profile)
        val icons = listOf(R.id.iv_nav_home, R.id.iv_nav_store, R.id.iv_nav_history, R.id.iv_nav_profile)
        val texts = listOf(R.id.tv_nav_home, R.id.tv_nav_store, R.id.tv_nav_history, R.id.tv_nav_profile)

        for (i in icons.indices) {
            findViewById<LinearLayout>(layouts[i]).background = null
            findViewById<ImageView>(icons[i]).setColorFilter(inactiveColor, PorterDuff.Mode.SRC_IN)
            findViewById<TextView>(texts[i]).setTextColor(inactiveColor)
        }

        findViewById<LinearLayout>(R.id.custom_nav_create).background = null
        findViewById<ImageView>(R.id.iv_nav_create).setColorFilter(createIconColor, PorterDuff.Mode.SRC_IN)
    }

    private fun highlightItem(layoutId: Int, ivId: Int, tvId: Int, color: Int) {
        findViewById<LinearLayout>(layoutId).background = ContextCompat.getDrawable(this, R.drawable.nav_item_selected_bg)
        findViewById<ImageView>(ivId).setColorFilter(color, PorterDuff.Mode.SRC_IN)
        findViewById<TextView>(tvId).setTextColor(color)
    }

    private fun loadFragment(fragment: Fragment) {
        // Açık kalan tam boy görsel sayfası yeni sekmenin altında kalmasın
        supportFragmentManager.popBackStackImmediate(null, FragmentManager.POP_BACK_STACK_INCLUSIVE)
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, fragment)
            .commit()
    }

    fun simulateNavigationClick(customNavViewId: Int) {
        findViewById<LinearLayout>(customNavViewId)?.performClick()
    }

    private companion object {
        const val KEY_SELECTED_NAV = "selected_nav"
    }
}