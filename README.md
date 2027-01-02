# NotiTime — Live Screen Time Tracker & Interval Reminder for Android

**NotiTime** is a minimal, local-first Android screen time awareness app that keeps your daily usage visible in a persistent notification, pings you at custom intervals, and tracks how you actually respond to each reminder — wrapped in a polished dark liquid-glass Jetpack Compose UI.

Unlike aggressive app blockers that lock you out, or built-in charts you forget to open, NotiTime stays quietly in your shade with passive, glanceable feedback and zero friction.

## Why NotiTime Is Different

| Feature | NotiTime | Built-in Digital Wellbeing | App Blockers |
| :--- | :--- | :--- | :--- |
| **Live notification bar total** | Persistent live counter via foreground service | Hidden inside Settings | Rarely included |
| **Interval reminders** | Custom hours/minutes & presets | App timers only | Hard cutoffs |
| **Reminder response stats** | Tracks how you respond after each alert | None | None |
| **Approach** | Passive awareness, no hard lockouts | Passive buried dashboards | Restrictive blocking |
| **Visual timeline & UI** | 24-hour glass dial, 4 styles, 10 dynamic mesh themes | Basic static charts | Plain utility UI |
| **Privacy & account** | On-device storage only — no account or cloud sync | Tied to ecosystem account | Often cloud/subscription |

## Features

* **Persistent Live Screen Time:** Foreground service keeps today's total screen time visible in your notification shade and automatically recovers if dismissed.
* **Custom Interval Reminders:** Pick preset intervals or enter exact hours and minutes. Tracks how many reminders fired today alongside **reminder response stats** so you can see whether alerts actually pull you away from your phone.
* **24-Hour Activity Timeline:** Maps merged phone sessions across a full 24-hour face with live clock motion, session counts, and an active-session indicator.
* **Pickup & Session Insights (`Today`):** Total pickups, longest session, average session length, and elapsed-day screen time ratio at a glance.
* **Daily Targets, Milestones & Streaks (`Trends`):** Set an optional daily usage target, receive morning milestone checks, view weekly trends, and browse past days locally.
* **Session History:** Scrollable chronological breakdown of today's merged sessions plus a past-day history dialog from `Settings` and `Trends`.
* **Guided Onboarding:** First-run setup flow for reminder interval, daily target, dial style, mesh theme, and required permissions.

## Polished Glass UI — Styles & Themes

Designed edge-to-edge for dark mode with animated translucent cards, liquid-glass segmented toggles, and a floating 4-tab navigation bar (**Home**, **Insights**, **History**, **Settings**).

* **4 switchable 24-hour display styles:**
  * `Hour Matrix` *(default)*
  * `Classic Dial`
  * `Day Ribbon`
  * `Horizon Arc`
* **10 dynamic mesh gradient themes** (`MeshPresets`, defaulting to `Oceanic Abyss`) with smooth color transitions across the entire UI.

## Permissions & Privacy

All usage history, preferences, and reminder logs stay strictly on your device — no account, no cloud sync, no ads.

* **Usage Access:** Required to read daily screen activity via Android `UsageStatsManager` and build timelines/insights.
* **Notifications** *(Android 13+ / API 33+)*: Required for the persistent live bar, interval reminders, and morning milestones.
* **Unrestricted Background Battery** *(recommended)*: Prevents aggressive OEM battery savers (such as Samsung One UI) from stopping background tracking.

## Tech Stack

* **Language:** Kotlin
* **UI:** Jetpack Compose, Material 3, Edge-to-Edge, `Animatable` & `AnimatedContent`, custom liquid-glass & mesh backgrounds
* **Tracking & Persistence:** Android Foreground Service (`ScreenTimeService`), `UsageStatsManager`, `SharedPreferences`, local daily history store
* **Concurrency & Time:** Kotlin Coroutines, background single-thread executor, `java.time`

## Build From Source

1. Clone this repository and open the folder in **Android Studio**.
2. Sync Gradle and let dependencies resolve.
3. Run the `app` configuration on an Android device or emulator.
4. Follow the onboarding flow to grant **Usage Access**, **Notifications** (Android 13+), and optionally **Unrestricted Battery**.

> **Note:** On devices with strict background limits (e.g., Samsung One UI), set battery usage for NotiTime to **Unrestricted** so the live notification and interval reminders stay reliable.
