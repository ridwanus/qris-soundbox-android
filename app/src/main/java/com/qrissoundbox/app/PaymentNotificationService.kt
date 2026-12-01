package com.qrissoundbox.app

import android.app.Notification
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import java.security.MessageDigest
import java.util.LinkedHashMap

class PaymentNotificationService : NotificationListenerService() {
    companion object {
        private const val TAG = "QRIS_SOUNDBOX"
        private const val WINDOW = 10000L
        private const val MAX = 100
    }

    private val seen = LinkedHashMap<String, Long>()

    override fun onListenerConnected() {
        super.onListenerConnected()
        Log.i(TAG, "Listener connected")
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        try {
            // Catat aplikasi sumber untuk daftar "terdeteksi", tanpa menyimpan isi notifikasi.
            MerchantConfig.recordDetected(this, sbn.packageName)

            // Hanya aplikasi yang secara eksplisit dipilih pengguna boleh diproses.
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

            Log.d(TAG, "Selected source package=${sbn.packageName}")
            if (!AmountExtractor.hasPaymentKeyword(message)) return
            val amount = AmountExtractor.extract(message) ?: return
            if (amount <= 0 || duplicate(sbn.packageName, title, message, amount)) return

            // Integrasi TTS transaksi akan disambungkan pada tahap berikutnya.
            Log.i(TAG, "PAYMENT DETECTED package=${sbn.packageName} amount=$amount")
        } catch (ex: Exception) {
            Log.e(TAG, "Notification processing error", ex)
        }
    }

    @Synchronized
    private fun duplicate(pkg: String, title: String, message: String, amount: Long): Boolean {
        val now = SystemClock.elapsedRealtime()
        val iterator = seen.entries.iterator()
        while (iterator.hasNext()) {
            if (now - iterator.next().value > WINDOW) iterator.remove()
        }
        val raw = "$pkg|$title|$message|$amount"
        val key = MessageDigest.getInstance("SHA-256")
            .digest(raw.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte) }
        val old = seen[key]
        if (old != null && now - old <= WINDOW) return true
        seen[key] = now
        while (seen.size > MAX) seen.remove(seen.keys.first())
        return false
    }
}