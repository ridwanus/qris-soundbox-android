package com.qrissoundbox.app

import android.content.Context
import android.media.MediaPlayer
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import java.util.Locale

/**
 * Hybrid announcement coordinator.
 * Optional licensed recordings use res/raw names voice_<profile>_intro/outro.
 * When those assets are absent, complete announcement safely falls back to TTS.
 * A cloud AI voice provider can be plugged in without changing payment parsing.
 */
class HybridAudioEngine(private val context: Context, private val tts: TextToSpeech) {
    companion object {
        private const val TAG = "DIBAYAR_AUDIO"
        private val profiles = setOf("alya", "bima", "ceria")
    }

    fun announce(profileId: String, merchantName: String, amountWords: String,
                 rate: Float, pitch: Float, volume: Float, utteranceId: String) {
        val profile = profileId.lowercase(Locale.ROOT).takeIf { it in profiles } ?: "alya"
        val merchant = merchantName.trim().takeIf { it.isNotEmpty() }?.let { "di $it, " }.orEmpty()
        val dynamicText = "Pembayaran $merchant diterima sebesar $amountWords rupiah."
        val intro = context.resources.getIdentifier("voice_${profile}_intro", "raw", context.packageName)
        val outro = context.resources.getIdentifier("voice_${profile}_outro", "raw", context.packageName)
        if (intro == 0 && outro == 0) {
            speak(dynamicText, rate, pitch, volume, utteranceId)
            Log.i(TAG, "No recorded phrase assets; using safe TTS fallback")
            return
        }
        playRecorded(intro) {
            speak(dynamicText, rate, pitch, volume, "$utteranceId-dynamic") {
                playRecorded(outro) { Log.i(TAG, "Hybrid announcement complete: $profile") }
            }
        }
    }

    fun preview(profileId: String, rate: Float, pitch: Float, volume: Float) {
        val profile = profileId.lowercase(Locale.ROOT).takeIf { it in profiles } ?: "alya"
        val sample = when (profile) {
            "bima" -> "Pembayaran diterima. Terima kasih telah bertransaksi."
            "ceria" -> "Yeay! Pembayaran berhasil diterima. Terima kasih!"
            else -> "Halo! Pembayaran berhasil diterima. Terima kasih."
        }
        speak(sample, rate, pitch, volume, "dibayar-preview-${System.currentTimeMillis()}")
    }

    private fun speak(text: String, rate: Float, pitch: Float, volume: Float,
                      id: String, onDone: (() -> Unit)? = null) {
        tts.setSpeechRate(rate.coerceIn(0.5f, 1.5f))
        tts.setPitch(pitch.coerceIn(0.5f, 1.5f))
        if (onDone != null) {
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) { if (utteranceId == id) onDone() }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) { if (utteranceId == id) onDone() }
            })
        }
        val params = Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume.coerceIn(0f, 1f)) }
        tts.speak(text, TextToSpeech.QUEUE_ADD, params, id)
    }

    private fun playRecorded(resourceId: Int, onComplete: () -> Unit) {
        if (resourceId == 0) { onComplete(); return }
        val player = MediaPlayer.create(context, resourceId)
        if (player == null) { onComplete(); return }
        player.setOnCompletionListener { it.release(); onComplete() }
        player.setOnErrorListener { mp, _, _ -> mp.release(); onComplete(); true }
        try { player.start() } catch (_: Exception) { player.release(); onComplete() }
    }
}