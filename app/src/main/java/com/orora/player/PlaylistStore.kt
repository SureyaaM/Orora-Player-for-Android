package com.orora.player

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** User playlists persisted as JSON in SharedPreferences — the Android counterpart
 *  of the desktop app's `playlists.v1`. Entries reference library tracks by
 *  MediaStore id, so a playlist survives rescans while its files stay on device. */
class PlaylistStore(context: Context) {
    data class PlaylistEntry(val name: String, val trackIds: List<Long>)

    private val prefs = context.getSharedPreferences("orora_playlists", Context.MODE_PRIVATE)

    val playlists: List<PlaylistEntry>
        get() {
            val raw = prefs.getString(KEY, null) ?: return emptyList()
            return try {
                val arr = JSONArray(raw)
                (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i) ?: return@mapNotNull null
                    val ids = o.optJSONArray("trackIds")?.let { a -> (0 until a.length()).map { a.getLong(it) } } ?: emptyList()
                    PlaylistEntry(o.optString("name"), ids)
                }
            } catch (_: Exception) { emptyList() }
        }

    /** Returns false when the name is blank or already taken (case-insensitive). */
    fun create(name: String): Boolean {
        val n = name.trim(); if (n.isEmpty()) return false
        if (playlists.any { it.name.equals(n, ignoreCase = true) }) return false
        save(playlists + PlaylistEntry(n, emptyList()))
        return true
    }

    fun delete(name: String) { save(playlists.filterNot { it.name == name }) }

    /** Appends a track id if not already present; no-op when the playlist is missing. */
    fun addTrack(name: String, trackId: Long) {
        val idx = playlists.indexOfFirst { it.name == name }; if (idx < 0) return
        val entry = playlists[idx]
        if (trackId in entry.trackIds) return
        val updated = playlists.toMutableList()
        updated[idx] = entry.copy(trackIds = entry.trackIds + trackId)
        save(updated)
    }

    /** Round-9 issue 7: batch multi-select add — appends several ids in ONE
     *  save; duplicates inside the batch and against the playlist are skipped. */
    fun addTracks(name: String, trackIds: List<Long>) {
        val idx = playlists.indexOfFirst { it.name == name }; if (idx < 0) return
        val entry = playlists[idx]
        val merged = entry.trackIds.toMutableList()
        trackIds.forEach { if (it !in merged) merged.add(it) }
        val updated = playlists.toMutableList()
        updated[idx] = entry.copy(trackIds = merged)
        save(updated)
    }

    /** Round-10 issue 4: replace a playlist's ENTIRE track list in ONE save —
     *  the re-add dialog commits the checked set: ids that stayed checked keep
     *  their relative order, ids that were unchecked drop out, newly checked
     *  ids append. No-op when the playlist is missing. */
    fun setTracks(name: String, trackIds: List<Long>) {
        val idx = playlists.indexOfFirst { it.name == name }; if (idx < 0) return
        val updated = playlists.toMutableList()
        updated[idx] = playlists[idx].copy(trackIds = trackIds.toList())
        save(updated)
    }

    /** Round-10 item 13: move the track at [fromIndex] to [toIndex], rewriting
     *  the persisted order in ONE save (drag-reorder in the playlist detail).
     *  No-op when the playlist is missing or the indices are out of range. */
    fun reorder(name: String, fromIndex: Int, toIndex: Int) {
        val idx = playlists.indexOfFirst { it.name == name }; if (idx < 0) return
        val ids = playlists[idx].trackIds.toMutableList()
        if (fromIndex !in ids.indices || toIndex !in ids.indices || fromIndex == toIndex) return
        ids.add(toIndex, ids.removeAt(fromIndex))
        val updated = playlists.toMutableList()
        updated[idx] = playlists[idx].copy(trackIds = ids)
        save(updated)
    }

    private fun save(list: List<PlaylistEntry>) {
        val arr = JSONArray()
        list.forEach { e ->
            val o = JSONObject(); o.put("name", e.name)
            val ids = JSONArray(); e.trackIds.forEach { ids.put(it) }; o.put("trackIds", ids)
            arr.put(o)
        }
        prefs.edit().putString(KEY, arr.toString()).apply()
    }

    private companion object { const val KEY = "playlists.v1" }
}