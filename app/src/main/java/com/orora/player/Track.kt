package com.orora.player

import android.net.Uri

/** One library entry: MediaStore track id + display name + content URI.
 *  The id is the stable identity used by playlists (trackIds), so a playlist
 *  keeps working across rescans as long as the file stays on the device. */
data class Track(
    val id: Long,
    val name: String,
    val uri: Uri,
    // C6 fidelity: optional artist + duration for the macOS-style queue row
    // (artist line + mono duration). Null when the source doesn't provide them
    // (SAF imports, tagless files) — the row then hides the artist line and
    // shows the "–:––" duration placeholder.
    val artist: String? = null,
    val durationMs: Long? = null,
)