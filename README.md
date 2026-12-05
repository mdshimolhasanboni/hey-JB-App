# Hey JB — Personal AI Voice Assistant

Native Android AI voice assistant built with **Kotlin**, **Jetpack Compose**, **Material 3**, **Room**, **DataStore**, **Android Keystore**, **CameraX**, **SpeechRecognizer**, and **TextToSpeech** supporting **Bengali (বাংলা)**, **English**, and **Bangla-English mixed** conversations.

## Features Implemented
- **Strict Two-Mode System (`INACTIVE` vs `ACTIVE`)**: Starts inactive by default; normal listening and the floating bubble remain off until a wake phrase or manual activation occurs, and stop immediately upon deactivation commands (`JB, তোমার কাজ শেষ`, `এখন ঘুমাও`, `That's enough`, `Go to sleep`, `Stop listening`, etc.).
- **Customizable Wake-Up Commands**: Pre-seeded with all 9 default Bengali & English wake phrases and individual spoken replies, plus add/edit/delete custom phrases, enable/disable toggles, and reply TTS testing.
- **Multi-AI Provider Integration**: Supports **Google Gemini**, **OpenAI ChatGPT**, **DeepSeek**, and **Custom OpenAI-Compatible APIs** with Android Keystore AES-256-GCM encrypted key storage, masked keys, model selection, and live connection testing.
- **Voice Input & Female-Preferring TTS**: `SpeechRecognizer` (`bn-BD` / `en-US`) + `TextToSpeech` prioritizing installed female Bengali/English voices with speed/pitch sliders, pause/resume/stop, and installed voice selection.
- **Floating Status Bubble**: Draggable visual-only overlay (`FLAG_NOT_FOCUSABLE`) shown strictly in `ACTIVE` mode when enabled and `SYSTEM_ALERT_WINDOW` is granted.
- **Voice-Only Assistant Dashboard**: Pure hands-free voice UX with animated AI orb, live waveform, spoken response card, and zero chat clutter.
- **Device Controls**: Installed app launcher, permission-gated contact search, confirmation-gated WhatsApp/Messenger preparation, CameraX photo/video screen, Android Photo Picker gallery analysis, and system settings shortcuts.

## API Key Configuration
1. Open **Hey JB** → **Settings** → **AI Providers**.
2. Tap **Add Key** for Google Gemini, OpenAI ChatGPT, DeepSeek, or Custom OpenAI-compatible API.
3. Keys are encrypted on-device with `AndroidKeyStore` (`AES/GCM/NoPadding`) and never stored or shown in plain text.

## Build Instructions
```bash
./gradlew assembleDebug
./gradlew testDebugUnitTest
```
Output APK location: `app/build/outputs/apk/debug/`
