package com.otium.audio.data.model

import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.charset.Charset

class EncodingSanitizerTest {

    @Test
    fun sanitize_recoversGbkAndLatin1MisdecodedUtf8() {
        val original = "Barış Manço - Aynalı Kemer"
        val gbkCorrupted = String(original.toByteArray(Charsets.UTF_8), Charset.forName("GBK"))
        assertEquals(original, EncodingSanitizer.sanitize(gbkCorrupted))

        val latin1Corrupted = String(original.toByteArray(Charsets.UTF_8), Charsets.ISO_8859_1)
        assertEquals(original, EncodingSanitizer.sanitize(latin1Corrupted))
    }

    @Test
    fun sanitize_preservesCleanArabicAndEnglish() {
        assertEquals("كاظم الساهر - أغازلك", EncodingSanitizer.sanitize("كاظم الساهر - أغازلك"))
        assertEquals("Barış Manço - Çıt Çıt Çedene", EncodingSanitizer.sanitize("Barış Manço - Çıt Çıt Çedene"))
    }
}
