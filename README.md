# FlipOS Native (Rust + Kotlin Jetpack Compose)

A ground-up native Android rebuild of **FlipOS** designed for the **Retroid Pocket Flip 2** (and Snapdragon Android handhelds), featuring:

- **Rust Native Systems Engine (`rust/flipos_core` via JNI + `cargo-ndk`)**: Live Linux kernel CPU load (`/proc/stat`), RAM usage (`/proc/meminfo`), per-cluster CPU frequencies, Adreno GPU load/clock, Snapdragon thermal zone temperatures, sysfs hardware probing/control (fan PWM, stick RGB LEDs, CPU/GPU clocks with optional root), high-speed native filesystem browsing, and shell execution.
- **Kotlin + Jetpack Compose UI**: Zero WebView overhead, hardware-accelerated Skia rendering, native `PackageManager` app & emulator icon caching, full hardware gamepad navigation (D-pad, analog sticks, triggers, bumpers, Xbox/Nintendo layout swap), SteamOS 3 Gaming Mode, and a full **SteamOS KDE Plasma Desktop Mode** with draggable multi-window apps (Dolphin File Manager, Konsole Terminal, System Monitor, App Launcher, Gamepad Tester, System Settings, and Return to Gaming Mode).
- **Android Home Launcher Support**: Can optionally be set as your default Home app on Android.

## Build Automatically via GitHub Actions

Push this repository to GitHub (`main` or `master`) and open the **Actions** tab to download `FlipOS-Native-RetroidFlip2.apk`.
