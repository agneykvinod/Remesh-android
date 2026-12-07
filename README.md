# REMESH Android Operator

A free native Android starter for voice-led phone actions.

## Current prototype
- Speech recognition while the app is open and voice mode is active.
- Spoken responses through Android TextToSpeech.
- Opens Spotify when installed; otherwise opens its Google Play listing.
- Opens Google Play, YouTube, Chrome and Android Settings.
- Finds a contact and opens the system dialler for the user to confirm a call.

## Build
GitHub Actions builds a debug APK on pushes to main and on manual workflow dispatch.
Open Actions → Build REMESH APK → select a run → download the REMESH-debug-apk artifact.

## Limitations
This is an initial safe prototype, not unrestricted phone automation:
- Wake-word detection is active only while the app is open and voice mode is running; it is not an always-on background wake-word service.
- The Android speech recognition provider may require network access.
- The app does not silently install apps or place calls.
- Accessibility-based cross-app automation, music playback control, cloud AI and durable local memory are not included yet.
