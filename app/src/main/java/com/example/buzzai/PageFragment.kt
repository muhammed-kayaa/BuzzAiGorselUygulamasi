package com.example.buzzai

import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Bütün sayfaların ortak davranışı: kendi rengi ve alt menünün görünüp görünmeyeceği. */
abstract class PageFragment : Fragment() {

    /** Alt menü yalnızca ana sayfalarda durur. */
    protected open val showsNavigation = false

    protected var colors = PageColors.DEFAULT
        private set

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        view.findViewById<View>(R.id.btnBack)?.setOnClickListener { requireActivity().onBackPressedDispatcher.onBackPressed() }
        colors.paint(view)
    }

    override fun onStart() {
        super.onStart()
        showPage(animate = true)
    }

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        showPage(animate = true)
    }

    protected fun setColors(new: PageColors, animate: Boolean = true) {
        colors = new
        view?.let { new.paint(it) }
        showPage(animate)
    }

    /** Sayfayı görselin baskın rengine boyar. */
    protected fun takeColorsFrom(image: Any) {
        viewLifecycleOwner.lifecycleScope.launch { colorsOf(image)?.let { setColors(it) } }
    }

    /** Görsel açılamazsa null. */
    protected suspend fun colorsOf(image: Any): PageColors? {
        val glide = Glide.with(requireContext().applicationContext)
        return withContext(Dispatchers.IO) {
            val load = glide.asBitmap().load(image).disallowHardwareConfig().centerCrop().submit(96, 120)
            try {
                PageColors.from(load.get())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            } finally {
                glide.clear(load)
            }
        }
    }

    private fun showPage(animate: Boolean) {
        if (!isHidden && view != null) (activity as? MainActivity)?.showPage(colors, showsNavigation, animate)
    }
}
