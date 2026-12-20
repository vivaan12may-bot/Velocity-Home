# VELOCITY — Project Progress

Last updated: 2026-12-20
Repository: https://github.com/vivaan12may-bot/Velocity-Home
Active PR: https://github.com/vivaan12may-bot/Velocity-Home/pull/12
Active branch: `feature/six-profile-wake-model-runtime`

## Current task: Six independent offline wake-word models

**Goal:** Package six separate wake-word classifiers (Jarvis, Ultron, Friday, EDITH, AVA, Vision), share the on-device feature extractor, and automatically select the matching AI profile when a wake word is detected.

### Completed implementation
- [x] Refactored `WakeWord.kt` to load independent model byte arrays and expose only classifiers that are actually present.
- [x] Added profile-aware wake detection and fail-closed handling when multiple classifiers trigger together.
- [x] Connected wake detections in `VoiceService.kt` to the matching AI profile.
- [x] Added registry unit test for only-present models.
- [x] Added six-profile synthetic speech generation script.
- [x] Added six-model training orchestration and held-out voice evaluation support.
- [x] Added README instructions and Python syntax validation in Android CI.
- [x] Added GitHub Actions workflow to generate datasets, train models, evaluate them, and upload candidate model artifacts.

### Latest execution status
- Follow-up code commit `b5b8ce95a8ec83c697c7ea9aeb8010629b978bd5`: added six-attempt exponential-backoff retries and per-profile minimum-data checks for TTS generation.
- Progress tracker created in commit `9a09ee03321b8f1cf654a829aa2e97a9a444c47c`.
- Training workflow run **50654781427**: **FAILED** during synthetic generation, before training. Edge TTS could not synthesize one clip (`OK Jarvis`, voice `en-IN-PrabhatNeural`) after three retries. No model artifacts were produced by this run. Follow-up run **50655081385** is **IN PROGRESS** on the retry/backoff fix; dataset synthesis is running. Audio tools and Python setup passed. Training and artifact upload are pending.
- Android workflow run **50654781339**: **IN PROGRESS** at the last check. New-head Android run **50655081365** is **IN PROGRESS**; setup, Python syntax checks, SDK setup and package installation passed; pinned llama.cpp restore is currently running, with unit tests/APK build pending. Python syntax and legacy regression steps passed; Android SDK setup completed; unit tests/debug APK build was running.
- Earlier Android run **50654584148**: also reached the unit-test/debug-APK build step; it was not yet confirmed complete at the last check.
- PR #12 head at last check: `7b3ddd392865224f9714e320b57a82709873fafe` (includes the synthesis retry fix and the updated progress tracker). PR is open and unmerged.
- Existing packaged wake asset known to exist: `jarvis.bin`. The other five trained assets have not yet been generated and verified.

### Latest re-check (2026-12-20, evening)
- A progress-only commit triggered another pair of PR checks at head `e4251c43455ab1ea308219bccf18466a22f8b8da`; PR #12 remains open and unmerged.
- Latest training run `50655253010`: setup and FFmpeg installation passed; synthetic dataset generation is still running. Training and artifact upload have not started. Earlier run `50655126060` also remained in synthesis at the check.
- Latest Android run `50655253070`: setup, Python syntax checks, SDK/package setup, and pinned llama.cpp restore passed; unit tests/debug APK build is still running.
- Android run `50655103440` failed in dependency resolution because Maven Central returned HTTP 429 (rate limiting) for multiple Gradle dependencies. This is an external repository throttling failure, not evidence of a Kotlin compile/test failure. The cleanup phase also warned about a missing `.gitmodules` URL for `third_party/llama.cpp`; the pinned source restore step itself had passed. Recheck newer Android runs before deciding whether a repository change is needed.

- Re-polled both active runs: training `50655081385` remains in dataset synthesis; Android `50655081365` remains in pinned llama.cpp restore.
- Inspected `train_all.py`: it trains six separate classifiers, defaults to holding out the final two sorted voice IDs, and verifies each binary is exactly 410,372 bytes. The script itself explicitly says held-out recall/false-clip reports must be reviewed before packaging.
- Training job log endpoint was temporarily unavailable during the re-check; no new training output or artifact can yet be verified.

### Current fixes / next actions
- [x] Made speech generation resilient to individual Edge TTS synthesis failures: six retries with backoff, skip isolated unavailable clips, and fail only if a profile has too little positive or negative data.
- [ ] Re-run training workflow and inspect all six held-out evaluation reports. Latest run `50655253010` is still generating datasets; no model results yet.
- [ ] Verify six output model files exist and each is exactly 410,372 bytes.
- [ ] Review false-clip and held-out recall metrics; do not package models that fail the evaluation gate.
- [ ] Ensure model assets are included in Android build and verify APK size impact.
- [ ] Confirm Android unit tests and debug APK build pass on the latest PR head. One run failed due Maven Central HTTP 429; latest run `50655253070` is still executing the build step.
- [ ] Update PR description/status to match verified results.
- [ ] Merge PR #12 into `main` only after all required checks and model validation pass.

## Constraints and honest status
- Model generation currently uses Edge TTS and therefore requires internet during training. Runtime inference is intended to be on-device/offline.
- Synthetic speech is bootstrap data, not proof of robust recognition for every real speaker, accent, microphone, or environment.
- No personal voice recording is required.
- Do not claim the six-model feature is complete until six independent model assets are generated, evaluated, packaged, and Android CI passes.
- Do not merge while training or required CI checks are failing or incomplete.

## Continuation instructions
Read this file first, then inspect the current PR #12 head and latest GitHub Actions runs before making changes. Update this file after every meaningful code change, workflow execution, test run, CI result, artifact validation, or merge-state change. Preserve the verified/unverified distinction. Continue the task without asking the user to repeat the project requirements.


### Latest re-check (2026-12-20, 17:26 UTC)
- Confirmed PR #12 head remains `a3ec7767e54443e87b8efae54b253a883d1ff4c6`; PR remains open and unmerged.
- Android workflow run `50655567255` completed **failure**. Python syntax and legacy regression tests passed, as did Java/Android SDK setup and pinned llama.cpp restore. The Android build then failed during Gradle dependency resolution because Maven Central returned HTTP 429 for multiple dependencies. This run did not establish a Kotlin compile or unit-test failure.
- Training workflow run `50655567238` remains **in progress** at synthetic dataset generation; training and artifact upload are still pending. Its live job-log endpoint currently returns a temporary BlobNotFound response, so dataset progress cannot be independently inspected yet.
- No newly trained models, evaluation report, or model artifacts have been verified. The five additional model assets remain outstanding.

### Next actions after this check
- [ ] Continue monitoring training run `50655567238`; inspect its completed logs, report, and artifact when available.
- [ ] Resolve or retry Android CI after Maven Central rate limiting clears; do not interpret dependency-download failure as a source-code pass.
- [ ] Validate all six model files and held-out metrics before packaging.
