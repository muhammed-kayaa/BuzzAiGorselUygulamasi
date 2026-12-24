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
import androidx.appcompat.app.AlertDialog
import androidx.core.app.NotificationManagerCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.buzzai.databinding.FragmentProfileBinding
import kotlinx.coroutines.launch

class ProfileFragment : Fragment() {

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
                    binding.tvCredits.text = "Kalan Günlük Kredi: " + (it?.let { c -> "${c.remaining}/${c.limit}" } ?: "—")
                }
            }
        }

        // İŞLETME BİLGİLERİM
        val brand = ViewModelProvider(requireActivity())[BrandViewModel::class.java]
        binding.cardIsletme.setOnClickListener { openOnTop(BrandFragment()) }
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                brand.brand.collect { binding.tvProfileName.text = it.name.ifBlank { "BuzzAI Kullanıcısı" } }
            }
        }

        // 1. KULLANICI AYARLARI (Göstermelik havalı menü açılır)
        binding.cardKullaniciAyarlari.setOnClickListener {
            val options = arrayOf("Profili Düzenle", "Şifre Değiştir", "Hesabı Sil")
            AlertDialog.Builder(requireContext())
                .setTitle("Kullanıcı Ayarları")
                .setItems(options) { _, which ->
                    Toast.makeText(requireContext(), "${options[which]} seçeneği yakında aktif olacak.", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("Kapat", null)
                .show()
        }

        // 2. BİLDİRİMLER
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

        // 3. DİL SEÇENEKLERİ
        binding.cardDil.setOnClickListener {
            Toast.makeText(requireContext(), "Dil seçenekleri çok yakında eklenecek!", Toast.LENGTH_SHORT).show()
        }

        // 4. INSTAGRAM HESABI (Doğrudan Stratejik Ajans sayfasına gider)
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

        // 5. PAYLAŞ
        binding.cardPaylas.setOnClickListener {
            val sendIntent = Intent().apply {
                action = Intent.ACTION_SEND
                putExtra(Intent.EXTRA_TEXT, "BuzzAI ile harika yapay zeka görselleri üretiyorum! Sen de hemen denemelisin.")
                type = "text/plain"
            }
            startActivity(Intent.createChooser(sendIntent, "BuzzAI'yi Paylaş"))
        }

        // 6. PUAN VER
        binding.cardPuanVer.setOnClickListener {
            val appPackageName = requireContext().packageName
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$appPackageName")))
            } catch (e: ActivityNotFoundException) {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$appPackageName")))
            }
        }

        // 7. BİZE ULAŞIN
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
        val msg = if (enabled) "Bildirimler Açıldı" else "Bildirimler Kapatıldı"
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