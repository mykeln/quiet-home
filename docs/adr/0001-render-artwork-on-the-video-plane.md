# 0001: Render artwork on the video plane

- **Status:** Accepted, 2026-11-28
- **Device:** Sony XR-65A80J, firmware `BRAVIA_VH2_UC` Android 12 `STT2.230505.001.S136`

## Context

Native 4K artwork is a hard requirement. The Android 12 firmware caps Android's UI at 1920×1080: a `wm size 3840x2160` override is accepted, but WindowManager keeps a 1920×1080 base size.

The graphics path was tried first, then abandoned:

1. **A 3840×2160 RGBA `SurfaceView`.** MediaTek's SurfaceFlinger reports "[4K/2K UI Coexist] Launch 4K UI" and enlarges the framebuffer to 4K. When the layer goes away ("None 4K Layers"), the framebuffer shrinks to 1080p but `displaySpace content` stays at 1920×1080 on the 3840×2160 panel. Every app and HDMI input then fills only the top-left quarter until the display is reconfigured (`wm size 1280x720`, then `wm size reset`). This happened on every art→HDMI and art→Settings transition.
2. **A transparent 3840×2160 overlay that held the framebuffer at 4K.** Input switching, standby and a reboot all passed, but after some time over Apple TV video the panel showed full-screen corrupted horizontal streaks.
3. **App-written YV12 buffers.** These were GPU-composited (`CLIENT`) into the 1080p framebuffer and downscaled.

The decoded output of the hardware HEVC decoder, by contrast, is composited by HWC (`DEVICE`) with source crop and display frame both `[0 0 3840 2160]`. The framebuffer stays at 1080p, and the 4K/2K switch never fires. On the panel, a 1-pixel line pattern played this way resolved. This is the path HDMI and streaming video already use.

The TV's hardware encoder stops at 1920×1088, so it can't produce 4K stills itself.

## Decision

- **On the Mac:** each artwork is encoded as a one-frame 3840×2160 HEVC Main10 still, tagged BT.709 (`scripts/encode_art_4k.swift`), and pushed into the app's external files directory (`scripts/push_art_4k.py`).
- **On the TV:** the launcher decodes the current still with `MediaCodec` into a `SurfaceView` (`VideoPlaneArt`). Menus and art-only dimming remain ordinary 1080p UI layers above it.
- **Never on the TV:** Quiet Home never creates a graphics layer larger than the UI.

## Consequences

- Artwork has 4:2:0 chroma, like all 4K video, and passes through Sony's video picture processing.
- The collection lives on the TV, about 1.6 GB at quality 0.7, so the TV makes no museum downloads. Curation changes require re-encoding and pushing.
- The 1-pixel resolution test is a pushed still (`resolution-test.mp4`), because `screencap` only records the 1080p UI space.
- A firmware update could change the video plane or the 4K/2K switch. Re-check composition with `dumpsys SurfaceFlinger` after any firmware change.
