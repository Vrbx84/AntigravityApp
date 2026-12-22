# Antigravity (BYOK Multi-Provider Android Agent)

[![Build & Release](https://github.com/Vrbx84/AntigravityApp/actions/workflows/build.yml/badge.svg)](https://github.com/Vrbx84/AntigravityApp/actions/workflows/build.yml)
[![Latest Release](https://img.shields.io/github/v/release/Vrbx84/AntigravityApp?label=release&color=2F71E3)](https://github.com/Vrbx84/AntigravityApp/releases/latest)
[![Platform](https://img.shields.io/badge/Android-8.0%2B%20(API%2026)%20%7C%20arm64--v8a-10B981)](#system-requirements)
[![License: MIT](https://img.shields.io/badge/License-MIT-white.svg)](LICENSE)

Standalone **BYOK (Bring Your Own Key)** Android AI workspace (`com.alam.antigravity`) featuring **Live Voice Chat**, **Agent ReAct tools with unified Diff Review**, **multi-provider SSE streaming**, and an **AMOLED Obsidian Liquid Glass UI** — designed to run safely side-by-side with Google Antigravity (`com.agy`).

---

## Download & Install

- **Latest Signed APK:** [**Antigravity-v1.0.2.apk**](https://github.com/Vrbx84/AntigravityApp/releases/download/v1.0.2/Antigravity-v1.0.2.apk) (`6.91 MB` / `7,243,162` bytes)
- **Release Page:** https://github.com/Vrbx84/AntigravityApp/releases/tag/v1.0.2
- **SHA-256:** `0c127fd2723eb47e41c8df1fdc51ba79c2ca6db6b93e901f16c345b7955b5adc`
- **Package ID:** `com.alam.antigravity` *(separate from `com.agy` — no conflict)*
- **In-Place Updates:** Signed with permanent release keystore secrets via `assembleRelease`; future updates install directly over `v1.0.1`+ preserving your encrypted keys and chats.

> Screenshots coming soon (`screenshots/`).

---

## System Requirements

| Requirement | Specification |
|---|---|
| OS | Android 8.0+ (`minSdk = 26`, `targetSdk = 35`) |
| Architecture | `arm64-v8a` |
| APK Size | ~`6.91 MB` |
| Storage | ~`30 MB` app + project workspace files |
| API Keys | Bring your own (OpenRouter, NVIDIA NIM, Gemini, Claude, OpenAI, Groq, DeepSeek, Ollama localhost, or Custom) |

---

## Features (`v1.0.2` — Phase 1 & Phase 2 Live)

### Multi-Provider BYOK Hub (`Models & Usage`)
- **9 one-tap presets:** **OpenRouter**, **NVIDIA NIM**, **Google Gemini**, **Anthropic Claude**, **OpenAI**, **Groq**, **DeepSeek**, **Ollama (Localhost)**, and **Custom Endpoint**.
- **3 native SSE streaming protocols** (`OkHttp 4.12.0`):
  - **OpenAI-compatible** (`/chat/completions` with automatic `stream_options` fallback & non-streaming JSON fallback)
  - **Gemini Native** (`streamGenerateContent?alt=sse` with `thinkingLevel: "MINIMAL"` on Gemini 3.x / `thinkingBudget: 0` on 2.5 Flash + automatic HTTP 400 fallback)
  - **Anthropic Native** (`/v1/messages` SSE)
- **Live `Load Models` discovery:** Auto-detects OpenRouter `VISION` (`architecture.input_modalities`), `TOOLS` (`supported_parameters`), context length, and `FREE` / zero-price models.
- **`Test Ping`** with real latency (ms) and full non-truncated error banners.
- **Model Slot Routing** (`MAIN`, `CODER`, `FAST`, `VISION`) + priority `↑/↓` auto-failover chain on `429` / `408` / `5xx`.
- **Usage Overview:** Circular call, token, and key rings + per-provider stats + recent request log.

### Live Voice Chat & Dictation (Zero-Beep)
- **Live Voice Chat Floating Card:** Tap the white circular waveform button in the Composer to open the docked `Antigravity Live` card with animated reactive equalizer bars, **Mic Mute**, **Speaker Mute**, **Speed pill** (`0.9x–1.45x`), **Collapse**, and **red `✕` end button**.
- **Continuous Silent VAD (`ContinuousVadRecorder`):** Single quiet 16kHz mono `AudioRecord` stream with `500ms` pre-roll buffer and adaptive noise floor — zero system chimes or mic blinking.
- **Fast Cloud WAV STT:** Automatically routes voice through configured **Groq Whisper (`whisper-large-v3-turbo`)**, **Gemini Native**, **OpenAI (`whisper-1`)**, or **OpenRouter Gemini**, with chime-muted on-device `SpeechRecognizer` fallback.
- **Tap Dictation & TTS:** Per-message **Listen / Stop** button with auto-switching Hindi (`hi-IN`) / English (`en-IN`) speech, plus **Voice Transcript Summary Cards** docked after ending a live call.
- Keeps the screen gently awake (`FLAG_KEEP_SCREEN_ON`) only while a Live Voice session is active.

### Agent ReAct Tools, Workspace & Diff Review
- **Universal `<tool_call>` ReAct loop** (works across open-weight and `:free` models too):
  - `list_files`, `read_file`, `write_file`, `edit_file`, `delete_file`, `search_text`, `web_search` (DuckDuckGo Lite), `fetch_url` (Jina reader with Browser allow/deny rules), and `create_artifact`.
- **Safety Permission Gate (`REVIEW | AUTO | TURBO`):** Read-only tools auto-run; mutating file edits/deletes trigger an **Approval Dialog** with a green/red unified diff preview and **`Deny | Always | Allow`**.
- **Diff Summary Card:** Displays `N files changed +X -Y` with one-tap **`Review`** opening the unified Diff Viewer.
- **Workspace Side Panel:** Browse **Files**, **Artifacts**, and **Diffs** inside the sandboxed per-project storage (`filesDir/workspaces/<projectId>/`).
- **Prompt Injection Defense:** External web and file outputs are wrapped inside `<tool_data>...</tool_data>` delimiters.

### AMOLED Liquid Glass UI & 12-Page Settings Hub
- **Home Screen:** Slim top bar (`A` mark, Search, Settings), **`Automations`**, **`Plugins`**, **`Models & Usage`**, collapsible **`Projects`**, and searchable **`Conversations`**.
- **Floating Composer Bar (`24.dp` pill):** **`+`** Android file picker (`OpenDocument`), **Model Slot Pill**, **Mode/Permission Shield Pill**, **Mic**, **white circular Live Voice button**, **`/` Slash Menu** (`/agent`, `/plan`, `/chat`, `/files`, `/diff`, `/models`, `/voice`, `/new`), and **`@` File Mentions**.
- **Active Chat:** Pure-Compose Markdown renderer (headings, bold, inline code, horizontally scrollable code blocks with Copy), live token streaming, **Tool Trace Chips**, Copy / Listen / Retry / Branch / Thumbs up-down / timestamp action row, and verbose reasoning toggle.
- **5 Liquid Glass Themes:** `Obsidian Dark` (default `#070708` + `#2F71E3`), `Frost Dark`, `Midnight Blue`, `Slate Dark`, and `Crystal Light`, plus strong border contrast and font-size slider (`12–18sp`).
- **Full Settings Hub (`Preferences` / `Agent` / `System`):** `General` (layout, input, language, composer visibility toggles, non-secret JSON backup/restore), `Appearance`, `Voice`, `Keyboard Shortcuts`, `Notifications`, `Models & Usage`, `Permissions`, `Browser`, `Plugins` (`Marketplace | Installed` + custom `.md` rules), `Automations`, `Environments` (masked Network Secrets vs Env Vars), and `Give Feedback`.

---

## Security, Permissions & Privacy

| Item | Detail |
|---|---|
| Key Encryption | **Android Keystore AES-256-GCM** (`AES/GCM/NoPadding`, random IV per key, hardware-backed when available) |
| Key Exposure | Masked in UI (`sk-or-••••1234`), never logged, always excluded from JSON backup exports |
| Cloud Backup | `android:allowBackup="false"` |
| Network Security | `android:usesCleartextTraffic="false"` (loopback-only cleartext allowed for `localhost`, `127.0.0.1`, `10.0.2.2` Ollama/vLLM) |
| Permissions | `INTERNET`, `ACCESS_NETWORK_STATE`, `RECORD_AUDIO` *(optional, runtime-prompted for Voice only)* |
| Prohibited Permissions | No `READ_SMS`, no `CALL_PHONE`, no `REQUEST_INSTALL_PACKAGES`, no `AccessibilityService` |

---

## Building from Source

```bash
git clone https://github.com/Vrbx84/AntigravityApp.git
cd AntigravityApp
./gradlew assembleDebug    # Windows: gradlew.bat assembleDebug
```

- **Toolchain:** Gradle `9.3.1-bin`, AGP `9.1.1`, Kotlin Compose Plugin `2.2.21`, JDK `21` (Temurin).
- **CI Signing Secrets** (`.github/workflows/build.yml`): `RELEASE_KEYSTORE_B64`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD` — verified automatically via `apksigner verify --print-certs`.

---

## Project Structure

```text
app/src/main/java/com/alam/antigravity/
├── AntigravityApplication.kt         # App singletons (vault, db, settings, router, workspace, agent)
├── data/
│   ├── security/KeystoreVault.kt     # AndroidKeyStore AES-256-GCM encrypted API key vault
│   ├── db/AppDatabase.kt             # Zero-KSP SQLite DB (projects, chats, messages, providers, usage)
│   └── prefs/AppSettings.kt          # Preferences, slots, plugins, skills, automations, env vars
├── llm/
│   ├── LlmModels.kt                  # Protocols, presets, models, records, stream events
│   ├── StreamEngine.kt               # 3-protocol SSE streaming + Cloud WAV STT
│   ├── ModelDiscovery.kt             # Live /models fetcher + VISION/TOOLS/FREE detection
│   └── ProviderRouter.kt             # Slot routing, failover, ping, STT provider selector
├── agent/
│   ├── WorkspaceStore.kt             # Sandboxed file tools + unified diff engine
│   ├── WebTools.kt                   # DuckDuckGo Lite + Jina reader (<tool_data> guard)
│   └── AgentEngine.kt                # Universal <tool_call> ReAct loop + ApprovalGate
├── voice/
│   ├── ContinuousVadRecorder.kt      # Zero-beep 16kHz mono AudioRecord VAD (500ms pre-roll)
│   └── AntigravityVoiceEngine.kt     # Tap Dictation + Live Voice Chat + TTS
└── ui/
    ├── MainActivity.kt               # Edge-to-edge host, permission/file launchers, dialogs
    ├── AntigravityViewModel.kt       # StateFlow orchestrator & agent/voice bridges
    ├── theme/GlassTheme.kt           # 5 Liquid Glass themes (#070708 + #2F71E3)
    ├── components/                   # Icons, MarkdownView, ComposerBar, LiveVoiceCard, DiffCards
    └── screens/                      # HomeScreen, ChatScreen, ModelsUsageScreen, HubScreens, SettingsScreen
```

---

## Roadmap (Phase 3)

- Persistent SQLite storage for file diffs, artifacts, and voice call transcripts across restarts.
- **MCP Client** (Streamable HTTP) for remote/local MCP servers.
- Optional **Shizuku (`rish`) / Termux `RUN_COMMAND`** shell bridge + Terminal screen.
- Background scheduled **Automations** via Android `WorkManager`.
- Optional offline **LiteRT-LM** Gemma fallback.

---

## License

MIT License — see [LICENSE](LICENSE).
