import tempfile
import unittest
from pathlib import Path

from generate_altstore_source import BUNDLE_ID, source


class GenerateAltStoreSourceTest(unittest.TestCase):
    def test_points_at_the_iphone_release_ipa(self):
        with tempfile.TemporaryDirectory() as directory:
            ipa = Path(directory) / "Lanfy.ipa"
            ipa.write_bytes(b"x" * 42)
            app = source("Lzdeveloperbr/Metrolist", "14.2.22", ipa, "2026-12-25")["apps"][0]
            self.assertEqual(BUNDLE_ID, app["bundleIdentifier"])
            self.assertEqual(
                {
                    "version": "14.2.22",
                    "date": "2026-12-25",
                    "downloadURL": "https://github.com/Lzdeveloperbr/Metrolist/releases/download/iphone/Lanfy.ipa",
                    "size": 42,
                    "minOSVersion": "15.0",
                },
                app["versions"][0],
            )


if __name__ == "__main__":
    unittest.main()
