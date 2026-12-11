# Coneale Tasks for Android

Native Material 3 companion to the self-hosted [Coneale Tasks](https://tasks.coneale.bchbenjamin.in/) workspace. Android application ID: com.coneale.tasks.

## Install

Download the [current release](https://github.com/bchbenjamin/coneale-tasks-android/releases/latest), verify SHA256SUMS, and install. Pair using the configuration in web Settings → Connected AI assistants → Android devices. This includes the server URL and device key; no separate AI provider key is required. If you paste only a device key, the app switches to manual pairing and asks for the workspace HTTPS origin. Never share the device key; revoke it in web settings if exposed. Earlier application IDs or different signing certificates require a clean installation and pairing. Server-side data is unaffected.

## Features

- Native Material 3 components with system light/dark themes and Android 12+ Monet dynamic colours and Coneale branding.
- Inbox, My Day, Important, Planned, AI review and Completed; create, edit, search, complete and delete tasks.
- Labels, priorities, deadlines, descriptions, notes, subtasks, task recurrence and separate date/time recurring reminders.
- Original message evidence and per-conversation mute/unmute; shared server-side source policy.
- Periodic task refresh and manual Beeper sync; notifications with Android permission, precise alarm access and connectivity as applicable.
- Web administration link for provider settings, OAuth/MCP, task memory, accounts and updates.

See [documentation](https://tasks.coneale.bchbenjamin.in/docs/#android). AI assistants and the configured API share the same server; the mobile app is not a separate AI engine.

## Build and license

JDK 25, Android SDK and Gradle wrapper. Run ./gradlew :app:assembleRelease; instrumentation checks run with :app:connectedDebugAndroidTest. Release signing must use the owner's persistent release keystore for reliable upgrades; existing preview-signing fallback is not a production signing strategy.

Derived from [VerveDo](https://github.com/Super12138/VerveDo), by Super12138 and contributors. GPL-3.0-only; see LICENSE and repository history. The Coneale workspace is the sole launcher.

Release publication is gated on successful Android CI and emulator checks at the same revision. The release workflow verifies the APK checksum and promotes the artifact, then removes older preview release entries while preserving Git tags.

The workspace URL and device key are visible by default. The combined pairing configuration is optional. Android sends its numeric build code and checks the server compatibility policy. An incompatible server can require an update and a recommended version can display a dismissible notice. Servers without the compatibility endpoint remain supported. The update link opens the GitHub release page; APK installation remains user-controlled.

Preview 11 adds a dedicated native settings screen with notifications, test notification, precise alarm access, synchronization schedule, source filters, history range, shared task memory and label management. Notification permission is requested once after pairing (including existing paired devices). Denied permission can be changed through Android settings. The test notification checks local delivery only, not server reminder scheduling.
