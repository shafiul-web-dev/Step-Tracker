# Step Tracker (`TrackerApp`)

A minimal, lightweight Kotlin Android app that tracks your daily steps and distance in kilometers, includes a separate **Start/Stop Trip Counter**, and keeps a **7-day history** — built with **GitHub Actions** without Android Studio.

## Features
- **Automatic Daily Tracking:** Counts today's steps and distance (`km`) automatically using the device's hardware step counter (`Sensor.TYPE_STEP_COUNTER`), even when the screen is off in your pocket.
- **Trip Counter (Start / Stop):** Measure a specific walk separately without double-counting in your daily total. The last trip result stays saved until you start a new trip.
- **Last 7 Days History:** Automatically saves each day's total steps and distance when a new day starts.

## Build APK with GitHub Actions (No Android Studio Needed)
1. Push the contents of `E:\TrackerApp` to a GitHub repository (`main` branch).
2. Open the **Actions** tab on GitHub and wait for **Build Android APK** to finish (or trigger it manually via **Run workflow**).
3. Download **`TrackerApp-debug-apk`** from **Artifacts**, extract `app-debug.apk`, and install it on your Android phone.
