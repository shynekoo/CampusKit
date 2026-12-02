# SPDX-License-Identifier: MPL-2.0
"""Gate a GitHub Beta release, with a no-upload rehearsal as the default."""

import argparse
import json
import os
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

from build_gradle import ROOT, git, release_versions, verify_signature, write_json
from build_preview import check_version_code
from check_release import SDK_TOOLS, download, require_new_github_version, sha256_file
from gradle_support import check_candidate

REPOSITORY = "shynekoo/CampusKit"
DEFERRED = "beta.json,beta-gitee.json"


def beta_entry(tag=None):
    beta = release_versions()["beta"]
    # A manifest already carrying this exact version is the same revision, not a
    # conflict: without this, resuming after the manifests were synced would block.
    check_version_code(beta["versionCode"], allowed_lower=False, existing_version=beta["version"])
    if tag is not None and tag != "v" + beta["version"]:
        raise RuntimeError("预览 tag 必须与 release-versions.json 完全一致")
    return beta


def validate_push(tag, commit):
    expected = {"GITHUB_ACTIONS": "true", "GITHUB_EVENT_NAME": "push", "GITHUB_REPOSITORY": REPOSITORY,
                "GITHUB_REF": f"refs/tags/{tag}"}
    if any(os.environ.get(key) != value for key, value in expected.items()):
        raise RuntimeError("真实发布仅接受本仓库的已批准预览 tag 推送")
    if git("rev-parse", os.environ.get("GITHUB_SHA", "") + "^{commit}") != commit:
        raise RuntimeError("tag 与源码提交不一致")
    subprocess.run(["git", "merge-base", "--is-ancestor", commit, "origin/main"],
                   cwd=ROOT, check=True)


def validate_report(report, apk, beta, commit):
    expected = {"builder": "gradle", "variant": "campusBeta", "channel": "beta",
                "version": beta["version"], "version_code": beta["versionCode"],
                "artifact": apk.name, "source_commit": commit}
    if any(report.get(key) != value for key, value in expected.items()):
        raise RuntimeError("Gradle Beta 构建报告、源码提交或版本不匹配")
    if report.get("sha256") != sha256_file(apk) or report.get("bytes") != apk.stat().st_size:
        raise RuntimeError("APK 与构建报告的摘要或大小不匹配")


def gh(*args):
    subprocess.run(["gh", "release", *args, "--repo", REPOSITORY], cwd=ROOT, check=True)


def require_release_tag(tag, commit):
    ref = f"refs/tags/{tag}"
    refs = {name: sha for sha, name in
            (line.split() for line in git("ls-remote", "origin", ref, ref + "^{}").splitlines())}
    if refs.get(ref + "^{}", refs.get(ref)) != commit:
        raise RuntimeError("远端 tag 已变化或不再指向构建提交")


def publish(delivery, output, execute, state):
    beta = beta_entry()
    version = beta["version"]
    commit = git("rev-parse", "HEAD")
    tag = "v" + version
    if execute:
        validate_push(tag, commit)
        if git("status", "--porcelain", "--untracked-files=all"):
            raise RuntimeError("发布需要干净的源码检出")
    apk = delivery / f"科信小助手-{version}.apk"
    report_path = apk.with_suffix(".build.json")
    report = json.loads(report_path.read_text(encoding="utf-8"))
    validate_report(report, apk, beta, commit)
    verify_signature(apk, SDK_TOOLS)
    check_candidate(delivery, SDK_TOOLS.parents[1], "campusBeta", version, beta["versionCode"])

    manifests = output / "manifests"
    manifests.mkdir()
    for manifest in (ROOT / "delivery/update").glob("*.json"):
        shutil.copy2(manifest, manifests / manifest.name)
    download_name = f"campuskit-{version}.apk"
    data = {**beta, "bytes": report["bytes"], "sha256": report["sha256"],
            "url": f"https://github.com/{REPOSITORY}/releases/download/{tag}/{download_name}"}
    manifest = manifests / "beta-github.json"
    write_json(manifest, data)
    gate = [sys.executable, ROOT / "scripts/publish.py", "--channel", "beta",
            "--version", version, "--delivery-dir", delivery, "--manifests", manifests,
            "--defer", DEFERRED, "--defer-reason", "自动化仅支持 GitHub，本次其余渠道延期",
            "--dry-run"]
    subprocess.run(gate, cwd=ROOT, check=True)
    state.update(version=version, versionCode=beta["versionCode"], sha256=report["sha256"], source=commit)
    state["github"] = "PREPARED"
    write_json(output / "state.json", state)
    if not execute:
        print("PASS: signed no-upload rehearsal")
        return

    asset = output / download_name
    shutil.copy2(apk, asset)
    beta_json = output / "beta.json"
    shutil.copy2(manifest, beta_json)
    public_report = output / "build.json"
    shutil.copy2(report_path, public_report)
    notes = output / "notes.md"
    notes.write_text("\n".join("- " + note for note in beta["notes"])
                     + f"\n\n源码\n\nhttps://github.com/{REPOSITORY}/tree/{tag}\n", encoding="utf-8")
    with tempfile.TemporaryDirectory(prefix="campuskit-beta-check-") as directory:
        temp = Path(directory)
        require_new_github_version(version, beta["versionCode"], temp / "remote.json")
        require_release_tag(tag, commit)
        published = subprocess.check_output(
            ["gh", "api", "--paginate", f"repos/{REPOSITORY}/releases", "--jq", ".[].tag_name"],
            cwd=ROOT, text=True)
        if tag in published.splitlines():
            raise RuntimeError("该版本已有 Release 或草稿；保留原资产并按已验证批次恢复")
        gh("view", "preview", "--json", "tagName")
        state["github"] = "DRAFT_PENDING"
        write_json(output / "state.json", state)
        # Without --clobber, an existing version or asset cannot be overwritten.
        gh("create", tag, str(asset), str(beta_json), str(public_report), "--verify-tag",
           "--prerelease", "--draft", "--latest=false", "--title", version, "--notes-file", str(notes))
        state["github"] = "DRAFT_CREATED"
        write_json(output / "state.json", state)
        gh("download", tag, "--dir", str(temp), "--pattern", download_name,
           "--pattern", "beta.json", "--pattern", "build.json")
        for file in (asset, beta_json, public_report):
            if sha256_file(temp / file.name) != sha256_file(file):
                raise RuntimeError(f"远端草稿附件与本地产物不一致：{file.name}")
        require_new_github_version(version, beta["versionCode"], temp / "remote.json")
        require_release_tag(tag, commit)
        gh("edit", tag, "--draft=false")
        state["github"] = "RELEASE_PUBLISHED"
        write_json(output / "state.json", state)
        # Only this unversioned pointer may be replaced, after the download exists publicly.
        if download(data["url"], temp / "public.apk", timeout=60):
            raise RuntimeError("正式预览附件无法匿名下载")
        if sha256_file(temp / "public.apk") != report["sha256"]:
            raise RuntimeError("正式预览附件摘要不符")
        gh("upload", "preview", str(beta_json), "--clobber")
        state["github"] = "POINTER_UPDATED"
        write_json(output / "state.json", state)
        subprocess.run(gate + ["--remote"], cwd=ROOT, check=True)
    state["github"] = "PASS"
    write_json(output / "state.json", state)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    flags = parser.add_mutually_exclusive_group()
    flags.add_argument("--preflight", action="store_true")
    flags.add_argument("--execute", action="store_true")
    parser.add_argument("--tag")
    parser.add_argument("--delivery-dir", type=Path)
    parser.add_argument("--output", type=Path)
    args = parser.parse_args()
    if args.preflight:
        beta_entry(args.tag)
        if args.tag:
            validate_push(args.tag, git("rev-parse", "HEAD"))
        print("PASS: Beta 预检；未签名、未上传")
        return
    if not args.delivery_dir or not args.output:
        parser.error("--delivery-dir and --output are required after preflight")
    output = args.output.resolve()
    output.mkdir(parents=True, exist_ok=False)
    state = {"github": "BLOCKED", "gitee": "DEFERRED", "workbuddy": "DEFERRED",
             "mode": "publish" if args.execute else "rehearsal"}
    try:
        publish(args.delivery_dir.resolve(), output, args.execute, state)
    finally:
        write_json(output / "state.json", state)
        print(json.dumps(state, ensure_ascii=False))


if __name__ == "__main__":
    try:
        main()
    except (OSError, ValueError, RuntimeError, subprocess.SubprocessError) as error:
        sys.exit(f"BLOCKED: {error}")
