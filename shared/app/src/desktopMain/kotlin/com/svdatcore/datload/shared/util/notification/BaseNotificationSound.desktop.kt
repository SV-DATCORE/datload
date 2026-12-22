package com.svdatcore.datload.shared.util.notification

import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.awt.Toolkit
import java.io.File
import java.util.concurrent.Executors
import javax.sound.sampled.AudioInputStream
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.LineEvent
import kotlin.concurrent.thread

actual fun platformNotificationSound(): INotificationSound = DesktopNotificationSound

/** A small file finishes right after it was added: the second sound lets the first one be heard. */
private const val GAP_BETWEEN_SOUNDS_MS = 350L

internal object DesktopNotificationSound : BaseNotificationSound(), KoinComponent {
    private val notificationSoundSettings: INotificationSettingsStorage by inject()

    // waking up the sound card can take a while: the windows must not wait for it
    private val player = Executors.newSingleThreadExecutor {
        thread(start = false, isDaemon = true, name = "sounds") { it.run() }
    }

    override fun getNotificationSoundSettingsStorage(): INotificationSettingsStorage {
        return notificationSoundSettings
    }

    override fun preview(sound: AppSound, audioSource: String) {
        player.execute {
            // the file of the user can be gone, or in a format that Java can't read
            val isPlaying = (audioSource.isNotBlank() && tryToPlay { AudioSystem.getAudioInputStream(File(audioSource)) })
                    || tryToPlay { AudioSystem.getAudioInputStream(sound.readFile().inputStream()) }
            if (!isPlaying) {
                runCatching { Toolkit.getDefaultToolkit().beep() }
            }
            Thread.sleep(GAP_BETWEEN_SOUNDS_MS)
        }
    }

    private fun tryToPlay(open: () -> AudioInputStream): Boolean {
        return runCatching { open().use(::start) }
            .onFailure { println("Can't play the sound: ${it.message}") }
            .isSuccess
    }

    private fun start(audioStream: AudioInputStream) {
        val clip = AudioSystem.getClip()
        runCatching {
            clip.open(audioStream)
            clip.addLineListener { event ->
                if (event.type == LineEvent.Type.STOP) {
                    clip.close()
                }
            }
            clip.start()
        }.onFailure {
            clip.close()
            throw it
        }
    }
}
