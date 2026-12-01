package com.qrissoundbox.app
import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.widget.Button
import android.widget.TextView
import java.util.Locale
class MainActivity : Activity(), TextToSpeech.OnInitListener {
 private var tts: TextToSpeech? = null
 private var ready = false
 override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); setContentView(R.layout.activity_main); tts=TextToSpeech(this,this)
  findViewById<Button>(R.id.btnNotificationAccess).setOnClickListener { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
  findViewById<Button>(R.id.btnTestTts).setOnClickListener { if(ready) tts?.speak("Tes suara QRIS Soundbox. Pembayaran QRIS masuk sebesar dua puluh lima ribu rupiah",TextToSpeech.QUEUE_FLUSH,null,"test") else findViewById<TextView>(R.id.tvAccessStatus).text="TTS belum siap atau Bahasa Indonesia tidak tersedia." }
 }
 override fun onResume(){super.onResume(); val ok=Settings.Secure.getString(contentResolver,"enabled_notification_listeners")?.contains(packageName)==true; findViewById<TextView>(R.id.tvAccessStatus).text=if(ok) "Aktif • Notification Access diberikan" else "Belum aktif • Aktifkan melalui pengaturan Android"}
 override fun onInit(status:Int){if(status==TextToSpeech.SUCCESS){val r=tts?.setLanguage(Locale("id","ID"));ready=r!=TextToSpeech.LANG_MISSING_DATA && r!=TextToSpeech.LANG_NOT_SUPPORTED}}
 override fun onDestroy(){tts?.stop();tts?.shutdown();super.onDestroy()}
}
