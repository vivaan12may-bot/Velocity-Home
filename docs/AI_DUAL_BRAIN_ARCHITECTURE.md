# VELOCITY Dual-Brain Architecture and Model Matrix

Status: six-specialist runtime implementation is present on the feature branches. Exact-head Android CI runs 50764554788 (PR #15 head a34c7e4) and 50764634896 (PR #16 head be0e0de) both passed unit tests, APK assembly, temporary-source cleanup, and artifact upload. A later contact-capability guard has been committed to PR #15 and synchronized into PR #16; fresh exact-head CI for those newer heads is in progress/pending. Live provider access, target-phone verification, and local-model benchmarking remain pending. No model weights or API credentials are downloaded or committed by this document.

## Locked product decisions

- All six identities have two distinct model assignments: one online model and one offline model.
- Automatic mode selection: call the assigned OpenRouter model directly from the phone when a locally stored credential and network are available; otherwise use that identity's own offline model.
- When connectivity returns, use the online model for the next request. Do not interrupt a response already in progress.
- Never silently route one specialist to another specialist's model.
- Never describe a fallback as the requested specialist model.
- Model identity, specialist memory ownership, and role instructions remain stable across online/offline mode changes.
- Load only one offline GGUF at a time on the phone; unload the prior model before loading the next.

## Model assignments

These are initial candidates. Model IDs, API prices, and file sizes can change; verify availability again before release.

| Identity | Online model ID (OpenRouter) | Offline GGUF candidate | Offline file size | Role |
|---|---|---|---:|---|
| JARVIS | `google/gemini-3.6-flash` | `Qwen3-0.6B-Q4_K_M.gguf` | existing ~378 MB project file | General assistant and coordinator |
| ULTRON | `deepseek/deepseek-v4.1-flash-1214` | `ultron/Qwen3-1.7B-Q4_K_M.gguf` | 1.28 GB | Research and evidence analysis |
| FRIDAY | `anthropic/claude-sonnet-5.5` | `friday/Qwen2.5-Coder-1.5B-Instruct-Q4_K_M.gguf` | 1.12 GB | Coding and software engineering |
| AVA | `google/gemini-3.5-flash-lite` | `ava/SmolLM2-1.7B-Instruct-Q4_K_M.gguf` | 1.06 GB | Creative work and teaching |
| EDITH | `deepseek/deepseek-v4.1-flash-1017` | `edith/gemma-3-1b-it-Q4_K_M.gguf` | ~806 MB candidate | Planning and reasoning |
| VISION | `qwen/qwen3.7-flash` | `vision/SmolVLM-500M-Instruct-Q8_0.gguf` + `vision/mmproj-SmolVLM-500M-Instruct-Q8_0.gguf` | 437 MB + 109 MB | Image and visual understanding |

Online models are distinct model IDs. OpenRouter provides one API endpoint for the selected model IDs; it is not a shared model. The chosen online IDs span Google, DeepSeek, Anthropic, and Qwen.

## Direct online API access (no hosted gateway)

OpenRouter exposes an OpenAI-compatible HTTPS API. VELOCITY sends specialist requests directly from the Android app to `https://openrouter.ai/api/v1/chat/completions`; no Render, cloud VM, Docker deployment, public gateway URL, or always-on PC is required for online specialist inference.

The account owner supplies an OpenRouter API key in **Settings → Online AI connection**. The app encrypts the key at rest using AES-GCM with a non-exportable Android Keystore key. The plaintext credential is used only in memory to authenticate the HTTPS request. It is never compiled into the APK, committed to the repository, or sent to this assistant. The key remains a user-held credential, so it should be managed by the account owner, protected with provider-side usage limits, and removed from the device if compromised. Android Keystore protects stored data; it does not make a running app immune to compromise.

The optional `bridgeUrl` remains separate and is only for legacy PC features such as journal sync, news, speech and transcription. It is not involved in online specialist inference. Online model inference is metered and is not guaranteed free; leaving the key unset keeps requests on the offline path. The account owner must set provider-side limits before enabling online use.

## Direct dual-brain request flow
## Automatic routing state machine

1. Resolve the selected AI profile and its two model assignments.
2. Check whether a locally stored OpenRouter credential is available.
3. If a credential is available, send the request directly to that profile's registered OpenRouter model over HTTPS.
4. If the direct provider request is unavailable or fails, use that profile's offline model.
5. If the offline model is missing or cannot load, return a clear unavailable message. Do not use another AI's weights.
6. The OpenRouter response includes the model ID; Android validates that it exactly matches the selected specialist's registered online model. Blank, error, or mismatched replies trigger that same specialist's offline fallback.
7. A later request attempts direct online inference again when a credential is configured and the network is available. A successful online response unloads any previously resident offline model to release RAM.

Do not automatically retry a failed or timed-out generation on a second model if the first request may still be processing; avoid duplicate responses and duplicate billing. Do not switch mid-response.

## Image input

VISION has both a chat image picker and an explicit camera-capture action. The IMAGE control lets the user select a saved image; CAM opens the phone's camera app with an app-created MediaStore output URI so the camera can save the full captured photo rather than only returning a low-resolution preview thumbnail. An explicit VISION request such as "look through the camera" or "what is in front of me" launches the same user-visible capture flow and automatically submits the captured photo with that question. Android scales and compresses either source to JPEG (maximum 5 MB), then forwards it directly over HTTPS to the dedicated Qwen vision model. The Android client validates the VISION-only image path and supported MIME types before constructing the OpenRouter image request. Camera capture is user-triggered; it does not keep the camera running in the background. This first camera integration is capture-and-analyse, not continuous live-video streaming. The online camera/image path still needs a live API-key/device test.

VISION offline requires both the SmolVLM GGUF and its matching mmproj file, plus llama.cpp's `libmtmd` integration and a JNI API that accepts image data. The native JNI path now loads the matching projector, uses the pinned llama.cpp `libmtmd` helpers to tokenize/evaluate an image, and generates a response from the same local VISION model. CMake enables and links `mtmd`. This code path is implemented and compiles in CI, but real-device projector loading and image inference remain unverified.

The other five offline models are text-only. They cannot analyse image attachments just because the profile prompt asks them to.

## Device/storage constraints

Primary device: OPPO CPH2731, Android 16, 8 GB RAM. The six separate offline weights would occupy approximately 5.1 GB using the listed candidate quantisations, before app data and projector/runtime files. This is a substantial storage commitment. On-demand loading limits simultaneous model RAM, but does not reduce storage. Do not download all candidates automatically; first benchmark each one and decide which models fit the available storage and runtime headroom.

The EDITH Gemma GGUF candidate comes from a community GGUF conversion rather than the ggml-org model family. Validate the exact file, tokenizer/template behaviour, and pinned llama.cpp compatibility before adopting it.

## Online pricing note

Indicative OpenRouter list prices seen during model research (USD per million tokens, before any provider-specific changes):
- Gemini 3.6 Flash: $0.75 input / $3.75 output.
- DeepSeek V4.1 Flash 1214: $0.034 input / $0.60 output (standard listing).
- Claude Sonnet 5.5: $2 input / $10 output (standard listing).
- Gemini 3.5 Flash Lite: $0.30 input / $2.50 output.
- DeepSeek V4.1 Flash 1017: $0.036 input / $0.50 output.
- Qwen3.7 Flash: $0.03 input / $0.13 output.

These are metered API services, not a promise of free use. The settings dialog warns that the account owner must configure strict provider-side usage limits before saving a key. VELOCITY does not yet implement an in-app per-profile spend cap or usage/cost dashboard; treat that as a release-readiness gap and do not enable online calls until the account owner has configured provider-side limits. No API key or paid service is configured in source control.

## Implementation stages

1. [x] Assign six unique online model IDs and six unique offline model paths in the registry.
2. [x] Remove silent cross-specialist offline fallback. Missing local weights now report unavailable.
3. [x] Implement direct Android-to-OpenRouter inference with encrypted on-device credential storage and registered per-profile model routing.
4. [x] Implement online-first automatic selection with offline fallback at request boundaries.
5. [ ] Have the account owner configure an OpenRouter key on the phone and verify live calls for all six model IDs.
6. [x] Remove the hosted gateway as a runtime requirement; direct online inference does not require the PC to remain on.
7. [x] Add ULTRON's OpenRouter web-search server tool and append returned source links. Each request is capped at one search call and five total results; provider/tool charges may still apply.
8. [x] Implement EDITH's deterministic schedule planner using the existing offline schedule parser and validated schedule-store writes; real-device behaviour remains part of final phone verification.
9. [x] Add online VISION image picker and camera capture, shared compression, validation and model forwarding (live provider/device test pending).
10. [x] Implement and compile offline VISION `libmtmd` + projector loading + JNI image input; target-phone inference test remains pending.
11. [ ] Exact-head CI for the latest parent commit `57051507b9b34b38a82e6c3085ee7a8f2c1e1288` (run `50763621325`) and synchronized screen-vision commit `d93e76d0ba17741d5d1fcd25e33d7acd9c5455cc` (run `50763665140`) is still running; earlier revisions passed, but this current revision is not yet verified.
12. [ ] Run the final combined phone test, including live provider requests, online/offline switching, credential storage, offline model installation/loading/removal, memory separation, and online/offline VISION image paths.
13. [ ] Benchmark all local candidates on the OPPO; promote none until quality, memory, latency, stability, and storage gates pass.


## Research references

- OpenRouter API and secret handling: https://openrouter.ai/docs/quickstart
- Gemini 3.6 Flash: https://openrouter.ai/google/gemini-3.6-flash
- Gemini 3.5 Flash Lite: https://openrouter.ai/google/gemini-3.5-flash-lite
- DeepSeek V4.1 Flash 1214: https://openrouter.ai/deepseek/deepseek-v4.1-flash-1214
- DeepSeek V4.1 Flash 1017: https://openrouter.ai/deepseek/deepseek-v4.1-flash-1017
- Claude Sonnet 5.5: https://openrouter.ai/anthropic/claude-sonnet-5.5
- Qwen3.7 Flash: https://openrouter.ai/qwen/qwen3.7-flash
- Qwen3-1.7B GGUF: https://huggingface.co/ggml-org/Qwen3-1.7B-GGUF
- Qwen2.5-Coder-1.5B GGUF: https://huggingface.co/Qwen/Qwen2.5-Coder-1.5B-Instruct-GGUF
- SmolLM2-1.7B-Instruct GGUF: https://huggingface.co/HuggingFaceTB/SmolLM2-1.7B-Instruct-GGUF
- Gemma 3 1B IT GGUF candidate: https://huggingface.co/gguf-org/gemma-3-1b-it-gguf
- SmolVLM-500M GGUF and projector: https://huggingface.co/ggml-org/SmolVLM-500M-Instruct-GGUF
