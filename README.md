# REMESH 3.0 — Malayalam voice assistant

REMESH is an Android foreground voice-assistant prototype with a configurable free-tier AI backend.

## What is implemented
- Persistent microphone foreground service with an ongoing notification and explicit Stop action.
- Wake phrase matching for “Remesh ettoy” and common recognition variants.
- Malayalam-first Android speech recognition request (`ml-IN`) with `en-IN` language detection hint on Android 14+.
- A short follow-up window after the wake phrase.
- Conversational requests sent to a Cloudflare Workers AI endpoint configured in the app.
- Malayalam-first response prompt and Android Malayalam TextToSpeech.
- Basic direct app launching for Spotify, YouTube, Play Store, Chrome and Settings.
- Conversation history retained in memory while the service is alive.

## Important limitations — read before installing
This is an **experimental prototype, not a production-ready Gemini replacement**.
- The current wake phrase detector uses Android SpeechRecognizer result sessions; it is not a dedicated always-on acoustic keyword-spotting engine. Recognition gaps, provider behaviour and Malayalam language support can affect detection.
- Android/ColorOS can stop microphone services under battery restrictions. The app cannot listen after force-stop, and Android restricts microphone foreground-service starts from the background.
- Malayalam recognition depends on the speech provider installed on the phone. The app requests `ml-IN`; this does not force a provider to support it.
- Malayalam speech output depends on a Malayalam voice installed in the phone's Text-to-Speech engine. The app reports when it is unavailable.
- AI responses use a free-tier hosted model. Free quotas and model availability can change; once quota is exhausted, AI replies stop until the quota resets.
- Network AI is text-based after Android speech recognition. It is not a full-duplex, low-latency audio model like Gemini Live.
- Only the listed app shortcuts are implemented. General phone control, music playback, messaging, calling and arbitrary app actions are not implemented.
- Do not use this prototype for emergency or safety-critical commands. No audio is intentionally saved by the app, but speech is processed by the Android recognition provider and text is sent to the configured AI endpoint.

## Configure the free AI backend

1. Create a Cloudflare account and open Workers & Pages.
2. Create a Worker named `remesh-malayalam-ai`.
3. In the Worker editor, paste `cloudflare-worker/src/index.js`.
4. Enable the Workers AI binding named `AI` for the Worker (the binding name must be exactly `AI`).
5. Use `cloudflare-worker/wrangler.toml` as the deployment configuration if deploying with Wrangler.
6. Deploy the Worker and copy its HTTPS `workers.dev` URL.
7. Install and open REMESH, paste the Worker URL into “Free AI endpoint”, and save it.

The backend currently calls `@cf/zai-org/glm-4.7-flash`. Check Cloudflare's model availability and free allocation in your account before deployment. Never put a Cloudflare API token inside the Android app or commit it to this repository.

## Install and first-run setup
1. Install the debug APK from the GitHub Actions artifact.
2. Open REMESH and grant microphone and notification permissions.
3. Configure and save the Cloudflare Worker URL.
4. Tap **START REMESH — BACKGROUND** while REMESH is visible.
5. Keep its ongoing notification active. In ColorOS, set battery use to Unrestricted / allow background activity if the option exists.
6. Test the wake phrase with the screen on first, then test screen-off operation.
7. Install a Malayalam voice in Android Text-to-Speech settings if the phone does not already have one.

## Build
GitHub Actions → Build REMESH APK → select the latest run on branch `remesh-2.0-handsfree` → Artifacts. Extract the ZIP and install `app-debug.apk`.

## Privacy and security
The microphone is used after the user explicitly starts the foreground service. Stop listening from the notification or app. Speech recognition is performed by the selected Android speech provider. Recognized text is sent to the Worker URL configured by the user. The Worker uses Cloudflare Workers AI. Review provider terms and privacy settings before using personal or sensitive conversations.
