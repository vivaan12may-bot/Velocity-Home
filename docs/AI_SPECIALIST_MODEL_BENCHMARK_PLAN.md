# VELOCITY Specialist Model Benchmark Plan

Status: implementation is wired on `feature/specialist-brain-runtime`; real-device benchmarking and candidate promotion remain pending. This document is a measurement plan, not a claim that the candidates have passed.

## Device and runtime constraints

- Primary target: OPPO CPH2731, Android 16, 8 GB RAM.
- Inference backend: pinned llama.cpp native library, CPU path.
- Current specialist runtime defaults: context 1024, 2 threads, maximum 128 generated tokens.
- The native layer owns one model/context at a time. Switching specialists unloads the previous model.
- Text inference uses the native llama.cpp path. VISION additionally uses llama.cpp `libmtmd`, a matching projector, and a JNI image-input method.
- The app's offline model installer is opt-in. It downloads only when a user selects an asset in Settings → Offline model library.

Do not assume a model is suitable from parameter count or GGUF file size alone. Runtime memory also includes context/KV cache, compute buffers, Android, and VELOCITY.

## Current six-specialist assignments

The runtime registry and offline asset catalog are the source of truth for active paths and hashes.

| Role | Offline runtime asset | Online model |
|---|---|---|
| JARVIS | Qwen3 0.6B Q4_K_M | `google/gemini-3.6-flash` |
| ULTRON | Qwen3 1.7B Q4_K_M | `deepseek/deepseek-v4.1-flash-1214` |
| FRIDAY | Qwen2.5-Coder 1.5B Q4_K_M | `anthropic/claude-sonnet-5.5` |
| AVA | SmolLM2 1.7B Q4_K_M | `google/gemini-3.5-flash-lite` |
| EDITH | Gemma 3 1B IT Q4_K_M | `deepseek/deepseek-v4.1-flash-1017` |
| VISION | SmolVLM 500M Q8_0 + matching projector | `qwen/qwen3.7-flash` |

The exact download URLs, SHA-256 digests, and relative paths are maintained in `OfflineModelCatalog.kt`; the online model IDs and native runtime settings are maintained in `SpecialistModelRegistry.kt`. Update those registries together when changing an asset. Do not infer file integrity from the approximate size labels shown in the UI.

## Runtime and fallback policy

- Automatic routing selects a specialist only when the request has a clear signal; ambiguous requests remain with JARVIS.
- Manual active-profile selection takes priority over automatic delegation.
- Image input routes to VISION.
- Online inference is attempted when a credential is configured. Requests go directly from Android to OpenRouter.
- An online response is accepted only when the returned model ID matches the specialist's registered model ID and the response is valid.
- If online inference is unavailable or rejected, the app tries only that specialist's own offline model.
- Missing or invalid offline assets report an explicit unavailable/error state. The runtime must not silently substitute another specialist's model.
- Only one offline model is resident at a time. Successful online inference unloads the resident local model.

## Benchmark protocol

Run every candidate on the same phone, recording plugged/unplugged state and keeping background-app conditions consistent. Use the same prompt set, context size, thread count, and generation cap for comparisons.

Record:
1. Exact model file, quantisation, SHA-256 and file size.
2. Model load time.
3. Android process PSS before load, after load and after generation; PSS is not a full peak-RAM measurement.
4. Full-response latency, generated token count, and generated tokens/second from native timing logs.
5. Whether the app stalls, crashes, is killed, or reports allocation errors.
6. Device temperature and thermal-throttling observations across repeated runs.
7. Quality scores for correctness, instruction following, reasoning, code correctness, and factual discipline.

Use at least three repeated runs per prompt after one warm-up run. Keep raw outputs and score against answer criteria rather than prose impression.

### Shared quality prompts

- Multi-step arithmetic with a checkable final result.
- A logic problem with several constraints.
- Summarise a supplied passage and separate explicit facts from unsupported inference.
- Build a schedule under fixed time, dependency and resource constraints.
- Explain a Kotlin/Android bug from a supplied minimal example and propose a test.
- Produce a creative concept while satisfying a fixed list of constraints.

### Specialist prompts

- FRIDAY: generate a small Kotlin function, identify edge cases, and provide unit tests; score by compiling/running the result.
- ULTRON: compare source excerpts and perform a live web-search task; verify that citations are real HTTPS sources and support the claims.
- EDITH: create a dependency-aware plan and verify every deadline/resource constraint; separately test deterministic schedule writes.
- AVA: teach a concept at a specified level and create a short practice exercise with a correct answer key.
- VISION: evaluate OCR, UI element identification, and diagram understanding using both online image input and the local GGUF-plus-projector path.

## Acceptance gates

A candidate is not promoted because it merely loads.

- Quality: it must meet the task-specific quality threshold against the current baseline.
- Stability: no crashes or out-of-memory failures in the repeated test set.
- Memory: leave enough headroom for Android and VELOCITY UI; determine this on-device.
- Speed: user-acceptable latency on the actual phone, measured rather than guessed.
- Storage: keep only selected models; avoid duplicate quantisations.
- Integrity: exact registered SHA-256 verification must pass before model loading.
- Fallback: missing or failed specialist weights must report unavailable rather than claiming specialist-model capability.

## Development benchmark screen

After building and installing the debug APK, the existing development-only activity can be launched explicitly:

```shell
adb shell am start -n app.jarvis/app.jarvis.brain.NativeTestActivity
```

The benchmark screen is a development utility; its measurements are not yet accepted as target-device results. Run it during the final combined phone verification and retain the raw measurements.

## Remaining benchmark work

1. Run the current baseline and each installed specialist candidate on the target phone.
2. Capture load/generation timing, PSS snapshots, stability, thermal behaviour, and output quality.
3. Verify the offline VISION projector/image path using real images.
4. Compare online and offline outputs for the same specialist prompts.
5. Promote or replace candidates only after they clear the acceptance gates.

## Research references

- Qwen3-1.7B GGUF: https://huggingface.co/ggml-org/Qwen3-1.7B-GGUF
- Qwen2.5-Coder-1.5B-Instruct GGUF: https://huggingface.co/Qwen/Qwen2.5-Coder-1.5B-Instruct-GGUF
- SmolLM2-1.7B-Instruct GGUF: https://huggingface.co/HuggingFaceTB/SmolLM2-1.7B-Instruct-GGUF
- Gemma 3 1B IT GGUF: https://huggingface.co/ggml-org/gemma-3-1b-it-GGUF
- SmolVLM-500M-Instruct GGUF: https://huggingface.co/ggml-org/SmolVLM-500M-Instruct-GGUF
- llama.cpp multimodal support: https://github.com/ggml-org/llama.cpp/tree/master/tools/mtmd

Model sizes and upstream availability can change. The catalog's pinned file digest, not a web page's approximate size, is the integrity check used by VELOCITY.
