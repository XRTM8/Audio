package com.otium.audio.data.io

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.nio.charset.Charset

/**
 * Bounded stream/file text readers to prevent OOM when loading untrusted
 * user-picked documents, adjacent LRC files, or network payloads.
 */
object BoundedTextReader {

    const val MAX_LYRICS_BYTES = 512 * 1024          // 512 KB
    const val MAX_AUTOEQ_BYTES = 512 * 1024          // 512 KB
    const val MAX_CHECKSUM_BYTES = 128 * 1024        // 128 KB
    const val MAX_API_JSON_BYTES = 1024 * 1024       // 1 MB
    const val MAX_BACKUP_BYTES = 10 * 1024 * 1024    // 10 MB

    fun readStream(
        input: InputStream,
        maxBytes: Int,
        charset: Charset = Charsets.UTF_8
    ): String? {
        val out = ByteArrayOutputStream(minOf(maxBytes, 8 * 1024))
        val buf = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            total += n
            if (total > maxBytes) return null
            out.write(buf, 0, n)
        }
        return String(out.toByteArray(), charset)
    }

    fun readFile(file: File, maxBytes: Int, charset: Charset = Charsets.UTF_8): String? {
        if (!file.isFile || file.length() <= 0L || file.length() > maxBytes.toLong()) {
            return null
        }
        return file.inputStream().use { readStream(it, maxBytes, charset) }
    }
}
