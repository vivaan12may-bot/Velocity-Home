import json
import threading
import unittest
from http.client import HTTPConnection
from unittest.mock import patch
from http.server import ThreadingHTTPServer

import hosted_specialist_gateway as gateway


class HostedGatewayHttpTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.server = ThreadingHTTPServer(("127.0.0.1", 0), gateway.Handler)
        cls.thread = threading.Thread(target=cls.server.serve_forever, daemon=True)
        cls.thread.start()
        cls.port = cls.server.server_address[1]

    @classmethod
    def tearDownClass(cls):
        cls.server.shutdown()
        cls.server.server_close()
        cls.thread.join(timeout=2)

    def request(self, method, path, body=None, token="test-token"):
        connection = HTTPConnection("127.0.0.1", self.port, timeout=3)
        payload = None if body is None else json.dumps(body)
        headers = {"Authorization": "Bearer " + token}
        if payload is not None:
            headers["Content-Type"] = "application/json"
        connection.request(method, path, body=payload, headers=headers)
        response = connection.getresponse()
        result = response.status, json.loads(response.read().decode("utf-8"))
        connection.close()
        return result

    def test_health_requires_bearer_token(self):
        with patch.object(gateway, "TOKEN", "test-token"):
            status, _ = self.request("GET", "/health", token="wrong")
            self.assertEqual(401, status)
            status, body = self.request("GET", "/health")
            self.assertEqual(200, status)
            self.assertTrue(body["ok"])

    def test_unknown_routes_are_not_exposed(self):
        with patch.object(gateway, "TOKEN", "test-token"):
            status, _ = self.request("GET", "/journal")
            self.assertEqual(404, status)
            status, _ = self.request("POST", "/chat", {"message": "hello"})
            self.assertEqual(404, status)

    def test_specialist_route_calls_allowlisted_core(self):
        expected = {"text": "Friday result", "model": "anthropic/claude-sonnet-5.5", "mode": "online"}
        with patch.object(gateway, "TOKEN", "test-token"), patch.object(
            gateway, "openrouter_specialist", return_value=expected
        ) as call:
            status, body = self.request(
                "POST", "/specialist",
                {"profile_id": "friday", "prompt": "Write a test."}
            )
        self.assertEqual(200, status)
        self.assertEqual(expected, body)
        call.assert_called_once_with("friday", "Write a test.", None, "image/jpeg")

    def test_unknown_specialist_is_rejected(self):
        with patch.object(gateway, "TOKEN", "test-token"), patch.object(
            gateway, "openrouter_specialist"
        ) as call:
            status, body = self.request(
                "POST", "/specialist",
                {"profile_id": "unknown", "prompt": "hello"}
            )
        self.assertEqual(400, status)
        self.assertEqual("unknown specialist", body["error"])
        call.assert_not_called()

    def test_non_string_prompt_is_rejected_without_provider_call(self):
        with patch.object(gateway, "TOKEN", "test-token"), patch.object(
            gateway, "openrouter_specialist"
        ) as call:
            status, body = self.request(
                "POST", "/specialist",
                {"profile_id": "jarvis", "prompt": ["unexpected", "array"]}
            )
        self.assertEqual(400, status)
        self.assertEqual("invalid prompt", body["error"])
        call.assert_not_called()

    def test_non_string_image_and_mime_are_rejected(self):
        with patch.object(gateway, "TOKEN", "test-token"), patch.object(
            gateway, "openrouter_specialist"
        ) as call:
            status, body = self.request(
                "POST", "/specialist",
                {"profile_id": "vision", "prompt": "Inspect this.", "image_base64": [], "image_mime_type": []}
            )
        self.assertEqual(400, status)
        self.assertEqual("invalid image input", body["error"])
        call.assert_not_called()

    def test_unsupported_image_mime_is_rejected(self):
        with patch.object(gateway, "TOKEN", "test-token"), patch.object(
            gateway, "openrouter_specialist"
        ) as call:
            status, body = self.request(
                "POST", "/specialist",
                {"profile_id": "vision", "prompt": "Inspect this.", "image_base64": "YWJj", "image_mime_type": "text/plain"}
            )
        self.assertEqual(400, status)
        self.assertEqual("unsupported image type", body["error"])
        call.assert_not_called()

    def test_unexpected_provider_exception_returns_generic_gateway_error(self):
        with patch.object(gateway, "TOKEN", "test-token"), patch.object(
            gateway, "openrouter_specialist", side_effect=OSError("private internal detail")
        ):
            status, body = self.request(
                "POST", "/specialist",
                {"profile_id": "jarvis", "prompt": "Hello."}
            )
        self.assertEqual(502, status)
        self.assertEqual({"error": "online provider failed"}, body)


if __name__ == "__main__":
    unittest.main()
