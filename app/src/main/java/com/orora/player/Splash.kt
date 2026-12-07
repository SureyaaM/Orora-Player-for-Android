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
private const val SPLASH_EXIT_MS = 620L

/** Hero mark size on the splash; the exit scales it toward [SPLASH_ICON_DP]. */
private const val SPLASH_MARK_DP = 180f

/** Exit target size = the portrait card's turntable tile (76dp, ControlPill). */
private const val SPLASH_ICON_DP = 76f

/** Slight ease-in for the exit (matches the spec's "slight ease-in"). */
private val SplashExitEasing = CubicBezierEasing(0.42f, 0f, 1f, 1f)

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
        delay(SPLASH_EXIT_MS)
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

    val heroScale = 1f - t * (1f - SPLASH_ICON_DP / SPLASH_MARK_DP) // 1 → 76/180
    // Travel: screen center → tile center, eased with the same t (px units —
    // graphicsLayer translates in pixels).
    val tx = exitCenterX?.floatValue ?: -1f
    val ty = exitCenterY?.floatValue ?: -1f
    val travelX = if (tx > 0f && ownW.floatValue > 0f) (tx - ownW.floatValue / 2f) * t else 0f
    val travelY = if (ty > 0f && ownH.floatValue > 0f) (ty - ownH.floatValue / 2f) * t else 0f

    // Wordmark fades out in the first third of the exit; the stage (black)
    // fades over the last ~28% so the mark dissolves onto the live player.
    val wordAlpha = 1f - (t / 0.34f).coerceIn(0f, 1f)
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