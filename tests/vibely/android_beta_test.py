import json
from io import BytesIO
from pathlib import Path
import sys
import unittest
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[2]/"scripts"))
import android_beta as beta


class BetaTests(unittest.TestCase):
    def test_rejects_untrusted_shapes_before_network(self):
        for origin in ("http://api.example.com", "https://admin@api.example.com",
                       "https://api.example.com/path", "https://api.example.com?key=1",
                       "https://localhost", "https://127.0.0.1", 'https://a.example.com"'):
            with self.subTest(origin=origin), self.assertRaises(ValueError):
                beta.validate_origin(origin)

    @patch("android_beta.build_opener")
    def test_checks_identity_and_auth_project(self, opener):
        origin = "https://vibely.example.com"
        for url in (beta.PROJECT, beta.PROJECT + ".other.org", None):
            payload = {"supabaseUrl": url, "publishableKey": "sb_publishable_example"}
            opener.return_value.open.side_effect = [BytesIO(b"Vibely"),BytesIO(json.dumps(payload).encode())]
            if url == beta.PROJECT:
                beta.preflight(origin)
            else:
                with self.assertRaises(ValueError):
                    beta.preflight(origin)
        opener.return_value.open.side_effect = [BytesIO(b"Other")]
        with self.assertRaises(ValueError):
            beta.preflight(origin)


if __name__ == "__main__":
    unittest.main()
