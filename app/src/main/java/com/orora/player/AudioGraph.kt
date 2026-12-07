package com.orora.player

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import java.io.File
import kotlin.concurrent.thread
import kotlin.math.max
import kotlin.math.min

/** v3 audio graph — MODE_STREAM AudioTrack fed by ONE background writer thread
 *  (round-2 issue 1). The old MODE_STATIC design rebuilt the ENTIRE remaining
 *  PCM (FloatArray copy + float→short + blocking write) on the CALLING thread
 *  for every seek/resume — tens of MB on the UI thread → jank/ANR risk. Now:
 *  PCM16 is converted ONCE per track at load time (on the caller's IO
 *  coroutine, same place as decodeMp3) and cached; seek/resume only move the
 *  writer cursor and restart the daemon writer thread. A generation token
 *  makes stale writers exit at their next chunk boundary; AudioTrack.stop()
 *  unblocks a pending write() immediately.
 *  Position: monotonic clock (SystemClock.elapsedRealtime — immune to NTP/user
 *  clock changes) + playStartMs anchor, never raw PlayerTime — pause holds the
 *  listening position exactly as the round-1 regression requires.
 *  Audio focus: AUDIOFOCUS_GAIN while playing; transient loss pauses + ducking
 *  support; permanent loss pauses and releases focus. */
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

    @Volatile private var decoded: DecodedAudio? = null
    /** PCM16 cache of the decoded track — built once per load, on the IO path. */
    @Volatile private var pcm16: ShortArray? = null
    /** Playback cursor (seek anchor), in frames. */
    private var positionFrames: Int = 0
    private var playStartMs: Long = 0L
    @Volatile var isPlaying: Boolean = false; private set

    // ── stream writer ──
    private var streamTrack: AudioTrack? = null
    private var writerThread: Thread? = null
    @Volatile private var writerRunning = false
    @Volatile private var writerGen = 0

    private companion object {
        const val DUCK_VOLUME = 0.2f
        /** Writer chunk in FRAMES: small enough that pause/seek take effect
         *  within ~50 ms, big enough to keep write() overhead negligible. */
        const val CHUNK_FRAMES = 2048
    }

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

    fun activeDecoded(): DecodedAudio? = decoded

    val durationSecs: Double get() {
        val d = decoded ?: return 0.0
        return d.durationSecs
    }

    val currentTimeSecs: Double get() {
        val d = decoded ?: return 0.0
        if (!isPlaying) return frameTime(positionFrames, d)
        val elapsedMs = SystemClock.elapsedRealtime() - playStartMs
        return min(frameTime(positionFrames, d) + elapsedMs / 1000.0, d.durationSecs)
    }

    private fun frameTime(frame: Int, d: DecodedAudio) = frame.toDouble() / d.sampleRate

    // ── C5: preload cache ─────────────────────────────────────────────────────
    // The NEXT track is decoded while the current plays, so a switch is an
    // instant install (measured before: cold switch = 5.0–5.6 s tap→audio,
    // dominated by MediaCodec decode). Name-keyed: a stale preload simply
    // misses and the normal decode path runs instead. Tracks over 6 minutes
    // skip the cache (heap guard; the app runs with largeHeap).
    private class Preloaded(val name: String, val decoded: DecodedAudio, val pcm16: ShortArray, val tags: Id3Tags?)
    // Round-8 item 1: TWO preload slots, not one. A single next-only slot meant
    // "previous" and every shuffle hop fell back to the ~3 s cold decode path
    // (read → temp file → software decode → PCM16). Slot 0 holds the upcoming
    // NEXT (pre-drawn when shuffle is on), slot 1 the upcoming PREV, so both
    // transport directions install instantly from cache.
    @Volatile private var preload0: Preloaded? = null
    @Volatile private var preload1: Preloaded? = null
    /** ID3 tags of the last-preloaded track, surfaced to the UI on a fast-path
     *  install so notification/lock-screen metadata stays correct (C5). */
    @Volatile private var preloadTags: Id3Tags? = null

    /** Decode + PCM16 [file] into preload slot [slot] (0 or 1) under [name].
     *  IO thread only. Returns false when skipped (decode failure or too long). */
    fun preparePreload(file: File, name: String, slot: Int = 0): Boolean {
        return try {
            val d = decodeMp3(file)
            if (d.durationSecs > 360.0) false
            else {
                val tags = runCatching { Id3Tags.parse(file) }.getOrNull()
                val p = Preloaded(name, d, FloatToShort(d.samples), tags)
                if (slot == 1) preload1 = p else preload0 = p
                true
            }
        } catch (_: Exception) { false }
    }

    /** Install the cached decode for [name] and play it from 0. True if consumed. */
    fun playPreloaded(name: String): Boolean {
        val p = preload0 ?: preload1
        if (p == null || p.name != name) return false
        if (preload0?.name == name) preload0 = null else preload1 = null
        preloadTags = p.tags
        synchronized(this) {
            stopWriter()
            decoded = p.decoded
            pcm16 = p.pcm16
            positionFrames = 0
        }
        requestFocus()
        startStream(0)
        return true
    }

    fun clearPreload() { preload0 = null; preload1 = null; preloadTags = null }

    /** Consume the preload tags (null when the last install was a cold load). */
    fun takePreloadTags(): Id3Tags? { val t = preloadTags; preloadTags = null; return t }

    /** Decode + PCM16-convert a file. MUST be called on an IO thread (the
     *  caller's Dispatchers.IO coroutine) — both steps are heavy. */
    fun loadTrack(file: File): DecodedAudio {
        val t0 = SystemClock.elapsedRealtime()
        val d = decodeMp3(file)
        val t1 = SystemClock.elapsedRealtime()
        val shorts = FloatToShort(d.samples) // once per track, never per seek
        Log.d("OroraLatency", "decode+pcm16 total=${SystemClock.elapsedRealtime() - t0}ms (decode=${t1 - t0}ms) file=${file.name}")
        synchronized(this) {
            if (decoded == null || decoded?.samples !== d.samples) {
                stopWriter()
                decoded = d
                pcm16 = shorts
                positionFrames = 0
                isPlaying = false
            } else {
                throw IllegalStateException("Same track already loaded (${file.name}) — call stop() to switch songs")
            }
        }
        return d
    }

    /** Play the loaded file from the current cursor (replay resets to 0). */
    fun play(file: File? = null) {
        if (file != null && decoded == null) loadTrack(file)
        val d = decoded ?: return
        if (positionFrames >= d.totalFrames) positionFrames = 0
        requestFocus()
        startStream(positionFrames)
    }

    /** User-initiated pause: capture the LISTENING position first, then stop.
     *  Regression-tested: pause at ~5s, resume must continue at ~5s (not 0). */
    fun pause() {
        // C5 latency probe: graph-boundary cost on the monotonic clock.
        val t0 = SystemClock.elapsedRealtime()
        pauseInternal()
        abandonFocus()
        Log.d("OroraLatency", "pause-exit dt=${SystemClock.elapsedRealtime() - t0}ms")
    }

    private fun pauseInternal() {
        val d = decoded
        if (d != null && isPlaying) {
            val secs = currentTimeSecs
            positionFrames = (secs * d.sampleRate).toInt().coerceIn(0, maxOf(d.totalFrames - 1, 1))
        }
        isPlaying = false
        stopWriter()
    }

    fun resume() {
        if (isPlaying || decoded == null) return
        val t0 = SystemClock.elapsedRealtime()
        val d = decoded!!
        if (positionFrames >= d.totalFrames) positionFrames = 0 // replay after natural end
        requestFocus()
        startStream(positionFrames)
        Log.d("OroraLatency", "resume-exit dt=${SystemClock.elapsedRealtime() - t0}ms")
    }

    fun stop() {
        pauseInternal()
        abandonFocus()
        pausedForFocus = false
        positionFrames = 0
        decoded = null
        pcm16 = null
    }

    /** Called when the track plays to its natural end (UI wall-clock poll
     *  detects it). Resets to a stopped state — decoded buffer and PCM16 cache
     *  are KEPT so pressing Play replays from the start. */
    fun finishTrack() {
        pauseInternal()
        positionFrames = 0
    }

    /** Seek: move the cursor. While playing, restart the stream writer from
     *  the new offset — a thread spawn, never a PCM rebuild on this thread. */
    fun seekTo(secs: Double) {
        val d = decoded ?: return
        positionFrames = (secs * d.sampleRate).toInt().coerceIn(0, maxOf(d.totalFrames - 1, 1))
        if (isPlaying) {
            startStream(positionFrames)
        } else {
            playStartMs = SystemClock.elapsedRealtime()
            onProgress?.invoke(frameTime(positionFrames, d).toFloat())
        }
    }

    // ── stream engine ──

    private fun startStream(cursorFrame: Int) {
        val d = decoded ?: return
        val shorts = pcm16 ?: return
        stopWriter()
        if (cursorFrame >= d.totalFrames) {
            onFinished?.let { it() }
            positionFrames = 0
            return
        }
        val ch = maxOf(1, d.channels)
        val chanMask = if (ch >= 2) AudioFormat.CHANNEL_OUT_STEREO else AudioFormat.CHANNEL_OUT_MONO
        val track = AudioTrack.Builder()
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(d.sampleRate)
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
                maxOf(
                    CHUNK_FRAMES * ch * 2 * 4,
                    AudioTrack.getMinBufferSize(d.sampleRate, chanMask, AudioFormat.ENCODING_PCM_16BIT)
                )
            )
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        streamTrack = track
        val gen = ++writerGen
        writerRunning = true
        try {
            track.play()
        } catch (_: Exception) {
        }
        if (ducked) {
            try {
                track.setVolume(DUCK_VOLUME)
            } catch (_: Exception) {
            }
        }
        writerThread = thread(name = "orora-audio-writer", isDaemon = true) {
            var frame = cursorFrame
            var firstLogged = false
            try {
                while (writerRunning && writerGen == gen) {
                    val remaining = d.totalFrames - frame
                    if (remaining <= 0) break
                    val n = min(remaining, CHUNK_FRAMES)
                    val written = track.write(shorts, frame * ch, n * ch)
                    if (written <= 0) break
                    // C5 latency probe: first PCM chunk handed to AudioTrack.
                    if (!firstLogged) { firstLogged = true; Log.d("OroraLatency", "first-sample t=${SystemClock.elapsedRealtime()}") }
                    frame += written / ch
                }
            } catch (_: Exception) {
            }
            if (writerGen == gen) writerRunning = false
        }
        isPlaying = true
        playStartMs = SystemClock.elapsedRealtime()
    }

    /** Stop the writer thread + track. The generation bump makes any in-flight
     *  write loop exit at its next chunk; AudioTrack.stop() unblocks a pending
     *  write() immediately. Safe to call when nothing is running. */
    private fun stopWriter() {
        writerRunning = false
        writerGen++
        val t = writerThread
        writerThread = null
        val tr = streamTrack
        streamTrack = null
        if (tr != null) {
            try {
                tr.stop()
            } catch (_: Exception) {
            }
            if (t != null && t !== Thread.currentThread()) {
                // C5: join + release must NEVER block the calling (UI) thread —
                // pause/resume stay a pure state toggle. The retired writer and
                // its AudioTrack clean themselves up on a daemon thread.
                thread(name = "orora-writer-retire", isDaemon = true) {
                    try { t.join(300) } catch (_: Exception) {}
                    try { tr.release() } catch (_: Exception) {}
                }
            } else {
                try { tr.release() } catch (_: Exception) {}
            }
        }
    }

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

    private fun FloatToShort(buf: FloatArray): ShortArray = ShortArray(buf.size) { i ->
        val v = buf[i] * 32767f
        (if (v > 32767f) 32767 else if (v < -32768f) -32768 else v.toInt()).coerceIn(-32768, 32767).toShort()
    }
}