# Contributing to DroidScrcpy

Thanks for helping improve DroidScrcpy!

## Development Setup

- **JDK:** 17
- **Android SDK:** Compile SDK 35, Build Tools 35.0.0 (`minSdk 24`)
- **Gradle:** Use the included Gradle Wrapper (`./gradlew` / `gradlew.bat`)

```bash
git clone https://github.com/mtriwardanaa/droid-scrcpy.git
cd droid-scrcpy
./gradlew assembleDebug
```

The built APK will be at `app/build/outputs/apk/debug/app-debug.apk`.

## Guidelines

1. **Keep changes focused:** one bugfix or feature per pull request.
2. **Test on real hardware when possible:** ADB wireless behavior, `MediaCodec`, and mDNS vary significantly across Android versions and OEM ROMs (MIUI/HyperOS, One UI, ColorOS, Pixel).
3. **Never commit secrets or personal data:** do not commit `local.properties`, keystores (`*.jks`, `*.keystore`), personal LAN/Tailscale IPs, or device serial numbers.
4. **License compatibility:** all contributions are licensed under **GPL-3.0-or-later** to match the repository's `LICENSE`.

## Reporting Issues

When opening a bug report, please include:
- Controller phone model & Android version
- Target phone model, Android version & ROM (e.g., MIUI 13 / Android 12)
- Connection type (LAN Wi-Fi, Tailscale, `adb tcpip 5555`, or Wireless Debugging TLS)
- Exact error message shown on screen (or crash dialog / `logcat` output)
