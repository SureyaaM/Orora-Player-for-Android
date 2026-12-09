package com.orora.player

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.runtime.FloatState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

// ── Item 16 (round 7) + item 5 (round 8): cold-start splash ──────────────────
// A PURE overlay: full-screen Box the parent places at the root of the
// composition with visible=true during cold start. It never navigates and
// touches no state outside its parameters — it just plays once and reports
// back through onFinished(). Uses only animation primitives the project
// already ships (animateFloatAsState + tween + graphicsLayer + LaunchedEffect);
// no new dependencies, no Transition machinery.
//
// Choreography (round-8 item 5, verbatim): the mark shows centered with the
// wordmark, then "animates to become small and drop down to the lower left
// corner (and become the record player animation)" as ONE smooth seamless
// transition — the mark shrinks from the 180dp hero size to the card tile's
// 76dp WHILE traveling diagonally into the tile's published center, the
// wordmark fades early, and the black stage fades out over the last fifth of
// the exit so the live turntable (already spinning underneath) is what the
// mark dissolves into. No cut, no bare re-appearance.
private const val SPLASH_HOLD_MS = 500L
private const val SPLASH_EXIT_MS = 680L

/** Hero mark size on the splash; the exit scales it toward [SPLASH_ICON_DP]. */
private const val SPLASH_MARK_DP = 180f

/** Exit target size = the portrait card's turntable tile (76dp, ControlPill). */
private const val SPLASH_ICON_DP = 76f

// Round-10 issue 1 (overshrink): ic_record_mark is a 108-unit vector whose
// WOOD PLINTH spans only units 18..90 — the visible mark is 72/108 of the
// box. Scaling the 180dp box by SPLASH_ICON_DP/SPLASH_MARK_DP landed the
// VISIBLE mark at 180 × (72/108) × (76/180) ≈ 51dp, i.e. PAST the 76dp card
// tile, so the hand-off popped (mark shrinks small, live turntable reappears
// bigger). The morph target must equal the CARD ICON'S on-screen scale:
// scale the box so the visible plinth ends exactly at SPLASH_ICON_DP.
private const val MARK_FILL = 72f / 108f
private const val SPLASH_TARGET_SCALE = SPLASH_ICON_DP / (SPLASH_MARK_DP * MARK_FILL) // ≈ 0.633

/** Round-9 item 1 (smoothness): the old curve was a PURE ease-in (0.42,0,1,1)
 *  — slow start, MAXIMUM speed at the end, so the mark slammed into the tile
 *  at full velocity right as the stage faded: an abrupt, "not smooth" landing.
 *  Material-standard decelerate (0.4,0,0.2,1) instead: the drop starts with
 *  intent and EASES INTO the tile centre, coming to rest exactly where the
 *  live turntable tile is — the mark settles into its destination before the
 *  stage dissolve completes. No cut, no mid-flight disappearance. */
private val SplashExitEasing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)

@Composable
fun OroraSplash(
    visible: Boolean,
    accent: Color,
    onFinished: () -> Unit,
    // Round-8 item 5: root-space center of the portrait card's turntable tile,
    // published by ControlPill. Null (e.g. landscape) → the mark just shrinks
    // in place and the stage fades.
    exitCenterX: FloatState? = null,
    exitCenterY: FloatState? = null,
) {
    if (!visible) return

    // Exit phase flag: false = hold, true = shrink/travel/fade.
    var exiting by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(SPLASH_HOLD_MS)
        exiting = true
        // +60 ms: the tween starts one frame after `exiting` flips — wait for
        // it to fully settle before removing the overlay (round-9 item 1).
        delay(SPLASH_EXIT_MS + 60)
        onFinished()
    }

    // 0 = held, 1 = fully exited. Drives scale, travel and alphas.
    val t by animateFloatAsState(
        targetValue = if (exiting) 1f else 0f,
        animationSpec = tween(durationMillis = SPLASH_EXIT_MS.toInt(), easing = SplashExitEasing),
        label = "ororaSplashExit",
    )

    // Own size (px) so the center→tile translation can be computed in dp.
    val ownW = remember { mutableFloatStateOf(0f) }
    val ownH = remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current

    // Round-10 issue 1: target scale compensates for the vector's 72/108
    // plinth fill so the VISIBLE mark lands exactly on the 76dp tile (never
    // below it — the tween is monotonic, the coerce is a hard floor).
    val heroScale = (1f - t * (1f - SPLASH_TARGET_SCALE)).coerceAtLeast(SPLASH_TARGET_SCALE) // 1 → 0.633
    // Travel: screen center → tile center, eased with the same t (px units —
    // graphicsLayer translates in pixels).
    val tx = exitCenterX?.floatValue ?: -1f
    val ty = exitCenterY?.floatValue ?: -1f
    val travelX = if (tx > 0f && ownW.floatValue > 0f) (tx - ownW.floatValue / 2f) * t else 0f
    val travelY = if (ty > 0f && ownH.floatValue > 0f) (ty - ownH.floatValue / 2f) * t else 0f

    // Wordmark fades out in the first third of the exit (round-9: slightly
    // earlier, so the name is gone WHILE the record is still shrinking —
    // matches "the name disappears while the record player reduces in size");
    // the stage (black) fades over the last ~28% so the mark dissolves onto
    // the live player.
    val wordAlpha = 1f - (t / 0.30f).coerceIn(0f, 1f)
    val stageAlpha = 1f - ((t - 0.72f) / 0.28f).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned {
                ownW.floatValue = it.size.width.toFloat()
                ownH.floatValue = it.size.height.toFloat()
            }
            .background(Color(0xFF000000).copy(alpha = stageAlpha)), // deep black stage, same token as the app
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Image(
                painter = painterResource(R.drawable.ic_record_mark),
                contentDescription = null,
                modifier = Modifier
                    .size(SPLASH_MARK_DP.dp)
                    .graphicsLayer {
                        scaleX = heroScale
                        scaleY = heroScale
                        translationX = travelX
                        translationY = travelY
                    },
            )
            Spacer(Modifier.height(24.dp))
            Text(
                text = "ORORA PLAYER",
                color = accent,
                fontSize = 28.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.18.em,
                modifier = Modifier.graphicsLayer { alpha = wordAlpha },
            )
        }
    }
}