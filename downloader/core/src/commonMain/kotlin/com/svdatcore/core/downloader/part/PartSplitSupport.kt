package com.svdatcore.core.downloader.part

import kotlin.math.min

class PartSplitSupport(
    val part: RangedPart,
    private val partEndLock: Any = Any(),
) {
    //initial remainingSafe will be 0
    @Volatile
    var safeZone = part.current - 1

    //pure
    fun remainingSafe(): Long {
        // +1 is because of end inclusive
        return (safeZone + 1 - part.current).coerceAtLeast(0)
    }

    fun howMuchCanRead(
        expandToBufferSize: Long? = null,
        tryToExtendSafeZone: Boolean = expandToBufferSize != null,
    ): Long {
        val defaultRemaining = remainingSafe()
        if (tryToExtendSafeZone) {
            if (expandToBufferSize != null) {
                if (defaultRemaining < expandToBufferSize) {
                    if (extendSafeZone()) {
                        return remainingSafe()
                    }
                }
            } else if (defaultRemaining == 0L) {
                if (extendSafeZone()) {
                    return remainingSafe()
                }
            }
        }
        return defaultRemaining
    }

    fun extendSafeZone(): Boolean {
        synchronized(partEndLock) {
            //remaining
            val remaining = part.remainingLength ?: Long.MAX_VALUE
            if (remaining == 0L) {
                return false
            }
            val oldSafeZone = safeZone
            val newSafeZone = (oldSafeZone + min(remaining, SAFE_ZONE_SIZE))
                .coerceAtMost(part.to ?: Long.MAX_VALUE)

            if (oldSafeZone == newSafeZone) {
                return false
            }
            safeZone = newSafeZone
//            require(safeZone<=part.to)
            return true
        }
    }

    /** what the current connection has not reserved yet */
    fun shareableBytes(): Long {
        val to = part.to ?: return 0
        return (to - safeZone).coerceAtLeast(0)
    }

    /**
     * @param keptShare the share of [shareableBytes] which stays in this part, from 0 to 1
     * @return null when the new part would be smaller than [minNewPartSize], or when nothing would stay in this one
     */
    fun splitPart(
        keptShare: Double,
        minNewPartSize: Long,
    ): RangedPart? {
        synchronized(partEndLock) {
            val to = part.to ?: return null
            val shareableBytes = shareableBytes()
            val newPartSize = shareableBytes - (shareableBytes * keptShare).toLong()
            if (newPartSize < minNewPartSize.coerceAtLeast(1)) {
                return null
            }
            val newFrom = to - newPartSize + 1
            // a part is known by its beginning: a connection which has reserved nothing yet must keep it
            if (newFrom <= part.current) {
                return null
            }
            val newPart = RangedPart(
                from = newFrom,
                to = to,
            )
            part.to = newPart.from - 1
            return newPart
        }
    }

    override fun toString(): String {
        return "PartSplitSupport(part=$part, safeZone=$safeZone, remainingSafe=${remainingSafe()}"
    }

    companion object {
        // a connection can't share what it has reserved: on a slow one, a big reserve delays the end of the download
        const val SAFE_ZONE_SIZE: Long = 4 * 8192
    }
}
