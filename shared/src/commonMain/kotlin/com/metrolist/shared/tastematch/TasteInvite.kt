package com.metrolist.shared.tastematch

import kotlin.io.encoding.Base64

private const val PREFIX = "LANFY"
private const val VERSION = 1
private const val ID_BYTES = 8
private const val MAX_NAME_BYTES = 40
private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
private val CODE = Regex("$PREFIX([$ALPHABET]{40,})")

/** YouTube IDs hold 64 bits in eleven characters. */
private val videoId = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)

/**
 * A name and the songs of someone's taste, as a text that survives any messenger. The code only has capital letters and
 * digits, because WhatsApp turns the "_" and "-" of video IDs into formatting.
 */
data class TasteInvite(
    val name: String,
    val songIds: List<String>,
) {
    fun encode(): String {
        val nameBytes = shortName(name).encodeToByteArray()
        val ids = songIds.mapNotNull(::idBytes).take(MAX_SONGS)
        var bytes = byteArrayOf(VERSION.toByte(), nameBytes.size.toByte()) + nameBytes + ids.size.toByte()
        ids.forEach { bytes += it }
        val sum = checksum(bytes)
        return PREFIX + toBase32(bytes + (sum shr 8).toByte() + sum.toByte())
    }

    companion object {
        const val MAX_SONGS = 40

        /** Finds the invite in [text], which can be a whole message. Returns null for a missing, cut or unknown one. */
        fun find(text: String): TasteInvite? = CODE.findAll(text).firstNotNullOfOrNull { decode(fromBase32(it.groupValues[1])) }

        private fun decode(bytes: ByteArray): TasteInvite? {
            if (bytes.size < 5 || bytes[0].toInt() != VERSION) return null
            val nameEnd = 2 + bytes[1]
            if (nameEnd !in 2 until bytes.size) return null
            // A damaged invite can hold any count, and bytes above 127 are negative.
            val count = bytes[nameEnd].toInt() and 0xff
            val idsEnd = nameEnd + 1 + count * ID_BYTES
            if (idsEnd + 2 > bytes.size) return null
            val sum = (bytes[idsEnd].toInt() and 0xff shl 8) or (bytes[idsEnd + 1].toInt() and 0xff)
            if (sum != checksum(bytes.copyOf(idsEnd))) return null
            return TasteInvite(
                name = bytes.decodeToString(2, nameEnd),
                songIds =
                    List(count) { index ->
                        val start = nameEnd + 1 + index * ID_BYTES
                        videoId.encode(bytes, start, start + ID_BYTES)
                    },
            )
        }

        fun isShareable(songId: String): Boolean = idBytes(songId) != null

        private fun idBytes(songId: String): ByteArray? =
            try {
                videoId.decode(songId).takeIf { songId.length == 11 && it.size == ID_BYTES }
            } catch (_: IllegalArgumentException) {
                null
            }

        private fun shortName(name: String): String {
            var short = name.trim()
            while (short.encodeToByteArray().size > MAX_NAME_BYTES) short = short.dropLast(1)
            return short
        }

        /** Fletcher-16. It notices when a messenger or a finger cut the code. */
        private fun checksum(bytes: ByteArray): Int {
            var low = 0
            var high = 0
            for (byte in bytes) {
                low = (low + (byte.toInt() and 0xff)) % 255
                high = (high + low) % 255
            }
            return high shl 8 or low
        }

        private fun toBase32(bytes: ByteArray): String =
            buildString {
                var buffer = 0
                var bits = 0
                for (byte in bytes) {
                    buffer = buffer shl 8 or (byte.toInt() and 0xff)
                    bits += 8
                    while (bits >= 5) {
                        bits -= 5
                        append(ALPHABET[buffer shr bits and 31])
                    }
                    buffer = buffer and ((1 shl bits) - 1)
                }
                if (bits > 0) append(ALPHABET[buffer shl (5 - bits) and 31])
            }

        private fun fromBase32(text: String): ByteArray {
            val bytes = ByteArray(text.length * 5 / 8)
            var buffer = 0
            var bits = 0
            var index = 0
            for (char in text) {
                buffer = buffer shl 5 or ALPHABET.indexOf(char)
                bits += 5
                if (bits >= 8) {
                    bits -= 8
                    bytes[index++] = (buffer shr bits).toByte()
                }
                buffer = buffer and ((1 shl bits) - 1)
            }
            return bytes
        }
    }
}
