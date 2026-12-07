import hashlib
import json
import re
import sys
from pathlib import Path


def main():
    badging, certificates, apk, metadata = map(Path, sys.argv[1:])
    version = dict(
        line.split("=", 1)
        for line in Path("scripts/android-version.properties").read_text().splitlines()
        if line
    )
    package = re.search(
        r"^package: name='([^']+)' versionCode='([0-9]+)' versionName='([^']+)'",
        badging.read_text(),
        re.MULTILINE,
    )
    signers = re.findall(
        r"^Signer #[0-9]+ certificate SHA-256 digest: ([0-9a-fA-F]{64})$",
        certificates.read_text(),
        re.MULTILINE,
    )
    if not re.fullmatch(r"[0-9]{1,5}\.[0-9]{1,5}\.[0-9]{1,5}", version["versionName"]):
        raise SystemExit("Android release versionName must use major.minor.patch.")
    if not package or package.groups() != ("com.profilkesim.pro", version["versionCode"], version["versionName"]):
        raise SystemExit("The APK package and version must match the Android release configuration.")
    if len(signers) != 1:
        raise SystemExit("The APK must have exactly one signing certificate.")
    size = apk.stat().st_size
    if not 0 < size <= 150 * 1024 * 1024:
        raise SystemExit("The APK exceeds the supported update size.")
    with apk.open("rb") as file:
        sha256 = hashlib.file_digest(file, "sha256").hexdigest()
    manifest = {
        "packageName": package.group(1),
        "versionCode": int(version["versionCode"]),
        "versionName": version["versionName"],
        "apkBytes": size,
        "sha256": sha256,
        "signerSha256": signers[0].lower(),
    }
    metadata.write_text(json.dumps(manifest, indent=2) + "\n")


if __name__ == "__main__":
    main()
