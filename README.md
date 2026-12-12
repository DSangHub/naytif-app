# naytif.app — Android Notification Interceptor MVP

Unified notification inbox that intercepts notifications via `NotificationListenerService`.

## Features (MVP)
- Intercepts incoming notifications (requires Notification Access permission)
- Lists them in a single inbox that is **saved on the phone**: it survives closing the app, Android killing it, and restarts
- Notifications **stay in the inbox after you swipe them away** in the status bar; they leave only when you delete them or their timer runs out
- User sets importance level (Low / Normal / High / Critical) — colored bar indicator
- Favorite (star) to protect from auto-delete
- 5-minute auto-delete timer, which **runs in the background** even with the app closed (as long as notification access is on)
- Each notification shows the **app's real name and icon** (e.g. Messages) instead of a package name
- **Tap a notification to open it** in the original app (e.g. the conversation); after naytif restarts, a tap opens the app itself
- Manual delete / dismiss (also clears it from the status bar if it's still there)
- Skips its own notifications, ongoing ones (music, downloads, system status) and bundle summaries
- Inbox is capped at 500 items; the oldest unstarred ones are dropped first

## How to build
1. Open the `naytif-app` folder in Android Studio (or use the Gradle wrapper below)
2. Sync Gradle
3. Run on a device or emulator (API 26+)
4. Grant **Notification access** when prompted (Settings → Apps → Special access → Notification access)

### Command line
```bash
./gradlew assembleDebug   # APK -> app/build/outputs/apk/debug/
./gradlew installDebug    # install on a connected device/emulator
```

Toolchain: Gradle 8.11.1 (wrapper), AGP 8.7.3, Kotlin 2.1.0, JDK 17, compile/target SDK 35.
Dependency versions live in `gradle/libs.versions.toml`.

## Ads of Interest (Newly Released Apps)
- Browse newly released apps by category (Productivity, Social, Finance, Health, Utilities, Games)
- Free exposure for all listed apps
- Developer profile view + Download button
- Only pay for downloads or paid placement (tracked locally in MVP)
- Opens Play Store link and increments download count

Button on main screen: **Newly Released Apps**

## Privacy note
This app can read notification content (messages, codes, etc.). Keep processing on-device. Disclose clearly in Play Store listing and privacy policy.

Package: `app.naytif`
