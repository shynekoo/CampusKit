# SPDX-License-Identifier: MPL-2.0
"""Build a channel with the Gradle Wrapper and optionally sign it on a controlled host."""

import argparse
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

from build_preview import ROOT, check_version_code, check_version_name
from check_release import EXPECTED_PACKAGE, EXPECTED_SIGNER_SHA256, require_new_github_version, sha256_file
from fetch_gradle_inputs import restore
from gradle_support import check_candidate

VARIANTS = {"beta": "campusBeta", "release": "campusRelease"}


def release_versions():
    config = json.loads((ROOT / "release-versions.json").read_text(encoding="utf-8"))
    for channel in VARIANTS:
        entry = config[channel]
        if check_version_name(entry["version"], channel == "beta") != entry["version"]:
            raise RuntimeError("版本名不能包含首尾空白")
        if type(entry["versionCode"]) is not int or not 1 <= entry["versionCode"] <= 2099999998:
            raise RuntimeError("版本号无效，或没有预留内部构建编号")
        notes = entry.get("notes")
        if not isinstance(notes, list) or not notes or any(not isinstance(note, str) or not note.strip()
                                                           for note in notes):
            raise RuntimeError(f"{channel} 需要独立的更新日志")
    if config["release"]["versionCode"] <= config["beta"]["versionCode"]:
        raise RuntimeError("正式版 versionCode 必须高于预览版")
    return config


def git(*args):
    return subprocess.check_output(["git", *args], cwd=ROOT, text=True).strip()


def write_json(path, data):
    path.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def signing_inputs():
    raw_key = os.environ.get("CAMPUSKIT_KEYSTORE")
    if not raw_key or not os.environ.get("QZXY_KS_PASS"):
        raise RuntimeError("发行签名需要受控主机上的密钥库与签名口令")
    key = Path(raw_key).resolve()
    if ROOT in key.parents or not key.is_file():
        raise RuntimeError("发行密钥库必须存在于仓库外")
    if git("status", "--porcelain", "--untracked-files=all"):
        raise RuntimeError("发行构建需要干净的源码检出")
    return key


def verify_signature(apk, android_tools):
    signer = ["java", "-jar", android_tools / "lib/apksigner.jar"]
    result = subprocess.run(signer + ["verify", "--verbose", "--print-certs",
                                      "--min-sdk-version", "24", apk],
                            text=True, capture_output=True, check=True)
    for scheme in ("v2", "v3"):
        if not re.search(rf"^Verified using {scheme} scheme .*: true$", result.stdout, re.M):
            raise RuntimeError(f"APK 缺少 {scheme} 签名")
    if re.findall(r"Signer #\d+ certificate SHA-256 digest:\s*([0-9a-f]{64})",
                  result.stdout) != [EXPECTED_SIGNER_SHA256]:
        raise RuntimeError("APK 签名证书与发行基线不一致")


def build(channel, output, sign, offline=False, *, beta_candidate=False):
    if beta_candidate and channel != "beta":
        raise RuntimeError("分渠道版本复核仅用于日常 Beta 签名候选")
    entry = release_versions()[channel]
    version, code = entry["version"], entry["versionCode"]
    check_version_code(code, allowed_lower=False, existing_version=None if sign else version)
    key = signing_inputs() if sign else None
    # Daily Beta candidates recheck each official online channel before its first write.
    if sign and not beta_candidate:
        with tempfile.TemporaryDirectory(prefix="campuskit-version-") as staging:
            require_new_github_version(version, code, Path(staging) / "remote.json")
    commit = git("rev-parse", "HEAD")
    sdk = Path(os.environ.get("QZXY_ANDROID_SDK") or os.environ.get("ANDROID_HOME")
               or ROOT / "tools/android-sdk").resolve()
    env = dict(os.environ, ANDROID_HOME=str(sdk), QZXY_ANDROID_SDK=str(sdk),
               PYTHONUTF8="1", PYTHONDONTWRITEBYTECODE="1")
    # Gradle, downloads and source tests have no reason to inherit the signing password.
    env.pop("QZXY_KS_PASS", None)
    variant = VARIANTS[channel]
    output.mkdir(parents=True, exist_ok=False)
    subprocess.run([sys.executable, ROOT / "scripts/test_secrets.py", "--untracked"],
                   cwd=ROOT, env=env, check=True)
    restore()
    wrapper = [str(ROOT / "gradlew.bat")] if os.name == "nt" else ["bash", str(ROOT / "gradlew")]
    options = ["--offline"] if offline else []
    subprocess.run(wrapper + options + ["--no-daemon", "--dependency-verification", "strict",
                                        ":core:check", ":app:assemble" + variant[0].upper() + variant[1:]],
                   cwd=ROOT, env=env, check=True)
    candidates = ROOT / "build/app/outputs/apk/campus" / channel
    check_candidate(candidates, sdk, variant, version, code)
    (unsigned,) = candidates.glob("*.apk")
    if not sign:
        shutil.copy2(unsigned, output / unsigned.name)
        print(f"PASS: Gradle {variant} {version}/{code}; unsigned and non-distributable")
        return
    android_tools = sdk / "build-tools/36.0.0"
    signer = ["java", "-jar", android_tools / "lib/apksigner.jar"]
    with tempfile.TemporaryDirectory(dir=output, prefix="signing-") as staging:
        directory = Path(staging)
        name = f"科信小助手-{version}.apk"
        apk = directory / name
        subprocess.run(signer + ["sign", "--ks", key, "--ks-key-alias", "preview",
                                 "--ks-pass", "env:QZXY_KS_PASS", "--v1-signing-enabled", "false",
                                 "--v2-signing-enabled", "true", "--v3-signing-enabled", "true",
                                 "--v4-signing-enabled", "false", "--out", apk, unsigned], check=True)
        verify_signature(apk, android_tools)
        zipalign = android_tools / ("zipalign.exe" if os.name == "nt" else "zipalign")
        subprocess.run([zipalign, "-c", "4", apk], check=True)
        check_candidate(directory, sdk, variant, version, code)
        if git("rev-parse", "HEAD") != commit or git("status", "--porcelain", "--untracked-files=all"):
            raise RuntimeError("构建期间源码检出发生变化")
        report = {"builder": "gradle", "variant": variant, "source_commit": commit,
                  "artifact": name, "version": version, "version_code": code,
                  "package": EXPECTED_PACKAGE, "min_sdk": 28, "target_sdk": 36,
                  "channel": channel, "mode": "campus_release",
                  "field_water_build": True, "experimental_probe_build": False,
                  "diagnostics_basic": True, "diagnostics_detail": False, "device_tests": False,
                  "sha256": sha256_file(apk), "bytes": apk.stat().st_size,
                  "gate": {"status": "passed", "skip_tests": False,
                           "checks": ["gradle:strict", "core:check", "verifyG1",
                                      "signed:manifest-dex-secrets", "signed:zipalign", "signed:v2-v3"]}}
        apk.rename(output / name)
        write_json(output / apk.with_suffix(".build.json").name, report)
        (output / "release-notes.md").write_text("\n".join("- " + note for note in entry["notes"])
                                                 + "\n", encoding="utf-8")
    print(f"PASS: signed Gradle {variant} {version}/{code}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--channel", choices=VARIANTS, required=True)
    parser.add_argument("--output", type=Path, required=True, help="New empty destination under build/ or outside repository")
    parser.add_argument("--sign", action="store_true")
    parser.add_argument("--offline", action="store_true", help="Use only cached Gradle dependencies")
    args = parser.parse_args()
    try:
        build(args.channel, args.output.resolve(), args.sign, args.offline)
    except (OSError, ValueError, RuntimeError, subprocess.SubprocessError) as error:
        print(f"BLOCKED: {error}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
