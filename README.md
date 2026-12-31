# NotiTime

NotiTime is a lightweight Android screen time awareness app built with Kotlin & Jetpack Compose. Instead of locking you out of apps, it simply keeps your daily usage visible in your notification shade, sends custom interval nudges, and visualizes every session on a live 24-hour dial.

## Features
- **Persistent notification:** Shows today's total screen time right in the shade, updated live via a foreground service.
- **Custom interval reminders:** Set any hour/minute interval (e.g., 30 min, 1 hr) to get periodic usage alerts.
- **24-hour chronograph dial:** Maps active phone sessions across the day with a live "now" marker and total, longest, and average session stats.
- **Session history & themes:** Browse today's logged sessions and switch between 6 animated gradient presets.
- **Auto-resume on boot:** Automatically restarts tracking after a device reboot if enabled.
- **Local & private:** Uses Android's `UsageStatsManager` directly on your device—no accounts, ads, or cloud tracking.

## Tech Stack
- **Language:** Kotlin
- **UI:** Jetpack Compose & Material 3
- **Background tracking:** Foreground Service (`specialUse`), `BroadcastReceiver` (`BOOT_COMPLETED`)
- **Data source:** Android `UsageStatsManager` & `SharedPreferences`

## Required Permissions
- **Usage Access** (`PACKAGE_USAGE_STATS`) — reads screen on/off and unlock events to calculate daily usage.
- **Notifications** (`POST_NOTIFICATIONS`) — displays the ongoing screen time bar and interval alerts (Android 13+).
- **Unrestricted Battery** (`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`) — recommended so OEMs (e.g., Samsung One UI) don't kill background tracking.

## Project Structure
```text
app/src/main/java/com/example/notitime/
├── MainActivity.kt       # Lifecycle, polling, and dashboard layout
├── ChronoDial.kt         # 24-hour chronograph watch dial UI
├── DashboardUi.kt        # Stat pills, inputs, banners, and menu sheet
├── ThemePresets.kt       # Gradient palettes, glass brushes, and mesh background
├── ScreenTimeService.kt  # Foreground service for live notification & alerts
├── UsageStatsHelper.kt   # UsageStatsManager parser, shared prefs, and formatters
└── BootReceiver.kt       # Restarts tracking after device reboot
