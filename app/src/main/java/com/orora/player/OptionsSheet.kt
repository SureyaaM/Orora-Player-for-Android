package com.orora.player

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import kotlinx.coroutines.delay

// ── Design tokens, macOS family alignment (macos_ref REPORT §0/§2.3) ──
// Options rows are TRANSPARENT over the #101216 panel-colored sheet (macOS
// popover rows sit plain on the panel, no chip).
private val OptRowBackground = Color.Transparent
private val OptTextPrimary = Color(0xFFE8EDF5)
private val OptTextMuted = Color(0xFF8A94A8)
private val OptTextFaint = Color(0xFF5A6478)
private val OptDivider = Color(0xFF232C3E)
// Round-16 issue 5: the "Reconnect needed" row state (amber, the app's
// warning tone, matches the dialog Delete red family).
private val OptWarn = Color(0xFFFFB300)
private val OptRowShape = RoundedCornerShape(6.dp)
private val OptMinRowHeight = 48.dp

/** Round-5 change 5 / C3 (item 10): the OPTIONS surface. Round-16 issue 3.a:
 *  the ⋮ control opens a window TITLED "Settings", not the old theme-only
 *  sheet. Round-16 issue 3.b: it has EXACTLY TWO sections, in order,
 *  "Sleep timer" (the round-15 row, identical options/subtitles: Off default,
 *  End of this track, 30 mins, Custom h+m dialog, live time-left subtitle) at
 *  the top, then "Themes" (the former ThemesTab: Accent color row, Spectrum
 *  preset row, custom-color dots). The More tab and its version line stay
 *  REMOVED (not Play-Store-mandated). Opened by the ⋮ control in the seek-bar
 *  window; SLIDES in beside the queue sheet (C4) instead of replacing it.
 *  FOLDERS (queue sheet's third tab) manages the user-chosen SAF library trees
 *  that scanLibrary merges with the MediaStore scan.
 *  Round-15: the sleep-timer state lives in SleepTimer's OWN prefs namespace
 *  ("orora_sleep"); Settings.kt is untouched and MainActivity needs no
 *  changes, the service ticker and AudioGraph own the firing. */
@Composable
fun OptionsSheet(
    settings: Settings,
    onSettingsChanged: () -> Unit,
    // Item 6 (feedback round 7): themes-only surface; the header row is the
    // parent's vertical detent drag handle and the ⋮ glyph at its end closes
    // the sheet (same physics as BACK), the card's ⋮ hides behind the sheet.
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
            // Round-10 item 3: the duplicate ⋮ overflow IconButton that used to
            // sit at the END of this header is REMOVED, it mirrored the main
            // card's overflow icon (user screenshot: "Remove this"). Closing the
            // sheet stays available via the detent drag (headerModifier) and BACK.
            // Round-16 issue 3.a: the title is "Settings" (gear glyph), the
            // window now carries the sleep timer too, so it is no longer
            // theme-only.
            Box(modifier = Modifier.weight(1f).then(headerModifier)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Settings, contentDescription = null, tint = accent, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Settings",
                        color = accent,
                        style = MaterialTheme.typography.labelMedium.copy(
                            letterSpacing = 0.12.em, fontWeight = FontWeight.Bold,
                        ),
                    )
                }
            }
        }
        // Round-16 issue 3.b: EXACTLY two sections, in order, Sleep timer,
        // then Themes. The owner's section names render verbatim (title case).
        SettingsSectionHeader("Sleep timer")
        // Round-15: sleep-timer row, its own prefs namespace ("orora_sleep",
        // see SleepTimer.kt); Settings.kt untouched, MainActivity untouched.
        SleepTimerRow(accent = accent)
        SettingsSectionHeader("Themes")
        ThemesTab(
            settings = settings,
            onSettingsChanged = onSettingsChanged,
            accent = accent,
            modifier = Modifier.weight(1f),
        )
        // Google Play requires the privacy policy to be linked from inside the
        // app; it lives here as a quiet footer row (not a section), so the
        // two-section structure the owner asked for stays intact.
        PrivacyPolicyFooter()
    }
}

private const val ORORA_PRIVACY_URL =
    "https://sureyaam.github.io/Orora-Player-for-Android/privacy-policy.html"

@Composable
private fun PrivacyPolicyFooter() {
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ORORA_PRIVACY_URL)))
                } catch (_: Exception) {
                    // no browser on device: silent, the row is a convenience
                }
            }
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "Privacy policy",
            color = Color(0xFF8A8F98),
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

// ── Round-15: SLEEP TIMER ─────────────────────────────────────────────────
// State lives in SleepTimer's OWN prefs namespace ("orora_sleep"), Settings
// .kt is untouched, and no MainActivity wiring is needed: the service ticker
// (countdown) and AudioGraph's end-of-track hook own the firing, and this row
// only reads/writes the timer. While a timer is armed the row re-reads prefs
// once a second (a Compose coroutine on the existing UI dispatcher, no new
// thread, no wake lock), so the "27:14 left" subtitle ticks live and the row
// flips to "Off" the moment the timer fires or is cleared elsewhere, even
// with this sheet open. The dropdown offers exactly: Off (default) / End of
// this track / 30 mins / Custom (hours + minutes dialog, 0-23 / 0-59).

private val OptDialogBackground = Color(0xFF101216)

@Composable
private fun SleepTimerRow(accent: Color) {
    val context = LocalContext.current
    var mode by remember { mutableIntStateOf(SleepTimer.mode(context)) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var menuOpen by remember { mutableStateOf(false) }
    var showCustom by remember { mutableStateOf(false) }
    var hoursText by remember { mutableStateOf("") }
    var minutesText by remember { mutableStateOf("") }

    // Live re-read WHILE armed: the countdown subtitle ticks down, and the
    // row follows the persisted state through fires (Off) without any wiring
    // into MainActivity. The loop cancels itself once the timer is Off.
    LaunchedEffect(mode != SleepTimer.MODE_OFF) {
        while (mode != SleepTimer.MODE_OFF) {
            delay(1000L)
            nowMs = System.currentTimeMillis()
            mode = SleepTimer.mode(context)
        }
    }

    val stateText = when (mode) {
        SleepTimer.MODE_END_OF_TRACK -> "Ends with this track"
        SleepTimer.MODE_COUNTDOWN ->
            "${SleepTimer.formatLeft(SleepTimer.timeLeftMs(context, nowMs))} left"
        else -> "Off"
    }

    Box(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = OptMinRowHeight)
                .background(OptRowBackground, OptRowShape)
                .clickable { menuOpen = true }
                .padding(start = 12.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Bedtime, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text(
                    "Sleep timer", color = OptTextPrimary, style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    stateText,
                    color = if (mode == SleepTimer.MODE_OFF) OptTextFaint else accent,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                Icons.Rounded.ArrowDropDown, contentDescription = "Sleep timer options",
                tint = OptTextMuted, modifier = Modifier.size(20.dp),
            )
        }

        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
                text = { Text("Off", color = OptTextPrimary) },
                onClick = {
                    SleepTimer.setOff(context)
                    mode = SleepTimer.MODE_OFF
                    menuOpen = false
                },
            )
            DropdownMenuItem(
                text = { Text("End of this track", color = OptTextPrimary) },
                onClick = {
                    SleepTimer.setEndOfTrack(context)
                    mode = SleepTimer.MODE_END_OF_TRACK
                    menuOpen = false
                },
            )
            DropdownMenuItem(
                text = { Text("30 mins", color = OptTextPrimary) },
                onClick = {
                    val now = System.currentTimeMillis()
                    SleepTimer.setCountdown(context, now + 30L * 60L * 1000L)
                    nowMs = now
                    mode = SleepTimer.MODE_COUNTDOWN
                    menuOpen = false
                },
            )
            DropdownMenuItem(
                text = { Text("Custom", color = OptTextPrimary) },
                onClick = {
                    // Pre-fill from the armed countdown when there is one
                    // (rounded UP to the minute), else a sensible 0:30.
                    val left = SleepTimer.timeLeftMs(context, System.currentTimeMillis())
                    val totalMin =
                        if (mode == SleepTimer.MODE_COUNTDOWN && left > 0) (left + 59_999) / 60_000 else 30L
                    hoursText = (totalMin / 60).toString()
                    minutesText = (totalMin % 60).toString()
                    menuOpen = false
                    showCustom = true
                },
            )
        }
    }

    if (showCustom) {
        val h = hoursText.toIntOrNull() ?: -1
        val m = minutesText.toIntOrNull() ?: -1
        val valid = h in 0..23 && m in 0..59 && (h + m) > 0
        val fieldColors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = accent,
            unfocusedBorderColor = OptDivider,
            focusedLabelColor = accent,
            unfocusedLabelColor = OptTextMuted,
            focusedTextColor = OptTextPrimary,
            unfocusedTextColor = OptTextPrimary,
            cursorColor = accent,
        )
        AlertDialog(
            onDismissRequest = { showCustom = false },
            containerColor = OptDialogBackground,
            titleContentColor = OptTextPrimary,
            textContentColor = OptTextMuted,
            title = { Text("Custom sleep time", style = MaterialTheme.typography.titleMedium) },
            text = {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = hoursText,
                        onValueChange = { hoursText = it.filter(Char::isDigit).take(2) },
                        label = { Text("Hours (0–23)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        colors = fieldColors,
                    )
                    OutlinedTextField(
                        value = minutesText,
                        onValueChange = { minutesText = it.filter(Char::isDigit).take(2) },
                        label = { Text("Minutes (0–59)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        colors = fieldColors,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val now = System.currentTimeMillis()
                        SleepTimer.setCountdown(context, now + (h * 3600L + m * 60L) * 1000L)
                        nowMs = now
                        mode = SleepTimer.MODE_COUNTDOWN
                        showCustom = false
                    },
                    enabled = valid,
                ) { Text("Set", color = accent) }
            },
            dismissButton = {
                TextButton(onClick = { showCustom = false }) { Text("Cancel", color = OptTextMuted) }
            },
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
    // Round-16 issue 5: SAF folder URIs whose persistable grant is genuinely
    // lost. Surfaced HERE ONLY (a "Reconnect needed" row), never as a top
    // snack. Tapping Reconnect re-opens the tree picker; re-picking the same
    // folder de-dupes (Settings.addFolder), re-takes the persistable grant and
    // rescans, which clears the flag.
    folderIssues: Set<String> = emptySet(),
) {
    val folders = settings.folders
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // C6: macOS "MUSIC FOLDERS", caps section-header style (REPORT §4).
        Text("MUSIC FOLDERS", color = OptTextFaint, style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold, letterSpacing = 0.12.em)
        // Round-16 issue 4: the app-start "Songs come from your device's ..."
        // hint is REMOVED entirely (owner instruction).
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
                "No extra folders yet, the media-store scan covers your Music library.",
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
                        Text(
                            // Round-16 issue 5: a genuinely lost grant shows HERE
                            // (inside the Folders UI), never as a top snack.
                            if (f.uri in folderIssues) "Reconnect needed" else "SAF folder",
                            color = if (f.uri in folderIssues) OptWarn else OptTextFaint,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                    if (f.uri in folderIssues) {
                        TextButton(onClick = onAddFolder) {
                            Text("Reconnect", color = OptWarn)
                        }
                    }
                    IconButton(onClick = { onRemoveFolder(f.uri) }) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Remove folder", tint = OptTextMuted)
                    }
                }
            }
        }
    }
}
