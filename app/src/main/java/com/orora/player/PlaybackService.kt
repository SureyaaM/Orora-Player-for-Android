package com.orora.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import kotlin.math.max

/**
 * Minimal mediaPlayback foreground Service + platform MediaSession (issue 7b —
 * NO new dependencies: android.media.session.MediaSession + framework
 * android.media.MediaMetadata + core-ktx NotificationCompat only). Started when
 * playback begins, stopped when the queue drains or the player stops. The
 * session exposes play/pause/next/prev/stop so the notification and any system
 * media controls drive the same graph the Activity uses (via PlaybackController
 * below).
 *
 * Round-2 fixes: real position in PlaybackState refreshed ~1/sec while playing,
 * framework MediaMetadata (title/artist parsed from the filename), a Stop
 * action, and self-stop when the Activity/controller goes away with playback
 * finished (queue drained — MainActivity also stops us explicitly).
 *
 * AudioFocus lives in AudioGraph; this service only surfaces state.
 */
class PlaybackService : Service() {

    companion object {
        const val CHANNEL_ID = "orora_playback"
        const val NOTIFICATION_ID = 42
        const val ACTION_PLAY_PAUSE = "com.orora.player.PLAY_PAUSE"
        const val ACTION_NEXT = "com.orora.player.NEXT"
        const val ACTION_PREV = "com.orora.player.PREV"
        const val ACTION_STOP = "com.orora.player.STOP"

        private val AUDIO_EXTENSIONS = setOf("mp3", "flac", "m4a", "aac", "ogg", "opus", "wav", "mp4", "mka")

        /** Set by the Activity while it is resumed; the service routes
         *  notification/session actions through it. Null when no UI is bound. */
        @Volatile var controller: PlaybackController? = null

        /** Live service instance (null when stopped) — lets the UI push state
         *  updates without binding. */
        @Volatile private var instance: PlaybackService? = null

        /** Push the current playback state into the notification/session if the
         *  service is alive; no-op otherwise. Cheap — safe to call per state change. */
        fun refresh() { instance?.updatePlaybackState() }

        fun start(context: android.content.Context) {
            val i = Intent(context, PlaybackService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(i)
            else context.startService(i)
        }

        fun stop(context: android.content.Context) {
            context.stopService(Intent(context, PlaybackService::class.java))
        }

        /** Split a raw filename into (title, artist?) — strips audio extensions.
         *  Round-3 issue 4: the library convention is 'Title - Artist ...', so
         *  split on the FIRST ' - ': head=title, tail=artist. Used only as the
         *  FALLBACK when a track carries no embedded ID3v2 tags. */
        fun splitTitle(raw: String): Pair<String, String?> {
            var name = raw.trim()
            val dot = name.lastIndexOf('.')
            if (dot > 0 && name.substring(dot + 1).lowercase() in AUDIO_EXTENSIONS) {
                name = name.substring(0, dot)
            }
            name = name.replace('_', ' ').trim()
            if (name.isEmpty()) return "Orora Player" to null
            val dash = name.indexOf(" - ")
            return if (dash > 0 && dash < name.length - 3) {
                name.substring(0, dash).trim() to name.substring(dash + 3).trim()
            } else {
                name to null
            }
        }
    }

    /** Interface the Activity implements so notification actions map onto the graph. */
    interface PlaybackController {
        fun onPlayPause()
        fun onNext()
        fun onPrev()
        fun onStop()
        fun trackTitle(): String
        fun isPlaying(): Boolean
        /** Current position in ms, or -1 when unknown. Default keeps older
         *  implementers source-compatible. */
        fun positionMs(): Long = -1L
        /** Total duration in ms, or -1 when unknown. */
        fun durationMs(): Long = -1L
        /** Round-3 issue 4: embedded ID3v2 (title, artist?) of the current
         *  track, or null when the file carries no readable tags (the service
         *  then falls back to the filename heuristic). Default keeps older
         *  implementers source-compatible. */
        fun trackTags(): Pair<String, String?>? = null
    }

    private var session: MediaSession? = null
    private var lastMetaTitle: String? = null

    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            val c = controller
            if (c == null || !c.isPlaying()) return
            updatePlaybackState()
            handler.postDelayed(this, 1000L)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        createChannel()
        session = MediaSession(this, "Orora Player").apply {
            // NB: `controller` inside this apply{} resolves to MediaSession's own
            // getController() (a MediaController) — qualify the companion property.
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() { PlaybackService.controller?.onPlayPause() }
                override fun onPause() { PlaybackService.controller?.onPlayPause() }
                override fun onSkipToNext() { PlaybackService.controller?.onNext() }
                override fun onSkipToPrevious() { PlaybackService.controller?.onPrev() }
                override fun onStop() { PlaybackService.controller?.onStop() }
            })
            isActive = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Round-3 issue 5: a START_STICKY restart after process death delivers
        // a NULL intent with no bound controller — nothing to restore. Do NOT
        // promote to foreground (that would post a zombie 'Paused' notification
        // with dead controls); cancel any leftover record and stop immediately.
        if (intent == null && controller == null) {
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).cancel(NOTIFICATION_ID)
            stopSelf()
            return START_NOT_STICKY
        }
        when (intent?.action) {
            ACTION_PLAY_PAUSE -> controller?.onPlayPause()
            ACTION_NEXT -> controller?.onNext()
            ACTION_PREV -> controller?.onPrev()
            ACTION_STOP -> {
                // Stop the graph too, not just the service (issue 3).
                controller?.onStop()
                stopSelf()
                return START_NOT_STICKY
            }
        }
        // Promote to foreground immediately (required within 5s of startForegroundService).
        ServiceCompat.startForeground(
            this, NOTIFICATION_ID, buildNotification(),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
        )
        updatePlaybackState()
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        instance = null
        // The 1 Hz notify() re-post decouples the record from the foreground-service
        // lifecycle, so a stopped service would otherwise leave a stale 'Paused'
        // notification with live controls (round-2 issue 2). Cancel explicitly.
        (getSystemService(NOTIFICATION_SERVICE) as android.app.NotificationManager)
            .cancel(NOTIFICATION_ID)
        session?.isActive = false
        session?.release()
        session = null
        // NB: controller is Activity-owned; do NOT null it here — the service can
        // be recreated (START_STICKY) while the Activity is still alive.
        super.onDestroy()
    }

    /** Call after any playback state change while the service is alive. */
    fun updatePlaybackState() {
        val c = controller ?: return
        val playing = c.isPlaying()
        val state = if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED
        val pos = c.positionMs()
        val dur = c.durationMs()
        session?.setPlaybackState(
            PlaybackState.Builder()
                .setState(
                    state,
                    if (pos >= 0) pos else PlaybackState.PLAYBACK_POSITION_UNKNOWN,
                    1f
                )
                .setBufferedPosition(if (dur > 0) dur else PlaybackState.PLAYBACK_POSITION_UNKNOWN)
                .setActions(
                    PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
                    PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_SKIP_TO_NEXT or
                    PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_STOP
                ).build()
        )
        // Framework MediaMetadata (issue 3 + round-3 issue 4): prefer embedded
        // ID3v2 tags; fall back to the 'Title - Artist' filename heuristic.
        val rawTitle = c.trackTitle()
        val tags = c.trackTags()
        val (title, artist) = if (tags != null && tags.first.isNotBlank()) tags
                              else splitTitle(rawTitle)
        val metaKey = title + "\u0000" + (artist ?: "")
        if (metaKey != lastMetaTitle) {
            lastMetaTitle = metaKey
            val meta = MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                .apply { if (artist != null) putString(MediaMetadata.METADATA_KEY_ARTIST, artist) }
                .apply { if (dur > 0) putLong(MediaMetadata.METADATA_KEY_DURATION, dur) }
                .build()
            session?.setMetadata(meta)
        }
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIFICATION_ID, buildNotification())
        // Keep position fresh ~1/sec while playing (issue 3).
        if (playing) {
            handler.removeCallbacks(ticker)
            handler.postDelayed(ticker, 1000L)
        } else {
            handler.removeCallbacks(ticker)
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "Playback", NotificationManager.IMPORTANCE_LOW)
                )
            }
        }
    }

    /** Item 9: the ongoing media notification, rebuilt as a proper media card —
     *  large icon = the record-player mark, title = song name, second line =
     *  artist · status, a horizontal progress bar (max = duration, progress =
     *  position, refreshed by the SAME ~1 Hz ticker that drives PlaybackState,
     *  so no new update mechanism), and icon+text action buttons Previous /
     *  Play-Pause / Next, each a PendingIntent onto the existing service
     *  actions. Plain NotificationCompat + IconCompat (core-ktx already in the
     *  graph — NO new dependencies; media3/androidx-media stay removed).
     *
     *  Text is handed to the framework UNTRUNCATED: RemoteViews/system text
     *  ellipsizes on code-point boundaries, so multibyte chars and surrogate
     *  pairs survive — the U+FFFD mojibake was a parser-side byte-slice bug
     *  (see Id3.decodeText), fixed at the source, never re-created here. */
    private fun buildNotification(): Notification {
        val c = controller
        val rawTitle = c?.trackTitle() ?: "Orora Player"
        // Round-3 issue 4: embedded ID3 tags win over the filename heuristic.
        val tags = c?.trackTags()
        val (title, artist) = if (tags != null && tags.first.isNotBlank()) tags
                              else splitTitle(rawTitle)
        val playing = c?.isPlaying() ?: false
        val pos = c?.positionMs() ?: -1L
        val dur = c?.durationMs() ?: -1L
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        // setLargeIcon takes a BITMAP, not an IconCompat — rasterize the vector
        // mark once per notification build (vector intrinsics are 108dp; the
        // framework downsamples for the card's art slot).
        val largeIcon = ContextCompat.getDrawable(this, R.drawable.ic_record_mark)?.toBitmap()
        // Progress seekbar state, computed up front: determinate while the
        // duration is known, indeterminate while playing without one, flat zero
        // when paused with unknown duration (a frozen half-bar reads as glitch).
        val progressMax = if (dur > 0) dur.toInt() else 0
        val progressCur = if (dur > 0) pos.coerceIn(0L, dur).toInt() else 0
        val progressIndeterminate = dur <= 0L && playing
        val pi = fun(action: String) = PendingIntent.getService(
            this, action.hashCode(),
            Intent(this, PlaybackService::class.java).setAction(action), flags
        )
        // Round-9 item 8: fill the custom RemoteViews card — art + title/artist,
        // ONE long seek bar flanked by elapsed (left) and total (right) labels.
        // Round-10 item 2: the in-layout prev/play-pause/next button row is GONE
        // from orora_notification.xml — MIUI drops custom-view controls, so the
        // buttons now ride as PLATFORM actions (below) which the system renders
        // in the shade/lockscreen no matter what the custom view does.
        val rv = android.widget.RemoteViews(packageName, R.layout.orora_notification)
        rv.setTextViewText(R.id.orora_notif_title, title)
        // Round-11 item 6: subtitle shows artist only (no "Playing"/"Paused" text —
        // user infers state from the play/pause icon in the notification controls).
        rv.setTextViewText(R.id.orora_notif_subtitle, artist ?: "")
        // BUG FIX (round-9): RemoteViews.setProgressBar is (id, MAX, progress,
        // indeterminate) — the old call passed them swapped, so max=position
        // and the bar rendered empty/wrong ("seek bar missing").
        rv.setProgressBar(R.id.orora_notif_progress, progressMax, progressCur, progressIndeterminate)
        rv.setTextViewText(R.id.orora_notif_elapsed, formatTimeMs(if (pos >= 0) pos else 0L))
        rv.setTextViewText(R.id.orora_notif_total, if (dur > 0) formatTimeMs(dur) else "")
        // Round-11 item 6: wire the in-layout icon buttons to the same service actions
        // as the platform notification actions. On MIUI the custom view controls may be
        // dropped by the system template, but on non-MIUI devices they provide a richer UI.
        rv.setOnClickPendingIntent(R.id.orora_notif_prev, pi(ACTION_PREV))
        rv.setOnClickPendingIntent(R.id.orora_notif_play_pause, pi(ACTION_PLAY_PAUSE))
        rv.setOnClickPendingIntent(R.id.orora_notif_next, pi(ACTION_NEXT))
        // Set the correct play/pause icon based on current state
        rv.setImageViewResource(
            R.id.orora_notif_play_pause,
            if (playing) R.drawable.ic_notif_pause else R.drawable.ic_notif_play
        )
        val contentIntent = PendingIntent.getActivity(
            this, 0,
            packageManager.getLaunchIntentForPackage(packageName) ?: Intent(this, MainActivity::class.java),
            flags
        )
        // Round-10 item 2: PLATFORM actions — previous / play-pause (icon+title) /
        // next. These survive MIUI's system-rendered template; setShowActionsIn-
        // CompactView keeps all three visible in the collapsed shade + lockscreen.
        val prevAction = NotificationCompat.Action(
            R.drawable.ic_notif_prev, "Previous", pi(ACTION_PREV)
        )
        val playPauseAction = NotificationCompat.Action(
            if (playing) R.drawable.ic_notif_pause else R.drawable.ic_notif_play,
            if (playing) "Pause" else "Play",
            pi(ACTION_PLAY_PAUSE)
        )
        val nextAction = NotificationCompat.Action(
            R.drawable.ic_notif_next, "Next", pi(ACTION_NEXT)
        )
        val b = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_record)
            .setLargeIcon(largeIcon)
            .setContentIntent(contentIntent)
            // Round-10 item 2: ongoing ONLY while playing — a paused notification
            // stays dismissible; the ticker re-posts it on state changes anyway.
            .setOngoing(playing)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            // Round-10 item 2: category "media" (literal — NotificationCompat
            // exposes no CATEGORY_MEDIA constant) so system renderers treat it
            // as a media card.
            .setCategory("media")
            // Template fallback (MIUI/system renderers ignore the custom view):
            // title + subtitle carry the same text the card shows.
            .setContentTitle(title)
            .setContentText(artist ?: "")
            // Round-9 item 8: the custom RemoteViews card IS the notification —
            // NO DecoratedCustomViewStyle. The decorated wrapper added the
            // system's own art slot (the SECOND logo at the right corner) and
            // rescaled the custom card (the missing seek bar).
            .setCustomContentView(rv)
            .setCustomHeadsUpContentView(rv)
            .addAction(prevAction)
            .addAction(playPauseAction)
            .addAction(nextAction)
            // Round-10 item 2: show all three actions in the collapsed shade +
            // lockscreen. The core AAR resolved in this build lacks the
            // setShowActionsInCompactView convenience, so replicate exactly
            // what it does internally: an int array of action indices under
            // Notification.EXTRA_COMPACT_ACTIONS ("android.compactActions"),
            // which the framework notification renderer reads.
            .addExtras(Bundle().apply {
                putIntArray(Notification.EXTRA_COMPACT_ACTIONS, intArrayOf(0, 1, 2))
            })
        return b.build()
    }

    /** Round-9 item 8: m:ss for the elapsed/total labels flanking the bar. */
    private fun formatTimeMs(ms: Long): String {
        if (ms <= 0L) return ""
        val s = ms / 1000
        return "%d:%02d".format(s / 60, s % 60)
    }
}