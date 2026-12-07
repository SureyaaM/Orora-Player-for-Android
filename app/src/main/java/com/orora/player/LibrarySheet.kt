package com.orora.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.LaunchedEffect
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
    // Item 6 (feedback round 7): while the sheet is up the card's ⋮ hides
    // behind it, so the options glyph rides the sheet header — one press
    // closes the window (same physics as BACK / pull-down).
    onOptionsClose: () -> Unit = {},
    // Item 1/3 (feedback round 7): the parent wires a vertical detent drag onto
    // the tab row so the sheet moves from anywhere above the scrolling list.
    headerModifier: Modifier = Modifier,
) {
    val tab = selectedTab
    val accent = settings.accentColor

    Column(modifier = Modifier.fillMaxWidth().background(SheetBackground)) {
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
            divider = { HorizontalDivider(thickness = 1.dp, color = DividerColor) },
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
            IconButton(
                onClick = onOptionsClose,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    Icons.Rounded.MoreVert,
                    contentDescription = "Close panel",
                    tint = TextMuted,
                    modifier = Modifier.size(18.dp),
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
                accent = accent,
                modifier = Modifier.weight(1f),
            )
            1 -> PlaylistsTab(
                playlistStore = playlistStore,
                playlistsVersion = playlistsVersion,
                queue = queue,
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
    accent: Color,
    modifier: Modifier = Modifier,
) {
    // R4-critic item 6: search state — the field row collapses to the caps
    // header when the query is empty and the field unfocused; while active it
    // filters rows by name/artist (case-insensitive, original indices kept).
    var query by remember { mutableStateOf("") }
    var searchActive by remember { mutableStateOf(false) }
    var fieldFocused by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    // fix9: the field emits a SPURIOUS onFocusEvent(isFocused=false) the moment
    // it mounts inside AnimatedVisibility — before the 80ms deferred focus
    // request lands. Collapsing on that first unfocused event killed the toggle
    // instantly (searchActive true→false in ~47ms, field never drawn). Only
    // collapse after the field has ACTUALLY held focus once.
    val focusHeld = remember { booleanArrayOf(false) }
    LaunchedEffect(searchActive) {
        if (searchActive) { kotlinx.coroutines.delay(80); runCatching { focusRequester.requestFocus() } }
    }
    val rows = remember(queue, query) {
        val q = query.trim()
        if (q.isEmpty()) queue.mapIndexed { i, t -> i to t }
        else queue.mapIndexed { i, t -> i to t }
            .filter { (_, t) -> t.name.contains(q, true) || t.artist?.contains(q, true) == true }
    }
    Column(modifier = modifier.fillMaxWidth()) {
        // R4-critic item 5: caps SectionHeader — 11sp Bold, 0.12em tracking,
        // #5A6478, uppercase — with the source/count in faint monospace and
        // the actions trailing (REPORT §4).
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "QUEUE".uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                fontWeight = FontWeight.Bold,
                color = TextFaint,
                letterSpacing = 0.12.em,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "· $queueSource (${queue.size})",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = TextFaint,
                fontFamily = FontFamily.Monospace,
            )
            Spacer(Modifier.weight(1f))
            IconButton(onClick = {
                searchActive = !searchActive
                // Opening search promotes the sheet to FULL: at MID the IME's
                // window resize collapsed the content viewport (field focused →
                // keyboard → sheet content vanished). FULL keeps the field,
                // the filtered rows and the keyboard all visible at once.
                if (searchActive) onSearchOpen() else query = ""
            }) {
                SearchGlyph(tint = if (searchActive || query.isNotEmpty()) accent else TextMuted)
            }
            if (queueSource != "Library") {
                TextButton(onClick = onShowLibrary) { Text("Library", color = accent) }
            }
            IconButton(onClick = onAddSongs) {
                Icon(Icons.Rounded.Add, contentDescription = "Add songs", tint = TextMuted)
            }
        }

        // R4-critic item 6: the search row (Sidebar.swift:154-163) — 6dp-radius
        // #101216 field, faint magnifying-glass glyph, 13sp input. Collapses
        // back to the caps header when empty + unfocused.
        AnimatedVisibility(
            visible = searchActive,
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
                                    if (!it.isFocused && focusHeld[0] && query.trim().isEmpty()) searchActive = false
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
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = MinRowHeight)
            .background(
                if (isActive) accent.copy(alpha = 0.12f) else Color.Transparent,
                RowShape,
            )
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
                    color = if (isActive) accent else TextPrimary,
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
    queue: List<Track>,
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
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp), // C6
            ) {
                items(entries.size) { index ->
                    val entry = entries[index]
                    PlaylistRow(
                        entry = entry,
                        canAddCurrent = currentIndex in queue.indices,
                        accent = accent,
                        onPlay = { onPlayPlaylist(entry) },
                        onAddCurrent = {
                            playlistStore.addTrack(entry.name, queue[currentIndex].id)
                            onPlaylistsChanged()
                        },
                        onDelete = { pendingDelete = entry },
                    )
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
}

@Composable
private fun PlaylistRow(
    entry: PlaylistStore.PlaylistEntry,
    canAddCurrent: Boolean,
    accent: Color,
    onPlay: () -> Unit,
    onAddCurrent: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = MinRowHeight)
            .background(Color.Transparent, RowShape) // C6: plain row over the sheet bg
            .clickable(onClick = onPlay)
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
        IconButton(onClick = onAddCurrent, enabled = canAddCurrent) {
            Icon(
                Icons.AutoMirrored.Rounded.PlaylistAdd,
                contentDescription = "Add current track",
                tint = if (canAddCurrent) accent else TextFaint,
            )
        }
        IconButton(onClick = onDelete) {
            Icon(Icons.Rounded.Delete, contentDescription = "Delete playlist", tint = TextMuted)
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
            Presets.list.forEach { preset ->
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
                        onSettingsChanged()
                    },
                    label = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            preset.run {
                                listOf(bars, peaks, floor).forEach { hex ->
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
                    onSettingsChanged()
                },
                label = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Presets.gradient.run {
                            listOf(bars, peaks, floor).forEach { hex ->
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
            initialHex = settings.accentHex,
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

        // ── Physics ──
        SectionHeader("Physics")
        PhysicsSliderRow(
            label = "Hold", // C6: macOS wording (REPORT §4)
            value = settings.hangMs.toFloat().coerceIn(50f, 800f),
            valueRange = 50f..800f,
            formatValue = { "${it.toInt()} ms" },
            accent = accent,
            onValueChange = {
                settings.hangMs = it.toDouble()
                onSettingsChanged()
            },
        )
        PhysicsSliderRow(
            label = "Fall",  // C6: macOS wording (REPORT §4)
            value = settings.accel.toFloat().coerceIn(0.1f, 1.5f),
            valueRange = 0.1f..1.5f,
            formatValue = { "%.2f".format(it) },
            accent = accent,
            onValueChange = {
                settings.accel = it.toDouble()
                onSettingsChanged()
            },
        )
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

    fun commitNow() {
        val raw = text.trim()
        if (isHexColor(raw)) {
            val norm = normalizedHex(raw)
            text = norm            // rewrite field to the normalized 6-digit form
            onCommit(raw)
        } else if (text != committed.toHex()) {
            text = committed.toHex() // revert — field never diverges from swatch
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

/**
 * Issue 17: drag frames are held in LOCAL state (seekValue) and the settings
 * write (SharedPreferences) commits ONCE on onValueChangeFinished — dragging
 * used to fire a prefs write per frame.
 */
@Composable
private fun PhysicsSliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    formatValue: (Float) -> String,
    accent: Color,
    onValueChange: (Float) -> Unit,
) {
    var seekValue by remember { mutableStateOf<Float?>(null) }
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
            Spacer(Modifier.weight(1f))
            Text(
                formatValue(seekValue ?: value),
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
            )
        }
        Slider(
            value = seekValue ?: value,
            onValueChange = { seekValue = it },
            onValueChangeFinished = {
                seekValue?.let { onValueChange(it) }
                seekValue = null
            },
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = DividerColor,
            ),
        )
    }
}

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
