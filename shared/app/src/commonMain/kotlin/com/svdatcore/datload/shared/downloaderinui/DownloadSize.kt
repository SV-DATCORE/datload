package com.svdatcore.datload.shared.downloaderinui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.svdatcore.datload.shared.util.LocalSizeUnit
import com.svdatcore.datload.shared.util.convertDurationToHumanReadable
import com.svdatcore.datload.shared.util.convertPositiveSizeToHumanReadable
import com.svdatcore.core.util.compose.StringSource
import com.svdatcore.core.util.datasize.ConvertSizeConfig

sealed class DownloadSize : Comparable<DownloadSize> {
    abstract fun comparePriority(): Int
    abstract fun plus(other: DownloadSize): DownloadSize

    data class Bytes(
        val bytes: Long,
    ) : DownloadSize() {
        fun asStringSource(
            sizeUnit: ConvertSizeConfig
        ): StringSource {
            return convertPositiveSizeToHumanReadable(bytes, sizeUnit)
        }

        override fun comparePriority() = 2
        override fun plus(other: DownloadSize): DownloadSize {
            return if (other !is Bytes || other.bytes == 0L) {
                this
            } else {
                Bytes(bytes + other.bytes)
            }
        }

        override fun compareTo(other: DownloadSize): Int {
            if (other is Bytes) {
                return bytes.compareTo(other.bytes)
            }
            return super.compareTo(other)
        }

        companion object {
            val Zero = Bytes(0)
        }
    }

    data class Duration(val duration: Double) : DownloadSize() {
        fun asStringSource(): StringSource {
            return convertDurationToHumanReadable(duration)
        }

        override fun comparePriority() = 1
        override fun plus(other: DownloadSize): DownloadSize {
            return if (other !is Duration || other.duration == 0.0) {
                this
            } else {
                Duration(duration + other.duration)
            }
        }

        override fun compareTo(other: DownloadSize): Int {
            if (other is Duration) {
                return duration.compareTo(other.duration)
            }
            return super.compareTo(other)
        }

        companion object {
            val Zero = Duration(0.0)
        }
    }

    override fun compareTo(other: DownloadSize): Int {
        return comparePriority().compareTo(other.comparePriority())
    }
}

/**
 * One total for each kind of size, a duration can't be added to a number of bytes.
 */
fun List<DownloadSize>.totals(): List<DownloadSize> {
    return groupBy { it::class }.values.map { it.reduce { acc, item -> acc.plus(item) } }
}

@Composable
fun DownloadSize.rememberString(): String {
    return when (this) {
        is DownloadSize.Bytes -> {
            val sizeUnit = LocalSizeUnit.current
            remember(this, sizeUnit) {
                asStringSource(sizeUnit)
            }
        }

        is DownloadSize.Duration -> {
            remember(this) {
                asStringSource()
            }
        }
    }.rememberString()
}
