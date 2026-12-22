package com.svdatcore.datload.shared.util.zip

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset

/** @property path with `/` between the folders, a folder ends with it */
data class ZipItem(
    val path: String,
    val size: Long,
    val packedSize: Long,
    val isEncrypted: Boolean,
) {
    val isFolder: Boolean get() = path.endsWith('/')
}

/** Where the list of the files is, at the end of a ZIP file. */
internal data class ZipDirectoryPlace(val start: Long, val size: Long)

/** Reads the parts of a ZIP file that describe its content, the files themselves are not needed. */
internal object ZipDirectory {
    /** the end record, its comment, and the ZIP64 records which are just before */
    const val MAX_END_SIZE = 22 + 0xFFFF + 20 + 56

    private const val END_SIGNATURE = 0x06054b50
    private const val END_SIZE = 22
    private const val ZIP64_LOCATOR_SIGNATURE = 0x07064b50
    private const val ZIP64_LOCATOR_SIZE = 20
    private const val ZIP64_END_SIGNATURE = 0x06064b50
    private const val ZIP64_END_SIZE = 56
    private const val ITEM_SIGNATURE = 0x02014b50
    private const val ITEM_SIZE = 46
    private const val SIGNATURE_OF_DIRECTORY = 0x05054b50
    private const val ZIP64_EXTRA = 1
    private const val ENCRYPTED_FLAG = 1
    private const val UTF8_FLAG = 1 shl 11
    private const val UINT_MAX = 0xFFFFFFFFL
    private const val USHORT_MAX = 0xFFFF

    /**
     * @param tail the last bytes of the file, [MAX_END_SIZE] of them or the whole file
     * @return null when it is not a ZIP file
     */
    fun find(tail: ByteArray, fileSize: Long): ZipDirectoryPlace? {
        val data = tail.littleEndian()
        val tailStart = fileSize - tail.size
        val end = (tail.size - END_SIZE downTo 0).firstOrNull { position ->
            data.getInt(position) == END_SIGNATURE &&
                    position + END_SIZE + data.uShort(position + 20) == tail.size
        } ?: return null
        val size = data.uInt(end + 12)
        val isZip64 = size == UINT_MAX || data.uInt(end + 16) == UINT_MAX || data.uShort(end + 10) == USHORT_MAX
        val zip64End = if (isZip64) findZip64End(data, end) else null
        // counted from the end: a program can be put before the files, the written position is then wrong
        val (directoryEnd, directorySize) = when (zip64End) {
            null -> end to size
            else -> zip64End to data.getLong(zip64End + 40)
        }
        val start = tailStart + directoryEnd - directorySize
        return ZipDirectoryPlace(start, directorySize).takeIf { directorySize >= 0 && start >= 0 }
    }

    private fun findZip64End(data: ByteBuffer, end: Int): Int? {
        val locator = end - ZIP64_LOCATOR_SIZE
        val zip64End = locator - ZIP64_END_SIZE
        return zip64End.takeIf {
            it >= 0 && data.getInt(locator) == ZIP64_LOCATOR_SIGNATURE && data.getInt(it) == ZIP64_END_SIGNATURE
        }
    }

    /** @return null when it is damaged */
    fun read(directory: ByteArray): List<ZipItem>? {
        val data = directory.littleEndian()
        val items = mutableListOf<ZipItem>()
        var position = 0
        while (position + ITEM_SIZE <= directory.size && data.getInt(position) == ITEM_SIGNATURE) {
            val nameSize = data.uShort(position + 28)
            val extraStart = position + ITEM_SIZE + nameSize
            val extraEnd = extraStart + data.uShort(position + 30)
            val next = extraEnd + data.uShort(position + 32)
            if (next > directory.size) return null
            items += readItem(data, position, nameSize, extraStart, extraEnd)
            position = next
        }
        val isComplete = position == directory.size ||
                position + 4 <= directory.size && data.getInt(position) == SIGNATURE_OF_DIRECTORY
        return items.takeIf { isComplete }
    }

    private fun readItem(data: ByteBuffer, position: Int, nameSize: Int, extraStart: Int, extraEnd: Int): ZipItem {
        val flags = data.uShort(position + 8)
        val packedSize = data.uInt(position + 20)
        val size = data.uInt(position + 24)
        val bigSizes = zip64Values(data, extraStart, extraEnd).iterator()
        fun real(value: Long) = if (value == UINT_MAX && bigSizes.hasNext()) bigSizes.next() else value
        // the order of the ZIP64 values: the size, then the packed one
        val realSize = real(size)
        val realPackedSize = real(packedSize)
        val name = data.array().copyOfRange(position + ITEM_SIZE, position + ITEM_SIZE + nameSize)
        return ZipItem(
            path = decodeName(name, isUtf8 = flags and UTF8_FLAG != 0).replace('\\', '/'),
            size = realSize.coerceAtLeast(0),
            packedSize = realPackedSize.coerceAtLeast(0),
            isEncrypted = flags and ENCRYPTED_FLAG != 0,
        )
    }

    private fun zip64Values(data: ByteBuffer, start: Int, end: Int): List<Long> {
        var position = start
        while (position + 4 <= end) {
            val valueStart = position + 4
            val valueEnd = valueStart + data.uShort(position + 2)
            if (valueEnd > end) break
            if (data.uShort(position) == ZIP64_EXTRA) {
                return (valueStart..valueEnd - 8 step 8).map(data::getLong)
            }
            position = valueEnd
        }
        return emptyList()
    }

    /** Many programs write UTF-8 names without saying it, the others use the old DOS letters. */
    private fun decodeName(name: ByteArray, isUtf8: Boolean): String {
        if (isUtf8) return name.decodeToString()
        return try {
            name.decodeToString(throwOnInvalidSequence = true)
        } catch (_: CharacterCodingException) {
            String(name, dosCharset)
        }
    }

    private val dosCharset: Charset by lazy {
        // not every Java or Android system has it
        runCatching { Charset.forName("IBM437") }.getOrDefault(Charsets.ISO_8859_1)
    }

    private fun ByteArray.littleEndian() = ByteBuffer.wrap(this).order(ByteOrder.LITTLE_ENDIAN)
    private fun ByteBuffer.uShort(position: Int) = getShort(position).toInt() and USHORT_MAX
    private fun ByteBuffer.uInt(position: Int) = getInt(position).toLong() and UINT_MAX
}
