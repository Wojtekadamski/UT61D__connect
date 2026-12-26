#!/usr/bin/env python3
"""Create updater metadata only from a successfully verified release APK."""
import hashlib
import json
import re
import sys
from pathlib import Path
from zipfile import ZipFile

apk, badging, signature, output = map(Path, sys.argv[1:])
package = re.search(r"^package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'",
                    badging.read_text(), re.MULTILINE)
assert package, "Could not read APK version"
assert package[1] == "com.wadamski.ut61dconnect", "Unexpected package"
code, version = int(package[2]), package[3]
assert 0 < code <= 2**31 - 1
assert re.fullmatch(r"[0-9]+(?:\.[0-9]+){1,2}", version)
signers = re.findall(r"^Signer #\d+ certificate SHA-256 digest:\s*([0-9a-fA-F:]+)",
                     signature.read_text(), re.MULTILINE)
assert len(signers) == 1, "Expected exactly one signer"
signer = signers[0].replace(":", "").lower()
assert re.fullmatch(r"[0-9a-f]{64}", signer)
size = apk.stat().st_size
assert 0 < size <= 100 * 1024 * 1024
with ZipFile(apk) as ar:
    names = set(ar.namelist())
    for name in ("ut61d_launcher", "ut61d_launcher_round"):
        for density in ("mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi"):
            assert f"res/mipmap-{density}-v4/{name}.png" in names, (density, name)
sha = hashlib.sha256(apk.read_bytes()).hexdigest()
output.write_text(json.dumps({
    "versionCode": code,
    "versionName": version,
    "sha256": sha,
    "signerSha256": signer,
    "sizeBytes": size,
}, indent=2) + "\n")
