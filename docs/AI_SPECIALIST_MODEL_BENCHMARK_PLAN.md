# VELOCITY Specialist Model Benchmark Plan

Status: candidate shortlist only. No new weights are downloaded or activated by this plan.

## Device and runtime constraints

- Primary target: OPPO CPH2731, Android 16, 8 GB RAM.
- Inference backend: the repository's bundled llama.cpp native library, CPU path.
- Current runtime settings: context 1024, 2 threads, maximum 128 generated tokens.
- Current baseline: `Qwen3-0.6B-Q4_K_M.gguf` (approximately 378 MB in the existing project setup).
- The native layer currently keeps one global model/context pair. Model switching unloads the previous model.
- The current JNI API accepts text prompts only. `CMakeLists.txt` sets `LLAMA_BUILD_MTMD=OFF`; VISION is not an image-capable runtime yet.

Do not assume a model is suitable from its parameter count or GGUF file size alone. Runtime memory also includes context/KV cache, compute buffers, Android, and the rest of VELOCITY.

## Candidate shortlist

Candidate install locations relative to the app's private models directory:
- Shared general model: `models/Qwen3-1.7B-Q4_K_M.gguf`.
- FRIDAY coding model: `models/friday/Qwen2.5-Coder-1.5B-Instruct-Q4_K_M.gguf`.
- Existing fallback remains `models/Qwen3-0.6B-Q4_K_M.gguf`.

JARVIS, ULTRON, EDITH and AVA resolve to the same general-model file. FRIDAY resolves to its coding candidate. If a candidate is missing or fails to load, the runtime attempts the known baseline.

The sizes below are published GGUF file sizes, not measured Android RAM requirements or speed claims.

| Role | Candidate | Quantisation / file size | Why it is shortlisted |
|---|---|---:|---|
| General brain for JARVIS, EDITH and AVA | Qwen3-1.7B GGUF | Q4_K_M / 1.28 GB | A practical quality-upgrade candidate over the current 0.6B baseline. |
| Coding specialist FRIDAY | Qwen2.5-Coder-1.5B-Instruct GGUF | Q4_K_M / 1.12 GB | A code-specialised instruction model with a size near the general candidate. |
| Visual specialist VISION | SmolVLM-500M-Instruct GGUF plus projector | Q8_0 / 437 MB + 109 MB projector | Small multimodal candidate to evaluate first after the native multimodal path is implemented. |
| Visual quality comparison | Qwen2.5-VL-3B-Instruct GGUF | Q4_K_M / 1.93 GB, projector additional | Larger comparison candidate; do not install until memory headroom is measured. |

Official model pages:
- Qwen3-1.7B GGUF: https://huggingface.co/ggml-org/Qwen3-1.7B-GGUF
- Qwen2.5-Coder-1.5B-Instruct GGUF: https://huggingface.co/Qwen/Qwen2.5-Coder-1.5B-Instruct-GGUF
- SmolVLM-500M-Instruct GGUF: https://huggingface.co/ggml-org/SmolVLM-500M-Instruct-GGUF
- Qwen2.5-VL-3B-Instruct GGUF: https://huggingface.co/ggml-org/Qwen2.5-VL-3B-Instruct-GGUF

## Hybrid role allocation

Avoid storing multiple copies of the same general-purpose weights.

- JARVIS: general model + coordinator logic.
- EDITH: same general model initially, paired with deterministic planning/task logic.
- AVA: same general model initially, with creative and learning instructions.
- ULTRON: same general model initially, paired with a real retrieval/search-and-source pipeline. A model file alone does not provide live internet research.
- FRIDAY: separate code-specialised model candidate.
- VISION: separate vision-language model plus its required projector and image-input pipeline.

This gives specialist behaviour where tools or model strengths justify it, without duplicating identical model files.

## Benchmark protocol

Run every candidate on the same phone, plugged/unplugged state recorded, with background apps closed consistently. Keep the same prompt set, context size, thread count and generation cap for comparisons.

Record:
1. Exact model file, quantisation, SHA-256 and file size.
2. Model load time.
3. Android process PSS before load, after load and after generation; note that PSS is not a full peak-RAM measurement.
4. Full-response latency and generated token count; calculate generated tokens/second from the native generation timing logs.
5. Whether the app stalls, crashes, is killed, or reports allocation errors.
6. Device temperature/thermal throttling observations across repeated runs.
7. Quality scores for correctness, instruction following, reasoning, code correctness, and factual discipline.

Use at least three repeated runs per prompt after one warm-up run. Keep raw outputs; do not score only by impression.

### Shared quality prompts

- Multi-step arithmetic with a checkable final result.
- A logic problem with several constraints.
- Summarise a supplied passage and separate explicit facts from unsupported inference.
- Build a schedule under fixed time, dependency and resource constraints.
- Explain a Kotlin/Android bug from a supplied minimal example and propose a test.
- Produce a creative concept while satisfying a fixed list of constraints.

### Specialist prompts

- FRIDAY: generate a small Kotlin function, identify edge cases, and provide unit tests; score by compiling/running the result, not prose quality.
- ULTRON: compare two supplied source excerpts, identify agreement/disagreement, and cite only evidence actually present. Live web research is separately tested after a retrieval tool exists.
- EDITH: create a dependency-aware plan and verify every deadline/resource constraint.
- AVA: teach a concept at a specified level and create a short practice exercise with a correct answer key.
- VISION: evaluate OCR, UI element identification and diagram understanding only after image tensors/projector input are actually wired into JNI.

## Acceptance gates

A candidate is not promoted because it merely loads.

- Quality: it must beat the current Qwen3-0.6B baseline on its intended task set.
- Stability: no crashes/OOM in the repeated test set.
- Memory: leave enough headroom for Android and VELOCITY UI; determine this on-device.
- Speed: user-acceptable latency on the actual phone, measured rather than guessed.
- Storage: keep only chosen models; do not retain duplicate quantisations.
- Fallback: missing or failed specialist weights must return to the known baseline without claiming specialist-model capability.

## Running the development benchmark screen

After building and installing the debug APK, launch the existing development-only activity explicitly:

```shell
adb shell am start -n app.jarvis/app.jarvis.brain.NativeTestActivity
```

The screen runs the standard text-only suite on a worker thread and displays model status, load time, generation time, process PSS snapshots and output previews. It does not alter the VELOCITY home screen or chat UI. Ensure the existing baseline GGUF is present; absent candidates will be reported as baseline fallbacks.

## Next engineering tasks

1. Use `BrainBenchmark.standardSuite()` and `BrainBenchmark.run(...)` from a worker thread to record load/generation timing and process PSS snapshots.
2. Run the current baseline on the phone to establish measurements.
3. Evaluate Qwen3-1.7B and Qwen2.5-Coder-1.5B candidates.
4. Select the smallest model that clears quality, stability, memory and latency gates.
5. Implement and test the llama.cpp `libmtmd` path separately before enabling VISION.
6. Build ULTRON's actual online retrieval/source pipeline and EDITH's deterministic planning actions; these are tool/runtime work, not model downloads.

## Research notes

- The Qwen model pages publish the GGUF variants and model details; the sizes above are file sizes from those pages.
- llama.cpp documents multimodal input through `libmtmd`, including separate projector files for some models. This repository currently disables that build path, so the model alone is insufficient for VISION.
- All candidate sizes and capabilities must be rechecked against the exact pinned llama.cpp revision bundled in this repository before integration.
