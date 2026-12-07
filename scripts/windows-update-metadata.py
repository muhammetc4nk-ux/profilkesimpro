import base64
import hashlib
import json
from pathlib import Path
import re
import subprocess
import sys
from tempfile import TemporaryDirectory


def main():
    exe, key, manifest = map(Path, sys.argv[1:])
    code, version = Path("desktop/windows/VERSION").read_text().split()
    if not re.fullmatch(r"[0-9]{1,5}\.[0-9]{1,5}\.[0-9]{1,5}", version) or int(code) <= 0:
        raise SystemExit("Invalid Windows release version")
    expected = re.search(
        r'const releaseKey = "([a-f0-9]{64})"', Path("desktop/windows/update.go").read_text()
    ).group(1)
    public_key = subprocess.check_output([
        "openssl", "pkey", "-in", key, "-pubout", "-outform", "DER"
    ])
    if public_key.hex() != "302a300506032b6570032100" + expected:
        raise SystemExit("Windows update key does not match the application")
    size = exe.stat().st_size
    if not 0 < size <= 30 * 1024 * 1024:
        raise SystemExit("Invalid Windows installer size")
    with exe.open("rb") as file:
        digest = hashlib.file_digest(file, "sha256").hexdigest()
    data = json.dumps({
        "versionCode": int(code),
        "versionName": version,
        "exeBytes": size,
        "sha256": digest,
    }).encode()
    with TemporaryDirectory() as temp:
        payload = Path(temp) / "release.json"
        payload.write_bytes(data)
        signature = subprocess.check_output([
            "openssl", "pkeyutl", "-sign", "-rawin", "-inkey", key, "-in", payload
        ])
    manifest.write_text(json.dumps({
        "data": base64.b64encode(data).decode(),
        "signature": base64.b64encode(signature).decode(),
    }) + "\n")


if __name__ == "__main__":
    main()
