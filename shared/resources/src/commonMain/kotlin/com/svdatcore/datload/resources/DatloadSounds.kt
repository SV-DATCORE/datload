package com.svdatcore.datload.resources

object DatloadSounds {
    private const val SOUNDS_DIRECTORY = "com/svdatcore/datload/resources/sounds/"

    /** @return a WAV file */
    fun read(name: String): ByteArray = ResourceUtil.readResourceAsByteArray("$SOUNDS_DIRECTORY$name.wav")
}
