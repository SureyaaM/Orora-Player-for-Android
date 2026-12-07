# Aurora Android — Polish Redesign: Research + Options

Date: 2026-12-04 · Baseline: `MainActivity.kt` (439 lines, full UI) · Emulator: AuroraTest

## Why it looks "desktop squished into a phone" (evidence)

From the code audit + live emulator screenshots (portrait: side pane covers ~55% of screen on
launch, visualizer hidden behind a theme list; landscape: ~85% dead black space above a thin
transport strip):

1. **Side pane is a fixed 230dp opaque overlay** (`MainActivity.kt:242-300`) — desktop sidebar habit.
   It covers the app's signature visualizer on launch; the music player shows a settings list first.
2. **Stock Material `Button`s with text** ("Play"/"Pause"/"＋", lines 231-234) render in default
   M3 purple — clashing with the cyan accent and the deep-black thin-line chrome language.
3. **Debug-ish prose as chrome**: "SIDE PANE" label, "Pull left to close" hint, "Tap ＋ to load a
   track" dead-box empty state. The macOS original explicitly *removed* these labels.
4. **Tiny uniform 10–11sp text everywhere**; the playing track name is the smallest text and is
   hidden entirely in landscape (line 219).
5. **No edge-to-edge / WindowInsets handling at all** — content sits under status/nav bars; fixed
   `padding(top = 12.dp)`.
6. **Transport bar is a reserved strip**, not part of the player — in landscape it's a thin
   desktop-DAW-style bar at the bottom; visualizer gets `weight(1f)` of whatever's left.
7. **No orientation-aware visualizer geometry** — segments are sized from constants ported from
   the desktop's vertical window; on 16:9 landscape they don't redistribute to fill the canvas.
8. **Disc is a 34dp placeholder**; gyro tilts the whole disc so spin and tilt are indistinguishable.
9. **Snack message is a bare Text in the layout flow** — causes layout shift when it appears.

## Research findings (synthesis of 4 parallel research agents)

### Adaptive layout (Android official guidance)
- Branch on **WindowSizeClass** (`currentWindowAdaptiveInfo()`, material3-adaptive), not raw
  orientation. Compact width <600dp; **compact height <480dp ≈ 99.8% of phones in landscape** —
  Aurora's landscape is a *medium-width, compact-height* case, exactly what desktop layouts get wrong.
  (developer.android.com/develop/ui/compose/layouts/adaptive/window-size-classes)
- The visualizer is **media content, not chrome**: lay it out like a video surface (fill/crop
  semantics), controls as overlays. Drive bar count/spacing from available width so it
  *redistributes* instead of letterboxing. (developer.android.com/media/media3/ui/compose-scaling)
- **Edge-to-edge mandatory on API 35+**: `enableEdgeToEdge()` in `onCreate`; two-tier inset policy —
  opaque UI gets `safeDrawingPadding()`, immersive canvas draws behind transparent bars with only
  floating controls padded (include Horizontal for cutouts in landscape).
- Immersive mode: `WindowInsetsControllerCompat.hide(systemBars())` +
  `BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`, tap-to-reveal, restore on dispose. Never permanently
  hide bars. (developer.android.com/develop/ui/views/layout/immersive)
- **Bottom sheets** (m3.material.io/components/bottom-sheets): modal sheet (50% initial cap) for
  queue/themes on compact widths; standard sheet is the canonical *mini-player over browsing*
  pattern — "Use a standard bottom sheet to persist media controls in a music app."

### Design language (M3)
- Side pane → **modal bottom sheet** (queue, themes) on phones; the pane look only returns at
  expanded width as a real side pane/side sheet. Nav drawer deprecated in M3 Expressive.
- Transport: **icon buttons (48dp targets)**, single large filled play/pause; theme presets →
  horizontal **chips** with color swatch dots. No text buttons.
- Typography scale: track title = display-small/medium (36–45sp) on now-playing; queue rows =
  title-medium 16sp; labels 12sp. Use `MaterialTheme.typography`, never ad-hoc `fontSize`.
- Spacing: 4dp grid, 16dp screen margins, 56dp+ list rows. Sheets: 28dp top corners + drag handle.
- Motion: emphasized easing `cubic-bezier(0.2, 0.0, 0.0, 1.0)` for disc spin-up/sheet transitions.
- **True black**: keep `#000` as the *background* (OLED-blessed, and it IS the app's identity),
  but build surfaces/sheets/nav on dark-grey tonal containers (`#1C1B1F` → `#2B2930` steps) so
  elevation reads without shadows. Desaturate the neon accent for text/UI (WCAG AA 4.5:1,
  no halation on OLED); keep full saturation for the visualizer only. Body text ~87–90% white,
  not pure white.

### Competitive patterns (Spotify, Apple Music, Poweramp, Musicolet, Neutron, Retro, Spotui, Phosphor)
- **Spotify**: now-playing is an *expanding bottom sheet* — mini bar = sheet at its lowest snap
  point; tap/drag up = full player; queue/lyrics scroll inside the same sheet.
- **Apple Music**: two tiers only (mini player + full now playing); works in landscape; artwork is
  raw content, glass/controls float *over* it ("avoid glass-on-glass"); straight scrubber, never a
  circular ring scrub.
- **Poweramp/Neutron**: dense icon rows and persistent panels are what "unpolished port" looks
  like; also Poweramp's back-gesture dead-end (exits app from player) — avoid.
- **Musicolet**: its #1 complaint is *vertical* swipe to change tracks — horizontal is the
  expected axis (Spotify/Apple/Spotui all use horizontal-on-art/title for skip).
- **Spotui** (open-source Compose): mini-player + fullscreen immersive view + dynamic background
  hue from album art — closest architectural reference.
- **Phosphor**: visualizer-as-product — visualizer is the full canvas, controls float over it.
- Transferable: visualizer as background canvas w/ floating control strip; swipe-down to collapse
  to peek bar; ambient color derived from track; lock-screen/notification parity (disc + controls).

## Design-language layer (from taste-skill + impeccable)

Sources: `Leonxlnx/taste-skill` (anti-slop house rules), `pbakaus/impeccable` v4.13
(`.agent/skills/impeccable/` — SKILL.md, reference/android.md, adapt.native.md, polish.md).
Impeccable explicitly supports Hermes Agent and has a native-Android platform reference.

### Mode: Aurora is an "Experience" surface (impeccable SKILL.md)
> "Experience: the visitor is inside the work itself… Let the artifact lead from the first
> viewport; the interface recedes."

The VFD visualizer IS the artifact. Mode-correct design = full-bleed visualizer, chrome recedes
to a transient layer. This is not one option among several — it's the mode the surface demands,
and it independently validates Option A. (A settings/browse screen would be "Operate"; the
now-playing screen is "Experience".)

### Adaptation law: restructure, don't stretch (impeccable adapt.native.md)
- "The trap is treating adaptation as scaling." Landscape must restructure natively — never clip
  or letterbox a portrait layout; drive structure from window size classes, never device checks.
- The current port stretches the desktop window into the phone; that's the exact failure mode.

### Android slop test (impeccable android.md)
> "Would a fluent Android user trust this app, or trip on off-spec components?"

Current fails: text `Button`s where icon buttons belong, no edge-to-edge insets, a fixed 230dp
pane where a sheet belongs, hand-picked 10–11sp type instead of the M3 scale, stock-purple
buttons clashing with the brand accent. Rule: **Material 3 governs structure, navigation and
interaction; the brand expresses through M3 theming** (color roles, type scale, shape, motion) —
not through custom-drawn chrome that fights it.

### Anti-slop house rules (taste-skill, mapped to native)
1. **"Every visual renders, never an empty ground"** → the visualizer canvas always draws (idle
   floor caps like the desktop); the dead-box "Tap ＋ to load a track" empty state goes.
2. **"No caption under any visual" / one idea per screen** → kill "SIDE PANE", "AURORA"
   wordmark, "Pull left to close" — the desktop app already removed these labels; the port
   reintroduced them.
3. **Quiet micro-interactions, never strip motion** → emphasized easing on disc spin-up/down,
   sheet expansion, control-pill fade; honor the system "remove animations" setting.
4. **Deal, never choose by taste** → deterministic token set (one accent family, one type scale,
   one shape scale) instead of per-screen ad-hoc values.

### Polish order (impeccable polish.md)
Fix in this order: (1) broken/blocked flows → (2) missing states (empty/loading/error) →
(3) hierarchy & design-system drift → (4) visual/motion inconsistencies → (5) cleanup.
"Do not perfect one corner while leaving the rest below the same quality bar" — i.e. ship the
structural change (A) across the whole path, not a half-polished pane.

### Verification loop (impeccable android.md — matches our emulator setup)
- Screenshots from the emulator via `adb exec-out screencap -p`, never a browser.
- `adb shell cmd uimode night yes` (dark) + `settings put system font_scale 1.3` to catch
  clipped labels; restore after.
- Test both orientations + the 600/840dp width and 480dp height breakpoints.

### Brand-on-black recipe (impeccable + M3 dark theme)
- Keep `#000` as the *stage* (OLED-blessed, app identity); build sheets/nav/cards on tonal dark
  greys (`#1C1B1F → #2B2930 → #36343B`) so elevation reads without shadows.
- Neon accent stays fully saturated ONLY for the visualizer + selected-state pill; desaturate
  (~tone 80) for text/icons to hit WCAG AA and avoid OLED halation. Text ≈ 87–90% white.
- One accent family per theme preset; theme presets become M3 chips with swatch dots.

## Options

### Option A — Immersive now-playing + bottom-sheet queue  ★ recommended
- **Portrait:** visualizer fills the whole screen edge-to-edge (idle floor caps still animate —
  desktop "panel IS the deep black" semantics). Bottom overlay card: grooved disc (~80dp),
  title (title-medium→display), thin custom seek slider, prev/play/next icon glyphs. Queue +
  themes = `ModalBottomSheet` from a queue icon on the card.
- **Landscape 16:9:** visualizer fills 100% of window, immersive (system bars hidden,
  transient-by-swipe); tap anywhere → transient control pill (disc + title + transport + seek)
  with gradient scrim, auto-hide ~3–4s. Segment geometry recomputed from container width.
- Preserves: physics constants, gyro, themes, deep black, MediaStore queue. One-file change;
  queue/preset rows reused as sheet content. **Effort: medium.**

### Option B — Desktop-faithful split (portrait: viz top + content below; landscape: two-pane)
- Portrait: top ~55% visualizer, bottom scrollable player area (card + transport + queue list +
  theme chips). Landscape: real two-column (rail 40% + viz/transport) — the desktop split earns
  its place back at medium width.
- Non-overlay everywhere; nothing covers the viz. **Effort: medium-large** (two distinct layouts).

### Option C — Spotify-mobile pattern (screen-level navigation)
- Full-screen now-playing screen + mini-player bar over a browsable queue screen (with search).
- Biggest change: introduces navigation state and a second screen; signature viz no longer always
  visible. **Effort: large.**

### Option D — Polish-in-place (do first regardless; subset of A)
- Icon buttons w/ accent color instead of stock purple Material buttons; remove "SIDE PANE"/
  "Pull left to close"/dead-box empty state; title visible in both orientations w/ proper type
  scale; `enableEdgeToEdge()` + insets; 14–16sp body; real Snackbar (no layout shift);
  pane → scrim-backed drawer w/ tap-outside-to-close; grooved disc redraw.
- **Effort: small.**

## Recommendation
**D → A.** D's fixes are a strict subset of A and kill the worst offenders (purple buttons,
debug labels, no insets) immediately. A then inverts the hierarchy — visualizer first, controls
as a floating layer, lists in standard bottom sheets — which is what every polished mobile music
player does and directly fixes the wasted-space complaint in both orientations.

## Key sources
- developer.android.com/develop/ui/compose/layouts/adaptive/window-size-classes
- developer.android.com/develop/adaptive-apps/guides/adaptive-dos-and-donts
- developer.android.com/media/media3/ui/compose-scaling
- developer.android.com/develop/ui/compose/system/insets-ui · /develop/ui/views/layout/immersive
- m3.material.io/components/bottom-sheets · /components/chips · /components/icon-buttons
  · /styles/typography/type-scale-tokens · /styles/elevation · /styles/motion/easing-and-duration
- m2.material.io/design/color/dark-theme.html (dark-grey elevation principle)
- eleken.co bottom-sheet study (Spotify sheet pattern) · liquidglassdesign.com (Apple Music teardown)
- krosbits.in/musicolet · linuxlinks.com Neutron review · spotui.org · phosphor visualizer (App Store)