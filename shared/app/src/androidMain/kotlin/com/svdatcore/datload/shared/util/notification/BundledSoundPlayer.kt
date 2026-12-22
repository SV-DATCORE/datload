package com.svdatcore.datload.shared.util.notification

import android.media.AudioAttributes
import android.media.MediaDataSource
import android.media.MediaPlayer
import java.util.concurrent.ConcurrentHashMap

/** Plays the sounds that come with the app, which are not among the ringtones of the phone. */
internal class BundledSoundPlayer(private val audioAttributes: AudioAttributes) {
    // Android stops a player that nothing holds
    private val playing = ConcurrentHashMap.newKeySet<MediaPlayer>()

    fun play(sound: AppSound) {
        val player = MediaPlayer()
        playing.add(player)
        runCatching {
            player.setAudioAttributes(audioAttributes)
            player.setDataSource(FileInMemory(sound.readFile()))
            player.setOnPreparedListener { it.start() }
            player.setOnCompletionListener(::release)
            player.setOnErrorListener { failed, _, _ ->
                release(failed)
                true
            }
            player.prepareAsync()
        }.onFailure {
            release(player)
            it.printStackTrace()
        }
    }

    private fun release(player: MediaPlayer) {
        playing.remove(player)
        player.release()
    }
}

private class FileInMemory(private val content: ByteArray) : MediaDataSource() {
    override fun getSize(): Long = content.size.toLong()

    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (position >= content.size) return END_OF_FILE
        val start = position.toInt()
        val count = minOf(size, content.size - start)
        content.copyInto(buffer, offset, start, start + count)
        return count
    }

    override fun close() = Unit

    private companion object {
        const val END_OF_FILE = -1
    }
}
