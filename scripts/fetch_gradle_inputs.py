# SPDX-License-Identifier: MPL-2.0
"""Restore the existing Python/Gradle dependencies from their pinned artifacts."""

import hashlib
import tempfile
import urllib.request
from pathlib import Path
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
MAVEN = "https://repo.maven.apache.org/maven2/"
GROUPS = {
    "core-3.5.3.jar": "com/google/zxing/core/3.5.3",
    "alipaysdk-android-15.8.42.aar": "com/alipay/sdk/alipaysdk-android/15.8.42",
    "pdfbox-android-2.0.27.0.aar": "com/tom-roush/pdfbox-android/2.0.27.0",
    **{f"{name}-jdk15to18-1.87.jar": f"org/bouncycastle/{name}-jdk15to18/1.87"
       for name in ("bcpkix", "bcprov", "bcutil")},
}


def restore():
    rows = (ROOT / "gradle/legacy-dependencies.sha256").read_text(encoding="utf-8").splitlines()
    entries = [line.split(maxsplit=1) for line in rows if line.strip()]
    for expected, relative in sorted(entries, key=lambda row: row[1].endswith("/classes.jar")):
        path = ROOT / relative
        if not path.is_file():
            if path.name == "classes.jar":
                with ZipFile(path.with_name("pdfbox-android-2.0.27.0.aar")) as pdfbox:
                    data = pdfbox.read("classes.jar")
            else:
                url = MAVEN + GROUPS[path.name] + "/" + path.name
                with urllib.request.urlopen(url, timeout=90) as response:
                    data = response.read()
            if hashlib.sha256(data).hexdigest() != expected:
                raise RuntimeError(f"Downloaded input digest mismatch: {relative}")
            path.parent.mkdir(parents=True, exist_ok=True)
            with tempfile.NamedTemporaryFile(dir=path.parent, delete=False) as temp:
                temp.write(data)
            staging = Path(temp.name)
            try:
                staging.replace(path)
            finally:
                staging.unlink(missing_ok=True)
        if hashlib.sha256(path.read_bytes()).hexdigest() != expected:
            raise RuntimeError(f"Existing input digest mismatch: {relative}")
    print(f"PASS: {len(entries)} pinned Android build inputs")


if __name__ == "__main__":
    restore()
