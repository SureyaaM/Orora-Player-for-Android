package com.orora.player

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.animation.scaleIn
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf

// ── Design tokens — macOS family alignment (macos_ref REPORT §0/§2.1) ─────────
// Sheet background = the macOS sidebar panel color (#08090B = panel@50% over
// black). Rows are TRANSPARENT over it; the solid chip (#171A21) survives only
// inside dialogs + chips, which mirror macOS's #101216 popover panels.
private val SheetBackground = Color(0xFF08090B)
private val RowBackground = Color(0xFF171A21) // dialogs / chips only
private val DialogBackground = Color(0xFF101216)
private val TextPrimary = Color(0xFFE8EDF5)
private val TextMuted = Color(0xFF8A94A8)
// C6: macOS faint text is #5A6478 (durations, counts, section headers).
private val TextFaint = Color(0xFF5A6478)
private val DividerColor = Color(0xFF232C3E)
private val RowShape = RoundedCornerShape(6.dp)   // macOS row radius = 6
private val MinRowHeight = 48.dp                  // touch floor (macOS 39pt too small for fingers)

/** C6: the play state reaches the queue rows' equalizer without touching
 *  LibrarySheet's compiled signature — MainActivity provides it above the
 *  sheet. Defaults to false so standalone previews keep working. */
val LocalIsPlaying: ProvidableCompositionLocal<Boolean> = compositionLocalOf { false }

/**
 * Content of the Orora Player library bottom sheet: Queue / Playlists / Themes tabs.
 * Rendered inside the parent's ModalBottomSheet (containerColor #12141A) — this
 * composable draws only the sheet content, no Scaffold of its own.
 */
@Composable
fun LibrarySheet(
    queue: List<Track>,            // active queue (what the Queue tab lists)
    library: List<Track>,          // full scanned library
    queueSource: String,           // "Library" or a playlist name
    currentIndex: Int,             // index into queue of the playing track, -1 if none
    onPlayTrack: (Int) -> Unit,    // plays queue[index]
    onShowLibrary: () -> Unit,     // restore library as the active queue
    playlistStore: PlaylistStore,
    playlistsVersion: Int,         // recompose trigger; derive entries via remember(playlistsVersion)
    onPlaylistsChanged: () -> Unit,// call after ANY playlistStore mutation
    onPlayPlaylist: (PlaylistStore.PlaylistEntry) -> Unit,
    settings: Settings,
    onSettingsChanged: () -> Unit, // call after ANY settings mutation (parent re-reads prefs)
    onAddSongs: () -> Unit,        // parent launches the file picker
    onSearchOpen: () -> Unit = {}, // parent promotes the sheet to FULL when search opens
    // Item 8 (feedback round 7): FOLDERS joins the queue sheet as a third tab so
    // the options surface stays themes-only. The parent owns the tab index so the
    // ⋮ control can tell "folder window open" and close on press (item 6).
    onAddFolder: () -> Unit = {},
    onRemoveFolder: (String) -> Unit = {},
    onRescan: () -> Unit = {},
    selectedTab: Int = 0,
    onTabSelected: (Int) -> Unit = {},
    // Item 1/3 (feedback round 7): the parent wires a vertical detent drag onto
    // the tab row so the sheet moves from anywhere above the scrolling list.
    headerModifier: Modifier = Modifier,
    // Round-8 item 3: EMBEDDED mode — the same sheet content rendered as the
    // always-visible home pane above the now-playing card (portrait). The pane
    // draws its own rounded top corners and never carries a close affordance:
    // in portrait it is home, not a window.
    embedded: Boolean = false,
    // Round-12 CONTRACT 1: PARENT-OWNED library-search state. The Activity's
    // BackHandler reads it to close search (not the sheet) on back. REQUIRED —
    // no default — so the parent must wire it: MainActivity creates
    // `val searchState = remember { mutableStateOf(false) }` and passes it in.
    // QueueTab reads/writes searchState.value; the query text stays private.
    searchState: MutableState<Boolean>,
) {
    val tab = selectedTab
    val accent = settings.accentColor

    // Round-10 item 14: the CLIP must come BEFORE the background — with the old
    // order the square background painted over the rounded clip, leaving the
    // home pane with square top corners and a hard seam against the spectrum.
    Column(modifier = Modifier
            .then(if (embedded) Modifier.clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)) else Modifier)
            .fillMaxWidth().background(SheetBackground)) {
        Row(modifier = Modifier.fillMaxWidth().background(SheetBackground)) {
            Box(modifier = Modifier.weight(1f)) {
                TabRow(
                    selectedTabIndex = tab,
                    modifier = Modifier.fillMaxWidth().then(headerModifier),
            containerColor = SheetBackground,
            contentColor = accent,
            indicator = { tabPositions ->
                if (tab < tabPositions.size) {
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(tabPositions[tab]),
                        color = accent,
                    )
                }
            },
            // Round-10 item 14: no divider line — the themes window top carries
            // none, and the home pane top must read like it (rounded, no seam).
            divider = { if (!embedded) HorizontalDivider(thickness = 1.dp, color = DividerColor) },
        ) {
            Tab(
                selected = tab == 0,
                onClick = { onTabSelected(0) },
                text = { Text("Queue") },
                // C6: macOS music.note.list — list lines + eighth note, 2dp stroke.
                icon = { QueueListGlyph(tint = if (tab == 0) accent else TextMuted) },
                selectedContentColor = accent,
                unselectedContentColor = TextMuted,
            )
            Tab(
                selected = tab == 1,
                onClick = { onTabSelected(1) },
                text = { Text("Playlists") },
                // C6: macOS text.line.3.text — 3 lines (18/14/10) + play triangle.
                icon = { PlaylistLinesGlyph(tint = if (tab == 1) accent else TextMuted) },
                selectedContentColor = accent,
                unselectedContentColor = TextMuted,
            )
            // Item 8 (feedback round 7): folders live HERE now (third tab) so the
            // options surface is themes-only; the FoldersSection composable moved
            // out of OptionsSheet.kt's private scope but stays verbatim.
            Tab(
                selected = tab == 2,
                onClick = { onTabSelected(2) },
                text = { Text("Folders") },
                icon = { Icon(Icons.Rounded.Folder, contentDescription = null) },
                selectedContentColor = accent,
                unselectedContentColor = TextMuted,
            )
            }
        }
        }

        when (tab) {
            0 -> QueueTab(
                queue = queue,
                library = library,
                queueSource = queueSource,
                currentIndex = currentIndex,
                onPlayTrack = onPlayTrack,
                onShowLibrary = onShowLibrary,
                onAddSongs = onAddSongs,
                onSearchOpen = onSearchOpen,
                // Round-12 CONTRACT 1: parent-owned search state rides through.
                searchState = searchState,
                accent = accent,
                modifier = Modifier.weight(1f),
            )
            1 -> PlaylistsTab(
                playlistStore = playlistStore,
                playlistsVersion = playlistsVersion,
                library = library,
                currentIndex = currentIndex,
                onPlayPlaylist = onPlayPlaylist,
                onPlaylistsChanged = onPlaylistsChanged,
                accent = accent,
                modifier = Modifier.weight(1f),
            )
            2 -> FoldersSection(
                settings = settings,
                accent = accent,
                onAddFolder = onAddFolder,
                onRemoveFolder = onRemoveFolder,
                onRescan = onRescan,
                onAddSongs = onAddSongs,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

// ── Tab 1: Queue ───────────────────────────────────────────────────────────────

@Composable
private fun QueueTab(
    queue: List<Track>,
    library: List<Track>,
    queueSource: String,
    currentIndex: Int,
    onPlayTrack: (Int) -> Unit,
    onShowLibrary: () -> Unit,
    onAddSongs: () -> Unit,
    onSearchOpen: () -> Unit = {},
    // Round-12 CONTRACT 1: parent-owned search state (see LibrarySheet). REQUIRED
    // — QueueTab reads/writes searchState.value; `query` stays private here.
    searchState: MutableState<Boolean>,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    // R4-critic item 6: search state — the field row collapses to the caps
    // header when the query is empty and the field unfocused; while active it
    // filters rows by name/artist (case-insensitive, original indices kept).
    // Round-12 CONTRACT 1: the ACTIVE flag is now the parent's searchState
    // (the Activity's BackHandler needs to see it); only `query` stays private.
    var query by remember { mutableStateOf("") }
    var fieldFocused by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    // fix9: the field emits a SPURIOUS onFocusEvent(isFocused=false) the moment
    // it mounts inside AnimatedVisibility — before the 80ms deferred focus
    // request lands. Collapsing on that first unfocused event killed the toggle
    // instantly (searchActive true→false in ~47ms, field never drawn). Only
    // collapse after the field has ACTUALLY held focus once.
    val focusHeld = remember { booleanArrayOf(false) }
    LaunchedEffect(searchState.value) {
        if (searchState.value) { kotlinx.coroutines.delay(80); runCatching { focusRequester.requestFocus() } }
    }
    // Round-12 CONTRACT 1: closing search (parent BackHandler, toggle, or blur)
    // also clears the query — the filter resets with the field.
    LaunchedEffect(searchState.value) {
        if (!searchState.value) query = ""
    }
    val rows = remember(queue, query) {
        val q = query.trim()
        if (q.isEmpty()) queue.mapIndexed { i, t -> i to t }
        else queue.mapIndexed { i, t -> i to t }
            .filter { (_, t) -> t.name.contains(q, true) || t.artist?.contains(q, true) == true }
    }
    Column(modifier = modifier.fillMaxWidth()) {
        // R4-critic item 5 caps header — round-9 item 11: the "QUEUE" label
        // is GONE; the row reads just "<source> (<count>)" (e.g. "Library (5)").
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "$queueSource (${queue.size})",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = TextFaint,
                fontFamily = FontFamily.Monospace,
            )
            Spacer(Modifier.weight(1f))
            IconButton(onClick = {
                // Round-12 CONTRACT 1: toggle the PARENT-owned flag.
                searchState.value = !searchState.value
                // Opening search promotes the sheet to FULL: at MID the IME's
                // window resize collapsed the content viewport (field focused →
                // keyboard → sheet content vanished). FULL keeps the field,
                // the filtered rows and the keyboard all visible at once.
                if (searchState.value) onSearchOpen() else query = ""
            }) {
                SearchGlyph(tint = if (searchState.value || query.isNotEmpty()) accent else TextMuted)
            }
            if (queueSource != "Library") {
                TextButton(onClick = onShowLibrary) { Text("Library", color = accent) }
            }
            // Round-9 item 12: the "+" (add songs) button next to search is
            // REMOVED — songs arrive via the Folders tab / file picker; the
            // header keeps only search (+ the Library restore chip).
        }

        // R4-critic item 6: the search row (Sidebar.swift:154-163) — 6dp-radius
        // #101216 field, faint magnifying-glass glyph, 13sp input. Collapses
        // back to the caps header when empty + unfocused.
        AnimatedVisibility(
            visible = searchState.value,
            enter = fadeIn(tween(120)) + expandVertically(tween(150)),
            exit = fadeOut(tween(100)) + shrinkVertically(tween(150)),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF101216), RoundedCornerShape(6.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SearchGlyph(tint = TextFaint, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty() && !fieldFocused) {
                            Text("Search", style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                                color = TextFaint, maxLines = 1)
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, color = TextPrimary),
                            cursorBrush = androidx.compose.ui.graphics.SolidColor(accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            modifier = Modifier.fillMaxWidth().focusRequester(focusRequester)
                                .onFocusEvent {
                                    if (it.isFocused) focusHeld[0] = true
                                    fieldFocused = it.isFocused
                                    if (!it.isFocused && focusHeld[0] && query.trim().isEmpty()) searchState.value = false
                                },
                        )
                    }
                }
            }
        }

        if (queue.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (library.isEmpty()) "Nothing here yet" else "Scanning Music folder…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextFaint,
                )
            }
        } else if (rows.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Text(text = "No matches", style = MaterialTheme.typography.bodyMedium, color = TextFaint)
            }
        } else {
            val listState = rememberLazyListState()
            // Round-12 item 2: the list must NOT jump on every track change —
            // the highlight glides on its own (QueueRow animates the selection
            // color); the list scrolls SMOOTHLY only when the playing row is
            // off-screen (Spotify behavior). Round-11's unconditional
            // scrollToItem re-anchored the viewport on every index change
            // (verifier round-12 T2 caught it).
            LaunchedEffect(currentIndex) {
                if (currentIndex < 0) return@LaunchedEffect
                val pos = rows.indexOfFirst { it.first == currentIndex }
                if (pos < 0) return@LaunchedEffect
                if (listState.layoutInfo.visibleItemsInfo.none { it.index == pos }) {
                    listState.animateScrollToItem(pos)
                }
            }
            // Search released (or tab opened): bring the playing row into view
            // once the UNFILTERED rows land — snapshotFlow waits for them,
            // because `rows` only recomputes after the query clears.
            LaunchedEffect(searchState.value) {
                if (searchState.value) return@LaunchedEffect
                val pos = snapshotFlow { rows.indexOfFirst { it.first == currentIndex } }
                    .first { it >= 0 }
                listState.animateScrollToItem(pos)
            }
            ElasticEdgeBounce(
                modifier = Modifier.fillMaxWidth().weight(1f),
                canPullUp = { listState.canScrollForward },
                canPullDown = { listState.canScrollBackward },
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp), // C6: macOS rows are a contiguous grid
                ) {
                    items(rows.size) { row ->
                        val (index, track) = rows[row]
                        QueueRow(
                            track = track,
                            isActive = index == currentIndex,
                            accent = accent,
                            onClick = { onPlayTrack(index) },
                        )
                    }
                }
            }
        }
    }
}

/** R4-critic item 6: the macOS 'magnifyingglass' glyph (Sidebar.swift:154-163)
 *  per REPORT §5 — circle radius 6.5 + 45° handle in a 24dp box, 2dp stroke,
 *  round caps. */
@Composable
private fun SearchGlyph(tint: Color, modifier: Modifier = Modifier.size(18.dp)) {
    Canvas(modifier = modifier) {
        val k = size.width / 24f
        val sw = 2f * k
        drawCircle(tint, radius = 6.5f * k, center = Offset(10f * k, 10f * k), style = Stroke(sw))
        drawLine(tint, Offset(14.8f * k, 14.8f * k), Offset(19.5f * k, 19.5f * k), sw, StrokeCap.Round)
    }
}

@Composable
private fun QueueRow(track: Track, isActive: Boolean, accent: Color, onClick: () -> Unit) {
    // C6: macOS queue row (REPORT §3 / Sidebar.swift:270-300) — transparent
    // over the #08090B sheet, current row = accent@0.12 ONLY (no solid chip),
    // radius 6, 48dp min height, 13sp title (accent when current), 11sp artist
    // #8A94A8, 11sp mono duration #5A6478 ("–:––" when unknown), 16dp
    // equalizer slot (3 capsules 2.5dp wide, heights [6,11,5], accent,
    // bottom-aligned, scale-in 150ms) — NO index numbers.
    val isPlaying = LocalIsPlaying.current
    val titleStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp)
    // Round-12 item 2: the selection highlight GLIDES between rows (~250 ms)
    // instead of snapping, so a track change reads as one smooth motion.
    val rowBg by animateColorAsState(
        targetValue = if (isActive) accent.copy(alpha = 0.12f) else Color.Transparent,
        animationSpec = tween(250), label = "row-bg",
    )
    val titleColor by animateColorAsState(
        targetValue = if (isActive) accent else TextPrimary,
        animationSpec = tween(250), label = "row-title",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = MinRowHeight)
            .background(rowBg, RowShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 16dp indicator slot — EMPTY when inactive so titles never shift.
        Box(modifier = Modifier.width(16.dp), contentAlignment = Alignment.BottomCenter) {
            androidx.compose.animation.AnimatedVisibility(
                visible = isActive && isPlaying,
                enter = scaleIn(tween(150)) + fadeIn(tween(150)),
                exit = fadeOut(tween(120)),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
                    listOf(6.dp, 11.dp, 5.dp).forEach { h ->
                        Box(modifier = Modifier.width(2.5.dp).height(h).background(accent, RoundedCornerShape(1.25.dp)))
                    }
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        // Round-6 override 6: width-aware HEAD truncation (code-point/emoji safe) —
        // keep as many leading chars as fit, single trailing ellipsis (the most
        // important info is at the start). Char budget is the first-frame fallback
        // until the width is known. The result always fits, so TextOverflow never
        // double-ellipsizes.
        val truncate = rememberWidthHeadEllipsis(titleStyle)
        var rowWidth by remember { mutableStateOf(0f) }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Box(modifier = Modifier.fillMaxWidth().onSizeChanged { rowWidth = it.width.toFloat() }) {
                Text(
                    text = if (rowWidth > 1f) truncate(track.name, rowWidth)
                           else headEllipsis(track.name, 42),
                    style = titleStyle,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!track.artist.isNullOrBlank()) {
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        val durMs = track.durationMs
        Text(
            text = if (durMs != null && durMs > 0) {
                val s = (durMs / 1000).toInt(); "%d:%02d".format(s / 60, s % 60)
            } else "–:––",
            style = MaterialTheme.typography.labelSmall,
            color = TextFaint,
            fontFamily = FontFamily.Monospace,
        )
    }
}

// ── Tab 2: Playlists ───────────────────────────────────────────────────────────

@Composable
private fun PlaylistsTab(
    playlistStore: PlaylistStore,
    playlistsVersion: Int,
    library: List<Track>,
    currentIndex: Int,
    onPlayPlaylist: (PlaylistStore.PlaylistEntry) -> Unit,
    onPlaylistsChanged: () -> Unit,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val entries = remember(playlistsVersion) { playlistStore.playlists }
    var showNewPlaylist by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<PlaylistStore.PlaylistEntry?>(null) }
    // Round-10 item 4: the playlist row's + opens a MULTI-SELECT checkbox list
    // of the FULL library (every scanned track) with the playlist's current
    // tracks PRE-CHECKED; one Save commits the checked set via setTracks.
    var addingTo by remember { mutableStateOf<PlaylistStore.PlaylistEntry?>(null) }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }
    // Round-10 item 13: tapping a playlist row opens its DETAIL view (song
    // list + drag handles + play/delete) instead of playing straight away.
    var detailName by remember { mutableStateOf<String?>(null) }
    val detailEntry = entries.firstOrNull { it.name == detailName }

    if (detailEntry != null) {
        PlaylistDetailView(
            entry = detailEntry,
            library = library,
            playlistStore = playlistStore,
            accent = accent,
            modifier = modifier,
            onPlay = { onPlayPlaylist(detailEntry) },
            onDelete = { pendingDelete = detailEntry },
            onAddSongs = {
                selectedIds = detailEntry.trackIds.toSet()
                addingTo = detailEntry
            },
            onBack = { detailName = null },
            onPlaylistsChanged = onPlaylistsChanged,
        )
    } else {
        Column(modifier = modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Playlists", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Spacer(Modifier.width(8.dp))
                Text(
                    "(${entries.size})",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                )
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { newName = ""; showNewPlaylist = true }) {
                    Icon(Icons.Rounded.Add, contentDescription = "New playlist", tint = TextMuted)
                }
            }

            if (entries.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "No playlists yet — create one with +",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextFaint,
                    )
                }
            } else {
                val plListState = rememberLazyListState()
                ElasticEdgeBounce(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    canPullUp = { plListState.canScrollForward },
                    canPullDown = { plListState.canScrollBackward },
                ) {
                    LazyColumn(
                        state = plListState,
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp), // C6
                    ) {
                        items(entries.size) { index ->
                            val entry = entries[index]
                            PlaylistRow(
                                entry = entry,
                                canAdd = library.isNotEmpty(),
                                accent = accent,
                                onOpen = { detailName = entry.name },
                                onAddSongs = {
                                    // Round-10 item 4: PRE-CHECK everything already
                                    // in the playlist so Save unchecks as well as adds.
                                    selectedIds = entry.trackIds.toSet()
                                    addingTo = entry
                                },
                                onDelete = { pendingDelete = entry },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showNewPlaylist) {
        val trimmed = newName.trim()
        val duplicate = entries.any { it.name.equals(trimmed, ignoreCase = true) }
        AlertDialog(
            onDismissRequest = { showNewPlaylist = false },
            containerColor = DialogBackground,
            titleContentColor = TextPrimary,
            textContentColor = TextMuted,
            title = { Text("New playlist", style = MaterialTheme.typography.titleMedium) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = hexFieldColors(accent),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        playlistStore.create(trimmed)
                        onPlaylistsChanged()
                        showNewPlaylist = false
                    },
                    enabled = trimmed.isNotEmpty() && !duplicate,
                ) { Text("Confirm", color = accent) }
            },
            dismissButton = {
                TextButton(onClick = { showNewPlaylist = false }) {
                    Text("Cancel", color = TextMuted)
                }
            },
        )
    }

    pendingDelete?.let { entry ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = DialogBackground,
            titleContentColor = TextPrimary,
            textContentColor = TextMuted,
            title = { Text("Delete playlist", style = MaterialTheme.typography.titleMedium) },
            text = { Text("Delete playlist '${entry.name}'? Songs stay in your library.") },
            confirmButton = {
                TextButton(onClick = {
                    playlistStore.delete(entry.name)
                    onPlaylistsChanged()
                    pendingDelete = null
                }) { Text("Delete", color = Color(0xFFFF5470)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancel", color = TextMuted)
                }
            },
        )
    }

    // Round-10 item 4: RE-ADD dialog — lists the FULL library (every scanned
    // track, not just what's already in the playlist), with the playlist's
    // current tracks PRE-CHECKED. The user can check new ones AND uncheck old
    // ones in the same session; Save commits the checked set as the playlist's
    // new track list in ONE save (PlaylistStore.setTracks). Title = playlist
    // name; button = "Save (n)" with the checked count; Cancel = untouched.
    addingTo?.let { entry ->
        val currentIds = entry.trackIds.toSet()
        AlertDialog(
            onDismissRequest = { addingTo = null; selectedIds = emptySet() },
            containerColor = DialogBackground,
            titleContentColor = TextPrimary,
            textContentColor = TextMuted,
            title = { Text(entry.name, style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    if (library.isEmpty()) {
                        Text("Library is empty — add songs first.",
                            style = MaterialTheme.typography.bodyMedium, color = TextFaint)
                    } else {
                        library.forEach { t ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = MinRowHeight)
                                    .clickable {
                                        selectedIds = if (t.id in selectedIds) selectedIds - t.id else selectedIds + t.id
                                    },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = t.id in selectedIds,
                                    onCheckedChange = { on ->
                                        selectedIds = if (on) selectedIds + t.id else selectedIds - t.id
                                    },
                                    colors = CheckboxDefaults.colors(checkedColor = accent),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(t.name, style = MaterialTheme.typography.bodyMedium,
                                        color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (!t.artist.isNullOrBlank()) {
                                        Text(t.artist, style = MaterialTheme.typography.labelSmall,
                                            color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                // Round-10 item 4: mark which checked rows were
                                // already in the playlist (visual pre-check cue).
                                if (t.id in currentIds) {
                                    Text("in playlist", style = MaterialTheme.typography.labelSmall,
                                        color = TextFaint, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        // Commit the checked set as the new track list — kept
                        // tracks keep their order, unchecked drop, new append.
                        val kept = entry.trackIds.filter { it in selectedIds }
                        val added = library.map { it.id }.filter { it in selectedIds && it !in currentIds }
                        playlistStore.setTracks(entry.name, kept + added)
                        onPlaylistsChanged()
                        addingTo = null
                        selectedIds = emptySet()
                    },
                ) { Text("Save (${selectedIds.size})", color = accent) }
            },
            dismissButton = {
                TextButton(onClick = { addingTo = null; selectedIds = emptySet() }) {
                    Text("Cancel", color = TextMuted)
                }
            },
        )
    }
}

@Composable
private fun PlaylistRow(
    entry: PlaylistStore.PlaylistEntry,
    canAdd: Boolean,
    accent: Color,
    onOpen: () -> Unit,
    onAddSongs: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = MinRowHeight)
            .background(Color.Transparent, RowShape) // C6: plain row over the sheet bg
            // Round-10 item 13: row tap opens the playlist DETAIL (song list +
            // drag handles) instead of playing straight away.
            .clickable(onClick = onOpen)
            .padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(vertical = 8.dp)) {
            Text(
                text = entry.name,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${entry.trackIds.size} tracks",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
            )
        }
        IconButton(onClick = onAddSongs, enabled = canAdd) {
            Icon(
                Icons.AutoMirrored.Rounded.PlaylistAdd,
                contentDescription = "Add songs",
                tint = if (canAdd) accent else TextFaint,
            )
        }
        IconButton(onClick = onDelete) {
            Icon(Icons.Rounded.Delete, contentDescription = "Delete playlist", tint = TextMuted)
        }
    }
}

// ── Playlist detail (Round-10 item 13) ────────────────────────────────────────

/**
 * Minimal playlist-detail view: song list with drag handles, play and delete.
 * Drag-to-reorder lifts the pressed row on long-press (safer against the
 * vertical scroll than a plain draggable), follows the finger, and drops to a
 * new order that is persisted through PlaylistStore.reorder — one save, so it
 * survives restarts (trackIds order is what the store persists). The moving
 * row is lifted (scale + elevation + accent border); the rest shift via each
 * row's own translationY around the dragged slot.
 */
@Composable
private fun PlaylistDetailView(
    entry: PlaylistStore.PlaylistEntry,
    library: List<Track>,
    playlistStore: PlaylistStore,
    accent: Color,
    modifier: Modifier = Modifier,
    onPlay: () -> Unit,
    onDelete: () -> Unit,
    onAddSongs: () -> Unit,
    onBack: () -> Unit,
    onPlaylistsChanged: () -> Unit,
) {
    // Resolve the persisted trackIds against the library; unknown ids are
    // skipped (the track file may be gone) but the rest keep their order.
    val tracks = remember(entry.trackIds, library) {
        entry.trackIds.mapNotNull { id -> library.firstOrNull { it.id == id } }
    }
    // Live order while dragging; null = not dragging (show persisted order).
    var dragOrder by remember(entry.name) { mutableStateOf<List<Track>?>(null) }
    var dragIndex by remember(entry.name) { mutableStateOf(-1) }
    var dragY by remember(entry.name) { mutableStateOf(0f) } // finger offset in px
    var lifted by remember(entry.name) { mutableStateOf(false) }
    val density = LocalDensity.current
    val rowHeightPx = with(density) { 56.dp.toPx() }
    val liftShadowPx = with(density) { 12.dp.toPx() }
    val shown = dragOrder ?: tracks

    Column(modifier = modifier.fillMaxWidth()) {
        // Header: back arrow, name + count, play / add / delete actions.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back to playlists",
                    tint = TextMuted,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${tracks.size} tracks — hold a row to reorder",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    maxLines = 1,
                )
            }
            IconButton(onClick = onPlay, enabled = tracks.isNotEmpty()) {
                Icon(
                    Icons.Rounded.PlayArrow,
                    contentDescription = "Play playlist",
                    tint = if (tracks.isNotEmpty()) accent else TextFaint,
                )
            }
            IconButton(onClick = onAddSongs) {
                Icon(
                    Icons.AutoMirrored.Rounded.PlaylistAdd,
                    contentDescription = "Add songs",
                    tint = accent,
                )
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.Delete, contentDescription = "Delete playlist", tint = TextMuted)
            }
        }

        if (tracks.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "No songs yet — tap + to add some",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextFaint,
                )
            }
        } else {
            val detailScroll = rememberScrollState()
            ElasticEdgeBounce(
                modifier = Modifier.fillMaxWidth().weight(1f),
                canPullUp = { detailScroll.value >= detailScroll.maxValue },
                canPullDown = { detailScroll.value <= 0f },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(detailScroll),
                ) {
                shown.forEachIndexed { displayIndex, t ->
                    val isDragged = lifted && displayIndex == dragIndex
                    // Where the dragged row would land if dropped now.
                    val targetIndex = if (isDragged) {
                        (dragIndex + (dragY / rowHeightPx).roundToInt()).coerceIn(0, shown.lastIndex)
                    } else dragIndex
                    // Non-dragged rows shift away from the target slot.
                    val shift = if (lifted && !isDragged && targetIndex >= 0) {
                        when {
                            dragIndex < targetIndex && displayIndex in (dragIndex + 1)..targetIndex -> -rowHeightPx
                            dragIndex > targetIndex && displayIndex in targetIndex until dragIndex -> rowHeightPx
                            else -> 0f
                        }
                    } else 0f

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .zIndex(if (isDragged) 1f else 0f)
                            .graphicsLayer {
                                translationY = if (isDragged) dragY else shift
                                if (isDragged) {
                                    scaleX = 1.03f; scaleY = 1.03f
                                    shadowElevation = liftShadowPx
                                }
                            }
                            .background(
                                if (isDragged) Color(0xFF1A2334) else Color.Transparent,
                                RowShape,
                            )
                            // Key on displayIndex so the gesture lambda is
                            // rebuilt after a reorder lands (stale index fix).
                            .pointerInput(t.id, displayIndex) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        dragOrder = shown
                                        dragIndex = displayIndex
                                        dragY = 0f
                                        lifted = true
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        dragY += dragAmount.y
                                    },
                                    onDragEnd = {
                                        val from = dragIndex
                                        val to = (from + (dragY / rowHeightPx).roundToInt())
                                            .coerceIn(0, shown.lastIndex)
                                        dragOrder = null
                                        lifted = false
                                        dragY = 0f
                                        dragIndex = -1
                                        if (to != from && from in shown.indices && to in shown.indices) {
                                            // Move within the store's FULL id list —
                                            // ids that no longer resolve to a track
                                            // stay put instead of being dropped.
                                            val full = entry.trackIds.toMutableList()
                                            val mi = full.indexOf(shown[from].id)
                                            val ti = full.indexOf(shown[to].id)
                                            if (mi >= 0 && ti >= 0 && mi != ti) {
                                                full.add(ti, full.removeAt(mi))
                                                playlistStore.setTracks(entry.name, full)
                                                onPlaylistsChanged()
                                            }
                                        }
                                    },
                                    onDragCancel = {
                                        dragOrder = null
                                        lifted = false
                                        dragY = 0f
                                        dragIndex = -1
                                    },
                                )
                            }
                            .padding(start = 4.dp, end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Drag handle on the LEFT of each song row.
                        Icon(
                            Icons.Rounded.DragHandle,
                            contentDescription = "Drag to reorder",
                            tint = if (isDragged) accent else TextFaint,
                            modifier = Modifier.padding(end = 8.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                t.name,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (!t.artist.isNullOrBlank()) {
                                Text(
                                    t.artist,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
            }
        }
    }
}

// ── Tab 3: Themes ──────────────────────────────────────────────────────────────

@Composable
internal fun ThemesTab(
    settings: Settings,
    onSettingsChanged: () -> Unit,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    var showSavePack by remember { mutableStateOf(false) }
    var packName by remember { mutableStateOf("") }
    var pendingPackDelete by remember { mutableStateOf<ColorPack?>(null) }
    val packs = settings.packs

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // ── Theme presets ──
        SectionHeader("Theme presets")
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Round-10 item 15: the dead "Custom…" chip is GONE — it never did
            // anything (empty accent, no action). A custom color surface now
            // exists ONLY as saved packs, which render dynamically from the
            // store in the "Color packs" section below. The internal
            // theme == "custom" state (set by applyPack / typed hexes) still
            // works; it just has no chip of its own anymore.
            Presets.list.filter { it.id != "custom" }.forEach { preset ->
                FilterChip(
                    selected = settings.theme == preset.id,
                    onClick = {
                        settings.theme = preset.id
                        // Round-2 issue 5: also write the preset's hex into the
                        // Accent field so swatch and field never contradict.
                        if (preset.accent.isNotEmpty()) settings.accentHex = preset.accent
                        onSettingsChanged()
                    },
                    label = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .background(
                                        hexToColor(preset.accent.takeUnless { it.isEmpty() } ?: "#00E5FF"),
                                        CircleShape,
                                    ),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(preset.name, style = MaterialTheme.typography.labelMedium)
                        }
                    },
                    leadingIcon = null,
                    // C6: macOS theme-row check — accent checkmark trailing, 14dp;
                    // the slot is ALWAYS reserved so the chip never resizes on
                    // selection (REPORT §5).
                    trailingIcon = {
                        Box(modifier = Modifier.size(14.dp), contentAlignment = Alignment.Center) {
                            if (settings.theme == preset.id) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
                            }
                        }
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = DialogBackground,
                        labelColor = TextMuted,
                        selectedContainerColor = accent.copy(alpha = 0.2f),
                        selectedLabelColor = TextPrimary,
                    ),
                    border = null,
                )
            }
        }

        // ── Round-5 change 3: spectrum presets — three coordinated colors from a
        // traditional Japanese color book. Tapping one writes bars + peaks + floor
        // in a single commit; typing any hex below re-matches the preset when the
        // triplet agrees again (the selected check is derived from the live hexes).
        SectionHeader("Spectrum presets")
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Presets.spectrum.forEach { preset ->
                val active = !settings.gradientMode &&
                    preset.bars.equals(settings.mainHex, true) &&
                    preset.peaks.equals(settings.peakHex, true) &&
                    preset.floor.equals(settings.floorHex, true)
                FilterChip(
                    selected = active,
                    onClick = {
                        settings.mainHex = preset.bars
                        settings.peakHex = preset.peaks
                        settings.floorHex = preset.floor
                        settings.gradientMode = false   // solid presets stay solid (E6)
                        // Round-12 item 9: the preset ALSO carries an accent —
                        // write it and flip theme to "custom" so
                        // resolvedAccentHex honors it (bars + peaks + floor +
                        // UI accent all move together; previously the accent
                        // stayed on the old theme preset).
                        settings.accentHex = preset.accent
                        settings.theme = "custom"
                        onSettingsChanged()
                    },
                    label = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            preset.run {
                                // Round-15 item 1: display EVERY color the tap
                                // applies — bars + peaks + floor PLUS the accent
                                // when it differs from all three (Goa's mandala
                                // orange #E8722A was applied but never displayed).
                                // Presets whose accent equals one of the triple
                                // (all the 和色 sets + Niji) keep the 3-dot look.
                                // NB: `preset.accent` is QUALIFIED — the enclosing
                                // ThemesTab `accent: Color` param shadows the
                                // receiver's String accent inside run { }.
                                val swatch = if (listOf(bars, peaks, floor).none { it.equals(preset.accent, true) })
                                    listOf(bars, peaks, floor, preset.accent)
                                else listOf(bars, peaks, floor)
                                swatch.forEach { hex ->
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .background(hexToColor(hex), CircleShape),
                                    )
                                    Spacer(Modifier.width(3.dp))
                                }
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(
                                preset.label,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    },
                    leadingIcon = null,
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = DialogBackground,
                        labelColor = TextMuted,
                        selectedContainerColor = accent.copy(alpha = 0.2f),
                        selectedLabelColor = TextPrimary,
                    ),
                    border = null,
                )
            }
            // Round-6 E6: the ONE gradient preset — 虹 Niji (rainbow). Tapping it
            // enables gradient mode; its hex triple is the fixed cyan→magenta→gold
            // stop set AND the chip swatches. Any other preset tap, or typing any
            // hex below, switches back to solid (solid stays the default).
            val nijiActive = settings.gradientMode &&
                Presets.gradient.bars.equals(settings.mainHex, true) &&
                Presets.gradient.peaks.equals(settings.peakHex, true) &&
                Presets.gradient.floor.equals(settings.floorHex, true)
            FilterChip(
                selected = nijiActive,
                onClick = {
                    settings.mainHex = Presets.gradient.bars
                    settings.peakHex = Presets.gradient.peaks
                    settings.floorHex = Presets.gradient.floor
                    settings.gradientMode = true
                    // Round-12 item 9: gradient preset carries an accent too —
                    // same rule as the solid presets (accent + theme="custom").
                    settings.accentHex = Presets.gradient.accent
                    settings.theme = "custom"
                    onSettingsChanged()
                },
                label = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Presets.gradient.run {
                            // Round-15 item 1: same swatch rule as the solid
                            // chips — every color the tap applies must be
                            // displayed. Niji's accent currently equals peaks
                            // (3 dots); the rule stays true if the palette moves.
                            // NB: qualified for the same ThemesTab `accent`
                            // shadowing reason as the solid chips above.
                            val swatch = if (listOf(bars, peaks, floor).none { it.equals(Presets.gradient.accent, true) })
                                listOf(bars, peaks, floor, Presets.gradient.accent)
                            else listOf(bars, peaks, floor)
                            swatch.forEach { hex ->
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .background(hexToColor(hex), CircleShape),
                                )
                                Spacer(Modifier.width(3.dp))
                            }
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(Presets.gradient.label, style = MaterialTheme.typography.labelMedium)
                    }
                },
                leadingIcon = null,
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = DialogBackground,
                    labelColor = TextMuted,
                    selectedContainerColor = accent.copy(alpha = 0.2f),
                    selectedLabelColor = TextPrimary,
                ),
                border = null,
            )
        }

        // ── Color editors ──
        SectionHeader("Colors")
        HexEditorRow(
            label = "Accent",
            committed = settings.accentColor,
            // Round-14 issue 1: seed the field from the RESOLVED accent — the
            // effective value the swatch (committed) and the whole UI render —
            // not the raw pref. With diverged legacy prefs (theme=preset plus a
            // stale accentHex) the raw seed showed a hex that contradicted the
            // swatch, and a blur-commit of it would re-derive `theme` from the
            // stale value. resolvedAccentHex keeps field ≡ swatch ≡ effective.
            initialHex = settings.resolvedAccentHex,
            accent = accent,
            onCommit = { raw ->
                val norm = normalizedHex(raw)
                settings.accentHex = norm
                // Round-2 issue 5: pick the matching preset when the typed hex is
                // one of theirs, instead of forcing "custom" — keeps chip, field
                // and swatch in agreement (and makes focus-loss commits from a
                // preset tap idempotent).
                settings.theme = Presets.list.firstOrNull { it.accent.equals(norm, true) }?.id ?: "custom"
                onSettingsChanged()
            },
        )
        HexEditorRow(
            label = "Bars",
            committed = settings.mainColor,
            initialHex = settings.mainHex,
            accent = accent,
            onCommit = { raw ->
                val norm = normalizedHex(raw)
                // R3: clear gradientMode ONLY when a TYPED hex actually differs from
                // the committed value — a focus-loss commit of an unchanged field
                // (e.g. sheet close after tapping 虹 Niji) must NOT kill the gradient.
                if (!norm.equals(settings.mainHex, true)) settings.gradientMode = false
                settings.mainHex = norm
                onSettingsChanged()
            },
        )
        HexEditorRow(
            label = "Peak",
            committed = settings.peakColor,
            initialHex = settings.peakHex,
            accent = accent,
            onCommit = { raw ->
                val norm = normalizedHex(raw)
                // R3: clear gradientMode ONLY when a TYPED hex actually differs from
                // the committed value — a focus-loss commit of an unchanged field
                // (e.g. sheet close after tapping 虹 Niji) must NOT kill the gradient.
                if (!norm.equals(settings.peakHex, true)) settings.gradientMode = false
                settings.peakHex = norm
                onSettingsChanged()
            },
        )
        // A3 (item 16): the Floor editor is GONE — the floor-tile row was
        // deleted from the spectrum, so a floor color would have no visible
        // effect. Spectrum presets still write floorHex (harmless legacy data);
        // the Bars + Peak editors remain.


        // ── Color packs ──
        SectionHeader("Color packs")
        TextButton(onClick = { packName = ""; showSavePack = true }) {
            Text("Save current…", color = accent)
        }
        if (packs.isEmpty()) {
            Text(
                "No saved packs",
                style = MaterialTheme.typography.labelSmall,
                color = TextFaint,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                packs.forEach { pack ->
                    PackRow(
                        pack = pack,
                        onApply = {
                            settings.applyPack(pack)
                            onSettingsChanged()
                        },
                        onDelete = { pendingPackDelete = pack },
                    )
                }
            }
        }

        // Round-9 item 6: the Physics section (Hold / Fall sliders) is GONE —
        // the spectrum physics are FIXED now (FIXED_HANG_MS / FIXED_ACCEL in
        // MainActivity); the settings fields remain only for pack round-trips.
    }

    if (showSavePack) {
        AlertDialog(
            onDismissRequest = { showSavePack = false },
            containerColor = DialogBackground,
            titleContentColor = TextPrimary,
            textContentColor = TextMuted,
            title = { Text("Save color pack", style = MaterialTheme.typography.titleMedium) },
            text = {
                OutlinedTextField(
                    value = packName,
                    onValueChange = { packName = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = hexFieldColors(accent),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        settings.savePack(packName)
                        onSettingsChanged()
                        showSavePack = false
                    },
                    enabled = packName.isNotBlank(),
                ) { Text("Save", color = accent) }
            },
            dismissButton = {
                TextButton(onClick = { showSavePack = false }) {
                    Text("Cancel", color = TextMuted)
                }
            },
        )
    }

    pendingPackDelete?.let { pack ->
        AlertDialog(
            onDismissRequest = { pendingPackDelete = null },
            containerColor = DialogBackground,
            titleContentColor = TextPrimary,
            textContentColor = TextMuted,
            title = { Text("Delete color pack", style = MaterialTheme.typography.titleMedium) },
            text = { Text("Delete pack '${pack.name}'? Your current colors stay as they are.") },
            confirmButton = {
                TextButton(onClick = {
                    settings.deletePack(pack.id)
                    onSettingsChanged()
                    pendingPackDelete = null
                }) { Text("Delete", color = Color(0xFFFF5470)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingPackDelete = null }) {
                    Text("Cancel", color = TextMuted)
                }
            },
        )
    }
}

@Composable
private fun PackRow(pack: ColorPack, onApply: () -> Unit, onDelete: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = MinRowHeight)
            .background(Color.Transparent, RowShape) // C6: plain row over the sheet bg
            .clickable(onClick = onApply)
            .padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .background(hexToColor(pack.accentHex), CircleShape),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = pack.name,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        IconButton(onClick = onDelete) {
            Icon(Icons.Rounded.Delete, contentDescription = "Delete pack", tint = TextMuted)
        }
    }
}

// ── Shared row/section helpers ─────────────────────────────────────────────────

@Composable
private fun SectionHeader(text: String) {
    // C6: macOS section-header style — 11sp Bold, tracking 1.2 (≈0.12em at this
    // size), faint #5A6478, uppercase (REPORT §2.3/§4).
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = TextFaint,
        letterSpacing = 0.12.em,
        modifier = Modifier.padding(top = 6.dp),
    )
}

/** C6: macOS 'music.note.list' (Sidebar.swift:11) — three list lines + an
 *  eighth note, 2dp stroke, round caps, drawn in a 24dp box. */
@Composable
private fun QueueListGlyph(tint: Color) {
    Canvas(modifier = Modifier.size(22.dp)) {
        val k = size.width / 24f
        val sw = 2f * k
        listOf(7f, 12f, 17f).forEach { y ->
            drawLine(tint, Offset(3f * k, y * k), Offset(12f * k, y * k), sw, StrokeCap.Round)
        }
        drawCircle(tint, radius = 2.4f * k, center = Offset(17.2f * k, 16.8f * k))
        drawLine(tint, Offset(19.4f * k, 16.8f * k), Offset(19.4f * k, 5.5f * k), sw, StrokeCap.Round)
        drawLine(tint, Offset(19.4f * k, 5.5f * k), Offset(22f * k, 7.5f * k), sw, StrokeCap.Round)
    }
}

/** C6: macOS 'text.line.3.text' (Sidebar.swift:25) — three lines of length
 *  18/14/10dp + a small filled play triangle at the right. */
@Composable
private fun PlaylistLinesGlyph(tint: Color) {
    Canvas(modifier = Modifier.size(22.dp)) {
        val k = size.width / 24f
        val sw = 2f * k
        drawLine(tint, Offset(3f * k, 6f * k), Offset(21f * k, 6f * k), sw, StrokeCap.Round)
        drawLine(tint, Offset(3f * k, 12f * k), Offset(17f * k, 12f * k), sw, StrokeCap.Round)
        drawLine(tint, Offset(3f * k, 18f * k), Offset(13f * k, 18f * k), sw, StrokeCap.Round)
        val tri = Path().apply {
            moveTo(18.5f * k, 11.5f * k); lineTo(18.5f * k, 17.5f * k); lineTo(23f * k, 14.5f * k); close()
        }
        drawPath(tri, tint)
    }
}

/**
 * One hex editor row: a swatch of the CURRENT committed color plus a text field.
 *
 * Round-2 issue 4: commits ONLY when unambiguous — a full 6-digit hex while
 * typing, or on IME-done / focus loss (the latter also accepts the 3-digit
 * shorthand). After a commit the field is rewritten to the normalized 6-digit
 * form so field, swatch and setting never diverge. Invalid input reverts the
 * field to the committed color — no write, no crash (desktop W4-5 semantics).
 */
@Composable
private fun HexEditorRow(
    label: String,
    committed: Color,
    initialHex: String,
    accent: Color,
    onCommit: (String) -> Unit,
) {
    // Keyed on initialHex so external changes (color pack, theme preset) refresh
    // the field text along with the swatch.
    var text by remember(initialHex) { mutableStateOf(initialHex) }
    // Round-14 issue 1: track whether the USER edited the field. commitNow()
    // only calls onCommit when the text was actually edited — a focus-loss /
    // IME-done commit of an UNTOUCHED field is a no-op. This closes the stale-
    // seed race: a spectrum/theme tap writes accentHex + theme, and if the field
    // blurs in the same frame (before recomposition re-keys `text`), the old
    // commit wrote the stale seed back over the fresh accent AND re-derived
    // `theme` from it — undoing the tap (the round-14 "Goa doesn't change the
    // UI accent" report). Spurious unfocus events on mount are a demonstrated
    // hazard in this codebase (fix9, search field). Both states re-key with
    // initialHex, so an external write always resets the flag too.
    var edited by remember(initialHex) { mutableStateOf(false) }

    fun commitNow() {
        val raw = text.trim()
        if (isHexColor(raw)) {
            val norm = normalizedHex(raw)
            text = norm            // rewrite field to the normalized 6-digit form
            if (edited) onCommit(raw)
            edited = false
        } else if (text != committed.toHex()) {
            text = committed.toHex() // revert — field never diverges from swatch
            edited = false
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .background(committed, CircleShape),
        )
        Spacer(Modifier.width(12.dp))
        OutlinedTextField(
            value = text,
            onValueChange = { raw ->
                text = raw
                edited = true       // Round-14 issue 1: the user touched the field
                // Auto-commit only on a COMPLETE 6-digit hex; shorter input
                // (e.g. '#123' mid-typing of '#123456') waits for Done/focus-loss.
                val bare = raw.trim().removePrefix("#")
                if (bare.length == 6 && isHexColor(raw)) commitNow()
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { commitNow() }),
            modifier = Modifier
                .weight(1f)
                .onFocusEvent { if (!it.isFocused) commitNow() },
            label = { Text(label) },
            singleLine = true,
            colors = hexFieldColors(accent),
        )
    }
}

// Round-9 item 6 removed PhysicsSliderRow — the spectrum physics are fixed
// (FIXED_HANG_MS / FIXED_ACCEL in MainActivity); no slider UI remains.

@Composable
private fun hexFieldColors(accent: Color) = OutlinedTextFieldDefaults.colors(
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    cursorColor = accent,
    focusedBorderColor = accent,
    unfocusedBorderColor = DividerColor,
    focusedLabelColor = TextMuted,
    unfocusedLabelColor = TextMuted,
)

// ── Round-11 item 8: Elastic edge bounce for scrollable lists ──────────────────
/**
 * Wraps a LazyColumn (or verticalScroll Column) with an iOS-style elastic
 * rubber-band effect: when the user drags past the edge, the content translates
 * and springs back. Uses graphicsLayer translationY with a spring animation.
 *
 * Usage: wrap your list content in `ElasticEdgeBounce { LazyColumn(...) }`.
 */
@Composable
private fun ElasticEdgeBounce(
    modifier: Modifier = Modifier,
    // Round-13 fix (round-12 retest finding): edge gates so the rubber band
    // engages ONLY where the inner scroller is stuck. canPullUp = the inner
    // scroller can still scroll content down (finger pulling up); canPullDown
    // likewise the other way. Wrapped in rememberUpdatedState by callers' needs
    // inside via rememberUpdatedState here.
    canPullUp: () -> Boolean,
    canPullDown: () -> Boolean,
    content: @Composable () -> Unit,
) {
    // Overscroll offset in pixels (positive = scrolled past bottom, negative = past top)
    val overscrollY = androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    // Spring animation for the bounce-back
    val springSpec = spring<Float>(stiffness = 800f, dampingRatio = 0.7f)
    val animatedOverscroll by androidx.compose.animation.core.animateFloatAsState(
        targetValue = overscrollY.floatValue,
        animationSpec = springSpec,
        label = "elasticBounce",
    )

    // Round-13 fix (round-12 retest finding): the parent .draggable consumed
    // EVERY vertical drag before the inner scroller could scroll (round-11
    // regression: queue/playlist lists un-scrollable by touch; the ±120px
    // elastic translation snapped back to 0 on release so drags looked like
    // no-ops). Now the rubber band engages only at an edge the finger pulls
    // past; elsewhere the event stays unconsumed and the list scrolls natively.
    val gateUp by androidx.compose.runtime.rememberUpdatedState(canPullUp)
    val gateDown by androidx.compose.runtime.rememberUpdatedState(canPullDown)
    Box(
        modifier = modifier
            .clipToBounds()
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    do {
                        val e = awaitPointerEvent()
                        val c = e.changes.firstOrNull { it.id == down.id } ?: continue
                        val dy = c.position.y - c.previousPosition.y
                        // Finger down = pulling toward the top edge; up = toward
                        // the bottom edge. Overscroll only where the list is stuck.
                        val atEdge = if (dy > 0f) !gateDown() else !gateUp()
                        if (atEdge && !c.isConsumed) {
                            // Dampen by 0.3 for rubber-band feel, clamp ±120px
                            overscrollY.floatValue =
                                (overscrollY.floatValue + dy * 0.3f).coerceIn(-120f, 120f)
                            c.consume()
                        }
                    } while (e.changes.any { it.pressed })
                    // Finger lifted → snap back to 0
                    overscrollY.floatValue = 0f
                }
            },
        contentAlignment = Alignment.TopStart,
    ) {
        Box(
            modifier = Modifier
                .graphicsLayer { translationY = animatedOverscroll },
        ) {
            content()
        }
    }
}
