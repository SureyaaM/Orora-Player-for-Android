package com.orora.player

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread
import kotlin.math.max
import kotlin.math.min

// Round-12 item 8 (CONTRACT 2 — the UI codes against this EXACTLY):
// startStream's error contract. `null` = success; otherwise a StreamError whose
// `kind` classifies the failure so the UI can show a human-friendly message
// instead of the raw framework exception text ("Extractor failed: Failed to
// instantiate extractor." / "Folder access revoked" surfaced verbatim before).
//   UNPLAYABLE — file undecodable: corrupt / zero-byte / unsupported container,
//                extractor/codec instantiation failures, "No audio track".
//   PERMISSION — SAF folder grant died (SecurityException or a permission-
//                denied style failure); the user must re-add the folder.
//   UNKNOWN    — anything else; `message` carries the exception text.
enum class LoadErrorKind { UNPLAYABLE, PERMISSION, UNKNOWN }
data class StreamError(val kind: LoadErrorKind, val message: String)

/**
 * v4 audio graph — STREAMING playback engine (round-9 issue 2).
 *
 * v3 decoded the ENTIRE file into a FloatArray + PCM16 ShortArray before the
 * first sample could sound: 3–5 s of dead air after every tap (and a second
 * full decode when the preload cache missed, e.g. after shuffle). v4 streams:
 *
 *   MediaExtractor → MediaCodec → PCM16 chunks → bounded PcmRing (1.5 s)
 *     → AudioTrack writer thread behind a 0.25 s prefill gate
 *
 * Tap → first sample is now extractor setup (~30 ms) + codec start + prefill
 * (~250 ms) — no whole-file decode, no temp file, no preload cache to miss,
 * and bounded memory (~0.5 MB of rings) instead of hundreds of MB per track.
 *
 * Position: monotonic clock (SystemClock.elapsedRealtime) + anchor, exactly
 * as v3 — pause holds the listening position (round-1 regression).
 * Audio focus: AUDIOFOCUS_GAIN while playing; transient loss pauses + ducking.
 *
 * The spectrum visualizer reads a MonoTap: a 2 s circular mono downmix fed by
 * the same decode chunks (activeDecoded() → StreamDecoded.monoRangeInto).
 */
class AudioGraph(private val context: Context) {
    var onFinished: (() -> Unit)? = null
    var onProgress: ((Float) -> Unit)? = null
    var onFocusPaused: (() -> Unit)? = null
    /** Round-3 issue 3: fired when a transient-loss pause is auto-resumed by an
     *  AUDIOFOCUS_GAIN recovery, so the UI can resync isPlaying + the service. */
    var onFocusResumed: (() -> Unit)? = null

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var focusRequest: AudioFocusRequest? = null
    private var ducked = false
    private var pausedForFocus = false
    private val mainHandler = Handler(Looper.getMainLooper())

    private companion object {
        const val DUCK_VOLUME = 0.2f
        /** Writer chunk in FRAMES: small enough that pause/seek take effect
         *  within ~50 ms, big enough to keep write() overhead negligible. */
        const val CHUNK_FRAMES = 2048
        /** Prefill before AudioTrack opens: 0.25 s of PCM — the first write
         *  never underruns, and tap→sound stays under ~300 ms. */
        const val PREFILL_SECS = 0.25
    }

    /** What the spectrum reads: the sample rate + the live mono tap. Same
     *  surface the old DecodedAudio exposed (sampleRate, monoRangeInto).
     *  INTERNAL: it exposes MonoTap, which is private-in-file. */
    internal class StreamDecoded(val sampleRate: Int, private val tap: MonoTap?) {
        fun monoRangeInto(frameStart: Int, count: Int, out: FloatArray) {
            val t = tap
            if (t == null) { for (i in 0 until count) out[i] = 0f; return }
            t.readMono(frameStart.toLong(), count, out)
        }
    }

    private class TrackInfo(
        val uri: Uri,
        val sampleRate: Int,
        val channels: Int,
        /** -1 when the container reports no duration. */
        val totalFrames: Long,
        val durationSecs: Double,
        val mime: String,
        val fmt: MediaFormat,
    )

    @Volatile private var info: TrackInfo? = null
    /** URI of the loaded track — playTrack uses this for idempotent re-taps. */
    @Volatile var currentTrackUri: Uri? = null
        private set

    // ── engine state ──
    @Volatile private var engineGen = 0
    @Volatile private var writerRunning = false
    @Volatile private var writerGen = 0
    @Volatile var isPlaying: Boolean = false
        private set

    private var ring: PcmRing? = null
    private var tap: MonoTap? = null
    @Volatile private var streamDecoded: StreamDecoded? = null
    private var streamTrack: AudioTrack? = null

    /** Frames decoded so far this engine — exact natural-end detection even
     *  when the container reports no duration. */
    private val decodedFrames = AtomicLong(0)

    // Position anchor (monotonic, v3 semantics).
    private var anchorFrames = 0L
    private var anchorMs = 0L

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                pausedForFocus = true
                pauseInternal()
                onFocusPaused?.invoke()
            }
            AudioManager.AUDIOFOCUS_LOSS -> {
                pausedForFocus = false
                pauseInternal()
                onFocusPaused?.invoke()
                abandonFocus()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                streamTrack?.setVolume(DUCK_VOLUME)
                ducked = true
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                streamTrack?.setVolume(1f)
                ducked = false
                if (pausedForFocus) {
                    pausedForFocus = false
                    resume()
                    // Round-3 issue 3: audio is playing again — tell the UI so
                    // the turntable/times/Play button don't stay frozen.
                    onFocusResumed?.invoke()
                }
            }
        }
    }

    internal fun activeDecoded(): StreamDecoded? = streamDecoded

    val durationSecs: Double get() {
        val inf = info ?: return 0.0
        if (inf.durationSecs > 0) return inf.durationSecs
        // Duration-less containers: fall back to the decoded-frame count, which
        // fills in within a second of playback starting.
        val df = decodedFrames.get()
        return if (df > 0) df.toDouble() / inf.sampleRate else 0.0
    }

    val currentTimeSecs: Double get() {
        val inf = info ?: return 0.0
        val rate = max(1, inf.sampleRate)
        if (!isPlaying) return anchorFrames.toDouble() / rate
        val elapsedSecs = (SystemClock.elapsedRealtime() - anchorMs) / 1000.0
        val pos = anchorFrames.toDouble() / rate + elapsedSecs
        return if (inf.durationSecs > 0) min(pos, inf.durationSecs) else pos
    }

    // ── pipeline ──────────────────────────────────────────────────────────────

    /** Set up the extractor and start the streaming pipeline from [fromFrames].
     *  MUST be called on an IO thread (extractor setup is the only slow step,
     *  ~30 ms). Returns null on success, or a StreamError (Round-12 item 8 —
     *  CONTRACT 2: kind-classified UNPLAYABLE / PERMISSION / UNKNOWN with a
     *  human-friendly message, never the raw framework exception text). */
    fun startStream(uri: Uri, fromFrames: Long = 0): StreamError? {
        val t0 = SystemClock.elapsedRealtime()
        // Round-12 item 8: zero-byte pre-check — fail fast with a friendly
        // UNPLAYABLE instead of letting the extractor throw on an empty file
        // (the 'key_sound.mp3 shows 0:00' class of library damage). A throwing
        // open here is NOT fatal: the data-source attempts below classify it.
        val preSize = try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize }
        } catch (_: Exception) { null }
        if (preSize == 0L) {
            return StreamError(LoadErrorKind.UNPLAYABLE, "unsupported or corrupt file (empty)")
        }
        // 1) Extractor setup on the CALLING thread — the decode thread inherits
        //    the configured extractor (single owner at a time).
        // Round-12 item 8 FALLBACK CHAIN: try the (context, uri) variant first;
        // on exception release it and retry via the FileDescriptor variant (the
        // fd path sometimes succeeds where the uri path fails, e.g. odd SAF
        // providers). Only when BOTH fail do we classify the last error.
        var ex = MediaExtractor()
        try {
            ex.setDataSource(context, uri, null)
        } catch (_: Exception) {
            try { ex.release() } catch (_: Exception) {}
            val exFd = MediaExtractor()
            try {
                val pfd = context.contentResolver.openFileDescriptor(uri, "r")
                    ?: throw java.io.FileNotFoundException("openFileDescriptor returned null: $uri")
                pfd.use { exFd.setDataSource(it.fileDescriptor, 0, it.statSize) }
                ex = exFd
            } catch (e: Exception) {
                try { exFd.release() } catch (_: Exception) {}
                return classifyLoadError(e)
            }
        }
        val trackInfo: TrackInfo
        val discardFrames: Long
        try {
            var trackIdx = -1
            for (t in 0 until ex.trackCount) {
                val f = ex.getTrackFormat(t)
                if (f.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) { trackIdx = t; break }
            }
            if (trackIdx < 0) {
                ex.release()
                // Round-12 item 8: 'No audio track in source' is UNPLAYABLE
                // (video-only / data-only container), not a raw message.
                return StreamError(LoadErrorKind.UNPLAYABLE, "unsupported or corrupt file (no audio track)")
            }
            ex.selectTrack(trackIdx)
            val fmt = ex.getTrackFormat(trackIdx)
            val mime = fmt.getString(MediaFormat.KEY_MIME) ?: "audio/mpeg"
            val rate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).takeIf { it > 0 } ?: 44100
            val ch = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).takeIf { it > 0 } ?: 2
            val durUs = runCatching { fmt.getLong(MediaFormat.KEY_DURATION) }.getOrDefault(-1L)
            val totalFrames = if (durUs > 0) durUs * rate / 1_000_000 else -1L
            trackInfo = TrackInfo(uri, rate, ch, totalFrames,
                if (totalFrames > 0) totalFrames.toDouble() / rate else 0.0, mime, fmt)
            discardFrames = if (fromFrames > 0) {
                ex.seekTo(fromFrames * 1_000_000 / rate, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                val syncUs = ex.sampleTime.coerceAtLeast(0)
                (fromFrames - syncUs * rate / 1_000_000).coerceAtLeast(0)
            } else 0
        } catch (e: Exception) {
            try { ex.release() } catch (_: Exception) {}
            // Round-12 item 8: seek/track-format failures are classified too
            // (a dead SAF grant can surface here as a permission denial).
            return classifyLoadError(e)
        }
        // 2) Swap engine state under the lock; the decode thread takes the
        //    extractor, the writer thread takes the ring.
        synchronized(this) {
            stopEngine()
            info = trackInfo
            currentTrackUri = uri
            decodedFrames.set(0)
            ring = PcmRing(max(64 * 1024, (trackInfo.sampleRate * trackInfo.channels * 2 * 1.5).toInt()))
            // Round-10 issue 5: anchor the tap to the ABSOLUTE frame the first
            // pushed sample represents (fromFrames — the decode loop discards
            // everything before it). Without this the spectrum's absolute-frame
            // reads land past totalWritten after any seek and the bars die.
            tap = MonoTap(trackInfo.sampleRate * 2, fromFrames.coerceAtLeast(0))
            streamDecoded = StreamDecoded(trackInfo.sampleRate, tap)
            anchorFrames = fromFrames.coerceAtLeast(0)
            anchorMs = SystemClock.elapsedRealtime()
            val gen = ++engineGen
            writerRunning = true
            writerGen = gen
            streamTrack = null
            thread(name = "orora-decode", isDaemon = true) {
                decodeLoop(gen, ex, trackInfo, discardFrames)
            }
            thread(name = "orora-audio-writer", isDaemon = true) {
                writerLoop(gen)
            }
        }
        requestFocus()
        isPlaying = true   // writer threads are up — the UI must show playing
        if (BuildConfig.DEBUG) Log.d("OroraLatency", "startStream setup=${SystemClock.elapsedRealtime() - t0}ms uri=$uri")
        return null
    }

    /** Round-12 item 8: map a load failure onto the CONTRACT 2 kinds.
     *  SAF grant death surfaces as SecurityException or a 'Permission Denial'
     *  style message (dead grants often throw FileNotFoundException with
     *  "Permission Denial: ..." text); corrupt/unsupported media surfaces as
     *  extractor/codec instantiation failures (IllegalState/IllegalArgument,
     *  'Failed to instantiate extractor' — framework-originated, nothing in
     *  this repo produces that string). Everything else is UNKNOWN with the
     *  raw text so no diagnostic is ever lost. */
    private fun classifyLoadError(e: Exception): StreamError {
        if (e is SecurityException) {
            return StreamError(LoadErrorKind.PERMISSION, "folder access revoked — re-add the music folder")
        }
        val msg = (e.message ?: "").lowercase()
        if (msg.contains("permission") || msg.contains("denied") || msg.contains("revoked")) {
            return StreamError(LoadErrorKind.PERMISSION, "folder access revoked — re-add the music folder")
        }
        if (e is IllegalStateException || e is IllegalArgumentException ||
            msg.contains("extractor") || msg.contains("codec") ||
            msg.contains("audio track") || msg.contains("instantiate")) {
            return StreamError(LoadErrorKind.UNPLAYABLE, "unsupported or corrupt file")
        }
        return StreamError(LoadErrorKind.UNKNOWN, e.message ?: e::class.simpleName ?: "load failed")
    }

    /** Decode loop: MediaExtractor → MediaCodec → PCM16 chunks → ring + tap.
     *  Exits when the engine generation changes, the ring closes, or EOF. */
    private fun decodeLoop(gen: Int, ex: MediaExtractor, inf: TrackInfo, discardFrames: Long) {
        val r = ring ?: return
        val t = tap ?: return
        val ch = inf.channels
        val codec = try { MediaCodec.createDecoderByType(inf.mime) }
            catch (_: IllegalArgumentException) { MediaCodec.createDecoderByType("audio/mpeg") }
            catch (_: Exception) { r.markEos(); return }
        try {
            codec.configure(inf.fmt, null, null, 0)
            codec.start()
        } catch (_: Exception) {
            try { ex.release() } catch (_: Exception) {}
            try { codec.release() } catch (_: Exception) {}
            r.markEos(); return
        }

        val bufInfo = MediaCodec.BufferInfo()
        val scratch = ByteArray(256 * 1024)
        var inputDone = false
        var outputEnded = false
        var pcmEnc = -1
        var discardLeft = discardFrames
        var iterations = 0
        try {
            while (!outputEnded && iterations++ < 2_000_000) {
                if (engineGen != gen || r.closed) break
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val buf = codec.getInputBuffer(inIdx)
                        if (buf != null) {
                            val read = ex.readSampleData(buf, 0)
                            if (read < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, read, ex.sampleTime, 0)
                                ex.advance()
                            }
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(bufInfo, 10_000)
                if (outIdx >= 0) {
                    val buf = codec.getOutputBuffer(outIdx)
                    if (buf != null && bufInfo.size > 0) {
                        if (pcmEnc < 0) {
                            val of = runCatching { codec.getOutputFormat() }.getOrNull()
                            pcmEnc = of?.let { runCatching { it.getInteger(MediaFormat.KEY_PCM_ENCODING) }.getOrNull() }
                                ?: AudioFormat.ENCODING_PCM_16BIT
                        }
                        buf.position(bufInfo.offset)
                        buf.limit(bufInfo.offset + bufInfo.size)
                        // Normalize every output chunk to little-endian PCM16.
                        val pcmLen: Int
                        if (pcmEnc == AudioFormat.ENCODING_PCM_FLOAT) {
                            val fb = buf.asFloatBuffer()
                            var w = 0
                            val n = bufInfo.size / 4
                            for (i in 0 until n) {
                                val v = fb[i] * 32767f
                                val s = (if (v > 32767f) 32767 else if (v < -32768f) -32768 else v).toInt()
                                if (w + 1 < scratch.size) {
                                    scratch[w] = (s and 0xFF).toByte()
                                    scratch[w + 1] = ((s shr 8) and 0xFF).toByte()
                                    w += 2
                                }
                            }
                            pcmLen = w
                        } else {
                            val n = min(bufInfo.size, scratch.size)
                            buf.get(scratch, 0, n)
                            pcmLen = n
                        }
                        // Seek offset: discard decoded frames before the target.
                        val framesTotal = pcmLen / (2 * ch)
                        var skip = 0
                        if (discardLeft > 0) {
                            skip = min(discardLeft, framesTotal.toLong()).toInt()
                            discardLeft -= skip
                        }
                        if (skip < framesTotal) {
                            val off = skip * 2 * ch
                            val feedLen = pcmLen - off
                            t.push(scratch, off, feedLen, ch)
                            decodedFrames.addAndGet((framesTotal - skip).toLong())
                            if (r.write(scratch, off, feedLen) < 0) break   // ring closed
                        }
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((bufInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outputEnded = true
                }
            }
        } catch (_: Exception) {
        }
        try { ex.release() } catch (_: Exception) {}
        try { codec.stop() } catch (_: Exception) {}
        try { codec.release() } catch (_: Exception) {}
        r.markEos()
    }

    /** Writer loop: prefill gate → AudioTrack → ring drain. On natural end
     *  (ring EOS + drained + every decoded frame played) reports via
     *  onFinished on the main thread. */
    private fun writerLoop(gen: Int) {
        val r = ring ?: return
        val inf = info ?: return
        val engineAtStart = engineGen
        val rate = inf.sampleRate
        val ch = inf.channels
        val bytesPerFrame = 2 * ch
        val tmp = ByteArray(max(CHUNK_FRAMES * bytesPerFrame, 16 * 1024))

        val track: AudioTrack
        val existing = streamTrack
        if (existing != null) {
            // RESUME path: the paused track is still alive — restart feeding.
            track = existing
            try { track.play() } catch (_: Exception) {}
            if (ducked) { try { track.setVolume(DUCK_VOLUME) } catch (_: Exception) {} }
        } else {
            // Fresh start: wait for the prefill so the first write never
            // underruns (and tap→sound stays deterministic).
            val prefill = (rate * bytesPerFrame * PREFILL_SECS).toInt()
            val deadline = SystemClock.elapsedRealtime() + 4000
            while (writerRunning && writerGen == gen && !r.closed) {
                if (r.availableBytes() >= prefill || r.eos) break
                if (SystemClock.elapsedRealtime() > deadline) break
                try { Thread.sleep(20) } catch (_: InterruptedException) { break }
            }
            if (!writerRunning || writerGen != gen || r.closed) return
            track = try {
                val chanMask = if (ch >= 2) AudioFormat.CHANNEL_OUT_STEREO else AudioFormat.CHANNEL_OUT_MONO
                AudioTrack.Builder()
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(rate)
                            .setChannelMask(chanMask)
                            .build()
                    )
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setBufferSizeInBytes(
                        max(
                            CHUNK_FRAMES * bytesPerFrame * 4,
                            AudioTrack.getMinBufferSize(rate, chanMask, AudioFormat.ENCODING_PCM_16BIT)
                        )
                    )
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            } catch (_: Exception) {
                return
            }
            streamTrack = track
            anchorMs = SystemClock.elapsedRealtime()
            try { track.play() } catch (_: Exception) {}
            if (ducked) { try { track.setVolume(DUCK_VOLUME) } catch (_: Exception) {} }
            // C5 latency probe: first PCM chunk handed to AudioTrack.
            if (BuildConfig.DEBUG) Log.d("OroraLatency", "first-sample t=${SystemClock.elapsedRealtime()}")
        }

        var writtenFrames = 0L
        var eof = false
        // Resume path: playbackHeadPosition is cumulative since track creation —
        // capture the base so the drain check below compares only THIS session's
        // frames (otherwise it reads "drained" instantly on resume). Explicit
        // Long: getPlaybackHeadPosition() is an int on the platform side and the
        // catch branch is 0L — without the annotation the LUB is Any.
        val headBase: Long = try { track.playbackHeadPosition.toLong() } catch (_: Exception) { 0L }
        while (writerRunning && writerGen == gen && !r.closed) {
            if (!eof) {
                val n = r.read(tmp, tmp.size, 200)
                if (n > 0) {
                    val written = try { track.write(tmp, 0, n) } catch (_: Exception) { -1 }
                    if (written <= 0) break
                    writtenFrames += written / bytesPerFrame
                } else if (n < 0) {
                    if (r.closed || writerGen != gen) break
                    eof = true
                }
            }
        }

        // Natural end: EOF reached while the writer was still RUNNING (a
        // pause/stop bumps writerGen or clears writerRunning, which kills the
        // loop above and skips this branch). Wait for the buffer to drain,
        // then report the end on the main thread. Duration-less containers
        // (totalFrames = -1) fall back to the decoded-frame count — EOF means
        // the decode thread finished, so that count is final.
        if (eof && writerRunning && writerGen == gen && !r.closed) {
            val total = if (inf.totalFrames > 0) inf.totalFrames else decodedFrames.get()
            if (total > 0 && anchorFrames + writtenFrames >= total) {
                val deadline = System.currentTimeMillis() + 4000
                var drained = false
                while (writerRunning && writerGen == gen && System.currentTimeMillis() < deadline) {
                    try {
                        if (track.playbackHeadPosition >= headBase + writtenFrames) { drained = true; break }
                    } catch (_: Exception) { break }
                    try { Thread.sleep(60) } catch (_: InterruptedException) { break }
                }
                if (drained && writerRunning && writerGen == gen) {
                    mainHandler.post {
                        if (engineGen == engineAtStart) {
                            // Round-15 W4 fix: the GRAPH side of the sleep-timer
                            // gate — the SAME atomic SleepTimer.consumeEndOfTrack
                            // MainActivity.handleTrackEnd consults. Both run on
                            // the main thread (this is a mainHandler post; the
                            // backstop funnel is a main-dispatcher coroutine),
                            // so the two paths serialize — whoever consumes
                            // first wins and the other sees false and proceeds
                            // with normal behavior. Consumed → PAUSE IN PLACE:
                            // finishTrack() parks the graph paused-at-zero
                            // (Play replays THIS track), focus is released, and
                            // onFocusPaused resyncs the UI + the media record
                            // to paused. onFinished is deliberately NOT
                            // invoked — no auto-advance, the service stays
                            // foreground and the notification is never killed.
                            // NOT consumed → the original onFinished →
                            // handleTrackEnd path (byte-identical). The old
                            // drain-window position hold is REMOVED: with both
                            // funnels gated the backstop can no longer advance
                            // past an armed timer, so holding the position is
                            // redundant — and it never armed at all for
                            // containers whose reported totalFrames over-count
                            // the decoded frames (the W4 race). The engineGen
                            // guard above still cancels the post after a
                            // skip/seek/stop.
                            if (SleepTimer.consumeEndOfTrack(context)) {
                                finishTrack()
                                abandonFocus()
                                onFocusPaused?.invoke()
                            } else {
                                onFinished?.invoke()
                            }
                        }
                    }
                }
            }
        }
    }

    /** Tear down threads + ring + track WITHOUT touching info/decoded state
     *  (startStream replaces those right after; stop() clears them). */
    private fun stopEngine() {
        engineGen++          // decode thread exits at its next check
        writerRunning = false
        writerGen++          // writer exits at its next check
        val r = ring
        ring = null
        if (r != null) r.close()   // unblocks any wait() in write/read
        val tr = streamTrack
        streamTrack = null
        if (tr != null) {
            try { tr.stop() } catch (_: Exception) {}   // unblocks a pending write()
            thread(name = "orora-track-retire", isDaemon = true) {
                try { Thread.sleep(120) } catch (_: Exception) {}
                try { tr.release() } catch (_: Exception) {}
            }
        }
    }

    // ── transport ─────────────────────────────────────────────────────────────

    /** Replay from the current anchor (RepeatMode.ONE after finishTrack). */
    fun play() {
        val inf = info ?: return
        if (isPlaying) return
        requestFocus()
        val err = startStream(inf.uri, anchorFrames)
        // Round-12 item 8: StreamError — log the classified message, not the
        // data class toString.
        if (err != null && BuildConfig.DEBUG) Log.w("Orora", "play failed: ${err.kind}: ${err.message}")
    }

    /** User-initiated pause: capture the LISTENING position first, then stop
     *  the writer. The AudioTrack is PAUSED (not released) so resume is
     *  gapless; the decode thread keeps the ring topped up meanwhile. */
    fun pause() {
        // C5 latency probe: graph-boundary cost on the monotonic clock.
        val t0 = SystemClock.elapsedRealtime()
        pauseInternal()
        abandonFocus()
        if (BuildConfig.DEBUG) Log.d("OroraLatency", "pause-exit dt=${SystemClock.elapsedRealtime() - t0}ms")
    }

    private fun pauseInternal() {
        if (!isPlaying) return
        val inf = info
        if (inf != null && inf.sampleRate > 0) {
            val elapsedSecs = (SystemClock.elapsedRealtime() - anchorMs) / 1000.0
            var target = anchorFrames + (elapsedSecs * inf.sampleRate).toLong()
            if (inf.totalFrames > 0) target = target.coerceAtMost(inf.totalFrames - 1)
            anchorFrames = target.coerceAtLeast(0)
        }
        isPlaying = false
        writerRunning = false
        writerGen++
        val tr = streamTrack
        if (tr != null) { try { tr.pause() } catch (_: Exception) {} }
        // Decode thread keeps running (fills the ring, then blocks when full) —
        // resume continues from the ring without re-decoding.
    }

    /** Resume from the anchor. When the ring is dead/empty or the track
     *  finished, replay from 0 instead. */
    fun resume() {
        val inf = info ?: return
        if (isPlaying) return
        val t0 = SystemClock.elapsedRealtime()
        val r = ring
        if (r == null || r.closed || (r.eos && r.availableBytes() == 0)) {
            // Dead ring: rebuild the pipeline from the ANCHOR (a paused seek
            // moves the anchor without starting a stream — round-9).
            startStream(inf.uri, anchorFrames)
            return
        }
        val total = inf.totalFrames
        if (total > 0 && anchorFrames >= total) {
            startStream(inf.uri, 0)
            return
        }
        requestFocus()
        anchorMs = SystemClock.elapsedRealtime()
        val gen = synchronized(this) { writerRunning = true; ++writerGen }
        isPlaying = true
        thread(name = "orora-audio-writer", isDaemon = true) { writerLoop(gen) }
        if (BuildConfig.DEBUG) Log.d("OroraLatency", "resume-exit dt=${SystemClock.elapsedRealtime() - t0}ms")
    }

    fun stop() {
        isPlaying = false
        stopEngine()
        abandonFocus()
        pausedForFocus = false
        synchronized(this) {
            info = null
            currentTrackUri = null
            streamDecoded = null
            anchorFrames = 0
        }
    }

    /** Called when the track plays to its natural end (UI wall-clock poll
     *  detects it). Resets to a stopped state — info is KEPT so pressing Play
     *  replays from the start. */
    fun finishTrack() {
        pauseInternal()
        anchorFrames = 0
    }

    /** Seek: move the anchor. While playing, restart the pipeline from the new
     *  offset (re-extract + skip to the sync point). While paused, only move
     *  the anchor and KILL the stale ring — resume() rebuilds the pipeline from
     *  the anchor, so no stale PCM from the old position can leak through. */
    fun seekTo(secs: Double) {
        val inf = info ?: return
        val total = inf.totalFrames
        val target = if (total > 0) (secs * inf.sampleRate).toLong().coerceIn(0, total - 1)
                     else (secs * inf.sampleRate).toLong().coerceAtLeast(0)
        anchorFrames = target
        if (isPlaying) {
            val err = startStream(inf.uri, target)
            if (err != null) {
                // Round-12 item 8: StreamError — log the classified message.
                if (BuildConfig.DEBUG) Log.w("Orora", "seek failed: ${err.kind}: ${err.message}")
                anchorFrames = target
            } else {
                // Round-10 issue 5: the fresh stream's MonoTap is anchored to
                // `target`, so the spectrum's absolute-frame reads land inside
                // the new decode window from the first pushed chunk (~1 frame).
                if (BuildConfig.DEBUG) Log.d("OroraLatency", "seek re-anchor frames=$target rate=${inf.sampleRate}")
            }
        } else {
            stopEngine()   // discard the paused ring; resume() restarts at anchor
        }
        onProgress?.invoke((target.toDouble() / max(1, inf.sampleRate)).toFloat())
    }

    // ── focus ─────────────────────────────────────────────────────────────────

    private fun requestFocus() {
        if (audioManager == null || focusRequest != null) return
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setOnAudioFocusChangeListener(focusListener, Handler(Looper.getMainLooper()))
            .build()
        focusRequest = req
        val result = audioManager.requestAudioFocus(req)
        if (result != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            focusRequest = null
        }
    }

    private fun abandonFocus() {
        val req = focusRequest ?: return
        focusRequest = null
        audioManager?.abandonAudioFocusRequest(req)
    }
}

/** Bounded PCM16 byte ring: the decode thread blocks when full, the writer
 *  thread blocks when empty (200 ms poll so generation/stop checks stay
 *  responsive). close() unblocks everything.
 *  NOTE: Kotlin does not expose java.lang.Object's wait/notifyAll on `this`
 *  of a Kotlin class — all monitoring rides an explicit `lock = Object()`
 *  receiver, the standard Kotlin idiom for producer/consumer rings. */
private class PcmRing(private val capacityBytes: Int) {
    private val lock = Object()
    private val buf = ByteArray(capacityBytes)
    private var head = 0
    private var tail = 0
    private var count = 0
    @Volatile var eos = false
    @Volatile var closed = false

    /** Returns bytes written, or -1 when the ring is closed. */
    fun write(data: ByteArray, off: Int, len: Int): Int = synchronized(lock) {
        while (count + len > capacityBytes && !closed) {
            try { lock.wait(200) } catch (_: InterruptedException) { }
            if (closed) return@synchronized -1
        }
        if (closed) return@synchronized -1
        val n = min(len, capacityBytes - count)
        val endOff = head + n
        if (endOff <= capacityBytes) {
            System.arraycopy(data, off, buf, head, n)
        } else {
            val first = capacityBytes - head
            System.arraycopy(data, off, buf, head, first)
            System.arraycopy(data, off + first, buf, 0, n - first)
        }
        head = (head + n) % capacityBytes
        count += n
        lock.notifyAll()
        n
    }

    /** >0 bytes read; 0 on timeout (re-check flags); -1 on EOS+empty or closed. */
    fun read(dst: ByteArray, maxLen: Int, timeoutMs: Long): Int = synchronized(lock) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (count == 0 && !eos && !closed) {
            val rem = deadline - System.currentTimeMillis()
            if (rem <= 0) return@synchronized 0
            try { lock.wait(rem) } catch (_: InterruptedException) { }
        }
        if (closed) return@synchronized -1
        if (count == 0) return@synchronized -1   // EOS and drained
        val n = min(maxLen, count)
        val endOff = tail + n
        if (endOff <= capacityBytes) {
            System.arraycopy(buf, tail, dst, 0, n)
        } else {
            val first = capacityBytes - tail
            System.arraycopy(buf, tail, dst, 0, first)
            System.arraycopy(buf, 0, dst, first, n - first)
        }
        tail = (tail + n) % capacityBytes
        count -= n
        lock.notifyAll()
        n
    }

    fun availableBytes(): Int = synchronized(lock) { count }

    fun markEos() = synchronized(lock) { eos = true; lock.notifyAll(); Unit }

    fun close() = synchronized(lock) { closed = true; lock.notifyAll(); Unit }
}

/** 2 s circular MONO downmix of the decode stream — the spectrum's data
 *  source. Older frames fall off the back; reads outside the window return 0.
 *  INTERNAL: StreamDecoded (public surface) exposes it via its tap.
 *
 *  Round-10 issue 5 (spectrum dies after seek): the spectrum reads at the
 *  track's ABSOLUTE frame index (currentTimeSecs * sampleRate - FFT/2), but
 *  totalWritten counts from zero at tap creation. After a seek the anchor
 *  jumps to the seek offset while the fresh tap still counts from 0, so every
 *  absolute read landed past totalWritten → all zeros → frozen/flat bars.
 *  [originFrames] is the absolute track frame the FIRST pushed sample
 *  represents; readMono maps absolute → tap-relative before windowing. */
internal class MonoTap(private val capacityFrames: Int, val originFrames: Long = 0L) {
    private val ring = ShortArray(capacityFrames)
    private var writePos = 0
    private var totalWritten = 0L

    @Synchronized
    fun push(pcm: ByteArray, off: Int, len: Int, channels: Int) {
        val frames = len / (2 * channels)
        var i = 0
        while (i < frames) {
            var sum = 0
            val base = off + i * 2 * channels
            for (c in 0 until channels) {
                val o = base + c * 2
                val lo = pcm[o].toInt() and 0xFF
                val hi = pcm[o + 1].toInt() and 0xFF
                sum += ((hi shl 8) or lo).toShort().toInt()
            }
            ring[writePos] = (sum / channels).toShort()
            writePos = if (writePos + 1 >= capacityFrames) 0 else writePos + 1
            totalWritten++
            i++
        }
    }

    @Synchronized
    fun readMono(frameStart: Long, count: Int, out: FloatArray) {
        val oldest = totalWritten - capacityFrames
        for (i in 0 until count) {
            // Round-10 issue 5: frameStart is an ABSOLUTE track frame (the
            // spectrum derives it from currentTimeSecs, which includes the
            // seek anchor). Map to tap-relative before windowing — without
            // this, every read after a seek landed past totalWritten.
            val fi = frameStart + i - originFrames
            out[i] = if (fi < 0 || fi < oldest || fi >= totalWritten) 0f
                     else ring[fi.mod(capacityFrames.toLong()).toInt()] / 32768f
        }
    }
}