"""Build the portable desktop OCR bundle from pinned npm archives."""

import base64
import json
from pathlib import Path
import subprocess
import sys
import tarfile
import tempfile


def member(archive, name):
    with tarfile.open(archive, "r:gz") as package:
        with package.extractfile("package/" + name) as stream:
            return stream.read()


def bundle(destination):
    destination.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory() as temporary:
        folder = Path(temporary)
        versions = ("tesseract.js@6.0.1", "tesseract.js-core@6.0.0", "@tesseract.js-data/eng@1.0.0")
        packed = subprocess.check_output(
            ["npm", "pack", "--silent", "--json", *versions], cwd=folder, text=True
        )
        engine, core, english = [folder / item["filename"] for item in json.loads(packed)]
        language = base64.b64encode(member(english, "4.0.0_best_int/eng.traineddata.gz")).decode("ascii")
        prelude = (
            'const profilxFetch = self.fetch.bind(self);\n'
            'self.fetch = (url, options) => String(url).endsWith("/eng.traineddata.gz")'
            f' ? Promise.resolve(new Response(Uint8Array.from(atob("{language}"), c => c.charCodeAt(0))))'
            ' : profilxFetch(url, options);\n'
        )
        worker = (
            member(core, "tesseract-core-lstm.wasm.js").decode("utf-8") + "\n" + prelude
            + member(engine, "dist/worker.min.js").decode("utf-8")
        )
        with (destination / "ProfilX-OCR.js").open("w", encoding="utf-8") as output:
            output.write(member(engine, "dist/tesseract.min.js").decode("utf-8"))
            output.write("\nwindow.ProfilXOcrWorker = " + json.dumps(worker) + ";\n")
        notices = [
            (engine, "LICENSE.md"),
            (engine, "dist/tesseract.min.js.LICENSE.txt"),
            (engine, "dist/worker.min.js.LICENSE.txt"),
            (core, "LICENSE"),
        ]
        with (destination / "OCR-LICENSE.txt").open("wb") as output:
            for archive, notice in notices:
                output.write(f"\n{archive.name} / {notice}\n".encode())
                output.write(member(archive, notice))
            output.write(b"\nEnglish model: Tesseract tessdata_best, Apache License 2.0.\n")


if __name__ == "__main__":
    bundle(Path(sys.argv[1]).resolve())
