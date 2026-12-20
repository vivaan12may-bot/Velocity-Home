# VELOCITY offline specialist models

## Installation policy

Offline weights are **opt-in**. The app never downloads model files at startup or when switching assistants. Open **Settings → Offline model library** and install only the specialists that need offline availability.

The library uses the same directory as `LocalBrain`:

```
Context.getExternalFilesDir("models")
```

If that Android-specific directory is unavailable, both components use the app's private `filesDir/models` fallback.

## Safety and storage behavior

- One model component is downloaded at a time across installer instances.
- LocalBrain serializes model installation, removal, loading, and inference under its model lock, so a request cannot map a GGUF while it is being replaced or deleted.
- Installed specialist files can be removed individually from the same library screen to reclaim phone storage; only the selected specialist is unloaded before its files are removed.
- Downloads use HTTPS Hugging Face sources recorded in `OfflineModelCatalog`.
- A download is written to a sibling `.part` file. HTTP range requests resume a partial download when the server supports them. If a stale partial produces HTTP 416, the installer clears it and retries once from the beginning.
- The installer checks the SHA-256 digest before moving a completed file into its final model path. LocalBrain checks the registered digest again before loading a model or projector, and serializes verification against active downloads.
- A digest or known-size mismatch rejects and deletes the corrupt partial file.
- The final move is atomic when the filesystem supports it.
- A 64 MiB free-space margin is reserved in addition to the remaining expected download size.
- VISION installs its GGUF and matching multimodal projector as separate components.
- LocalBrain continues to load one model at a time. The installer does not preload models.
- Model maintenance operations are routed through LocalBrain so they share the same lock as inference; the installer also serializes file verification, installation, and removal across instances.

The app shows approximate download sizes. Actual free space and the server's content length are checked during installation. Users should keep additional free storage available for Android, temporary files, and other apps.

## Registered offline assets

| Specialist | Asset | Approximate size |
|---|---|---:|
| JARVIS | Qwen3 0.6B Q4_K_M | 484 MB |
| ULTRON | Qwen3 1.7B Q4_K_M | 1.28 GB |
| FRIDAY | Qwen2.5-Coder 1.5B Q4_K_M | 1.12 GB |
| AVA | SmolLM2 1.7B Q4_K_M | 1.06 GB |
| EDITH | Gemma 3 1B IT Q4_K_M | 806 MB |
| VISION | SmolVLM 500M Q8_0 + projector | 437 MB + 109 MB |

These are download-file estimates, not RAM requirements or measured on-device performance. Installing all six is not recommended on a storage-constrained phone.

## Runtime behavior

Online specialist inference is attempted first when an OpenRouter credential is configured and the phone can reach the provider directly. No hosted gateway is required. If the direct API path is unavailable, VELOCITY can use the matching local specialist only when its model files are present. It does not substitute another specialist's weights. If a model is missing, the local path reports an explicit unavailable state.

## Maintenance

When changing a model source or quantization:

1. Verify the exact repository file and its SHA-256 from the upstream model repository.
2. Update the asset URL, output path, and digest together in `OfflineModelCatalog`.
3. Keep the output path identical to the matching `SpecialistModelRegistry.ModelSpec` path.
4. Update the catalog tests and the approximate size label in `OfflineModelsActivity`.
5. Run the complete Android unit-test and APK workflow.

Do not commit model weights, provider keys, or user-specific download tokens to this repository.
