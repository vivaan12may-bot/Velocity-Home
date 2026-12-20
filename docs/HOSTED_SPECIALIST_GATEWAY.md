# VELOCITY hosted specialist gateway

This is a separate, minimal deployment target for phone-to-cloud specialist inference.
It exposes only authenticated `GET /health` and `POST /specialist`. It does not expose
the PC bridge's chat, journal, notes, speech, transcription, or filesystem routes.

## Build and run locally

```powershell
docker build -f bridge/Dockerfile.gateway -t velocity-specialist-gateway .
docker run --rm -p 8787:8787 `
  -e JARVIS_TOKEN="use-a-long-random-secret" `
  -e OPENROUTER_API_KEY="provider-key-from-secret-manager" `
  velocity-specialist-gateway
```

Use a randomly generated token, not the example text. Keep both values in the hosting
provider's secret manager. Never commit them or paste them into chat. A parent/guardian
should handle any provider account and billing setup.

## Android configuration

The Android app reads settings from the private `app/src/main/assets/config.json`
when that file exists; otherwise it uses the tracked `config.example.json`.

Keep the two endpoints separate:

- `bridgeUrl`: optional PC bridge origin for existing PC features such as journal sync,
  news, speech, transcription and legacy chat.
- `specialistGatewayUrl`: hosted HTTPS origin for online specialist inference, for example
  `https://your-deployment.example` (no trailing slash).

The Android specialist client calls `/health` and `/specialist` on
`specialistGatewayUrl`. For backwards compatibility, if `specialistGatewayUrl` is absent
from an older private config, it falls back to `bridgeUrl`. A new install should set the
specialist gateway explicitly and should not point `bridgeUrl` at the specialist-only
gateway, because that gateway intentionally does not implement PC bridge routes.

The current build reads `bridge/.token` into `BuildConfig.BRIDGE_TOKEN`. The hosted
deployment's `JARVIS_TOKEN` must match that build-time token. Keep `bridge/.token` out
of Git and rebuild the APK after rotating it. Do not put the OpenRouter key in Android.

**Important security limitation:** a bearer token compiled into an APK can be extracted
from the app package. This shared-token arrangement is suitable only for controlled
development/testing, not a hardened public service. Before public production use, replace
it with per-device credentials and revocation/rate-limit controls. Do not treat HTTPS alone
as a solution to client-token extraction.

## Deploy

Deploy the image to a provider that supplies HTTPS termination. Configure these secrets:

- `JARVIS_TOKEN`: must match the build-time `BRIDGE_TOKEN` described above.
- `OPENROUTER_API_KEY`: provider API key, server-side only.

Do not use plain HTTP over the public internet. The gateway accepts up to four concurrent
inference requests and rejects oversized bodies. Provider usage is metered; configure
provider-side spending limits and alerts before enabling live requests.

## Health check

Authenticated request:

```http
GET /health
Authorization: Bearer <JARVIS_TOKEN>
```

## Specialist request

The Android client sends this shape to `/specialist`:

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

- This service is separate from the PC bridge and exposes no PC-control routes.
- HTTPS must be provided by the deployment platform; the container itself serves HTTP.
- The gateway foundation is implemented, but deployment, domain/TLS setup, provider secret
  configuration, spending controls, and live provider/device tests remain release tasks.
- The current shared APK bearer token is extractable; per-device authentication is required
  before treating the service as production-hardened.
