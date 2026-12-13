package com.orora.player

import android.content.Context
import androidx.compose.ui.graphics.Color
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class ColorPack(
    var id: String = UUID.randomUUID().toString(),
    var name: String,
    var accentHex: String,
    var mainHex: String,
    var peakHex: String,
    var hangMs: Double,
    var accel: Double,
    var blendSecs: Double
)

object Presets {
    data class AccentPreset(val id: String, val name: String, val accent: String)
    val list = listOf(
        AccentPreset("orora", "Orora (cyan)",   "#00E5FF"),
        AccentPreset("amber",  "Amber",           "#FFB300"),
        AccentPreset("green",  "Green",           "#3CFF6E"),
        AccentPreset("plasma", "Plasma (violet)", "#C77DFF"),
        AccentPreset("ruby",   "Ruby",            "#FF5470"),
        AccentPreset("custom", "Custom…",         "")
    )

    /** Round-5 change 3: traditional Japanese color-book (和色) triplets for the
     *  solid spectrum — (bars, peaks, floor). Muted, premium tones that stay
     *  legible on Surface #12141A and on the black stage; no neons.
     *  Round-12 item 9: + `accent` — the UI accent hex the preset writes
     *  alongside bars/peaks/floor, so tapping a preset ALSO re-tints the play
     *  button / selection / seekbar (previously only the spectrum colors moved). */
    data class SpectrumPreset(val id: String, val label: String, val bars: String, val peaks: String, val floor: String, val accent: String)
    val spectrum = listOf(
        SpectrumPreset("konpeki", "紺碧 Konpeki", "#3D6FB4", "#7FB2E8", "#1B3A5C", "#7FB2E8"),
        SpectrumPreset("shu",     "朱 Shu",       "#C9553D", "#F0785A", "#5C2A22", "#F0785A"),
        SpectrumPreset("matcha",  "抹茶 Matcha",  "#8A9A5B", "#B7C48A", "#3E4A2E", "#B7C48A"),
        SpectrumPreset("fuji",    "藤 Fuji",      "#8B7CB8", "#C3B2E0", "#3A3157", "#C3B2E0"),
        SpectrumPreset("kin",     "金 Kin",       "#C9A227", "#E8C96A", "#5C4A1E", "#E8C96A"),
        SpectrumPreset("sumi",    "墨 Sumi",      "#8A94A6", "#C8CEDA", "#3A4150", "#C8CEDA"),
        // Round-12 item 10: Goa — Royal Enfield Goan Classic 350 'Trip Teal'
        // colorway (retro Goan moto-culture): teal body + cream pinstriping +
        // deep-teal floor + mandala-orange accent. Label exactly "Goa".
        SpectrumPreset("goa",     "Goa",          "#17827E", "#F2E8D5", "#0B4A47", "#E8722A"),
        // Round-15 item 2: five KUBRICK-film palettes. 60:30:10 discipline:
        // bars = the 60% dominant field color, accent = the 30% UI tint,
        // peaks = the 10% pop (peak caps); floor = a darker variant of bars.
        // Labels are the ≤4-char film names. Item 1's swatch rule displays
        // every color a tap applies — these accents differ from the triple,
        // so their chips render a 4th (accent) dot.
        SpectrumPreset("ruby", "RUBY", "#A51E2E", "#EDE4D0", "#571019", "#D9A441"), // The Shining — crimson field / gold UI / ivory-cream caps
        SpectrumPreset("hal",  "HAL",  "#4A6D8C", "#D94032", "#24384F", "#F0F3F5"), // 2001 — steel-blue field / clinical-white UI / red-eye caps
        SpectrumPreset("ludo", "LUDO", "#6B4A9E", "#F4F2EC", "#33205A", "#EE781E"), // A Clockwork Orange — violet field / orange UI / stark-white caps
        SpectrumPreset("lynd", "LYND", "#6C7A4C", "#F7E7B4", "#353F23", "#DE9A33"), // Barry Lyndon — olive field / amber UI / candle-cream caps
        SpectrumPreset("eyes", "EYES", "#425366", "#E0B44F", "#202B38", "#C4485A"), // Eyes Wide Shut — midnight-slate field / deep-red UI / candle-gold caps
    )

    /** Round-6 E6: the previous cyan→magenta→gold height gradient as one named
     *  preset (虹 Niji = rainbow). The hex triple doubles as the chip swatch
     *  preview AND the fixed gradient stops (bottom→top). Tapping the chip
     *  enables gradient render mode; solid presets and hex commits switch back
     *  to solid (solid stays the default).
     *  Round-12 item 9: 4th field is the accent (magenta — the gradient's
     *  mid-stop; the UI accent follows the spectrum preset like the solid ones). */
    val gradient = SpectrumPreset("niji", "虹 Niji", "#00E5FF", "#FF4FD8", "#FFC93C", "#FF4FD8")
}

/** Round-5 change 5: a user-chosen SAF folder tree (ACTION_OPEN_DOCUMENT_TREE).
 *  Persisted in prefs so the grant + scan survive restarts. */
data class SafFolder(val uri: String, val label: String)

/** Holds persisted settings + packs (backed by SharedPreferences, same keys as SwiftUI @AppStorage). */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("visualizer_settings", Context.MODE_PRIVATE)
    private val packsKey = "colorPacks.v1"

    var theme: String get() = prefs.getString("theme", "orora") ?: "orora"; set(v) = prefs.edit().putString("theme", v).apply()
    var accentHex: String get() = prefs.getString("accentHex", "#00E5FF") ?: "#00E5FF"; set(v) = prefs.edit().putString("accentHex", v).apply()
    var mainHex: String get() = prefs.getString("mainHex", "#00E5FF") ?: "#00E5FF"; set(v) = prefs.edit().putString("mainHex", v).apply()
    var peakHex: String get() = prefs.getString("peakHex", "#0B3B8C") ?: "#0B3B8C"; set(v) = prefs.edit().putString("peakHex", v).apply()
    // Round-5 change 3: third spectrum color — the idle/resting floor-row caps.
    var floorHex: String get() = prefs.getString("floorHex", "#082448") ?: "#082448"; set(v) = prefs.edit().putString("floorHex", v).apply()
    // Round-6 E6: the previous cyan→magenta→gold gradient lives behind this flag.
    // SOLID is the default; the Niji preset enables gradient mode, and any solid
    // spectrum preset tap or Bars/Peak/Floor hex commit switches back to solid.
    var gradientMode: Boolean get() = prefs.getBoolean("gradientMode", false); set(v) = prefs.edit().putBoolean("gradientMode", v).apply()
    var hangMs: Double get() = prefs.getFloat("hangMs", 250f).toDouble(); set(v) = prefs.edit().putFloat("hangMs", v.toFloat()).apply()
    var accel: Double get() = prefs.getFloat("accel", 0.55f).toDouble(); set(v) = prefs.edit().putFloat("accel", v.toFloat()).apply()
    var shuffle: Boolean get() = prefs.getBoolean("shuffle", false); set(v) = prefs.edit().putBoolean("shuffle", v).apply()
    var blend: Boolean get() = prefs.getBoolean("blend", false); set(v) = prefs.edit().putBoolean("blend", v).apply()
    var blendSecs: Double get() = prefs.getFloat("blendSecs", 1.2f).toDouble(); set(v) = prefs.edit().putFloat("blendSecs", v.toFloat()).apply()
    var repeatRaw: Int get() = prefs.getInt("repeatRaw", 0); set(v) = prefs.edit().putInt("repeatRaw", v).apply()

    // Round-9 issue 10: the last played track, remembered across launches.
    // The library restore shows its title + duration; Play loads and starts it.
    var lastTrackUri: String get() = prefs.getString("lastTrackUri", "") ?: ""; set(v) = prefs.edit().putString("lastTrackUri", v).apply()
    var lastTrackName: String get() = prefs.getString("lastTrackName", "") ?: ""; set(v) = prefs.edit().putString("lastTrackName", v).apply()

    var repeatMode: RepeatMode get() = RepeatMode.fromRaw(repeatRaw)
        set(v) { repeatRaw = v.ordinal } // raw values match enum order: off=0, all=1, one=2

    val accentColor: Color get() = hexToColor(resolvedAccentHex)
    val resolvedAccentHex: String get() =
        if (theme == "custom") accentHex else Presets.list.firstOrNull { it.id == theme }?.accent ?: "#00E5FF"
    val mainColor: Color get() = hexToColor(mainHex)
    val peakColor: Color get() = hexToColor(peakHex)
    val floorColor: Color get() = hexToColor(floorHex)

    // ── Round-5 change 5: SAF folder trees (JSON in prefs) ──────────────────
    private val foldersKey = "safFolders.v1"
    val folders: List<SafFolder> get() {
        val raw = prefs.getString(foldersKey, null) ?: return emptyList()
        val arr = JSONArray(raw); val out = mutableListOf<SafFolder>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val uri = o.optString("uri"); if (uri.isEmpty()) continue
            out += SafFolder(uri, o.optString("label", uri))
        }
        return out
    }
    private fun setFolders(list: List<SafFolder>) {
        val arr = JSONArray()
        list.forEach { f -> val o = JSONObject(); o.put("uri", f.uri); o.put("label", f.label); arr.put(o) }
        prefs.edit().putString(foldersKey, arr.toString()).apply()
    }
    fun addFolder(f: SafFolder) {
        if (folders.any { it.uri == f.uri }) return
        setFolders(folders + f)
    }
    fun removeFolder(uri: String) { setFolders(folders.filter { it.uri != uri }) }

    // ── Round-14 issue 4: persisted duration cache (uri → durationMs) ────────
    // MediaMetadataRetriever resolves durations for files MediaStore has not
    // indexed yet (fresh SAF imports). Before this, those resolutions died with
    // the process — a kill right after adding a folder left every duration
    // empty until a manual rescan. The cache is written with commit() (sync,
    // survives process death), read back at every scan so relaunch shows
    // durations with no MMR wait, and capped (oldest entries trimmed first) so
    // it cannot grow without bound. Idempotent: re-resolving a uri just updates
    // its value. Stored as an ordered [[uri, ms], ...] array for FIFO trimming.
    private val durationsKey = "trackDurations.v1"
    private val durationsCap = 8000
    fun cachedDurations(): Map<String, Long> {
        val raw = prefs.getString(durationsKey, null) ?: return emptyMap()
        val arr = JSONArray(raw)
        val out = HashMap<String, Long>(minOf(arr.length(), 1024))
        for (i in 0 until arr.length()) {
            val pair = arr.optJSONArray(i) ?: continue
            if (pair.length() < 2) continue
            val u = pair.optString(0); if (u.isEmpty()) continue
            val d = pair.optLong(1, 0L); if (d > 0) out[u] = d
        }
        return out
    }
    fun cacheDurations(entries: Map<String, Long>) {
        if (entries.isEmpty()) return
        val merged = LinkedHashMap<String, Long>()
        val raw = prefs.getString(durationsKey, null)
        if (raw != null) {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val pair = arr.optJSONArray(i) ?: continue
                if (pair.length() < 2) continue
                val u = pair.optString(0); if (u.isEmpty()) continue
                val d = pair.optLong(1, 0L); if (d > 0) merged[u] = d
            }
        }
        merged.putAll(entries)
        val kept = if (merged.size > durationsCap) merged.entries.toList().takeLast(durationsCap) else merged.entries.toList()
        val out = JSONArray()
        for (e in kept) out.put(JSONArray().put(e.key).put(e.value))
        // commit() — NOT apply(): the requirement is that durations survive a
        // process kill, and apply() can lose the last write on an abrupt kill.
        // Callers run this on Dispatchers.IO, so the sync disk write is safe.
        prefs.edit().putString(durationsKey, out.toString()).commit()
    }

    // Fixed neutral surfaces (never themed). Background is always pure black.
    val backgroundColor: Color = Color(0xFF000000)
    val panelColor: Color = Color(0xFF101216)
    val panelBorderColor: Color = Color(0xFF23262C)

    // MARK: Packs (JSON-encoded in prefs, mirrors @AppStorage)
    val packs: List<ColorPack> get() {
        val raw = prefs.getString(packsKey, null) ?: return emptyList()
        val arr = JSONArray(raw); val out = mutableListOf<ColorPack>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i) ?: continue
            out += ColorPack(
                id = o.optString("id", UUID.randomUUID().toString()),
                name = o.optString("name"), accentHex = o.optString("accentHex"),
                mainHex = o.optString("mainHex"), peakHex = o.optString("peakHex"),
                hangMs = o.optDouble("hangMs", 250.0), accel = o.optDouble("accel", 0.55),
                blendSecs = o.optDouble("blendSecs", 1.2)
            )
        }
        return out
    }
    private fun setPacks(list: List<ColorPack>) {
        val arr = JSONArray()
        list.forEach { p ->
            val o = JSONObject()
            o.put("id", p.id); o.put("name", p.name); o.put("accentHex", p.accentHex)
            o.put("mainHex", p.mainHex); o.put("peakHex", p.peakHex); o.put("hangMs", p.hangMs)
            o.put("accel", p.accel); o.put("blendSecs", p.blendSecs)
            arr.put(o)
        }
        prefs.edit().putString(packsKey, arr.toString()).apply()
    }

    fun savePack(name: String) {
        val n = name.trim(); if (n.isEmpty()) return
        val list = packs.toMutableList()
        val current = ColorPack(name = n, accentHex = resolvedAccentHex, mainHex = mainHex, peakHex = peakHex, hangMs = hangMs, accel = accel, blendSecs = blendSecs)
        val idx = list.indexOfFirst { it.name.equals(n, ignoreCase = true) }
        if (idx >= 0) {
            val existing = list[idx]; list[idx] = current.copy(id = existing.id)
        } else list += current
        setPacks(list)
    }
    fun applyPack(p: ColorPack) {
        accentHex = p.accentHex; theme = "custom"; mainHex = p.mainHex; peakHex = p.peakHex
        hangMs = p.hangMs; accel = p.accel; blendSecs = p.blendSecs
    }
    fun deletePack(id: String) { setPacks(packs.filter { it.id != id }) }
}
