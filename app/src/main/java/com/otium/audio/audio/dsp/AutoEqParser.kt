package com.otium.audio.audio.dsp

import kotlin.math.abs
import kotlin.math.ln

/**
 * Parses AutoEq ParametricEQ (.txt) profiles into Otium's 10-band graphic EQ gains.
 */
object AutoEqParser {

    val BAND_FREQUENCIES_HZ = floatArrayOf(
        31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f
    )

    private val FILTER_REGEX = Regex(
        pattern = """Filter\s+\d+:\s+ON\s+\S+\s+Fc\s+([\d.]+)\s+Hz\s+Gain\s+([+-]?[\d.]+)\s+dB""",
        option = RegexOption.IGNORE_CASE
    )

    fun parseTo10BandGains(rawText: String): FloatArray? {
        val filters = FILTER_REGEX.findAll(rawText).mapNotNull { match ->
            val fc = match.groupValues[1].toFloatOrNull() ?: return@mapNotNull null
            val gain = match.groupValues[2].toFloatOrNull() ?: return@mapNotNull null
            if (fc > 0f) fc to gain else null
        }.toList()

        if (filters.isEmpty()) return null

        val result = FloatArray(BAND_FREQUENCIES_HZ.size)
        for (i in BAND_FREQUENCIES_HZ.indices) {
            val bandLog = ln(BAND_FREQUENCIES_HZ[i])
            var weightedSum = 0f
            var weightTotal = 0f
            for ((fc, gain) in filters) {
                val distOctaves = abs(ln(fc) - bandLog) / ln(2f)
                if (distOctaves <= 1.5f) {
                    val weight = (1.5f - distOctaves).coerceAtLeast(0.05f)
                    weightedSum += gain * weight
                    weightTotal += weight
                }
            }
            result[i] = if (weightTotal > 0f) {
                (weightedSum / weightTotal).coerceIn(-12f, 12f)
            } else {
                0f
            }
        }
        return result
    }
}
