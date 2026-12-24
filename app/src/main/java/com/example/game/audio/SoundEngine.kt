package com.example.game.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.example.game.model.WeaponType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Lightweight procedural PCM sound engine for crisp combat feedback with zero external audio files.
 * Synthesizes buffers off the main thread so app startup stays instant.
 */
class SoundEngine(initiallyMuted: Boolean = false) {
  private val sampleRate = 22050
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

  @Volatile
  var isMuted: Boolean = initiallyMuted

  @Volatile private var arShot: ShortArray? = null
  @Volatile private var smgShot: ShortArray? = null
  @Volatile private var shotgunShot: ShortArray? = null
  @Volatile private var sniperShot: ShortArray? = null
  @Volatile private var distantShot: ShortArray? = null
  @Volatile private var hitTick: ShortArray? = null
  @Volatile private var headshotDing: ShortArray? = null
  @Volatile private var killSting: ShortArray? = null
  @Volatile private var reloadSound: ShortArray? = null
  @Volatile private var glooDeploy: ShortArray? = null
  @Volatile private var healChime: ShortArray? = null
  @Volatile private var lootPickup: ShortArray? = null
  @Volatile private var playerHurt: ShortArray? = null
  @Volatile private var victoryFanfare: ShortArray? = null

  init {
    scope.launch {
      arShot = synthGunshot(duration = 0.14f, freqStart = 210f, freqEnd = 52f, noiseMix = 0.72f, decay = 22f)
      smgShot = synthGunshot(duration = 0.085f, freqStart = 320f, freqEnd = 90f, noiseMix = 0.65f, decay = 32f)
      shotgunShot = synthGunshot(duration = 0.24f, freqStart = 150f, freqEnd = 34f, noiseMix = 0.85f, decay = 13f)
      sniperShot = synthGunshot(duration = 0.34f, freqStart = 260f, freqEnd = 28f, noiseMix = 0.78f, decay = 9.5f)
      distantShot = synthGunshot(duration = 0.09f, freqStart = 130f, freqEnd = 45f, noiseMix = 0.55f, decay = 28f, gain = 0.28f)
      hitTick = synthTone(duration = 0.045f, freqStart = 1480f, freqEnd = 920f, decay = 48f, gain = 0.45f)
      headshotDing = synthChord(duration = 0.16f, freqs = floatArrayOf(1180f, 1760f), decay = 18f, gain = 0.5f)
      killSting = synthChord(duration = 0.28f, freqs = floatArrayOf(523f, 659f, 1046f), decay = 10f, gain = 0.45f)
      reloadSound = synthTwoClick()
      glooDeploy = synthTone(duration = 0.22f, freqStart = 280f, freqEnd = 740f, decay = 11f, gain = 0.42f)
      healChime = synthChord(duration = 0.35f, freqs = floatArrayOf(440f, 554f, 659f, 880f), decay = 7f, gain = 0.38f)
      lootPickup = synthTone(duration = 0.11f, freqStart = 760f, freqEnd = 1220f, decay = 20f, gain = 0.36f)
      playerHurt = synthGunshot(duration = 0.10f, freqStart = 120f, freqEnd = 48f, noiseMix = 0.45f, decay = 24f, gain = 0.52f)
      victoryFanfare = synthFanfare()
    }
  }

  fun playShot(type: WeaponType, distanceFactor: Float = 1f) {
    if (isMuted) return
    val pcm = if (distanceFactor < 0.5f) {
      distantShot
    } else {
      when (type) {
        WeaponType.AR -> arShot
        WeaponType.SMG -> smgShot
        WeaponType.SHOTGUN -> shotgunShot
        WeaponType.SNIPER -> sniperShot
      }
    } ?: return
    playPcm(pcm, volume = distanceFactor.coerceIn(0.12f, 1f))
  }

  fun playHit(isHeadshot: Boolean) {
    if (isMuted) return
    val pcm = (if (isHeadshot) headshotDing else hitTick) ?: return
    playPcm(pcm, volume = 0.85f)
  }

  fun playKill() {
    if (isMuted) return
    val pcm = killSting ?: return
    playPcm(pcm, volume = 0.9f)
  }

  fun playReload() {
    if (isMuted) return
    val pcm = reloadSound ?: return
    playPcm(pcm, volume = 0.65f)
  }

  fun playGloo() {
    if (isMuted) return
    val pcm = glooDeploy ?: return
    playPcm(pcm, volume = 0.78f)
  }

  fun playHeal() {
    if (isMuted) return
    val pcm = healChime ?: return
    playPcm(pcm, volume = 0.7f)
  }

  fun playLoot() {
    if (isMuted) return
    val pcm = lootPickup ?: return
    playPcm(pcm, volume = 0.6f)
  }

  fun playHurt() {
    if (isMuted) return
    val pcm = playerHurt ?: return
    playPcm(pcm, volume = 0.8f)
  }

  fun playVictory() {
    if (isMuted) return
    val pcm = victoryFanfare ?: return
    playPcm(pcm, volume = 0.85f)
  }

  private fun playPcm(data: ShortArray, volume: Float) {
    scope.launch {
      try {
        val byteSize = data.size * 2
        val track = AudioTrack.Builder()
          .setAudioAttributes(
            AudioAttributes.Builder()
              .setUsage(AudioAttributes.USAGE_GAME)
              .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
              .build()
          )
          .setAudioFormat(
            AudioFormat.Builder()
              .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
              .setSampleRate(sampleRate)
              .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
              .build()
          )
          .setTransferMode(AudioTrack.MODE_STATIC)
          .setBufferSizeInBytes(byteSize.coerceAtLeast(1024))
          .build()

        track.write(data, 0, data.size)
        track.setVolume(volume)
        track.play()
        val sleepMs = ((data.size.toFloat() / sampleRate) * 1000f).toLong() + 40L
        Thread.sleep(sleepMs)
        track.stop()
        track.release()
      } catch (_: Throwable) {
        // Ignore transient audio device exhaustion on emulators.
      }
    }
  }

  fun release() {
    scope.cancel()
  }

  private fun synthGunshot(
    duration: Float,
    freqStart: Float,
    freqEnd: Float,
    noiseMix: Float,
    decay: Float,
    gain: Float = 0.68f,
  ): ShortArray {
    val count = (sampleRate * duration).toInt()
    val out = ShortArray(count)
    val rng = Random(42)
    var phase = 0.0
    for (i in 0 until count) {
      val t = i.toFloat() / sampleRate
      val progress = i.toFloat() / count
      val freq = freqStart + (freqEnd - freqStart) * progress
      phase += 2.0 * PI * freq / sampleRate
      val env = exp(-decay * t)
      val noise = rng.nextFloat() * 2f - 1f
      val tone = sin(phase).toFloat()
      val sample = ((noise * noiseMix + tone * (1f - noiseMix)) * env * gain).coerceIn(-1f, 1f)
      out[i] = (sample * Short.MAX_VALUE).toInt().toShort()
    }
    return out
  }

  private fun synthTone(
    duration: Float,
    freqStart: Float,
    freqEnd: Float,
    decay: Float,
    gain: Float,
  ): ShortArray {
    val count = (sampleRate * duration).toInt()
    val out = ShortArray(count)
    var phase = 0.0
    for (i in 0 until count) {
      val t = i.toFloat() / sampleRate
      val progress = i.toFloat() / count
      val freq = freqStart + (freqEnd - freqStart) * progress
      phase += 2.0 * PI * freq / sampleRate
      val env = exp(-decay * t)
      val sample = (sin(phase).toFloat() * env * gain).coerceIn(-1f, 1f)
      out[i] = (sample * Short.MAX_VALUE).toInt().toShort()
    }
    return out
  }

  private fun synthChord(
    duration: Float,
    freqs: FloatArray,
    decay: Float,
    gain: Float,
  ): ShortArray {
    val count = (sampleRate * duration).toInt()
    val out = ShortArray(count)
    for (i in 0 until count) {
      val t = i.toFloat() / sampleRate
      val env = exp(-decay * t)
      var acc = 0f
      for (f in freqs) {
        acc += sin(2.0 * PI * f * t).toFloat()
      }
      val sample = ((acc / freqs.size) * env * gain).coerceIn(-1f, 1f)
      out[i] = (sample * Short.MAX_VALUE).toInt().toShort()
    }
    return out
  }

  private fun synthTwoClick(): ShortArray {
    val count = (sampleRate * 0.24f).toInt()
    val out = ShortArray(count)
    for (i in 0 until count) {
      val t = i.toFloat() / sampleRate
      val click1 = if (t < 0.05f) sin(2.0 * PI * 900.0 * t).toFloat() * exp(-60f * t) else 0f
      val click2 = if (t > 0.12f) sin(2.0 * PI * 1350.0 * (t - 0.12f)).toFloat() * exp(-55f * (t - 0.12f)) else 0f
      val sample = ((click1 + click2) * 0.5f).coerceIn(-1f, 1f)
      out[i] = (sample * Short.MAX_VALUE).toInt().toShort()
    }
    return out
  }

  private fun synthFanfare(): ShortArray {
    val notes = floatArrayOf(523.25f, 659.25f, 783.99f, 1046.5f)
    val noteLen = (sampleRate * 0.13f).toInt()
    val out = ShortArray(noteLen * notes.size + (sampleRate * 0.35f).toInt())
    notes.forEachIndexed { idx, freq ->
      val start = idx * noteLen
      val len = if (idx == notes.lastIndex) out.size - start else noteLen
      for (i in 0 until len) {
        val t = i.toFloat() / sampleRate
        val env = exp(-4.5f * t)
        val s = (sin(2.0 * PI * freq * t).toFloat() * 0.7f + sin(4.0 * PI * freq * t).toFloat() * 0.3f) * env * 0.45f
        out[start + i] = (s.coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
      }
    }
    return out
  }
}
