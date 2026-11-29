package cz.mares.sachy

import androidx.compose.runtime.Composable
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

enum class ChessSoundEffect {
    MOVE,
    CAPTURE,
    CASTLE,
    CHECK,
    GAME_OVER,
    ILLEGAL
}

interface ChessSoundPlayer {
    fun play(effect: ChessSoundEffect)
}

@Composable
expect fun rememberChessSoundPlayer(): ChessSoundPlayer

object ChessWaveSynth {
    const val SAMPLE_RATE = 22050

    fun buildPcm16Mono(effect: ChessSoundEffect): ShortArray {
        return when (effect) {
            ChessSoundEffect.MOVE -> synthToneSequence(
                segments = listOf(ToneSeg(freqHz = 215.0, endFreqHz = 135.0, durationMs = 58, decay = 38.0, gain = 0.65))
            )
            ChessSoundEffect.CAPTURE -> synthToneSequence(
                segments = listOf(
                    ToneSeg(freqHz = 360.0, endFreqHz = 165.0, durationMs = 42, decay = 42.0, gain = 0.75),
                    ToneSeg(freqHz = 240.0, endFreqHz = 120.0, durationMs = 55, decay = 34.0, gain = 0.68)
                )
            )
            ChessSoundEffect.CASTLE -> synthToneSequence(
                segments = listOf(
                    ToneSeg(freqHz = 210.0, endFreqHz = 140.0, durationMs = 50, decay = 36.0, gain = 0.60),
                    ToneSeg(freqHz = 265.0, endFreqHz = 175.0, durationMs = 60, decay = 34.0, gain = 0.65)
                )
            )
            ChessSoundEffect.CHECK -> synthToneSequence(
                segments = listOf(
                    ToneSeg(freqHz = 587.3, endFreqHz = 587.3, durationMs = 75, decay = 18.0, gain = 0.55),
                    ToneSeg(freqHz = 880.0, endFreqHz = 880.0, durationMs = 125, decay = 14.0, gain = 0.60)
                )
            )
            ChessSoundEffect.GAME_OVER -> synthToneSequence(
                segments = listOf(
                    ToneSeg(freqHz = 523.25, endFreqHz = 523.25, durationMs = 95, decay = 14.0, gain = 0.52),
                    ToneSeg(freqHz = 659.25, endFreqHz = 659.25, durationMs = 95, decay = 14.0, gain = 0.54),
                    ToneSeg(freqHz = 783.99, endFreqHz = 783.99, durationMs = 185, decay = 9.0, gain = 0.58)
                )
            )
            ChessSoundEffect.ILLEGAL -> synthToneSequence(
                segments = listOf(
                    ToneSeg(freqHz = 155.0, endFreqHz = 125.0, durationMs = 95, decay = 20.0, gain = 0.50)
                )
            )
        }
    }

    fun buildWavBytes(effect: ChessSoundEffect): ByteArray {
        val pcm = buildPcm16Mono(effect)
        val dataSize = pcm.size * 2
        val totalSize = 44 + dataSize
        val out = ByteArray(totalSize)

        fun writeAscii(offset: Int, text: String) {
            for (i in text.indices) {
                out[offset + i] = text[i].code.toByte()
            }
        }

        fun writeInt32LE(offset: Int, value: Int) {
            out[offset] = (value and 0xFF).toByte()
            out[offset + 1] = ((value ushr 8) and 0xFF).toByte()
            out[offset + 2] = ((value ushr 16) and 0xFF).toByte()
            out[offset + 3] = ((value ushr 24) and 0xFF).toByte()
        }

        fun writeInt16LE(offset: Int, value: Int) {
            out[offset] = (value and 0xFF).toByte()
            out[offset + 1] = ((value ushr 8) and 0xFF).toByte()
        }

        writeAscii(0, "RIFF")
        writeInt32LE(4, totalSize - 8)
        writeAscii(8, "WAVE")
        writeAscii(12, "fmt ")
        writeInt32LE(16, 16)
        writeInt16LE(20, 1)
        writeInt16LE(22, 1)
        writeInt32LE(24, SAMPLE_RATE)
        writeInt32LE(28, SAMPLE_RATE * 2)
        writeInt16LE(32, 2)
        writeInt16LE(34, 16)
        writeAscii(36, "data")
        writeInt32LE(40, dataSize)

        var pos = 44
        for (sample in pcm) {
            val v = sample.toInt()
            out[pos] = (v and 0xFF).toByte()
            out[pos + 1] = ((v ushr 8) and 0xFF).toByte()
            pos += 2
        }
        return out
    }

    private data class ToneSeg(
        val freqHz: Double,
        val endFreqHz: Double,
        val durationMs: Int,
        val decay: Double,
        val gain: Double
    )

    private fun synthToneSequence(segments: List<ToneSeg>): ShortArray {
        val totalSamples = segments.sumOf { (SAMPLE_RATE * it.durationMs) / 1000 }.coerceAtLeast(1)
        val buffer = ShortArray(totalSamples)
        var cursor = 0

        for (seg in segments) {
            val count = (SAMPLE_RATE * seg.durationMs) / 1000
            var phase = 0.0
            for (i in 0 until count) {
                if (cursor >= buffer.size) break
                val t = i.toDouble() / SAMPLE_RATE.toDouble()
                val progress = i.toDouble() / count.coerceAtLeast(1).toDouble()
                val instFreq = seg.freqHz + (seg.endFreqHz - seg.freqHz) * progress
                phase += (2.0 * PI * instFreq) / SAMPLE_RATE.toDouble()
                val env = exp(-seg.decay * t) * (if (i < 24) i / 24.0 else 1.0)
                val harmonic = sin(phase) * 0.8 + sin(phase * 2.0) * 0.2
                val raw = (harmonic * env * seg.gain * 32000.0).toInt().coerceIn(-32767, 32767)
                buffer[cursor++] = raw.toShort()
            }
        }
        return buffer
    }
}
