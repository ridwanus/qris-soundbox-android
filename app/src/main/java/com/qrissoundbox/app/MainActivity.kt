package com.qrissoundbox.app

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.setPadding
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.switchmaterial.SwitchMaterial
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
            showTab(R.id.nav_home)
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

    override fun onResume() {
        super.onResume()
        if (::contentFrame.isInitialized &&
            findViewById<BottomNavigationView>(R.id.bottomNavigation).selectedItemId == R.id.nav_settings) {
            showTab(R.id.nav_settings)
        }
    }

    private fun showTab(id: Int) {
        contentFrame.removeAllViews()
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18))
        }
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
        page.addView(label("Tunjukkan QRIS-mu, terima pembayaran dengan mudah.", 14, "#657991"))
        val status = card()
        val statusBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16)) }
        statusBox.addView(label("SOUNDBOX", 11, "#B6D0EF", true))
        val granted = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
            ?.contains(packageName) == true
        statusBox.addView(label(if (granted) "● Pemantauan notifikasi aktif" else "○ Atur izin di Pengaturan", 16, "#FFFFFF", true))
        statusBox.addView(label("Sumber merchant terpilih: ${MerchantConfig.allowedPackages(this).size}", 12, "#D8E6F7"))
        status.addView(statusBox)
        status.setCardBackgroundColor(android.graphics.Color.parseColor("#102B50"))
        page.addView(status, marginTop(16))

        page.addView(label("QRIS pembayaran", 18, "#102B50", true), marginTop(20))
        val qrCard = card()
        val qrContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(16))
        }
        val image = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(260), dp(260))
            scaleType = ImageView.ScaleType.FIT_CENTER
            val saved = prefs.getString("qris_image_uri", null)
            if (saved != null) try { setImageURI(Uri.parse(saved)) } catch (_: Exception) {}
            if (drawable == null) setImageResource(android.R.drawable.ic_menu_gallery)
            contentDescription = "QRIS pembayaran"
            setOnClickListener { showLargeQr() }
        }
        qrContent.addView(image)
        val hasQr = prefs.getString("qris_image_uri", null) != null
        qrContent.addView(label(if (hasQr) "Ketuk QRIS untuk memperbesar" else "Belum ada QRIS. Tambahkan gambar terlebih dahulu.", 13, "#657991"))
        qrContent.addView(actionButton(if (hasQr) "Ganti gambar QRIS" else "Tambah gambar QRIS") {
            qrPicker.launch(arrayOf("image/*"))
        }, marginTop(12))
        qrCard.addView(qrContent)
        page.addView(qrCard, marginTop(10))
        page.addView(label("Pastikan pembayaran sudah terkonfirmasi pada aplikasi merchant. Gambar QRIS saja bukan bukti pembayaran.", 12, "#8293A8"), marginTop(12))
    }

    private fun showLargeQr() {
        val uri = prefs.getString("qris_image_uri", null)?.let(Uri::parse) ?: return
        val image = ImageView(this).apply {
            setImageURI(uri)
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(12))
        }
        AlertDialog.Builder(this).setTitle("QRIS Pembayaran").setView(image)
            .setPositiveButton("Tutup", null).show()
    }

    private fun qrisPage(page: LinearLayout) {
        page.addView(label("Kelola QRIS", 23, "#102B50", true))
        page.addView(label("Pilih gambar QRIS dari galeri. Gambar akan ditampilkan di halaman Home.", 14, "#657991"))
        page.addView(actionButton("Pilih gambar dari galeri") { qrPicker.launch(arrayOf("image/*")) }, marginTop(16))
        page.addView(actionButton("Hapus gambar QRIS") {
            prefs.edit().remove("qris_image_uri").apply()
            showTab(R.id.nav_qris)
        }, marginTop(8))
    }

    private data class SourceApp(val packageName: String, val label: String)

    @Suppress("DEPRECATION")
    private fun installedApps(): List<SourceApp> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return packageManager.queryIntentActivities(intent, PackageManager.MATCH_ALL)
            .mapNotNull { info ->
                val activity = info.activityInfo ?: return@mapNotNull null
                val pkg = activity.packageName
                if (pkg == packageName) null
                else SourceApp(pkg, activity.loadLabel(packageManager).toString())
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase(Locale.ROOT) }
    }

    private fun appLabel(pkg: String): String = try {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    } catch (_: Exception) { pkg }

    private fun settingsPage(page: LinearLayout) {
        page.addView(label("Pengaturan", 23, "#102B50", true))
        page.addView(label("Atur izin dan pilih aplikasi yang boleh dipantau sebagai sumber pembayaran.", 14, "#657991"))

        val permissionCard = card()
        val permissionBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16)) }
        permissionBox.addView(label("Akses notifikasi", 17, "#102B50", true))
        val granted = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
            ?.contains(packageName) == true
        permissionBox.addView(label(if (granted) "Aktif" else "Belum diaktifkan", 14, if (granted) "#16866E" else "#C17B22"))
        permissionBox.addView(actionButton("Buka pengaturan Notification Access") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }, marginTop(10))
        permissionCard.addView(permissionBox)
        page.addView(permissionCard, marginTop(16))

        page.addView(label("Aplikasi sumber pembayaran", 18, "#102B50", true), marginTop(22))
        page.addView(label("Pilih hanya aplikasi merchant. Notifikasi dari aplikasi yang tidak dipilih akan diabaikan.", 13, "#657991"))

        val detected = MerchantConfig.detectedPackages(this)
        val installed = installedApps()
        val all = (installed + detected.map { SourceApp(it, appLabel(it)) })
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase(Locale.ROOT) }

        page.addView(label("Terdeteksi dari notifikasi (${detected.size})", 14, "#1769D2", true), marginTop(14))
        if (detected.isEmpty()) {
            page.addView(label("Belum ada aplikasi yang mengirim notifikasi sejak izin diberikan. Aplikasi akan muncul di sini setelah ada notifikasi masuk.", 12, "#8293A8"), marginTop(6))
        } else {
            detected.sortedBy { appLabel(it).lowercase(Locale.ROOT) }.forEach { pkg ->
                addAppToggle(page, SourceApp(pkg, appLabel(pkg)), "Terdeteksi")
            }
        }

        page.addView(label("Semua aplikasi terpasang (${installed.size})", 14, "#1769D2", true), marginTop(18))
        installed.forEach { app -> addAppToggle(page, app, null) }

        page.addView(label("Penting: pilih aplikasi merchant yang benar-benar mengirim notifikasi pembayaran. Aplikasi chat, email, dan notifikasi umum sebaiknya tetap nonaktif.", 12, "#8293A8"), marginTop(18))
    }

    private fun addAppToggle(parent: LinearLayout, app: SourceApp, tag: String?) {
        val row = card()
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12))
        }
        val textColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        textColumn.addView(label(app.label, 14, "#102B50", true))
        textColumn.addView(label(app.packageName, 10, "#8293A8"))
        if (tag != null) textColumn.addView(label(tag, 10, "#1769D2"))
        content.addView(textColumn, LinearLayout.LayoutParams(0, -2, 1f))
        val toggle = SwitchMaterial(this).apply {
            isChecked = MerchantConfig.allowedPackages(this@MainActivity).contains(app.packageName)
            setOnCheckedChangeListener { _, checked ->
                MerchantConfig.setAllowed(this@MainActivity, app.packageName, checked)
            }
            contentDescription = "Izinkan notifikasi dari ${app.label}"
        }
        content.addView(toggle)
        row.addView(content)
        parent.addView(row, marginTop(7))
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
            max = 15
            progress = ((speechRate - 0.5f) * 10).toInt().coerceIn(0, 15)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    speechRate = 0.5f + progress / 10f
                    value.text = String.format(Locale.US, "%.1fx", speechRate)
                    tts?.setSpeechRate(speechRate)
                    prefs.edit().putFloat("speech_rate", speechRate).apply()
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        })
        inner.addView(actionButton("Tes suara") { speakTest() }, marginTop(12))
        c.addView(inner); page.addView(c, marginTop(18))
        page.addView(label("Pilihan suara mengikuti mesin Text-to-Speech dan bahasa yang tersedia di perangkat Android.", 12, "#8293A8"), marginTop(14))
    }

    private fun card() = MaterialCardView(this).apply {
        radius = dp(18).toFloat()
        cardElevation = dp(2).toFloat()
        setCardBackgroundColor(android.graphics.Color.WHITE)
        strokeWidth = dp(1)
        strokeColor = android.graphics.Color.parseColor("#E4ECF5")
    }

    private fun label(text: String, size: Int, color: String, bold: Boolean = false) = TextView(this).apply {
        this.text = text
        textSize = size.toFloat()
        setTextColor(android.graphics.Color.parseColor(color))
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
    }

    private fun actionButton(text: String, click: () -> Unit) = MaterialButton(this).apply {
        this.text = text
        isAllCaps = false
        cornerRadius = dp(12)
        setOnClickListener { click() }
    }

    private fun marginTop(value: Int) = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(value) }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun speakTest() {
        if (ttsReady) {
            tts?.setSpeechRate(speechRate)
            tts?.speak("Tes suara QRIS Soundbox. Pembayaran diterima sebesar dua puluh lima ribu rupiah. Terima kasih.", TextToSpeech.QUEUE_FLUSH, null, "soundbox-test")
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val result = tts?.setLanguage(Locale("id", "ID"))
            ttsReady = result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED
            tts?.setSpeechRate(speechRate)
        }
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}