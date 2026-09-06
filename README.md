# Slate

An offline, on-device classroom AI for low-connectivity schools — iQOO City Battles build.

Every AI agent runs on the phone via **MediaPipe LLM Inference (Gemma)**. Classroom
phones sync over a local **Nearby Connections** mesh. The cloud is used for one
feature only: live peer breakout rooms.

## Status

| Area | State |
| --- | --- |
| App shell + navigation (Compose) | ✅ scaffolded |
| Agent system — 9 agents, keyword router | ✅ prompts + router |
| On-device LLM engine (MediaPipe) | ✅ wired, needs a model file |
| Demo engine (no model needed) | ✅ streams canned answers |
| Snap-to-grade (ML Kit OCR) | ⬜ next |
| Classroom mesh (Nearby Connections) | ⬜ next |
| AR / gamification / analytics | ⬜ next |
| Breakout rooms (LiveKit) | ⬜ next |

## Build

Prereqs: JDK 17, the Android SDK (platform 35, build-tools 35).

```powershell
# one-time, headless SDK install (no Android Studio needed to build)
./scripts/setup-android-sdk.ps1

# build + install a debug APK on a connected device/emulator
./gradlew installDebug
```

The app runs immediately with the **demo engine** (canned streaming answers), so
UI and flow work with no model download.

## Enable real on-device inference

1. Download a MediaPipe `.task` model, e.g. **Gemma 3 1B IT (int4)** from the
   [LiteRT community](https://huggingface.co/litert-community) on Hugging Face.
2. Side-load it:

   ```powershell
   ./scripts/push-model.ps1 C:\path\to\gemma3-1b-it-int4.task
   ```

3. Relaunch Slate — the home screen header switches to *"On-device model ready"*
   and every agent now runs locally on the GPU/NPU.

## Module map

```
app/src/main/java/com/slate/app/
  SlateApp.kt            service locator (AiRepository)
  MainActivity.kt        Compose entry point
  ai/
    Agents.kt            the 9 agents, prompt builder, keyword router
    LlmEngine.kt         backend interface + state
    GemmaLlmEngine.kt    MediaPipe on-device generation (GPU, streaming)
    MockLlmEngine.kt     canned streaming answers for model-free dev
    ModelManager.kt      locates the side-loaded .task file
    AiRepository.kt      picks engine, exposes agent calls
  ui/
    SlateNavHost.kt      home + per-agent chat routes
    screens/HomeScreen.kt
    screens/AgentChatScreen.kt
    theme/               Slate palette (shared with the pitch deck)
```
