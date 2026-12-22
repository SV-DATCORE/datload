package com.svdatcore.datload.shared.util.notification


import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.RingtoneManager
import android.net.Uri
import androidx.core.content.getSystemService
import androidx.core.net.toUri
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject


actual fun platformNotificationSound(): INotificationSound = AndroidNotificationSound

internal object AndroidNotificationSound : BaseNotificationSound(), KoinComponent {
    private val context: Context by inject()
    private val notificationSoundSettings: INotificationSettingsStorage by inject()
    private val audioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()
    private val bundledSounds = BundledSoundPlayer(audioAttributes)

    override fun getNotificationSoundSettingsStorage(): INotificationSettingsStorage {
        return notificationSoundSettings
    }

    override fun preview(sound: AppSound, audioSource: String) {
        // the ringtone of the user can be gone, or no longer allowed
        val isPlaying = runCatching { playRingtone(audioSource) }
            .onFailure { it.printStackTrace() }
            .getOrDefault(false)
        if (!isPlaying) {
            bundledSounds.play(sound)
        }
    }

    private fun playRingtone(audioSource: String): Boolean {
        val uri = getAudioSourceUri(audioSource) ?: return false
        val ringtone = RingtoneManager.getRingtone(context, uri) ?: return false
        ringtone.audioAttributes = audioAttributes
        ringtone.play()
        return true
    }

    override fun shouldPlay(): Boolean {
        if (!super.shouldPlay()) {
            return false
        }
        if (isInDNDMode(context)) {
            return false
        }
        if (isInSilentMode(context)) {
            return false
        }
        return true
    }

    private fun getAudioSourceUri(audioSource: String): Uri? {
        if (audioSource.isBlank()) {
            return null
        }
        return runCatching {
            audioSource.toUri()
        }.getOrNull()
    }


    private fun isInDNDMode(context: Context): Boolean {
        val notificationManager = context.getSystemService<NotificationManager>() ?: return false
        return notificationManager.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
    }

    private fun isInSilentMode(context: Context): Boolean {
        val audioManager = context.getSystemService<AudioManager>() ?: return false
        val volume = audioManager.getStreamVolume(AudioManager.STREAM_NOTIFICATION)
        return audioManager.ringerMode != AudioManager.RINGER_MODE_NORMAL || volume == 0
    }
}
