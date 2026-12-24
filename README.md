# PocketAgent

An Android Kotlin + Jetpack Compose (Material 3) voice and device-control assistant with local Hugging Face `.gguf` model management, a draggable floating voice orb overlay, and an `AccessibilityService` action router.

## Engine Status (Transparent by Design)

PocketAgent ships with a clean `LocalInferenceEngine` interface and a safe fallback mode:

- **Works out of the box (`COMMAND FALLBACK` mode):**
  - Dark-mode Compose UI with animated pulsing voice orb, conversation stream, and bottom pill input bar
  - Continuous `SpeechRecognizer` Live Call foreground service with persistent notification (Mute / Stop)
  - Draggable, edge-snapping floating overlay orb when leaving the app during a Live Call
  - `AgentAccessibilityService` device actions: open installed apps by name, read visible screen text, tap elements by label, type into focused inputs (`ACTION_SET_TEXT`), swipe/scroll gestures, Home/Back/Recents, and open web searches/URLs
  - Model Manager: import local `.gguf` files via Storage Access Framework (`ACTION_OPEN_DOCUMENT`), download `.gguf` files from direct HTTPS Hugging Face URLs with progress tracking, and manage saved model metadata
- **Needs native `llama.cpp` hookup (`LIVE LOCAL LLM` mode):**
  - Real on-device LLM token generation requires bundling a compiled `libpocket_llama.so` native library built from `llama.cpp` into `app/src/main/jniLibs/arm64-v8a/libpocket_llama.so` plus importing a `.gguf` model in the **Models** tab.
  - Without `libpocket_llama.so`, the app never crashes—it honestly displays `COMMAND FALLBACK` in both the Home status pill and the Model Manager screen.

## Hooking Up Native `llama.cpp` (Optional)

Build `llama.cpp` for Android `arm64-v8a` with the NDK and export these three JNI symbols matching `LlamaCppNativeBridge.kt`:

```cpp
extern "C" JNIEXPORT jlong JNICALL
Java_com_pocketagent_app_engine_LlamaCppNativeBridge_nativeLoadModel(
    JNIEnv* env, jobject thiz, jstring modelPath, jint contextSize, jint threads);

extern "C" JNIEXPORT jstring JNICALL
Java_com_pocketagent_app_engine_LlamaCppNativeBridge_nativeGenerate(
    JNIEnv* env, jobject thiz, jlong handle, jstring prompt, jint maxTokens);

extern "C" JNIEXPORT void JNICALL
Java_com_pocketagent_app_engine_LlamaCppNativeBridge_nativeFreeModel(
    JNIEnv* env, jobject thiz, jlong handle);
```

Place the resulting `libpocket_llama.so` into `app/src/main/jniLibs/arm64-v8a/` and rebuild. On next launch, `LlamaCppNativeBridge.isNativeAvailable` automatically becomes `true` and selecting a `.gguf` model switches the status badge to `LIVE LOCAL LLM`.

## Built-In Device Commands

- `open <app name>` / `launch <app name>`
- `read screen` / `what's on my screen`
- `tap <label>` / `click <label>` / `press <label>`
- `type <text>`
- `swipe up` / `scroll down` / `swipe down` / `scroll up`
- `home` / `go home` / `back` / `recents`
- `search <query>` / `google <query>` / `open url https://...`

## Permissions After Installing

Open the **Permissions** tab inside PocketAgent to grant:

1. **Microphone** – required for Live Call voice recognition
2. **Display Over Other Apps** – required for the draggable floating voice orb outside the app
3. **Accessibility Service** – enable *PocketAgent Device Control* in Android Accessibility settings for screen reading, tapping, typing, swiping, and navigation
4. **Notifications** – displays the persistent Live Call notification with Mute / Stop actions (Android 13+)
5. **Battery Optimization Exemption** – helps keep the background voice loop responsive

## Automated APK Builds (GitHub Actions)

Every push to `main`/`master` or pull request runs `.github/workflows/build-apk.yml` using JDK 17, Android SDK 35, and Gradle 8.9:

1. Open the **Actions** tab on GitHub and select the latest **Build Android APK** run.
2. Under **Artifacts**, download **`pocketagent-debug-apk`** (`app-debug.apk`).
3. Pushing a tag matching `v*` (e.g., `v1.0.0`) also attaches `app-debug.apk` to a GitHub Release.
