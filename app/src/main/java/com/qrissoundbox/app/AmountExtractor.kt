package com.qrissoundbox.app

object AmountExtractor {
    private val regex = Regex("""(?i)\\b(?:Rp\\.?|IDR)\\s*([0-9][0-9.,]*)""")

    fun extract(text: String): Long? {
        val raw = regex.find(text)?.groupValues?.getOrNull(1) ?: return null
        // GoPay Merchant uses Indonesian currency formatting (e.g. Rp 5.000).
        return raw.replace(Regex("[^0-9]"), "").toLongOrNull()
    }

    fun hasPaymentKeyword(text: String): Boolean {
        val normalized = text.lowercase()
        val paymentContext = listOf("pembayaran", "payment", "transaksi", "qris")
            .any { normalized.contains(it) }
        val successStatus = listOf("diterima", "berhasil", "sukses", "successful", "received")
            .any { normalized.contains(it) }
        return paymentContext && successStatus
    }
}
