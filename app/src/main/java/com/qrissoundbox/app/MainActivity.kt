package com.qrissoundbox.app

import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ProgressBar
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var speechRate = 1.0f
    private var speechVolume = 1.0f
    private var speechPitch = 1.0f
    private lateinit var contentFrame: android.widget.FrameLayout
    private val prefs by lazy { getSharedPreferences("qris_soundbox_prefs", MODE_PRIVATE) }
    private val worker = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var activeTab = R.id.nav_home
    private var settingsLoadToken = 0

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
        speechVolume = prefs.getFloat("speech_volume", 1.0f)
        val profilePitch = when (prefs.getString("voice_profile", "alya")) { "bima" -> 0.92f; "ceria" -> 1.12f; else -> 1.02f }
        speechPitch = prefs.getFloat("speech_pitch", profilePitch)
        tts = TextToSpeech(this, this)
        findViewById<BottomNavigationView>(R.id.bottomNavigation).setOnItemSelectedListener { item ->
            showTab(item.itemId)
            true
        }
        showTab(R.id.nav_home)
    }

    override fun onResume() {
        super.onResume()
        if (::contentFrame.isInitialized && activeTab == R.id.nav_settings) showTab(R.id.nav_settings)
    }

    private fun showTab(id: Int) {
        activeTab = id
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
        page.setPadding(dp(16), dp(14), dp(16), dp(24))
        val greeting = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18)) }
        greeting.addView(label("DIBAYAR", 25, "#FFFFFF", true))
        greeting.addView(label("SMART MERCHANT COMPANION", 10, "#DCEBFA", true))
        val merchantName = prefs.getString("merchant_display_name", "").orEmpty().trim()
        val greetingName = if (merchantName.isBlank()) "Merchant" else merchantName
        greeting.addView(label("Halo, $greetingName! 👋", 21, "#FFFFFF", true), marginTop(14))
        greeting.addView(label("DIBAYAR siap mengumumkan pembayaran kamu.", 13, "#E6F1FF"))
        val hero = MaterialCardView(this).apply { radius = dp(24).toFloat(); cardElevation = dp(4).toFloat(); setCardBackgroundColor(android.graphics.Color.parseColor("#0D2D55")); addView(greeting) }
        page.addView(hero, marginTop(4))
        val granted = hasNotificationAccess()
        val count = MerchantConfig.allowedPackages(this).size
        val status = card().apply { radius = dp(20).toFloat() }
        val statusBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16)) }
        statusBox.addView(label("STATUS SOUNDBOX", 11, "#657991", true))
        statusBox.addView(label(if (granted) "● Pemantauan notifikasi aktif" else "○ Aktifkan akses notifikasi", 17, if (granted) "#16866E" else "#C17B22", true), marginTop(6))
        statusBox.addView(label("$count aplikasi merchant dipilih", 12, "#657991"), marginTop(3))
        status.addView(statusBox); page.addView(status, marginTop(12))
        page.addView(label("Akses cepat", 18, "#0D2D55", true), marginTop(20))
        val shortcuts = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        shortcuts.addView(shortcut("Riwayat", "◷") { showTab(R.id.nav_history) }, LinearLayout.LayoutParams(0, dp(86), 1f).apply { marginEnd = dp(5) })
        shortcuts.addView(shortcut("Suara", "♫") { showTab(R.id.nav_sound) }, LinearLayout.LayoutParams(0, dp(86), 1f).apply { marginStart = dp(5); marginEnd = dp(5) })
        shortcuts.addView(shortcut("Pengaturan", "⚙") { showTab(R.id.nav_settings) }, LinearLayout.LayoutParams(0, dp(86), 1f).apply { marginStart = dp(5) })
        page.addView(shortcuts, marginTop(10))
        page.addView(label("QRIS pembayaran", 18, "#0D2D55", true), marginTop(20))
        val qrCard = card().apply { radius = dp(22).toFloat() }
        val qrContent = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(dp(16)) }
        val image = ImageView(this).apply { layoutParams = LinearLayout.LayoutParams(dp(285), dp(285)); scaleType = ImageView.ScaleType.FIT_CENTER; setImageResource(android.R.drawable.ic_menu_gallery); contentDescription = "QRIS pembayaran"; setOnClickListener { showLargeQr() } }
        qrContent.addView(image)
        val saved = prefs.getString("qris_image_uri", null)
        val hasQr = !saved.isNullOrBlank()
        if (hasQr) loadQrImage(image, Uri.parse(saved!!), dp(570))
        qrContent.addView(label(if (hasQr) "Ketuk QRIS untuk memperbesar" else "Tambahkan gambar QRIS untuk ditampilkan di sini", 13, "#657991"))
        qrCard.addView(qrContent); page.addView(qrCard, marginTop(10))
        page.addView(label("Pastikan pembayaran terkonfirmasi di aplikasi merchant.", 11, "#8293A8"), marginTop(10))
    }

    private fun loadQrImage(target: ImageView, uri: Uri, requestedSize: Int) {
        target.setImageResource(android.R.drawable.ic_menu_gallery)
        worker.execute {
            val bitmap = try { decodeSampledBitmap(uri, requestedSize, requestedSize) } catch (_: Exception) { null }
            mainHandler.post {
                if (!isFinishing && !isDestroyed && bitmap != null) target.setImageBitmap(bitmap)
            }
        }
    }

    private fun decodeSampledBitmap(uri: Uri, reqWidth: Int, reqHeight: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > reqWidth * 2 || bounds.outHeight / sample > reqHeight * 2) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.RGB_565 }
        return contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    }

    private fun showLargeQr() {
        val saved = prefs.getString("qris_image_uri", null) ?: return
        val image = ImageView(this).apply {
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(12))
            setImageResource(android.R.drawable.ic_menu_gallery)
        }
        val dialog = AlertDialog.Builder(this).setTitle("QRIS Pembayaran").setView(image)
            .setPositiveButton("Tutup", null).create()
        dialog.show()
        worker.execute {
            val bitmap = try { decodeSampledBitmap(Uri.parse(saved), dp(1200), dp(1200)) } catch (_: Exception) { null }
            mainHandler.post { if (!isFinishing && dialog.isShowing && bitmap != null) image.setImageBitmap(bitmap) }
        }
    }

    private fun qrisPage(page: LinearLayout) {
        page.setPadding(dp(16), dp(18), dp(16), dp(24))
        page.addView(label("Kelola QRIS", 24, "#0D2D55", true))
        page.addView(label("Pilih gambar QRIS dari galeri. Gambar akan ditampilkan di halaman Home.", 14, "#657991"))
        page.addView(actionButton("Pilih gambar dari galeri") { qrPicker.launch(arrayOf("image/*")) }, marginTop(16))
        page.addView(actionButton("Hapus gambar QRIS") {
            prefs.edit().remove("qris_image_uri").apply()
            showTab(R.id.nav_qris)
        }, marginTop(8))
    }

    private data class SourceApp(val packageName: String, val label: String, val detected: Boolean, val enabled: Boolean)

    @Suppress("DEPRECATION")
    private fun loadAppsInBackground(onLoaded: (List<SourceApp>) -> Unit) {
        val detectedSnapshot = MerchantConfig.detectedPackages(this)
        val allowedSnapshot = MerchantConfig.allowedPackages(this)
        worker.execute {
            val result = try {
                val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                val installed = packageManager.queryIntentActivities(intent, PackageManager.MATCH_ALL)
                    .mapNotNull { info ->
                        val activity = info.activityInfo ?: return@mapNotNull null
                        val pkg = activity.packageName
                        if (pkg == packageName) null
                        else SourceApp(pkg, activity.loadLabel(packageManager).toString(), detectedSnapshot.contains(pkg), allowedSnapshot.contains(pkg))
                    }
                val detectedOnly = detectedSnapshot.filter { pkg -> installed.none { it.packageName == pkg } }
                    .map { pkg ->
                        val appName = try { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString() }
                        catch (_: Exception) { pkg }
                        SourceApp(pkg, appName, true, allowedSnapshot.contains(pkg))
                    }
                (installed + detectedOnly).distinctBy { it.packageName }
                    .sortedWith(compareByDescending<SourceApp> { it.enabled }.thenBy { it.label.lowercase(Locale.ROOT) })
            } catch (_: Exception) { emptyList() }
            mainHandler.post { if (!isFinishing && !isDestroyed) onLoaded(result) }
        }
    }

    private fun settingsPage(page: LinearLayout) {
        page.setPadding(dp(16), dp(18), dp(16), dp(24))
        page.addView(label("Pengaturan", 24, "#0D2D55", true))
        page.addView(label("Atur izin dan pilih aplikasi yang boleh dipantau sebagai sumber pembayaran.", 14, "#657991"))

        val merchantCard = card()
        val merchantBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16)) }
        merchantBox.addView(label("Nama merchant", 17, "#102B50", true))
        merchantBox.addView(label("Nama ini akan disebut dalam pengumuman pembayaran.", 12, "#657991"), marginTop(3))
        val merchantInput = EditText(this).apply {
            hint = "Contoh: Ruby Snack"
            setSingleLine(true)
            setText(prefs.getString("merchant_display_name", ""))
            setTextColor(android.graphics.Color.parseColor("#102B50"))
            setHintTextColor(android.graphics.Color.parseColor("#8293A8"))
            backgroundTintList = android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#35C6D4"))
            textSize = 16f
            setPadding(dp(8), dp(12), dp(8), dp(12))
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_DONE
        }
        merchantBox.addView(merchantInput, marginTop(8))
        merchantBox.addView(actionButton("Simpan nama merchant") {
            val name = merchantInput.text.toString().trim()
            if (name.isBlank()) {
                merchantInput.error = "Nama merchant tidak boleh kosong"
                return@actionButton
            }
            prefs.edit().putString("merchant_display_name", name).apply()
            merchantInput.clearFocus()
            android.widget.Toast.makeText(this, "Nama merchant berhasil disimpan", android.widget.Toast.LENGTH_SHORT).show()
        }, marginTop(8))
        merchantCard.addView(merchantBox)
        page.addView(merchantCard, marginTop(14))

        val permissionCard = card()
        val permissionBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16)) }
        permissionBox.addView(label("Akses notifikasi", 17, "#102B50", true))
        val granted = hasNotificationAccess()
        permissionBox.addView(label(if (granted) "Aktif" else "Belum diaktifkan", 14, if (granted) "#16866E" else "#C17B22"))
        permissionBox.addView(actionButton("Buka pengaturan Notification Access") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }, marginTop(10))
        permissionCard.addView(permissionBox)
        page.addView(permissionCard, marginTop(16))

        page.addView(label("Aplikasi sumber pembayaran", 18, "#102B50", true), marginTop(22))
        page.addView(label("Pilih aplikasi merchant. Aplikasi yang tidak dipilih akan diabaikan.", 13, "#657991"))
        val progress = ProgressBar(this)
        page.addView(progress, marginTop(12))
        val search = EditText(this).apply {
            hint = "Cari aplikasi, misalnya GoPay Merchant"
            setSingleLine(true)
            setTextColor(android.graphics.Color.parseColor("#102B50"))
            setHintTextColor(android.graphics.Color.parseColor("#8293A8"))
            textSize = 15f
            backgroundTintList = android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#35C6D4"))
            setPadding(dp(10), dp(12), dp(10), dp(12))
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
        }
        page.addView(search, marginTop(8))
        val listView = ListView(this).apply {
            choiceMode = ListView.CHOICE_MODE_NONE
            dividerHeight = dp(1)
        }
        page.addView(listView, LinearLayout.LayoutParams(-1, dp(420)))
        val status = label("Memuat daftar aplikasi di latar belakang…", 12, "#8293A8")
        page.addView(status, marginTop(8))

        var allApps: List<SourceApp> = emptyList()
        var visibleApps: List<SourceApp> = emptyList()
        val adapter = object : ArrayAdapter<SourceApp>(this, android.R.layout.simple_list_item_1, mutableListOf()) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val app = getItem(position) ?: return TextView(this@MainActivity)
                val row = (convertView as? LinearLayout) ?: LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(12))
                    minimumHeight = dp(68)
                    setBackgroundColor(android.graphics.Color.WHITE)
                }
                row.removeAllViews()
                val details = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL }
                details.addView(label(app.label, 14, "#102B50", true))
                details.addView(label(app.packageName, 10, "#657991"))
                if (app.detected) details.addView(label("Pernah mengirim notifikasi", 10, "#1769D2"))
                row.addView(details, LinearLayout.LayoutParams(0, -2, 1f))
                val toggle = SwitchMaterial(this@MainActivity).apply {
                    isChecked = app.enabled
                    contentDescription = "Izinkan notifikasi dari ${app.label}"
                    setOnCheckedChangeListener { _, checked ->
                        MerchantConfig.setAllowed(this@MainActivity, app.packageName, checked)
                        allApps = allApps.map { if (it.packageName == app.packageName) it.copy(enabled = checked) else it }
                        mainHandler.post { if (!isFinishing && !isDestroyed && activeTab == R.id.nav_settings) showTab(R.id.nav_settings) }
                        status.text = "${app.label}: ${if (checked) "AKTIF — diprioritaskan di urutan teratas" else "NONAKTIF"}"
                    }
                }
                row.addView(toggle)
                return row
            }
        }
        listView.adapter = adapter

        fun refreshList(query: String = "") {
            visibleApps = allApps.filter {
                query.isBlank() || it.label.contains(query, true) || it.packageName.contains(query, true)
            }.sortedWith(compareByDescending<SourceApp> { it.enabled }.thenBy { it.label.lowercase(Locale.ROOT) })
            adapter.clear()
            visibleApps.forEach { adapter.add(it) }
            adapter.notifyDataSetChanged()
            status.text = "Menampilkan ${visibleApps.size} aplikasi. Gunakan sakelar untuk mengubah ON/OFF."
        }
        search.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { refreshList(s?.toString().orEmpty()) }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })

        val token = ++settingsLoadToken
        loadAppsInBackground { apps ->
            if (token != settingsLoadToken || activeTab != R.id.nav_settings) return@loadAppsInBackground
            allApps = apps
            progress.visibility = View.GONE
            refreshList(search.text.toString())
        }
    }

    private fun hasNotificationAccess(): Boolean =
        Settings.Secure.getString(contentResolver, "enabled_notification_listeners")?.contains(packageName) == true

    private fun historyPage(page: LinearLayout) {
        page.setPadding(dp(16), dp(18), dp(16), dp(24))
        page.addView(label("Riwayat Transaksi", 24, "#0D2D55", true))
        page.addView(label("Pantau pembayaran yang berhasil terdeteksi DIBAYAR.", 13, "#657991"), marginTop(4))
        val records = TransactionHistory.all(this)
        val total = records.sumOf { it.amount }
        val totalText = "Rp " + String.format(Locale.US, "%,d", total).replace(',', '.')
        val summary = card().apply { radius = dp(22).toFloat(); setCardBackgroundColor(android.graphics.Color.parseColor("#E2F7EB")) }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18)) }
        box.addView(label("TOTAL TERCATAT", 11, "#16866E", true))
        box.addView(label(totalText, 27, "#0D5738", true), marginTop(4))
        box.addView(label("${records.size} transaksi tersimpan di perangkat", 12, "#39765A"), marginTop(2))
        summary.addView(box); page.addView(summary, marginTop(14))
        page.addView(label("Transaksi terbaru", 18, "#0D2D55", true), marginTop(22))
        if (records.isEmpty()) {
            val empty = card()
            val inner = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(dp(24)) }
            inner.addView(label("Belum ada transaksi", 17, "#0D2D55", true))
            inner.addView(label("Transaksi dari aplikasi merchant terpilih akan muncul di sini.", 12, "#657991"))
            empty.addView(inner); page.addView(empty, marginTop(10)); return
        }
        val formatter = SimpleDateFormat("dd MMM yyyy • HH:mm", Locale("id", "ID"))
        records.forEach { record ->
            val c = card().apply { radius = dp(18).toFloat() }
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(14)) }
            row.addView(label("▦", 23, "#1769D2", true), LinearLayout.LayoutParams(dp(42), dp(42)))
            val details = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(10), 0, 0, 0) }
            details.addView(label("Pembayaran QRIS", 14, "#0D2D55", true))
            details.addView(label(formatter.format(Date(record.timestamp)), 11, "#8293A8"), marginTop(3))
            row.addView(details, LinearLayout.LayoutParams(0, -2, 1f))
            val amount = "Rp" + String.format(Locale.US, "%,d", record.amount).replace(',', '.')
            row.addView(label(amount, 16, "#16866E", true))
            c.addView(row); page.addView(c, marginTop(9))
        }
        page.addView(actionButton("Hapus riwayat") {
            AlertDialog.Builder(this).setTitle("Hapus riwayat transaksi?").setMessage("Data riwayat yang tersimpan di perangkat akan dihapus.")
                .setNegativeButton("Batal", null).setPositiveButton("Hapus") { _, _ -> TransactionHistory.clear(this); showTab(R.id.nav_history) }.show()
        }, marginTop(16))
    }

    private fun soundPage(page: LinearLayout) {
        page.setPadding(dp(16), dp(18), dp(16), dp(24))
        page.addView(label("Sound Studio", 24, "#0D2D55", true))
        page.addView(label("Pilih karakter suara dan atur pengumuman pembayaran.", 13, "#657991"), marginTop(4))
        val selected = prefs.getString("voice_profile", "alya") ?: "alya"
        val voices = listOf(Triple("alya", "Alya", "Hangat · tempo lembut"), Triple("bima", "Bima", "Rendah · tempo tenang"), Triple("ceria", "Ceria", "Pitch tinggi · tempo energik"))
        voices.forEach { (id, name, desc) ->
            val c = card().apply { radius = dp(18).toFloat(); strokeWidth = if (selected == id) dp(2) else dp(1); strokeColor = android.graphics.Color.parseColor(if (selected == id) "#2684E8" else "#E4ECF5") }
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(14)) }
            val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            info.addView(label(name, 16, "#0D2D55", true)); info.addView(label(desc, 11, "#657991"), marginTop(3))
            row.addView(info, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(actionButton(if (selected == id) "Dipilih" else "Pilih") {
                val profilePitch = when (id) { "bima" -> 0.82f; "ceria" -> 1.20f; else -> 1.08f }
                val profileRate = when (id) { "bima" -> 0.90f; "ceria" -> 1.08f; else -> 0.98f }
                speechPitch = profilePitch
                speechRate = profileRate
                prefs.edit().putString("voice_profile", id).putFloat("speech_pitch", profilePitch).putFloat("speech_rate", profileRate).apply()
                tts?.setPitch(speechPitch)
                tts?.setSpeechRate(speechRate)
                showTab(R.id.nav_sound)
            })
            c.addView(row); page.addView(c, marginTop(10))
        }
        val controls = card()
        val inner = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16)) }
        inner.addView(label("Volume", 15, "#0D2D55", true), marginTop(12))
        val volumeValue = label(String.format(Locale.US, "%.0f%%", speechVolume * 100), 12, "#1769D2", true)
        inner.addView(volumeValue)
        inner.addView(SeekBar(this).apply { max = 10; progress = (speechVolume * 10).toInt(); setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener { override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) { speechVolume = progress / 10f; volumeValue.text = "${progress * 10}%"; prefs.edit().putFloat("speech_volume", speechVolume).apply() }; override fun onStartTrackingTouch(seekBar: SeekBar?) {}; override fun onStopTrackingTouch(seekBar: SeekBar?) {} }) })
        inner.addView(label("Kecepatan bicara", 15, "#0D2D55", true), marginTop(12))
        val rateValue = label(String.format(Locale.US, "%.1fx", speechRate), 12, "#1769D2", true)
        inner.addView(rateValue)
        inner.addView(SeekBar(this).apply { max = 10; progress = ((speechRate - 0.5f) * 10).toInt().coerceIn(0, 10); setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener { override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) { speechRate = 0.5f + progress / 10f; rateValue.text = String.format(Locale.US, "%.1fx", speechRate); tts?.setSpeechRate(speechRate); prefs.edit().putFloat("speech_rate", speechRate).apply() }; override fun onStartTrackingTouch(seekBar: SeekBar?) {}; override fun onStopTrackingTouch(seekBar: SeekBar?) {} }) })
        inner.addView(label("Pitch", 15, "#0D2D55", true), marginTop(12))
        val pitchValue = label(String.format(Locale.US, "%.1fx", speechPitch), 12, "#1769D2", true)
        inner.addView(pitchValue)
        inner.addView(SeekBar(this).apply { max = 12; progress = ((speechPitch - 0.7f) * 20).toInt().coerceIn(0, 12); setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener { override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) { speechPitch = 0.7f + progress / 20f; pitchValue.text = String.format(Locale.US, "%.1fx", speechPitch); tts?.setPitch(speechPitch); prefs.edit().putFloat("speech_pitch", speechPitch).apply() }; override fun onStartTrackingTouch(seekBar: SeekBar?) {}; override fun onStopTrackingTouch(seekBar: SeekBar?) {} }) })
        inner.addView(actionButton("▶ Preview suara") { speakTest() }, marginTop(12))
        controls.addView(inner); page.addView(controls, marginTop(16))
        page.addView(label("Catatan beta: Alya, Bima, dan Ceria saat ini memakai preset pitch dan tempo pada mesin Android TTS, belum berupa karakter suara rekaman/AI yang berbeda. Suara orisinal memerlukan aset audio atau integrasi mesin suara khusus.", 11, "#8293A8"), marginTop(10))
    }
    private fun shortcut(title: String, symbol: String, click: () -> Unit) = MaterialCardView(this).apply {
        radius = dp(18).toFloat(); cardElevation = dp(2).toFloat(); setCardBackgroundColor(android.graphics.Color.WHITE)
        val box = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(dp(8)) }
        box.addView(label(symbol, 25, "#1769D2", true))
        box.addView(label(title, 11, "#0D2D55", true))
        addView(box); setOnClickListener { click() }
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
            tts?.setPitch(speechPitch)
            val params = android.os.Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, speechVolume) }
            tts?.speak("Tes suara DIBAYAR. Pembayaran diterima sebesar dua puluh lima ribu rupiah. Terima kasih.", TextToSpeech.QUEUE_FLUSH, params, "soundbox-test")
        } else android.widget.Toast.makeText(this, "Mesin suara belum siap", android.widget.Toast.LENGTH_SHORT).show()
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val result = tts?.setLanguage(Locale("id", "ID"))
            ttsReady = result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED
            tts?.setSpeechRate(speechRate)
            tts?.setPitch(speechPitch)
        }
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        worker.shutdownNow()
        super.onDestroy()
    }
}