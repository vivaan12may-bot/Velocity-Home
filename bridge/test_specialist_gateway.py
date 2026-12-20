import base64
import json
import os
import unittest
from unittest.mock import patch

import server


class _FakeResponse:
    def __init__(self, body):
        self.body = body

    def __enter__(self):
        return self

    def __exit__(self, exc_type, exc, tb):
        return False

    def read(self):
        return json.dumps(self.body).encode("utf-8")


class SpecialistGatewayTests(unittest.TestCase):
    def test_all_six_online_model_assignments_are_unique(self):
        models = list(server.ONLINE_SPECIALIST_MODELS.values())
        self.assertEqual(6, len(models))
        self.assertEqual(6, len(set(models)))

    def test_unknown_profile_is_rejected_before_network_call(self):
        with patch.object(server.urllib.request, "urlopen") as urlopen:
            with self.assertRaises(ValueError):
                server.openrouter_specialist("not-a-profile", "hello")
            urlopen.assert_not_called()

    def test_missing_api_key_fails_closed(self):
        with patch.dict(os.environ, {"OPENROUTER_API_KEY": ""}):
            with patch.object(server.urllib.request, "urlopen") as urlopen:
                with self.assertRaisesRegex(RuntimeError, "not configured"):
                    server.openrouter_specialist("jarvis", "hello")
                urlopen.assert_not_called()

    def test_prompt_roles_are_preserved(self):
        prompt = (
            "<|im_start|>system\nYou are the assistant.<|im_end|>\n"
            "<|im_start|>user\nPrevious conversation.<|im_end|>\n"
            "<|im_start|>assistant\nEarlier answer.<|im_end|>\n"
            "<|im_start|>user\nNew question.<|im_end|>\n"
            "<|im_start|>assistant\n"
        )
        messages = server.prompt_to_messages(prompt)
        self.assertEqual(["system", "user", "assistant", "user"], [m["role"] for m in messages])
        self.assertEqual("You are the assistant.", messages[0]["content"])
        self.assertEqual("New question.", messages[-1]["content"])

    def test_online_request_uses_exact_allowlisted_model_and_server_key(self):
        captured = {}

        def fake_urlopen(request, timeout):
            captured["request"] = request
            captured["timeout"] = timeout
            return _FakeResponse({
                "choices": [{"message": {"content": "Hello from the online brain."}}]
            })

        with patch.dict(os.environ, {"OPENROUTER_API_KEY": "test-server-only-secret"}):
            with patch.object(server.urllib.request, "urlopen", side_effect=fake_urlopen):
                result = server.openrouter_specialist("friday", "Write a small test.")

        request = captured["request"]
        payload = json.loads(request.data.decode("utf-8"))
        self.assertEqual(server.ONLINE_SPECIALIST_MODELS["friday"], payload["model"])
        self.assertEqual("Bearer test-server-only-secret", request.get_header("Authorization"))
        self.assertEqual(90, captured["timeout"])
        self.assertEqual("Hello from the online brain.", result["text"])
        self.assertEqual(server.ONLINE_SPECIALIST_MODELS["friday"], result["model"])
        self.assertEqual("online", result["mode"])

    def test_only_ultron_receives_web_search_tool(self):
        captured = {}

        def fake_urlopen(request, timeout):
            captured["payload"] = json.loads(request.data.decode("utf-8"))
            return _FakeResponse({
                "choices": [{"message": {"content": "Research summary.", "annotations": []}}]
            })

        with patch.dict(os.environ, {"OPENROUTER_API_KEY": "test-key"}):
            with patch.object(server.urllib.request, "urlopen", side_effect=fake_urlopen):
                server.openrouter_specialist("ultron", "Research this topic.")

        self.assertEqual(
            [{"type": "openrouter:web_search", "parameters": {"max_total_results": 5}}],
            captured["payload"]["tools"],
        )

    def test_ultron_source_citations_are_added_as_links(self):
        def fake_urlopen(request, timeout):
            return _FakeResponse({
                "choices": [{
                    "message": {
                        "content": "Evidence-based answer.",
                        "annotations": [{
                            "type": "url_citation",
                            "url_citation": {
                                "url": "https://example.org/source",
                                "title": "Example source",
                            },
                        }],
                    }
                }]
            })

        with patch.dict(os.environ, {"OPENROUTER_API_KEY": "test-key"}):
            with patch.object(server.urllib.request, "urlopen", side_effect=fake_urlopen):
                result = server.openrouter_specialist("ultron", "Research this.")

        self.assertIn("[Example source](https://example.org/source)", result["text"])

    def test_vision_image_is_attached_only_to_vision_request(self):
        captured = {}
        encoded = base64.b64encode(b"small test image").decode("ascii")

        def fake_urlopen(request, timeout):
            captured["payload"] = json.loads(request.data.decode("utf-8"))
            return _FakeResponse({
                "choices": [{"message": {"content": "I can see the supplied image."}}]
            })

        with patch.dict(os.environ, {"OPENROUTER_API_KEY": "test-key"}):
            with patch.object(server.urllib.request, "urlopen", side_effect=fake_urlopen):
                result = server.openrouter_specialist(
                    "vision", "Describe this.", encoded, "image/jpeg"
                )

        user_message = next(m for m in captured["payload"]["messages"] if m["role"] == "user")
        self.assertEqual("text", user_message["content"][0]["type"])
        self.assertEqual("image_url", user_message["content"][1]["type"])
        self.assertTrue(
            user_message["content"][1]["image_url"]["url"].startswith("data:image/jpeg;base64,")
        )
        self.assertIn("supplied image", result["text"])

    def test_image_input_is_rejected_for_non_vision_specialists(self):
        encoded = base64.b64encode(b"small test image").decode("ascii")
        with patch.dict(os.environ, {"OPENROUTER_API_KEY": "test-key"}):
            with patch.object(server.urllib.request, "urlopen") as urlopen:
                with self.assertRaisesRegex(ValueError, "reserved for VISION"):
                    server.openrouter_specialist("friday", "Describe this.", encoded)
                urlopen.assert_not_called()

    def test_oversized_vision_image_is_rejected(self):
        encoded = base64.b64encode(b"x" * (server.MAX_IMAGE_BYTES + 1)).decode("ascii")
        with patch.dict(os.environ, {"OPENROUTER_API_KEY": "test-key"}):
            with patch.object(server.urllib.request, "urlopen") as urlopen:
                with self.assertRaisesRegex(ValueError, "size limit"):
                    server.openrouter_specialist("vision", "Describe this.", encoded)
                urlopen.assert_not_called()


if __name__ == "__main__":
    unittest.main()
