package com.orora.player

import android.content.Context
import androidx.compose.ui.graphics.Color
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlin.math.roundToInt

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

    /** Round-16 issue 3.g: the owner's 16-palette table REPLACES the former
     *  和色 + Kubrick spectrum sets (deleted verbatim). Ids are ≤4 chars and
     *  used EXACTLY as tabulated; per the table `spectrum` = bars, `peak` =
     *  peaks, `accent` = the UI tint a tap writes alongside the triple.
     *
     *  FLOOR DERIVATION (documented choice): every RGB channel at 50%, the
     *  same ~45-55% darkening the hand-picked legacy floors used (konpeki
     *  #3D6FB4→#1B3A5C ≈ ×0.5, ruby #A51E2E→#571019, sumi #8A94A6→#3A4150),
     *  computed instead of hand-picked so every palette's floor stays coherent
     *  with its bars, including the very dark spectra (METR #1F2937→#0F141B,
     *  SYNT #172554→#0B122A). */
    data class SpectrumPreset(val id: String, val label: String, val bars: String, val peaks: String, val floor: String, val accent: String)
    /** Floor = bars darkened ×0.5 per channel, rounded (see the note above). */
    private fun floorOf(bars: String): String {
        val c = hexToColor(bars)
        fun ch(v: Float) = (v * 255f * 0.5f).roundToInt().coerceIn(0, 255)
        return "#%02X%02X%02X".format(ch(c.red), ch(c.green), ch(c.blue))
    }
    val spectrum = listOf(
        // Round-17 tester feedback: the FIRST-INSTALL palette (cyan bars, dark-blue
        // peaks, darker-blue floor) was never one of the 16 tabulated palettes, so a
        // tester who switched away could never get back to it. Restored here as an
        // explicit preset. NOTE: floor is the literal first-install #082448, NOT
        // floorOf(bars) (=#007380), so the Themes chip's active-state hex match holds
        // on a fresh install (the chip reads as selected only when the live triple
        // equals bars/peaks/floor exactly).
        SpectrumPreset("DEF", "Default", "#00E5FF", "#0B3B8C", "#082448", "#00E5FF"),
        SpectrumPreset("ROSÉ", "ROSÉ", "#F2B5BC", "#8C1C2C", floorOf("#F2B5BC"), "#C8A2C8"),
        SpectrumPreset("MIST", "MIST", "#F7C9D2", "#B25D85", floorOf("#F7C9D2"), "#A7CED6"),
        SpectrumPreset("VELV", "VELV", "#8C1C2C", "#E8C37A", floorOf("#8C1C2C"), "#D9895A"),
        SpectrumPreset("COVE", "COVE", "#F2E3B3", "#E3B23C", floorOf("#F2E3B3"), "#9CBFB1"),
        SpectrumPreset("AQUA", "AQUA", "#0E3A5C", "#FFD166", floorOf("#0E3A5C"), "#0066FF"),
        SpectrumPreset("AMBR", "AMBR", "#E9C46A", "#FF6F00", floorOf("#E9C46A"), "#8F583C"),
        SpectrumPreset("DUST", "DUST", "#DADDC1", "#8BAAAF", floorOf("#DADDC1"), "#B1A7EB"),
        SpectrumPreset("ENUI", "ENUI", "#A9AFE0", "#5E5F8C", floorOf("#A9AFE0"), "#CFF28C"),
        SpectrumPreset("RUSH", "RUSH", "#E3DAC3", "#415055", floorOf("#E3DAC3"), "#AD4943"),
        SpectrumPreset("RUST", "RUST", "#8B5556", "#E6A8D9", floorOf("#8B5556"), "#F47C5E"),
        SpectrumPreset("SPRT", "SPRT", "#A9D159", "#B13546", floorOf("#A9D159"), "#555832"),
        SpectrumPreset("ULTR", "ULTR", "#465DAA", "#F8B400", floorOf("#465DAA"), "#78CDD0"),
        SpectrumPreset("SAKU", "SAKU", "#E6DADA", "#7058A3", floorOf("#E6DADA"), "#AC8181"),
        SpectrumPreset("METR", "METR", "#1F2937", "#A78BFA", floorOf("#1F2937"), "#22D3EE"),
        SpectrumPreset("SYNT", "SYNT", "#172554", "#F43F5E", floorOf("#172554"), "#3B82F6"),
        SpectrumPreset("REEF", "REEF", "#00838F", "#FFD166", floorOf("#00838F"), "#FF6F61"),
    )

    /** Round-6 E6: the previous cyan→magenta→gold height gradient as one named
     *  preset (虹 Niji = rainbow). The hex triple doubles as the chip swatch
     *  preview AND the fixed gradient stops (bottom→top).
     *  Round-16 issue 3.g: its chip is GONE from the Themes UI (the spectrum
     *  row is EXACTLY the 16 tabulated palettes + saved packs), the val STAYS
     *  because MainActivity's RampCache/GRAD_* read its stops for the legacy
     *  gradientMode render path (a persisted gradientMode=true from an older
     *  build still renders; any palette tap or custom-color commit clears the
     *  flag). Tapping a solid preset switches gradient mode off.
     *  Round-12 item 9: 4th field is the accent (magenta, the gradient's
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
    // Round-5 change 3: third spectrum color, the idle/resting floor-row caps.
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
    // the process, a kill right after adding a folder left every duration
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
        // commit(), NOT apply(): the requirement is that durations survive a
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
