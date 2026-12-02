package com.qrissoundbox.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class PaymentRecord(
    val id: String,
    val packageName: String,
    val amount: Long,
    val timestamp: Long
)

object TransactionHistory {
    private const val PREFS = "qris_soundbox_history"
    private const val KEY_RECORDS = "records"
    private const val MAX_RECORDS = 200

    @Synchronized
    fun add(context: Context, record: PaymentRecord): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val current = readArray(prefs.getString(KEY_RECORDS, null))
        // Prevent duplicate entries if Android reposts the same notification.
        for (i in 0 until current.length()) {
            val item = current.optJSONObject(i) ?: continue
            if (item.optString("id") == record.id) return false
        }
        val updated = JSONArray()
        updated.put(toJson(record))
        for (i in 0 until current.length().coerceAtMost(MAX_RECORDS - 1)) {
            updated.put(current.getJSONObject(i))
        }
        prefs.edit().putString(KEY_RECORDS, updated.toString()).apply()
        return true
    }

    @Synchronized
    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_RECORDS).apply()
    }

    @Synchronized
    fun all(context: Context): List<PaymentRecord> {
        val array = readArray(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_RECORDS, null))
        val result = mutableListOf<PaymentRecord>()
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val amount = item.optLong("amount", 0L)
            if (amount > 0) result.add(
                PaymentRecord(
                    id = item.optString("id"),
                    packageName = item.optString("package"),
                    amount = amount,
                    timestamp = item.optLong("timestamp", 0L)
                )
            )
        }
        return result
    }

    private fun readArray(raw: String?): JSONArray = try {
        if (raw.isNullOrBlank()) JSONArray() else JSONArray(raw)
    } catch (_: Exception) { JSONArray() }

    private fun toJson(record: PaymentRecord) = JSONObject().apply {
        put("id", record.id)
        put("package", record.packageName)
        put("amount", record.amount)
        put("timestamp", record.timestamp)
    }
}
