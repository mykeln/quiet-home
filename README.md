# Quiet Home

**Debloat your Sony BRAVIA and turn it into a Frame-style art TV.**

Quiet Home replaces the stock Google TV home screen with full-screen artwork. Turn on the TV and see a painting; use HDMI devices for movies, games, and everything else. No recommendation rows, promotional tiles, or subscription launcher.

This repository combines a small native Android TV launcher with Python ADB tools for inspecting your TV, reversibly disabling unwanted packages, installing the launcher, and restoring the original setup.

Built on a **65-inch Sony BRAVIA A80J running Android 10 / API 29** and updated for its **Android 12 / API 31** firmware. Other BRAVIA models may have different packages, input behavior, and display limits. This is a hands-on project, not a universal one-click debloater.

## What it does

- **Artwork as Home.** Full-screen art replaces the stock launcher and returns after boot or wake on the tested TV.
- **A large rotating collection.** The current catalog contains 878 works, with a new work every ten minutes and persistent shuffle history to avoid repeats within a cycle.
- **Native 4K artwork.** Each work is pre-encoded on the Mac as a 3840×2160 HEVC still and shown through the TV's hardware decoder on its video plane, even though the firmware caps Android's UI at 1920×1080. Of the current catalog, 636 works have a native 4K crop; the rest are upscaled from crops of at least 1080p.
- **Art-only brightness.** Manual presets, an extra-dark Night mode for a pitch-black room, and a local sunrise/sunset schedule. The app does not rewrite HDMI picture profiles.
- **Simple remote controls.** Left/Right navigate paintings; OK opens artwork controls, Inputs, and Settings.
- **A lightweight runtime.** One decoded still at a time, no blur or animation, and no network requests: the encoded collection (about 1.6 GB) lives on the TV, so the Mac does not need to remain on.
- **Reversible debloating.** Disable selected packages for the current user, record each change, and re-enable them later. System packages are not uninstalled.

The goal is the experience of art on the wall. Software cannot give a BRAVIA a matte coating or Samsung's panel hardware, and this project does not disable OLED protection features.

## The workflow

### 1. Connect to your TV

Enable developer options and ADB debugging on the TV. Network debugging availability varies by firmware; enabling USB debugging alone does not guarantee that TCP port 5555 is available. Find the TV's IP address and make sure network ADB is enabled before continuing.

On your computer:

```sh
git clone https://github.com/mykeln/quiet-home.git
cd quiet-home
python3 -m venv .venv
.venv/bin/python -m pip install -r requirements.txt
cp preferences.example.json preferences.json
```

Set `device.ip` in `preferences.json`, then generate your own ADB key:

```sh
mkdir -p .adbkeys
.venv/bin/python -c "from adb_shell.auth.keygen import keygen; keygen('.adbkeys/adbkey')"
.venv/bin/python scripts/tv.py shell 'getprop ro.product.model'
```

Accept **Allow USB debugging?** on the TV when the first connection prompts you. Despite the wording, this also authorizes the network client.

The scripts use Python's `adb-shell` client. On macOS this was useful when the stock `adb` binary reported “No route to host” despite an open port because of Local Network privacy restrictions. Large APK transfers use base64 shell chunks and verify their MD5 checksum.

### 2. Back up before debloating

Save your own device state before changing packages, Home, or display overrides. The original installation's backups are intentionally excluded from Git.

At minimum, save the output of each of these commands through `scripts/tv.py shell`:

| State | Android shell command |
| --- | --- |
| Installed packages | `pm list packages -f` |
| Disabled packages | `pm list packages -d` |
| Device properties | `getprop` |
| System settings | `settings list system` |
| Secure settings | `settings list secure` |
| Global settings | `settings list global` |
| Current Home | `cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME` |
| Display size | `wm size` |
| Display density | `wm density` |

For example:

```sh
mkdir -p backups/my-tv
.venv/bin/python scripts/tv.py shell 'pm list packages -d' > backups/my-tv/disabled-packages.txt
.venv/bin/python scripts/tv.py shell 'cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME' > backups/my-tv/default-home.txt
printf '[]\n' > backups/my-tv/disabled-by-us.json
printf 'backups/my-tv\n' > backups/latest.txt
.venv/bin/python scripts/tv.py screenshot screenshots/before.png
```

Save the remaining inventory/settings outputs in that same folder. Before experimenting with display overrides, save `wm size` and `wm density` as `backups/4k-before/size.txt` and `backups/4k-before/density.txt`; the display restore script reads those exact paths.

### 3. Disable only what you do not use

Review the installed packages by purpose: manufacturer telemetry, promotional/content services, duplicate background services, preloaded apps, and streaming apps. Package names and dependencies differ between Sony models, so this repository deliberately does not apply a blanket disable list.

Decide which streaming apps, voice assistant, Chromecast, Miracast, AirPlay, and update services you want to keep. Firmware updates can change display limits and install rules underneath Quiet Home; on the tested A80J, the update packages were `com.sony.dtv.systemupdate`, `com.sony.dtv.update`, and `com.sony.dtv.otaurlprovisioning`. Leave hardware services and packages you cannot identify enabled.

Once your backup and change journal exist, disable a reviewed package with:

```sh
.venv/bin/python scripts/change_package.py PACKAGE_NAME
```

This records the package in the journal, runs `pm disable-user --user 0`, sends Home, and saves a TV screenshot. Inspect the screenshot and verify the TV still works after each change. Run **one `pm` command per shell call**; chained commands proved unreliable on the tested TV.

To re-enable a package:

```sh
.venv/bin/python scripts/tv.py shell 'pm enable --user 0 PACKAGE_NAME'
```

### 4. Build and install Quiet Home

The build uses **JDK 17, Gradle 8.9, Android SDK 35, and build-tools 35.0.0**. Install those tools, set `JAVA_HOME`, and create `launcher/local.properties` containing `sdk.dir=/your/android-sdk`.

```sh
cp launcher/config.example.json launcher/app/src/main/assets/config.json
```

Edit the solar latitude, longitude, and time zone for your location. The current menu label still names the original ZIP code, 94904; the calculation uses the coordinates in your configuration.

Retrieve the artwork originals and prepare the catalog:

```sh
.venv/bin/python scripts/fetch_art_sources.py
.venv/bin/python scripts/build_art_catalog.py
swiftc -O scripts/encode_art_4k.swift -o .tools/encode_art_4k
.tools/encode_art_4k launcher/app/src/main/assets/art/catalog.json art-curation/images art-4k --pattern
.tools/encode_art_4k launcher/app/src/main/assets/art/catalog.json art-curation/images art-4k
gradle -p launcher assembleDebug
.venv/bin/python scripts/install.py
.venv/bin/python scripts/push_art_4k.py
```

`encode_art_4k` (macOS, AVFoundation) frames each work with its catalog crop and a centred 16:9 crop, scales it to 3840×2160, and writes a one-frame 10-bit HEVC file tagged BT.709 at quality 0.7 (41.8–49 dB PSNR on sampled works). It skips files that already exist. `push_art_4k.py` streams missing or changed stills to the TV over the LAN with `nc` and verifies them by size; it refuses to leave less than 300 MB free.

The artwork fetch downloads several GB and verifies each file against the catalog's SHA-256. A changed or unavailable museum URL requires review. Modern artwork retains its copyright labels; source availability does not grant redistribution rights. The repository includes a public-domain Monet and its 4K still (`assets/art/fallback-4k.mp4`), shown until the collection is pushed; it excludes the downloaded collection images and their encoded stills.

The installer updates the app, grants its display-over-other-apps permission for the wake behavior, launches it, sends Home, and saves `screenshots/launcher-installed.png`. Inspect that screenshot. The convenience `./build-and-install.sh` performs the catalog/build/install steps using the original machine's `.tools` paths; adjust those paths if using it elsewhere.

### 5. Make artwork your Home screen

After confirming the app works, select it as the default Home:

```sh
.venv/bin/python scripts/tv.py shell 'cmd package set-home-activity --user 0 org.myke.tv/.MainActivity'
.venv/bin/python scripts/tv.py key KEYCODE_HOME --screenshot screenshots/quiet-home.png
```

On the tested A80J, the stock launcher and setup wizard could reclaim Home. If that happens, identify the relevant packages on your TV and disable them through the journaled workflow **after** verifying Quiet Home can open. Do not copy launcher package names from another model without checking them.

A 4K panel can still run Android's app surface at 1080p. Quiet Home gets native 4K from the video plane instead of the graphics framebuffer; see [ADR 0001](docs/adr/0001-render-artwork-on-the-video-plane.md) for why 4K graphics layers are unusable on this firmware. Don't apply `wm size` or `wm density` overrides. On Android 12 BRAVIA firmware, the UI is capped at 1920×1080, so a leftover density override enlarges every menu past the screen edge. `./restore-display.sh` clears overrides saved from an earlier setup.

To check native resolution on your panel, show the test pattern and look closely: the top-left 1-pixel lines are only distinct at native 4K. Any remote key returns to artwork. Screenshots cannot verify this, because `screencap` records the 1080p UI space.

```sh
.venv/bin/python scripts/tv.py shell 'am start -n org.myke.tv/.MainActivity --ez resolutionTest true'
```

## Everyday use

| Remote action | Result |
| --- | --- |
| Home | Return to artwork |
| Left | Previous painting in viewing history |
| Right | Forward in history, or an unseen painting at its end |
| OK / D-pad Center | Open Quiet Home controls |
| Inputs | Choose an available TV input |

Under **OK → Art brightness**, choose a manual preset or **Sunrise / sunset**. **Night — pitch-black room** is much darker than Very dim and remembers your selection. Choose the solar option again to resume automatic scheduling.

Night mode uses a 4% window-brightness request and reduces artwork RGB values to approximately 25%; these are implementation values, not measured percentages of physical light output. The menu remains readable. The solar schedule follows the sun, not room lights: the tested TV's ambient sensor did not provide usable readings.

## Curate your artwork

Edit [`art-curation/selection.json`](art-curation/selection.json), then regenerate the catalog and rebuild. Keep stable IDs for retained works so viewing history remains meaningful.

The current selection combines 43 works by nine requested modern artists with public-domain/open-access abstraction, landscapes, horizons, architectural views, works on paper, and a smaller set of photographs. Source pages, image dimensions, hashes, crop bounds, and rights labels are recorded per entry. Full-screen presentation crops non-widescreen works.

At ten minutes per work, 878 works provide about **146 hours of display time per complete shuffle**. Deliberately revisiting with Left can repeat a work. Works whose stills have not been pushed to the TV are skipped.

The catalog-generation scripts preserve the original curation workflow, but some require local museum metadata and review files excluded from Git. For an ordinary build, use the checked-in selection and `fetch_art_sources.py`.

## Restore your TV

```sh
./restore.sh
```

This depends on **your local backup and change journal**. It stops Quiet Home, re-enables packages recorded by this project, restores the recorded Home component, restores saved display overrides when present, and captures a screenshot. It does not factory-reset the TV or uninstall Quiet Home. Packages disabled before your backup remain disabled.

`./restore-display.sh` restores only the saved Android size/density state. Neither script restores arbitrary Sony picture-menu changes.

## Project layout and verification

- `launcher/` — native Java Android TV app and example configuration.
- `scripts/` — ADB connection, package journaling, artwork preparation, installation, and restore tools.
- `tests/` — solar scheduling, persistent shuffle, and viewing-history tests.
- `art-curation/` — editable catalog metadata and selection report.
- [`docs/original-device-notes.md`](docs/original-device-notes.md) — detailed history and verification notes from the original A80J installation.

Run `./scripts/test-art-history.sh` for shuffle/navigation checks and `gradle -p launcher lintDebug` for Android lint. Device behavior should also be checked with remote input and screenshots from the actual TV.

ADB keys, personal configuration, device backups, screenshots, downloaded collection images, toolchains, and build outputs are ignored by Git. Keep your local backups separately; cloning this repository will not recreate your TV's original state.

No project-wide software license has been selected. Third-party fonts and artwork retain their own licenses and rights notices.
