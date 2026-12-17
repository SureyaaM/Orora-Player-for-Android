package com.orora.player

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.util.Log
import android.Manifest
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import android.os.Build
import android.os.SystemClock
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.hardware.SensorManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.StrokeCap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Edge-to-edge: the deep black stage bleeds under the system bars (M3 + API 35).
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Issue 6: system bars are ALWAYS dark, no light/white nav bar clashing
        // with the black stage. Re-asserted whenever bars show/hide below.
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        // Issue 7b: ask for notification permission once at startup (result ignored,
        // the media session works regardless; the notification just may not show).
        // Round-8: also ask for the audio library read permission, without it the
        // MediaStore query silently returns zero rows on API 33+ (the manifest
        // declares it, but dangerous permissions still need a runtime request).
        val startupPerms = mutableListOf(Manifest.permission.POST_NOTIFICATIONS)
        startupPerms += if (Build.VERSION.SDK_INT >= 33)
            Manifest.permission.READ_MEDIA_AUDIO
        else
            Manifest.permission.READ_EXTERNAL_STORAGE
        requestPermissions(startupPerms.toTypedArray(), 4711)
        setContent { OroraApp() }
    }
}

// ── Round-10 issue 7: landscape keep-awake ─────────────────────────────────────
// While music is playing AND orientation is landscape, keep the screen on like
// a video player. Clear the flag when paused/stopped or when switching to
// portrait (portrait must follow system screen-timeout). Driven from
// OroraApp's LaunchedEffect(landscape, isPlaying) below.
private fun updateKeepScreenOn(activity: Activity?, landscape: Boolean, isPlaying: Boolean) {
    val window = activity?.window ?: return
    if (landscape && isPlaying) {
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    } else {
        window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
}

/** Round-14 issue 3: ACTION_OPEN_DOCUMENT_TREE that ACTUALLY requests a
 *  persistable grant. androidx.activity's built-in OpenDocumentTree contract
 *  (verified in activity-1.9.2 bytecode) builds the intent WITHOUT
 *  FLAG_GRANT_PERSISTABLE_URI_PERMISSION, so the takePersistableUriPermission
 *  call after the pick threw SecurityException, the runCatching swallowed it,
 *  and the grant died with the process. Every relaunch then failed the SAF
 *  scan and showed the false "Folder access revoked" snack even though the
 *  folder still rendered from cache. No new dependencies: this is a plain
 *  ActivityResultContract over the framework intent. */
private class OpenTreePersistable : ActivityResultContract<Unit, Uri?>() {
    override fun createIntent(context: Context, input: Unit): Intent =
        Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
            )
        }

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? =
        if (resultCode == Activity.RESULT_OK) intent?.data else null
}

private const val BAND_COUNT = 25          // landscape (unchanged, phone photos confirmed it clean)
private const val BAND_COUNT_PORTRAIT = 20 // round-9 item 4: portrait drops to 20 bands
// Round-12 item 8: max CONSECUTIVE auto-skips past unplayable tracks before
// playback stops and the error message stands, a fully-corrupt library
// dead-ends once instead of looping through every bad file forever.
private const val MAX_AUTO_SKIPS = 3
// Round-14 issue 4: bounds for the MediaMetadataRetriever duration fill. The
// fill walks AT MOST MAX_DURATION_FILL tracks (the SAF scan itself caps a tree
// at 5000, so this is never unbounded) and publishes + persists every
// DURATION_FILL_CHUNK of them, so queue rows fill progressively and a process
// kill only loses the in-flight chunk.
private const val MAX_DURATION_FILL = 5000
private const val DURATION_FILL_CHUNK = 40
// Round-9 item 6: the spectrum physics are FIXED, the Hold/Fall sliders are
// gone from Themes. Values = the old persisted defaults (desktop peak-hang).
private const val FIXED_HANG_MS = 250L
private const val FIXED_ACCEL = 0.55
private const val FFT_SIZE = 2048
private const val MIN_HZ: Float = 20f
private const val MAX_HZ: Float = 20000f
// Round-6 E7: the dead NORM_MAGNITUDE constant is removed, the only
// normalization is norm = FFT_SIZE * refAmp (desktop Spectrum.swift:279).

// Shared tokens (docs/redesign-options.md, black stage + tonal dark greys).
// macOS fidelity (REPORT.md §0): card surface = the macOS panel #101216 (was
// #12141A, too light); primary text = #E8EDF5 (macOS Sidebar.swift:91).
private val Surface = Color(0xFF101216)
private val CardBorder = Color(0xFF23262C)
private val TextPrimary = Color(0xFFE8EDF5)
private val TextMuted = Color(0xFF8A94A8) // C6: macOS muted text (REPORT §0)
// macOS faint/meta color #5A6478 (REPORT §0, durations/counts/headers).
// Replaces the WCAG-lifted #7A8699 per the fidelity reference; the darker
// sheet bg (#08090B) restores most of the contrast.
private val TextFaint = Color(0xFF5A6478)
// macOS sidebar bg: panel@50% over black = #08090B (sheet panels).
private val SheetPanel = Color(0xFF08090B)

/** Round-6 override 6 (Orora Player): FIXED HEAD TRUNCATION, keep as many leading
 *  characters as fit the window, then a single trailing ellipsis (the most
 *  important info is at the START of a song title). Code-point safe: cuts on
 *  character boundaries so emoji (surrogate pairs) are never split mid-glyph.
 *  The char budget is the FIRST-FRAME fallback; the width-aware variant below
 *  takes over once the title's pixel width is measured. Replaces the round-5
 *  middle-ellipsis everywhere AND the round-5 portrait marquee (Orora Player does
 *  not like the scrolling title), card, pill, and queue rows all use this. */
internal fun headEllipsis(text: String, maxChars: Int): String {
    if (text.codePointCount(0, text.length) <= maxChars) return text
    val end = text.offsetByCodePoints(0, maxOf(1, maxChars - 1))
    return text.substring(0, end) + "…"
}

/** Round-6 override 6: WIDTH-aware head truncation. Compose 1.6.8 has no
 *  TextMeasurer and no new dependencies are allowed, so this measures leading
 *  candidates with the framework android.text.TextPaint (the SAME conservative
 *  letterSpacing-aware measurer as the round-3 fix, kept per spec) and
 *  binary-searches the largest leading budget that fits the available pixel
 *  width INCLUDING the ellipsis. Result: no overflow, no double-ellipsis,
 *  emoji-safe. Falls back to the char-budget helper until width is known (>0). */
@Composable
internal fun rememberWidthHeadEllipsis(style: TextStyle): (String, Float) -> String {
    val paint = rememberTitlePaint(style)
    // Named val (NOT a bare trailing lambda, Kotlin would parse it as a
    // second trailing lambda of the apply{} call above).
    return remember(paint) {
        val measure: (String, Float) -> String =
            { text, maxWidthPx -> headEllipsisWidth(text, paint, maxWidthPx) }
        measure
    }
}

/** Shared conservative TextPaint measurement: letterSpacing-aware (round-3
 *  issue 1) and mapped to the typeface Compose actually renders. It
 *  OVERESTIMATES Compose's layout width, safe for truncation (never
 *  overflows) and for marquee crop detection (worst case: a title that
 *  just-barely fits scrolls anyway, which is harmless). */
@Composable
private fun rememberTitlePaint(style: TextStyle): android.text.TextPaint {
    val density = LocalDensity.current
    return remember(style, density) {
        android.text.TextPaint().apply {
            textSize = style.fontSize.value * density.density
            val fw = style.fontWeight ?: FontWeight.Medium
            // Round-3 issue 1: measure with the typeface Compose ACTUALLY
            // renders. The platform font mapping is "sans-serif-medium" for
            // weight 500-600 (a real medium face, NOT synthetic bold; bold
            // is wider and skews the binary search), real bold for 700+,
            // normal otherwise.
            val tf = when {
                fw >= FontWeight.Bold ->
                    android.graphics.Typeface.create(android.graphics.Typeface.SANS_SERIF, android.graphics.Typeface.BOLD)
                fw >= FontWeight.Medium ->
                    android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
                else -> android.graphics.Typeface.SANS_SERIF
            } ?: android.graphics.Typeface.SANS_SERIF
            typeface = tf
            isFakeBoldText = false
            isAntiAlias = true
            // Round-3 issue 1: M3 styles carry letterSpacing (titleMedium
            // 0.15sp, bodyMedium 0.25sp) that the old measurer ignored, so
            // measureText UNDERestimated Compose's real width, the candidate
            // overflowed the Box, and TextOverflow.Ellipsis fired as a
            // backstop → double ellipsis + mangled extension. android
            // TextPaint wants an EM RATIO: styleSpacing(sp)/fontSize(sp).
            val sizeSp = style.fontSize.value
            letterSpacing = if (sizeSp > 0f) style.letterSpacing.value / sizeSp else 0f
        }
    }
}

/** Round-6 override 6: width-aware HEAD truncation core, same conservative
 *  letterSpacing-aware TextPaint and ~5% slack as the old middle-ellipsis path
 *  (round-3 issue 1), but the candidate keeps the LEADING characters and
 *  appends a single ellipsis. Binary-searches the largest leading budget that
 *  fits; emoji-safe; the candidate always fits so the Ellipsis backstop can
 *  never fire (no double '…' on rendered pixels). */
private fun headEllipsisWidth(text: String, paint: android.text.TextPaint, maxWidthPx: Float): String {
    val limit = maxWidthPx * 0.95f
    if (paint.measureText(text) <= limit) return text
    val ell = "…"
    if (limit <= paint.measureText(ell)) return ell
    val totalCps = text.codePointCount(0, text.length)
    fun candidate(budgetCps: Int): String {
        val end = text.offsetByCodePoints(0, minOf(maxOf(1, budgetCps), totalCps))
        return text.substring(0, end) + ell
    }
    var lo = 1; var hi = totalCps - 1; var best = 1
    while (lo <= hi) {
        val mid = (lo + hi) / 2
        if (paint.measureText(candidate(mid)) <= limit) { best = mid; lo = mid + 1 } else hi = mid - 1
    }
    return candidate(best)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OroraApp() {
    val context = LocalContext.current
    val config = LocalConfiguration.current
    val landscape = config.screenWidthDp > config.screenHeightDp
    val graph = remember { AudioGraph(context) }
    val scope = rememberCoroutineScope()
    var settings by remember { mutableStateOf(Settings(context)) }
    // Settings properties read live from prefs; re-reading into a fresh instance is the
    // recomposition trigger after a mutation.
    fun refreshSettings() {
        settings = Settings(context)
        // Round-16 issue 3.f: propagate color changes to the notification. The
        // service re-posts only when the accent actually changed (no-op if the
        // service is not alive or no controller is bound).
        PlaybackService.refresh()
    }
    fun mutateSettings(block: (Settings) -> Unit) { val s = Settings(context); block(s); settings = s }

    var trackName by remember { mutableStateOf("No Track selected") }
    var isPlaying by remember { mutableStateOf(false) }
    var progressSecs by remember { mutableStateOf(0f) }
    var durationSecs by remember { mutableStateOf(0f) }
    var snackMsg by remember { mutableStateOf<String?>(null) }
    // Round-12 item 8: the transient snack can carry ONE optional tap action.
    // Set together with snackMsg; cleared when the snack auto-hides, and the
    // renderer only shows the action chip while both are present.
    // Round-16 issue 5: the "Folder access revoked, tap to reconnect" pairing
    // is GONE, folder-grant state never rides a top snack anymore (see
    // folderIssues below); the mechanism stays for any future action snack.
    var snackAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    // Round-16 issue 5: SAF folder URIs whose persistable grant is GENUINELY
    // lost (checked against contentResolver.persistedUriPermissions at scan /
    // load-failure time). Surfaced ONLY inside the Folders UI (a "Reconnect
    // needed" row with a Reconnect button), the user NEVER sees a revoked-
    // grant snack again. The old reconnectFolders late-bound hook is deleted
    // with the snacks that used it; the Folders UI calls treePicker directly.
    val folderIssues = remember { mutableStateOf(setOf<String>()) }
    // R4: ONE emerging-sheet surface for queue + options, a custom panel that
    // slides out from UNDER the seek-bar window (Z: spectrum < sheet < card),
    // two detents (midway ≈50%, full leaving a top sliver where the pushed
    // spectrum's bottom stays visible), spring snaps, pull-down-to-close.
    // sheetProgress: 0 closed · 0.5 midway · 1 full. sheetKind: 0 none · 1 queue · 2 options.
    var sheetKind by remember { mutableIntStateOf(0) }
    val sheetProgress = remember { Animatable(0f) }
    // Round-12 item 1: search visibility is SHARED with LibrarySheet's QueueTab
    // (contract: LibrarySheet + QueueTab take a REQUIRED `searchState:
    // MutableState<Boolean>`; QueueTab reads/writes it in place of its private
    // searchActive, clears the query when it goes false, and scrolls the queue
    // to the current track). The parent can therefore keep BACK enabled while
    // search is up and clear it BEFORE collapsing the sheet, the app can
    // never exit from the search state, and BACK from search lands on the home
    // player with the queue visible and the current track highlighted.
    val searchState = remember { mutableStateOf(false) }
    // Root-space Y of the sheet's TOP edge, published from progress so the
    // spectrum's push/fall reaction is coupled to the ACTUAL sheet position.
    val sheetTopPx = remember { mutableFloatStateOf(Float.MAX_VALUE) }
    val rootHPx = remember { mutableFloatStateOf(0f) }
    var controlsVisible by remember { mutableStateOf(true) }
    // Round-17 tester feedback: TRUE only while in the immersive landscape entered
    // via the portrait fullscreen button. The landscape swipe-down exit (seek window
    // already hidden) fires ONLY in this mode, so free-rotating into landscape is
    // untouched. Set by the fullscreen button, cleared by the gesture exit.
    var fullscreenLandscape by remember { mutableStateOf(false) }
    // Round-15 item 4: interaction tick INSIDE the landscape seek-bar window,
    // bumped by any pointer-down/move in the card; the auto-hide effect keys
    // on it so the idle countdown restarts from the LAST interaction.
    var seekWindowTouch by remember { mutableIntStateOf(0) }
    // Round-6 E2: root-space Y of the portrait card's TOP edge plus a few-dp
    // overlap, the spectrum baseline anchors to it so the visualizer sits just
    // above the seek-bar window (portrait only; landscape stays bottom-anchored).
    val seekTopPx = remember { mutableFloatStateOf(Float.MAX_VALUE) }
    // R4-critic item 1: root-space Y of the docked card's TOP edge and of the
    // nav-bar TOP edge, published from the card's positioning callback (the
    // card Column is inset-padded, so its bottom IS the nav-bar top). The
    // emerging sheet uses both to keep its content clear of the floating card
    // (MID detent) and out of the system nav-bar strip.
    val cardTopPx = remember { mutableFloatStateOf(Float.MAX_VALUE) }
    val navTopPx = remember { mutableFloatStateOf(Float.MAX_VALUE) }
    // Landscape hides the system bars and docks a different (pill) card that
    // publishes no anchors, reset them so the sheet's dynamic padding stays
    // inert there (the portrait values would otherwise be stale).
    // Round-11 items 1-3: ALSO reset sheet state on orientation change, the
    // sheet must NOT carry its progress/kind across rotation (causes offset
    // inheritance: landscape shows fullscreen spectrum only, no sheet).
    LaunchedEffect(landscape) {
        if (landscape) {
            cardTopPx.floatValue = Float.MAX_VALUE
            navTopPx.floatValue = Float.MAX_VALUE
            // Round-11 items 1-3: close the sheet cleanly on orientation change.
            // Progress must reset to 0 and kind to 0 so the sheet doesn't carry
            // its state (offset inheritance bug: landscape showed a partially-open
            // sheet with bars cut off at top and black below).
            sheetKind = 0
            scope.launch { sheetProgress.snapTo(0f) }
            sheetTopPx.floatValue = Float.MAX_VALUE
            // Round-12 item 1: search cannot survive rotation, clear it so a
            // stale `true` never re-arms BACK in landscape or pops the search
            // field open in the home pane after rotating back to portrait.
            searchState.value = false
        }
    }
    // Round-10 issue 7: landscape keep-awake, screen stays on while music is
    // playing in landscape (video-player behaviour). Any pause/stop/orientation
    // flip clears the flag so portrait follows the system screen-timeout.
    LaunchedEffect(landscape, isPlaying) {
        updateKeepScreenOn(context as? Activity, landscape, isPlaying)
    }
    // A4: NEGATIVE overlap, the baseline (and the flat idle peak caps lying on
    // it) sit fully ABOVE the card's top edge, so the bottom line of the peak
    // caps is ALWAYS visible, even with nothing playing (old +6dp hid them
    // behind the card top).
    val seekOverlapPx = with(LocalDensity.current) { (-14).dp.toPx() }

    // Issue 2: playback loads run async on Dispatchers.IO; taps during that window
    // must NOT hit graph.resume() on the OLD track. isLoading gates togglePlay and a
    // generation token makes stale loads harmless even if they finish late.
    var isLoading by remember { mutableStateOf(false) }
    var loadJob by remember { mutableStateOf<Job?>(null) }
    // Round-9 issue 2: the v3 preload cache (temp-file decode of the next/prev
    // track) is GONE, the streaming engine starts a new track in ~300 ms, so
    // there is nothing worth pre-decoding. loadingUri makes a re-tap on the
    // track that is ALREADY loading a no-op (double-tap restart fix).
    var loadingUri by remember { mutableStateOf<Uri?>(null) }
    val loadToken = remember { mutableIntStateOf(0) }
    // Round-3 issue 4: embedded ID3v2 (title, artist?) of the CURRENT track,
    // parsed at load time. The service/notification prefers these over the
    // filename heuristic; null → fall back to 'Title - Artist' split.
    var loadedTags by remember { mutableStateOf<Pair<String, String?>?>(null) }

    // Library (MediaStore scan) vs active queue (library or a playlist).
    var library by remember { mutableStateOf<List<Track>>(emptyList()) }
    var queue by remember { mutableStateOf<List<Track>>(emptyList()) }
    var queueSource by remember { mutableStateOf("Library") }
    var currentIndex by remember { mutableIntStateOf(-1) }
    val playlistStore = remember { PlaylistStore(context) }
    var playlistsVersion by remember { mutableIntStateOf(0) }

    // Issue 8: the MediaStore query runs on Dispatchers.IO, never on main inside
    // LaunchedEffect (it could block the first frame on large libraries).
    // Round-5 change 5: the scan ALSO walks every user-chosen SAF folder tree
    // (DocumentsContract), merged with the MediaStore results (name-deduped,
    // MediaStore wins). SAF runs inside runCatching so a revoked grant or a
    // vanished folder can never break the library scan.
    // Round-14 issue 3 audit: a failed folder scan NEVER prunes the folder
    // entry (Settings.folders) or any cached track, it only logs. Folder
    // removal stays manual-only (Folders tab).
    // Round-16 issue 5: a failed scan ALSO never fires a top snack. The
    // failure is classified against the LIVE persistable grants: grant still
    // present → transient DocumentsProvider hiccup (a cold provider right
    // after launch is the classic case, the false "Folder access revoked"
    // after kill+relaunch) → ONE silent retry after a short delay; grant
    // absent → genuinely lost → folderIssues (the Folders UI carries the
    // reconnect row). allowRetry guards the retry against looping.
    // Round-14 issue 4: durationMs is resolved through a persisted uri→ms cache
    // (Settings.cachedDurations) with an MMR fallback, chunk-published as it
    // lands. priorityFolderUri (set by the tree picker) puts the freshly added
    // folder's tracks first in the MMR queue so a new import never sits with
    // empty durations waiting on unrelated tagless rows.
    fun scanLibrary(priorityFolderUri: String? = null, allowRetry: Boolean = true) {
        scope.launch {
            val list = withContext(Dispatchers.IO) {
                val out = ArrayList<Track>()
                val seen = HashSet<String>()
                // Round-16 issue 5: (label, uri) pairs, the uri is needed to
                // classify each failure against the live persistable grants.
                val failed = ArrayList<Pair<String, String>>()
                val proj = arrayOf(MediaStore.Audio.Media.DISPLAY_NAME, MediaStore.Audio.Media._ID,
                    MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.SIZE)
                context.contentResolver.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, proj, null, null, MediaStore.Audio.Media.TITLE + " ASC")?.use { c ->
                    val nameIdx = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                    val idIdx = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                    val artistIdx = c.getColumnIndex(MediaStore.Audio.Media.ARTIST)
                    val durIdx = c.getColumnIndex(MediaStore.Audio.Media.DURATION)
                    val sizeIdx = c.getColumnIndex(MediaStore.Audio.Media.SIZE)
                    while (c.moveToNext()) {
                        val name = c.getString(nameIdx) ?: continue
                        val id = c.getLong(idIdx)
                        val uri = android.content.ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                        // C6: artist + duration feed the macOS-style queue row;
                        // MediaStore reports "<unknown>"/0 for tagless files,
                        // normalize both to null so the row hides/placeholder.
                        val artist = if (artistIdx >= 0) c.getString(artistIdx)?.takeIf { it.isNotBlank() && !it.equals("<unknown>", true) } else null
                        val dur = if (durIdx >= 0) c.getLong(durIdx).takeIf { it > 0 } else null
                        // Round-15F (dedupe fix): key on name+size, not name alone,
                        // two DIFFERENT tracks sharing a display name but differing in
                        // size (same title in two folders) must BOTH be listed. The
                        // MediaStore row for a file already covered by SAF still dedupes
                        // (identical name AND size), as does an exact MediaStore duplicate.
                        seen.add(name.lowercase() + "|" + (if (sizeIdx >= 0 && !c.isNull(sizeIdx)) c.getLong(sizeIdx) else -1L))
                        out.add(Track(id, name, uri, artist, dur))
                    }
                }
                for (f in Settings(context).folders) {
                    runCatching { scanSafTree(context, Uri.parse(f.uri), null, out, seen, 0) }
                        .onFailure {
                            failed.add(f.label to f.uri)
                            // Round-15 (S3): debug-only logging, release builds emit nothing.
                            if (BuildConfig.DEBUG) Log.w("Orora", "SAF folder scan failed for ${f.label}", it)
                        }
                }
                out to failed
            }
            // Round-14 issue 4 (b): seed durations from the PERSISTED cache
            // BEFORE publishing, a relaunch shows durations instantly, with no
            // MMR wait. MediaStore stays PRIMARY: only null-duration tracks are
            // seeded or filled; anything MediaStore already reported is kept.
            val durCache = withContext(Dispatchers.IO) { Settings(context).cachedDurations() }
            val seeded = if (durCache.isEmpty()) list.first else list.first.map { t ->
                val d = if (t.durationMs == null) durCache[t.uri.toString()] else null
                if (d != null) t.copy(durationMs = d) else t
            }
            library = seeded
            // Keep the active queue in sync unless the user is playing a playlist.
            if (queueSource == "Library") queue = seeded
            // Round-8 item 6 / Round-14 issue 4: MMR fallback for tracks still
            // missing a duration (not yet in MediaStore, tagless). Chunked and
            // CAPPED, every chunk is persisted to the cache and published to the
            // UI as it lands, so rows fill progressively (no rescan needed) and a
            // process kill only loses the in-flight chunk. Idempotent: uri-keyed,
            // never overwrites an existing durationMs.
            val missing = seeded.filter { it.durationMs == null }
            if (missing.isNotEmpty()) {
                val missingOrdered = if (priorityFolderUri != null) {
                    val (hot, cold) = missing.partition { it.uri.toString().startsWith(priorityFolderUri) }
                    hot + cold
                } else missing
                scope.launch {
                    val s = Settings(context)
                    val total = minOf(missingOrdered.size, MAX_DURATION_FILL)
                    var start = 0
                    while (start < total) {
                        val end = minOf(start + DURATION_FILL_CHUNK, total)
                        val batch = withContext(Dispatchers.IO) {
                            val map = HashMap<String, Long>()
                            val retriever = android.media.MediaMetadataRetriever()
                            for (i in start until end) {
                                val t = missingOrdered[i]
                                try {
                                    retriever.setDataSource(context, t.uri)
                                    val d = retriever.extractMetadata(
                                        android.media.MediaMetadataRetriever.METADATA_KEY_DURATION
                                    )?.toLongOrNull()
                                    if (d != null && d > 0) map[t.uri.toString()] = d
                                } catch (_: Exception) { }
                            }
                            retriever.release()
                            map
                        }
                        if (batch.isNotEmpty()) {
                            withContext(Dispatchers.IO) { s.cacheDurations(batch) }
                            library = library.map { t ->
                                val d = batch[t.uri.toString()]
                                if (t.durationMs == null && d != null) t.copy(durationMs = d) else t
                            }
                            if (queueSource == "Library") queue = library
                        }
                        start = end
                    }
                    if (BuildConfig.DEBUG) Log.d("Orora", "duration fill done: ${missingOrdered.size} missing, cap $MAX_DURATION_FILL")
                }
            }
            // Round-16 issue 5: NEVER snack about folder grants. The old path
            // treated ANY scan failure as a revoked grant ("Folder access
            // revoked, reconnect … in Folders"), which misfired after
            // kill+relaunch: the cold-start scan races a cold DocumentsProvider
            // and a transient provider error is NOT a lost grant (both folders
            // kept working while the snack claimed otherwise). Failures are now
            // classified against the LIVE persistable grants:
            //  - grant present → transient hiccup → ONE silent retry after a
            //    short delay (the provider has warmed up by then);
            //  - grant absent → genuinely lost → folderIssues, surfaced ONLY
            //    inside the Folders UI (Reconnect row); recovery is the tree
            //    picker (re-picking de-dupes + re-grants + rescans, which
            //    clears the flag). The folder entry itself is never pruned.
            val lost = list.second.filter { (_, uri) ->
                val u = Uri.parse(uri)
                runCatching {
                    context.contentResolver.persistedUriPermissions.none { it.uri == u }
                }.getOrDefault(false)
            }
            folderIssues.value = lost.map { it.second }.toSet()
            if (list.second.size > lost.size && allowRetry) {
                scope.launch { delay(1200L); scanLibrary(allowRetry = false) }
            }
            if (BuildConfig.DEBUG) Log.d("Orora", "scanLibrary found ${list.first.size} tracks")
        }
    }

    // Item 8 (feedback round 7): the queue sheet owns three tabs (queue,
    // playlists, folders); the parent tracks the index so the ⋮ control can
    // close the sheet while the folder window is up (item 6).
    var libraryTab by remember { mutableIntStateOf(0) }
    // Item 16 (feedback round 7): cold-start splash gate, one remember, flipped
    // off by OroraSplash's onFinished after the drop/morph exit completes.
    var splashVisible by remember { mutableStateOf(true) }
    // Round-8 item 5: the portrait card's turntable-tile center (root px),
    // published by ControlPill, the splash mark lands exactly on it.
    val tileCx = remember { mutableFloatStateOf(-1f) }
    val tileCy = remember { mutableFloatStateOf(-1f) }
    // Items 3/4 (feedback round 7): ONE close path for every surface, drag
    // drop, ⋮ re-press, and BACK all animate to 0 with the sheet's spring so
    // the close physics are identical no matter who asked.
    // Non-animating reset used by drag releases and the AnimatedContent close.
    val resetSheet = {
        sheetKind = 0
        sheetTopPx.floatValue = Float.MAX_VALUE
    }
    val closeSheet = {
        scope.launch {
            sheetProgress.animateTo(0f, spring(stiffness = 1100f, dampingRatio = 0.86f))
            resetSheet()
        }
    }
    // Round-8 item 3: portrait collapse, the overlay settles onto the home
    // pane's top edge and is then removed. The pane itself NEVER closes in
    // portrait: scroll-down and BACK collapse an EXPANDED sheet to home, they
    // cannot close the queue window (item 3, verbatim).
    // Round-11 item 4: BACK from search returns to the player with the current
    // track visible. The search field state lives inside LibrarySheet.kt (not
    // editable here), so we approximate the "reset search" by ensuring the
    // Queue tab is selected (libraryTab = 0), when the sheet collapses, the
    // home pane shows the queue with the current track highlighted. The search
    // field will auto-collapse when it loses focus (the sheet removal unfocuses it).
    val collapseSheetPortrait = {
        // Round-11 item 4: ensure we're on the Queue tab so the home pane shows
        // the queue list with the current track (search field auto-collapses on
        // focus loss when the sheet is removed).
        libraryTab = 0
        scope.launch {
            sheetProgress.animateTo(SHEET_HOME_P, spring(stiffness = 1100f, dampingRatio = 0.86f))
            resetSheet()
        }
    }
    // Item 4 (feedback round 7): BACK pops exactly one level, in landscape the
    // sheet closes to the immersive player; in portrait it collapses onto the
    // home pane (which stays).
    // Round-12 item 1: the handler is now ALSO enabled while search is active
    // (searchState is shared with QueueTab per the contract, no more guessing
    // from sheetKind/libraryTab). Portrait: clear search FIRST (QueueTab reacts
    // by clearing the query and scrolling the queue to the current track), then
    // collapse onto the home pane. The app NEVER exits while the search UI or
    // the sheet is on screen, this is the fix for "back after searching closes
    // the app": previously search state was invisible here, BackHandler stayed
    // disabled once the sheet settled, and the default back popped the activity.
    BackHandler(enabled = sheetKind != 0 || searchState.value) {
        if (landscape) {
            // Landscape: sheet must be closed (should never happen per items 1-3,
            // but belt-and-braces).
            closeSheet()
        } else {
            // Portrait: collapse the sheet onto the home pane. If search is
            // active, clear it first so the field closes, the query empties and
            // the queue scrolls to the highlighted current track, then collapse.
            if (searchState.value) searchState.value = false
            collapseSheetPortrait()
        }
    }
    // Round-8 item 3 safety net: if the sheet is ever "open" with a zero-height
    // panel (a stuck open animation would hide the overlay AND the home pane),
    // put it back: portrait snaps to the home detent, landscape closes properly.
    // Round-12 item 5: landscape can NEVER hold a sheet (it is not drawn there
    // per the round-11 guard), reset IMMEDIATELY instead of waiting for the
    // 700 ms progress check, which a swipe leaving progress >= 0.05 used to
    // strand forever (sheetKind stuck != 0 → the tap layer's gate died and all
    // further taps were dead). Portrait keeps the old delayed check.
    LaunchedEffect(sheetKind) {
        if (sheetKind != 0) {
            if (landscape) {
                sheetKind = 0
                sheetTopPx.floatValue = Float.MAX_VALUE
                scope.launch { sheetProgress.snapTo(0f) }
            } else {
                delay(700)
                if (sheetProgress.value < 0.05f) {
                    scope.launch { sheetProgress.animateTo(SHEET_HOME_P, spring(stiffness = 1100f, dampingRatio = 0.86f)) }
                }
            }
        }
    }

    // SAF tree picker: persistable read grant + folder stored in Settings + rescan.
    // Round-14 issue 3: contract swapped to OpenTreePersistable, the androidx
    // built-in never set FLAG_GRANT_PERSISTABLE_URI_PERMISSION, so the take
    // below always threw (swallowed) and the grant died with the process.
    val treePicker = rememberLauncherForActivityResult(OpenTreePersistable()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        // Round-14 issue 3 (b): log the take outcome for logcat verification,
        // success and failure must both be visible, not silently swallowed.
        val takeErr = runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }.exceptionOrNull()
        // Round-15 (S3): debug-only logging, both outcomes stay visible in debug builds.
        if (BuildConfig.DEBUG) {
            if (takeErr == null) Log.d("Orora", "persistable take ok: $uri")
            else Log.w("Orora", "persistable take failed: ${takeErr.message}", takeErr)
        }
        // Item 17: verify the grant actually persisted, if the provider refused
        // (some MIUI SAF paths do), the folder will read empty after relaunch
        // and the user deserves to know NOW instead of at next launch.
        val persisted = context.contentResolver.persistedUriPermissions.any { it.uri == uri }
        val seg = uri.lastPathSegment ?: "Folder"
        val label = seg.substringAfterLast('/').substringAfter(':', "").ifEmpty { seg }
        val s = Settings(context)
        s.addFolder(SafFolder(uri.toString(), label))
        refreshSettings()
        // Round-14 issue 4: durations for the NEW folder are resolved during this
        // scan (MMR fallback + persisted cache), so rows show them on first paint
        // of the rescan instead of after a manual one.
        scanLibrary(priorityFolderUri = uri.toString())
        snackMsg = if (persisted) "Added folder “$label”"
                   else "Added folder “$label”, grant not persisted; re-pick if library stays empty"
    }
    // Round-16 issue 5: the old late-bound `reconnectFolders[0] = { treePicker... }`
    // hook is GONE, it existed only for the revoked-grant snack, which no
    // longer exists. The Folders UI's Reconnect button calls treePicker
    // directly through the LibrarySheet onAddFolder callback.

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) scanLibrary() else snackMsg = "Audio permission needed to scan your Music folder"
    }
    LaunchedEffect(Unit) {
        // Issue 14: one-time cleanup of legacy playback temp files (each old import
        // leaked an orora_track*.mp3 in the cache dir). New loads delete their own
        // temp file as soon as decoding completes.
        withContext(Dispatchers.IO) {
            context.cacheDir.listFiles { f -> f.name.startsWith("orora_track") && f.name.endsWith(".mp3") }
                ?.forEach { it.delete() }
        }
        // Item 17 (feedback round 7): READ_MEDIA_AUDIO only exists on API 33+.
        // On older devices checkSelfPermission returns DENIED for the unknown
        // permission, and that used to SKIP the whole scan, including the
        // persisted SAF trees, which is the "folder connected but no music
        // after relaunch" bug. The MediaStore query is self-guarding (empty
        // cursor without a grant) and SAF trees ride persisted grants, so the
        // scan always runs; the runtime prompt fires only where the permission
        // actually exists for this SDK level, and only until it is granted.
        scanLibrary()
        val audioPerm = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
                        else Manifest.permission.READ_EXTERNAL_STORAGE
        if (ContextCompat.checkSelfPermission(context, audioPerm) != PackageManager.PERMISSION_GRANTED) {
            permLauncher.launch(audioPerm)
        }
    }

    // ── Round-12 item 8: typed load-error recovery ───────────────────────────
    // Consecutive auto-skip guard: reset on every successful load, capped at
    // MAX_AUTO_SKIPS so a fully-corrupt library dead-ends ONCE with the
    // message instead of hopping through every bad file forever.
    val autoSkipStreak = remember { mutableIntStateOf(0) }
    // Late-bound advance hook: autoAdvance() is declared BELOW loadAndPlay
    // (Kotlin declaration order), so the UNPLAYABLE auto-skip stores this
    // indirection; the wiring right after autoAdvance assigns the real call.
    val autoSkipNext = remember { arrayOfNulls<() -> Unit>(1) }

    /** Round-12 item 8 (CONTRACT 2): consume a typed StreamError from
     *  startStream. UNPLAYABLE → friendly message + auto-skip to the next
     *  track through the SAME advance path as the next button (shuffle/repeat
     *  aware), ≤3 consecutive skips then stop. PERMISSION → the revocation
     *  snack becomes one-tap re-connect (SAF tree picker). UNKNOWN → friendly
     *  message, no skip. */
    fun handleStreamError(err: StreamError, failedUri: Uri, label: String) {
        isPlaying = false
        when (err.kind) {
            LoadErrorKind.UNPLAYABLE -> {
                snackAction = null
                snackMsg = "$label can't be played, unsupported or corrupt"
                if (autoSkipStreak.intValue < MAX_AUTO_SKIPS) {
                    autoSkipStreak.intValue += 1
                    // Position the queue AT the failed track so autoAdvance
                    // steps PAST it, otherwise a failed first tap would
                    // re-pick the same track forever (currentIndex never
                    // moved). Shuffle still draws a random OTHER track;
                    // repeat-all wraps; queue end stops the service as usual.
                    val idx = queue.indexOfFirst { it.uri.toString() == failedUri.toString() }
                    if (idx >= 0) currentIndex = idx
                    // Deferred one dispatch so THIS load job's finally() clears
                    // isLoading/loadingUri before the next track arms.
                    scope.launch { autoSkipNext[0]?.invoke() }
                }
                // else: strike cap tripped, stop here; the message stands.
            }
            LoadErrorKind.PERMISSION -> {
                // Round-16 issue 5: NEVER snack on a permission failure. The old
                // path fired "Folder access revoked, tap to reconnect" on ANY
                // PERMISSION StreamError, including transient provider hiccups
                // while the persistable grant was still alive (the false alarm
                // after kill+relaunch). Now: check the LIVE grant. Present →
                // transient, stay silent (a re-tap of the track just works).
                // Absent → genuinely lost → record it in folderIssues so the
                // Folders UI shows the Reconnect row; recovery is one tap there.
                snackAction = null
                val grantAlive = runCatching {
                    context.contentResolver.persistedUriPermissions.any { it.uri == failedUri }
                }.getOrDefault(false)
                if (!grantAlive && failedUri.scheme == "content") {
                    folderIssues.value = folderIssues.value + failedUri.toString()
                }
            }
            LoadErrorKind.UNKNOWN -> {
                snackAction = null
                snackMsg = "Could not load track: ${err.message}"
            }
        }
    }

    // Shared load pipeline (round-9 issue 2, STREAMING): start the
    // extractor → MediaCodec → ring → AudioTrack pipeline DIRECTLY from the
    // content Uri. v3 copied the whole file to a temp file and software-decoded
    // it BEFORE the first sample could sound (3–5 s of dead air); v4's first
    // sample arrives after extractor setup (~30 ms) + codec start + a 0.25 s
    // prefill. Generation token guards against stale loads.
    fun loadAndPlay(uri: Uri, token: Int, trackLabel: String, onReady: () -> Unit) {
        loadJob?.cancel()
        isLoading = true
        loadingUri = uri
        // Round-2 issue 12: reset the time row the MOMENT a new load begins,
        // the outgoing track's duration/position must not linger while loading.
        progressSecs = 0f
        durationSecs = 0f
        // Round-3 issue 4: clear stale tags so the service never shows the
        // OUTGOING track's ID3 while the new one loads.
        loadedTags = null
        loadJob = scope.launch {
            try {
                var tags: Id3Tags? = null
                // Round-12 item 8 (CONTRACT 2): startStream now returns a typed
                // StreamError? (null = success), the kind drives recovery
                // (auto-skip / one-tap re-connect / friendly message) instead
                // of a raw extractor message dumped into a dead-end snack.
                var streamErr: StreamError? = null
                withContext(Dispatchers.IO) {
                    graph.stop()
                    streamErr = graph.startStream(uri)
                    if (streamErr == null) tags = runCatching { Id3Tags.parse(context, uri) }.getOrNull()
                }
                if (token != loadToken.intValue) return@launch   // superseded by a newer tap
                // Local copy: the compiler cannot smart-cast a var captured by
                // the IO closure above.
                val streamFailure = streamErr
                if (streamFailure != null) {
                    // Typed recovery, the finally below still clears the load
                    // window state for this (still-current) token.
                    handleStreamError(streamFailure, uri, trackLabel)
                    return@launch
                }
                // Round-12 item 8: a successful load resets the consecutive
                // auto-skip guard.
                autoSkipStreak.intValue = 0
                // Round-3 issue 4: prefer embedded ID3v2 tags for lock-screen /
                // notification metadata; null falls back to the filename heuristic.
                loadedTags = tags?.let { t ->
                    val title = t.title?.trim()?.takeIf { it.isNotEmpty() }
                    title?.let { it to t.artist?.trim()?.takeIf { a -> a.isNotEmpty() } }
                }
                durationSecs = graph.durationSecs.toFloat()
                // Round-9 issue 10: remember this track as the last played.
                mutateSettings { s ->
                    s.lastTrackUri = uri.toString()
                    s.lastTrackName = trackLabel
                }
                onReady()
                PlaybackService.start(context)
            } catch (e: Exception) {
                // Round-12 item 8: non-stream failures (codec start, service
                // wiring, …) keep the friendly message with NO auto-skip, the
                // stream itself is the only typed-error source. snackAction is
                // cleared so a stale re-connect chip never rides this message.
                if (token == loadToken.intValue) { if (BuildConfig.DEBUG) Log.e("Orora", "load failed", e); snackMsg = "Could not load track: ${e.message ?: e::class.simpleName}"; snackAction = null; isPlaying = false }
            } finally {
                if (token == loadToken.intValue) { isLoading = false; loadingUri = null }
            }
        }
    }

    // ── Round-9: the C5 preload cache is REMOVED. v3 pre-decoded the next and
    //    previous tracks into temp files so a cached hop was instant; with the
    //    streaming engine every hop costs ~300 ms, so there is nothing worth
    //    pre-decoding and the whole schedule/prepare/playPreloaded surface is
    //    gone (shuffle candidates are drawn at advance time instead). ──

    // Import a file via SAF and play it (also appended to the active queue).
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val token = ++loadToken.intValue
        val name = uri.lastPathSegment?.substringAfterLast('/') ?: "song"
        loadAndPlay(uri, token, name) {
            // Round-15 (S5): 64-bit id from two independent hashes (was a bare
            // 32-bit hashCode, see trackId64).
            val track = Track(trackId64(uri.toString()), name, uri)
            queue = queue + track
            currentIndex = queue.size - 1
            trackName = name
            durationSecs = graph.durationSecs.toFloat(); progressSecs = 0f
            isPlaying = true
        }
    }

    fun playTrack(index: Int) {
        val list = queue
        if (index !in list.indices) return
        val track = list[index]
        if (BuildConfig.DEBUG) Log.d("OroraLatency", "track tap t=${SystemClock.elapsedRealtime()} idx=$index")
        val uriStr = track.uri.toString()
        // Round-9 issue 2 (double-tap restart): a re-tap on the track that is
        // ALREADY loading or ALREADY loaded must NOT restart playback, a state
        // check, not a timer debounce (Retro Music PlaybackManager pattern).
        if (loadingUri?.toString() == uriStr) return                  // load in flight
        if (graph.currentTrackUri?.toString() == uriStr && !isLoading) {
            if (isPlaying) return                                     // already playing, no-op
            graph.resume(); isPlaying = true                          // paused, resume in place
            PlaybackService.start(context); PlaybackService.refresh()
            return
        }
        val token = ++loadToken.intValue
        loadAndPlay(track.uri, token, track.name) {
            currentIndex = index
            trackName = track.name
            durationSecs = graph.durationSecs.toFloat(); progressSecs = 0f
            isPlaying = true
        }
    }

    // Spotify semantics (desktop handoff §5 + Wave 6): next does NOTHING at the queue
    // end unless repeat-all; shuffle picks a random other track. Previous restarts the
    // current song after ~3s of play, else steps back, never wraps to the end.
    fun autoAdvance() {
        val list = queue; if (list.isEmpty()) return
        val next = when {
            settings.shuffle && list.size > 1 -> {
                // Round-9: drawn at advance time, the preload cache is gone and
                // a streaming hop is fast enough that pre-drawing buys nothing.
                generateSequence { Random.nextInt(list.size) }.first { it != currentIndex }
            }
            currentIndex + 1 < list.size -> currentIndex + 1
            settings.repeatMode == RepeatMode.ALL -> 0
            else -> {
                // Round-2 issue 2: queue drained, repeat off, stop the foreground
                // service so no 'Paused' notification with live controls outlives
                // the dead player. Repeat-one/all never reach this branch.
                PlaybackService.stop(context)
                return
            }
        }
        playTrack(next)
    }
    // Round-12 item 8: wire the late-bound auto-skip hook that
    // handleStreamError stored (autoAdvance is declared below it, Kotlin
    // declaration order). Plain array write during composition: idempotent,
    // no snapshot invalidation.
    autoSkipNext[0] = { autoAdvance() }

    fun playPrev() {
        val list = queue; if (list.isEmpty() || currentIndex < 0) return
        if (progressSecs > 3f) { graph.seekTo(0.0); progressSecs = 0f; return }
        playTrack(maxOf(currentIndex - 1, 0))
    }

    // Round-9: natural end is detected by the STREAM ITSELF (writer drained +
    // every decoded frame played → graph.onFinished) with the wall-clock poll
    // below as backstop. Debounced so the two detectors cannot double-advance.
    val lastEndMs = remember { mutableStateOf(0L) }
    fun handleTrackEnd() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastEndMs.value < 600L) return
        lastEndMs.value = now
        // Round-15 W4 fix: the SLEEP-TIMER gate, the ONE atomic decision
        // point at track end. EVERY end-detection path funnels through here:
        // graph.onFinished (the writer's drain-complete post) AND the
        // wall-clock backstop below. The graph's post gates on the same
        // atomic SleepTimer.consumeEndOfTrack; both consults run on the main
        // thread, so they serialize, whoever consumes first wins and the
        // other sees false and proceeds with normal behavior. Consumed →
        // PAUSE THE CURRENT TRACK IN PLACE: no advance, no autoAdvance, no
        // PlaybackService.stop, no session teardown (the queue-exhausted
        // stop inside autoAdvance is never reached). finishTrack() parks the
        // graph paused-at-zero (Play replays THIS track); refresh()
        // re-renders the notification as paused and stops the ticker; the
        // Options row flips to "Off" on its next live re-read (consume
        // already persisted Off). NOT consumed → the original path below,
        // byte-identical (advance / repeat-one replay / teardown at queue
        // end). lastEndMs is stamped ABOVE the gate, so the existing 600 ms
        // debounce also shields this pause from a late double-detector call.
        if (SleepTimer.consumeEndOfTrack(context)) {
            isPlaying = false
            graph.finishTrack()
            PlaybackService.refresh()
            return
        }
        isPlaying = false
        graph.finishTrack()
        if (settings.repeatMode == RepeatMode.ONE) {
            graph.play(); isPlaying = true; PlaybackService.refresh()
        } else {
            autoAdvance()   // stops the service when the queue is exhausted and repeat is off
        }
    }

    fun togglePlay() {
        if (BuildConfig.DEBUG) Log.d("OroraLatency", "toggle tap t=${SystemClock.elapsedRealtime()} playing=$isPlaying")
        if (isLoading) return   // issue 2: ignore taps during the async load window
        if (isPlaying) { graph.pause(); isPlaying = false; PlaybackService.refresh(); return }
        if (graph.activeDecoded() == null) {
            // Nothing loaded: play doubles as the import affordance.
            if (queue.isNotEmpty()) playTrack(maxOf(currentIndex, 0)) else filePicker.launch("audio/*")
        } else { graph.resume(); isPlaying = true; PlaybackService.start(context); PlaybackService.refresh() }
    }

    fun playPlaylist(entry: PlaylistStore.PlaylistEntry) {
        val tracks = entry.trackIds.mapNotNull { id -> library.firstOrNull { it.id == id } }
        if (tracks.isEmpty()) { snackMsg = "Playlist “${entry.name}” has no available tracks"; return }
        queue = tracks; queueSource = entry.name; currentIndex = -1
        playTrack(0)
    }

    // Round-15 (E1): lifecycle owner for the wall-clock backstop poll below,
    // same gate the spectrum physics loop uses (backgrounded → 1Hz tick).
    val progressOwner = LocalLifecycleOwner.current
    // Natural end: wall-clock position reached the duration, detect it here.
    // Repeat-one replays; otherwise auto-advance (which stops the foreground
    // service when the queue is exhausted and repeat is off, round-2 issue 2).
    LaunchedEffect(graph) {
        // Round-9: the stream reports its own natural end (writer drained every
        // decoded frame), the single precise end detector; the wall-clock poll
        // below is the backstop. handleTrackEnd is debounced against doubles.
        graph.onFinished = { handleTrackEnd() }
        // Issue 7a: audio-focus losses pause playback through the graph; mirror it here.
        graph.onFocusPaused = { isPlaying = false; PlaybackService.refresh() }
        // Round-3 issue 3: a transient-loss pause auto-resumes inside the graph on
        // GAIN, resync the UI (turntable, times, Play button) and the service,
        // mirroring the onFocusPaused path.
        graph.onFocusResumed = { isPlaying = true; PlaybackService.start(context); PlaybackService.refresh() }
        while (isActive) {
            val decoded = graph.activeDecoded() != null
            // Round-15 (E1): lifecycle gate mirroring the spectrum physics loop,
            // STARTED keeps the 120/400ms cadence; backgrounded drops to a single
            // 1Hz tick that still runs the body, so the wall-clock end-detect
            // backstop stays alive without burning the fast cadence off-screen.
            val started = progressOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
            // Round-3 issue 2: gate the progress write on !isLoading, during the
            // load window the OLD track is still decoded and the poll would keep
            // writing its position (then freeze stale when decoded goes null).
            // Times stay 0:00/0:00 and the turntable holds still until onReady.
            if (isLoading) {
                delay(if (started) 120L else 1000L)
            } else if (decoded && isPlaying) {
                progressSecs = graph.currentTimeSecs.toFloat()
                val dur = graph.durationSecs
                if (dur > 0 && progressSecs >= dur - 0.05) {
                    // Wall-clock backstop, normally graph.onFinished fires first
                    // and the debounce in handleTrackEnd swallows this one.
                    handleTrackEnd()
                }
                delay(if (started) 120L else 1000L)
            } else if (decoded) {
                delay(if (started) 400L else 1000L)   // paused: position is static, poll rarely
            } else {
                delay(1500L)  // round-2 issue 11: nothing decoded, skip the 120ms poll
            }
        }
    }
    // Round-12 item 8: the auto-hide clears the paired tap action too, so a
    // stale action can never ride into the next message.
    LaunchedEffect(snackMsg) { if (snackMsg != null) { delay(3000L); snackMsg = null; snackAction = null } }

    // Round-9 issue 10: remember the last played song across launches. When a
    // scan delivers the library and the UI still shows no track, arm the
    // remembered one PAUSED at 0, the first Play tap starts it instantly.
    // Round-10 issue 12: NO synthetic queue, the old code set
    // `queue = listOf(match)` + `queueSource = "Last played"`, which made the
    // queue window render a fake "Last played (1)" playlist row. The restored
    // track is simply LOADED (armed paused) and the current index points at it
    // inside the real library queue, so the queue window shows only
    // "Library (n)" and Play/Next behave on the library as always.
    LaunchedEffect(library) {
        if (library.isEmpty() || trackName != "No Track selected") return@LaunchedEffect
        val lastUri = settings.lastTrackUri
        if (lastUri.isBlank()) return@LaunchedEffect
        val match = library.firstOrNull { it.uri.toString() == lastUri } ?: return@LaunchedEffect
        val matchIndex = library.indexOf(match)
        queue = library
        queueSource = "Library"
        currentIndex = matchIndex
        trackName = settings.lastTrackName.ifBlank { match.name }
        val token = ++loadToken.intValue
        isLoading = true
        loadingUri = match.uri
        scope.launch {
            try {
                // Round-12 item 8 (CONTRACT 2): startStream returns a typed
                // StreamError?, a failed arm is simply NOT armed (no pause, no
                // stale duration). Tapping Play later routes through
                // loadAndPlay's typed recovery (auto-skip / re-connect).
                var armErr: StreamError? = null
                withContext(Dispatchers.IO) { armErr = graph.startStream(match.uri) }
                if (token == loadToken.intValue && armErr == null) {
                    graph.pause()          // armed, not playing, first Play tap is instant
                    durationSecs = graph.durationSecs.toFloat()
                    isPlaying = false
                }
            } catch (_: Exception) { }
            finally { if (token == loadToken.intValue) { isLoading = false; loadingUri = null } }
        }
    }

    // Issue 7b: bind the notification/media-session controller while the UI lives.
    DisposableEffect(graph) {
        val ctrl = object : PlaybackService.PlaybackController {
            override fun onPlayPause() { togglePlay() }
            override fun onNext() { autoAdvance() }
            override fun onPrev() { playPrev() }
            override fun onStop() { graph.stop(); isPlaying = false; PlaybackService.stop(context) }
            override fun trackTitle() = trackName
            override fun isPlaying() = isPlaying
            // Round-2 issue 3: real position/duration so the service's ~1Hz
            // PlaybackState refresh carries live values into the notification
            // and the MediaSession transport metadata.
            override fun positionMs(): Long = (graph.currentTimeSecs * 1000).toLong()
            override fun durationMs(): Long = (graph.durationSecs * 1000).toLong()
            // Round-3 issue 4: expose the parsed ID3v2 tags of the current
            // track so notification + MediaSession metadata prefer them.
            override fun trackTags() = loadedTags
        }
        PlaybackService.controller = ctrl
        onDispose { if (PlaybackService.controller === ctrl) PlaybackService.controller = null }
    }
    // Keep the notification in sync with playback state changes.
    LaunchedEffect(isPlaying, trackName) {
        // C5 latency probe: runs after the composition that shows the new state.
        if (BuildConfig.DEBUG) Log.d("OroraLatency", "ui-state t=${SystemClock.elapsedRealtime()} playing=$isPlaying")
        if (graph.activeDecoded() != null) PlaybackService.refresh()
    }

    // Real gyro: y-tilt normalized to [-1, 1]; nudges the tonearm only (Turntable).
    // Issue 12: the FloatState is passed through WITHOUT being read here, the sensor
    // writes invalidate only the Turntable canvas draw scope, never this composition.
    // Round-2 issue 11: register ONLY while the Activity is STARTED (lifecycle
    // observer; was: alive for the whole composition, even backgrounded) and
    // low-pass the raw tilt (tilt += 0.15·(raw−tilt)) so the arm doesn't twitch.
    val gyroTilt = remember { mutableFloatStateOf(0f) }
    DisposableEffect(Unit) {
        val sm = context.getSystemService(android.content.Context.SENSOR_SERVICE) as? SensorManager
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val owner = generateSequence<android.content.Context>(context) {
            (it as? android.content.ContextWrapper)?.baseContext
        }.firstOrNull { it is LifecycleOwner } as? LifecycleOwner
        val lowpass = floatArrayOf(0f)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                // X axis = roll in portrait (values[0]); Y is the gravity axis
                // upright and barely moves when the phone tilts left/right.
                val raw = (e.values[0] / 9.81f).coerceIn(-1f, 1f)
                lowpass[0] += 0.15f * (raw - lowpass[0])
                gyroTilt.floatValue = lowpass[0]
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START ->
                    if (sm != null && sensor != null) sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
                Lifecycle.Event.ON_STOP -> sm?.unregisterListener(listener)
                else -> {}
            }
        }
        owner?.lifecycle?.addObserver(observer)
        // Already STARTED at composition time → register immediately.
        if (owner?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.STARTED) == true &&
            sm != null && sensor != null) {
            sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        }
        onDispose {
            owner?.lifecycle?.removeObserver(observer)
            sm?.unregisterListener(listener)
        }
    }

    // ── Landscape: immersive. System bars hidden, transient-by-swipe (media3 pattern).
    val view = androidx.compose.ui.platform.LocalView.current
    LaunchedEffect(landscape) {
        controlsVisible = true
        // Unwrap to the hosting Activity for the window insets controller.
        val window = generateSequence<android.content.Context>(context) { (it as? android.content.ContextWrapper)?.baseContext }
            .firstOrNull { it is Activity }?.let { (it as Activity).window } ?: return@LaunchedEffect
        val controller = WindowInsetsControllerCompat(window, view)
        // Issue 6: bars always render dark glyphs on transparent/black, never light.
        controller.isAppearanceLightStatusBars = false
        controller.isAppearanceLightNavigationBars = false
        if (landscape) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }
    // Controls auto-hide after idle while playing; any tap brings them back.
    // Round-15 item 4: ALSO key on seekWindowTouch, every interaction inside
    // the seek-bar window bumps it, so the 4.5 s countdown restarts from the
    // LAST interaction (play/pause, next/prev, seek drag, any click in the
    // window), not from the window's appearance or the first one.
    LaunchedEffect(controlsVisible, isPlaying, landscape, seekWindowTouch) {
        if (landscape && controlsVisible && isPlaying) { delay(4500L); controlsVisible = false }
    }

    val accent = settings.accentColor

    MaterialTheme(colorScheme = darkColorScheme(
        primary = accent, onPrimary = Color.Black,
        background = Color.Black, onBackground = TextPrimary,
        surface = Surface, onSurface = TextPrimary,
        surfaceVariant = Color(0xFF1E222B), onSurfaceVariant = TextMuted,
        outline = Color(0xFF2A2E38),
    )) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black)
                .rootOpenSheetDrag({ sheetKind != 0 }, rootHPx, navTopPx, sheetProgress, scope,
                    { sheetKind = 1 }, resetSheet, landscape)
                .onGloballyPositioned { rootHPx.floatValue = it.size.height.toFloat() }) {
            // The visualizer IS the canvas, full-bleed in both orientations (Experience mode).
            // Round-6 E2 (portrait): baseline anchored just above the seek-bar window.
            // Round-6 E3: either sheet opening drives the spectrum's push reaction.
            SpectrumPanel(graph = graph, settings = settings,
                sheetActive = sheetKind != 0,
                sheetTopPx = sheetTopPx,
                seekTopPx = if (landscape) null else seekTopPx,
                landscape = landscape,
                modifier = Modifier.fillMaxSize())

            // Empty-library hint: one muted line, no dead box, no caption chrome.
            if (queue.isEmpty() && graph.activeDecoded() == null) {
                Text(text = "No music yet\nAdd songs from the queue panel",
                    color = TextFaint, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center).padding(horizontal = 32.dp))
            }

            // Transient feedback pill (top center, never shifts layout).
            // Round-2 issue 10: slide + fade with fast-out-slow-in easing (was: bare fade).
            // R4: THE EMERGING SHEET, Z-order: spectrum (behind) < this panel <
            // the seek-bar card (front, declared later). The card stays fully
            // visible on top; the sheet slides out from under it. Two detents:
            // midway (first pull) and full (second pull); the panel's drag strip
            // closes it with a pull-down.
            // C6: the play state reaches the queue rows' equalizer without
            // touching LibrarySheet's compiled signature.
            // Round-8 item 3: the library pane content, shared by the
            // EmergingSheet overlay and the always-visible portrait home pane,
            // same component, same state, so the surface the overlay collapses
            // onto is pixel-identical to what is underneath.
            @Composable
            fun LibraryPane(embedded: Boolean, header: Modifier) {
                LibrarySheet(
                    queue = queue, library = library, queueSource = queueSource, currentIndex = currentIndex,
                    onPlayTrack = { playTrack(it) },
                    onShowLibrary = {
                        val curId = queue.getOrNull(currentIndex)?.id
                        queue = library; queueSource = "Library"
                        currentIndex = if (curId != null) library.indexOfFirst { it.id == curId } else -1
                    },
                    playlistStore = playlistStore,
                    playlistsVersion = playlistsVersion,
                    onPlaylistsChanged = { playlistsVersion++ },
                    onPlayPlaylist = { playPlaylist(it) },
                    settings = settings,
                    onSettingsChanged = { refreshSettings() },
                    onAddSongs = { filePicker.launch("audio/*") },
                    onSearchOpen = {
                        scope.launch { sheetProgress.animateTo(1f, spring(stiffness = 1100f, dampingRatio = 0.86f)) }
                    },
                    onAddFolder = { treePicker.launch(Unit) },
                    onRemoveFolder = { uri ->
                        Settings(context).removeFolder(uri)
                        runCatching { context.contentResolver.releasePersistableUriPermission(Uri.parse(uri), Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                        // Round-16 issue 5: a removed folder can never be an
                        // "issue", drop any stale flag for it.
                        folderIssues.value = folderIssues.value - uri
                        refreshSettings()
                        scanLibrary()
                        snackMsg = "Folder removed"
                    },
                    // Round-16 issue 5: genuinely-lost SAF grants surface ONLY
                    // here (the Folders tab's Reconnect row), never a top snack.
                    folderIssues = folderIssues.value,
                    onRescan = { scanLibrary(); snackMsg = "Rescanning library…" },
                    selectedTab = libraryTab,
                    onTabSelected = { libraryTab = it },
                    // Round-12 item 1 (CONTRACT 1): the shared search flag,
                    // QueueTab reads/writes searchState.value (its private
                    // searchActive is gone there), clears the query when it
                    // flips false and scrolls the queue to the current track.
                    // Both LibraryPane instances (embedded home pane + sheet)
                    // share THIS one state object.
                    searchState = searchState,
                    headerModifier = header,
                    embedded = embedded,
                )
            }

            CompositionLocalProvider(LocalIsPlaying provides isPlaying) {
            // Round-11 items 1-3: the sheet composes ONLY in portrait,
            // landscape is the fullscreen spectrum (no song list, no themes
            // overlay). Sheet state can never leak into landscape even if a
            // stale value survives (belt-and-braces with the orientation reset).
            if (sheetKind != 0 && !landscape) {
                EmergingSheet(
                    progress = sheetProgress,
                    modifier = Modifier.align(Alignment.BottomCenter),
                    onClosed = { sheetKind = 0; sheetTopPx.floatValue = Float.MAX_VALUE },
                    sheetTopOut = sheetTopPx,
                    clearTopPx = cardTopPx,
                    navTopPx = navTopPx,
                    rootHPx = rootHPx,
                    landscape = landscape,
                    ) {
                    // C4: queue and options are SIDE-BY-SIDE panels, pressing ⋮
                    // while the queue is open SLIDES the options in from the right
                    // (and back), instead of stacking/replacing it.
                    AnimatedContent(
                        targetState = sheetKind,
                        transitionSpec = {
                            val e = FastOutSlowInEasing
                            val enter = if (targetState == 2) slideInHorizontally(tween(280, easing = e)) { it } else slideInHorizontally(tween(280, easing = e)) { -it }
                            val exit = if (initialState == 2) slideOutHorizontally(tween(280, easing = e)) { -it } else slideOutHorizontally(tween(280, easing = e)) { it }
                            enter togetherWith exit
                        },
                        label = "sheet-slide",
                        modifier = Modifier.fillMaxWidth(),
                    ) { kind ->
                        if (kind == 1) {
                            LibraryPane(
                                embedded = false,
                                header = Modifier.sheetDetentDrag(sheetProgress, rootHPx, scope, resetSheet, landscape),
                            )
                        } else {
                            OptionsSheet(
                                settings = settings,
                                onSettingsChanged = { refreshSettings() },
                                onOptionsClose = { if (landscape) closeSheet() else collapseSheetPortrait() },
                                headerModifier = Modifier.sheetDetentDrag(sheetProgress, rootHPx, scope, resetSheet, landscape),
                            )
                        }
                    }
                }
            }
            }

            AnimatedVisibility(visible = snackMsg != null,
                enter = fadeIn(tween(160)) + slideInVertically(tween(240, easing = FastOutSlowInEasing)) { -it },
                exit = fadeOut(tween(120)) + slideOutVertically(tween(200, easing = FastOutSlowInEasing)) { -it },
                modifier = Modifier.align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                    .padding(top = 10.dp)) {
                // Round-12 item 8: the snack can carry ONE tap action (e.g.
                // "Folder access revoked, tap to reconnect" → SAF tree
                // picker). Whole chip is tappable when an action rides along;
                // the accent-coloured chip makes the affordance visible. The
                // auto-hide LaunchedEffect clears snackMsg AND snackAction.
                val act = snackAction
                Row(modifier = Modifier
                        .background(Color(0xFF1E222B), RoundedCornerShape(12.dp))
                        .then(if (act != null) Modifier.clickable { act() } else Modifier)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(text = snackMsg ?: "", color = TextPrimary, style = MaterialTheme.typography.bodySmall)
                    if (act != null) {
                        Spacer(Modifier.width(10.dp))
                        Text(text = "Reconnect", color = accent,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold))
                    }
                }
            }

            val onShuffle = { mutateSettings { it.shuffle = !it.shuffle } }
            val onRepeat = { mutateSettings { it.repeatMode = when (it.repeatMode) {
                RepeatMode.OFF -> RepeatMode.ALL; RepeatMode.ALL -> RepeatMode.ONE; RepeatMode.ONE -> RepeatMode.OFF } } }
            // Round-5 change 4 / round-6 override: drag-up on the seek bar ALWAYS
            // opens the SONG LIST (never the options); the sheet content is
            // recreated on open, so it always starts on the Queue tab.
            // R4: FIRST pull-up (drag-up on the seek bar for the song list, ⋮ for
            // the options) opens the sheet MIDWAY; pulling AGAIN promotes it to
            // FULL. The panel's own drag strip snaps between detents / closes.
            val onOpenQueue = {
                // Round-11 items 1-3: landscape = fullscreen spectrum ONLY,
                // opening the sheet from the landscape pill is a no-op.
                if (landscape) {
                    Unit
                } else when {
                    sheetKind == 0 -> { sheetKind = 1; scope.launch { sheetProgress.animateTo(SHEET_EXPAND_P, spring(stiffness = 1100f, dampingRatio = 0.86f)) } }
                    sheetKind == 1 -> scope.launch { sheetProgress.animateTo(1f, spring(stiffness = 1100f, dampingRatio = 0.86f)) }
                    else -> sheetKind = 1
                }
                Unit   // explicit: the when mixes Job/Unit branches; the param is () -> Unit
            }
            val onOpenOptions = {
                // Round-11 items 1-3: landscape = fullscreen spectrum ONLY,
                // opening the themes/options sheet from the landscape pill is
                // a no-op (theme settings are PORTRAIT-only per the redesign).
                if (landscape) {
                    Unit
                } else when {
                    sheetKind == 0 -> { sheetKind = 2; scope.launch { sheetProgress.animateTo(SHEET_EXPAND_P, spring(stiffness = 1100f, dampingRatio = 0.86f)) } }
                    // Item 6 (feedback round 7): ⋮ while themes (or the folder
                    // tab of the queue sheet) is up behaves like BACK, one press
                    // closes the window back to the home player.
                    sheetKind == 2 -> closeSheet()
                    sheetKind == 1 && libraryTab == 2 -> closeSheet()
                    else -> sheetKind = 2
                }
                Unit   // explicit: the when mixes Job/Unit branches; the param is () -> Unit
            }
            // R4-critic item 1: the sheet's REAL drawn top is now published by
            // EmergingSheet itself (the old rootH*(1-0.92p) approximation
            // drifted once the panel gained its nav-bar inset padding).
            // Reset to MAX_VALUE on close (done in onClosed above).
            val onSeek = { secs: Float -> graph.seekTo(secs.toDouble()); progressSecs = secs }

            // Round-2 issue 10: orientation morph, crossfade + slight scale between
            // the portrait card and the landscape pill instead of an instant swap.
            // Both branches fill the screen, so it stays a pure alpha/scale transition;
            // the tap layer, auto-hide loop, and pill tap-consume are unchanged.
            AnimatedContent(
                targetState = landscape,
                transitionSpec = {
                    // Item 14 (feedback round 7): the orientation morph reads as
                    // the transport window EXPANDING into landscape / CONTRACTING
                    // back into portrait, slower, single eased tween pair, no
                    // 200ms crossfade snap.
                    val enter = fadeIn(tween(260, easing = FastOutSlowInEasing)) +
                        scaleIn(tween(400, easing = FastOutSlowInEasing), initialScale = 0.94f)
                    val exit = fadeOut(tween(160, easing = FastOutSlowInEasing)) +
                        scaleOut(tween(340, easing = FastOutSlowInEasing), targetScale = 0.94f)
                    enter togetherWith exit
                },
                label = "orientation-morph",
                modifier = Modifier.fillMaxSize(),
            ) { isLand ->
                Box(modifier = Modifier.fillMaxSize()) {
                    if (isLand) {
                        // Round-12 item 5: ONE hand-rolled gesture owns the whole
                        // landscape surface, tap = toggle overlay, swipe UP =
                        // show, swipe DOWN = hide. Nothing else. Hand-rolled in a
                        // SINGLE awaitEachGesture (detectTapGestures combined with
                        // a drag detector conflict, they fight over the same
                        // down/move stream), and NOT gated on sheetKind: landscape
                        // provably holds sheetKind == 0 (orientation reset + every
                        // sheet-drag surface is a no-op there, see
                        // rootOpenSheetDrag/sheetDetentDrag/EmergingSheet). The old
                        // `if (sheetKind == 0)` gate was the strand: one stray
                        // vertical swipe (stale-capture root drag) set sheetKind
                        // once, the sheet never drew in landscape (round-11
                        // guard), the gate swallowed the tap layer forever and
                        // every further tap was dead.
                        // Round-12 item 5: the 40dp swipe threshold is computed in
                        // the COMPOSITION BODY (same convention as pullThresholdPx
                        // below) and passed as the pointerInput key, Composition-
                        // Local reads belong to the composition, not the gesture
                        // coroutine. Tap tolerance: 1.5x the platform touch slop.
                        val landscapeSwipePx = with(LocalDensity.current) { 40.dp.toPx() }
                        Box(modifier = Modifier.fillMaxSize().pointerInput(landscapeSwipePx) {
                            val tapSlopPx = viewConfiguration.touchSlop * 1.5f
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                var totalY = 0f
                                var swiped = false
                                do {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: continue
                                    totalY += change.position.y - change.previousPosition.y
                                    if (!swiped && abs(totalY) > landscapeSwipePx) {
                                        swiped = true
                                        // Up (negative dy) = show the transport window.
                                        if (totalY < 0f) {
                                            controlsVisible = true
                                        } else if (controlsVisible) {
                                            // Down with the window visible = hide it.
                                            controlsVisible = false
                                        } else if (fullscreenLandscape) {
                                            // Round-17 tester feedback: down-swipe with the
                                            // window ALREADY hidden, inside the button-entered
                                            // fullscreen, exits back to portrait (the
                                            // YouTube-style gesture). Free-rotated landscape
                                            // (fullscreenLandscape == false) is unaffected:
                                            // there the swipe is a no-op and rotation exits.
                                            val act = generateSequence<android.content.Context>(context) {
                                                (it as? android.content.ContextWrapper)?.baseContext
                                            }.firstOrNull { it is Activity } as? Activity
                                            act?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                            fullscreenLandscape = false
                                        }
                                        change.consume()
                                    }
                                } while (event.changes.any { it.pressed })
                                // Release without a swipe and within slop = tap.
                                if (!swiped && abs(totalY) <= tapSlopPx) {
                                    controlsVisible = !controlsVisible
                                }
                            }
                        })
                        // Item 10 (feedback round 7): the round-3 chevron hint is
                        // GONE in landscape, the downward collapse animation of
                        // the pill itself is the affordance that a transport
                        // window hides below, and a stray arrow read as a play
                        // control. The pill slides down + fades when the sheet
                        // opens (item 11) so it never eats space over the sheet.
                        AnimatedVisibility(visible = controlsVisible && sheetKind == 0,
                            enter = fadeIn(tween(180)) + slideInVertically(tween(280, easing = FastOutSlowInEasing)) { it },
                            exit = fadeOut(tween(140)) + slideOutVertically(tween(240, easing = FastOutSlowInEasing)) { it },
                            modifier = Modifier.align(Alignment.BottomCenter)
                                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                                .padding(horizontal = 16.dp, vertical = 10.dp)) {
                            // Round-15 item 4: a NON-consuming observer on the
                            // window card, any pointer-down (and every move of
                            // an active drag) inside it bumps seekWindowTouch,
                            // restarting the auto-hide countdown from the LAST
                            // interaction: play/pause, next/prev, seek drag,
                            // shuffle/repeat, ⋮, chrome taps, title swipes.
                            // requireUnconsumed=false sees downs children take;
                            // never consuming keeps every child gesture and the
                            // issue-15 chrome-consume chain (the behind toggler
                            // abort) exactly as before.
                            Box(modifier = Modifier.pointerInput(Unit) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    seekWindowTouch = seekWindowTouch + 1
                                    do {
                                        val e = awaitPointerEvent()
                                        if (e.changes.any { it.pressed && it.position != it.previousPosition }) {
                                            seekWindowTouch = seekWindowTouch + 1
                                        }
                                    } while (e.changes.any { it.pressed })
                                }
                            }) {
                                ControlPill(landscape = true, settings = settings, trackName = trackName, isPlaying = isPlaying,
                                    artist = loadedTags?.second,
                                    progressSecs = progressSecs, durationSecs = durationSecs, queue = queue, currentIndex = currentIndex,
                                    gyroTilt = gyroTilt, accent = accent, isLoading = isLoading,
                                    onTogglePlay = { togglePlay() }, onPrev = { playPrev() }, onNext = { autoAdvance() },
                                    onSeek = onSeek, onShuffle = onShuffle, onRepeat = onRepeat,
                                    onOpenQueue = onOpenQueue, onOpenOptions = onOpenOptions)
                            }
                        }
                    } else {
                        // Round-8 item 4: during the morph INTO landscape the
                        // portrait chrome must not ride on top of an open sheet
                        // (the old cover-over-the-themes-window bug), once the
                        // target orientation is landscape, the portrait branch
                        // renders nothing and the landscape branch owns the screen.
                        if (!landscape) {
                        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        // Round-9 item 3a: the docked Column (queue pane +
                        // transport card) occupies the BOTTOM 60% of the screen;
                        // the spectrum keeps the top 40%. The card's height is
                        // measured so the pane takes exactly the remainder,
                        // the pane's top edge lands at ~40% from the top, where
                        // SHEET_HOME_P puts the sheet's home detent (seamless).
                        val cardHpx = remember { mutableFloatStateOf(0f) }
                        val paneH = run {
                            val d = LocalDensity.current
                            (maxHeight * PANE_FRACTION - with(d) { cardHpx.floatValue.toDp() }).coerceAtLeast(80.dp)
                        }
                        // Round-17 tester feedback: a transparent "expand" affordance over
                        // the spectrum — bottom-right of the visible top-40% region, just
                        // above the docked pane — so testers discover the landscape mode.
                        // Tapping forces immersive landscape; the way back is swipe-down
                        // (see the landscape gesture exit) or system back. Hidden while a
                        // sheet is open so it never floats over one.
                        if (sheetKind == 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(bottom = maxHeight * PANE_FRACTION + 10.dp, end = 16.dp)
                                    .background(Color.White.copy(alpha = 0.12f), shape = CircleShape)
                                    .clickable {
                                        val act = generateSequence<android.content.Context>(context) {
                                            (it as? android.content.ContextWrapper)?.baseContext
                                        }.firstOrNull { it is Activity } as? Activity
                                        act?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                        fullscreenLandscape = true
                                    }
                                    .padding(10.dp)
                            ) {
                                // Four corner brackets = the universal fullscreen glyph,
                                // stroked by hand (no icon-pack dependency; matches the
                                // codebase's other Canvas-drawn icons).
                                Canvas(modifier = Modifier.size(22.dp)) {
                                    val s = 2.dp.toPx()    // stroke width
                                    val arm = 7.dp.toPx()  // bracket arm length
                                    val o = s / 2f         // inset so strokes aren't clipped
                                    val w = size.width - o
                                    val h = size.height - o
                                    val c = Color.White.copy(alpha = 0.9f)
                                    drawLine(c, Offset(o, o), Offset(o + arm, o), s, StrokeCap.Round)
                                    drawLine(c, Offset(o, o), Offset(o, o + arm), s, StrokeCap.Round)
                                    drawLine(c, Offset(w - arm, o), Offset(w, o), s, StrokeCap.Round)
                                    drawLine(c, Offset(w, o), Offset(w, o + arm), s, StrokeCap.Round)
                                    drawLine(c, Offset(o, h - arm), Offset(o, h), s, StrokeCap.Round)
                                    drawLine(c, Offset(o, h), Offset(o + arm, h), s, StrokeCap.Round)
                                    drawLine(c, Offset(w, h - arm), Offset(w, h), s, StrokeCap.Round)
                                    drawLine(c, Offset(w - arm, h), Offset(w, h), s, StrokeCap.Round)
                                }
                            }
                        }
                        // Round-8 item 3: portrait home = spectrum above, the
                        // queue/playlists/folders pane ALWAYS visible in the
                        // middle, transport card docked at the bottom. The pane
                        // is home, not a window: pull-up expands the overlay
                        // over it, pull-down / BACK collapse back onto it, and
                        // nothing closes it while portrait.
                        Column(modifier = Modifier.align(Alignment.BottomCenter)
                            .then(if (sheetKind != 0) Modifier.sheetDetentDrag(sheetProgress, rootHPx, scope, resetSheet, landscape) else Modifier)
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                            .onGloballyPositioned {
                                // Round-10 item 8: while a sheet is open the home
                                // pane is OUT of composition, so this node's top
                                // collapses onto the CARD top (~60% line), the
                                // spectrum baseline anchored there dipped below
                                // the 40% line for the whole collapse, then
                                // jumped back up at onClosed. HOLD the home
                                // anchor (last measured while sheetKind == 0)
                                // so the pane top never leaves the 40% line
                                // during the sheet transition.
                                if (sheetKind == 0) seekTopPx.floatValue = it.positionInRoot().y.toFloat() + seekOverlapPx
                                // R4-critic item 1: the card top edge and the
                                // nav-bar top edge (the callback node sits
                                // INSIDE the bottom-inset padding, so its
                                // bottom IS the nav-bar top), the emerging
                                // sheet pads its content clear of both.
                                cardTopPx.floatValue = it.positionInRoot().y.toFloat()
                                navTopPx.floatValue = it.positionInRoot().y.toFloat() + it.size.height
                            }) {
                            if (sheetKind == 0) {
                            Box(modifier = Modifier.fillMaxWidth().height(paneH)) {
                                // Round-10 item 6: SINGLE-OWNER open-drag, the
                                // root gesture (Modifier.rootOpenSheetDrag on the
                                // stable root Box) owns every vertical drag from
                                // the pill bar, the tab row and any static text.
                                // The old header gesture's node was DISPOSED when
                                // sheetKind flipped 0→1, killing its release logic
                                // mid-flight so the sheet never expanded on the
                                // phone; two competing owners also fought over the
                                // same finger. Header now carries no pointer input.
                                LibraryPane(embedded = true, header = Modifier)
                                    // Round-9 item 3a: the pull-up pill,
                                    // top center of the queue window. Purely
                                    // visual (NO pointer input), so drags over it
                                    // fall through to the root's finger-tracked
                                    // open gesture; always visible while home
                                    // (the old card notch "disappeared at times").
                                    // Round-12 item 7: was a 40x5dp bubble at
                                    // 0.35 alpha, now the SAME SheetPill the
                                    // sheet strip / themes window render, so the
                                    // handle never changes between home, pulled
                                    // up and full. Gated on sheetKind == 0 above:
                                    // the moment the sheet covers the pane the
                                    // bubble is gone and only the sheet's strip
                                    // pill shows, no double pill, no peek.
                                    SheetPill(Modifier.align(Alignment.TopCenter).padding(top = 6.dp))
                                }
                            }
                            Box(modifier = Modifier.onGloballyPositioned { cardHpx.floatValue = it.size.height.toFloat() }) {
                            ControlPill(landscape = false, settings = settings, trackName = trackName, isPlaying = isPlaying,
                                artist = loadedTags?.second,
                                progressSecs = progressSecs, durationSecs = durationSecs, queue = queue, currentIndex = currentIndex,
                                gyroTilt = gyroTilt, accent = accent, isLoading = isLoading,
                                onTogglePlay = { togglePlay() }, onPrev = { playPrev() }, onNext = { autoAdvance() },
                                onSeek = onSeek, onShuffle = onShuffle, onRepeat = onRepeat,
                                onOpenQueue = onOpenQueue, onOpenOptions = onOpenOptions,
                                tileCenterOut = Pair(tileCx, tileCy))
                            }
                        }
                        }
                        }
                    }
                }
            }

            // R4: the queue/options surfaces moved OUT of ModalBottomSheet into
            // the custom EmergingSheet panel (declared above the card, so the
            // seek-bar window stays on top), see the `if (sheetKind != 0)` block.

            // Item 16 (feedback round 7): the splash rides on top of EVERYTHING
            // (last child = frontmost): centered record player + wordmark on
            // #000000 for ~0.5s, then the mark drops and morphs down toward the
            // card-icon slot while the wordmark fades.
            OroraSplash(
                visible = splashVisible,
                accent = settings.accentColor,
                onFinished = { splashVisible = false },
                exitCenterX = tileCx,
                exitCenterY = tileCy,
            )
        }
    }
}

/** The floating transport: turntable + title + seek + icon transport row.
 *  Landscape renders it as a pill over the visualizer; portrait docks it as a card.
 *  Issue 15: the container consumes taps on its own chrome so landscape taps there
 *  don't fall through to the full-screen visibility toggler (child buttons keep
 *  their own click handling). */
@Composable
private fun ControlPill(
    landscape: Boolean, settings: Settings, trackName: String, isPlaying: Boolean,
    artist: String?,
    progressSecs: Float, durationSecs: Float, queue: List<Track>, currentIndex: Int,
    gyroTilt: FloatState, accent: Color, isLoading: Boolean,
    onTogglePlay: () -> Unit, onPrev: () -> Unit, onNext: () -> Unit,
    onSeek: (Float) -> Unit, onShuffle: () -> Unit, onRepeat: () -> Unit,
    onOpenQueue: () -> Unit, onOpenOptions: () -> Unit,
    // Round-8 item 5: portrait publishes the turntable-tile center so the
    // splash exit can land the mark exactly on the live record.
    tileCenterOut: Pair<MutableFloatState, MutableFloatState>? = null,
) {
    // R4-critic item 3: portrait card top corners 20dp → 14dp (macOS
    // TransportStrip card: RoundedRectangle(cornerRadius: 14)).
    val shape = if (landscape) RoundedCornerShape(24.dp) else RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp)
    // Issue 3: seek dragging is local, the slider shows seekValue while dragging and
    // commits ONE graph.seekTo (stream position jump on the writer thread, no PCM
    // rebuild) on release. Progress polling keeps updating underneath but never
    // fights the drag.
    var isSeeking by remember { mutableStateOf(false) }
    var seekValue by remember { mutableStateOf(0f) }
    // Round-6 override 6 + override 5: the shared seek-bar window content,
    // head-truncated title (single trailing …, the round-3 measurer stays) with
    // the single ⋮ overflow control at its TOP-RIGHT next to the song name,
    // the times row, and the notch + slider with the pull-up detector. Drag-up
    // ALWAYS opens the song list (Queue tab), never the options. Identical in
    // both orientations; only the turntable placement differs (round-6 E5).
    val seekWindowText: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val titleStyle = MaterialTheme.typography.titleMedium
                .copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold) // macOS TransportStrip: 14pt semibold
            val truncateTitle = rememberWidthHeadEllipsis(titleStyle)
            var titleWidth by remember { mutableStateOf(0f) }
            var sweepX by remember { mutableFloatStateOf(0f) }  // item 5: horizontal skip accumulator
            Box(modifier = Modifier.weight(1f).onSizeChanged { titleWidth = it.width.toFloat() }
                // Item 5 (feedback round 7): horizontal swipe on the SONG NAME
                // skips tracks, swipe left = next, right = previous. The seek
                // bar keeps its own drag (separate element), so scrubbing is
                // untouched; vertical drags still belong to the sheet.
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (abs(sweepX) > 56f) { if (sweepX < 0f) onNext() else onPrev() }
                            sweepX = 0f
                        },
                        onDragCancel = { sweepX = 0f },
                        onHorizontalDrag = { _, dx -> sweepX += dx },
                    )
                }) {
                Text(text = if (titleWidth > 1f) truncateTitle(trackName, titleWidth)
                             else headEllipsis(trackName, if (landscape) 32 else 40),
                    color = TextPrimary,
                    style = titleStyle,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OverflowDots(onClick = { onOpenOptions() })
        }
        // R4-critic item 2: macOS TransportStrip.swift:32-36, artist caption
        // under the title (12sp #8A94A8, single line), same width-aware head
        // truncation as the title.
        // Round-16 issue 1: the slot ALWAYS occupies its single line, a blank
        // line while the track carries no artist tag, or while a new load is in
        // flight (loadAndPlay nulls loadedTags at load START, so `artist` is
        // null for the whole load window). The old conditional row collapsed
        // the text column ~9dp at load start (the 76dp turntable then took over
        // the tile row) and re-expanded it at load end: the card height feeds
        // paneH (the portrait queue pane's remainder, `maxHeight * PANE_FRACTION
        // - cardHpx`), so the card top, the pane bottom and the list viewport
        // ALL jumped twice per track change, the "seek window, queue window and
        // song list jerk". A fixed slot makes the card height invariant across
        // track changes; only the turntable choreography moves. Tracks WITH an
        // artist render pixel-identically (same line, same truncation).
        val artistLine = artist?.trim()?.takeIf { it.isNotEmpty() }
        val artistStyle = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp)
        val truncateArtist = rememberWidthHeadEllipsis(artistStyle)
        var artistWidth by remember { mutableStateOf(0f) }
        Box(modifier = Modifier.fillMaxWidth().onSizeChanged { artistWidth = it.width.toFloat() }) {
            Text(
                // A single space renders a real one-line box (an empty string
                // could collapse), so the row height never changes.
                text = if (artistLine != null) {
                    if (artistWidth > 1f) truncateArtist(artistLine, artistWidth)
                    else headEllipsis(artistLine, 48)
                } else " ",
                color = TextMuted, style = artistStyle,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        // C1: track counter REMOVED (Orora Player item 2). Times only, mono digits
        // (macOS family: .monospacedDigit()).
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(text = formatTime(progressSecs), color = TextMuted, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
            Spacer(Modifier.weight(1f))
            Text(text = formatTime(durationSecs), color = TextMuted, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
        }
        // Round-2 issue 12: slider disabled + dimmed while a track is loading
        // (times are reset at load START), so a drag can never commit a seek
        // against a null/stopping graph.
        // Round-5 change 4 / round-6 override: Ymusic-style pull-up, a vertical
        // drag > 28dp with dominant-Y movement anywhere on the seek window opens
        // the song list (Queue tab); horizontal drags still seek exactly as
        // before (the detector never consumes, the Slider keeps its own drag).
        // The flat notch above the slider is the visual affordance.
        // Round-9 item 3a: the pull-up detector is LANDSCAPE-ONLY now, in
        // portrait the root's finger-tracked open gesture owns every vertical
        // drag (the old snap-open detector fought it: "can't drag up properly").
        val pullThresholdPx = with(LocalDensity.current) { 28.dp.toPx() }
        Column(modifier = Modifier.fillMaxWidth().then(
            // Round-12 item 5: ALSO key on `landscape`, the block captures
            // `onOpenQueue`, whose own `landscape` guard was read from the FIRST
            // composition's value (pointerInput(Unit) never restarts it). A
            // landscape swipe-up on the seek window then ran the stale portrait
            // branch → sheetKind = 1 in landscape → flicker-up + dead taps.
            if (landscape) Modifier.pointerInput(pullThresholdPx, landscape) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                var totalX = 0f; var totalY = 0f; var fired = false
                do {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: continue
                    totalX += change.position.x - change.previousPosition.x
                    totalY += change.position.y - change.previousPosition.y
                    if (!fired && totalY < -pullThresholdPx && abs(totalY) > abs(totalX)) {
                        fired = true
                        onOpenQueue()
                    }
                } while (event.changes.any { it.pressed })
            }
            } else Modifier)) {
            // C2 history: the notch moved to the card's TOP-CENTER edge, now
            // REMOVED (round-9 item 3b); the bubble pill atop the queue window
            // is the portrait affordance.
            // R4-critic item 4: macOS scrubber (TransportStrip.swift:143-152)
            // instead of the M3 Slider, 4dp capsule track (#2A2E38 inactive /
            // accent active), 11dp accent thumb, 22dp vertical touch zone;
            // drag-to-seek with commit-on-release (same local isSeeking/
            // seekValue pattern; isLoading keeps it disabled).
            Scrubber(value = if (isSeeking) seekValue else min(progressSecs, max(1f, durationSecs)),
                maxValue = max(1f, durationSecs),
                showThumb = durationSecs > 0f,
                enabled = durationSecs > 0f && !isLoading,
                accent = accent,
                onScrub = { seekValue = it; isSeeking = true },
                onCommit = { isSeeking = false; onSeek(seekValue) },
                modifier = Modifier.fillMaxWidth())
        }
    }

    Column(modifier = Modifier
        .fillMaxWidth(if (landscape) 0.92f else 1f)
        .background(Surface, shape)
        .border(1.dp, CardBorder, shape)
        // Issue 15: clickable (not bare detectTapGestures) CONSUMES down/up on the
        // pill chrome, so the full-screen toggler behind aborts (waitForUpOrCancellation
        // bails on consumed changes) and taps here can't hide the pill. Child
        // buttons keep their own click handling, innermost clickable wins.
        // Round-9 item 3b: the top-center notch pill above the song name is
        // GONE, the pull-up affordance moved to the bubble pill at the top
        // center of the queue window (item 3a), and the drag itself is owned
        // by the root's finger-tracked open gesture from anywhere static.
        // Round-9 item 3a: the card chrome no longer CONSUMES pointer events
        // in portrait, a non-consuming tap detector keeps taps dead (issue
        // 15's intent) while vertical drags fall through to the root gesture,
        // so the window can be pulled up from ANY static content. Landscape
        // keeps the consuming clickable (its full-screen tap toggler sits
        // behind the pill).
        .then(if (landscape)
            Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { /* consume chrome taps (issue 15) */ }
          else
            Modifier.pointerInput(Unit) { detectTapGestures(onTap = { /* dead tap: chrome only */ }) })
        // Round-6 E5 (portrait): the card has NO horizontal padding, the wood
        // plinth panel sits flush with the card edges (continuous card geometry).
        .padding(horizontal = if (landscape) 16.dp else 0.dp,
                 vertical = if (landscape) 10.dp else 0.dp)) {

        // Round-6 E5: the turntable plinth panel is the TOP of the now-playing
        // window in portrait, full-bleed wood, top corners clipped to the
        // card's 20dp radius, so panel and seek-bar window share one continuous
        // card geometry (the border between them IS the card border: uniform on
        // top and left). Landscape keeps the compact 44dp deck beside the text.
        // Round-3 issue 2: during the load window the transport holds the
        // loading posture, turntable STILL even though the outgoing audio may
        // still be winding down (times are already 0:00/0:00).
        if (landscape) {
            // Item 12 (feedback round 7): the tile's TOP inset now EQUALS its
            // LEFT inset, container 16dp + this row's 6dp top pad = 16dp, and
            // Top alignment keeps the text column flush with the tile top. The
            // old CenterVertically centered the tile in the pill column, so the
            // top gap never matched the left gap.
            Row(modifier = Modifier.padding(top = 6.dp),
                verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val trackId = queue.getOrNull(currentIndex)?.id
                // Item 7: no key() remount, the needle choreography carries the swap.
                Turntable(isPlaying = isPlaying && !isLoading, accent = accent, gyroTilt = gyroTilt,
                    trackId = trackId ?: 0L, modifier = Modifier.size(44.dp))
                Column(modifier = Modifier.weight(1f)) { seekWindowText() }
            }
        } else {
            // Round-9 item 3b: the 12dp notch strip (28x4dp handle) is REMOVED,
            // the pull-up bubble pill now lives at the top of the queue window.
            // The tile row below takes a 12dp TOP inset so its top gap still
            // equals its left inset (B2 parity).
            // R1: the turntable is a SMALL SQUARE tile (76dp) sitting beside the
            // song name, corners at the macOS-measured 10dp plinth radius with a
            // 1dp #5E452A stroke on the static frame (fix9 note below).
            // B3: AnimatedContent swaps the vinyl on track change, the old record
            // LIFTS/CUES OFF (up + fade), the new one DROPS IN (from below + fade),
            // and key(id) remounts Turntable so the needle re-cues and the spin
            // envelope re-arms. ~420ms, purely visual, playback start is never
            // blocked (the audio graph runs independently of this composition).
            Row(modifier = Modifier.fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 12.dp),
                verticalAlignment = Alignment.Top) {
                val trackId = queue.getOrNull(currentIndex)?.id
                // Item 7 (feedback round 7): the record NEVER slides out of the
                // tile anymore, Turntable keeps its plinth alive and choreographs
                // the swap with the needle (lift → re-arm → drop), macOS-style.
                Box(modifier = Modifier.onGloballyPositioned { cb ->
                    val out = tileCenterOut
                    if (out != null) {
                        val loc = cb.positionInRoot()
                        out.first.floatValue = loc.x.toFloat() + cb.size.width / 2f
                        out.second.floatValue = loc.y.toFloat() + cb.size.height / 2f
                    }
                }) {
                    Turntable(isPlaying = isPlaying && !isLoading, accent = accent, gyroTilt = gyroTilt,
                        trackId = trackId ?: 0L,
                        modifier = Modifier.size(76.dp)
                            .border(1.dp, Color(0xFF5E452A), RoundedCornerShape(10.dp))
                            .clip(RoundedCornerShape(10.dp)))
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) { seekWindowText() }
            }
        }

        Row(modifier = Modifier.fillMaxWidth()
                .padding(top = if (landscape) 2.dp else 4.dp, bottom = if (landscape) 0.dp else 10.dp,
                         start = if (landscape) 0.dp else 12.dp, end = if (landscape) 0.dp else 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onShuffle) {
                // R4-critic item 9: hand-drawn shuffle (REPORT §5), 2dp-stroke
                // crossing strands with SOLID triangle arrowheads.
                ShuffleGlyph(tint = if (settings.shuffle) accent else TextMuted,
                    modifier = Modifier.size(22.dp))
            }
            IconButton(onClick = onPrev) {
                Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = TextPrimary, modifier = Modifier.size(28.dp))
            }
            // Single primary action: filled circular play/pause (M3 FAB-scale).
            // Issue 10: landscape target is 48dp (touch-target minimum) instead of 44.
            Box(modifier = Modifier.size(if (landscape) 48.dp else 52.dp)
                .background(accent, CircleShape)
                .clickable(onClick = onTogglePlay), contentAlignment = Alignment.Center) {
                Icon(if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = Color.Black, modifier = Modifier.size(if (landscape) 24.dp else 28.dp))
            }
            IconButton(onClick = onNext) {
                Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = TextPrimary, modifier = Modifier.size(28.dp))
            }
            IconButton(onClick = onRepeat) {
                val one = settings.repeatMode == RepeatMode.ONE
                Icon(if (one) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat, contentDescription = "Repeat",
                    tint = if (settings.repeatMode != RepeatMode.OFF) accent else TextMuted, modifier = Modifier.size(22.dp))
            }
            // Round-5 change 4 / round-6 override 5: the old 'Queue & themes'
            // button and the three-button strip are GONE, the song list opens by
            // dragging the seek bar up; themes/folders/more live behind the single
            // ⋮ overflow control in the seek-bar window's title row.
        }
    }
}

private fun formatTime(secs: Float): String { val m = (secs / 60f).toInt(); val s2 = (secs % 60f).toInt(); return "$m:%02d".format(s2) }

// Round-5 change 3: the RampCache height-gradient brush is GONE, the gradient
// (cyan→magenta→gold) is superseded by user intent: bars render SOLID in
// barsColor, floating peak caps in peakColor, floor-resting caps in floorColor.
// No shader allocation, no cache, three solid drawPath calls per frame.

@Composable
private fun SpectrumPanel(
    graph: AudioGraph, settings: Settings,
    // R4: sheetActive fires the E3 kick impulse when EITHER sheet opens;
    // sheetTopPx (root-space Y of the sheet's TOP edge, MAX_VALUE when closed)
    // drives the coupled push/fall: the baseline is rigidly pushed up by the
    // rising sheet and falls back under gentle gravity on close, playing,
    // paused and idle alike (floor caps included).
    sheetActive: Boolean = false,
    sheetTopPx: FloatState? = null,
    // Round-6 E2: portrait only, the ROOT-space Y of the now-playing card's
    // top edge plus a few-dp overlap. The spectrum baseline anchors to it so
    // the visualizer sits just above the seek-bar window instead of at the
    // screen bottom. null (landscape) = plain bottom-anchored baseline.
    seekTopPx: FloatState? = null,
    // Round-9 item 4: portrait renders 20 bands; landscape keeps 25 (its
    // density was confirmed clean on the phone).
    landscape: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val bandCount = if (landscape) BAND_COUNT else BAND_COUNT_PORTRAIT
    // Issue 4: physics arrays are preallocated ONCE and mutated in place; a tick Int
    // state triggers the canvas redraw. No per-tick Fft/Hann/twiddle/bandEdges work,
    // no per-tick FloatArray allocation. KEYED on bandCount: an orientation flip
    // re-sizes every array (round-9 item 4).
    val bands = remember(bandCount) { FloatArray(bandCount) }
    val peaksArr = remember(bandCount) { FloatArray(bandCount) }
    var tick by remember { mutableIntStateOf(0) }
    // Optimization (feedback round 7): lifecycle gate for the physics loop,
    // backgrounded means a 250ms idle tick instead of a 60fps loop.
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
    // Physics state (persists across frames), mirroring Swift SpectrumAnalyzer: band values
    // after attack/release, peak positions, peak velocities, and hang-until timestamps.
    val smoothed = remember(bandCount) { FloatArray(bandCount) { 0f } }
    val peakPhys = remember(bandCount) { FloatArray(bandCount) { 0f } }
    val peakVy = remember(bandCount) { FloatArray(bandCount) { 0f } }
    val hangUntil = remember(bandCount) { LongArray(bandCount) { 0L } }
    // Round-5 change 3 semantics: main = solid bars, peak = floating caps,
    // floor = caps resting on the floor row (and the whole idle floor row);
    // accent = UI only.
    val mainCol = settings.mainColor; val peakCol = settings.peakColor // A3: floor color retired with the floor row
    // R4 reaction state (shared between the physics loop and the draw scope):
    // kick = [displacement px (positive = up), velocity px/frame]; pushArr[0] =
    // baseline displacement in RAW PIXELS, rigidly pushed by the sheet's top
    // edge while it rises, falling back under gravity on close.
    val kick = remember { floatArrayOf(0f, 0f) }
    val pushArr = remember { floatArrayOf(0f) }
    // A6: the peak-cap layer's OWN displacement, it LAGS the baseline (glued
    // up, hang + gravity down) so a pull-down reads as a physics simulation.
    val capArr = remember { floatArrayOf(0f) }
    val density = LocalDensity.current
    val kickImpulse = with(density) { 8.dp.toPx() }         // upward velocity on open
    val kickGravity = with(density) { 1.0.dp.toPx() }       // px/frame², settles in ~0.3 s
    val sheetFallGravity = with(density) { 0.9f.dp.toPx() } // R4: gentle fall-back px/frame²
    // Round-6 E7: the desktop normalizes gravity by the ACTUAL canvas height,
    // the draw scope publishes it here (dp ≈ points).
    val canvasHdp = remember { mutableFloatStateOf(300f) }
    // Round-6 E6: gradient-mode brush cache (Niji preset).
    val ramp = remember { RampCache() }
    // Round-6 E3: opening EITHER sheet injects the upward kick impulse.
    LaunchedEffect(sheetActive) { if (sheetActive) kick[1] = kickImpulse }
    LaunchedEffect(graph, bandCount) {
        // Swift SpectrumAnalyzer constants (verified against the desktop
        // Spectrum.swift): refAmp 0.8, dB range 60, gamma 0.8, release τ 0.18s,
        // norm = N·refAmp (line 279). Round-6 E7 removed the hard-coded 300f
        // gravity reference, gravity now divides by the ACTUAL canvas height.
        val refAmp = 0.8; val dBRange = 60.0; val releaseTau = 0.18
        val norm = (FFT_SIZE * refAmp).toFloat()
        val fft = Fft(FFT_SIZE)                       // hoisted: Hann + twiddles precomputed inside
        val mag = FloatArray(FFT_SIZE / 2 + 1)       // preallocated FFT output
        val mono = FloatArray(FFT_SIZE)              // preallocated input window
        // Hoisted log-spaced band edges (was Math.pow per band per tick).
        val bandEdges = DoubleArray(bandCount + 1) { i -> MIN_HZ.toDouble() * Math.pow(MAX_HZ.toDouble() / MIN_HZ, i.toDouble() / bandCount) }
        // Round-2 issue 8: per-band bin ranges precomputed once per sample rate
        // (bin k covers [k·binHz, (k+1)·binHz); band b owns bins [binStart, binEnd)).
        // Was: scanning all 1025 bins × 25 bands × a division each, every tick.
        // Round-5 change 1 (dead bands #2/#3): ceil() alone collapsed low bands
        // NARROWER THAN ONE BIN into EMPTY ranges [k,k), at 48 kHz (bin ≈ 23.4 Hz)
        // bands 1-2 (26-46 Hz) got binStart == binEnd, scanned zero bins, and
        // rendered flat forever while the rest animated. Every band below Nyquist
        // now owns AT LEAST ONE real bin (end = max(ceil(hi), start+1)); bands
        // fully above Nyquist keep empty ranges and skip for free.
        val binStart = IntArray(bandCount)
        val binEnd = IntArray(bandCount)
        var cachedRate = -1
        var lastMs = SystemClock.elapsedRealtime()   // issue 13: monotonic clock
        // R4 loop-local reaction state: push = baseline displacement in PX
        // (sheet push / gravity fall-back), pushV its velocity, lastPush gates
        // redraws, lastAnchor forces one redraw when the anchor moves.
        var push = 0f; var pushV = 0f; var lastPush = -1f; var lastAnchor = Float.MIN_VALUE
        // A6 loop-local cap-lag state: capPush = cap-layer displacement (lags
        // push), capVy its velocity, capHangUntil the hang deadline; lastPushVal
        // detects the start of a fall, lastCapPush gates redraws.
        var capPush = 0f; var capVy = 0f; var capHangUntil = 0L
        var lastPushVal = -1f; var lastCapPush = -1f
        while (isActive) {
            val nowMs = SystemClock.elapsedRealtime()
            // Issue 13: dt clamped against negatives AND the existing 1/15s max
            // (desktop: min(dt, 1/15) * 60, identical).
            val dtSecs = ((nowMs - lastMs) / 1000.0).coerceIn(0.0, 1.0 / 15.0); lastMs = nowMs
            val dtN = (dtSecs * 60.0).toFloat()   // step expressed in 60 Hz frames
            // Optimization (feedback round 7): backgrounded → slow tick. The
            // service keeps the music alive; a hidden canvas must burn no CPU.
            // lastMs resets so the return-to-foreground frame has a sane dt.
            if (!active) { lastMs = SystemClock.elapsedRealtime(); delay(250L); continue }
            // R4: the sheet's TOP edge (root px; MAX_VALUE when closed) RIGIDLY
            // pushes the baseline up while the sheet rises; on close the
            // displacement falls back to the anchor under gentle gravity,
            // bars, peak caps and floor caps all ride it. `kick` (E3) adds an
            // upward impulse on open that flies and lands under gravity.
            // Integrated in EVERY state, playing, paused, and idle alike.
            val anchorEff = min(seekTopPx?.floatValue ?: Float.MAX_VALUE,
                canvasHdp.floatValue * density.density - 12f)
            val sheetTop = sheetTopPx?.floatValue ?: Float.MAX_VALUE
            val sheetOpen = sheetTop < Float.MAX_VALUE / 2
            // A5/A6: while the sheet is OPEN the baseline is GLUED to it 1:1,
            // dragging down pulls the spectrum straight down with the sheet
            // (pure translation, never squish); on close it settles under
            // gentle gravity. Rising keeps the stiff spring track.
            val pushTarget = max(0f, anchorEff - sheetTop)
            if (pushTarget > push) {                        // rising: stiff track
                pushV += (pushTarget - push) * 0.45f * dtN
                pushV *= 0.70f
                push += pushV * dtN
                if (push > pushTarget) { push = pushTarget; pushV = 0f }
            } else if (sheetOpen) {                         // dragging down: GLUED
                push = pushTarget
                pushV = 0f
            } else {                                        // closed: settle under gravity
                pushV -= sheetFallGravity * dtN
                pushV *= 0.90f
                push += pushV * dtN
                if (push <= 0f) { push = 0f; if (pushV < 0f) pushV = 0f }
            }
            var kicked = false
            if (kick[0] != 0f || kick[1] != 0f) {
                kick[1] -= kickGravity * dtN
                kick[0] += kick[1] * dtN
                if (kick[0] <= 0f) { kick[0] = 0f; kick[1] = 0f }   // landed
                kicked = true
            }
            // A6: the peak-cap layer LAGS the baseline, glued up with it while
            // the sheet rises; on the way down it HANGS (FIXED_HANG_MS, the
            // desktop peak-hang constant) then falls under gravity (FIXED_ACCEL
            // scaled from points to px) until it lands back on the baseline.
            // Round-9 item 6: fixed physics, no user sliders.
            val capAccelPx = (FIXED_ACCEL * density.density).toFloat()
            if (push < lastPushVal - 0.5f && capHangUntil == 0L) capHangUntil = nowMs + FIXED_HANG_MS
            if (capPush < push) { capPush = push; capVy = 0f; capHangUntil = 0L }   // rising: glued
            else if (capPush > push + 0.5f) {                                       // lagging: hang, then fall
                if (nowMs >= capHangUntil) {
                    capVy += capAccelPx * dtN
                    capPush -= capVy * dtN
                    if (capPush <= push) { capPush = push; capVy = 0f; capHangUntil = 0L }
                }
            } else { capHangUntil = 0L }
            lastPushVal = push
            val pushMoved = abs(push - lastPush) > 0.5f   // px threshold (push is px now)
            lastPush = push
            pushArr[0] = push
            val capMoved = abs(capPush - lastCapPush) > 0.5f
            lastCapPush = capPush
            capArr[0] = capPush
            // Round-6 E2: the anchored baseline moves when the card's top edge is
            // first published (and across rotation), force one redraw so the idle
            // floor row re-anchors even while the quiet-gate below would skip ticks.
            val anchor = seekTopPx?.floatValue ?: Float.MAX_VALUE
            if (anchor != lastAnchor) { lastAnchor = anchor; tick++ }
            val dd = graph.activeDecoded()   // read fresh so track switches stay correct
            if (dd != null) {
                if (dd.sampleRate != cachedRate) {
                    cachedRate = dd.sampleRate
                    val binHz = dd.sampleRate.toDouble() / FFT_SIZE
                    for (b in 0 until bandCount) {
                        if (bandEdges[b] >= dd.sampleRate / 2.0) {
                            binStart[b] = mag.size; binEnd[b] = mag.size   // above Nyquist: empty
                        } else {
                            // Round-6 E7 (desktop Spectrum.swift:167-170): FLOOR on
                            // the low edge, CEIL on the high edge, clamped to
                            // [lo+1, N/2−1]. The Swift scan is inclusive
                            // (bandLo...bandHi); the Android scan is end-exclusive,
                            // so binEnd = bHi + 1.
                            val lo = Math.floor(bandEdges[b] / binHz).toInt().coerceAtLeast(0)
                            val hi = Math.ceil(bandEdges[b + 1] / binHz).toInt()
                            val bHi = min(FFT_SIZE / 2 - 1, max(lo + 1, hi))
                            binStart[b] = lo
                            binEnd[b] = bHi + 1
                        }
                    }
                }
                val playing = graph.isPlaying
                // Issue 4 gating: paused AND fully decayed → stop burning cycles
                // entirely (the canvas already shows the floor row).
                var maxLevel = 0f
                for (b in 0 until bandCount) { if (smoothed[b] > maxLevel) maxLevel = smoothed[b]; if (peakPhys[b] > maxLevel) maxLevel = peakPhys[b] }
                if (!playing && maxLevel < 0.005f) {
                    // Keep redrawing while the R4/A6 reaction is in flight,
                    // and tick FAST while it moves so a dragged sheet tracks 1:1.
                    if (kicked || pushMoved || capMoved) tick++
                    delay(if (kicked || pushMoved || capMoved) 16L else 120L); continue
                }
                // Round-6 E7: the desktop normalizes gravity by the ACTUAL canvas
                // height (VisualizerView.swift passes size.height); the draw scope
                // publishes it in dp (canvasHdp).
                val accelPts = (settings.accel / max(1f, canvasHdp.floatValue)).toFloat()
                val hangMs = settings.hangMs.toLong()
                val k = (1 - Math.exp(-dtSecs / releaseTau)).toFloat()   // exponential release factor
                if (playing) {
                    val frameIdx = maxOf(0, (graph.currentTimeSecs * dd.sampleRate).toInt() - FFT_SIZE / 2)
                    dd.monoRangeInto(frameIdx, FFT_SIZE, mono)
                    fft.magnitudeInto(mono, mag)
                }
                for (b in 0 until bandCount) {
                    var v: Float
                    if (playing) {
                        // Round-2 issue 8: scan only this band's precomputed bin range.
                        var best = 0f
                        var kk = binStart[b]
                        val kend = binEnd[b]
                        while (kk < kend) { if (mag[kk] > best) best = mag[kk]; kk++ }
                        // dB-log mapping with gamma ease, matches Swift (linear magnitude looked wrong).
                        val lin = max(best / norm, 1e-3f)
                        val dB = (20 * Math.log10(lin.toDouble())).toFloat()
                        v = Math.pow(max(0.0, 1 + dB / dBRange), 0.8).toFloat()
                        v = max(0f, min(1f, v))
                    } else v = 0f   // paused: release physics decay the spectrum to the floor
                    // Instant attack / smooth exponential release.
                    if (v > smoothed[b]) smoothed[b] = v else smoothed[b] += (v - smoothed[b]) * k
                    // Gravity-peak physics, rise instant, hang, then accelerate down, rest on column.
                    val r = smoothed[b]
                    if (r > peakPhys[b]) { peakPhys[b] = r; peakVy[b] = 0f; hangUntil[b] = nowMs + hangMs }
                    else if (peakPhys[b] - r > 0.004f) {
                        if (nowMs >= hangUntil[b]) {
                            peakVy[b] += accelPts * dtN
                            peakPhys[b] -= peakVy[b] * dtN
                            if (peakPhys[b] <= r) { peakPhys[b] = r; peakVy[b] = 0f }
                        }
                    } else { peakPhys[b] = r; peakVy[b] = 0f }
                    bands[b] = smoothed[b]; peaksArr[b] = peakPhys[b]
                }
                tick++   // snapshot write → canvas redraw (arrays mutated in place)
                delay(16L)   // ~60 Hz physics tick; yield the main thread (ANR guard)
            } else {
                // Round-8 item 1: the track-switch window (decoded == null). The
                // old idle branch skipped ALL band updates, so bars FROZE at their
                // last height for the ~3 s cold load. Now they fall: columns decay
                // to the floor on a fast exponential and the peak caps drop with
                // gravity under the usual hang, the switch reads as one fluid
                // motion (bars collapse → new track rises). True idle (nothing
                // moving) still parks at the slow tick.
                var maxLevel = 0f
                for (b in 0 until bandCount) {
                    if (smoothed[b] > maxLevel) maxLevel = smoothed[b]
                    if (peakPhys[b] > maxLevel) maxLevel = peakPhys[b]
                }
                if (maxLevel > 0.002f) {
                    val accelPts = (FIXED_ACCEL / max(1f, canvasHdp.floatValue)).toFloat()
                    val kFall = (1 - Math.exp(-dtSecs / 0.09)).toFloat()   // fast collapse τ=0.09 s
                    for (b in 0 until bandCount) {
                        smoothed[b] += (0f - smoothed[b]) * kFall
                        val r = smoothed[b]
                        if (peakPhys[b] - r > 0.004f) {
                            if (nowMs >= hangUntil[b]) {
                                peakVy[b] += accelPts * dtN
                                peakPhys[b] -= peakVy[b] * dtN
                                if (peakPhys[b] <= r) { peakPhys[b] = r; peakVy[b] = 0f }
                            }
                        } else { peakPhys[b] = r; peakVy[b] = 0f }
                        bands[b] = smoothed[b]; peaksArr[b] = peakPhys[b]
                    }
                    tick++
                    delay(16L)
                } else {
                    // A3: idle = static flat peak caps lying on the baseline, no
                    // floor row, nothing to settle, nothing animated per tick. Only
                    // the sheet reaction (push / cap lag / kick) needs redraws.
                    if (kicked || pushMoved || capMoved) tick++
                    delay(if (kicked || pushMoved || capMoved) 16L else 60L)
                }
            }
        }
    }
    // VFD segmented spectrum, mirrors Swift VisualizerView. No panel box: the canvas IS
    // the deep black. Idle (nothing loaded): peak-hold caps lie FLAT above the seek
    // window (the floor-tile row was removed per Orora Player item 16) so the canvas is never
    // an empty ground; playing: every column keeps a ≥1-row cap.
    // R4-critic item 7: the two per-frame Path allocations are hoisted into a
    // remember'd cache (reset()+mutate, same pattern as Turntable's
    // PlinthCache / the RampCache below), so the draw scope only appends.
    val pathCache = remember { SpectrumPathCache() }
    Box(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            tick   // subscribe the draw scope to physics ticks (redraw without recomposition churn)
            // Round-6 E7: publish the ACTUAL canvas height (dp), the physics
            // loop divides accel by it (desktop parity).
            canvasHdp.floatValue = size.height / density.density
            val pad = 12f
            // A4: seekTopPx now carries a NEGATIVE overlap, the flat idle cap
            // baseline sits fully above the card, always visible.
            // A5: geometry comes from the UNPUSHED anchor (hFixed), the sheet's
            // push TRANSLATES the whole spectrum up (clipped at the screen top);
            // it never compresses the segments. Landscape (null): bottom anchor.
            val anchorY = min(size.height - pad, seekTopPx?.floatValue ?: Float.MAX_VALUE)
            val hFixed = (anchorY - pad).coerceAtLeast(1f)
            val baseY = anchorY - pushArr[0] - kick[0]        // bars baseline (pushed)
            val capBaseY = anchorY - capArr[0] - kick[0]      // cap layer (lags, A6)
            // A1: FULL-BLEED, columns tile the entire width, edge to edge.
            val w = size.width
            if (w > 60f && hFixed > 24f) {
                // A2: UNIFORM SEAMS, ONE shared segment height snapped to WHOLE
                // device pixels; row gap + radius derive from it (also whole px);
                // every seam y = gridBase − (r+1)·segH − r·rGap with integer
                // segH/rGap → identical, pixel-aligned seams across all 25 bands.
                // A5: rows come from hFixed (UNPUSHED) so a sheet push can never
                // re-scale the segments.
                val gapR = 0.5f; val rowGapR = 0.5f
                val widthUnits = bandCount * 4f + (bandCount - 1) * gapR
                val segH_w = w / widthUnits                 // width-bound segment size
                val segH_h8 = hFixed / (8f * (1f + rowGapR)) // 8-row base look
                var segH: Float; var rows: Int
                if (segH_w <= segH_h8) {                    // wide/normal: width binds
                    segH = Math.max(2f, Math.floor(segH_w.toDouble()).toFloat())
                    val rG = Math.max(1f, Math.floor((segH * rowGapR).toDouble()).toFloat())
                    rows = Math.max(1, Math.min(Math.floor(((hFixed + rG) / (segH + rG)).toDouble()).toInt(), 120))
                } else {                                    // tall/narrow: 8 rows
                    segH = Math.max(2f, Math.floor(segH_h8.toDouble()).toFloat()); rows = 8
                }
                val rGap = Math.max(1f, Math.floor((segH * rowGapR).toDouble()).toFloat())
                // Round-9 item 4 (seam root cause): corner radius RETIRED. Every
                // segment was a rounded rect, at small segH the 1 px corner AA
                // softened the seam edges unevenly row to row (the hairline
                // banding visible on the physical phone, invisible to scrcpy).
                // Crisp rectangles on integer-snapped geometry give ONE uniform
                // seam everywhere: no AA, no per-corner coverage variance.
                val radius = 0f
                // A1: columns tile the FULL width with uniform seam `gap`; the
                // ≤ 24px remainder lands on the first columns (integer widths).
                val gap = rGap
                val colSpace = w - gap * (bandCount - 1)
                val bw0 = Math.floor((colSpace / bandCount).toDouble()).toFloat()
                val extra = (colSpace - bw0 * bandCount).toInt()
                val gridBase = Math.floor(baseY.toDouble()).toFloat()   // px-snapped bar grid
                val capGrid = Math.floor(capBaseY.toDouble()).toFloat() // px-snapped cap grid (A6)
                val idle = graph.activeDecoded() == null
                // A3: NO floor row anywhere, every cap (idle included) lies flat
                // on its baseline in peak color. A6: caps ride the LAGGING cap
                // grid, so they visibly hang + fall after the baseline.
                // R4-critic item 7: reused paths (no per-frame allocation).
                pathCache.reset()
                val litPath = pathCache.lit; val capPath = pathCache.cap
                var x = 0f
                for (i in 0 until bandCount) {
                    val bw = bw0 + if (i < extra) 1f else 0f
                    val v = bands[i]; val pv = peaksArr[i]
                    val lit = if (idle) 0 else min(rows, Math.round(v * rows))
                    for (r in 0 until lit) {                 // lit segments from the bottom
                        val y = gridBase - (r + 1) * segH - r * rGap
                        litPath.addRoundRect(RoundRect(Rect(x, y, x + bw, y + segH), radius, radius))
                    }
                    // Peak cap at max(peak, lit), at rest (idle) it lies FLAT on
                    // the baseline (capRow 0), never in floor color.
                    val peakRow = if (idle) 0 else min(rows, Math.round(pv * rows))
                    val capRow = if (idle) 0 else min(rows - 1, max(peakRow, lit))
                    val cy = capGrid - (capRow + 1) * segH - capRow * rGap
                    capPath.addRoundRect(RoundRect(Rect(x, cy, x + bw, cy + segH), radius, radius))
                    x += bw + gap
                }
                if (!idle) {
                    // Round-6 E6 / R3: SOLID by default; the Niji preset (gradientMode)
                    // swaps in the cyan→magenta→gold height gradient (cached brush).
                    if (settings.gradientMode) drawPath(litPath, ramp.brush(gridBase, pad))
                    else drawPath(litPath, mainCol)
                }
                drawPath(capPath, peakCol)                   // all peak caps (one path)
            }
        }
    }
}

// Round-6 E6: the previous cyan→magenta→gold HEIGHT gradient, restored behind
// the settings flag as one named preset (虹 Niji). Cached brush, rebuilt only
// when the bar-area height changes materially (quantized to 8 px steps so the
// E3 push displacement doesn't thrash allocation). Solid stays the default.
// Round-15 item 1: the stops now READ FROM Presets.gradient instead of being
// hardcoded copies, the rendered bars, the chip swatch and the tap handler
// share ONE source of truth, so the gradient can never drift away from the
// colors the chip displays/applies.
private val GRAD_CYN = hexToColor(Presets.gradient.bars)
private val GRAD_MAG = hexToColor(Presets.gradient.peaks)
private val GRAD_GOLD = hexToColor(Presets.gradient.floor)
private class RampCache {
    private var qh = -1f
    private var cached: Brush? = null
    fun brush(bottomY: Float, topY: Float): Brush {
        val q = Math.round((bottomY - topY) / 8f) * 8f
        val b = cached
        if (b == null || qh != q) {
            qh = q
            return Brush.linearGradient(
                colors = listOf(GRAD_CYN, GRAD_MAG, GRAD_GOLD),
                start = Offset(0f, bottomY), end = Offset(0f, topY),
            ).also { cached = it }
        }
        return b
    }
}

/** R4-critic item 7: remembered Path cache for the spectrum draw scope,
 *  reset() + mutate each tick instead of allocating two Paths per frame
 *  (same pattern as Turntable's PlinthCache). */
private class SpectrumPathCache {
    val lit = Path()
    val cap = Path()
    fun reset() { lit.reset(); cap.reset() }
}

// ── R4: the emerging sheet ────────────────────────────────────────────────────
// The panel covers SHEET_FULL_COVERAGE of the screen at FULL (leaving a top
// sliver where the pushed spectrum's bottom stays visible); MIDWAY is the
// first detent. Corners match the seek-bar window's radius so the sheet reads
// as one continuous surface emerging from under the card.
private const val SHEET_FULL_COVERAGE = 0.92f
private const val SHEET_MID = 0.5f
// Round-8 item 3: PORTRAIT detents. The home pane's top edge lands at
// SHEET_HOME_P coverage, so collapsing the overlay there is seamless, the
// embedded pane underneath is the same component with the same state.
// SHEET_EXPAND_P is the first pull-up; 1f the second.
private const val SHEET_HOME_P = 0.65f   // round-9 3a: sheet home top ≈ 40% from screen top = pane top (seamless collapse)
private const val SHEET_EXPAND_P = 0.88f
// Round-9 item 3a: the docked queue window (pane + transport card) takes the
// BOTTOM 60% of the portrait screen; the spectrum keeps the top 40%. The pane
// height is the fraction minus the measured card height so the whole docked
// Column lands at exactly 60% and the sheet's home detent (SHEET_HOME_P)
// collapses seamlessly onto the pane's top edge.
private const val PANE_FRACTION = 0.60f
private val SheetShape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)

/** Round-12 item 7: THE ONE pull-up pill. The queue window used to render two
 *  different handles depending on state, a 40x5dp bubble at 0.35 alpha on the
 *  home pane and the 28x4dp strip (0.3 alpha) on the sheet, so the pill kept
 *  changing between two renderings as the window was pulled up/down (and the
 *  themes window, which always showed the strip, looked like a different
 *  window's chrome). This capsule, 28x4dp, 2dp radius, TextMuted @ 30%, is
 *  now the ONLY handle: home pane bubble, EmergingSheet drag strip, and (via
 *  the strip) the themes window all render it identically, at every detent. */
@Composable
private fun SheetPill(modifier: Modifier = Modifier) {
    Box(modifier = modifier
        .size(width = 28.dp, height = 4.dp)
        .clip(RoundedCornerShape(2.dp))
        .background(TextMuted.copy(alpha = 0.3f)))
}

/** R4: the custom sheet panel. Z-order is set by the caller (declared AFTER
 *  SpectrumPanel, BEFORE the seek-bar card) so it reads as emerging from UNDER
 *  the seek window: spectrum < sheet < card. The panel is SHEET_FULL_COVERAGE
 *  of the screen tall, bottom-docked, translated by (1 - progress) of its own
 *  height via graphicsLayer, progress 0 = fully hidden, 0.5 = midway detent,
 *  1 = full. A top drag strip owns pull-down-to-close / detent snapping /
 *  fling-up-to-promote; the list content scrolls independently inside. The
 *  caller publishes progress → sheet top edge so the spectrum's push/fall
 *  reaction is coupled to the ACTUAL sheet position. */
@Composable
private fun EmergingSheet(
    progress: Animatable<Float, AnimationVector1D>,
    modifier: Modifier = Modifier,
    // R4-critic item 1: the sheet publishes its REAL drawn top (spectrum push
    // coupling) and takes the card-top / nav-top / root-height anchors so its
    // content can pad itself clear of the floating card and the nav-bar strip.
    // (sheetTopOut is MutableFloatState, FloatState.floatValue is read-only.)
    sheetTopOut: MutableFloatState? = null,
    clearTopPx: FloatState? = null,
    navTopPx: FloatState? = null,
    rootHPx: FloatState? = null,
    // Round-8 item 3: portrait drag-down collapses onto the home detent
    // instead of closing; landscape keeps free-stop + close.
    landscape: Boolean = false,
    onClosed: () -> Unit,
    content: @Composable () -> Unit,
) {
    val panelH = remember { mutableFloatStateOf(1f) }
    // R4 drag-strip plumbing: the gesture scope lives OUTSIDE the restricted
    // awaitEachGesture scope, so Animatable updates run as cancellable launches;
    // snapJob keeps only the LATEST drag value in flight.
    val sheetScope = rememberCoroutineScope()
    val snapJob = remember { arrayOfNulls<Job>(1) }
    val dragSlopPx = with(LocalDensity.current) { 18.dp.toPx() }
    // Root-space Y of the panel's UNTRANSLATED layout top (rootH * 0.08); refreshed
    // by the positioning callback so the gesture can rebuild root coords.
    val layoutTopPx = remember { mutableFloatStateOf(Float.MAX_VALUE) }
    // R4-critic item 1: dynamic bottom padding for the sheet CONTENT, while
    // the panel floats over the docked card (any progress < FULL translates
    // the panel down), the content viewport would extend behind the card and
    // into the system nav-bar strip. Padding = (content-bottom in root space)
    // − card-top ends the list exactly at the card's top edge, so no row ever
    // hides behind the card or leaks into the nav strip. At FULL this reduces
    // to the critic's (rootH − cardTop) form.
    val contentPadPx = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(progress) {
        snapshotFlow { Triple(progress.value, panelH.floatValue, layoutTopPx.floatValue) }
            .collect { (p, ph, top) ->
                val valid = top < Float.MAX_VALUE / 2 && ph > 1f
                val drawnTop = if (valid) top + (1f - p) * ph else Float.MAX_VALUE
                sheetTopOut?.let { s ->
                    s.floatValue = if (!valid || p <= 0.001f) Float.MAX_VALUE else drawnTop
                }
                val clear = clearTopPx?.floatValue ?: Float.MAX_VALUE
                val navTop = navTopPx?.floatValue ?: Float.MAX_VALUE
                val rootH = rootHPx?.floatValue ?: 0f
                contentPadPx.floatValue = if (valid && clear < Float.MAX_VALUE / 2 &&
                    navTop < Float.MAX_VALUE / 2 && rootH > 0f) {
                    val innerBottom = drawnTop + ph - (rootH - navTop) // content region bottom (insets removed)
                    max(0f, innerBottom - clear)
                } else 0f
            }
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .fillMaxHeight(SHEET_FULL_COVERAGE)
            .graphicsLayer { translationY = (1f - progress.value) * size.height }
            .onGloballyPositioned {
                panelH.floatValue = it.size.height.toFloat()
                layoutTopPx.floatValue = it.positionInRoot().y - (1f - progress.value) * it.size.height
            }
            .background(Surface, SheetShape)
            .border(1.dp, CardBorder, SheetShape)
            // R4-critic item 1: the panel's CONTENT stops at the nav-bar top,
            // placed after background/border so the sheet SURFACE still runs
            // full-height under the nav strip (normal bottom-sheet look) while
            // rows/fields never render there.
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
    ) {
        // Drag strip: pull DOWN closes (or drops a detent), fling UP promotes
        // to full. Drag maps 1:1 to progress across the panel's own height.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                // Round-12 item 5: keyed on `landscape` (stale-capture hygiene,
                // the sheet only composes in portrait, but the strip's release
                // physics read `landscape` too).
                .pointerInput(landscape) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val startP = progress.value
                        // R4 BUGFIX: pointer coords inside the strip are LOCAL to the
                        // panel's moving graphics layer, as the panel translates with
                        // the finger, local deltas shrink (feedback loop: the drag could
                        // never move progress, release re-promoted to the old detent).
                        // Reconstruct ROOT-space Y: localY + layoutTop + layerTranslation.
                        // The feedback term cancels algebraically, so draggedP tracks the
                        // finger exactly (grab offset preserved).
                        val layoutTop = layoutTopPx.floatValue
                        val phAtDown = max(1f, panelH.floatValue)
                        val rootY0 = down.position.y + layoutTop + (1f - startP) * phAtDown
                        var lastRootY = rootY0
                        var draggedP = startP  // latest dragged value, the release
                                                // logic reads THIS, not the Animatable
                                                // (whose last snap may lag a dispatch)
                        var vel = 0f            // px/frame, positive = downward
                        var moved = false
                        // R4-critic item 8: frame-rate-independent fling, the
                        // per-event delta is normalized by the MEASURED
                        // inter-event time (in 16ms frame units, clamped)
                        // instead of assuming 16ms events, so the release
                        // velocity means the same on 60/90/120Hz panels.
                        var lastEvtMs = SystemClock.elapsedRealtime()
                        do {
                            val e = awaitPointerEvent()
                            val c = e.changes.firstOrNull { it.id == down.id } ?: continue
                            val ph = max(1f, panelH.floatValue)
                            val rootY = c.position.y + layoutTop + (1f - progress.value) * ph
                            val dy = rootY - lastRootY
                            lastRootY = rootY
                            if (!moved && abs(rootY - rootY0) > dragSlopPx) moved = true
                            if (moved) {
                                val nowMs = SystemClock.elapsedRealtime()
                                val frameUnits = ((nowMs - lastEvtMs) / 16f).coerceIn(0.25f, 4f)
                                lastEvtMs = nowMs
                                vel = vel * 0.55f + (dy / frameUnits) * 0.45f
                                draggedP = (startP - (rootY - rootY0) / ph).coerceIn(if (landscape) 0f else SHEET_HOME_P, 1f)
                                // Animatable updates are suspend and the gesture scope
                                // is @RestrictsSuspension → run them as cancellable
                                // launches on the sheet's own scope; only the LATEST
                                // stays in flight.
                                snapJob[0]?.cancel()
                                snapJob[0] = sheetScope.launch { progress.snapTo(draggedP) }
                                c.consume()
                            }
                        } while (e.changes.any { it.pressed })
                        if (moved) {
                            // Items 2/3 (feedback round 7): free-stop release,
                            // fling up opens FULL, fling down closes from
                            // anywhere in landscape; in portrait the panel can
                            // only collapse onto the home detent, never close.
                            // Round-11 item 5: the portrait close-call is REMOVED
                            //, a release AT the home detent (drag-down from the
                            // pill/handle) used to fire onClosed(), which removed
                            // the overlay for a frame before the embedded pane
                            // re-composed → the split-second blank space. The
                            // sheet now simply rests at SHEET_HOME_P (portrait
                            // never closes the queue window).
                            val target = sheetReleaseTarget(draggedP, vel, landscape)
                            snapJob[0]?.cancel()
                            sheetScope.launch {
                                progress.animateTo(target, spring(stiffness = 1100f, dampingRatio = 0.86f))
                                if (target <= 0f) onClosed()
                            }
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            // Round-12 item 7: THE shared SheetPill (was an inline 28x4 Box,
            // identical values, now one composable so the strip, the home-pane
            // bubble and the themes window can never drift apart again).
            SheetPill()
        }
        // R4-critic item 1: content viewport ends at the card's top edge while
        // the panel floats over it (see contentPadPx above).
        Box(modifier = Modifier.weight(1f).fillMaxWidth()
                .padding(bottom = with(LocalDensity.current) { contentPadPx.floatValue.toDp() })) { content() }
    }
}

/** Items 2/3 (feedback round 7): release rules shared by EVERY sheet drag
 *  surface (strip, tab row, themes header, portrait card, root-open drag): a
 *  fast push-up opens FULL, a fast drop closes from anywhere, a release near
 *  the bottom closes, and a slow release RESTS wherever the finger left the
 *  panel, detents are suggestions now, not locks. */
private fun sheetReleaseTarget(p: Float, vel: Float, landscape: Boolean): Float = when {
    // vel is px per 16ms-frame: |vel| > 13 ≈ 0.8 px/ms = a real flick.
    // Landscape: free-stop physics (fling up FULL, fling down close, slow
    // release rests). Portrait: the pane is home, drag-down collapses to the
    // home detent (never closes), drag-up expands one detent, slow release
    // snaps to the nearest portrait detent.
    vel < -13f -> if (landscape) 1f else if (p >= 0.94f) 1f else SHEET_EXPAND_P
    vel > 13f -> if (landscape) 0f else SHEET_HOME_P
    p < 0.12f -> if (landscape) 0f else SHEET_HOME_P
    landscape -> p
    else -> when {
        p >= 0.94f -> 1f
        p > 0.8f -> SHEET_EXPAND_P
        else -> SHEET_HOME_P
    }
}

/** Item 1/3 (feedback round 7): vertical detent drag for surfaces OUTSIDE the
 *  panel (tab row, themes header, portrait card). Root-space Y, no
 *  graphics-layer feedback term needed because none of these translate with
 *  the panel. Maps finger delta 1:1 onto progress. */
@Composable
private fun Modifier.sheetDetentDrag(
    progress: Animatable<Float, AnimationVector1D>,
    rootHPx: FloatState,
    scope: CoroutineScope,
    onClose: () -> Unit,
    landscape: Boolean = false,
): Modifier {
    val snapJob = remember { arrayOfNulls<Job>(1) }
    val slopPx = with(LocalDensity.current) { 18.dp.toPx() }
    // Round-12 item 5: KEY the gesture on `landscape`, pointerInput(Unit) kept
    // the block (and its captured `landscape` value) from the FIRST composition
    // forever, so after a rotation a detent drag still ran with stale
    // orientation captures. Re-keying restarts the block with fresh captures on
    // every orientation change. (These surfaces are portrait-only in practice,
    // the sheet never composes in landscape, but the key makes the no-op
    // guarantee structural instead of incidental.)
    return pointerInput(landscape) {
        awaitEachGesture {
            val down = awaitFirstDown()
            val ph = max(1f, rootHPx.floatValue * SHEET_FULL_COVERAGE)
            var lastY = down.position.y
            var moved = false
            var draggedP = progress.value
            var vel = 0f
            var lastMs = SystemClock.elapsedRealtime()
            do {
                val e = awaitPointerEvent()
                val c = e.changes.firstOrNull { it.id == down.id } ?: continue
                val dy = c.position.y - lastY
                lastY = c.position.y
                if (!moved && abs(dy) > slopPx) moved = true
                if (moved) {
                    val now = SystemClock.elapsedRealtime()
                    val frameUnits = ((now - lastMs) / 16f).coerceIn(0.25f, 4f)
                    lastMs = now
                    vel = vel * 0.55f + (dy / frameUnits) * 0.45f
                    draggedP = (draggedP - dy / ph).coerceIn(if (landscape) 0f else SHEET_HOME_P, 1f)
                    snapJob[0]?.cancel()
                    snapJob[0] = scope.launch { progress.snapTo(draggedP) }
                    c.consume()
                }
            } while (e.changes.any { it.pressed })
            if (moved) {
                val target = sheetReleaseTarget(draggedP, vel, landscape)
                snapJob[0]?.cancel()
                snapJob[0] = scope.launch {
                    progress.animateTo(target, spring(stiffness = 1100f, dampingRatio = 0.86f))
                    // Round-11 item 5: portrait never closes at the home detent
                    // (see EmergingSheet strip, same root cause: the close-call
                    // here flashed the blank space on a drag-down release).
                    if (target <= 0f) onClose()
                }
            }
        }
    }
}

/** Round-9 item 3a: the OPEN gesture on the pane HEADER (tab row), watches
 *  the pointer in the INITIAL pass, i.e. BEFORE the tab clickables consume
 *  it. A tap (no slop movement) passes through untouched so tabs still
 *  switch; a vertical drag past slop opens the sheet and tracks the finger
 *  1:1 (consuming everything after, so the tab click can never fire). This
 *  is what makes "drag from ANY static content" true, the list still owns
 *  its own scrolls, the header now owns pull-ups. */
// Round-10 item 6: headerOpenDrag REMOVED. Two competing open-drag owners
// (this Initial-pass header gesture + the root gesture) fought over the same
// finger, and this node's disposal on the sheetKind 0→1 flip ate the release
// velocity mid-flight, the phone never expanded the sheet. The root gesture
// (rootOpenSheetDrag) is now the single owner; see its call site above.

/** Item 1/3 (feedback round 7): the OPEN gesture, a vertical swipe from
 *  anywhere on the home surface (except the bottom system-gesture band) pulls
 *  the sheet up 1:1 with the finger; release follows sheetReleaseTarget. */
@Composable
private fun Modifier.rootOpenSheetDrag(
    isSheetOpen: () -> Boolean,
    rootHPx: FloatState,
    navTopPx: FloatState,
    progress: Animatable<Float, AnimationVector1D>,
    scope: CoroutineScope,
    onOpened: () -> Unit,
    onClose: () -> Unit,
    landscape: Boolean = false,
): Modifier {
    val snapJob = remember { arrayOfNulls<Job>(1) }
    val slopPx = with(LocalDensity.current) { 18.dp.toPx() }
    // Round-12 item 5: KEY the gesture on `landscape`, pointerInput(Unit) kept
    // the block (and its captured `landscape` value) from the FIRST composition
    // forever: after rotating to landscape the root drag STILL thought it was
    // portrait, so a vertical swipe ran onOpened() → sheetKind = 1 in landscape
    // (where the sheet never draws), the round-12 strand (flicker-up + dead
    // taps). Re-keying restarts the block with fresh captures, so the
    // landscape early-return below is now provably live.
    // Round-12 item 5 (ANR fix, 3 traces on 2026-12-11): do NOT install the
    // root drag in landscape AT ALL. The in-body
    // `if (landscape) return@awaitEachGesture` gate sat BEFORE the first
    // suspension point: awaitEachGesture's outer loop re-enters the body on
    // every pointer-event pass, the gate returns without suspending, and the
    // main thread spins in a tight allocation loop, ANR on the first
    // landscape tap, with the starved spectrum physics loop freezing the bars
    // flat right after rotation. Installing nothing keeps the round-11
    // guarantee (the root drag never fires in landscape) with zero spin; the
    // re-key below still restarts the block on orientation change, so the
    // stale-capture strand (flicker-up + dead taps) stays fixed.
    if (landscape) return this
    return pointerInput(landscape) {
        awaitEachGesture {
            // awaitFirstDown FIRST: a gate that returns before any suspension
            // point makes awaitEachGesture re-enter in a tight spin (ANR #1).
            // Round-10 issue 6: requireUnconsumed = FALSE, the pill/tab/
            // header area is CLICKABLE (tab buttons consume the DOWN event),
            // so with the default requireUnconsumed=true the root gesture
            // never saw a down starting there and the sheet never opened on
            // the exact region users swipe from. Ownership is decided on the
            // MOVE below (a child that consumes a move owns the gesture).
            val down = awaitFirstDown(requireUnconsumed = false)
            // Only while the sheet is closed: with a sheet up, vertical drags
            // belong to list scrolling / the chrome detent drags.
            if (isSheetOpen()) return@awaitEachGesture
            val rootH = rootHPx.floatValue
            val navTop = navTopPx.floatValue
            // Item 1 exception: the bottom system-gesture band is Android's home
            // gesture, never steal it.
            if (rootH > 0f && navTop < Float.MAX_VALUE / 2 && down.position.y > navTop - 8f) return@awaitEachGesture
            var lastY = down.position.y
            var moved = false
            var opened = false
            var draggedP = 0f
            var vel = 0f
            var lastMs = SystemClock.elapsedRealtime()
            val ph = max(1f, rootH * SHEET_FULL_COVERAGE)
            do {
                val e = awaitPointerEvent()
                val c = e.changes.firstOrNull { it.id == down.id } ?: continue
                // Round-10 issue 6: SINGLE-OWNER open-drag. This root gesture is
                // the sole owner, it lives on the stable root Box and SURVIVES
                // the sheetKind 0→1 flip (the old header gesture's node was
                // disposed mid-flight, killing its release logic so the sheet
                // never expanded). If a CHILD (the queue list's scrollable)
                // already consumed this move in the Main pass (children dispatch
                // before ancestors), the list owns the gesture, yield entirely
                // so list scrolling is never stolen.
                if (!moved && c.isConsumed) return@awaitEachGesture
                val dy = c.position.y - lastY
                lastY = c.position.y
                // Round-10 issue 6: CUMULATIVE slop from the down point (not
                // per-event). The old per-event check (abs(dy) > 18dp) never
                // tripped on 120 Hz phones where per-event dy is ~5-20 px, so
                // the sheet never opened. Cumulative travel trips reliably on
                // every refresh rate, same approach as the EmergingSheet strip.
                if (!moved && abs(c.position.y - down.position.y) > slopPx) moved = true
                if (moved) {
                    if (!opened) { opened = true; onOpened() }
                    val now = SystemClock.elapsedRealtime()
                    val frameUnits = ((now - lastMs) / 16f).coerceIn(0.25f, 4f)
                    lastMs = now
                    vel = vel * 0.55f + (dy / frameUnits) * 0.45f
                    // Round-11 item 5: in portrait the sheet NEVER goes below
                    // SHEET_HOME_P during an open-drag, the old 0f..1f coerce
                    // let a downward flick take the sheet past its home detent,
                    // which triggered onClosed() and left a blank space for a
                    // split second before snapping back. Landscape keeps 0f..1f
                    // (free-stop physics, though landscape sheets no longer exist
                    // per items 1-3, this path is portrait-only in practice).
                    val dragMin = if (landscape) 0f else SHEET_HOME_P
                    draggedP = (-dy / ph).coerceIn(dragMin, 1f)
                    snapJob[0]?.cancel()
                    snapJob[0] = scope.launch { progress.snapTo(draggedP) }
                    c.consume()
                }
            } while (e.changes.any { it.pressed })
            if (opened) {
                val target = sheetReleaseTarget(draggedP, vel, landscape)
                snapJob[0]?.cancel()
                snapJob[0] = scope.launch {
                    progress.animateTo(target, spring(stiffness = 1100f, dampingRatio = 0.86f))
                    // Round-11 item 5: portrait never closes at the home detent
                    //, a release here rests at SHEET_HOME_P instead of removing
                    // the overlay for a frame (blank-space flash fix).
                    if (target <= 0f) onClose()
                }
            }
        }
    }
}

/** Round-6 override 5: the SINGLE ⋮ overflow control at the TOP-RIGHT of the
 *  seek-bar window, next to the song name (replaces the round-5 three-button
 *  strip). Opens the options surface, Themes / Folders / More as tabs inside,
 *  animating up from the bottom. Minimal footprint; never competes with
 *  playback actions. */
@Composable
private fun OverflowDots(onClick: () -> Unit) {
    // Round-9 item 5: the 3-bar slider glyph is REPLACED by a narrow
    // vertical 3-dot button, the title row keeps its width for the song
    // name; the dot column is the smallest readable overflow affordance.
    IconButton(onClick = onClick, modifier = Modifier.size(width = 20.dp, height = 32.dp)) {
        Icon(
            Icons.Rounded.MoreVert, contentDescription = "Options",
            tint = TextMuted, modifier = Modifier.size(20.dp),
        )
    }
}

/** R4-critic item 4: the macOS scrubber (TransportStrip.swift:143-152), a
 *  4dp capsule track (#2A2E38 inactive / accent active), an 11dp accent thumb
  *  with the pointer owning the position while dragging (commit-on-release is
 *  the caller's job), inside a 22dp vertical touch zone ("the visible bar is
 *  4pt, but the gesture needs a comfortable target"). The thumb is hidden
 *  when there is no track yet (macOS: opacity 0 while duration == 0). */
@Composable
private fun Scrubber(
    value: Float, maxValue: Float, showThumb: Boolean, enabled: Boolean, accent: Color,
    onScrub: (Float) -> Unit, onCommit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    Box(modifier = modifier
        .height(22.dp)
        .pointerInput(enabled, maxValue) {
            if (!enabled) return@pointerInput
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                fun applyAt(x: Float) {
                    val w = size.width.toFloat()
                    if (w > 1f) onScrub((x / w).coerceIn(0f, 1f) * maxValue)
                }
                applyAt(down.position.x)
                do {
                    val e = awaitPointerEvent()
                    val c = e.changes.firstOrNull { it.id == down.id } ?: continue
                    if (c.pressed) applyAt(c.position.x)
                } while (e.changes.any { it.pressed })
                onCommit()
            }
        },
        contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val cy = size.height / 2f
            val trackH = with(density) { 4.dp.toPx() }
            val thumbR = with(density) { 5.5.dp.toPx() }
            val frac = if (maxValue > 0f) (value / maxValue).coerceIn(0f, 1f) else 0f
            val activeCol = if (enabled) accent else TextFaint.copy(alpha = 0.45f)
            val thumbCol = if (enabled) accent else TextFaint
            // inactive track (full width capsule)
            drawRoundRect(color = Color(0xFF2A2E38), topLeft = Offset(0f, cy - trackH / 2f),
                size = Size(w, trackH), cornerRadius = CornerRadius(trackH / 2f, trackH / 2f))
            // active track (0 → frac)
            if (frac > 0f) drawRoundRect(color = activeCol, topLeft = Offset(0f, cy - trackH / 2f),
                size = Size(w * frac, trackH), cornerRadius = CornerRadius(trackH / 2f, trackH / 2f))
            // thumb, hidden until a track exists (macOS opacity rule)
            if (showThumb) drawCircle(color = thumbCol, radius = thumbR, center = Offset(w * frac, cy))
        }
    }
}

/** R4-critic item 9: the macOS 'shuffle' glyph (TransportStrip.swift:380) per
 *  REPORT §5, two crossing strands in a 24dp box, 2dp stroke with round
 *  caps/joins, and SOLID triangle arrowheads at the right tips (not stroked
 *  chevrons). */
@Composable
private fun ShuffleGlyph(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.semantics { contentDescription = "Shuffle" }) {
        val k = size.width / 24f
        val stroke = Stroke(width = 2f * k, cap = StrokeCap.Round, join = StrokeJoin.Round)
        // strand A: bottom-left → top-right
        drawPath(Path().apply {
            moveTo(4f * k, 17f * k); lineTo(8.5f * k, 17f * k)
            lineTo(15.5f * k, 7f * k); lineTo(18.4f * k, 7f * k)
        }, tint, style = stroke)
        // strand B: top-left → bottom-right
        drawPath(Path().apply {
            moveTo(4f * k, 7f * k); lineTo(8.5f * k, 7f * k)
            lineTo(15.5f * k, 17f * k); lineTo(18.4f * k, 17f * k)
        }, tint, style = stroke)
        // solid triangle arrowheads at the right tips
        drawPath(Path().apply {
            moveTo(18.2f * k, 4.9f * k); lineTo(18.2f * k, 9.1f * k); lineTo(22f * k, 7f * k); close()
        }, tint)
        drawPath(Path().apply {
            moveTo(18.2f * k, 14.9f * k); lineTo(18.2f * k, 19.1f * k); lineTo(22f * k, 17f * k); close()
        }, tint)
    }
}

/** Round-5 change 5: walks a user-chosen SAF folder tree (ACTION_OPEN_DOCUMENT_TREE)
 *  and appends its audio files to the library. Recursive with a depth cap;
 *  name-deduped against the MediaStore results via `seen` (lowercased display
 *  names, MediaStore wins). Track ids derive from the document id in a
 *  NEGATIVE space so they can never collide with MediaStore row ids and stay
 *  stable across rescans (playlists keep working). Any failure here (revoked
 *  grant, vanished folder) is caught by scanLibrary's runCatching, it can
 *  never break the library scan. */
/** Round-15 (S5): 64-bit track id derived from a string, merges TWO
 *  independent 32-bit hashes (the plain String.hashCode and a salted variant)
 *  into one Long: upper 32 bits from the plain hash, lower 32 from the salted
 *  one. Two different strings now need BOTH halves to collide (~2^-64) instead
 *  of one (~2^-32, a real birthday-collision risk across a large library,
 *  where colliding ids make playlist trackIds resolve to the wrong track).
 *  Deterministic per string, so playlist trackIds keep resolving across
 *  rescans exactly like the MediaStore _ID path. */
private fun trackId64(s: String): Long {
    val hi = s.hashCode().toLong() shl 32
    val lo = (s + "|orora").hashCode().toLong() and 0xFFFFFFFFL
    return hi or lo
}

private fun scanSafTree(context: android.content.Context, treeUri: Uri, docId: String?, out: MutableList<Track>, seen: MutableSet<String>, depth: Int) {
    if (depth > 8 || out.size > 5000) return
    // Tree URIs need the *UsingTree* builders: buildChildDocumentsUri /
    // buildDocumentUri take (authority, documentId) STRINGS and throw on a
    // content://…/tree/… URI. Root level: the document id embedded in the tree
    // URI ("primary:Music"). Subdirectories: the parent row's COLUMN_DOCUMENT_ID
    // within the SAME tree, the tree URI never changes down the recursion.
    val targetDocId = docId ?: DocumentsContract.getTreeDocumentId(treeUri) ?: return
    val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, targetDocId)
    val proj = arrayOf(
        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_MIME_TYPE,
        DocumentsContract.Document.COLUMN_SIZE,
    )
    context.contentResolver.query(childrenUri, proj, null, null, null)?.use { c ->
        val idIdx = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
        val nameIdx = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        val mimeIdx = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
        val sizeIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
        while (c.moveToNext()) {
            val childDocId = c.getString(idIdx) ?: continue
            val name = c.getString(nameIdx) ?: continue
            val mime = c.getString(mimeIdx) ?: ""
            if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                scanSafTree(context, treeUri, childDocId, out, seen, depth + 1)
            } else if (mime.startsWith("audio/") ||
                name.endsWith(".mp3", true) || name.endsWith(".m4a", true) ||
                name.endsWith(".flac", true) || name.endsWith(".ogg", true) ||
                name.endsWith(".wav", true) || name.endsWith(".aac", true)) {
                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childDocId)
                // Round-15F (dedupe fix): name+size key, same as the MediaStore path.
                // Two different tracks sharing a display name (in this folder or another)
                // both survive as long as their sizes differ; an exact MediaStore/SAF
                // duplicate (identical name AND size) is still collapsed to one row.
                // Providers that don't report size yield -1 on both sides, keeping the
                // cross-source dedupe consistent.
                val size = if (sizeIdx >= 0 && !c.isNull(sizeIdx)) c.getLong(sizeIdx) else -1L
                if (seen.add(name.lowercase() + "|" + size)) {
                    // Round-8 item 6: SAF imports carry no duration at scan time;
                    // the second pass in scanLibrary fills it via the retriever.
                    // Round-15 (S5): 64-bit id from two independent hashes (was
                    // -hashCode-1 of a single 32-bit hash, see trackId64).
                    out.add(Track(trackId64(childDocId), name, docUri))
                }
            }
        }
    }
}