package com.qrissoundbox.app

import android.content.Context

object MerchantConfig {
    private const val PREFS = "qris_soundbox_prefs"
    private const val KEY_ALLOWED = "allowed_merchant_packages"
    private const val KEY_DETECTED = "detected_source_packages"

    fun allowedPackages(context: Context): Set<String> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getStringSet(KEY_ALLOWED, emptySet())?.toSet() ?: emptySet()

    fun setAllowed(context: Context, packageName: String, allowed: Boolean) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val updated = prefs.getStringSet(KEY_ALLOWED, emptySet())?.toMutableSet() ?: mutableSetOf()
        if (allowed) updated.add(packageName) else updated.remove(packageName)
        prefs.edit().putStringSet(KEY_ALLOWED, updated).apply()
    }

    fun detectedPackages(context: Context): Set<String> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getStringSet(KEY_DETECTED, emptySet())?.toSet() ?: emptySet()

    fun recordDetected(context: Context, packageName: String) {
        if (packageName == context.packageName) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val updated = prefs.getStringSet(KEY_DETECTED, emptySet())?.toMutableSet() ?: mutableSetOf()
        if (updated.add(packageName)) prefs.edit().putStringSet(KEY_DETECTED, updated).apply()
    }
}