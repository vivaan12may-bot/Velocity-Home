# VELOCITY Dual-Brain Architecture and Model Matrix

Status: model assignments are a researched shortlist, not proof of runtime integration or benchmark approval. No model weights or API credentials are downloaded or committed by this document.

## Locked product decisions

- All six identities have two distinct model assignments: one online model and one offline model.
- Automatic mode selection: use the assigned online model when the secured online gateway is reachable; otherwise use that identity's own offline model.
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
| FRIDAY | `anthropic/claude-sonnet-4.5` | `friday/Qwen2.5-Coder-1.5B-Instruct-Q4_K_M.gguf` | 1.12 GB | Coding and software engineering |
| AVA | `google/gemini-3.5-flash-lite` | `ava/SmolLM2-1.7B-Instruct-Q4_K_M.gguf` | 1.06 GB | Creative work and teaching |
| EDITH | `deepseek/deepseek-v4.1-flash-1017` | `edith/gemma-3-1b-it-Q4_K_M.gguf` | ~806 MB candidate | Planning and reasoning |
| VISION | `qwen/qwen3.7-flash` | `vision/SmolVLM-500M-Instruct-Q8_0.gguf` + `vision/mmproj-SmolVLM-500M-Instruct-Q8_0.gguf` | 437 MB + 109 MB | Image and visual understanding |

Online models are distinct model IDs. OpenRouter is a common API gateway, not a shared model: the gateway sends each request to the exact specialist model ID configured above. The chosen online IDs span Google, DeepSeek, Anthropic, and Qwen.

## Why the online gateway needs a backend

OpenRouter's API uses a bearer API key. The key must remain on a trusted server or secret manager; it must not be embedded in the APK, source code, BuildConfig, or a downloadable configuration file.

The current PC bridge uses a Claude CLI subprocess for its own chat endpoint. It does not currently accept a specialist profile or route to the six model IDs above. The Android chat path currently calls LocalBrain directly. Therefore, the online gateway and automatic mode router still need to be integrated.

A suitable first backend can be the existing authenticated bridge only if it is available when the phone is online and the PC is running. That would not satisfy phone-only online access when the PC is off. For independent phone access, deploy a small authenticated HTTPS gateway with the OpenRouter key held server-side. Do not expose the key to Android.

## Automatic routing state machine

1. Resolve the selected AI profile and its two model assignments.
2. Check the secured online gateway with a short health/connectivity timeout.
3. If online is healthy, submit the request to that profile's exact online model ID.
4. If the gateway is unavailable or the request fails with a connection/service error, use that profile's offline model.
5. If the offline model is missing or cannot load, return a clear unavailable message. Do not use another AI's weights.
6. A successful response records the actual mode and model ID for diagnostics.
7. A later request rechecks online availability and returns to the online brain when healthy.

Do not automatically retry a failed or timed-out generation on a second model if the first request may still be processing; avoid duplicate responses and duplicate billing. Do not switch mid-response.

## Image input

VISION online model supports image input. VISION offline requires both the SmolVLM GGUF and its matching mmproj file, plus llama.cpp's `libmtmd` integration and a JNI API that accepts image data. The current JNI API accepts text only and CMake has `LLAMA_BUILD_MTMD=OFF`. Until the multimodal path is built and tested, offline VISION must report unavailable rather than pretending to analyse an image.

The other five offline models are text-only. They cannot analyse image attachments just because the profile prompt asks them to.

## Device/storage constraints

Primary device: OPPO CPH2731, Android 16, 8 GB RAM. The six separate offline weights would occupy approximately 5.1 GB using the listed candidate quantisations, before app data and projector/runtime files. This is a substantial storage commitment. On-demand loading limits simultaneous model RAM, but does not reduce storage. Do not download all candidates automatically; first benchmark each one and decide which models fit the available storage and runtime headroom.

The EDITH Gemma GGUF candidate comes from a community GGUF conversion rather than the ggml-org model family. Validate the exact file, tokenizer/template behaviour, and pinned llama.cpp compatibility before adopting it.

## Online pricing note

Indicative OpenRouter list prices seen during model research (USD per million tokens, before any provider-specific changes):
- Gemini 3.6 Flash: $0.75 input / $3.75 output.
- DeepSeek V4.1 Flash 1214: $0.034 input / $0.75 output.
- Claude Sonnet 4.5: $3 input / $15 output.
- Gemini 3.5 Flash Lite: $0.30 input / $2.50 output.
- DeepSeek V4.1 Flash 1017: $0.036 input / $0.50 output.
- Qwen3.7 Flash: $0.03 input / $0.13 output.

These are metered API services, not a promise of free use. Add per-profile spending limits, request/token caps, and an explicit visible usage/cost indicator before enabling cloud calls. No API key or paid service is configured by this commit.

## Implementation stages

1. [x] Assign six unique online model IDs and six unique offline model paths in the registry.
2. [x] Remove silent cross-specialist offline fallback. Missing local weights now report unavailable.
3. [ ] Implement secure online gateway with server-side API key storage and per-profile model routing.
4. [ ] Implement automatic connectivity selection, request timeouts, and no-mid-response switching.
5. [ ] Integrate actual online ULTRON retrieval/search tools; a research LLM alone does not browse.
6. [ ] Integrate deterministic EDITH task/planning actions; a planning LLM alone does not execute tasks.
7. [ ] Integrate VISION image input online and `libmtmd` + projector + JNI offline.
8. [ ] Run Android unit tests, debug APK build, and device tests.
9. [ ] Benchmark all local candidates on the OPPO; promote none until quality, memory, latency, stability, and storage gates pass.

## Research references

- OpenRouter API and secret handling: https://openrouter.ai/docs/quickstart
- Gemini 3.6 Flash: https://openrouter.ai/google/gemini-3.6-flash
- Gemini 3.5 Flash Lite: https://openrouter.ai/google/gemini-3.5-flash-lite
- DeepSeek V4.1 Flash 1214: https://openrouter.ai/deepseek/deepseek-v4.1-flash-1214
- DeepSeek V4.1 Flash 1017: https://openrouter.ai/deepseek/deepseek-v4.1-flash-1017
- Claude Sonnet 4.5: https://openrouter.ai/anthropic/claude-sonnet-4.5
- Qwen3.7 Flash: https://openrouter.ai/qwen/qwen3.7-flash
- Qwen3-1.7B GGUF: https://huggingface.co/ggml-org/Qwen3-1.7B-GGUF
- Qwen2.5-Coder-1.5B GGUF: https://huggingface.co/Qwen/Qwen2.5-Coder-1.5B-Instruct-GGUF
- SmolLM2-1.7B-Instruct GGUF: https://huggingface.co/HuggingFaceTB/SmolLM2-1.7B-Instruct-GGUF
- Gemma 3 1B IT GGUF candidate: https://huggingface.co/gguf-org/gemma-3-1b-it-gguf
- SmolVLM-500M GGUF and projector: https://huggingface.co/ggml-org/SmolVLM-500M-Instruct-GGUF
