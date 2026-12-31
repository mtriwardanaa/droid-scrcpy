<div align="center">
  <img src="app/src/main/res/drawable-nodpi/ic_brand_logo.png" alt="DroidScrcpy Logo" width="112" />
  <h1>DroidScrcpy</h1>
  <p><strong>Remote control Android from Android</strong> using ADB &amp; <code>scrcpy-server v5.2</code> — over LAN Wi-Fi or Tailscale.</p>

  <p>
    <a href="https://github.com/mtriwardanaa/droid-scrcpy/actions/workflows/build.yml"><img src="https://github.com/mtriwardanaa/droid-scrcpy/actions/workflows/build.yml/badge.svg" alt="Android CI" /></a>
    <a href="https://github.com/mtriwardanaa/droid-scrcpy/releases"><img src="https://img.shields.io/github/v/release/mtriwardanaa/droid-scrcpy" alt="Latest Release" /></a>
    <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-blue.svg" alt="License: GPL-3.0" /></a>
    <img src="https://img.shields.io/badge/Android-7.0%2B%20(API%2024%2B)-34D399" alt="Android 7.0+" />
  </p>

  <p><a href="#bahasa-indonesia">Baca dalam Bahasa Indonesia</a></p>
</div>

---

## Features

- **Zero app required on the target phone** — just enable *Developer Options → Wireless Debugging*.
- **Built-in ADB pairing & client** — supports Android 11+ Wireless Debugging (TLS 1.3 + SPAKE2 6-digit pairing) and legacy `adb tcpip 5555`.
- **2-step onboarding wizard** — guided *Pair → Connect* flow for new phones, plus direct edit/connect for already-paired devices and delete confirmation.
- **LAN mDNS auto-scan** — detects nearby Wireless Debugging devices on the same Wi-Fi network (`MulticastLock`, API 34+ `ServiceInfoCallback`, 12s auto-stop with VPN/Wi-Fi diagnostics).
- **Hardware-decoded video (`H.264` / `H.265`)** — low-latency `MediaCodec` decoding straight to `SurfaceView`, with automatic HEVC → H.264 fallback.
- **Floating right-side dock & Tools panel** — slim thumb-friendly dock (`Back`, `Home`, `Recents`, `Keyboard`, `Tools`, collapse handle) with a labeled 2-column Tools drawer.
- **Full multi-touch & hardware keys** — tap, swipe, multi-touch, Volume +/-, Notifications, Rotate, and Power.
- **Stealth screen-off mode** — automatically turns off the target's physical panel (`POWER_MODE_OFF` + `keep_active=true`) while keeping remote control active, with optional auto-lock on exit.
- **Live keyboard & 2-way clipboard sync** — pop up the controller's soft keyboard to type ASCII or Unicode text, send Backspace/Enter, paste/copy clipboard, plus optional `clipboard_autosync`.
- **Optional audio forwarding (default OFF)** — AAC 48 kHz stereo audio playback with quick Mute/Unmute.
- **Virtual Display (`--new-display`)** — separate virtual screen on **Android 13+ (API 33+)**; automatically falls back to the main display on Android 12 and older with a clear notice.
- **Quick App Launcher** — lists target apps via `scrcpy-server` (`list_apps=true`) with instant `pm list packages` fallback, search, and user/system filter.
- **File push & APK installer** — push files to `/sdcard/Download` (with media scan) or install `.apk` files directly via `pm install -r`.
- **Screenshots, PiP, live stats & per-device profiles** — save screenshots to `Pictures/DroidScrcpy`, Picture-in-Picture mode, toggleable FPS/bitrate overlay, and custom stream profiles per device.

> **Disclaimer:** Use DroidScrcpy only on devices you own or have explicit permission to control. Never expose ADB ports directly to the public internet — use a trusted local Wi-Fi network or an encrypted private network such as [Tailscale](https://tailscale.com/).

## Quick Start

1. Download the latest APK from [Releases](https://github.com/mtriwardanaa/droid-scrcpy/releases) and install it on your **controller** phone.
2. On the **target** phone, open **Settings → Developer Options → Wireless Debugging** and turn it **ON**.
3. Open **DroidScrcpy** and tap **`+`**:
   - For a new phone (Android 11+), stay on the **HP baru (Pair dulu)** tab, tap *Pair device with pairing code* on the target phone, enter **IP**, **Pairing Port**, and the **6-digit code**, then tap **Pasangkan**.
   - On step 2, enter the **main Wireless Debugging port** shown on the target's main Wireless Debugging screen (different from the pairing port), then tap **Simpan & hubungkan**.
4. For remote access across networks, install Tailscale on both phones and use the target phone's `100.x.x.x` Tailscale IP.

## Known Limitations

- **Virtual Display on Android 12 and below:** `scrcpy-server` only enables `ALWAYS_UNLOCKED` / `TRUSTED` virtual display flags on Android 13+ (API 33+). DroidScrcpy automatically switches to the main display on older targets.
- **mDNS over VPN:** LAN auto-scan broadcasts do not traverse VPN/Tailscale tunnels — enter the target's `100.x.x.x` IP manually when connecting remotely.
- **Dynamic ports:** Android 11+ randomizes the Wireless Debugging port after toggling or rebooting. Tap the **Edit** icon on a saved device to update the port (or use LAN Radar auto-scan on Wi-Fi).
- **Screen-off mode vs. Lockscreen:** `POWER_MODE_OFF` turns off the physical display panel to save battery and prevent burn-in; it does not lock Android while the session is active. Enable *Kunci layar target saat selesai* to lock automatically when disconnecting.

## Building from Source

Requirements: **JDK 17** and **Android SDK 35** (`minSdk 24`, `targetSdk 35`).

```bash
git clone https://github.com/mtriwardanaa/droid-scrcpy.git
cd droid-scrcpy
./gradlew assembleDebug
```

On Windows PowerShell:

```powershell
.\gradlew.bat assembleDebug
```

Output APK: `app/build/outputs/apk/debug/app-debug.apk`.

## Architecture

| Component | Purpose |
| :--- | :--- |
| `DroidAdbManager.kt` | Embedded ADB client (`libadb-android`), persistent RSA-2048 identity, TLS/SPAKE2 pairing, `shellExec`, and `sync:` file push |
| `LanAdbScanner.kt` | mDNS/DNS-SD discovery (`NsdManager` + `MulticastLock`, API 34+ `ServiceInfoCallback`) |
| `ScrcpyProtocol.kt` | Binary encoder/builder matching `scrcpy-server v5.2` |
| `ScrcpyClient.kt` | Session orchestration, H.264/H.265 `MediaCodec` video decoder, optional AAC audio decoder, control reader, stats, app list & APK install |
| `DevicesScreen.kt` | Saved devices list, mDNS results, 2-step Pair → Connect wizard, global & per-device settings |
| `RemoteActivity.kt` | Full-screen `SurfaceView` renderer, multi-touch injection, floating side dock, tools drawer, live keyboard bar, PiP & screenshot |

## Contributing & Security

- Contributions are welcome — see [CONTRIBUTING.md](CONTRIBUTING.md).
- For security practices and vulnerability reporting, see [SECURITY.md](SECURITY.md).

## License & Attributions

Licensed under the **GNU General Public License v3.0 or later (`GPL-3.0-or-later`)**. See [LICENSE](LICENSE) and [NOTICE](NOTICE) for full third-party credits:

- [`Genymobile/scrcpy`](https://github.com/Genymobile/scrcpy) (`scrcpy-server v5.2` — Apache-2.0)
- [`MuntashirAkon/libadb-android`](https://github.com/MuntashirAkon/libadb-android) (GPL-3.0-or-later / Apache-2.0)
- [`MuntashirAkon/sun-security-android`](https://github.com/MuntashirAkon/sun-security-android) (GPL-2.0 with Classpath Exception)
- [`google/conscrypt`](https://github.com/google/conscrypt) (Apache-2.0)

---

## Bahasa Indonesia

**DroidScrcpy** adalah aplikasi remote **Android → Android** berbasis **ADB + `scrcpy-server v5.2`** untuk jaringan Wi-Fi lokal maupun jarak jauh lewat **Tailscale** — tanpa perlu install APK di HP target.

### Ringkasan Cara Pakai
1. Download & install APK terbaru dari halaman [Releases](https://github.com/mtriwardanaa/droid-scrcpy/releases) di **HP Controller**.
2. Di **HP Target**, aktifkan **Opsi Pengembang → Wireless Debugging → ON**.
3. Buka **DroidScrcpy** → ketuk **`+`**:
   - **HP baru:** pilih tab **HP baru (Pair dulu)**, masukkan IP, Port Pairing, dan kode 6 digit → **Pasangkan**, lalu lanjut masukkan Port utama Wireless Debugging → **Simpan & hubungkan**.
   - **Wi-Fi lokal:** tekan ikon **Radar** di kanan atas untuk mencari HP target secara otomatis.
   - **Beda jaringan (Tailscale):** aktifkan Tailscale di kedua HP lalu gunakan IP `100.x.x.x` HP target.

### Fitur Utama
- Streaming `H.264` / `H.265` *low-latency* + overlay FPS/bitrate.
- **Floating side dock** di sisi kanan + panel alat berlabel (Aplikasi, Kirim file / install APK, Screenshot, Volume +/-, Layar mati, Putar, PiP, Notifikasi, Power).
- **Live Keyboard** & **Clipboard Sync 2 arah**.
- **Mode Layar Mati Otomatis** (`POWER_MODE_OFF` + opsi kunci saat selesai).
- **Audio Forwarding AAC** (opsional di Pengaturan, default OFF).
- **Profil khusus per perangkat** & konfirmasi hapus perangkat.

### Peringatan
Gunakan hanya pada perangkat milik sendiri atau dengan izin pemilik. Jangan membuka port ADB langsung ke internet publik.
