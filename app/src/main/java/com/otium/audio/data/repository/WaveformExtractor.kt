package com.otium.audio.data.repository

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import com.otium.audio.audio.dsp.NativeAudioDsp
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

/**
 * Lightweight audio waveform peak extractor using MediaExtractor + MediaCodec.
 * Samples frames evenly across the track within a tight budget so TrackSlider
 * renders genuine audio dynamics rather than random sine curves.
 */
object WaveformExtractor {

    fun extractPeaks(context: Context, contentUri: Uri, durationMs: Long, points: Int = 84): FloatArray? {
        if (contentUri == Uri.EMPTY || durationMs < 1_000L || points <= 0) return null

        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        return try {
            extractor.setDataSource(context, contentUri, null)
            var audioTrackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val trackFormat = extractor.getTrackFormat(i)
                val mime = trackFormat.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    format = trackFormat
                    break
                }
            }
            if (audioTrackIndex < 0 || format == null) return null

            extractor.selectTrack(audioTrackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val bufferInfo = MediaCodec.BufferInfo()
            val pcmStream = ByteArrayOutputStream(points * 128)
            val sampleSteps = points.coerceAtMost(84)
            val durationUs = durationMs * 1000L
            val stepUs = (durationUs / sampleSteps).coerceAtLeast(50_000L)
            var isFloatPcm = false
            val deadlineMs = android.os.SystemClock.uptimeMillis() + 650L

            var stepsCompleted = 0
            for (step in 0 until sampleSteps) {
                if (android.os.SystemClock.uptimeMillis() > deadlineMs) break
                val targetUs = step * stepUs
                if (step > 0) {
                    runCatching { codec.flush() }
                }
                extractor.seekTo(targetUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                stepsCompleted++

                var decodedOneFrame = false
                var attempts = 0
                while (!decodedOneFrame && attempts < 6) {
                    attempts++
                    val inIdx = codec.dequeueInputBuffer(5_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx) ?: break
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            break
                        } else {
                            codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }

                    val outIdx = codec.dequeueOutputBuffer(bufferInfo, 5_000L)
                    if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        val outFmt = codec.outputFormat
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                            outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)
                        ) {
                            isFloatPcm = outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING) == android.media.AudioFormat.ENCODING_PCM_FLOAT
                        }
                    } else if (outIdx >= 0) {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && bufferInfo.size > 0) {
                            val chunkSize = bufferInfo.size.coerceAtMost(512)
                            val temp = ByteArray(chunkSize)
                            outBuf.position(bufferInfo.offset)
                            outBuf.get(temp, 0, chunkSize)
                            pcmStream.write(temp)
                            decodedOneFrame = true
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                    }
                }
            }

            val bytes = pcmStream.toByteArray()
            if (bytes.size < 32 || stepsCompleted < (sampleSteps * 0.7f).toInt()) return null

            NativeAudioDsp.extractWaveformPeaks(bytes, isFloatPcm, points)
                ?: computePeaksKotlinFallback(bytes, isFloatPcm, points)
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun computePeaksKotlinFallback(bytes: ByteArray, isFloat: Boolean, points: Int): FloatArray {
        val peaks = FloatArray(points)
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val sampleCount = if (isFloat) bytes.size / 4 else bytes.size / 2
        if (sampleCount <= 0) return peaks
        val chunk = (sampleCount / points).coerceAtLeast(1)

        for (pt in 0 until points) {
            val start = pt * chunk
            val end = ((pt + 1) * chunk).coerceAtMost(sampleCount)
            var maxAbs = 0f
            for (i in start until end) {
                val v = if (isFloat) bb.getFloat(i * 4) else bb.getShort(i * 2) / 32768f
                val a = abs(v)
                if (a > maxAbs) maxAbs = a
            }
            peaks[pt] = maxAbs.coerceIn(0f, 1f)
        }
        val maxVal = peaks.maxOrNull() ?: 0f
        if (maxVal > 0.01f) {
            val scale = 0.95f / maxVal
            for (i in peaks.indices) {
                peaks[i] = (peaks[i] * scale).coerceIn(0.08f, 1f)
            }
        }
        return peaks
    }
}
