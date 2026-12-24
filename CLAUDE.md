# AIDECast

Android app (Kotlin, Jetpack Compose, Media3). Package `com.aide.claudecast`.
It was called ClaudeCast until December 2026. The package, the key file, the saved-settings names and some class names keep the old name on purpose: changing the first three loses the user's data.

- Never change `app/claudecast.jks`: it is the fixed signing key, so every build installs over the last one. A different key forces an uninstall and loses the user's data.
- Builds come from GitHub Actions on every push; each one publishes a release `build-N` with `AIDECast.apk`.
- Privacy comes first: no Google services or SDKs, accounts, analytics or trackers. Prefer open, keyless sources.
- No buy links, no pirated streams, no mass recording of radio.
