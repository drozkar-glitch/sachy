package cz.mares.sachy

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private class AndroidChessSoundPlayer : ChessSoundPlayer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pcmCache = HashMap<ChessSoundEffect, ShortArray>()

    override fun play(effect: ChessSoundEffect) {
        val samples = synchronized(pcmCache) {
            pcmCache.getOrPut(effect) { ChessWaveSynth.buildPcm16Mono(effect) }
        }
        scope.launch {
            var track: AudioTrack? = null
            try {
                val byteLen = samples.size * 2
                track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(ChessWaveSynth.SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(byteLen.coerceAtLeast(1024))
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                track.write(samples, 0, samples.size)
                track.play()
                val durationMs = (samples.size * 1000L) / ChessWaveSynth.SAMPLE_RATE.toLong()
                delay(durationMs + 120L)
            } catch (_: Throwable) {
            } finally {
                try {
                    track?.release()
                } catch (_: Throwable) {
                }
            }
        }
    }

    fun dispose() {
        scope.cancel()
    }
}

@Composable
actual fun rememberChessSoundPlayer(): ChessSoundPlayer {
    val player = remember { AndroidChessSoundPlayer() }
    DisposableEffect(player) {
        onDispose { player.dispose() }
    }
    return player
}
