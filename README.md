# 🎵 Orora Player for Android

**An offline music player that behaves like a little stereo you own.**
No account, no cloud, no subscription, no internet permission at all. You point it at the
folders your MP3s live in, and it plays them with a spectrum display that moves like the
sound has a body.

This is the Android sibling of my macOS player (the Sony VX555 tribute). Same obsession:
the bars jump on the bass, hold their height for a beat, and fall with weight.

## 🎬 See it in action

<video src="assets/demo.mp4" controls muted playsinline width="300">
  Your browser doesn't support HTML5 video. <a href="assets/demo.mp4">Download the demo</a>.
</video>

*27 seconds of the real thing: track playing over live bars, the queue sheet, a theme flip
mid-tap, the color wheel, and the landscape pill-card.*

![Orora Player portrait, spectrum bars over the queue](assets/shot-phone-1.png)
![Queue sheet with the playing row highlighted](assets/shot-phone-2.png)
![Themes: spectrum presets and the color wheel](assets/shot-phone-3.png)
![Options and sleep timer](assets/shot-phone-4.png)

*Landscape gets its own pill-card player over a full-screen spectrum:*

![Landscape player](assets/shot-phone-5.png)
![Landscape seek window](assets/shot-phone-6.png)

## The thing that made me build this

I grew up on little systems with a glowing row of spectrum bars, the way people remember a
specific house. So I keep building players that put the display first. On Android that meant
one rule: the app should feel like hardware you fiddle with, not a feed you scroll.

It reads the files **you** choose, through the Android system folder picker. Nothing leaves
the device, because there is nowhere for it to go: the app literally cannot open a network
socket (no INTERNET permission in the manifest, and the Play listing says so out loud).

## What it does

| 🎵 | Play, pause, next, previous, drag-to-scrub | The ordinary stuff, done well. |
| 📂 | Folders via the system file picker | Your Music, your SD card, your rules. |
| 📋 | Queue, playlists, saved looks | Drag to reorder; playlists live on device. |
| 🌈 | 16 spectrum palettes + a color wheel | Pick a vibe, or paint your own accent/spectrum/peak. |
| 😴 | Sleep timer | Off, end of this track, 30 mins, or custom h+m. Pauses in place, doesn't fight you. |
| 📱 | Landscape player + seek window | The needle stays on the record unless you pause. |
| 🔔 | Notification with your accent | The shade learns your color, as far as Android lets an app. |

## What it does NOT do

- No internet permission. Ever. (Check the manifest yourself, it's open source.)
- No analytics, no crash reporters, no ads, no account screen.
- No "smart" anything. Your files, playing.

## Install

Grab `app-release.apk` from [Releases](https://github.com/SureyaaM/Orora-Player-for-Android/releases),
allow installs from your file manager, done. It needs Android 8.0 (API 26) or newer.

## Privacy

[Privacy policy](https://sureyaam.github.io/Orora-Player-for-Android/privacy-policy.html)
(one page, no teeth: we collect nothing because we can't.)

---

Built by Sureyaa. If the spectrum display makes you remember a specific house, that was the point.