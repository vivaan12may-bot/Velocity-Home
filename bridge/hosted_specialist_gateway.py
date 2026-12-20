#!/usr/bin/env python3
"""Minimal phone-facing VELOCITY specialist gateway for hosted HTTPS deployment.

Only /health and /specialist are exposed. The PC bridge's chat, journal, speech,
transcription and filesystem endpoints are deliberately not part of this service.
"""
import hmac
import json
import os
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from threading import BoundedSemaphore

from server import ONLINE_SPECIALIST_MODELS, openrouter_specialist

HOST = os.environ.get("VELOCITY_GATEWAY_HOST", "0.0.0.0")
PORT = int(os.environ.get("PORT", os.environ.get("VELOCITY_GATEWAY_PORT", "8787")))
TOKEN = os.environ.get("JARVIS_TOKEN", "").strip()
MAX_BODY = 8 * 1024 * 1024
MAX_PROMPT_CHARS = 200_000
REQUEST_SLOTS = BoundedSemaphore(4)
ALLOWED_IMAGE_TYPES = {"image/jpeg", "image/png", "image/webp"}


class Handler(BaseHTTPRequestHandler):
    server_version = "VelocitySpecialistGateway/1.0"

    def log_message(self, format, *args):
        # Avoid logging request paths with query data or any user prompt content.
        print("gateway request", self.command, self.path.split("?", 1)[0], args[1] if len(args) > 1 else "")

    def authorised(self):
        supplied = self.headers.get("Authorization", "")
        expected = "Bearer " + TOKEN
        return bool(TOKEN) and hmac.compare_digest(supplied, expected)

    def respond(self, status, payload):
        data = json.dumps(payload, ensure_ascii=False).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(data)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(data)

    def do_GET(self):
        if self.path != "/health":
            self.respond(404, {"error": "not found"})
        elif not self.authorised():
            self.respond(401, {"error": "unauthorised"})
        else:
            self.respond(200, {"ok": True, "service": "velocity-specialist-gateway"})

    def do_POST(self):
        if self.path != "/specialist":
            self.respond(404, {"error": "not found"})
            return
        if not self.authorised():
            self.respond(401, {"error": "unauthorised"})
            return
        raw_length = self.headers.get("Content-Length", "")
        try:
            length = int(raw_length)
        except (TypeError, ValueError):
            self.respond(411, {"error": "content length required"})
            return
        if length <= 0 or length > MAX_BODY:
            self.respond(413, {"error": "request too large"})
            return
        if not REQUEST_SLOTS.acquire(blocking=False):
            self.respond(503, {"error": "gateway busy; retry later"})
            return
        try:
            try:
                body = json.loads(self.rfile.read(length))
            except (json.JSONDecodeError, UnicodeDecodeError):
                self.respond(400, {"error": "invalid JSON"})
                return
            if not isinstance(body, dict):
                self.respond(400, {"error": "invalid request"})
                return

            profile_id = body.get("profile_id")
            prompt = body.get("prompt")
            image = body.get("image_base64")
            mime = body.get("image_mime_type", "image/jpeg")

            if not isinstance(profile_id, str) or profile_id not in ONLINE_SPECIALIST_MODELS:
                self.respond(400, {"error": "unknown specialist"})
                return
            if not isinstance(prompt, str) or not prompt.strip() or len(prompt) > MAX_PROMPT_CHARS:
                self.respond(400, {"error": "invalid prompt"})
                return
            if image is not None and profile_id != "vision":
                self.respond(400, {"error": "image input is reserved for VISION"})
                return
            if image is not None and not isinstance(image, str):
                self.respond(400, {"error": "invalid image input"})
                return
            if not isinstance(mime, str) or mime not in ALLOWED_IMAGE_TYPES:
                self.respond(400, {"error": "unsupported image type"})
                return

            try:
                result = openrouter_specialist(profile_id, prompt, image, mime)
            except ValueError as error:
                self.respond(400, {"error": str(error)})
                return
            except RuntimeError as error:
                self.respond(502, {"error": str(error)})
                return
            except Exception:
                # Keep unexpected provider/client-library details out of the phone response.
                self.respond(502, {"error": "online provider failed"})
                return
            self.respond(200, result)
        finally:
            REQUEST_SLOTS.release()


if __name__ == "__main__":
    if not TOKEN:
        raise SystemExit("JARVIS_TOKEN must be configured as a deployment secret.")
    if not os.environ.get("OPENROUTER_API_KEY", "").strip():
        raise SystemExit("OPENROUTER_API_KEY must be configured as a deployment secret.")
    ThreadingHTTPServer((HOST, PORT), Handler).serve_forever()
