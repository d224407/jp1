# Android wrapper

WebView app that bundles the PWA (`../index.html`, `core/`, `data/`, `audio/`, ...) and runs offline.

- Build: push to GitHub and run the **Android APK** workflow, or `gradle -p android assembleRelease`
- Needs JDK 17 and Android SDK 35; the web files are copied into assets by the `syncWeb` task
- Native bridges: Android TextToSpeech (ja-JP) for `speechSynthesis`, microphone permission, JSON backup saved to Downloads, file picker for import
- First use of pronunciation recognition downloads the model (needs internet once)
