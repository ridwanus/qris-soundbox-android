package com.qrissoundbox.app

import android.app.Notification
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.speech.tts.TextToSpeech
import android.util.Log
import java.security.MessageDigest
import java.util.LinkedHashMap
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.ConcurrentLinkedQueue

class PaymentNotificationService : NotificationListenerService(), TextToSpeech.OnInitListener {
    companion object {
        private const val TAG = "QRIS_SOUNDBOX"
        private const val WINDOW = 10000L
        private const val MAX = 100
    }

    private val seen = LinkedHashMap<String, Long>()
    private val worker = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    @Volatile private var tts: TextToSpeech? = null
    @Volatile private var ttsReady = false
    private val pendingSpeech = ConcurrentLinkedQueue<String>()

    override fun onCreate() {
        super.onCreate()
        mainHandler.post { tts = TextToSpeech(applicationContext, this) }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        Log.i(TAG, "Listener connected; payment notification engine ready")
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        // Keep notification parsing, persistence and deduplication off the UI thread.
        try {
            worker.execute { processNotification(sbn) }
        } catch (ex: Exception) {
            Log.e(TAG, "Unable to queue notification", ex)
        }
    }

    private fun processNotification(sbn: StatusBarNotification) {
        try {
            MerchantConfig.recordDetected(this, sbn.packageName)
            if (!MerchantConfig.allowedPackages(this).contains(sbn.packageName)) {
                Log.d(TAG, "Package belum diizinkan: ${sbn.packageName}")
                return
            }

            val notification = sbn.notification
            if (notification.flags and Notification.FLAG_ONGOING_EVENT != 0 ||
                notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return

            val extras = notification.extras
            val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            val body = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
            val big = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
            val lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
                ?.joinToString(" ") { it.toString() }.orEmpty()
            val message = listOf(title, body, big, lines)
                .filter { it.isNotBlank() }.distinct().joinToString(" ")

            Log.d(TAG, "Selected source package=${sbn.packageName}; title=$title")
            if (!AmountExtractor.hasPaymentKeyword(message)) {
                Log.d(TAG, "Ignored: payment keyword not found")
                return
            }
            val amount = AmountExtractor.extract(message)
            if (amount == null || amount <= 0) {
                Log.w(TAG, "Payment keyword found but amount could not be parsed")
                return
            }
            if (duplicate(sbn.packageName, title, message, amount)) {
                Log.d(TAG, "Ignored duplicate payment notification")
                return
            }

            val recordId = digest("${sbn.key}|${sbn.postTime}|${sbn.packageName}|$amount")
            val record = PaymentRecord(recordId, sbn.packageName, amount, System.currentTimeMillis())
            if (!TransactionHistory.add(this, record)) {
                Log.d(TAG, "History duplicate; TTS skipped")
                return
            }

            Log.i(TAG, "PAYMENT DETECTED package=${sbn.packageName} amount=$amount")
            announcePayment(amount)
        } catch (ex: Exception) {
            Log.e(TAG, "Notification processing error", ex)
        }
    }

    private fun announcePayment(amount: Long) {
        val prefs = getSharedPreferences("qris_soundbox_prefs", MODE_PRIVATE)
        val merchant = prefs.getString("merchant_display_name", "").orEmpty().trim()
        val profile = prefs.getString("voice_profile", "alya") ?: "alya"
        val rate = prefs.getFloat("speech_rate", 1.0f)
        val pitch = prefs.getFloat("speech_pitch", when (profile) { "bima" -> 0.92f; "ceria" -> 1.12f; else -> 1.02f })
        val volume = prefs.getFloat("speech_volume", 1.0f)
        mainHandler.post {
            val engine = tts
            if (ttsReady && engine != null) {
                HybridAudioEngine(this, engine).announce(
                    profile, merchant, formatIndonesianNumber(amount),
                    rate, pitch, volume, "payment-${System.currentTimeMillis()}"
                )
            } else {
                val merchantPart = if (merchant.isBlank()) "" else "di $merchant, "
                pendingSpeech.offer("Pembayaran $merchantPart diterima sebesar ${formatIndonesianNumber(amount)} rupiah.")
                Log.w(TAG, "Audio engine belum siap; pengumuman masuk antrean")
            }
        }
    }

    private fun formatIndonesianNumber(value: Long): String {
        val units = arrayOf("", "ribu", "juta", "miliar", "triliun")
        if (value == 0L) return "nol"
        if (value < 0L) return "minus ${formatIndonesianNumber(-value)}"
        fun underThousand(n: Int): String {
            val words = arrayOf("nol", "satu", "dua", "tiga", "empat", "lima", "enam", "tujuh", "delapan", "sembilan", "sepuluh", "sebelas")
            return when {
                n < 12 -> words[n]
                n < 20 -> words[n - 10] + " belas"
                n < 100 -> words[n / 10] + " puluh" + if (n % 10 != 0) " " + words[n % 10] else ""
                n < 200 -> "seratus" + if (n % 100 != 0) " " + underThousand(n % 100) else ""
                else -> words[n / 100] + " ratus" + if (n % 100 != 0) " " + underThousand(n % 100) else ""
            }
        }
        var remaining = value
        val parts = mutableListOf<String>()
        var group = 0
        while (remaining > 0 && group < units.size) {
            val chunk = (remaining % 1000).toInt()
            if (chunk > 0) {
                val word = if (group == 1 && chunk == 1) "seribu" else underThousand(chunk) + if (group > 0) " " + units[group] else ""
                parts.add(0, word)
            }
            remaining /= 1000
            group++
        }
        return parts.joinToString(" ")
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val result = tts?.setLanguage(Locale("id", "ID"))
            ttsReady = result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED
            val prefs = getSharedPreferences("qris_soundbox_prefs", MODE_PRIVATE)
            tts?.setSpeechRate(prefs.getFloat("speech_rate", 1.0f))
            tts?.setPitch(prefs.getFloat("speech_pitch", when (prefs.getString("voice_profile", "alya")) { "bima" -> 0.92f; "ceria" -> 1.12f; else -> 1.02f }))
            Log.i(TAG, "TTS initialized ready=$ttsReady")
            if (ttsReady) {
                while (true) {
                    val queued = pendingSpeech.poll() ?: break
                    tts?.speak(queued, TextToSpeech.QUEUE_ADD, null, "payment-queued-${System.currentTimeMillis()}")
                }
            }
        } else {
            Log.e(TAG, "TTS initialization failed status=$status")
        }
    }

    @Synchronized
    private fun duplicate(pkg: String, title: String, message: String, amount: Long): Boolean {
        val now = SystemClock.elapsedRealtime()
        val iterator = seen.entries.iterator()
        while (iterator.hasNext()) {
            if (now - iterator.next().value > WINDOW) iterator.remove()
        }
        val key = digest("$pkg|$title|$message|$amount")
        val old = seen[key]
        if (old != null && now - old <= WINDOW) return true
        seen[key] = now
        while (seen.size > MAX) seen.remove(seen.keys.first())
        return false
    }

    private fun digest(raw: String): String =
        MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte) }

    override fun onDestroy() {
        worker.shutdownNow()
        mainHandler.post {
            tts?.stop()
            tts?.shutdown()
            tts = null
            ttsReady = false
        }
        super.onDestroy()
    }
}
