# REMESH Android Assistant 2.0

Native Android voice assistant prototype focused on hands-free app launching.

## Implemented in 2.0
- Microphone foreground service with ongoing notification and Stop action.
- Repeated speech-recognition sessions while the service remains active.
- Wake phrase matching for "Remesh ettoy" and variants, plus "Hey Remesh".
- A 9-second follow-up command window after the wake phrase.
- Launcher-app discovery through Android package visibility queries; no broad QUERY_ALL_PACKAGES permission.
- Voice launching for installed launcher apps by app label, plus Spotify, Google Play, YouTube, Chrome and Settings.
- Spoken responses through Android TextToSpeech.
- Android 14+ language-detection hints for en-IN and ml-IN where supported by the speech provider.
- GitHub Actions APK builds on every branch push and pull requests to main.

## Build and install
GitHub Actions → Build REMESH APK → select the branch run → Artifacts → REMESH-2.0-debug-apk. Extract the ZIP and install app-debug.apk.

## First-run setup
1. Install and open REMESH.
2. Grant microphone permission and allow notifications.
3. Tap START HANDS-FREE MODE while the app is visible. Android requires a visible user-initiated start for microphone foreground services.
4. Keep the persistent REMESH notification active. In ColorOS, set REMESH battery use to Unrestricted / allow background activity if available.
5. Test "Remesh ettoy, open YouTube" and "Remesh ettoy" followed by a second command.

## Important platform limitations
- This is not a privileged/system assistant or DSP hotword implementation. A normal third-party app cannot guarantee wake-word detection after force-stop, reboot, or OEM process termination.
- SpeechRecognizer depends on the installed recognition provider; network access may be required and language-detection hints are provider-dependent.
- Screen-off microphone capture can work while the foreground service remains alive, but ColorOS battery management may terminate it. User battery settings matter.
- Android restricts background activity launches. Launching is attempted from the service; if blocked, REMESH posts a tap-to-open notification. Unlocked-screen operation is more reliable.
- Spotify is opened; playback control, arbitrary cross-app UI tapping, calls, messaging and unrestricted phone control are not implemented.
- Malayalam recognition and TTS depend on installed speech services and language packs. The app requests Malayalam output and bilingual recognition hints but cannot force provider support.
- Debug APK is not a Play Store release. A production release requires managed signing, privacy disclosures, QA and device testing.

## Security
The microphone is used only after the user explicitly starts the foreground voice service. Stop from the persistent notification or app.
