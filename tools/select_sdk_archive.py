from pathlib import Path
import sys
import xml.etree.ElementTree as ET

root = ET.parse(Path(sys.argv[1])).getroot()
for package in root.iter():
    if not package.tag.endswith("remotePackage") or package.get("path") != "cmdline-tools;latest":
        continue
    for archive in package.iter():
        if not archive.tag.endswith("archive"):
            continue
        host_os = next((x.text for x in archive.iter() if x.tag.endswith("host-os")), None)
        if host_os != "windows":
            continue
        complete = next(x for x in archive if x.tag.endswith("complete"))
        url = next(x.text for x in complete.iter() if x.tag.endswith("url"))
        size = next(x.text for x in complete.iter() if x.tag.endswith("size"))
        checksum = next(x.text for x in complete.iter() if x.tag.endswith("checksum"))
        print(f"https://dl.google.com/android/repository/{url}\n{checksum}\n{size}")
        sys.exit(0)
raise SystemExit("Windows cmdline-tools;latest archive not found")
