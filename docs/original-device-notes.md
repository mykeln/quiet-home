# Quiet Home for the Sony BRAVIA

Native Java Android TV launcher for this BRAVIA 4K VH2 (Android 10 / API 29).


## Fresh clone

This repository contains source code and artwork catalog metadata. Device credentials, personal configuration, screenshots, restore backups, downloaded artwork, SDKs, and build outputs stay local. The historical device-verification notes below describe the original installation; their referenced local files are not shipped in Git.

1. Create a Python virtual environment and install `requirements.txt`.
2. Copy `preferences.example.json` to `preferences.json` and enter your TV IP.
3. Copy `launcher/config.example.json` to `launcher/app/src/main/assets/config.json` and set your solar coordinates/time zone.
4. Install JDK 17, Gradle 8.9, and Android SDK 35/build-tools 35.0.0. Set `launcher/local.properties` with `sdk.dir=/your/android-sdk`. The convenience build/install script uses the original local `.tools` layout; alternatively run `gradle -p launcher assembleDebug` with JDK 17.
5. Run `python scripts/fetch_art_sources.py` to retrieve and hash-check catalog originals, then `python scripts/build_art_catalog.py` to prepare bundled images. This downloads several GB; museum URLs may change or become unavailable.
6. For device installation, generate a fresh ADB key at `.adbkeys/adbkey` using `adb_shell.auth.keygen.keygen`, enable network debugging on your TV, then run `python scripts/install.py` and accept its debugging prompt.

Keep your own original package/display backups before changing any system settings. The restore scripts depend on the original local backup directory and are not a generic factory-reset mechanism.

Artwork remains subject to its per-work rights labels; publishing this source code grants no rights to third-party images. No project-wide software license has been selected yet.

## Current work

The original device state is in `backups/20261017-173022/`: full package inventory, enabled and disabled packages, system properties, system/secure/global settings, package details, TV inputs, original Home component, and a screenshot. This is a configuration backup, not a backup of streaming-app credentials or private app data.

`package-audit.csv` contains every original package, its classification, and its disposition. Unverified hardware and system services are preserved. No system package is uninstalled. The exact reversible change journal is `backups/20261017-173022/disabled-by-us.json`.

Screenshots pulled directly from the TV are in `screenshots/`. Quiet Home now opens directly into full-screen, cropped artwork. The original dock/clock design is archived in `launcher/legacy/MainActivity.java`; its last APK is `.tools/quiet-home-dock-backup.apk`.

The Google TV launcher and setup wizard remain disabled to prevent higher-priority HOME interception, alongside the seven previously disabled telemetry/promotional packages. Their changes are reversible through the journal. Streaming apps, casting, voice, updates, and external-device controls have not been changed for this artwork-only revision. Plex installation is no longer required for this use case.

The artwork, OK-button controls, input list, and Home return have been screenshot-verified. HDMI 1 selection is confirmed by the TV input session; HDMI video itself returns black/empty screenshots on this device. Before adding the wake handler, this TV resumed HDMI after standby. With the event-driven wake handler enabled, standby from HDMI 1 followed by wake automatically returned to artwork, confirmed by `screenshots/frame-auto-wake-verified.png` and the resumed activity. A full reboot also opened the artwork automatically (`screenshots/frame-after-reboot.png`), and the wake service restarted. Measured total app PSS after boot was about 39 MiB. Build, Android lint, and Python syntax checks passed.

## Restore

From Terminal:

```sh
cd quiet-home
./restore.sh
```

This restores the pre-4K display size/density, stops Quiet Home’s wake handler, resets its display-over-other-apps permission, re-enables each package recorded in the change journal, and restores the original Google TV Home component. Packages that were already disabled before this task are not enabled. It then sends Home and saves `screenshots/restored-home.png`. It does not factory-reset the TV or erase app data. Quiet Home remains installed so you can return to it later.

Re-enable any one app:

```sh
.venv/bin/python scripts/tv.py shell 'pm enable --user 0 com.sony.dtv.promos'
.venv/bin/python scripts/tv.py key KEYCODE_HOME --screenshot screenshots/re-enabled.png
```

Replace the package ID with the one in `package-audit.csv`. Run **one `pm` command per shell call**. If you deliberately disable a package again, `scripts/change_package.py PACKAGE` journals it first and takes a Home screenshot afterward.

## Build and install

```sh
./build-and-install.sh
```

The local toolchain is JDK 17, Gradle 8.9, Android Gradle Plugin 8.7.3, SDK 35/build-tools 35.0.0, and AndroidX RecyclerView 1.3.2. The app's **minSdk is 29 and targetSdk is 31**, matching the TV's Android 12 runtime. Android 12's Play Protect blocks a fresh sideload of the earlier API 29 build as "built for an older version of Android". Build dependencies download on the Mac; the launcher uses INTERNET permission to fetch museum images on demand.

The script builds a debug APK, transfers it using base64 shell chunks decoded one at a time (the TV can't decode a whole APK within one ADB read timeout), verifies MD5, installs it with `pm install -r`, grants its wake-handler permission, launches it, sends a D-pad key, and saves `screenshots/launcher-installed.png`. Inspect that screenshot after each build. It deliberately does not change the default Home or disable the stock launcher during ordinary updates.

The build output is `launcher/app/build/outputs/apk/debug/app-debug.apk`. Keep the same Mac debug signing key when updating; a different key requires a signing migration or removing this custom app first.

After verifying the launcher, set Home with:

```sh
.venv/bin/python scripts/tv.py shell 'cmd package set-home-activity --user 0 org.myke.tv/.MainActivity'
.venv/bin/python scripts/tv.py key KEYCODE_HOME --screenshot screenshots/default-home.png
```

The Home conflict is resolved by disabling both competing packages, with each command in a separate ADB call:

```sh
.venv/bin/python scripts/change_package.py com.google.android.tungsten.setupwraith
.venv/bin/python scripts/change_package.py com.google.android.apps.tv.launcherx
.venv/bin/python scripts/tv.py shell 'cmd package set-home-activity --user 0 org.myke.tv/.MainActivity'
```

These changes are already applied and included in the restore journal. Google TV setup/sign-in screens are unavailable while its setup wizard is disabled. Re-enable `com.google.android.tungsten.setupwraith` if that setup flow is needed; it may intercept Home again until disabled. Android 10 permits shell changes to whole packages but rejects changes to individual components of non-test packages, which explains the earlier failed component-only attempt ([Android source](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/android10-release/services/core/java/com/android/server/pm/PackageManagerService.java)). Keep Sony settings, TV input framework, and fallback Home enabled.

This configures normal Home behavior; it is not kiosk mode and cannot guarantee survival of a factory reset or firmware changes. Update services were not disabled at first, and the TV installed Android 12 on its own. On 2026-11-28, `com.sony.dtv.systemupdate`, `com.sony.dtv.update`, and `com.sony.dtv.otaurlprovisioning` were disabled through the change journal; `./restore.sh` re-enables them. Apps, Settings, and HDMI inputs remain usable.

To preview the installed launcher without changing Home:

```sh
.venv/bin/python scripts/tv.py shell 'am start -n org.myke.tv/.MainActivity'
```

## Artwork and remote controls

- **Home:** return directly to the artwork.
- **OK / D-pad Center:** open controls including Inputs, Art brightness, Next painting, About this painting, and Settings.
- **Inputs:** select HDMI 1–4, AV, or Live TV through Android’s TV input framework.
- **Left / Right:** previous / next painting while artwork is visible; normal menu navigation while controls are open.
- **Back:** close the menu and leave the artwork visible.
- **Power:** normal TV standby; displaying artwork does not prevent you turning the TV off.

Edit `launcher/app/src/main/assets/config.json`, then run `./build-and-install.sh`:

- The active collection is `assets/art/catalog.json`; each entry has a stable ID, caption, HTTPS image URL, museum page, source dimensions, and rights status.
- `assets/art/monet.jpg` is the bundled startup/offline fallback.
- `frameMat`: keep `false` for the current full-screen crop. Catalog images are cropped to 16:9 during decoding; complete-image mats would require changing the decoder as well.
- `artworkCaption`: accessibility description; not displayed over the art.

The old `greeting`, `dock`, and `wallpaper` keys are retained for the archived launcher but are unused by the artwork-only Home. Its artwork is its wallpaper. There is no clock, dock, network polling, blur, or video. A single delayed callback changes the painting every 10 minutes while artwork is visible. Images use ARGB8888 colour and are decoded/cropped on a worker thread. A small foreground service receives screen-on broadcasts and returns to artwork once, 1.5 seconds after wake. It has no polling, network work, or wake lock. The display-over-other-apps permission allows this background launch under Android’s [background activity rules](https://developer.android.com/guide/components/activities/background-starts). The same service draws the transparent 4K framebuffer hold described under “4K display override”. The service starts at boot and when Home opens. HDMI-CEC settings remain unchanged.

The app keeps the screen awake while artwork is visible; this is not Samsung firmware or a low-power panel mode. Sony’s own power/energy settings still apply.

## Painting library and rotation

The active collection contains **878 distinct selected works**, including **43 works by nine of the ten requested artists**. Nicolas de Staël, Etel Adnan, Anna-Eva Bergman, Pierre Soulages, Richard Diebenkorn, Sean Scully, Per Kirkeby, Bosco Sodi, and Hiroshi Sugimoto are represented. No suitably sized Jay DeFeo source was accepted. Public-domain/open-access paintings, ink landscapes, drawings, prints, and a smaller set of landscape photographs supplement them: geometric compositions, coastal horizons, mountains, forests, architectural views, and geological textures. The fallbacks span a broader range of periods and styles than the ten modern artists.

The source collections are the National Gallery of Art, SMK (National Gallery of Denmark), Art Institute of Chicago, Cleveland Museum of Art, and the galleries/foundation/auction sources recorded per work. Actual modern artists retain their copyright labels; they are not relabeled public domain. Each fallback was selected from the museum's public-domain/open-access metadata.

`art-curation/selection.json` is the editable source of truth. Each entry retains its stable ID, artist, title, source page, HTTPS image URL, rights label, decoded pixel dimensions, SHA-256, optional artwork crop `[left, top, right, bottom]`, and whether it is bundled. **Every selected display image was downloaded and decoded locally**, and its 16:9 preview visually inspected. The audit originals are in `art-curation/images/`; `art-curation/report.json` records the counts and exclusions. These local originals are not all copied to the TV.

The catalog has **636 native 4K-capable crops**; every remaining usable crop is at least 1920×1080. The renderer still produces a 3840×2160 bitmap on this TV. Upscaling a smaller original does not add detail. Full-screen display crops the edges of non-widescreen works, as requested. No AI upscaling, generated paintings, or alternate crops are counted as additional artworks.

The build bundles 21 offline seed images. Other works download directly from their recorded museum URLs when selected, using the existing **256 MiB bounded cache** and a 32 MiB per-image limit. The Mac can be off. Internet access is needed for uncached works; unavailable images are skipped, or the current image is retained if no replacement loads. A bundled Monet remains the emergency startup fallback. Only the current decoded bitmap is displayed; the complete image library is never held in TV memory.

Rotation is **every 10 minutes**, with persistent no-repeat history across app restarts. At 878 works, one complete cycle is approximately **146.3 hours** of display time (6.1 continuous days). Left revisits the previous painting; Right moves forward in viewing history or selects an unseen work at its end. Deliberately revisiting with Left can repeat a work; automatic shuffle does not repeat a successfully displayed work until its cycle is exhausted.

To curate locally, remove entries from `art-curation/selection.json`, preserve stable IDs for retained works, and run `./build-and-install.sh`. To add a work, save the original as `art-curation/images/ID.jpg`, record its real dimensions, SHA-256 and source/rights metadata, and set `bundled: false` for an image hosted at a stable HTTPS URL. The filename extension can remain `.jpg` for a supported WebP original. Keep artwork bounds within 0–1 and at least a 1920×1080 usable area. `scripts/build_art_catalog.py` validates all local originals before generating the APK catalog; it copies only bundled entries into the APK.

The expansion audit lives in `.tools/expanded-art/`: cached museum metadata, validated-image records, rejected-image decisions, contact sheets, and source-fetch logs. `scripts/expand_art_selection.py` creates the candidate list from that metadata and the immutable 21-work seed backup. `scripts/validate_art_candidates.py` downloads and decodes candidates; `scripts/finalize_art_selection.py` promotes only images explicitly reviewed in the audit. Ordinary builds use the final selection and do not regenerate or change it from a live search.

The pre-expansion 21-work catalog and APK are saved in `backups/expanded-collection-before/`; the older 834-work catalog is in `backups/artist-curation-before/`. `restore.sh` restores stock Home and the original package/display state. `./scripts/test-art-history.sh` checks two complete 2,000-item cycles, restart persistence, failed-image exclusion, cycle-boundary duplicates, and previous/forward navigation.

Device validation for this expansion is recorded in `art-curation/device-verification.json` and `screenshots/expanded-collection/`. These are representative real-TV rendering/navigation checks, not a claim that every catalog entry was cycled on the TV.

## Artwork brightness

**OK → Art brightness → Night — pitch-black room** selects an extra-dark manual preset. It keeps the artwork window at the existing 4% minimum request and reduces artwork RGB values to approximately 25% using a black overlay. This is substantially darker than Very dim; it is not a measured percentage of panel light output. The menu remains readable, the choice persists after restart, and HDMI picture settings are unaffected. Choose Sunrise / sunset again to resume the automatic schedule. Other presets retain their existing levels. The previous build and brightness preferences are saved in `backups/night-mode-before/`.

**OK → Art brightness → Sunrise / sunset — 94904** is the automatic mode. The Android light sensor kept reporting 0 lux even with the room lights on, so it has been replaced by a local solar schedule. There are no sensor subscriptions or network requests.

Sunrise and sunset are calculated for Greenbrae/Kentfield (37.95, -122.55), using the [NOAA solar equations](https://gml.noaa.gov/grad/solcalc/solareqns.PDF). The America/Los_Angeles time zone handles daylight saving time. The TV clock must be correct. This schedule follows the sun; it cannot detect clouds, curtains, or room lights.

Daytime requests 12% window brightness; nighttime requests 20%, matching the manual “Brighter room” selection. Each change fades smoothly over 30 minutes, beginning 15 minutes before sunrise/sunset and ending 15 minutes after. Android clock broadcasts update the level once a minute only while artwork is visible. Resuming or waking applies the current level immediately. There are no polling timers or alarms.

The artwork itself also dims below the panel's backlight floor. The user-selected `darkRoomImageGain: 0.65` gives about 83% RGB values at the 20% nighttime request, matching the manual “Brighter room” selection (about 74% during the day). The configured 0.65 is the gain at the 4% hardware floor, not the current scheduled night gain. These are pixel values and Android brightness requests, not measured percentages of physical light output. The menu remains readable at the same window brightness.

Edit `launcher/app/src/main/assets/config.json`, then run `./build-and-install.sh`:

- `darkRoomImageGain`: nighttime pixel gain, currently `0.65` (smaller is darker).
- `solarSchedule.dayBrightness`: daytime window request, currently `0.12`.
- `solarSchedule.nightBrightness`: nighttime window request, currently `0.20`; requests below 0.04 cannot lower this TV's backlight further.
- `solarSchedule.latitude`, `longitude`, and `timezone`: location for the offline calculation.

Manual choices remain 5%, 8%, 12%, 20%, 40%, or the TV default. Choosing the sunrise/sunset row returns to the schedule. Mode and manual choices are saved on the TV.

The override is removed when Quiet Home pauses. This does not write global screen settings or Sony picture profiles and does not change HDMI contrast, colour, HDR, motion, or game settings. Physical reflections and matte finish cannot be changed in software; screenshots do not capture panel luminance.

The prior APK and configuration are in `backups/sun-schedule-before/`. The original picture baselines remain in `backups/frame-picture-before/`. `tests/SolarScheduleTest.java` checks seasonal dates, daylight saving, and smooth sunrise/sunset transitions independently of the Android UI. Build and lint passed. On-device screenshots verified the 12% manual preview, the automatic nighttime level (window 0.04, image gain 0.65), and Home return. Switching to HDMI stopped scheduling and removed the brightness override, restoring backlight 102 from 10. HDMI screenshot capture returned no image, a known device limitation. System/global settings remained unchanged. The actual sunrise/sunset transition has been calculation-tested, not observed across real dawn/dusk yet.

## ADB client

The Python client avoids the macOS stock-adb Local Network problem. Its virtual environment uses `requirements.txt`. RSA keys are private in `.adbkeys/`; do not share that directory or the settings backup.

```sh
.venv/bin/python scripts/tv.py shell 'getprop ro.product.model'
.venv/bin/python scripts/tv.py screenshot screenshots/manual.png
.venv/bin/python scripts/tv.py key KEYCODE_DPAD_DOWN --screenshot screenshots/down.png
```

Update `preferences.json` if the TV's IP changes. USB debugging must remain enabled and this computer's RSA key authorized for ADB restoration.

## Assets

Outfit is bundled under the SIL Open Font License; see `launcher/app/src/main/assets/fonts/OFL.txt` and [Google Fonts' source](https://github.com/google/fonts/tree/main/ofl/outfit).

Claude Monet, *Water Lilies* (1906), comes from the [Art Institute of Chicago](https://www.artic.edu/artworks/16568). Its API identifies the artwork as public domain; the CC0 metadata and image identifier are preserved in `assets/art/source.json`. The bundled fallback now uses a 3840-pixel source image. App banners come from the installed applications.

## 4K display override

**Superseded after the Android 12 firmware update (build `STT2.230505.001.S136`, June 2026).** That firmware caps the Android UI at 1920×1080: `wm size 3840x2160` is accepted but WindowManager keeps a 1920×1080 base size. The leftover density 640 then doubled every UI element, pushing Settings menus off-screen. Both overrides were reset on 2026-11-28. Quiet Home now renders artwork into a 3840×2160 `SurfaceView` buffer instead; SurfaceFlinger reported that layer at source crop and display frame `[0 0 3840 2160]`, composed into a 3840×2160 framebuffer, with the UI at 1920×1080.

The firmware's "[4K/2K UI Coexist]" logic enlarges the framebuffer to 4K while any 4K layer exists and shrinks it to 1080p when none remain. The shrink leaves `displaySpace content` at 1920×1080 on a 3840×2160 panel, so HDMI inputs and every app occupy the top-left quarter until the display is reconfigured. It reproduced on every art→HDMI and art→Settings transition. `ArtWakeService` now keeps a transparent 3840×2160 overlay (`PanelFramebufferHold`) attached, so the framebuffer never shrinks. With it, the mapping stayed `3840x2160` through art→HDMI→art→Settings→HDMI, standby/wake, and a full reboot (2026-11-28). To repair a stuck mapping by hand, run `wm size 1280x720` and then `wm size reset`. The history below describes the Android 10 setup.

The current global overrides are size `3840x2160` and density `640`. These affect Android app rendering and UI; they do not edit Sony picture profiles or HDMI source resolution. The original size, density, display service, window service, and SurfaceFlinger state are saved in `backups/4k-before/`.

To undo only the display override while retaining Quiet Home, run `./restore-display.sh`. It restores the exact saved overrides (both were absent on this TV), returns Home, and captures a screenshot. `./restore.sh` also includes this display restoration.

The APK installer does not automatically impose a display override; the artwork decoder adapts to either 1080p or 4K. To reapply the current display setup manually, run each command separately:

```sh
.venv/bin/python scripts/tv.py shell 'wm size 3840x2160'
.venv/bin/python scripts/tv.py shell 'wm density 640'
.venv/bin/python scripts/tv.py key KEYCODE_HOME --screenshot screenshots/4k-home.png
```

4K validation: artwork bitmap and app buffer both report 3840×2160; screenshots are also 3840×2160. Build and lint passed. Observed app PSS after loading the cached 4K painting was approximately 146 MiB, up from about 69 MiB in 1080p mode.

The 4K size and density overrides survived a full reboot, and Quiet Home automatically returned with its 3840×2160 bitmap. HDMI 1 selection stopped both art scheduling and rotation, removed the art brightness override, and restored Android backlight 102; Home returned to artwork. Screenshots: `4k-after-reboot.png`, `4k-native-input-menu.png`, `4k-hdmi-verified.png`, and `4k-final.png`. HDMI capture is not a reliable check of source video quality on this TV.
