@file:OptIn(ExperimentalUnsignedTypes::class)
@file:Suppress("unused", "MemberVisibilityCanBePrivate")

package com.svdatcore.datload.shared.util


abstract class Ip {
    abstract val intIp: UInt
    abstract val byteIp: UByteArray

    override fun toString(): String {
        return byteIp.map { it }.joinToString(".")
    }

    override fun equals(other: Any?): Boolean {
        if (other === this) return true
        if (other is Ip) {
            return other.intIp == intIp
        }
        return false
    }

    override fun hashCode(): Int {
        return intIp.hashCode()
    }
}

@JvmName("ByteIpFromByteArrayVararg")
fun ByteIp(ip: ByteArray): ByteIp {
    return ByteIp(
        ip.map { it.toUByte() }.toUByteArray()
    )
}

@JvmName("ByteIpFromByteVararg")
fun ByteIp(vararg ip: Byte): ByteIp {
    return ByteIp(ip)
}

@JvmName("ByteIpFromUByteVararg")
fun ByteIp(vararg ip: UByte): ByteIp {
    return ByteIp(ip)
}

@JvmName("ByteIpFromIntVararg")
fun ByteIp(vararg ip: Int): ByteIp {
    return ByteIp(
        ip.map {
            it.toUByte()
        }.toUByteArray()
    )
}

class ByteIp(
    ip: UByteArray
) : Ip() {
    init {
        require(ip.size == 4)
    }

    override val intIp: UInt by lazy {
        ip.foldIndexed(0u) { index, acc, byte ->
            val int = byte.toUInt()
            val bitCount = ((3 - index) * 8)
            val shifted = int shl bitCount
            acc.or(shifted)
        }
    }
    override val byteIp by lazy { ip }
}
