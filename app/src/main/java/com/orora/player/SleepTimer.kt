package com.orora.player

import android.content.Context

/**
 * Round-15: the SLEEP TIMER state holder.
 *
 * Deliberately NOT part of [Settings] (whose prefs class is owned elsewhere):
 * this keeps its OWN SharedPreferences namespace ("orora_sleep") so the timer
 * survives sheet close AND app kill, and is restored on service start /
 * relaunch without touching any other file's prefs. Every mutation is written
 * with commit() — NOT apply() — because the requirement is that a kill right
 * after selection never loses the timer (same reasoning as
 * Settings.cacheDurations).
 *
 * Three states, exactly matching the Options dropdown:
 *   MODE_OFF           — no timer (default; "Off" clears everything)
 *   MODE_END_OF_TRACK  — pause when the CURRENT track finishes, WITHOUT
 *                        auto-advancing. Consumed by AudioGraph at the
 *                        track's natural end (see its writerLoop hook).
 *   MODE_COUNTDOWN     — pause at an absolute wall-clock deadline
 *                        (deadlineMs). Fired by PlaybackService from its
 *                        EXISTING 1 s ticker — no new threads, no wake
 *                        locks, battery-neutral.
 *
 * Firing semantics (requirement): the timer PAUSES playback — it never stops
 * the service and never kills the notification. Both fire paths consume the
 * timer (persist it back to OFF) so the Options row flips to "Off" on its
 * next live re-read.
 */
object SleepTimer {
    const val MODE_OFF = 0
    const val MODE_END_OF_TRACK = 1
    const val MODE_COUNTDOWN = 2

    private const val PREFS_NAME = "orora_sleep"
    private const val KEY_MODE = "mode"
    private const val KEY_DEADLINE = "deadlineMs"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** Current mode — cheap in-memory read after first access. */
    fun mode(context: Context): Int = prefs(context).getInt(KEY_MODE, MODE_OFF)

    /** Wall-clock (epoch ms) deadline — only meaningful in MODE_COUNTDOWN. */
    fun deadlineMs(context: Context): Long = prefs(context).getLong(KEY_DEADLINE, 0L)

    fun isActive(context: Context): Boolean = mode(context) != MODE_OFF

    /** "Off" — clears any timer (mode + deadline). */
    fun setOff(context: Context) = persist(context, MODE_OFF, 0L)

    fun setEndOfTrack(context: Context) = persist(context, MODE_END_OF_TRACK, 0L)

    fun setCountdown(context: Context, deadlineEpochMs: Long) =
        persist(context, MODE_COUNTDOWN, deadlineEpochMs)

    private fun persist(context: Context, mode: Int, deadline: Long) {
        // commit() — NOT apply(): the selection must survive an abrupt process
        // kill. Runs on the main thread from UI taps / the 1 s ticker; the
        // write is two keys, so the sync disk cost is negligible.
        prefs(context).edit()
            .putInt(KEY_MODE, mode)
            .putLong(KEY_DEADLINE, deadline)
            .commit()
    }

    /** Remaining countdown time in ms (0 when not counting down). Clamped at
     *  zero so a passed-deadline timer never shows a negative "time left". */
    fun timeLeftMs(context: Context, nowMs: Long): Long =
        if (mode(context) == MODE_COUNTDOWN) (deadlineMs(context) - nowMs).coerceAtLeast(0L) else 0L

    /** AudioGraph hook: returns true (and persists OFF) when the "End of this
     *  track" timer was armed — the caller then PAUSES at the track's natural
     *  end instead of auto-advancing. false = timer not armed / already
     *  consumed; the caller proceeds with the normal advance path. */
    fun consumeEndOfTrack(context: Context): Boolean {
        if (mode(context) != MODE_END_OF_TRACK) return false
        setOff(context)
        return true
    }

    /** Service hook (PEEK — does NOT consume): true when a COUNTDOWN timer
     *  has reached its wall-clock deadline. The ticker pauses playback FIRST
     *  and persists OFF ([setOff]) only once the pause actually landed —
     *  togglePlay ignores taps during the load window, so consuming before
     *  the pause would silently eat the deadline if that tap were swallowed.
     *  A deadline that passed while the app was dead stays armed and fires on
     *  the first tick after playback resumes — the restore-on-relaunch path. */
    fun isDue(context: Context, nowMs: Long): Boolean =
        mode(context) == MODE_COUNTDOWN && nowMs >= deadlineMs(context)

    /** "27:14" / "1:05:00" — the Options row's live time-left label. */
    fun formatLeft(ms: Long): String {
        val totalSecs = ms / 1000
        val h = totalSecs / 3600
        val m = (totalSecs % 3600) / 60
        val s = totalSecs % 60
        return if (h > 0) String.format("%d:%02d:%02d", h, m, s)
        else String.format("%02d:%02d", m, s)
    }
}