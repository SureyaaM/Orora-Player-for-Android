package com.orora.player

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em

// ── Design tokens — macOS family alignment (macos_ref REPORT §0/§2.3) ──
// Options rows are TRANSPARENT over the #101216 panel-colored sheet (macOS
// popover rows sit plain on the panel — no chip).
private val OptRowBackground = Color.Transparent
private val OptTextPrimary = Color(0xFFE8EDF5)
private val OptTextMuted = Color(0xFF8A94A8)
private val OptTextFaint = Color(0xFF5A6478)
private val OptDivider = Color(0xFF232C3E)
private val OptRowShape = RoundedCornerShape(6.dp)
private val OptMinRowHeight = 48.dp

/** Round-5 change 5 / C3 (item 10): the OPTIONS surface — Themes / Folders
 *  ONLY. The More tab and its version line are REMOVED (not Play-Store-
 *  mandated). Opened by the ⋮ control in the seek-bar window; SLIDES in beside
 *  the queue sheet (C4) instead of replacing it. THEMES hosts the former
 *  ThemesTab verbatim (theme presets, accent/bars/peaks hex editors, Japanese
 *  spectrum presets, color packs, physics sliders). FOLDERS manages the
 *  user-chosen SAF library trees (add via the system tree picker, remove,
 *  rescan) that scanLibrary merges with the MediaStore scan. */
@Composable
fun OptionsSheet(
    settings: Settings,
    onSettingsChanged: () -> Unit,
    // Item 6 (feedback round 7): themes-only surface; the header row is the
    // parent's vertical detent drag handle and the ⋮ glyph at its end closes
    // the sheet (same physics as BACK) — the card's ⋮ hides behind the sheet.
    headerModifier: Modifier = Modifier,
    onOptionsClose: () -> Unit = {},
) {
    val accent = settings.accentColor
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth()
                .padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // The detent drag rides ONLY the label block: putting pointerInput
            // on the whole header row made the ⋮ button unreliable (item 6).
            Box(modifier = Modifier.weight(1f).then(headerModifier)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Palette, contentDescription = null, tint = accent, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "THEMES",
                        color = accent,
                        style = MaterialTheme.typography.labelMedium.copy(
                            letterSpacing = 0.12.em, fontWeight = FontWeight.Bold,
                        ),
                    )
                }
            }
            IconButton(onClick = onOptionsClose, modifier = Modifier.size(40.dp)) {
                Icon(
                    Icons.Rounded.MoreVert,
                    contentDescription = "Close panel",
                    tint = OptTextMuted,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        ThemesTab(
            settings = settings,
            onSettingsChanged = onSettingsChanged,
            accent = accent,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
fun FoldersSection(
    settings: Settings,
    accent: Color,
    onAddFolder: () -> Unit,
    onRemoveFolder: (String) -> Unit,
    onRescan: () -> Unit,
    onAddSongs: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val folders = settings.folders
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // C6: macOS "MUSIC FOLDERS" — caps section-header style (REPORT §4).
        Text("MUSIC FOLDERS", color = OptTextFaint, style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold, letterSpacing = 0.12.em)
        Text(
            "Songs come from your device's media store plus any folders you add here. " +
                "Chosen folders are scanned on rescan and at app start.",
            color = OptTextMuted, style = MaterialTheme.typography.bodySmall,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = onAddFolder) {
                Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add folder")
            }
            OutlinedButton(onClick = onRescan) { Text("Rescan library") }
        }
        TextButton(onClick = onAddSongs, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 0.dp)) {
            Text("Add songs… (file import)", color = OptTextMuted, style = MaterialTheme.typography.bodySmall)
        }
        if (folders.isEmpty()) {
            Text(
                "No extra folders yet — the media-store scan covers your Music library.",
                color = OptTextFaint, style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 4.dp),
            )
        } else {
            folders.forEach { f ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = OptMinRowHeight)
                        .background(OptRowBackground, OptRowShape)
                        .padding(start = 12.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Folder, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f).padding(vertical = 8.dp)) {
                        Text(
                            f.label, color = OptTextPrimary, style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Text("SAF folder", color = OptTextFaint, style = MaterialTheme.typography.labelSmall)
                    }
                    IconButton(onClick = { onRemoveFolder(f.uri) }) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Remove folder", tint = OptTextMuted)
                    }
                }
            }
        }
    }
}
