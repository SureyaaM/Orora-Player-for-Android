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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

// ── Item 16: cold-start splash ───────────────────────────────────────────────
// A PURE overlay: full-screen Box the parent places at the root of the
// composition with visible=true during cold start. It never navigates and
// touches no state outside its parameters — it just plays once and reports
// back through onFinished(). Uses only animation primitives the project
// already ships (animateFloatAsState + tween + graphicsLayer + LaunchedEffect);
// no new dependencies, no Transition machinery.
//
// Choreography (per spec):
//   1. Hold the composed splash ~0.5 s (record mark + wordmark, dead still).
//   2. Exit: the mark DROPS downward while scaling down from the large
//      ~180 dp hero size toward the small card-icon size (~56 dp), with a
//      slight ease-in (cubic-bezier 0.42, 0, 1, 1); the wordmark fades out
//      over the same window.
//   3. onFinished() fires once, after the exit window — the parent then
//      drops the overlay (visible=false) and reveals the app.
private const val SPLASH_HOLD_MS = 500L
private const val SPLASH_EXIT_MS = 520L

/** Hero mark size on the splash; the exit scales it toward [SPLASH_ICON_DP]. */
private const val SPLASH_MARK_DP = 180f

/** Small card-icon target size (~56 dp) the mark shrinks to on exit. */
private const val SPLASH_ICON_DP = 56f

/** Downward travel of the mark during the exit drop (dp). */
private const val SPLASH_DROP_DP = 96f

/** Slight ease-in for the exit (matches the spec's "slight ease-in"). */
private val SplashExitEasing = CubicBezierEasing(0.42f, 0f, 1f, 1f)

@Composable
fun OroraSplash(visible: Boolean, accent: Color, onFinished: () -> Unit) {
    if (!visible) return

    // Exit phase flag: false = hold, true = drop/fade.
    var exiting by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(SPLASH_HOLD_MS)
        exiting = true
        delay(SPLASH_EXIT_MS)
        onFinished()
    }

    // 0 = held, 1 = fully exited. Drives scale, drop offset and wordmark alpha.
    val t by animateFloatAsState(
        targetValue = if (exiting) 1f else 0f,
        animationSpec = tween(durationMillis = SPLASH_EXIT_MS.toInt(), easing = SplashExitEasing),
        label = "ororaSplashExit",
    )

    val heroScale = 1f - t * (1f - SPLASH_ICON_DP / SPLASH_MARK_DP) // 1 → 56/180
    val dropPx = t * SPLASH_DROP_DP // dp; graphicsLayer works in dp units

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF000000)), // deep black stage, same token as the app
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
                        translationY = dropPx
                    },
            )
            Spacer(Modifier.height(24.dp))
            Text(
                text = "ORORA PLAYER",
                color = accent,
                fontSize = 28.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.18.em,
                modifier = Modifier.graphicsLayer { alpha = 1f - t },
            )
        }
    }
}
