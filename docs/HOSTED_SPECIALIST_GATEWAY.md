# VELOCITY hosted specialist gateway

This is a separate, minimal deployment target for phone-to-cloud specialist inference.
It exposes only authenticated `GET /health` and `POST /specialist`. It does not expose
the PC bridge's Claude CLI, journal, notes, speech, transcription, or filesystem routes.

## Build and run locally

```powershell
docker build -f bridge/Dockerfile.gateway -t velocity-specialist-gateway .
docker run --rm -p 8787:8787 `
  -e JARVIS_TOKEN="use-a-long-random-secret" `
  -e OPENROUTER_API_KEY="provider-key-from-secret-manager" `
  velocity-specialist-gateway
```

Use a randomly generated token, not the example text. Keep both values in the hosting
provider's secret manager. Never commit them, put them in the APK source, or paste them
into chat. A parent/guardian should handle any provider account and billing setup.

## Deploy

Deploy the image to a provider that supplies HTTPS termination. Configure these secrets:

- `JARVIS_TOKEN`: the same bearer token used by the Android build's `BRIDGE_TOKEN`.
- `OPENROUTER_API_KEY`: provider API key, server-side only.

Set the Android `BRIDGE_URL` build setting to the deployment's HTTPS origin. Do not use
plain HTTP over the public internet. The gateway accepts up to four concurrent inference
requests and rejects oversized bodies. Provider usage is metered; configure provider-side
spending limits and alerts before enabling live requests.

## Health check

Authenticated request:

```http
GET /health
Authorization: Bearer <JARVIS_TOKEN>
```

## Specialist request

The Android client already sends this shape to `/specialist`:

```json
{
  "profile_id": "friday",
  "prompt": "<VELOCITY prompt>"
}
```

Allowed identities are `jarvis`, `ultron`, `friday`, `ava`, `edith`, and `vision`.
VISION may additionally send `image_base64` and `image_mime_type`. The model allowlist
and API-key handling remain in `bridge/server.py`.

## Security boundary and remaining work

- This service is intentionally separate from the PC bridge and exposes no PC-control routes.
- HTTPS must be provided by the deployment platform; the container itself serves HTTP.
- The bearer token is shared with the app build, so use a high-entropy value and rotate it
  by rebuilding the app and updating the deployment secret together.
- This is a first deployable gateway, not proof of live cloud operation. Deployment,
  TLS/domain setup, provider secret configuration, cost controls, and live tests remain
  external release steps.
