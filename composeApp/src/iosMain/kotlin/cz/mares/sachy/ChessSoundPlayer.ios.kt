@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)

package cz.mares.sachy

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.cinterop.allocArrayOf
import kotlinx.cinterop.memScoped
import platform.AVFAudio.AVAudioPlayer
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryAmbient
import platform.Foundation.NSData
import platform.Foundation.create

private class IosChessSoundPlayer : ChessSoundPlayer {
    private val players = HashMap<ChessSoundEffect, AVAudioPlayer>()
    private var sessionConfigured = false

    override fun play(effect: ChessSoundEffect) {
        try {
            if (!sessionConfigured) {
                sessionConfigured = true
                AVAudioSession.sharedInstance().setCategory(AVAudioSessionCategoryAmbient, error = null)
            }
            val player = players.getOrPut(effect) {
                val wavBytes = ChessWaveSynth.buildWavBytes(effect)
                if (wavBytes.isEmpty()) return
                val nsData = memScoped {
                    NSData.create(
                        bytes = allocArrayOf(wavBytes),
                        length = wavBytes.size.toULong()
                    )
                }
                val created = AVAudioPlayer(data = nsData, error = null)
                created.prepareToPlay()
                created
            }
            player.currentTime = 0.0
            player.play()
        } catch (_: Throwable) {
        }
    }
}

@Composable
actual fun rememberChessSoundPlayer(): ChessSoundPlayer {
    return remember { IosChessSoundPlayer() }
}
