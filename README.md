# Mist Upi Launcher

An open-source, ad-free, offline-first **UPI QR Scanner & Intent Launcher** for Android built with **Kotlin + Jetpack Compose**, **CameraX**, and **ML Kit Barcode Scanning**.

Repository: `https://github.com/arusss-15/MistUpiLauncher`

## Features
- Instant offline `upi://pay` QR code scanning (CameraX + bundled ML Kit)
- Dark OLED frosted-glass aesthetic with quick amount chips (`+₹50`, `+₹100`, `+₹500`) and optional note
- Direct handoff to **Google Pay**, **PhonePe**, **BHIM**, **Paytm**, or the Android system UPI chooser
- **Built-in GitHub Releases Auto-Updater**: Checks `arusss-15/MistUpiLauncher` releases on startup, downloads the new APK with a progress bar, and launches the Android installer directly.

## How to Push a New Update
1. Bump `versionCode` and `versionName` in `app/build.gradle.kts` (e.g., `1.0.1` or `1.1.0`).
2. Push to `main` so GitHub Actions builds `Mist-Upi-Launcher.apk` (or build locally).
3. Go to **Releases → Draft a new release** on GitHub.
4. Set the tag to match the new version (e.g., **`v1.0.1`** or **`v1.1.0`**), attach the `.apk` file, and publish.
5. Users on older versions will automatically see the **Update Available** dialog with a one-tap **Update Now** button.
