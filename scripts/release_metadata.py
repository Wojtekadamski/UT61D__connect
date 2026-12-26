#!/usr/bin/env python3
"""Create updater metadata only from a successfully verified release APK."""
import hashlib
import json
import re
import sys
import struct
from pathlib import Path
from zipfile import ZipFile

apk, badging, signature, output = map(Path, sys.argv[1:])
badging_report = badging.read_text()
package = re.search(r"^package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'",
                    badging_report, re.MULTILINE)
assert package, "Could not read APK version"
assert package[1] == "com.wadamski.ut61dconnect", "Unexpected package"
code, version = int(package[2]), package[3]
assert 0 < code <= 2**31 - 1
assert re.fullmatch(r"[0-9]+(?:\.[0-9]+){1,2}(?:-beta\.[1-9][0-9]*)?", version)
report = signature.read_text()
assert re.search(r"^Number of signers:\s*1\s*$", report, re.MULTILINE), "Expected exactly one signer"
# Build Tools 37+ reports 'V3.0 Signer:' instead of 'Signer #1'.
signers = re.findall(
    r"^(?:Signer #\d+|V\d+(?:\.\d+)? Signer:) certificate SHA-256 digest:\s*([0-9a-fA-F:]+)",
    report, re.MULTILINE)
fingerprints = {value.replace(":", "").lower() for value in signers}
assert len(fingerprints) == 1, "Expected exactly one signing certificate"
signer = fingerprints.pop()
assert re.fullmatch(r"[0-9a-f]{64}", signer)
size = apk.stat().st_size
assert 0 < size <= 100 * 1024 * 1024
# Release builds can shorten resource ZIP paths. Resolve the actual application
# icons from the compiled resource table via aapt2 badging, not source filenames.
icons = dict(re.findall(r"^application-icon-(\d+):'([^']+)'", badging_report, re.MULTILINE))
launchable = re.search(r"^launchable-activity: name='com\.wadamski\.ut61dconnect\.MainActivity'\s+label='[^']*'\s+icon='([^']+)'", badging_report, re.MULTILINE)
assert launchable and launchable[1] in icons.values(), "Launcher icon missing"
with ZipFile(apk) as ar:
    for density, dimension in (("160", 48), ("240", 72), ("320", 96), ("480", 144), ("640", 192)):
        path = icons[density]
        data = ar.read(path)
        assert data.startswith(b"\x89PNG\r\n\x1a\n"), (density, "not PNG")
        assert struct.unpack_from(">II", data, 16) == (dimension, dimension), (density, "unexpected size")

sha = hashlib.sha256(apk.read_bytes()).hexdigest()
output.write_text(json.dumps({
    "versionCode": code,
    "versionName": version,
    "sha256": sha,
    "signerSha256": signer,
    "sizeBytes": size,
}, indent=2) + "\n")
