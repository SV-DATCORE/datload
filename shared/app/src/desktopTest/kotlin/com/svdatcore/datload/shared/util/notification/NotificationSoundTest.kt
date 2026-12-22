package com.svdatcore.datload.shared.util.notification

import com.svdatcore.datload.shared.ui.widget.NotificationType
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.MutableStateFlow
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import kotlin.math.abs
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

private class FakeSettings : INotificationSettingsStorage {
    override val notificationSound = MutableStateFlow(true)
    override val generalNotificationSound = MutableStateFlow("")
    override val errorNotificationSound = MutableStateFlow("")
    override val successNotificationSound = MutableStateFlow("")
    override val addedNotificationSound = MutableStateFlow("")
    override val popupNotificationSound = MutableStateFlow("")
}

private class RecordedSounds(
    private val settings: INotificationSettingsStorage,
    clock: TestTimeSource,
) : BaseNotificationSound(clock) {
    val played = mutableListOf<Pair<AppSound, String>>()

    override fun getNotificationSoundSettingsStorage() = settings

    override fun preview(sound: AppSound, audioSource: String) {
        played.add(sound to audioSource)
    }
}

class NotificationSoundTest : FunSpec({
    val settings = FakeSettings()
    val clock = TestTimeSource()

    test("each kind of message has its sound") {
        AppSound.of(NotificationType.Success) shouldBe AppSound.Finished
        AppSound.of(NotificationType.Error) shouldBe AppSound.Error
        AppSound.of(NotificationType.Warning) shouldBe AppSound.Notice
        AppSound.of(NotificationType.Info) shouldBe AppSound.Notice
    }

    test("plays the file chosen for this sound, and only for this one") {
        val chosen = FakeSettings().apply { addedNotificationSound.value = "C:/mine.wav" }
        val sounds = RecordedSounds(chosen, clock)
        AppSound.entries.forEach(sounds::play)

        sounds.played shouldContainExactly AppSound.entries.map {
            it to if (it == AppSound.Added) "C:/mine.wav" else INotificationSound.DEFAULT_VALUE
        }
    }

    test("stays quiet when the sounds are off") {
        val off = FakeSettings().apply { notificationSound.value = false }
        val sounds = RecordedSounds(off, clock)
        AppSound.entries.forEach(sounds::play)

        sounds.played.shouldBeEmpty()
    }

    test("files added together are heard once, even when adding them takes long") {
        val sounds = RecordedSounds(settings, clock)
        repeat(50) {
            sounds.play(AppSound.Added)
            clock += 100.milliseconds
        }
        sounds.played.size shouldBe 1

        clock += 1.seconds
        sounds.play(AppSound.Added)
        sounds.played.size shouldBe 2
    }

    test("a small file that finishes right after it was added has both sounds") {
        val sounds = RecordedSounds(settings, clock)
        sounds.play(AppSound.Added)
        clock += 50.milliseconds
        sounds.play(AppSound.Finished)

        sounds.played.map { it.first } shouldContainExactly listOf(AppSound.Added, AppSound.Finished)
    }

    AppSound.entries.forEach { sound ->
        test("the file of $sound can be played, is short, and starts and ends without a click") {
            AudioSystem.getAudioInputStream(sound.readFile().inputStream()).use { audio ->
                audio.format.encoding shouldBe AudioFormat.Encoding.PCM_SIGNED
                audio.format.sampleSizeInBits shouldBe 16
                audio.format.channels shouldBe 1
                val bytes = audio.readAllBytes()
                val samples = bytes.indices.step(2)
                    .map { (bytes[it + 1].toInt() shl 8) or (bytes[it].toInt() and 0xFF) }

                val seconds = samples.size / audio.format.sampleRate
                withClue("$seconds s") { (seconds in 0.2f..1.5f).shouldBeTrue() }
                val loudest = samples.maxOf(::abs)
                withClue("loudest: $loudest") { (loudest in 4_000..16_000).shouldBeTrue() }
                withClue("ends") { (abs(samples.first()) < 10 && abs(samples.last()) < 10).shouldBeTrue() }
            }
        }
    }
})
