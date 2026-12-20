# Hosted specialist gateway — retired from the Android runtime

VELOCITY no longer requires or uses a hosted specialist gateway for online AI inference.

The Android app now calls OpenRouter directly over HTTPS using the model ID registered for the selected specialist. The account owner enters the API key in **Settings → Online AI connection**. The app encrypts the credential at rest with Android Keystore-backed AES-GCM storage.

- No Render, Oracle Cloud, Cloud Run, Docker deployment, public gateway URL, or always-on PC is needed for specialist inference.
- The optional `bridgeUrl` remains for separate legacy PC features only.
- The older `bridge/hosted_specialist_gateway.py` and Docker/test files are retained temporarily as unused development artifacts; they are not part of the Android request path and do not need deployment.
- Provider usage is metered according to the account and model. The account owner should configure provider-side limits and alerts before enabling online calls.
- The credential is not compiled into the APK or source tree. Android Keystore protects it at rest, but a compromised running app can still access it; this is not a substitute for account security and usage limits.

See `docs/AI_DUAL_BRAIN_ARCHITECTURE.md` for the active direct-API and offline-fallback flow.
