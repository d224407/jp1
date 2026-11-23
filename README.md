# Hoc Tieng Nhat (Neko)

Offline Japanese learning app for Android with a Vietnamese UI: kana, N5-N1 vocabulary, FSRS review, stroke order and pitch practice.

## Build

Run the **Android APK** workflow on GitHub and download the APK from the artifacts.
Local build: `gradle -p android assembleRelease` (JDK 17, Android SDK 35).

## Signing

Set these repository secrets: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.
Without them the APK is signed with the debug key.

## Layout

- `android/` - WebView wrapper (TTS, microphone, JSON backup)
- everything else - the bundled web app, copied into the APK assets by the `syncWeb` task

Pronunciation recognition downloads its model once, so it needs internet on first use.

## License

Code: MIT. Vocabulary data: CC BY-SA 4.0, KanjiVG strokes: CC BY-SA 3.0. See `data/NOTICE.md` and `data/SOURCES.md`.
