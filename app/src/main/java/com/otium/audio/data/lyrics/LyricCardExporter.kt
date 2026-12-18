package com.otium.audio.data.lyrics

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

/**
 * Renders a stylized lyric quote card to a PNG image and shares it via FileProvider.
 */
object LyricCardExporter {

    fun shareLyricCard(
        context: Context,
        quote: String,
        songTitle: String,
        artistName: String,
        accentArgb: Int
    ) {
        val shareUri = runCatching {
            val width = 1080
            val height = 1350
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)

            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, width.toFloat(), height.toFloat(),
                    intArrayOf(
                        blendWithDark(accentArgb, 0.42f),
                        0xFF0A0A0E.toInt(),
                        0xFF050507.toInt()
                    ),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

            val cardMargin = 88f
            val quotePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 62f
                isFakeBoldText = true
            }
            val layout = StaticLayout.Builder.obtain(
                "“$quote”",
                0,
                quote.length + 2,
                quotePaint,
                (width - cardMargin * 2).toInt()
            )
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(14f, 1.1f)
                .build()

            val quoteTop = (height - layout.height) / 2f - 40f
            canvas.save()
            canvas.translate(cardMargin, quoteTop.coerceAtLeast(180f))
            layout.draw(canvas)
            canvas.restore()

            val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentArgb
                textSize = 36f
                isFakeBoldText = true
            }
            val metaText = if (artistName.isNotBlank()) "$songTitle  •  $artistName" else songTitle
            canvas.drawText(metaText.take(48), cardMargin, height - 180f, metaPaint)

            val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x88FFFFFF.toInt()
                textSize = 26f
                letterSpacing = 0.12f
            }
            canvas.drawText("OTIUM AUDIO", cardMargin, height - 115f, brandPaint)

            val dir = File(context.cacheDir, "shared_lyrics").apply { mkdirs() }
            val outFile = File(dir, "otium_lyric_card.png")
            FileOutputStream(outFile).use { stream ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, stream)
            }
            bitmap.recycle()

            FileProvider.getUriForFile(context, "${context.packageName}.updates", outFile)
        }.getOrNull()

        if (shareUri != null) {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, shareUri)
                putExtra(Intent.EXTRA_TEXT, "“$quote”\n— $songTitle • $artistName")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(sendIntent, null))
        } else {
            val textIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, "“$quote”\n— $songTitle • $artistName")
            }
            context.startActivity(Intent.createChooser(textIntent, null))
        }
    }

    private fun blendWithDark(color: Int, factor: Float): Int {
        val r = (Color.red(color) * factor).toInt().coerceIn(0, 255)
        val g = (Color.green(color) * factor).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) * factor).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }
}
