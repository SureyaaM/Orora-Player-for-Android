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
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import kotlin.math.max

/**
 * Minimal mediaPlayback foreground Service + platform MediaSession (issue 7b,
 * android.media.session.MediaSession + framework android.media.MediaMetadata +
 * core-ktx only). Round-12 item 3: the notification moved to the standard
 * system media stack (framework Notification.MediaStyle + session token; see
 * buildNotification). Started when
 * playback begins, stopped when the queue drains or the player stops. The
 * session exposes play/pause/next/prev/stop so the notification and any system
 * media controls drive the same graph the Activity uses (via PlaybackController
 * below).
 *
 * Round-2 fixes: real position in PlaybackState refreshed ~1/sec while playing,
 * framework MediaMetadata (title/artist parsed from the filename), a Stop
 * action, and self-stop when the Activity/controller goes away with playback
 * finished (queue drained, MainActivity also stops us explicitly).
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
         *  notification/session actions through it. Null when no UI is bound.
         *  Round-14 issue 2: custom setter, every non-null binding is ALSO
         *  recorded in [lastController] (below) so onTaskRemoved can still reach
         *  the AudioGraph after the Activity's DisposableEffect has nulled this. */
        @Volatile
        var controller: PlaybackController? = null
            set(value) {
                field = value
                if (value != null) lastController = value
            }

        /** Round-14 issue 2: the last non-null controller EVER bound, the
         *  fallback handle for the recents-swipe kill path (onTaskRemoved).
         *  The Activity nulls [controller] in its DisposableEffect onDispose,
         *  and the ordering of Activity teardown vs onTaskRemoved is NOT
         *  guaranteed across devices/versions, without this, a swipe that
         *  destroys the Activity first would orphan a playing graph nothing
         *  could stop (the graph is Activity-owned; AudioGraph has no static
         *  handle). Deliberately never nulled on unbind or in onDestroy (same
         *  Activity-owned philosophy as [controller] above): a stale handle
         *  still stops an orphaned graph, and what it can pin is a STOPPED
         *  graph in a process the system reclaims once the service is gone.
         *  A re-bind overwrites it. */
        @Volatile private var lastController: PlaybackController? = null

        /** Live service instance (null when stopped), lets the UI push state
         *  updates without binding. */
        @Volatile private var instance: PlaybackService? = null

        /** Push the current playback state into the notification/session if the
         *  service is alive; no-op otherwise. Cheap, safe to call per state change. */
        fun refresh() { instance?.updatePlaybackState() }

        fun start(context: android.content.Context) {
            // Round-15 (S6): if the service is ALREADY alive, refreshing its
            // state is all the caller needs, re-issuing startForegroundService
            // from the background (the focus-resume path) throws
            // ForegroundServiceStartNotAllowedException on API 31+. The first
            // start() still promotes via onStartCommand's startForeground, so
            // skipping the re-issue changes nothing observable.
            val live = instance
            if (live != null) {
                live.updatePlaybackState()
                return
            }
            val i = Intent(context, PlaybackService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(i)
            else context.startService(i)
        }

        fun stop(context: android.content.Context) {
            context.stopService(Intent(context, PlaybackService::class.java))
        }

        /** Split a raw filename into (title, artist?), strips audio extensions.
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

    /** Round-15 (E2): (metaKey, playing, accentHex) of the notification as last
     *  posted via nm.notify(). The ticker keeps setPlaybackState at 1 Hz (system
     *  media controls / lockscreen position stay fresh), but the notification's
     *  pixels are a pure function of (title/artist, playing, accent), re-posting
     *  only when that triple changes drops the per-second binder transaction with
     *  identical output. Round-16 issue 3.f added accentHex so a color change
     *  re-renders the card. Null until the first post. */
    private var lastNotifyKey: Triple<String, Boolean, String>? = null

    /** Round-12 item 3: the rasterized record-mark bitmap, cached, used for
     *  the notification largeIcon AND the MediaMetadata METADATA_KEY_ART (the
     *  system media card's art slot). Rasterized once; the vector intrinsics
     *  are 108dp and the framework downsamples for the art slot. */
    private var artBitmapCache: android.graphics.Bitmap? = null
    private fun artBitmap(): android.graphics.Bitmap? =
        artBitmapCache ?: ContextCompat.getDrawable(this, R.drawable.ic_record_mark)?.toBitmap()
            .also { artBitmapCache = it }

    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            val c = controller
            if (c == null || !c.isPlaying()) return
            // Round-15: the SLEEP-TIMER countdown rides this EXISTING 1 s tick
            //, no new thread, no wake lock, battery-neutral. Firing PAUSES
            // playback through the controller (togglePlay → graph.pause +
            // refresh): the service stays foreground and the notification is
            // re-rendered as paused, never stopped, never dismissed. The
            // deadline is consumed (persisted Off) only AFTER the pause
            // landed: togglePlay ignores taps during the load window, and a
            // swallowed fire simply retries on the next tick instead of
            // silently losing the timer. A countdown that expired while the
            // app was dead stays armed in prefs and fires on the first tick
            // after playback resumes (restore-on-relaunch, no extra hooks).
            if (SleepTimer.isDue(this@PlaybackService, System.currentTimeMillis())) {
                c.onPlayPause()
                if (!c.isPlaying()) {
                    SleepTimer.setOff(this@PlaybackService)
                    return   // paused, refresh() already stopped the ticker
                }
            }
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
            // getController() (a MediaController), qualify the companion property.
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
        // a NULL intent with no bound controller, nothing to restore. Do NOT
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
        // NB: controller is Activity-owned; do NOT null it here, the service can
        // be recreated (START_STICKY) while the Activity is still alive.
        super.onDestroy()
    }

    /** Round-14 issue 2: swiping the task away from recents must stop EVERYTHING,
     *  music, notification, service. The system calls this EXACTLY when the user
     *  removes the app's task (swipe / clear-all); it never fires on HOME or
     *  screen-off, so normal background playback is untouched.
     *
     *  Music stops through the controller, the only handle onto the Activity-owned
     *  AudioGraph (its onStop runs graph.stop(): writer thread + AudioTrack die,
     *  then PlaybackService.stop()). The live [controller] binding is nulled by
     *  the Activity's DisposableEffect onDispose and Activity-teardown vs
     *  onTaskRemoved ordering is NOT guaranteed across devices, so fall back to
     *  [lastController] rather than orphan a playing graph. The try/catch covers
     *  a dead Activity's context in the controller's stop path; graph.stop() runs
     *  FIRST inside the controller, so the music dies even if that call fails.
     *
     *  Then unconditional teardown: cancel the record, leave foreground
     *  (STOP_FOREGROUND_REMOVE dismisses the notification), stopSelf. onDestroy
     *  repeats the cancel + releases the session, all idempotent. The ticker
     *  stops re-posting because the controller reports isPlaying=false (and
     *  onDestroy clears all callbacks). START_STICKY semantics for PROCESS DEATH
     *  are untouched (round-3 issue 5's null-intent guard still owns that path);
     *  an explicit stopSelf is never sticky-restarted. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val c = lastController ?: controller
        if (c != null) {
            try { c.onStop() } catch (_: Exception) { }
        }
        (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).cancel(NOTIFICATION_ID)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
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
                // Round-12 item 3: album art, the record-mark raster (no per-track
                // art exists in the library yet), so the system media card shows
                // artwork and the lockscreen/ shade render a full media card.
                .apply { artBitmap()?.let { putBitmap(MediaMetadata.METADATA_KEY_ART, it) } }
                .build()
            session?.setMetadata(meta)
        }
        // Round-15 (E2): only re-post the notification when its content
        // actually changed. Round-16 issue 3.f: the accent color joins the gate
        // (title/artist text, play/pause icon+label, ongoing flag, accent tint),
        // so a color change re-renders the card. While playing the 1 Hz ticker
        // picks it up; the Activity also calls refresh() on settings change.
        val nm = getSystemService(NotificationManager::class.java)
        val accentHex = runCatching { Settings(this).resolvedAccentHex }.getOrDefault("#00E5FF")
        val notifyKey = Triple(metaKey, playing, accentHex)
        if (lastNotifyKey != notifyKey) {
            lastNotifyKey = notifyKey
            nm.notify(NOTIFICATION_ID, buildNotification())
        }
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

    /** Round-16 issue 3.f: the user's LAST-SELECTED accent color as an ARGB int
     *  for the notification tint. Reads the SAME Settings.resolvedAccentHex the
     *  UI tints with, falling back to the app cyan on any parse failure so the
     *  card is never colorless. */
    private fun resolveAccentArgb(): Int {
        val hex = runCatching { Settings(this).resolvedAccentHex }.getOrDefault("#00E5FF")
        return runCatching { android.graphics.Color.parseColor(hex) }
            .getOrDefault(android.graphics.Color.parseColor("#00E5FF"))
    }

    /** Round-16 issue 3.f: a notification action icon tinted with [tint].
     *  android.graphics.drawable.Icon has NO createWithDrawable factory (the
     *  candidates are createWithBitmap/Resource/Uri/Data), so the tinted
     *  vector is rasterized to an ARGB_8888 bitmap at 24dp and wrapped with
     *  Icon.createWithBitmap (API 23+, minSdk is 26). Falls back to the raw
     *  resource if the drawable cannot load. NOTE: on the system MediaStyle
     *  renderer (Android 12+) the platform re-tints action icons itself; this
     *  is the maximum the app-side API allows (reported). */
    private fun tintedActionIcon(resId: Int, tint: Int): android.graphics.drawable.Icon {
        val d = ContextCompat.getDrawable(this, resId)
            ?: return android.graphics.drawable.Icon.createWithResource(this, resId)
        d.mutate().setTint(tint)
        val px = (24 * resources.displayMetrics.density).toInt().coerceAtLeast(1)
        val bmp = android.graphics.Bitmap.createBitmap(px, px, android.graphics.Bitmap.Config.ARGB_8888)
        d.setBounds(0, 0, px, px)
        d.draw(android.graphics.Canvas(bmp))
        return android.graphics.drawable.Icon.createWithBitmap(bmp)
    }

    /** Round-12 items 3+4: the notification is a STANDARD system media card,
     *  framework Notification.MediaStyle bound to the framework MediaSession's
     *  token (see the deviation note at setStyle, androidx.media's MediaStyle
     *  only accepts MediaSessionCompat.Token). Root cause of the MIUI bug: the
     *  old tall custom RemoteViews (orora_notification.xml, ~190dp) was IGNORED
     *  by the shade (plain template, no seekbar/controls) and rendered CROPPED
     *  on the lockscreen. The system media renderer sizes the card correctly on
     *  every device and animates its seekbar straight from PlaybackState
     *  (position refreshed ~1/sec by the ticker below, no custom-view re-post
     *  needed).
     *
     *  KEPT from the custom-view era: the three platform Notification.Action
     *  buttons (prev / play-pause / next, icons ic_notif_*), category "media",
     *  largeIcon, setContentTitle/setContentText as the template fallback,
     *  VISIBILITY_PUBLIC, the EXTRA_COMPACT_ACTIONS bundle (harmless with
     *  MediaStyle), setOngoing(playing) and contentIntent.
     *  Round-11 item 6 still holds: NO "Playing"/"Paused" text anywhere.
     *
     *  Text is handed to the framework UNTRUNCATED: RemoteViews/system text
     *  ellipsizes on code-point boundaries, so multibyte chars and surrogate
     *  pairs survive, the U+FFFD mojibake was a parser-side byte-slice bug
     *  (see Id3.decodeText), fixed at the source, never re-created here. */
    private fun buildNotification(): Notification {
        val c = controller
        val rawTitle = c?.trackTitle() ?: "Orora Player"
        // Round-3 issue 4: embedded ID3 tags win over the filename heuristic.
        val tags = c?.trackTags()
        val (title, artist) = if (tags != null && tags.first.isNotBlank()) tags
                              else splitTitle(rawTitle)
        val playing = c?.isPlaying() ?: false
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        // setLargeIcon takes a BITMAP, not an IconCompat, the cached record-mark
        // raster (Round-12 item 3: same bitmap feeds METADATA_KEY_ART).
        val largeIcon = artBitmap()
        val pi = fun(action: String) = PendingIntent.getService(
            this, action.hashCode(),
            Intent(this, PlaybackService::class.java).setAction(action), flags
        )
        val contentIntent = PendingIntent.getActivity(
            this, 0,
            packageManager.getLaunchIntentForPackage(packageName) ?: Intent(this, MainActivity::class.java),
            flags
        )
        // Round-10 item 2: PLATFORM actions, previous / play-pause (icon+title) /
        // next. These survive MIUI's system-rendered template; setShowActionsIn-
        // CompactView keeps all three visible in the collapsed shade + lockscreen.
        // Round-12 item 3: platform Notification.Action (the builder below is the
        // platform one, see the deviation note at setStyle).
        val accentInt = resolveAccentArgb()
        val prevAction = Notification.Action.Builder(
            tintedActionIcon(R.drawable.ic_notif_prev, accentInt), "Previous", pi(ACTION_PREV)
        ).build()
        val playPauseAction = Notification.Action.Builder(
            tintedActionIcon(if (playing) R.drawable.ic_notif_pause else R.drawable.ic_notif_play, accentInt),
            if (playing) "Pause" else "Play",
            pi(ACTION_PLAY_PAUSE)
        ).build()
        val nextAction = Notification.Action.Builder(
            tintedActionIcon(R.drawable.ic_notif_next, accentInt), "Next", pi(ACTION_NEXT)
        ).build()
        // Round-12 item 3: MediaStyle + the framework session token, the system
        // media renderer (shade AND lockscreen) draws art/title/seekbar/controls
        // itself and sizes them correctly; compact view shows prev(0)/play-pause
        // (1)/next(2), and the seekbar animates from PlaybackState.
        // Round-12 item 3 DEVIATION (reported): FRAMEWORK Notification.MediaStyle +
        // platform Notification.Builder, NOT androidx.media's MediaStyle,
        // javap on the resolved media-1.7.0.aar shows its setMediaSession only
        // accepts android.support.v4.media.session.MediaSessionCompat.Token, and
        // the resolved core's NotificationCompat.Builder.setStyle only accepts
        // NotificationCompat.Style. Item 3 mandates THIS service's framework
        // MediaSession's getSessionToken(), so the platform builder + framework
        // MediaStyle is the combination that actually takes the token, the same
        // system media stack, rendered identically.
        val style = Notification.MediaStyle()
            .setShowActionsInCompactView(0, 1, 2)
        session?.sessionToken?.let { style.setMediaSession(it) }
        val b = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_record)
            .setLargeIcon(largeIcon)
            // Round-16 issue 3.f: tint the notification with the user's accent
            // color. setColor + setColorized is the platform maximum; on Android
            // 12+ the system media renderer may still apply its own theming to
            // the seekbar/controls (a hard platform limit, reported).
            .setColor(accentInt)
            .setColorized(true)
            .setContentIntent(contentIntent)
            // Round-10 item 2: ongoing ONLY while playing, a paused notification
            // stays dismissible; the ticker re-posts it on state changes anyway.
            .setOngoing(playing)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            // Round-10 item 2: category "media" (literal, neither the platform
            // Notification nor NotificationCompat exposes a CATEGORY_MEDIA
            // constant) so system renderers treat it as a media card.
            .setCategory("media")
            // Template fallback (renderers that ignore MediaStyle): title +
            // subtitle carry the same text the card shows. Round-11 item 6:
            // artist only, NO "Playing"/"Paused" text.
            .setContentTitle(title)
            .setContentText(artist ?: "")
            // Round-12 items 3+4: replaces setCustomContentView/setCustomHeadsUp-
            // ContentView (deleted, orora_notification.xml is gone).
            .setStyle(style)
            .addAction(prevAction)
            .addAction(playPauseAction)
            .addAction(nextAction)
            // Round-10 item 2: show all three actions in the collapsed shade +
            // lockscreen; kept alongside MediaStyle (harmless, belt-and-braces
            // for renderers that read the raw extras instead of the style).
            .setExtras(Bundle().apply {
                putIntArray(Notification.EXTRA_COMPACT_ACTIONS, intArrayOf(0, 1, 2))
            })
        return b.build()
    }
}