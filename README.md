# Antigravity — BYOK Multi-Provider Android Agent App

[![Build](https://github.com/Vrbx84/Hermes-prvt/actions/workflows/antigravity-build.yml/badge.svg)](https://github.com/Vrbx84/Hermes-prvt/actions/workflows/antigravity-build.yml)
[![Latest Release](https://img.shields.io/github/v/release/Vrbx84/Hermes-prvt?label=Latest%20Release)](https://github.com/Vrbx84/Hermes-prvt/releases)
[![Android API](https://img.shields.io/badge/API-26%2B-brightgreen)](https://developer.android.com/about/versions/android-8.0)
[![ABI](https://img.shields.io/badge/ABI-arm64--v8a-blue)](https://developer.android.com/ndk/guides/abis)
[![License](https://img.shields.io/badge/License-MIT-green)](LICENSE)

> **Antigravity** is a standalone Android agent app that brings the Google Antigravity agentic workspace experience (chat, tool calling, file edit/diff, terminal, skills, MCP, memory, subagents, voice, artifacts) with **Bring Your Own Key (BYOK)** support for any API provider — OpenRouter, NVIDIA NIM, Google Gemini, Anthropic Claude, OpenAI, Groq, DeepSeek, Ollama/vLLM, and custom OpenAI-compatible endpoints.

---

## Screenshots

| Chat | Providers | Settings |
|------|-----------|----------|
| ![Chat](screenshots/chat.png) | ![Providers](screenshots/providers.png) | ![Settings](screenshots/settings.png) |

*Screenshots coming soon — run the app to see the Liquid Glass OBSIDIAN_DARK theme!*

---

## System Requirements

| Requirement | Specification |
|-------------|---------------|
| **Architecture** | arm64-v8a (64-bit ARM) |
| **Min SDK** | API 26 (Android 8.0 Oreo) |
| **Target SDK** | API 35 (Android 15) |
| **RAM** | 4 GB+ recommended (for local models) |
| **Storage** | 500 MB+ (app + cached models + workspace) |
| **Network** | Internet for cloud providers; LAN for Ollama/vLLM |
| **Optional** | Shizuku (rish) for shell commands; Termux for MCP bridge |

---

## Features

### Multi-Provider BYOK Support
- **OpenRouter** — 480+ models, free tier, vision detection, exacto tool calling
- **NVIDIA NIM** — Fast open-weight models (Nemotron 3/3.5, Llama 3.3, DeepSeek, Qwen)
- **Google Gemini** — Native API with thinkingLevel MINIMAL / thinkingBudget 0 for low latency
- **Anthropic Claude** — Native Messages API with tool_use/tool_result
- **OpenAI / Groq / DeepSeek / Mistral / Together / Fireworks** — OpenAI-compatible
- **Ollama / LM Studio / vLLM** — Local LAN inference (cleartext allowed only for localhost/LAN)
- **Custom Endpoints** — Any OpenAI-compatible proxy/gateway
- **Local Offline** — LiteRT-LM Gemma 4 E4B (.litertlm) fallback

### Agent Capabilities
- **Streaming Chat** — Real-time token streaming with Stop button
- **Tool Calling** — Read/Write/Edit/Patch/Search files, Web Search/Fetch, Git, Artifacts
- **Model Slot Routing** — MAIN / CODER / FAST / VISION / SUMMARIZER with auto-failover
- **Permission Gate** — Deny / Always / Allow with unified diff preview
- **MCP Client** — Streamable HTTP (modelcontextprotocol/kotlin-sdk)
- **Voice** — Continuous VAD recording, STT (Groq Whisper/Gemini/OpenAI), TTS
- **Terminal** — Shizuku (rish) / Termux intent bridge
- **Skills/Rules** — .md Skills loader, AGENTS.md, HermesWIKI sync

### Liquid Glass UI (8 Themes)
- **OBSIDIAN_DARK** (default) — Pure AMOLED #070708
- **CRYSTAL_LIGHT** — Clean light theme
- **FROST_DARK** — API 31+ blur glassmorphism
- + 5 more variants

### Security & Privacy
- **AES-256-GCM** encryption via Google Tink + Android Keystore (hardware-backed)
- **Jetpack DataStore** (async, no sync I/O bottlenecks)
- **allowBackup=false** — No cloud backup of encrypted keys
- **usesCleartextTraffic=false** — HTTPS enforced (localhost/LAN exception for Ollama)
- **No analytics, no telemetry, no crash reporting** — Fully local-first

---

## Security & Privacy Summary

| Aspect | Implementation |
|--------|----------------|
| **API Key Storage** | AES-256-GCM via Google Tink, master key in Android Keystore |
| **Data Persistence** | Room SQLCipher-ready (plaintext for now, encryption optional) |
| **Network** | HTTPS only; cleartext ONLY for localhost/127.0.0.1/LAN (Ollama) |
| **Backup** | `allowBackup=false` — keys never leave device |
| **Logging** | No API keys, headers, or tokens ever logged |
| **UI Masking** | Keys shown as `sk-or-••••1234` |
| **Permissions** | Minimum required: INTERNET, RECORD_AUDIO, FOREGROUND_SERVICE |
| **Play Protect** | No `REQUEST_INSTALL_PACKAGES`, no exported FileProvider |

---

## Installation & Building from Source

### Prerequisites
- Android Studio Ladybug+ or IntelliJ IDEA
- JDK 17
- Android SDK 35 + NDK r27c
- Git

### Build Debug
```bash
cd App Creator/AntigravityBYOKApp/AntigravityApp
./gradlew assembleDebug
```

### Build Release (requires keystore)
```bash
# Generate keystore once:
keytool -genkeypair -alias antigravity -keyalg RSA -keysize 2048 -validity 10000 -keystore release.keystore

# Export to GitHub Secrets:
# RELEASE_KEYSTORE_B64=$(base64 -w0 release.keystore)
# RELEASE_KEYSTORE_PASSWORD=***
# RELEASE_KEY_ALIAS=antigravity
# RELEASE_KEY_PASSWORD=***

./gradlew assembleRelease
```

### Install on Device
```bash
adb install app/build/outputs/apk/release/app-release.apk
```

---

## Project Structure

```
AntigravityApp/
├── .github/workflows/antigravity-build.yml   # Signed Release CI/CD
├── app/
│   ├── build.gradle.kts                       # Dependencies, signing, versioning
│   └── src/main/
│       ├── AndroidManifest.xml                # allowBackup=false, cleartext config
│       ├── java/com/alam/antigravity/
│       │   ├── AntigravityApp.kt              # Koin DI bootstrap
│       │   ├── data/
│       │   │   ├── security/TinkVault.kt      # DataStore + Tink AES-256-GCM
│       │   │   ├── db/AppDatabase.kt          # Room: Sessions, Messages, Tools, Artifacts, Usage
│       │   │   └── prefs/SettingsStore.kt     # Theme, slots, safety, language
│       │   ├── llm/
│       │   │   ├── LlmModels.kt               # ProviderConfig, ModelInfo, ChatMessage, Tools
│       │   │   ├── LlmAdapter.kt              # Streaming + tool-call interface
│       │   │   ├── OpenAiCompatAdapter.kt     # OpenRouter, NVIDIA, Groq, DeepSeek, Ollama, Custom
│       │   │   ├── GeminiNativeAdapter.kt     # Gemini REST + thinkingLevel MINIMAL
│       │   │   ├── AnthropicNativeAdapter.kt  # Claude Messages SSE + tool_use/tool_result
│       │   │   ├── ModelDiscovery.kt          # /models fetcher + auto vision/tools badges
│       │   │   └── ProviderRouter.kt          # Slot routing + 429/5xx/timeout failover
│       │   ├── ui/
│       │   │   ├── MainActivity.kt            # NavHost (Chat, Providers, Settings)
│       │   │   ├── theme/Theme.kt + Glass.kt  # 8 Liquid Glass themes
│       │   │   └── screens/
│       │   │       ├── ChatScreen.kt          # Streaming, tool traces, diff, slot picker
│       │   │       ├── ProvidersScreen.kt     # BYOK keys, Load Models, Test Ping
│       │   │       └── SettingsScreen.kt      # Themes, safety, backup, export
│       │   └── res/xml/network_security_config.xml
│       └── test/... & androidTest/...
└── README.md
```

---

## License

MIT License — see [LICENSE](LICENSE) for details.

```
MIT License

Copyright (c) 2026 Alam

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```