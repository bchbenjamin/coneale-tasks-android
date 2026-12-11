# Coneale Tasks for Android

Native companion to the self-hosted [Coneale Tasks](https://tasks.coneale.bchbenjamin.in/) workspace.

## Install and connect

Download the APK from [Releases](https://github.com/bchbenjamin/coneale-tasks-android/releases). Open Coneale Tasks, then paste the pairing configuration from your web workspace under Settings → Connected AI assistants → Android devices. The manual HTTPS workspace URL and device key option is also available. Keep the device key private.

## Workspace features

- Inbox, My Day, Important, Planned, AI review and Completed views.
- Create, edit, delete and complete tasks; manage labels, priority, notes and subtasks.
- Inspect linked message evidence, mute or unmute the originating conversation directly, and review AI-proposed completions. Muting applies to Coneale Tasks processing, not notifications in the originating messaging app.
- Refresh tasks and request message synchronization on the server.
- Set one-time and recurring reminders independently of task recurrence.
- Enable Android notifications and optionally precise alarms. Background delivery depends on connectivity, battery policies and the server version.

The Android client uses the existing workspace and its AI configuration. It does not require a second AI API key. See the [documentation](https://tasks.coneale.bchbenjamin.in/docs/#android) for setup and compatibility.

## Build

`./gradlew :app:assembleDebug` or `./gradlew :app:assembleRelease`. Preview builds may be signed with a debug certificate; upgrading across different certificates requires a clean installation.

## License and upstream attribution

This project is derived from [VerveDo](https://github.com/Super12138/VerveDo), by Super12138 and contributors, and retains its GPL-3.0-only license. See [LICENSE](LICENSE) and repository history. The Android application ID and namespace are com.coneale.tasks. Preview 6 and later install separately from earlier previews; pair the new app with the same workspace. Existing server-side tasks, labels, reminders and AI configuration are retained. The Coneale workspace is the only launcher activity.
