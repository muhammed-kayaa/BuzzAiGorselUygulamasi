package com.example.buzzai

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.NotificationManagerCompat
import androidx.core.view.isVisible
import com.bumptech.glide.Glide
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.buzzai.databinding.FragmentProfileBinding
import kotlinx.coroutines.launch

/** İşletmem: işletmenin kartı, kalan hak ve ayarlar. */
class ProfileFragment : PageFragment() {

    override val showsNavigation = true

    private var _binding: FragmentProfileBinding? = null
    private val binding get() = _binding!!

    private val sharedPref: SharedPreferences
        get() = requireActivity().getSharedPreferences(ImageStore.PREFS_NAME, Context.MODE_PRIVATE)

    private val askNotificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) setNotifications(true) else notificationsBlocked()
        }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentProfileBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // KREDİ GÖSTERİMİ
        val studio = ViewModelProvider(requireActivity())[StudioViewModel::class.java]
        studio.refreshCredits()
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                studio.credits.collect {
                    binding.tvCredits.isVisible = it != null
                    binding.tvCredits.text = "Bugün ${it?.remaining} yapay zeka hakkın var. Hakların her gece yenilenir."
                }
            }
        }

        // İŞLETME KARTI
        val brand = ViewModelProvider(requireActivity())[BrandViewModel::class.java]
        binding.cardIsletme.setOnClickListener { openOnTop(BrandFragment()) }
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                brand.brand.collect { showBrand(it) }
            }
        }

        binding.rowMembership.setOnClickListener { openOnTop(StoreFragment()) }

        // BİLDİRİMLER
        // (tıklama dinlenir; böylece ekran dönünce geri yüklenen değer ayarı değiştirmez)
        binding.swNotifications.setOnClickListener {
            when {
                !binding.swNotifications.isChecked -> setNotifications(false)
                systemAllowsNotifications() -> setNotifications(true)
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
                    askNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                else -> notificationsBlocked()
            }
        }

        // INSTAGRAM HESABI (Doğrudan Stratejik Ajans sayfasına gider)
        binding.cardInstagram.setOnClickListener {
            val uri = Uri.parse("https://www.instagram.com/stratejikajans/")
            val intent = Intent(Intent.ACTION_VIEW, uri)
            intent.setPackage("com.instagram.android") // Önce uygulamayı açmayı dener
            try {
                startActivity(intent)
            } catch (e: ActivityNotFoundException) {
                // Uygulama yoksa tarayıcıda açar
                startActivity(Intent(Intent.ACTION_VIEW, uri))
            }
        }

        // PAYLAŞ
        binding.cardPaylas.setOnClickListener {
            val sendIntent = Intent().apply {
                action = Intent.ACTION_SEND
                putExtra(Intent.EXTRA_TEXT, "İşletmemin tasarımlarını BuzzAI ile hazırlıyorum, sen de dene.")
                type = "text/plain"
            }
            startActivity(Intent.createChooser(sendIntent, "BuzzAI'yi Paylaş"))
        }

        // PUAN VER
        binding.cardPuanVer.setOnClickListener {
            val appPackageName = requireContext().packageName
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$appPackageName")))
            } catch (e: ActivityNotFoundException) {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$appPackageName")))
            }
        }

        // BİZE ULAŞIN
        binding.cardBizeUlasin.setOnClickListener {
            val emailIntent = Intent(Intent.ACTION_SENDTO).apply {
                data = Uri.parse("mailto:")
                putExtra(Intent.EXTRA_EMAIL, arrayOf("iletisim@buzzai.com"))
                putExtra(Intent.EXTRA_SUBJECT, "BuzzAI Uygulaması Hakkında")
            }
            try {
                startActivity(emailIntent)
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(requireContext(), "Cihazda kurulu bir e-posta uygulaması bulunamadı.", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun showBrand(brand: BrandKit) {
        setColors(PageColors.from(brand.color))
        val onCard = DesignRenderer.textColorOn(brand.color)
        binding.cardIsletme.setCardBackgroundColor(brand.color)
        binding.tvProfileName.text = brand.name.ifBlank { "İşletmeni tanıt" }
        binding.tvContact.text = brand.contactLine.ifBlank { "Logon ve iletişim bilgilerin tasarımlarına eklensin" }
        listOf(binding.tvProfileName, binding.tvContact, binding.tvEdit).forEach { it.setTextColor(onCard) }
        binding.cardLogo.isVisible = brand.logo != null
        if (brand.logo != null) Glide.with(this).load(brand.logo).into(binding.ivLogo)
    }

    override fun onResume() {
        super.onResume()
        // Kullanıcı izni telefon ayarlarından değiştirip dönmüş olabilir
        binding.swNotifications.isChecked =
            sharedPref.getBoolean(GenerationNotifier.KEY_ENABLED, true) && systemAllowsNotifications()
    }

    private fun systemAllowsNotifications() =
        NotificationManagerCompat.from(requireContext()).areNotificationsEnabled()

    private fun setNotifications(enabled: Boolean) {
        sharedPref.edit().putBoolean(GenerationNotifier.KEY_ENABLED, enabled).apply()
        _binding?.swNotifications?.isChecked = enabled
        val msg = if (enabled) "Bildirimler açıldı" else "Bildirimler kapatıldı"
        Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show()
    }

    private fun notificationsBlocked() {
        _binding?.swNotifications?.isChecked = false
        Toast.makeText(requireContext(), "Bildirim izni kapalı. Telefon ayarlarından açabilirsin.", Toast.LENGTH_LONG).show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}