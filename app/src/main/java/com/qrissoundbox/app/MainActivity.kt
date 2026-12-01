package com.qrissoundbox.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.setPadding
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import java.util.Locale

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var speechRate = 1.0f
    private lateinit var contentFrame: android.widget.FrameLayout
    private val prefs by lazy { getSharedPreferences("qris_soundbox_prefs", MODE_PRIVATE) }
    private val qrPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let {
            try { contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
            prefs.edit().putString("qris_image_uri", it.toString()).apply()
            showTab(R.id.nav_qris)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        contentFrame = findViewById(R.id.contentFrame)
        speechRate = prefs.getFloat("speech_rate", 1.0f)
        tts = TextToSpeech(this, this)
        findViewById<BottomNavigationView>(R.id.bottomNavigation).setOnItemSelectedListener { item ->
            showTab(item.itemId); true
        }
        showTab(R.id.nav_home)
    }

    override fun onResume() { super.onResume(); if (::contentFrame.isInitialized && findViewById<BottomNavigationView>(R.id.bottomNavigation).selectedItemId == R.id.nav_home) showTab(R.id.nav_home) }

    private fun showTab(id: Int) {
        contentFrame.removeAllViews()
        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20)); }
        when (id) {
            R.id.nav_home -> homePage(page)
            R.id.nav_qris -> qrisPage(page)
            R.id.nav_history -> historyPage(page)
            R.id.nav_sound -> soundPage(page)
            R.id.nav_settings -> settingsPage(page)
            else -> homePage(page)
        }
        contentFrame.addView(ScrollView(this).apply { isFillViewport = true; addView(page) })
    }

    private fun homePage(page: LinearLayout) {
        page.addView(label("Selamat datang 👋", 23, "#102B50", true))
        page.addView(label("Kelola QRIS dan pengalaman pembayaran tokomu.", 14, "#657991"))
        val hero = card()
        hero.setBackgroundColor(android.graphics.Color.parseColor("#102B50"))
        val inside = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20)) }
        inside.addView(label("STATUS SOUNDBOX", 12, "#BBD2EF", true))
        inside.addView(label("Siap menerima notifikasi", 19, "#FFFFFF", true))
        inside.addView(label("Izin notifikasi dan sumber merchant perlu dikonfigurasi.", 13, "#D8E6F7"))
        hero.addView(inside); page.addView(hero, marginTop(18))
        val access = card()
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18)) }
        box.addView(label("Koneksi notifikasi", 17, "#102B50", true))
        val granted = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")?.contains(packageName) == true
        box.addView(label(if (granted) "● Akses aktif" else "○ Akses belum diaktifkan", 14, if (granted) "#16866E" else "#C17B22"))
        box.addView(actionButton("Atur Notification Access") { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) })
        access.addView(box); page.addView(access, marginTop(14))
        page.addView(label("Akses cepat", 18, "#102B50", true), marginTop(20))
        page.addView(actionButton("Kelola gambar QRIS") { showTab(R.id.nav_qris) }, marginTop(8))
        page.addView(actionButton("Tes suara soundbox") { speakTest() }, marginTop(8))
        page.addView(label("Versi beta • Fitur pembacaan transaksi otomatis masih dalam tahap integrasi.", 12, "#8293A8"), marginTop(18))
    }

    private fun qrisPage(page: LinearLayout) {
        page.addView(label("QRIS Saya", 23, "#102B50", true))
        page.addView(label("Simpan gambar QRIS agar mudah ditampilkan saat pelanggan akan membayar.", 14, "#657991"))
        val c = card()
        val inner = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16)); gravity = Gravity.CENTER_HORIZONTAL }
        val image = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams( dp(240), dp(240) )
            scaleType = ImageView.ScaleType.FIT_CENTER
            val saved = prefs.getString("qris_image_uri", null)
            if (saved != null) try { setImageURI(Uri.parse(saved)) } catch (_: Exception) {}
            if (drawable == null) setImageResource(android.R.drawable.ic_menu_gallery)
            contentDescription = "Gambar QRIS merchant"
        }
        inner.addView(image)
        inner.addView(label(if (prefs.getString("qris_image_uri", null) == null) "Belum ada gambar QRIS" else "Gambar QRIS tersimpan", 14, "#657991"), marginTop(10))
        inner.addView(actionButton("Pilih gambar dari galeri") { qrPicker.launch(arrayOf("image/*")) }, marginTop(14))
        inner.addView(actionButton("Hapus gambar QRIS") { prefs.edit().remove("qris_image_uri").apply(); showTab(R.id.nav_qris) }, marginTop(8))
        c.addView(inner); page.addView(c, marginTop(18))
        page.addView(label("Catatan: gambar QRIS hanya ditampilkan. Aplikasi belum memvalidasi pembayaran atau menerbitkan QRIS dinamis.", 12, "#8293A8"), marginTop(14))
    }

    private fun historyPage(page: LinearLayout) {
        page.addView(label("Riwayat transaksi", 23, "#102B50", true))
        val c = card()
        val inner = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20)); gravity = Gravity.CENTER }
        inner.addView(label("Belum ada transaksi", 18, "#102B50", true))
        inner.addView(label("Riwayat akan tersedia setelah integrasi notifikasi pembayaran dan penyimpanan transaksi selesai.", 13, "#657991"))
        c.addView(inner); page.addView(c, marginTop(18))
    }

    private fun soundPage(page: LinearLayout) {
        page.addView(label("Pengaturan suara", 23, "#102B50", true))
        val c = card()
        val inner = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18)) }
        inner.addView(label("Kecepatan bicara", 16, "#102B50", true))
        val value = label(String.format(Locale.US, "%.1fx", speechRate), 14, "#1769D2", true)
        inner.addView(value)
        inner.addView(SeekBar(this).apply {
            max = 15; progress = ((speechRate - 0.5f) * 10).toInt().coerceIn(0, 15)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    speechRate = 0.5f + progress / 10f; value.text = String.format(Locale.US, "%.1fx", speechRate)
                    tts?.setSpeechRate(speechRate); prefs.edit().putFloat("speech_rate", speechRate).apply()
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        })
        inner.addView(actionButton("Tes suara") { speakTest() }, marginTop(12))
        c.addView(inner); page.addView(c, marginTop(18))
        page.addView(label("Pilihan suara mengikuti mesin Text-to-Speech dan bahasa yang tersedia di perangkat Android.", 12, "#8293A8"), marginTop(14))
    }

    private fun settingsPage(page: LinearLayout) {
        page.addView(label("Pengaturan", 23, "#102B50", true))
        val c = card()
        val inner = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18)) }
        inner.addView(label("Izin akses notifikasi", 17, "#102B50", true))
        inner.addView(label("Berikan izin kepada QRIS Soundbox. Aplikasi merchant tidak perlu diberi izin ini.", 13, "#657991"))
        inner.addView(actionButton("Buka pengaturan Notification Access") { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }, marginTop(12))
        c.addView(inner); page.addView(c, marginTop(18))
        page.addView(label("Whitelist merchant tetap harus diisi dengan package ID aplikasi sumber yang benar. Jangan mengandalkan notifikasi transaksi sebelum pengujian berhasil.", 12, "#8293A8"), marginTop(14))
    }

    private fun card() = MaterialCardView(this).apply {
        radius = dp(18).toFloat(); cardElevation = dp(2).toFloat()
        setCardBackgroundColor(android.graphics.Color.WHITE)
        strokeWidth = dp(1); strokeColor = android.graphics.Color.parseColor("#E4ECF5")
    }
    private fun label(text: String, size: Int, color: String, bold: Boolean = false) = TextView(this).apply {
        this.text = text; textSize = size.toFloat(); setTextColor(android.graphics.Color.parseColor(color))
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
    }
    private fun actionButton(text: String, click: () -> Unit) = MaterialButton(this).apply {
        this.text = text; isAllCaps = false; cornerRadius = dp(12); setOnClickListener { click() }
    }
    private fun marginTop(value: Int) = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(value) }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    private fun speakTest() {
        if (ttsReady) { tts?.setSpeechRate(speechRate); tts?.speak("Tes suara QRIS Soundbox. Pembayaran diterima sebesar dua puluh lima ribu rupiah. Terima kasih.", TextToSpeech.QUEUE_FLUSH, null, "soundbox-test") }
    }
    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val result = tts?.setLanguage(Locale("id", "ID"))
            ttsReady = result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED
            tts?.setSpeechRate(speechRate)
        }
    }
    override fun onDestroy() { tts?.stop(); tts?.shutdown(); super.onDestroy() }
}