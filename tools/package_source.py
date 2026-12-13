from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile

root = Path(__file__).resolve().parents[1]
output = root / "AndroidNotice-source.zip"
excluded_dirs = {".git", ".gradle", ".toolchain", ".android-build", ".idea", "build", "reference"}
excluded_files = {"local.properties", output.name}
with ZipFile(output, "w", ZIP_DEFLATED) as archive:
    for path in sorted(root.rglob("*")):
        if not path.is_file():
            continue
        relative = path.relative_to(root)
        if any(part in excluded_dirs for part in relative.parts):
            continue
        if path.name in excluded_files or path.suffix in {".zip", ".apk"}:
            continue
        archive.write(path, Path("AndroidNotice") / relative)
print(f"SOURCE_ZIP_OK: {output} ({output.stat().st_size} bytes)")
