package com.otium.audio.data.model

import java.nio.charset.Charset

/**
 * Recovers ID3 metadata strings that were stored or scanned with mis-decoded UTF-8 bytes
 * (e.g. UTF-8 Turkish/Arabic/European characters decoded as GBK or Windows-1252).
 */
object EncodingSanitizer {

    private val CANDIDATE_CHARSETS: List<Charset> by lazy {
        listOfNotNull(
            runCatching { Charset.forName("GBK") }.getOrNull(),
            runCatching { Charset.forName("windows-1252") }.getOrNull(),
            Charsets.ISO_8859_1
        )
    }

    fun sanitize(raw: String): String {
        if (raw.isBlank()) return raw
        val hasAsciiLetters = raw.any { it in 'a'..'z' || it in 'A'..'Z' }
        val hasSuspiciousCjk = raw.any { ch -> ch.code in 0x4E00..0x9FFF }
        val hasLatin1Mojibake = raw.contains('Ã') || raw.contains('Å') || raw.contains('Ä') ||
            raw.contains('Ø') || raw.contains('Ù')

        if (!(hasAsciiLetters && hasSuspiciousCjk) && !hasLatin1Mojibake) {
            return raw
        }

        val originalCjkCount = raw.count { it.code in 0x4E00..0x9FFF }

        for (charset in CANDIDATE_CHARSETS) {
            val recovered = runCatching {
                val bytes = raw.toByteArray(charset)
                val decoded = String(bytes, Charsets.UTF_8)
                if (decoded.contains('\uFFFD')) null else decoded
            }.getOrNull() ?: continue

            val newCjkCount = recovered.count { it.code in 0x4E00..0x9FFF }
            val reencoded = runCatching { String(recovered.toByteArray(Charsets.UTF_8), charset) }.getOrNull()
            if (reencoded == raw && newCjkCount <= originalCjkCount && recovered != raw) {
                return recovered
            }
        }
        return raw
    }
}
