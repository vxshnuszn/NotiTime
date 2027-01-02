# NotiTime

A minimal Android screen time **awareness** app that keeps today's usage visible at a glance—without clutter, bloat, or constant app-checking.

## Features
- **Live Persistent Notification:** Silent foreground bar (`IMPORTANCE_LOW`) displaying today's total screen time and reminder count, with swipe-repost protection and auto-restart if cleared from Recents.
- **Custom Interval Alerts:** Set reminder intervals in hours and minutes with auto-save and a single toggle switch—no manual Start/Update buttons.
- **Real-Time Blurred Translucency:** GPU-accelerated frosted glass UI (`RenderEffect` on Android 12+) layered over 10 dynamic mesh background themes.
- **4 Switchable Display Styles:** Swap between **Classic Dial**, **Day Ribbon**, **Horizon Arc**, and **Hour Matrix** anytime from the Menu.
- **Daily Stats & Session History:** Tracks total time, longest session, filtered average session (ignoring `<1 min` glances), reminder count, and a scrollable session history sheet.

## Screenshots

| Classic Dial | Day Ribbon | Horizon Arc | Hour Matrix | History |
| :---: | :---: | :---: | :---: | :---: |
| ![Classic Dial](Screenshots/classic-dial.jpeg) | ![Day Ribbon](Screenshots/day-ribbon.jpeg) | ![Horizon Arc](Screenshots/horizon-arc.jpeg) | ![Hour Matrix](Screenshots/hour-matrix.jpeg) | ![History](Screenshots/history.jpeg) |

## Installation
1. Download `NotiTime-v1.0.0.apk` from the **Releases** page and install it on your Android device.
2. Grant **Usage Access** and **Notifications** permissions inside the app.
3. *(Recommended for Samsung One UI / aggressive battery savers)* Set **Settings → Apps → NotiTime → Battery → Unrestricted** so tracking stays active in the background.

## Tech Stack
- Kotlin & Jetpack Compose (Material 3)
- Android `UsageStatsManager` & Foreground Service (`specialUse`)
- `RenderEffect` backdrop blur (`API 31+`) with translucent fallback
