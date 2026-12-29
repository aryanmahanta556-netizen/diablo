# DIABLO — Native Android AI Assistant

Native Kotlin + Jetpack Compose + Material 3 personal AI companion with a deep-navy Jarvis-style interface, animated central core, live audio waveform, encrypted on-device storage, Gemini streaming chat with function calling, document studio (PDF & DOCX), image studio, home-screen widget, Quick Settings tile, and optional central backend integration.

## Security & Architecture
- **Primary AI Provider**: Gemini via **Firebase AI Logic** (`gemini-4-hydrogen` with `ThinkingLevel.LOW` and automatic transient failover to `gemini-3.5-flash-lite`), secured via **Firebase App Check**. Zero API keys are embedded in the APK.
- **Secondary AI Provider (NVIDIA NIM)**: Routed strictly through your authenticated central DIABLO backend (`CENTRAL_BACKEND_NVIDIA`) so `NVIDIA_API_KEY` stays server-side and can never be extracted from the APK.
- **Image AI Editing**: `gemini-nano-banana-2.1` via Firebase AI Logic (requires Firebase Blaze billing on the linked project).
- **Local Encryption**: All conversation titles, messages, memories, document drafts, personal profile fields, and backend session tokens are encrypted using hardware-backed **Android Keystore AES-256-GCM** (`allowBackup="false"`).
- **Memory Privacy Boundary**: Only `Personal` memories with **Sync enabled** are included in cloud AI prompts. `Business`, `Client`, and local-only memories stay strictly on-device.
- **Biometric Lock**: Starts in a `CHECKING` gate before rendering chats (preventing flash-before-lock), supports `BiometricPrompt` with `BIOMETRIC_STRONG` + `DEVICE_CREDENTIAL` fallback and configurable auto-lock timeout.
- **Lifecycle**: ViewModels are retained via `by viewModels { factory }` across screen rotations so active streams are never killed.

## Central Backend Endpoints Expected
Set these **server-side** environment variables on your backend (never in the APK):
- `GEMINI_API_KEY`
- `NVIDIA_API_KEY`
- `NVIDIA_BASE_URL=https://integrate.api.nvidia.com/v1`

Endpoints:
- `GET /health` — connection test
- `GET /v1/models` — fetch verified model IDs
- `POST /v1/device/register` — register Android device ID & name
- `POST /v1/chat/completions` — OpenAI-compatible streaming SSE or JSON proxy (`system`/`user`/`assistant` roles, `provider`: `"gemini"` | `"nvidia"`)
- `POST /v1/memory/sync` — sync only user-authorized memory entries

## Building Outside AI Studio
AI Studio generates `debug.keystore` dynamically at build time (it is excluded from ZIP exports). To build locally in Android Studio or CLI:
1. Create a local `debug.keystore` in the project root matching `signingConfigs.debugConfig` in `app/build.gradle.kts`:
   ```bash
   keytool -genkeypair -v -keystore debug.keystore \
     -storepass android -alias androiddebugkey -keypass android \
     -keyalg RSA -keysize 2048 -validity 10000 \
     -dname "CN=Android Debug,O=Android,C=US"
   ```
   *(If you generate a new keystore locally and use Firebase App Check / Google services, register its SHA-1/SHA-256 fingerprints in your Firebase project settings.)*
2. If your export is missing `gradlew` / `gradle/wrapper/gradle-wrapper.jar`, open the project in Android Studio (which syncs Gradle automatically) or run `gradle wrapper` in the project root.
3. Run `./gradlew :app:assembleDebug`.

## Permissions & Voice Limitations
- `INTERNET`, `ACCESS_NETWORK_STATE`, `com.android.alarm.permission.SET_ALARM` (normal permissions)
- `RECORD_AUDIO` (runtime, requested only when tapping mic or launching via widget/tile)
- `POST_NOTIFICATIONS` (optional Android 13+)
- Zero-permission **Android Photo Picker** (`PickVisualMedia`) with EXIF rotation correction
- **Notification Listener** — opt-in via Android system Settings; notifications stay in volatile RAM only
- Continuous screen-off wake-word listening is restricted for third-party Android apps and is not faked; use the **Home-Screen Widget**, **Quick Settings Tile (`DIABLO Listen`)**, or in-app mic button instead.
