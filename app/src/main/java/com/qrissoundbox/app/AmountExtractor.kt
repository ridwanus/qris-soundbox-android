package com.qrissoundbox.app
object AmountExtractor {
 private val regex = Regex("""(?i)\b(?:Rp\.?|IDR)\s*([0-9][0-9.,]*)""")
 fun extract(text:String):Long? = regex.find(text)?.groupValues?.getOrNull(1)?.replace(Regex("[.,]"),"")?.toLongOrNull()
 fun hasPaymentKeyword(text:String)=listOf("pembayaran","diterima","berhasil","qris","transaksi").any{text.contains(it,true)}
}
