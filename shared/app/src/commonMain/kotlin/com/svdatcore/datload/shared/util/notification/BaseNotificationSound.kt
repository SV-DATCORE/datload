package com.svdatcore.datload.shared.util.notification

import com.svdatcore.datload.shared.ui.widget.NotificationType
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.ComparableTimeMark
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource


expect fun platformNotificationSound(): INotificationSound

interface INotificationSound {
    companion object {
        /** the sound of Datload */
        const val DEFAULT_VALUE = ""
    }

    /** Does nothing when the user turned the sounds off. */
    fun play(sound: AppSound)

    fun play(type: NotificationType) = play(AppSound.of(type))

    /**
     * Always plays, for the settings.
     * @param audioSource the file chosen by the user instead of [sound], or [DEFAULT_VALUE]
     */
    fun preview(sound: AppSound, audioSource: String)
}

internal abstract class BaseNotificationSound(
    private val timeSource: TimeSource.WithComparableMarks = TimeSource.Monotonic,
) : INotificationSound {
    private val lastRequests = ConcurrentHashMap<AppSound, ComparableTimeMark>()

    override fun play(sound: AppSound) {
        if (!shouldPlay() || isRepeated(sound)) return
        preview(sound, getAudioSource(sound))
    }

    protected abstract fun getNotificationSoundSettingsStorage(): INotificationSettingsStorage

    /**
     * check silent mode, DND etc...
     */
    protected open fun shouldPlay(): Boolean {
        return getNotificationSoundSettingsStorage().notificationSound.value
    }

    /** Fifty files added together are heard once. */
    private fun isRepeated(sound: AppSound): Boolean {
        val now = timeSource.markNow()
        val lastRequest = lastRequests.put(sound, now) ?: return false
        return now - lastRequest < BURST_GAP
    }

    private fun getAudioSource(sound: AppSound): String {
        val storage = getNotificationSoundSettingsStorage()
        return when (sound) {
            AppSound.Popup -> storage.popupNotificationSound
            AppSound.Added -> storage.addedNotificationSound
            AppSound.Finished -> storage.successNotificationSound
            AppSound.Error -> storage.errorNotificationSound
            AppSound.Notice -> storage.generalNotificationSound
        }.value
    }

    private companion object {
        val BURST_GAP = 1.seconds
    }
}
