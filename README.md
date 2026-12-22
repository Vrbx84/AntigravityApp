# Antigravity (BYOK Multi-Provider Android App)

Standalone **BYOK (Bring Your Own Key)** Android workspace (`com.alam.antigravity`) that runs safely side-by-side with Google Antigravity (`com.agy`).

> **Phase 1 — Live Foundation:** Multi-provider SSE streaming chat, dynamic `/models` discovery, Model Slot Routing with priority auto-failover, hardware-backed Android Keystore AES-256-GCM vault, SQLite Projects/Conversations/Usage storage, and AMOLED Obsidian Liquid Glass UI.

## Features (Phase 1)

- **Multi-Provider BYOK Hub (`Models & Usage`):**
  - 9 one-tap presets: **OpenRouter**, **NVIDIA NIM**, **Google Gemini**, **Anthropic Claude**, **OpenAI**, **Groq**, **DeepSeek**, **Ollama (Localhost)**, and **Custom Endpoint**.
  - **3 native streaming wire protocols** (`OkHttp 4.12.0` SSE): OpenAI-compatible (`/chat/completions` with `stream_options` fallback), Gemini Native (`streamGenerateContent?alt=sse` with `thinkingLevel: "MINIMAL"` / `thinkingBudget: 0` + HTTP 400 fallback), and Anthropic Native (`/v1/messages`).
  - **Live `Load Models` discovery:** Automatically parses OpenRouter `architecture.input_modalities` (`VISION` badge), `supported_parameters` (`TOOLS` badge), context lengths, and `:free` / zero-price models.
  - **`Test Ping`** with real latency (ms) and full non-truncated error messages.
  - **Model Slot Routing** (`MAIN`, `CODER`, `FAST`, `VISION`) + priority `↑/↓` auto-failover chain on `429` / `408` / `5xx`.
  - **Usage Overview:** Circular call/token/key rings + per-provider stats + recent request log.
- **AMOLED Liquid Glass UI:**
  - Exact `#070708` Obsidian Dark canvas + `#2F71E3` electric blue accent (5 selectable themes: `Obsidian Dark`, `Frost Dark`, `Midnight Blue`, `Slate Dark`, `Crystal Light`).
  - Home screen with collapsible `Projects`, searchable `Conversations`, and pinned floating composer bar.
  - Active chat with pure-Compose Markdown rendering (headings, bold, inline code, horizontally scrollable code blocks with Copy), Copy/Retry, live Stop button, and verbose reasoning/token stats toggle.
- **Security & Privacy:**
  - API keys encrypted with **Android Keystore AES-256-GCM** (`AES/GCM/NoPadding`, random IV per key).
  - Keys masked in UI (`sk-or-••••1234`), never logged, and excluded from preferences JSON export/import.
  - `android:allowBackup="false"`, `android:usesCleartextTraffic="false"` (loopback-only cleartext exception for `localhost` / `127.0.0.1` / `10.0.2.2`).
  - Minimal permissions only: `INTERNET`, `ACCESS_NETWORK_STATE`.

## Build & Signing

Built automatically via GitHub Actions (`.github/workflows/build.yml`) using **Gradle 9.3.1**, **AGP 9.1.1**, **Kotlin Compose 2.2.21**, and **JDK 21**.

Optional GitHub Actions secrets for permanent signed `assembleRelease` APKs (in-place updates):
- `RELEASE_KEYSTORE_B64`
- `RELEASE_KEYSTORE_PASSWORD`
- `RELEASE_KEY_ALIAS`
- `RELEASE_KEY_PASSWORD`

Without those secrets, CI safely builds and verifies a debug-signed APK.

## Roadmap

- **Phase 2:** Agentic ReAct tool loop, SAF workspace file read/write/patch/diff viewer, approval cards (`Deny | Always | Allow`), and web tools.
- **Phase 3:** MCP client (Streamable HTTP), optional Shizuku (`rish`) / Termux bridge, and terminal console.
- **Phase 4:** Voice mode, offline LiteRT-LM fallback, and subagents.

## License

MIT License — see [LICENSE](LICENSE).
