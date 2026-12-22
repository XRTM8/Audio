package com.otium.audio.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.otium.audio.audio.dsp.VisualizerBridge
import com.otium.audio.data.model.Song
import com.otium.audio.ui.theme.AccentTitaniumWhite

/**
 * Live spectrum-driven mini equalizer bars for the active track row.
 * Reads animated/spectrum state exclusively within DrawScope for zero recomposition overhead.
 */
@Composable
fun MiniEqBars(modifier: Modifier = Modifier) {
    val spectrum by VisualizerBridge.spectrumBands.collectAsStateWithLifecycle()
    val c = AccentTitaniumWhite
    Canvas(modifier = modifier.size(width = 16.dp, height = 13.dp)) {
        val hasLiveAudio = spectrum.isNotEmpty() && spectrum.any { it > 0.005f }
        val totalWidth = size.width
        val totalHeight = size.height
        val barCount = 4
        val gap = 1.5.dp.toPx()
        val barWidth = ((totalWidth - gap * (barCount - 1)) / barCount).coerceAtLeast(1f)
        val radius = CornerRadius(barWidth / 2f, barWidth / 2f)
        val stride = barWidth + gap

        val v1 = if (hasLiveAudio) (spectrum.getOrElse(1) { 0.25f } * 2.0f).coerceIn(0.15f, 1f) else 0.15f
        val v2 = if (hasLiveAudio) (spectrum.getOrElse(3) { 0.55f } * 2.2f).coerceIn(0.15f, 1f) else 0.15f
        val v3 = if (hasLiveAudio) (spectrum.getOrElse(6) { 0.40f } * 2.5f).coerceIn(0.15f, 1f) else 0.15f
        val v4 = if (hasLiveAudio) (spectrum.getOrElse(10) { 0.35f } * 2.8f).coerceIn(0.15f, 1f) else 0.15f

        val h1 = totalHeight * v1
        drawRoundRect(color = c, topLeft = Offset(0f, totalHeight - h1), size = Size(barWidth, h1), cornerRadius = radius)

        val h2 = totalHeight * v2
        drawRoundRect(color = c, topLeft = Offset(stride, totalHeight - h2), size = Size(barWidth, h2), cornerRadius = radius)

        val h3 = totalHeight * v3
        drawRoundRect(color = c, topLeft = Offset(stride * 2f, totalHeight - h3), size = Size(barWidth, h3), cornerRadius = radius)

        val h4 = totalHeight * v4
        drawRoundRect(color = c, topLeft = Offset(stride * 3f, totalHeight - h4), size = Size(barWidth, h4), cornerRadius = radius)
    }
}

internal fun buildHighlightedText(
    text: String,
    query: String,
    defaultColor: Color,
    highlightColor: Color
): AnnotatedString {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) {
        return AnnotatedString(text, SpanStyle(color = defaultColor))
    }
    val builder = AnnotatedString.Builder(text)
    builder.addStyle(SpanStyle(color = defaultColor), 0, text.length)

    val tokens = trimmed.split(' ').filter { it.isNotBlank() }
    val lowerText = text.lowercase()

    for (token in tokens) {
        val lowerToken = token.lowercase()
        var idx = lowerText.indexOf(lowerToken)
        while (idx >= 0) {
            val end = (idx + lowerToken.length).coerceAtMost(text.length)
            builder.addStyle(
                SpanStyle(
                    color = highlightColor,
                    fontWeight = FontWeight.Black,
                    background = highlightColor.copy(alpha = 0.22f)
                ),
                idx,
                end
            )
            idx = lowerText.indexOf(lowerToken, end)
        }

        // Also support Arabic normalized matching (e.g. Alif variants, Ta Marbuta)
        val normToken = Song.normalizeForSearchFast(token)
        if (normToken.isNotEmpty() && normToken != lowerToken && text.length >= normToken.length) {
            for (i in 0..text.length - normToken.length) {
                var matches = true
                for (j in normToken.indices) {
                    val normalizedChar = when (text[i + j]) {
                        '\u0622', '\u0623', '\u0625', '\u0671' -> 'ا'
                        'ة' -> 'ه'
                        'ى', 'ئ', '\u06CC' -> 'ي'
                        'ؤ' -> 'و'
                        else -> text[i + j].lowercaseChar()
                    }
                    if (normalizedChar != normToken[j]) {
                        matches = false
                        break
                    }
                }
                if (matches) {
                    val end = (i + normToken.length).coerceAtMost(text.length)
                    builder.addStyle(
                        SpanStyle(
                            color = highlightColor,
                            fontWeight = FontWeight.Black,
                            background = highlightColor.copy(alpha = 0.22f)
                        ),
                        i,
                        end
                    )
                }
            }
        }
    }
    return builder.toAnnotatedString()
}
