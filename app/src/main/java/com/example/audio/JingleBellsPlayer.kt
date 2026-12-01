package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/**
 * Generates and loops a gentle, warm instrumental "Jingle Bells" arrangement
 * (music-box celesta melody + soft warm pad chords + subtle sleigh bell shimmer).
 */
class JingleBellsPlayer {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private var playJob: Job? = null
  private var track: AudioTrack? = null

  @Volatile private var enabled: Boolean = true
  @Volatile private var activeInForeground: Boolean = false
  @Volatile private var pcmBuffer: ShortArray? = null

  fun start() {
    activeInForeground = true
    if (enabled) ensurePlaying()
  }

  fun pause() {
    activeInForeground = false
    stopTrack()
  }

  fun setEnabled(isEnabled: Boolean) {
    enabled = isEnabled
    if (enabled && activeInForeground) {
      ensurePlaying()
    } else {
      stopTrack()
    }
  }

  fun release() {
    activeInForeground = false
    stopTrack()
  }

  private fun ensurePlaying() {
    if (playJob?.isActive == true) return
    playJob = scope.launch {
      val samples = pcmBuffer ?: buildJingleBellsPcm().also { pcmBuffer = it }
      val minBuf = AudioTrack.getMinBufferSize(
        SAMPLE_RATE,
        AudioFormat.CHANNEL_OUT_MONO,
        AudioFormat.ENCODING_PCM_16BIT,
      ).coerceAtLeast(4096)

      val audioTrack = AudioTrack.Builder()
        .setAudioAttributes(
          AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        )
        .setAudioFormat(
          AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(SAMPLE_RATE)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
        )
        .setTransferMode(AudioTrack.MODE_STREAM)
        .setBufferSizeInBytes(minBuf * 2)
        .build()

      track = audioTrack
      audioTrack.play()

      val chunkSize = 2048
      val chunk = ShortArray(chunkSize)
      var idx = 0
      while (isActive && enabled && activeInForeground) {
        for (i in 0 until chunkSize) {
          chunk[i] = samples[idx]
          idx++
          if (idx >= samples.size) idx = 0
        }
        val written = audioTrack.write(chunk, 0, chunkSize)
        if (written < 0) break
      }
      runCatching {
        audioTrack.pause()
        audioTrack.flush()
        audioTrack.release()
      }
      if (track === audioTrack) track = null
    }
  }

  private fun stopTrack() {
    playJob?.cancel()
    playJob = null
    val current = track
    track = null
    if (current != null) {
      runCatching {
        current.pause()
        current.flush()
        current.release()
      }
    }
  }

  private data class NoteEvent(val startBeat: Double, val beats: Double, val midi: Int)
  private data class ChordEvent(val startBeat: Double, val beats: Double, val midis: IntArray)

  private fun buildJingleBellsPcm(): ShortArray {
    // 16 bars in 4/4 = 64 beats at 118 BPM (warm relaxed tempo)
    val totalBeats = 64.0
    val bpm = 118.0
    val secPerBeat = 60.0 / bpm
    val totalSamples = (totalBeats * secPerBeat * SAMPLE_RATE).toInt()
    val mix = DoubleArray(totalSamples)

    // Classic Jingle Bells Chorus (8 bars = 32 beats) + Verse (8 bars = 32 beats) in C Major
    val melody = listOf(
      // Bar 1: E5 E5 E5(2)
      NoteEvent(0.0, 1.0, 76), NoteEvent(1.0, 1.0, 76), NoteEvent(2.0, 2.0, 76),
      // Bar 2: E5 E5 E5(2)
      NoteEvent(4.0, 1.0, 76), NoteEvent(5.0, 1.0, 76), NoteEvent(6.0, 2.0, 76),
      // Bar 3: E5 G5 C5(1.5) D5(0.5)
      NoteEvent(8.0, 1.0, 76), NoteEvent(9.0, 1.0, 79), NoteEvent(10.0, 1.5, 72), NoteEvent(11.5, 0.5, 74),
      // Bar 4: E5(4)
      NoteEvent(12.0, 3.5, 76),
      // Bar 5: F5 F5 F5(1.5) F5(0.5)
      NoteEvent(16.0, 1.0, 77), NoteEvent(17.0, 1.0, 77), NoteEvent(18.0, 1.5, 77), NoteEvent(19.5, 0.5, 77),
      // Bar 6: F5 E5 E5 E5(0.5) E5(0.5)
      NoteEvent(20.0, 1.0, 77), NoteEvent(21.0, 1.0, 76), NoteEvent(22.0, 1.0, 76), NoteEvent(23.0, 0.5, 76), NoteEvent(23.5, 0.5, 76),
      // Bar 7: E5 D5 D5 E5
      NoteEvent(24.0, 1.0, 76), NoteEvent(25.0, 1.0, 74), NoteEvent(26.0, 1.0, 74), NoteEvent(27.0, 1.0, 76),
      // Bar 8: D5(2) G5(2)
      NoteEvent(28.0, 2.0, 74), NoteEvent(30.0, 2.0, 79),

      // Bar 9-10: E5 E5 E5(2) | E5 E5 E5(2)
      NoteEvent(32.0, 1.0, 76), NoteEvent(33.0, 1.0, 76), NoteEvent(34.0, 2.0, 76),
      NoteEvent(36.0, 1.0, 76), NoteEvent(37.0, 1.0, 76), NoteEvent(38.0, 2.0, 76),
      // Bar 11-12: E5 G5 C5(1.5) D5(0.5) | E5(3.5)
      NoteEvent(40.0, 1.0, 76), NoteEvent(41.0, 1.0, 79), NoteEvent(42.0, 1.5, 72), NoteEvent(43.5, 0.5, 74),
      NoteEvent(44.0, 3.5, 76),
      // Bar 13-14: F5 F5 F5(1.5) F5(0.5) | F5 E5 E5 E5(0.5) E5(0.5)
      NoteEvent(48.0, 1.0, 77), NoteEvent(49.0, 1.0, 77), NoteEvent(50.0, 1.5, 77), NoteEvent(51.5, 0.5, 77),
      NoteEvent(52.0, 1.0, 77), NoteEvent(53.0, 1.0, 76), NoteEvent(54.0, 1.0, 76), NoteEvent(55.0, 0.5, 76), NoteEvent(55.5, 0.5, 76),
      // Bar 15-16: G5 G5 F5 D5 | C5(3.5)
      NoteEvent(56.0, 1.0, 79), NoteEvent(57.0, 1.0, 79), NoteEvent(58.0, 1.0, 77), NoteEvent(59.0, 1.0, 74),
      NoteEvent(60.0, 3.6, 72)
    )

    val chords = listOf(
      ChordEvent(0.0, 8.0, intArrayOf(48, 60, 64, 67)),   // C
      ChordEvent(8.0, 8.0, intArrayOf(48, 60, 64, 67)),   // C
      ChordEvent(16.0, 4.0, intArrayOf(41, 57, 60, 65)),  // F
      ChordEvent(20.0, 4.0, intArrayOf(48, 60, 64, 67)),  // C
      ChordEvent(24.0, 4.0, intArrayOf(45, 57, 62, 66)),  // D7 / Am7 flavor
      ChordEvent(28.0, 4.0, intArrayOf(43, 59, 62, 67)),  // G
      ChordEvent(32.0, 8.0, intArrayOf(48, 60, 64, 67)),  // C
      ChordEvent(40.0, 8.0, intArrayOf(48, 60, 64, 67)),  // C
      ChordEvent(48.0, 4.0, intArrayOf(41, 57, 60, 65)),  // F
      ChordEvent(52.0, 4.0, intArrayOf(48, 60, 64, 67)),  // C
      ChordEvent(56.0, 4.0, intArrayOf(43, 55, 62, 65)),  // G7
      ChordEvent(60.0, 4.0, intArrayOf(48, 60, 64, 67))   // C
    )

    // Render soft celesta/music-box melody
    for (n in melody) {
      val freq = midiToHz(n.midi)
      val s0 = (n.startBeat * secPerBeat * SAMPLE_RATE).toInt()
      val durSec = n.beats * secPerBeat + 0.35
      val len = (durSec * SAMPLE_RATE).toInt()
      for (i in 0 until len) {
        val idx = (s0 + i) % totalSamples
        val t = i.toDouble() / SAMPLE_RATE
        val attack = (t / 0.012).coerceAtMost(1.0)
        val env = attack * exp(-t * 3.1)
        val wave = sin(2.0 * PI * freq * t) * 0.72 +
          sin(2.0 * PI * freq * 2.0 * t) * 0.20 * exp(-t * 4.5) +
          sin(2.0 * PI * freq * 3.0 * t) * 0.08 * exp(-t * 7.0)
        mix[idx] += wave * env * 0.14
      }
    }

    // Render warm gentle accompaniment harp/pad chords
    for (ch in chords) {
      val s0 = (ch.startBeat * secPerBeat * SAMPLE_RATE).toInt()
      val durSec = ch.beats * secPerBeat
      val len = (durSec * SAMPLE_RATE).toInt()
      ch.midis.forEachIndexed { voiceIdx, midi ->
        val freq = midiToHz(midi)
        val arpeggioOffset = (voiceIdx * 0.045 * SAMPLE_RATE).toInt()
        for (i in arpeggioOffset until len) {
          val idx = (s0 + i) % totalSamples
          val t = (i - arpeggioOffset).toDouble() / SAMPLE_RATE
          val attack = (t / 0.04).coerceAtMost(1.0)
          val tailFade = ((len - i).toDouble() / (0.12 * SAMPLE_RATE)).coerceIn(0.0, 1.0)
          val env = attack * tailFade * exp(-t * 0.75)
          val amp = if (voiceIdx == 0) 0.055 else 0.032
          val wave = sin(2.0 * PI * freq * t) * 0.85 + sin(2.0 * PI * freq * 2.0 * t) * 0.15
          mix[idx] += wave * env * amp
        }
      }
    }

    // Gentle festive sleigh-bell shimmer on quarter beats
    var beat = 0.0
    while (beat < totalBeats) {
      val s0 = (beat * secPerBeat * SAMPLE_RATE).toInt()
      val isDownbeat = (beat.toInt() % 2 == 0)
      val bellAmp = if (isDownbeat) 0.022 else 0.013
      val len = (0.14 * SAMPLE_RATE).toInt()
      for (i in 0 until len) {
        val idx = (s0 + i) % totalSamples
        val t = i.toDouble() / SAMPLE_RATE
        val env = (t / 0.005).coerceAtMost(1.0) * exp(-t * 28.0)
        val shimmer = sin(2.0 * PI * 3120.0 * t) * 0.5 +
          sin(2.0 * PI * 4280.0 * t) * 0.3 +
          sin(2.0 * PI * 5410.0 * t) * 0.2
        mix[idx] += shimmer * env * bellAmp
      }
      beat += 1.0
    }

    val out = ShortArray(totalSamples)
    for (i in 0 until totalSamples) {
      val softClip = mix[i].coerceIn(-0.92, 0.92)
      out[i] = (softClip * Short.MAX_VALUE).toInt().toShort()
    }
    return out
  }

  private fun midiToHz(midi: Int): Double = 440.0 * 2.0.pow((midi - 69) / 12.0)

  companion object {
    private const val SAMPLE_RATE = 22050
  }
}
