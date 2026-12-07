package com.orora.player

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class DecodedAudio(val channels: Int, val sampleRate: Int, samples: FloatArray) {
    /** Interleaved f32 PCM — channel c at position i*channels+c. */
    val samples: FloatArray = samples
    val totalFrames: Int get() = samples.size / maxOf(1, channels)
    val durationSecs: Double get() = totalFrames.toDouble() / maxOf(1, sampleRate)

    fun monoRange(frameStart: Int, count: Int): FloatArray =
        FloatArray(count).also { monoRangeInto(frameStart, count, it) }

    /** Zero-allocation hot path: channel-average frames into caller-owned `out`
     *  (length ≥ count), zero-filling past the end. Used by the spectrum loop. */
    fun monoRangeInto(frameStart: Int, count: Int, out: FloatArray) {
        var i = 0
        while (i < count) {
            val fi = frameStart + i
            out[i] = if (fi >= totalFrames) 0f else {
                val base = fi * channels
                if (channels <= 1) samples[base] else { var s = 0f; for (c in 0 until channels) { val idx = base + c; if (idx < samples.size) s += samples[idx] }; s / channels }
            }
            i++
        }
    }
}

/** Streams-decode an mp3 to interleaved Float PCM via MediaExtractor + MediaCodec.
 *  MediaExtractor feeds the codec one compressed sample (frame) at a time with proper
 *  presentation timestamps — the robust, standard pattern. The emulator registers the
 *  mp3 decoder under `audio/mpeg`, not `audio/mp3`, so we read the real MIME from the
 *  extractor.
 *
 *  Memory: samples accumulate into a raw FloatArray (NOT a boxed ArrayList<Float> — that
 *  costs ~20 bytes/sample and OOMs on multi-minute songs). The buffer is pre-sized from
 *  the track duration when the extractor reports it, and grows by 1.5x as a safety. */
fun decodeMp3(file: File): DecodedAudio {
    val extractor = MediaExtractor()
    extractor.setDataSource(file.absolutePath)
    var trackIdx = -1
    for (t in 0 until extractor.trackCount) {
        val f = extractor.getTrackFormat(t)
        if (f.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) { trackIdx = t; break }
    }
    if (trackIdx < 0) { extractor.release(); throw IllegalStateException("No audio track in ${file.name}") }
    extractor.selectTrack(trackIdx)
    val fmt = extractor.getTrackFormat(trackIdx)
    val mime = fmt.getString(MediaFormat.KEY_MIME) ?: "audio/mpeg"
    val chEst = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT) ?: 2
    val rateEst = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE) ?: 44100

    // Pre-size the output buffer from the reported duration (~10% headroom) to avoid repeated
    // doubling; fall back to a modest start when duration is unknown (-1).
    val durUs = runCatching { fmt.getLong(MediaFormat.KEY_DURATION) }.getOrDefault(-1L)
    val estSamples = if (durUs > 0) ((durUs / 1_000_000.0) * rateEst * chEst * 1.10).toInt().coerceAtLeast(1 shl 16) else (1 shl 18)
    var outBuf = FloatArray(estSamples)
    var outCount = 0

    val codec = try { MediaCodec.createDecoderByType(mime) }
        catch (e: IllegalArgumentException) { MediaCodec.createDecoderByType("audio/mpeg") }
    codec.configure(fmt, null, null, 0)
    codec.start()

    val info = MediaCodec.BufferInfo()
    var inputDone = false
    var outputEnded = false
    var outFmt: MediaFormat? = null
    var iterations = 0

    while (!outputEnded && iterations++ < 500_000) {
        if (!inputDone) {
            val inIdx = codec.dequeueInputBuffer(10_000)
            if (inIdx >= 0) {
                val buf = codec.getInputBuffer(inIdx)
                if (buf != null) {
                    val read = extractor.readSampleData(buf, 0)
                    if (read < 0) {
                        codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        codec.queueInputBuffer(inIdx, 0, read, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
            }
        }
        val outIdx = codec.dequeueOutputBuffer(info, 10_000)
        if (outIdx >= 0) {
            val buf = codec.getOutputBuffer(outIdx)
            if (buf != null && info.size > 0) {
                if (outFmt == null) outFmt = runCatching { codec.getOutputFormat() }.getOrNull()
                buf.position(info.offset); buf.limit(info.offset + info.size)
                val bytes = ByteArray(info.size); buf.get(bytes, 0, info.size)
                // MP3 decoders almost always emit 16-bit PCM; read accordingly (float would be noise).
                val enc = outFmt?.let { runCatching { it.getInteger(MediaFormat.KEY_PCM_ENCODING) }.getOrNull() }
                    ?: android.media.AudioFormat.ENCODING_PCM_16BIT
                val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
                if (enc == android.media.AudioFormat.ENCODING_PCM_FLOAT) {
                    val fb = bb.asFloatBuffer()
                    for (i in 0 until info.size / 4) {
                        if (outCount == outBuf.size) outBuf = outBuf.copyOf(outBuf.size + (outBuf.size shr 1))
                        outBuf[outCount++] = fb[i]
                    }
                } else {
                    val sb = bb.asShortBuffer()
                    for (i in 0 until info.size / 2) {
                        if (outCount == outBuf.size) outBuf = outBuf.copyOf(outBuf.size + (outBuf.size shr 1))
                        outBuf[outCount++] = sb[i] / 32768f
                    }
                }
            }
            codec.releaseOutputBuffer(outIdx, false)
            if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outputEnded = true
        }
    }

    extractor.release()
    try { codec.stop() } catch (_: Exception) {}
    codec.release()
    val of = outFmt ?: fmt
    val ch = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT) ?: chEst
    val rate = of.getInteger(MediaFormat.KEY_SAMPLE_RATE) ?: rateEst
    return DecodedAudio(ch, rate, if (outCount == outBuf.size) outBuf else outBuf.copyOf(outCount))
}