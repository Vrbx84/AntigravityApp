<div align="center">

# Antigravity BYOK

**Personal, non-commercial Android BYOK edition of Antigravity (`com.alam.antigravity`).**  
Run the full standalone Antigravity Android experience side-by-side with official `com.agy`, with **34+ custom API providers** wired directly into the native model picker via an embedded local **BYOM Studio** gateway.

[![Release](https://img.shields.io/github/v/release/Vrbx84/AntigravityApp?label=Release&color=2F71E3&style=flat-square)](https://github.com/Vrbx84/AntigravityApp/releases/tag/v2.42.1-byok-r7)
[![Package](https://img.shields.io/badge/Package-com.alam.antigravity-0F1013?style=flat-square)](https://github.com/Vrbx84/AntigravityApp/releases/latest)
[![Port](https://img.shields.io/badge/Core%20Port-45158-34D399?style=flat-square)](#specs--download)
[![Gateway](https://img.shields.io/badge/BYOM%20Gateway-127.0.0.1%3A24181-F59E0B?style=flat-square)](#architecture)
[![License](https://img.shields.io/badge/License-BY--NC%20%2F%20Apache%202.0%20%2B%20MIT-red?style=flat-square)](#credits--license)

**[Download APK (`v2.42.1-byok-r7` · 156 MB)](https://github.com/Vrbx84/AntigravityApp/releases/download/v2.42.1-byok-r7/Antigravity-BYOK-v2.42.1-r7.apk)** &bull;
**[Release Notes](https://github.com/Vrbx84/AntigravityApp/releases/tag/v2.42.1-byok-r7)** &bull;
**[Legacy Compose (`v1.0.3`)](https://github.com/Vrbx84/AntigravityApp/tree/legacy-compose-byok)**

</div>

> **Non-Commercial Notice:** Personal use only. Built on [**Yhoanes/antigravity-android**](https://github.com/Yhoanes/antigravity-android) (`BY-NC` / Apache 2.0) and [**minhdevtry/agy-byom**](https://github.com/minhdevtry/agy-byom) (`MIT`). Full attribution below in [Credits & License](#credits--license).

---

## Specs & Download

| Field | Official `com.agy` | `Antigravity BYOK` (This Repo) |
| :--- | :--- | :--- |
| **App Name** | `Antigravity` | `Antigravity BYOK` |
| **Package ID** | `com.agy` | `com.alam.antigravity` *(side-by-side w/ `com.agy`; updates `v1.0.3`+)* |
| **Core HTTPS Port** | `45157` | `45158` |
| **BYOM Local Gateway** | — | `127.0.0.1:24181` (`agy-byom v1.5.13`) |
| **Android / Arch** | Android 7.0+ (ARM64) | Android 7.0+ (ARM64, `targetSdk 28`) |
| **Latest Release** | [Upstream Releases](https://github.com/Yhoanes/antigravity-android/releases/latest) | [`v2.42.1-byok-r7`](https://github.com/Vrbx84/AntigravityApp/releases/tag/v2.42.1-byok-r7) *(Go DNS + `genai` client fixed, updater disabled)* |
| **APK Size** | — | `156 MB` (`163,560,853` bytes) |
| **SHA-256** | — | `daa9b49148cf51d1d4aead6ba4a994ceb82e7af61d3793ac4ce8f2a84bb52ef3` |
| **In-App Auto-Updater** | Enabled | **Disabled** (`REQUEST_INSTALL_PACKAGES` & `UpdateApkProvider` removed) |

---

## Quick Start

1. **Install:** Download [`Antigravity-BYOK-v2.42.1-r7.apk`](https://github.com/Vrbx84/AntigravityApp/releases/download/v2.42.1-byok-r7/Antigravity-BYOK-v2.42.1-r7.apk). It installs alongside `com.agy` without touching official app data (and updates cleanly over `r6` / `r5` / `v1.0.3` / future `com.alam.antigravity` builds signed with the same key). On first launch, wait for the splash screen to finish extracting the bundled ARM64 runtime.
2. **Open BYOM Studio:** Tap or vertically drag the floating **`BYOK`** pill on the right edge to open the embedded dashboard (`http://127.0.0.1:24181/studio`).
3. **Add Your Provider:** Pick any preset, paste your API key (or local Ollama/LM Studio/vLLM URL), and select the models you want to expose.
4. **Sync & Reload:** Tap **`↻ Sync & Reload`** in the top-right bar. It runs `agy-byom sync-antigravity --unlock-orchestrator`, updates `$filesDir/.gemini/antigravity-app/settings.json`, and relaunches the core service. Your BYOK models and unlocked Orchestrator/`/swarm` slots show up directly inside the native model picker, while Google models keep passing through upstream.

---

## Supported Provider Presets (34 Built-In)

| Category | Presets |
| :--- | :--- |
| **Routers & Multi-Model** | `openrouter`, `aimlapi`, `opencode`, `opencode-go`, `novita`, `siliconflow`, `huggingface`, `workers-ai` |
| **Frontier Labs** | `anthropic`, `openai`, `openai-responses`, `chatgpt`, `gemini`, `xai`, `mistral`, `codestral`, `kiro` |
| **Fast Inference & Open Weights** | `nvidia`, `groq`, `deepseek`, `cerebras`, `sambanova`, `fireworks`, `together`, `qwen`, `dashscope`, `kimi`, `minimax`, `zai`, `undersky` |
| **Local / Self-Hosted** | `ollama`, `lmstudio`, `vllm`, `llamacpp` |

---

## Architecture

```mermaid
flowchart LR
    UI["MainActivity<br/>(Workbench UI)"]
    PILL["ByomStudioOverlay<br/>(BYOK Pill + /studio WebView)"]
    SUP["ByomGatewaySupervisor<br/>(127.0.0.1:24181 + config.json 0600)"]
    BIN["agy-byom v1.5.13<br/>(linux-arm64)"]
    LS["language_server<br/>(CoreServerService :45158)"]
    CFG["config.json (0600)<br/>+ antigravity-app/settings.json"]
    EXT["34+ BYOK Providers"]
    GOOG["Google Upstream Passthrough"]

    UI --> PILL
    PILL -->|"open"| BIN
    PILL -->|"Sync & Reload"| SUP
    SUP --> CFG
    SUP -->|"serve --port 24181"| BIN
    LS -->|"CLOUD_CODE_URL / --api_server_url"| BIN
    BIN --> EXT
    BIN --> GOOG
```

- **Safe Fallback:** If `agy-byom` fails to start on `127.0.0.1:24181`, `RuntimeManager` automatically falls back to Google's upstream URLs so the app still launches.
- **Google OAuth Preserved:** `GOOGLE_API_KEY="agy-byom-local"` is set as a local placeholder required by the `google/genai` SDK when targeting `http://127.0.0.1:24181` (per `agy-byom` #62), while `GEMINI_API_KEY` is intentionally **not** set so native Orchestrator flows stay clean. Real provider keys live inside `agy-byom`'s `config.json` (`0600`).
- **Local-Only Config:** Gateway config is seeded at `$filesDir/.config/agy-byom/config.json` with `chmod 0600`, `host: "127.0.0.1"`, `logPrompts: false`, `unlockOrchestrator: true`, and `exposeTierAliases: true`.

---

## What Changed in This Repo

| Path | Purpose |
| :--- | :--- |
| `app/src/main/java/com/agy/core/ByomGatewaySupervisor.java` | Supervises `agy-byom serve --port 24181`, updates `$filesDir/etc/resolv.conf` via `NetworkConfigWriter` (fallback `8.8.8.8`/`1.1.1.1`), patches a cached copy (`agy-byom-dns`) `/etc/resolv.conf` → `etc//resolv.conf` for live Android Go DNS without mutating `runtime/bin/agy-byom`, seeds `config.json` (`0600`), logs to `logs/byom.log`, runs `syncSettings()`, stops cleanly. |
| `app/src/main/java/com/agy/ui/ByomStudioOverlay.java` | Adds draggable right-edge **`BYOK`** pill (`#0F1013` / `#2F71E3`) and full-screen `#070708` WebView overlay for `/studio` with `← Back` and `↻ Sync & Reload`. |
| `app/src/main/java/com/agy/core/CoreLauncher.java` | Calls `ByomGatewaySupervisor.ensureStarted(...)` before launching `language_server`. |
| `app/src/main/java/com/agy/core/CoreEnvironment.java` | Routes `CLOUD_CODE_URL`, `GOOGLE_GEMINI_BASE_URL`, `AICODE_ENDPOINT_URL`, and `AGY_BYOM_URL` to `http://127.0.0.1:24181` when ready. |
| `app/src/main/java/com/agy/runtime/RuntimeManager.java` | Points `--api_server_url` and `--cloud_code_endpoint` at the local gateway when ready, else falls back to Google URLs. |
| `app/src/main/java/com/agy/core/CoreServerService.java` | Stops the gateway cleanly in `onDestroy()`. |
| `app/src/main/java/com/agy/ui/MainActivity.java` | Attaches overlay, keeps pill above splash, handles Back key, and destroys overlay cleanly. |
| `app/src/main/java/com/agy/update/AppUpdateManager.java` | Disabled no-op stub — removes GitHub polling, APK downloading, Shizuku `pm install -r`, and `PackageInstaller` while keeping `window.electronUpdater` safe. |
| `app/src/main/AndroidManifest.xml` | Removes `REQUEST_INSTALL_PACKAGES` & `UpdateApkProvider`; sets `usesCleartextTraffic="false"` (localhost permitted via `network_security_config.xml`). |
| `config/app.env` | Sets `PKG_DEV=com.alam.antigravity`, `APP_NAME_DEV=Antigravity BYOK`, `PORT_DEV=45158` (`PKG=com.agy` untouched for Java imports). |
| `build/phases/00-dev.sh` | Guards `android:debuggable="true"` behind `BYOK_DEBUG=1` and supports dynamic `BYOK_VERSION_CODE` / `BYOK_VERSION_NAME`. |
| `core/tools/xdg-open` | Targets `com.alam.antigravity` URL-opener broadcasts. |
| `.gitignore` | Excludes `core/tools/agy-byom` so mutated local binaries are never committed. |
| `.github/workflows/build.yml` | Zero-Gradle CI pipeline: JDK 21, SDK `build-tools`, pristine `agy-byom` download + SHA-256 verify, Secrets signing, dynamic `versionCode=$((63 + run_number))`, `bash build.sh --dev`, `apksigner` + `com.alam.antigravity` + no-`REQUEST_INSTALL_PACKAGES` verify, GitHub Release publish. |

---

## Build From Source

No Gradle required — builds with Bash + `aapt` + `javac` + `r8.jar` + `zipalign` + `apksigner` + `python3`:

```bash
# 1. Download pristine agy-byom v1.5.13 (linux-arm64) & verify SHA-256
mkdir -p core/tools
curl -fSL "https://github.com/minhdevtry/agy-byom/releases/download/v1.5.13/agy-byom-linux-arm64" -o core/tools/agy-byom
echo "cbbd53dbb78df567023007c8c05d68fa464eed44cb50041b7d49d8419202ed68  core/tools/agy-byom" | sha256sum -c -
chmod 755 core/tools/agy-byom

# 2. Optional signing config (KEYSTORE, KEY_ALIAS, KEY_PASS, STORE_PASS)
export SIGNING_ENV=/path/to/signing.env

# 3. Build signed side-by-side APK (outputs dist/antigravity-dev.apk)
chmod +x build.sh web/build.sh build/lib/*.sh build/phases/*.sh
bash build.sh --dev
```

**CI Secrets required:** `RELEASE_KEYSTORE_B64`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`.

> **Integrity tip:** Never commit `core/tools/agy-byom` after running it locally inside `com.agy` — runtime DNS rewriting can alter its bytes (`etc/resolv` → `proc/self/`). Always fetch and SHA-256-verify the pristine binary during build.

---

## Troubleshooting

- **Google Play Protect warning on sideload:** Even with `REQUEST_INSTALL_PACKAGES` and the in-app updater removed, upstream requires `targetSdkVersion 28` (Android 10+ W^X `execve`), `MANAGE_EXTERNAL_STORAGE`, and bundled `rish*.dex`/ARM64 binaries — so Play Protect may still warn during manual install. Verify SHA-256 against the release page before proceeding.
- **Provider DNS error on Android:** Fixed in `r6` — `ByomGatewaySupervisor` writes live DNS servers to `$filesDir/etc/resolv.conf` and patches a cached copy `agy-byom-dns` (`/etc/resolv.conf` → `etc//resolv.conf`) so Go never falls back to `[::1]:53`. If issues persist, inspect `$filesDir/logs/byom.log`.
- **Gateway offline in BYOM Studio:** Confirm `agy-byom` is present in `runtime/bin/`, port `24181` is free, and check `$filesDir/logs/byom.log`.
- **Legacy Compose Edition:** The earlier standalone Kotlin/Jetpack Compose client (`com.alam.antigravity`, `v1.0.3`, `6.99 MB`) is archived on branch [`legacy-compose-byok`](https://github.com/Vrbx84/AntigravityApp/tree/legacy-compose-byok).

---

## Credits & License

This personal, non-commercial fork keeps [`LICENSE`](LICENSE) and [`NOTICE`](NOTICE) completely intact and credits the upstream authors whose work makes it possible:

- **Antigravity for Android (`v2.29.0` – `v2.42.1`):** Credit to **[Yhoanes](https://github.com/Yhoanes)** — [https://github.com/Yhoanes/antigravity-android](https://github.com/Yhoanes/antigravity-android). Licensed under the **Non-Commercial & Mandatory Attribution License (BY-NC / Apache 2.0)**. Commercial sale, paid redistribution, or removal of attribution is prohibited without prior written permission from Yhoanes.
- **Embedded BYOM Gateway (`v1.5.13`):** **[minhdevtry/agy-byom](https://github.com/minhdevtry/agy-byom)** — **MIT License**.
- **Foundational Android Bionic Host:** **[werdio325-png/antigravity-android](https://github.com/werdio325-png/antigravity-android)** — **Apache License 2.0**.
- **PDF.js (`web/workers/pdf.mjs`):** Mozilla Foundation & contributors — [https://mozilla.github.io/pdf.js/](https://mozilla.github.io/pdf.js/) (**Apache License 2.0**).
