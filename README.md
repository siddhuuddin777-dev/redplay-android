# RedPlay

Clean, lightweight, ad-free local & network video player for Android — inspired by the classic **MX Player** landscape playback layout, crafted in pure **`#000000` AMOLED** with crisp **`#FF2A3C` Red** accents, and tuned for the **Nothing Phone (4a)** (Snapdragon 7s Gen 4, 120Hz AMOLED, Android 17).

## Highlights

- **Exact MX Landscape Layout:** Marquee title bar, Enhance toggle, Audio track switcher, Subtitles (CC), `HW+`/`HW`/`SW` decoder pill, overflow menu, floating circular quick-action row (Equalizer, `1X` Speed, Screenshot, Background Play, Rotation, expandable Night / Loop / A–B / Mirror / Sleep Timer), crisp `#FF2A3C` seekbar with `tnum` timestamps, Lock, Prev / Play-Pause / Next, Aspect Ratio, and PiP.
- **Gestures & Long-Press Speed:** Hold anywhere for variable speed (`0.5x → 3.0x`) with configurable **Hold & release** or **Drag & lock** mode, edge vertical swipes (Brightness / Volume up to 200% boost via `LoudnessEnhancer`), horizontal seek preview, double-tap `-10s/+10s` ripple, and pinch-to-zoom & pan.
- **Universal Codec Engine:** Media3 ExoPlayer `1.11.1` + NextLib FFmpeg (`nextlib-media3ext:1.11.1-0.19.0`) supporting `AC3`, `EAC3`, `DTS`, `TrueHD`, `FLAC`, `Opus`, `HEVC/H.265`, `AV1 (dav1d)`, `VP9`, `H.264`, `MKV`, `MP4`, `AVI`, `MOV`, `WEBM`, `M3U8/HLS`, and styled `.ass/.ssa` subtitles via `libass`. Automatically falls back to `SW` (FFmpeg) and FFmpeg container extraction on runtime errors.
- **Zero-Bloat Library:** Pure AMOLED Recent Videos & Folders, `4K`/`1080p`/`720p` badges, watched-progress red bar, `ACTION_VIEW` support (File Manager, Telegram, WhatsApp, downloads), Network stream URLs, and a PIN + Biometric **Privacy Folder**.
- **Release Builds:** GitHub Actions (`.github/workflows/android-build.yml`) builds, verifies, and publishes the signed **`arm64-v8a`** APK directly to **GitHub Releases → Assets**.
