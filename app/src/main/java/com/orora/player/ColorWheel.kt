package com.orora.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

// ── Round-16 issue 3.d: dependency-free color-wheel picker ─────────────────────
// Canvas hue ring + saturation/brightness square, NO new dependencies (the
// task mandates this for the custom-color dots). The wheel is a pure local
// widget: it seeds its hue/sat/value from `initial` ONCE per open (remember
// without a key, the dialog is recreated when the role changes, so a new
// open always re-seeds), reports every change through onColor (the caller
// applies it live to that role), and never re-seeds mid-drag.
//
// Geometry: a 260dp canvas; the hue band occupies the outer ring (thickness
// ≈11.5% of the width), the SV square is inscribed inside the ring's inner
// circle (side = 0.68 × the inner diameter, so its corners clear the band).
// Hue runs 0° at the TOP, clockwise, the standard wheel layout.

/** Hue-band thickness as a fraction of the canvas width. */
private const val RING_W_FRACTION = 0.115f

/** SV-square side as a fraction of the ring's inner diameter. */
private const val SQ_FRACTION = 0.68f

/** HSV → sRGB (hue 0..360, saturation/value 0..1). Compose exposes NO public
 *  HSV color factory, so the wheel keeps the standard sector algorithm local
 *  (no new dependencies, per the round-16 mandate). */
private fun hsvToColor(h: Float, s: Float, v: Float): Color {
    val hh = (((h % 360f) + 360f) % 360f) / 60f
    val c = v * s
    val x = c * (1f - abs(hh % 2f - 1f))
    val m = v - c
    val (r, g, b) = when (hh.toInt()) {
        0 -> Triple(c, x, 0f)
        1 -> Triple(x, c, 0f)
        2 -> Triple(0f, c, x)
        3 -> Triple(0f, x, c)
        4 -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)   // hh == 5
    }
    return Color(r + m, g + m, b + m)
}

/** RGB → (hue 0..360, saturation 0..1, value 0..1) for seeding the wheel. */
private fun colorToHsv(c: Color): Triple<Float, Float, Float> {
    val r = c.red; val g = c.green; val b = c.blue
    val max = maxOf(r, g, b); val min = minOf(r, g, b)
    val d = max - min
    val h = when {
        d < 1e-6f -> 0f
        max == r -> 60f * (((g - b) / d) % 6f)
        max == g -> 60f * (((b - r) / d) + 2f)
        else -> 60f * (((r - g) / d) + 4f)
    }
    val s = if (max < 1e-6f) 0f else d / max
    return Triple(((h % 360f) + 360f) % 360f, s.coerceIn(0f, 1f), max.coerceIn(0f, 1f))
}

/** Round-16 issue 3.d: the modal wheel for ONE role (Accent / Spectrum / Peak).
 *  [onColor] fires on every pointer change, the caller writes the normalized
 *  hex to prefs and refreshes, so the picked color applies LIVE to that role.
 *  [onDismiss] closes the dialog (Done / outside tap / back). */
@Composable
fun ColorWheelDialog(
    title: String,
    initial: Color,
    onColor: (Color) -> Unit,
    onDismiss: () -> Unit,
) {
    // Seed ONCE per open, remember{} without a key holds the seed for the
    // dialog's lifetime; live write-through updates the app behind the wheel
    // but must never re-seed it mid-drag (that would snap the indicator back).
    val seed = remember { colorToHsv(initial) }
    var hue by remember { mutableFloatStateOf(seed.first) }
    var sat by remember { mutableFloatStateOf(seed.second) }
    var bri by remember { mutableFloatStateOf(seed.third) }
    val current = hsvToColor(hue, sat, bri)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = true),
    ) {
        Column(
            modifier = Modifier
                .background(WheelDialogBackground, RoundedCornerShape(20.dp))
                .border(1.dp, WheelDialogBorder, RoundedCornerShape(20.dp))
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = title,
                color = WheelDialogTitle,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(14.dp))
            ColorWheelCanvas(hue = hue, sat = sat, bri = bri) { h, s, v ->
                hue = h; sat = s; bri = v
                onColor(hsvToColor(h, s, v))
            }
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                // Live swatch of the wheel's current color (no hex text, the
                // round-16 rule: the dots/wheel ARE the value).
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .background(current, RoundedCornerShape(8.dp))
                        .border(1.dp, WheelDialogBorder, RoundedCornerShape(8.dp)),
                )
                TextButton(onClick = onDismiss) {
                    Text("Done", color = WheelDialogAccent, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/** The wheel itself: hue ring (drawn as 360 one-degree arcs) + SV square +
 *  two indicator dots. One gesture surface drives both regions: a press/drag
 *  inside the ring band sets hue (keeping sat/bri), inside the square sets
 *  sat/value (keeping hue). */
@Composable
private fun ColorWheelCanvas(
    hue: Float,
    sat: Float,
    bri: Float,
    onChange: (Float, Float, Float) -> Unit,
) {
    // rememberUpdatedState: the pointerInput block is keyed on Unit and would
    // otherwise capture the FIRST composition's values/lambda forever.
    val hueState = rememberUpdatedState(hue)
    val satState = rememberUpdatedState(sat)
    val briState = rememberUpdatedState(bri)
    val onChangeState = rememberUpdatedState(onChange)

    Canvas(
        modifier = Modifier
            .size(260.dp)
            .pointerInputWheel(hueState, satState, briState, onChangeState)
    ) {
        val w = size.width
        val cx = w / 2f; val cy = size.height / 2f
        val ringW = w * RING_W_FRACTION
        val ringInner = w / 2f - ringW

        // Hue ring, the arc path is inset by half the stroke width so the
        // band spans exactly [ringInner, ringOuter] inside the canvas.
        val stroke = Stroke(width = ringW, cap = StrokeCap.Butt)
        val arcSize = Size(w - ringW, w - ringW)
        val arcTop = Offset(ringW / 2f, ringW / 2f)
        for (deg in 0 until 360) {
            drawArc(
                color = hsvToColor(deg.toFloat(), 1f, 1f),
                startAngle = deg - 90f,   // 0° at the top, clockwise
                sweepAngle = 1.4f,        // slight overlap kills seam hairlines
                useCenter = false,
                topLeft = arcTop,
                size = arcSize,
                style = stroke,
            )
        }

        // Hue indicator, a white ring dot riding the band's centerline.
        val ha = Math.toRadians((hue - 90f).toDouble())
        val huePathR = (w - ringW) / 2f
        drawCircle(
            color = Color.White,
            radius = ringW * 0.32f,
            center = Offset(cx + (cos(ha) * huePathR).toFloat(), cy + (sin(ha) * huePathR).toFloat()),
            style = Stroke(width = w * 0.016f),
        )

        // SV square, hue base + white→transparent (saturation axis) +
        // transparent→black (value axis) gradients, inscribed in the ring.
        val sq = ringInner * 2f * SQ_FRACTION
        val left = cx - sq / 2f; val top = cy - sq / 2f
        val sqTopLeft = Offset(left, top)
        val sqSize = Size(sq, sq)
        drawRect(hsvToColor(hue, 1f, 1f), sqTopLeft, sqSize)
        drawRect(Brush.horizontalGradient(listOf(Color.White, Color.Transparent)), sqTopLeft, sqSize)
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)), sqTopLeft, sqSize)

        // SV indicator, white ring dot at (saturation, 1-value).
        drawCircle(
            color = Color.White,
            radius = sq * 0.055f,
            center = Offset(left + sat * sq, top + (1f - bri) * sq),
            style = Stroke(width = w * 0.016f),
        )
    }
}

/** Gesture surface for [ColorWheelCanvas]: press or drag anywhere, inside the
 *  SV square → set sat/value (keep hue); inside the ring band → set hue (keep
 *  sat/bri); the dead zone between them is ignored (no jump). Coordinates are
 *  canvas px; the geometry mirrors the draw code exactly. */
private fun Modifier.pointerInputWheel(
    hueState: State<Float>,
    satState: State<Float>,
    briState: State<Float>,
    onChangeState: State<(Float, Float, Float) -> Unit>,
): Modifier = this.pointerInput(hueState, satState, briState, onChangeState) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        fun apply(p: Offset) {
            val w = size.width
            val cx = w / 2f; val cy = size.height / 2f
            val dx = p.x - cx; val dy = p.y - cy
            val dist = sqrt(dx * dx + dy * dy)
            val ringInner = w / 2f - w * RING_W_FRACTION
            val sq = ringInner * 2f * SQ_FRACTION
            val inSquare = abs(p.x - cx) <= sq / 2f && abs(p.y - cy) <= sq / 2f
            if (inSquare) {
                val s = ((p.x - (cx - sq / 2f)) / sq).coerceIn(0f, 1f)
                val v = (1f - (p.y - (cy - sq / 2f)) / sq).coerceIn(0f, 1f)
                onChangeState.value(hueState.value, s, v)
            } else if (dist >= ringInner * 0.92f) {
                // Hue ring: angle → hue, 0° at top, clockwise.
                var deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat() + 90f
                deg = ((deg % 360f) + 360f) % 360f
                onChangeState.value(deg, satState.value, briState.value)
            }
        }
        apply(down.position)
        do {
            val e = awaitPointerEvent()
            val c = e.changes.firstOrNull { it.id == down.id } ?: continue
            if (c.pressed) apply(c.position)
        } while (e.changes.any { it.pressed })
    }
}

// Local tokens (LibrarySheet's are private; the wheel is self-contained).
private val WheelDialogBackground = Color(0xFF101216)
private val WheelDialogBorder = Color(0xFF232C3E)
private val WheelDialogTitle = Color(0xFFE8EDF5)
private val WheelDialogAccent = Color(0xFF00E5FF)