import argparse
from hashlib import sha256
import json
from pathlib import Path
import re

root = Path(__file__).resolve().parents[1]
parser = argparse.ArgumentParser(description="Generate metadata for a GitHub Release")
parser.add_argument("--owner", required=True)
parser.add_argument("--apk", type=Path, default=root / "AndroidNotice-debug.apk")
parser.add_argument("--output", type=Path, default=root / ".android-build" / "release" / "update.json")
parser.add_argument("--note", action="append", required=True, dest="notes")
parser.add_argument("--repository", default="AndroidNotice")
args = parser.parse_args()

if not re.fullmatch(r"[A-Za-z0-9](?:[A-Za-z0-9-]{0,38})", args.owner):
    raise SystemExit("Invalid GitHub owner")
gradle = (root / "app" / "build.gradle.kts").read_text(encoding="utf-8")
version_code = int(re.search(r"versionCode\s*=\s*(\d+)", gradle).group(1))
version_name = re.search(r"versionName\s*=\s*\"([^\"]+)\"", gradle).group(1)
if not args.apk.is_file():
    raise SystemExit(f"APK not found: {args.apk}")
tag = f"v{version_name}"
release_url = f"https://github.com/{args.owner}/{args.repository}/releases/tag/{tag}"
metadata = {
    "versionCode": version_code,
    "versionName": version_name,
    "releaseNotes": args.notes,
    "apkUrl": f"https://github.com/{args.owner}/{args.repository}/releases/download/{tag}/AndroidNotice.apk",
    "releaseUrl": release_url,
    "sha256": sha256(args.apk.read_bytes()).hexdigest(),
}
args.output.parent.mkdir(parents=True, exist_ok=True)
args.output.write_text(json.dumps(metadata, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
print(f"RELEASE_METADATA_OK: {args.output}")
print(f"TAG: {tag}")
print(f"APK_ASSET: AndroidNotice.apk")
print(f"SHA256: {metadata['sha256']}")
