package com.orora.player

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// ── Round-10 issue 10: macOS record-swap choreography (TransportStrip.swift
// TurntableState 177-251). Exact timeline ported 1:1 — the needle lifts to
// 0.55, returns to parked, the OLD record slides out left in two eased steps
// (-0.55 → -1), jumps unseen to +1 (the NEW record, off-deck right) and
// slides in (1 → 0.45 → 0), then the needle settles 0.45 → 0. The platter
// ring stays fixed to the deck while the record slides over it. Music keeps
// playing underneath; the sequence is one cancellable job, so a fast skip
// cancels mid-flight and never shows two records. settle() = first-ever play
// of a session (needle 1 → 0, easeInOut 0.25 s). rest() = stop/idle (needle
// → 1 easeOut 0.3 s, slide = 0, rotation = 0). Spin stays the Android
// envelope (72°/s CCW full speed) — the macOS 200°/s constant rate is NOT
// ported; only the swap choreography is, per the brief.
private val SwapEaseOut = CubicBezierEasing(0f, 0f, 0.58f, 1f)     // SwiftUI .easeOut
private val SwapEaseInOut = CubicBezierEasing(0.42f, 0f, 0.58f, 1f) // SwiftUI .easeInOut

// One cancellable job owns the needle/slide choreography; `kind` lets the
// playback-transition effect tell a swap (owns the needle until it lands)
// from a settle/rest (which a play/pause transition may cancel).
private class SwapSeq {
    var job: Job? = null
    var kind: String = ""   // "swap" | "settle" | "rest" | ""
}

// ── Round-5 change 2: wood-grain plinth ──────────────────────────────────────
// Warm brown base with deterministic pseudo-random grain streaks — subtle and
// premium, NOT cartoonish. All geometry is precomputed ONCE per canvas size
// (fixed seed → identical grain across recompositions and orientations), so
// the per-frame cost is a handful of drawPath calls over cached Paths.
// Round-7: the full-bleed WIDE-panel variant is gone — R1 makes the turntable
// a small square album-art tile inside the seek-bar window, so only the square
// deck plinth remains (textures/colors exactly as approved).
private val WoodBase = Color(0xFF5C4030)
private val GrainDark = Color(0xFF38261A).copy(alpha = 0.55f)
private val GrainLight = Color(0xFF8A6A4E).copy(alpha = 0.30f)
private val BevelDark = Color(0xFF241710).copy(alpha = 0.9f)
private val BevelLight = Color(0xFF9A7A5C).copy(alpha = 0.25f)
// Round-12 item 6: the swap placeholder's cream platter face (#F2E8D5 — no
// existing cream constant in the deck palette, so the spec hex is literal).
private val CreamPlatter = Color(0xFFF2E8D5)
// Round-12 item 6: the placeholder's spindle dot — the deck's darkest tone.
private val SpindleBlack = Color(0xFF1A1A1A)

private class PlinthCache {
    var w = -1f
    var h = -1f
    val base = Path()
    val grainDark = Path()
    val grainLight = Path()
    val bevelInner = Path()
}

private fun buildPlinth(cache: PlinthCache, w: Float, h: Float, s: Float) {
    cache.w = w; cache.h = h
    val inset = s * 0.02f
    val r = s * 0.10f
    val rect = Rect(inset, inset, w - inset, h - inset)
    cache.base.apply { reset(); addRoundRect(RoundRect(rect, r, r)) }
    // Inner bevel highlight: same idea, inset a touch further.
    val bi = s * 0.055f
    val ir = r * 0.72f
    val irect = Rect(bi, bi, w - bi, h - bi)
    cache.bevelInner.apply { reset(); addRoundRect(RoundRect(irect, ir, ir)) }
    // Deterministic pseudo-random grain: vertical wavy streaks smoothed with
    // quadratics; ~22% of them lighter (figure sheen), the rest darker grain.
    val rnd = Random(0x5CA4B0L)
    cache.grainDark.reset(); cache.grainLight.reset()
    val innerW = w - 2 * inset
    val topY = inset + s * 0.03f
    val botY = h - inset - s * 0.03f
    val spanY = botY - topY
    val n = 13
    for (i in 0 until n) {
        val fx = ((i + 0.5f) / n + (rnd.nextFloat() - 0.5f) * 0.55f / n).coerceIn(0.03f, 0.97f)
        val baseX = inset + innerW * fx
        val amp = s * (0.008f + rnd.nextFloat() * 0.016f)
        val phase = rnd.nextFloat() * (2 * PI).toFloat()
        val waves = 3.5f + rnd.nextFloat() * 2.5f
        val path = if (rnd.nextFloat() < 0.22f) cache.grainLight else cache.grainDark
        path.moveTo(baseX, topY)
        val steps = 6
        for (k in 1..steps) {
            val t = k.toFloat() / steps
            // Streaks span topY..botY exactly — never past the plinth edge.
            val y = topY + spanY * t
            val x = baseX + sin(phase + t * waves * PI.toFloat()) * amp * (0.5f + t)
            val midT = t - 0.5f / steps
            val cx = baseX + sin(phase + midT * waves * PI.toFloat()) * amp * (0.5f + midT)
            val cy = topY + spanY * midT
            path.quadraticBezierTo(cx, cy, x, y)
        }
    }
}

/**
 * Turntable — the transport identity of the Orora Player desktop app, ported to
 * Android (handoff §3 W4-9 + Wave 5 needle rework).
 *
 * WHY a turntable and not a generic play glyph: the vinyl + tonearm is the
 * app's transport metaphor on desktop, and the Wave 5 lesson carries over —
 * the needle is a 0..1 position where 1 = PARKED, the arm tip resting fully
 * OFF the disc rim at idle. The old placeholder kept the tip "stuck on the
 * record" at rest, which read as a frozen player. Spin is COUNTER-CLOCKWISE
 * (user preference from the desktop session).
 *
 * Geometry is normalized from the verified 52 pt desktop deck: disc center
 * (24, 26) with rim R = 17 (platter ~65% of the deck, centered slightly left
 * to leave room for the arm); tonearm pivot (48, 8), arm length 31.4,
 * θ = 157° − 70°·needle. needle=0 → tip at r ≈ 12 (mid-groove); needle=1 →
 * tip at r ≈ 25, clear of the rim. Only the disc rotates — the arm is static
 * except for the ±5° gyro nudge, which applies to the ARM ONLY so tilt never
 * masquerades as spin (the old placeholder's chief complaint).
 *
 * Perf (issue 12): the gyro value is read INSIDE the Canvas draw scope from a
 * FloatState, so ~16 Hz sensor writes redraw only this canvas instead of
 * recomposing the whole ControlPill subtree. The public Float overload is kept
 * for API stability; callers with a live sensor state should use the
 * FloatState overload below.
 *
 * Round-7 (R1): the turntable is now a SMALL SQUARE icon (album-art tile)
 * near the song name — the caller sizes it (~64-88dp) and clips its corners
 * to the seek-bar window's radius. The full-bleed wide-panel mode is gone.
 * The spin/needle envelope re-arms RELIABLY on every isPlaying transition
 * (LaunchedEffect key) AND every track change: the caller remounts the
 * composable with `key(trackName)`, which resets speed/needle and restarts
 * the dt loop — previously a track change that never flipped isPlaying (fast
 * load batched in one frame, or repeat-one) left the envelope frozen.
 */
@Composable
fun Turntable(isPlaying: Boolean, accent: Color, gyroTilt: Float, modifier: Modifier = Modifier) {
    val state = remember { mutableFloatStateOf(gyroTilt) }
    androidx.compose.runtime.SideEffect { state.floatValue = gyroTilt }
    Turntable(isPlaying, accent, state, modifier)
}

/** State-based overload: `gyroTilt` is read in the draw scope only — sensor
 *  updates invalidate this canvas, never the caller's composition. Takes the
 *  read-only FloatState interface so callers can hand over their
 *  MutableFloatState directly. */
@Composable
fun Turntable(isPlaying: Boolean, accent: Color, gyroTilt: FloatState, modifier: Modifier = Modifier,
              trackId: Long = 0) {
    // Disc angle in degrees; negative steps = counter-clockwise.
    var angle by remember { mutableFloatStateOf(0f) }

    // Spin-up/spin-down envelope (0..1) and needle position (1 = parked, 0 = mid-groove),
    // eased by exponential decay in the same dt loop — the app only carries
    // animation-core, and two damped values need no Transition machinery.
    // τ≈0.16 s → spin settles in ~0.5 s; τ≈0.22 s → needle drop/lift in ~0.7 s.
    // Round-15 item 3: seed the envelope from the CURRENT transport state.
    // The landscape seek-bar window is an AnimatedVisibility — hiding it
    // removes this composable from composition, so re-showing it (tap or
    // swipe-up) mounts a FRESH Turntable. The old fixed seeds (speed 0,
    // needle parked at 1) made every re-mount replay the spin-up plus the
    // needle drop "off the track" while the music kept playing. Seeding
    // from isPlaying starts a re-mount during playback ALREADY settled
    // (needle on the groove, disc at speed). The needle now leaves the
    // track ONLY on the two sanctioned triggers: an isPlaying transition
    // (the dt loop below eases it on pause/play) or the track-change swap.
    var speed by remember { mutableFloatStateOf(if (isPlaying) 1f else 0f) }
    var needle by remember { mutableFloatStateOf(if (isPlaying) 0f else 1f) }
    // Round-10 item 10: macOS record-swap choreography (TransportStrip.swift
    // TurntableState.swap(), 177-251). The OLD round-7 swap only lifted the
    // needle for 120ms — "the record is not being changed". Now the record
    // itself leaves the deck and a new one slides in under a lifted needle
    // while the music keeps playing. `slide` is deck-widths of horizontal
    // offset (-1 = fully out left, +1 = fully out right, 0 = on deck); the
    // swap job owns needle+slide while it runs and is cancellable, so a fast
    // skip cancels mid-flight and never shows two records.
    var slide by remember { mutableFloatStateOf(0f) }
    var swapRunning by remember { mutableStateOf(false) }
    var firstSwap by remember { mutableStateOf(true) }
    val swapScope = rememberCoroutineScope()
    val swapJob = remember { arrayOfNulls<Job>(1) }
    // Optimization (feedback round 7): backgrounded → the spin/needle loop
    // parks entirely; on return it re-arms from the current envelope state.
    var active by remember { mutableStateOf(true) }
    val lifeOwner = LocalLifecycleOwner.current
    DisposableEffect(lifeOwner) {
        val obs = LifecycleEventObserver { _, e ->
            active = e == Lifecycle.Event.ON_START || e == Lifecycle.Event.ON_RESUME
        }
        lifeOwner.lifecycle.addObserver(obs)
        active = lifeOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        onDispose { lifeOwner.lifecycle.removeObserver(obs) }
    }
    LaunchedEffect(trackId) {
        if (firstSwap) { firstSwap = false; return@LaunchedEffect }
        swapJob[0]?.cancel()
        if (trackId == 0L) {
            // Round-10 item 10: STOP/IDLE is a REST, not a swap. Swapping on
            // trackId->0 ran the out-slide while the EOF handler restored the
            // loaded track, cancelling mid-jump and leaving the deck EMPTY
            // until the next play. macOS rest(): record back to center,
            // needle parks off-disc (easeOut 0.3 s).
            slide = 0f
            swapRunning = true
            swapJob[0] = swapScope.launch {
                val from = needle
                val steps = 18
                for (k in 1..steps) {
                    needle = from + (1f - from) * SwapEaseOut.transform(k.toFloat() / steps)
                    delay(16L)
                }
                needle = 1f
                swapRunning = false
            }
            return@LaunchedEffect
        }
        swapRunning = true
        swapJob[0] = swapScope.launch {
            // Exact macOS timeline — durations and easings verbatim from
            // TransportStrip.swift swap(): needle lifts to 0.55 and parks, the
            // OLD record slides out left in two eased steps, jumps unseen to +1
            // (the NEW record off-deck right), slides in (1 → 0.45 → 0) while
            // the needle half-drops, then settles onto the groove.
            suspend fun tweenNeedle(target: Float, ms: Int, ease: Easing) {
                val from = needle
                val steps = max(1, ms / 16)
                for (k in 1..steps) {
                    needle = from + (target - from) * ease.transform(k.toFloat() / steps)
                    delay(16L)
                }
                needle = target
            }
            suspend fun tweenSlide(target: Float, ms: Int, ease: Easing) {
                val from = slide
                val steps = max(1, ms / 16)
                for (k in 1..steps) {
                    slide = from + (target - from) * ease.transform(k.toFloat() / steps)
                    delay(16L)
                }
                slide = target
            }
            tweenNeedle(0.55f, 80, SwapEaseOut)
            tweenNeedle(1f, 80, SwapEaseOut)
            tweenSlide(-0.55f, 100, SwapEaseInOut)
            tweenSlide(-1f, 100, SwapEaseInOut)
            slide = 1f
            tweenSlide(0.45f, 100, SwapEaseOut)
            tweenNeedle(0.45f, 100, SwapEaseInOut)
            tweenSlide(0f, 100, SwapEaseOut)
            tweenNeedle(0f, 80, SwapEaseInOut)
            tweenNeedle(0f, 80, SwapEaseInOut)
            swapRunning = false
        }
    }

    // dt-scaled loop (same pattern as the visualizer loops): ~60 fps ticks,
    // delta-time clamped to [0, 1/15] s on a MONOTONIC clock so a paused
    // composition can't jump and NTP/clock changes can't produce negatives
    // (issue 13). Exits once fully decayed and idle; keyed on isPlaying, so
    // every play/pause transition spawns a fresh coroutine that re-arms the
    // envelope from the CURRENT speed/needle. The swap lift rides the same
    // loop with a faster τ so the needle clears the groove in ~120ms.
    LaunchedEffect(isPlaying, active) {
        if (!active) return@LaunchedEffect
        var lastMs = SystemClock.elapsedRealtime()
        val targetSpeed = if (isPlaying) 1f else 0f
        while (isActive) {
            val nowMs = SystemClock.elapsedRealtime()
            val dt = ((nowMs - lastMs) / 1000.0).coerceIn(0.0, 1.0 / 15.0).toFloat()
            lastMs = nowMs
            val kSpeed = (1.0 - Math.exp(-dt / 0.16)).toFloat()
            // Round-10 item 10: while the swap job runs it OWNS needle+slide;
            // the envelope only re-arms needle between swaps (play/pause settle).
            val targetNeedle = if (isPlaying) 0f else 1f
            val tauNeedle = 0.22
            val kNeedle = (1.0 - Math.exp(-dt / tauNeedle)).toFloat()
            speed += (targetSpeed - speed) * kSpeed
            if (!swapRunning) needle += (targetNeedle - needle) * kNeedle
            if (speed > 0.002f) {
                angle = (angle - speed * 72f * dt) % 360f   // CCW at ~72°/s full speed
                if (angle < 0f) angle += 360f
            }
            // Exit ONLY when paused AND fully settled (disc stopped, needle
            // parked). While playing the loop must keep running so the disc
            // spins — never exit on the playing branch.
            if (!isPlaying && speed <= 0.002f && needle >= 0.998f) break
            delay(16L)
        }
    }

    // Round-5 change 2: precomputed wood-grain geometry — rebuilt only when the
    // canvas size changes (plain class, NOT snapshot state: writing it during
    // draw must never invalidate the composition).
    val plinthCache = remember { PlinthCache() }
    // Round-15 (E3): the tonearm quad is rebuilt EVERY frame from the live
    // needle angle — allocate the Path ONCE and mutate it in place (reset +
    // rebuild), same pattern as SpectrumPathCache in MainActivity. Identical
    // geometry per frame, zero per-frame allocation.
    val armPath = remember { Path() }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val s = min(w, h)
        if (s < 8f) return@Canvas   // too small to render anything legible

        // ── Normalized deck geometry (fractions of the 52 pt desktop box) ──
        // Square tile: the deck maps into the full canvas, keeping the verified
        // desktop proportions (disc slightly left of center, arm upper-right).
        val discC = Offset(s * 0.46f, h * 0.5f)   // platter, slightly left of center
        val discR = s * 0.327f                    // rim ≈ 17/52
        val labelR = discR * 0.30f                // center label

        // ── Wood-grain plinth (square bounding frame — drawn FIRST, the deck
        // sits on it like vinyl on a wooden base). Per-frame cost: base fill +
        // two grain strokes over cached Paths (+ two bevel strokes).
        if (plinthCache.w != w || plinthCache.h != h) {
            buildPlinth(plinthCache, w, h, s)
        }
        drawPath(plinthCache.base, WoodBase)
        val grainW = max(0.5f, s * 0.012f)
        val grainW2 = max(0.5f, s * 0.01f)
        drawPath(plinthCache.grainDark, GrainDark, style = Stroke(width = grainW, cap = StrokeCap.Round))
        drawPath(plinthCache.grainLight, GrainLight, style = Stroke(width = grainW2, cap = StrokeCap.Round))
        // Bevel frame: dark outer edge + light inner highlight.
        drawPath(plinthCache.base, BevelDark, style = Stroke(width = max(0.75f, s * 0.022f)))
        drawPath(plinthCache.bevelInner, BevelLight, style = Stroke(width = max(0.5f, s * 0.01f)))

        // ── Round-11 item 7: light circle (platter visible) when record is off-deck ──
        // Round-12 item 6: was WHITE @ 0.85 — now CREAM (#F2E8D5, same alpha so
        // the wood still reads through) with a small BLACK spindle dot dead
        // center, so the empty deck reads as a real label-less platter instead
        // of a blank white hole. Dot diameter ≈ 8% of the disc diameter
        // (radius = discR * 0.08 → diameter 0.16·discR ≈ 8% of 2·discR).
        // Swap choreography timing is untouched (round-11's <1s smooth swap).
        if (slide != 0f) {
            // When record is sliding out/in, draw the platter so the turntable looks empty
            drawCircle(
                color = CreamPlatter.copy(alpha = 0.85f),
                radius = discR * 0.95f,
                center = discC
            )
            // Spindle dot — near-black, centered on the platter.
            drawCircle(
                color = SpindleBlack,
                radius = discR * 0.08f,
                center = discC
            )
        }

        // ── Spinning platter (everything below rotates around the disc center) ──
        // Round-10 item 10: on a track change the record SLIDES over the deck
        // (slide = deck-widths of offset); clipped to the plinth so it vanishes
        // past the deck edge exactly like the macOS 52pt deck clip.
        clipPath(plinthCache.base) {
        translate(slide * s * 0.85f, 0f) {
        rotate(angle, pivot = discC) {
            // Disc body — EXACTLY #000000 deep-black vinyl (round-5 change 2);
            // the faint rim stroke keeps the edge readable against the wood.
            drawCircle(color = Color(0xFF000000), radius = discR, center = discC)
            drawCircle(
                color = Color.White.copy(alpha = 0.14f), radius = discR, center = discC,
                style = Stroke(width = max(0.5f, s * 0.01f)),
            )
            // Concentric grooves: subtle LIGHTER rings over the pure black —
            // visible but quiet. 9 thin rings from just outside the label to
            // ~92% of the rim, alpha drifting 0.07 → 0.13 outward.
            val grooveW = max(0.5f, s * 0.008f)
            for (i in 0 until 9) {
                val f = i / 8f
                val r = labelR + (discR * 0.92f - labelR) * f
                drawCircle(
                    color = Color.White.copy(alpha = 0.07f + 0.06f * f), radius = r, center = discC,
                    style = Stroke(width = grooveW),
                )
            }
            // Accent label with a thin darker edge.
            drawCircle(color = accent, radius = labelR, center = discC)
            drawCircle(
                color = Color.Black.copy(alpha = 0.35f), radius = labelR, center = discC,
                style = Stroke(width = max(0.5f, s * 0.008f)),
            )
            // Single subtle marker — a short white tick just past the label edge,
            // so rotation is actually visible against the concentric grooves.
            drawLine(
                color = Color.White.copy(alpha = 0.5f),
                start = Offset(discC.x, discC.y - labelR * 1.05f),
                end = Offset(discC.x, discC.y - labelR * 1.4f),
                strokeWidth = max(1f, s * 0.02f),
                cap = StrokeCap.Round,
            )
            // Spindle: black dot with a thin white ring, dead center.
            drawCircle(color = Color.Black, radius = s * 0.026f, center = discC)
            drawCircle(
                color = Color.White.copy(alpha = 0.6f), radius = s * 0.04f, center = discC,
                style = Stroke(width = max(0.5f, s * 0.009f)),
            )
        }
        }   // slide translate
        }   // plinth clip

        // ── Tonearm (static except the gyro nudge — never inherits disc spin) ──
        // Sensor read happens HERE, in the draw scope: no composition invalidation.
        val tilt = min(1f, max(-1f, gyroTilt.floatValue)) // defensive clamp
        // B1: θ = 157° − 70°·needle — the CUE position sits comfortably OVER
        // the disc (tip ≈ 56% of the disc radius from center) instead of hugging
        // the rim (old 165° put it at ≈ 82% — "too close to the disc edge").
        // needle=1 → 87°: still parks clear of the R ≈ 17 rim (r ≈ 27).
        // Gyro adds at most ±5° to the ARM only.
        val thetaDeg = 157f - 70f * needle + tilt * 5f
        val theta = thetaDeg * (PI.toFloat() / 180f)
        val pivot = Offset(s * 0.923f, h * 0.154f)      // upper-right of the deck box (48, 8)/52
        val armLen = s * 0.604f                         // 31.4/52
        val dir = Offset(cos(theta), sin(theta))        // canvas y-down, matches desktop
        val perp = Offset(-dir.y, dir.x)
        val tip = pivot + dir * armLen

        // Slightly tapered arm: filled quad, wide at the pivot, narrow at the tip.
        val baseHalf = armLen * 0.055f
        val tipHalf = armLen * 0.028f
        val a = pivot + perp * baseHalf
        val b = tip + perp * tipHalf
        val c = tip - perp * tipHalf
        val d = pivot - perp * baseHalf
        // Round-15 (E3): in-place mutation of the remembered Path (was a fresh
        // Path().apply{} per frame). Same vertices, same draw call.
        armPath.reset()
        armPath.moveTo(a.x, a.y)
        armPath.lineTo(b.x, b.y)
        armPath.lineTo(c.x, c.y)
        armPath.lineTo(d.x, d.y)
        armPath.close()
        drawPath(armPath, Color(0xFF8A94A6))

        // Headshell: brighter block over the last ~20% of the arm, with an
        // accent needle point at the very tip.
        drawLine(
            color = Color.White.copy(alpha = 0.55f),
            start = pivot + dir * (armLen * 0.8f),
            end = tip,
            strokeWidth = armLen * 0.09f,
            cap = StrokeCap.Round,
        )
        drawCircle(color = accent, radius = max(1f, s * 0.022f), center = tip)

        // Pivot hub: grey base with a black center pin.
        drawCircle(color = Color(0xFF8A94A6), radius = s * 0.05f, center = pivot)
        drawCircle(color = Color.Black, radius = s * 0.02f, center = pivot)
    }
}