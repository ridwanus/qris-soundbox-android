package com.qrissoundbox.app
object MerchantConfig {
 // Isi dengan applicationId merchant yang sudah diverifikasi pada HP tester.
 // Kosong = semua notifikasi ditolak (strict whitelist).
 val allowedPackages: Set<String> = emptySet()
}
