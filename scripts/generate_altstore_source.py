#!/usr/bin/env python3
"""Write the AltStore/SideStore source that offers the newest iPhone build of Lanfy.

The iPhone workflow publishes it in the `iphone` release, so the source URL never changes:
https://github.com/Lzdeveloperbr/Metrolist/releases/download/iphone/lanfy-altstore.json.
"""

import argparse
import datetime
import json
from pathlib import Path

BUNDLE_ID = "com.lzdeveloper.lanfy"
MIN_OS_VERSION = "15.0"
RELEASE_TAG = "iphone"


def source(repository: str, version: str, ipa: Path, date: str) -> dict:
    raw = f"https://raw.githubusercontent.com/{repository}/{RELEASE_TAG}"
    icon = f"{raw}/iosApp/Assets.xcassets/AppIcon.appiconset/AppIcon.png"
    return {
        "name": "Lanfy",
        "identifier": "com.lzdeveloper.lanfy.source",
        "iconURL": icon,
        "website": f"https://github.com/{repository}",
        "apps": [
            {
                "name": "Lanfy",
                "bundleIdentifier": BUNDLE_ID,
                "developerName": "Lzdeveloperbr",
                "subtitle": "Suas músicas, do seu jeito",
                "localizedDescription": "Lanfy toca as músicas do YouTube Music. Feito a partir do Metrolist, com código aberto (GPL-3.0).",
                "iconURL": icon,
                "tintColor": "1ED760",
                "versions": [
                    {
                        "version": version,
                        "date": date,
                        "downloadURL": f"https://github.com/{repository}/releases/download/{RELEASE_TAG}/{ipa.name}",
                        "size": ipa.stat().st_size,
                        "minOSVersion": MIN_OS_VERSION,
                    }
                ],
            }
        ],
    }


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("repository")
    parser.add_argument("version")
    parser.add_argument("ipa", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    date = datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%d")
    content = json.dumps(source(args.repository, args.version, args.ipa, date), indent=2, ensure_ascii=False)
    args.output.write_text(content + "\n", encoding="utf-8")
