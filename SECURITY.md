# Security Policy

## Scope

DroidScrcpy connects directly to Android Debug Bridge (`adbd`) over LAN or a user-managed private overlay network (such as Tailscale). Because ADB grants `shell` (UID 2000) privileges on the target device:

- **Only connect to devices you own or have explicit permission to control.**
- **Never expose ADB ports (5555 or Wireless Debugging TLS ports) directly to the public internet.** Use a private LAN or encrypted VPN/Tailscale.
- Turn off **Wireless Debugging** on target devices when remote access is no longer needed.

## Key Storage

DroidScrcpy generates an RSA-2048 ADB keypair and self-signed X.509 certificate locally inside the app's private data directory (`filesDir/adb_key.pk8` and `filesDir/adb_cert.der`). No keys, telemetry, or screen data are ever sent to any third-party server.

## Reporting a Vulnerability

If you discover a security issue in DroidScrcpy, please **do not** open a public issue with exploit details. Instead, use **GitHub Private Vulnerability Reporting** under the repository's *Security* tab (or contact the maintainer via GitHub profile).
