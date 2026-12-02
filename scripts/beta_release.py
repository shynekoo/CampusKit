# SPDX-License-Identifier: MPL-2.0
"""Prepare, approve and resume one local CampusKit Beta release."""

import argparse
import getpass
import hashlib
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
import traceback
import time
import uuid
import warnings
from contextlib import contextmanager
from pathlib import Path

from beta_channels import (GITEE_GIT, GITEE_REPO, Gitee, GitHub, RetryableReleaseError,
                           publish_channel, read_pointer)
from build_gradle import ROOT, build, git, release_versions, verify_signature, write_json
from build_preview import check_version_code, check_version_name
from check_release import SDK_TOOLS, sha256_file, update_urls
from publish_beta import REPOSITORY, validate_report
from release_credentials import read_credential

CHANNELS = {
    "github": f"https://github.com/{REPOSITORY}",
    "gitee": f"https://gitee.com/{GITEE_REPO}",
}
MANIFESTS = [f"delivery/update/beta-{name}.json" for name in CHANNELS]
RELEASE_TOOL_PATHS = {
    "AGENTS.md", "CHANGELOG.md", "docs/build-and-release.md", "docs/agent-handoff.md",
    "docs/migration/03-kotlin-compose-plan.md", "docs/real-device-acceptance.md",
    ".github/workflows/docs-ci.yml",
    "scripts/beta_release.py", "scripts/beta_channels.py", "scripts/release_credentials.py",
    "scripts/test_beta_release.py", "scripts/build_gradle.py",
    # Release plumbing: changing it cannot alter the already-approved APK.
    "scripts/publish.py", "scripts/publish_gate.py", "scripts/publish_beta.py",
    "scripts/check_release.py", "scripts/release_test_fixture.py", "scripts/test_release_check.py",
}


def run(*args, env=None):
    subprocess.run([str(arg) for arg in args], cwd=ROOT, env=env, check=True)


def python(script, *args):
    run(sys.executable, ROOT / "scripts" / script, *args,
        env=dict(os.environ, PYTHONUTF8="1", PYTHONDONTWRITEBYTECODE="1"))


def commit_paths(message, paths):
    if git("diff", "--cached", "--name-only"):
        raise RuntimeError("已有暂存改动，请先处理")
    run("git", "add", "--", *paths)
    python("test_secrets.py", "--staged")
    run("git", "diff", "--cached", "--check")
    run("git", "commit", "-m", message)


def commit_workspace(version):
    """Commit the pending source changes so one `release` call can run end to end."""
    if not git("status", "--porcelain", "--untracked-files=all"):
        return
    if git("diff", "--cached", "--name-only"):
        raise RuntimeError("已有暂存改动，请先处理")
    print("本次发布包含的源码改动：")
    for row in git("status", "--porcelain", "--untracked-files=all").splitlines():
        print("  " + row)
    run("git", "add", "-A")
    python("test_secrets.py", "--staged")
    run("git", "diff", "--cached", "--check")
    run("git", "commit", "-m", f"release: {version}")


def read_json(path):
    return json.loads(path.read_text(encoding="utf-8"))


def save_state(path, state):
    temp = path.with_suffix(".tmp")
    write_json(temp, state)
    temp.replace(path)


@contextmanager
def lock_session():
    lock = ROOT / "build/beta-publish/.active"
    lock.parent.mkdir(parents=True, exist_ok=True)
    try:
        lock.mkdir()
    except FileExistsError:
        raise RuntimeError("另一个本地 Beta 操作仍持有锁；请先核实其进程已停止") from None
    try:
        yield
    finally:
        lock.rmdir()


def secret(prompt):
    with warnings.catch_warnings():
        warnings.simplefilter("error", getpass.GetPassWarning)
        return getpass.getpass(prompt)


def current_remote_max():
    urls = update_urls()
    versions = [entry["versionCode"] for path in (ROOT / "delivery/update").glob("*.json")
                if (entry := read_json(path)).get("versionCode")]
    with tempfile.TemporaryDirectory(prefix="campuskit-beta-versions-") as directory:
        temp = Path(directory)
        for key in ("GITHUB_RELEASE", "GITHUB_BETA", "GITEE_RELEASE", "GITEE_BETA"):
            try:
                versions.append(read_pointer(urls[key], temp)["versionCode"])
            except (OSError, RuntimeError, KeyError):
                print(f"{key}: 准备阶段未核实，将在该渠道写入前重新校验", file=sys.stderr)
    return max(versions, default=0)


def configure_version(version, args):
    config = release_versions()
    beta = config["beta"]
    if beta["version"] == version:
        if args.code is not None and args.code != beta["versionCode"]:
            raise RuntimeError("预先登记的 Beta 编号与请求不一致")
        return beta
    if not args.authorize_local_commit or not args.notes:
        raise RuntimeError("新 Beta 需要更新日志和对本地版本提交的授权")
    floor = max(config["release"]["versionCode"] + 2, current_remote_max())
    prior = tuple(map(int, re.split(r"[.\-]", beta["version"].replace("-beta.", "-"))))
    requested = tuple(map(int, re.split(r"[.\-]", version.replace("-beta.", "-"))))
    if requested <= prior:
        raise RuntimeError("Beta 名称必须比当前配置更新")
    code = args.code if args.code is not None else floor + 1
    if not floor < code <= 2099999996:
        raise RuntimeError("versionCode 未超过当前登记范围，或没有给正式和内部构建留出编号")
    check_version_code(code, allowed_lower=False)
    config["beta"] = beta = {"version": version, "versionCode": code, "notes": args.notes}
    config["release"]["versionCode"] = code + 1
    write_json(ROOT / "release-versions.json", config)
    commit_paths(f"chore(release): prepare CampusKit {version}", ["release-versions.json"])
    return beta


def build_signed(delivery):
    previous = os.environ.get("QZXY_KS_PASS")
    previous_key = os.environ.get("CAMPUSKIT_KEYSTORE")
    try:
        if not previous_key:
            key = Path.home() / ".campuskit/preview.p12"
            if not key.is_file():
                raise RuntimeError("未找到本机发行密钥库，请设置 CAMPUSKIT_KEYSTORE")
            os.environ["CAMPUSKIT_KEYSTORE"] = str(key)
        os.environ["QZXY_KS_PASS"] = (read_credential("CampusKit/ReleaseKeystore") or previous
                                        or secret("原发行密钥库口令："))
        build("beta", delivery, True, offline=True, beta_candidate=True)
    finally:
        if previous is None:
            os.environ.pop("QZXY_KS_PASS", None)
        else:
            os.environ["QZXY_KS_PASS"] = previous
        if previous_key is None:
            os.environ.pop("CAMPUSKIT_KEYSTORE", None)


def stage_artifacts(session, delivery, beta, source, branch, sdk_tools):
    version = beta["version"]
    apk = delivery / f"科信小助手-{version}.apk"
    report_path = apk.with_suffix(".build.json")
    report = read_json(report_path)
    validate_report(report, apk, beta, source)
    verify_signature(apk, sdk_tools)
    manifests = session / "manifests"
    manifests.mkdir(exist_ok=True)
    archive_name = f"campuskit-{version}.apk"
    for manifest in (ROOT / "delivery/update").glob("*.json"):
        shutil.copy2(manifest, manifests / manifest.name)
    for name, host in CHANNELS.items():
        write_json(manifests / f"beta-{name}.json", {**beta, "bytes": report["bytes"],
                   "sha256": report["sha256"],
                   "url": f"{host}/releases/download/v{version}/{archive_name}"})
    plan = {**beta, "source": source, "branch": branch, "sha256": report["sha256"],
            "bytes": report["bytes"], "channels": CHANNELS}
    key = hashlib.sha256(json.dumps(plan, sort_keys=True, ensure_ascii=False).encode()).hexdigest()
    return plan, key, apk, report_path, manifests


def gate(version, delivery, manifests, remote=False, channels=CHANNELS, attempts=2):
    arguments = ["--channel", "beta", "--version", version, "--delivery-dir", delivery,
                 "--manifests", manifests, "--defer",
                 ",".join(["beta.json"] + [f"beta-{name}.json" for name in CHANNELS if name not in channels]),
                 "--defer-reason", "非本次核验的渠道，或该渠道延期", "--dry-run"]
    if remote:
        arguments.append("--remote")
    for attempt in range(attempts):
        result = subprocess.run(
            [sys.executable, str(ROOT / "scripts/publish.py"), *map(str, arguments)],
            cwd=ROOT, capture_output=True, text=True, encoding="utf-8",
            env=dict(os.environ, PYTHONUTF8="1", PYTHONDONTWRITEBYTECODE="1"))
        if not result.returncode:
            return
        # A remote check that could not read the network is worth one more attempt;
        # a real FAIL (digest, manifest or signature mismatch) is never retried.
        unreachable = "UNVERIFIED" in (result.stdout + result.stderr)
        if unreachable and attempt + 1 < attempts:
            time.sleep(3)
            continue
        print((result.stdout or "")[-1500:], file=sys.stderr)
        print((result.stderr or "")[-1500:], file=sys.stderr)
        raise RuntimeError("发布闸门未通过")


def approval_matches(saved, approve, version):
    """The version name doubles as the approval phrase, so no opaque hash is needed."""
    return approve in (saved.get("approval"), version)


def prepare(args, session):
    if git("status", "--porcelain", "--untracked-files=all"):
        if not getattr(args, "authorize_local_commit", False):
            raise RuntimeError("准备签名需要干净的源码检出")
        commit_workspace(args.version)
    branch = args.branch or git("symbolic-ref", "--short", "HEAD")
    run("git", "check-ref-format", f"refs/heads/{branch}")
    beta = configure_version(args.version, args)
    source = git("rev-parse", "HEAD")
    check_version_code(beta["versionCode"], allowed_lower=False)
    if not args.delivery and beta["versionCode"] <= current_remote_max():
        raise RuntimeError("Beta 版本代码未超过已核实的线上版本")
    session.mkdir(parents=True, exist_ok=True)
    delivery = args.delivery or session / "signed"
    report_name = f"科信小助手-{args.version}.build.json"
    if args.delivery is not None and not (delivery / report_name).is_file():
        raise RuntimeError("已指定导入签名包；请等待该构建交付 APK 和报告")
    if args.delivery is None and delivery.exists() and not (delivery / report_name).is_file():
        # A failed build may leave an incomplete output directory. Preserve it for diagnosis.
        delivery = session / f"signed-{uuid.uuid4().hex[:10]}"
    if not delivery.exists():
        if not args.authorize_signing:
            raise RuntimeError("签名前需获得本次本地签名授权")
        build_signed(delivery)
    if args.delivery:
        source = read_json(delivery / report_name)["source_commit"]
        if not re.fullmatch(r"[0-9a-f]{40}", source):
            raise RuntimeError("构建报告中的源码提交无效")
    plan, key, apk, _, manifests = stage_artifacts(session, delivery, beta, source, branch, SDK_TOOLS)
    if args.delivery:
        validate_checkout(plan, manifests)
    gate(args.version, delivery, manifests)
    save_state(session / "plan.json", {"plan": plan, "approval": key, "delivery": str(delivery)})
    print(json.dumps({"state": "PREPARED", "apk": str(apk), "approval": key, **plan},
                     ensure_ascii=False, indent=2))
    print("\n安装包：" + str(apk))
    print("摘要：" + plan["sha256"])
    print("下一步：装到手机上验收，通过后执行")
    print(f"  python scripts/beta_release.py publish {args.version} --approve {args.version}")


def git_url(owner):
    return f"https://github.com/{owner}.git"


def origin():
    url = git("remote", "get-url", "--push", "origin").rstrip("/")
    accepted = (git_url(REPOSITORY), git_url(REPOSITORY).removesuffix(".git"),
                f"git@github.com:{REPOSITORY}.git", f"git@github.com:{REPOSITORY}")
    if url.lower() not in {entry.lower() for entry in accepted}:
        raise RuntimeError("origin 不是 CampusKit 的 GitHub 仓库")


def remote_tag(remote, tag, source, env=None):
    ref = f"refs/tags/{tag}"
    result = subprocess.check_output(["git", "ls-remote", remote, ref, ref + "^{}"],
                                     cwd=ROOT, text=True, env=env)
    refs = {name: oid for oid, name in map(str.split, result.splitlines())}
    if not refs:
        return False
    if refs.get(ref + "^{}", refs.get(ref)) != source:
        raise RuntimeError("同名远端 tag 已指向其他源码提交")
    return True


def push_github(plan, tag):
    source, branch = plan["source"], plan["branch"]
    if not remote_tag("origin", tag, source):
        run("git", "-c", "push.followTags=false", "push", "--atomic", "origin",
            f"HEAD:refs/heads/{branch}", f"{source}:refs/tags/{tag}")
    else:
        run("git", "-c", "push.followTags=false", "push", "origin", f"HEAD:refs/heads/{branch}")
    if not remote_tag("origin", tag, source):
        raise RuntimeError("GitHub 源码 tag 无法复核")


def sync_manifests(plan, manifests, channels):
    selected = [f"delivery/update/beta-{name}.json" for name in channels]
    for name in selected:
        source = manifests / Path(name).name
        target = ROOT / name
        if source.read_bytes() != target.read_bytes():
            shutil.copy2(source, target)
    changed = git("diff", "--name-only", "--", *selected).splitlines()
    if changed:
        commit_paths(f"chore(release): sync {plan['version']} Beta manifests", changed)
    run("git", "-c", "push.followTags=false", "push", "origin", f"HEAD:refs/heads/{plan['branch']}")


def validate_checkout(plan, manifests):
    source = plan["source"]
    head = git("rev-parse", "HEAD")
    if head != source:
        run("git", "merge-base", "--is-ancestor", source, head)
        changed = set(git("diff", "--name-only", source, head).splitlines())
        if not changed <= set(MANIFESTS) | RELEASE_TOOL_PATHS:
            raise RuntimeError("候选之后的提交改变了 APK 源码或构建配置")
        for name in changed.intersection(MANIFESTS):
            if read_json(ROOT / name) != read_json(manifests / Path(name).name):
                raise RuntimeError("现有清单提交与该候选不一致")
    if git("diff", "--cached", "--name-only"):
        raise RuntimeError("已有暂存改动，请先处理")
    dirty = git("status", "--porcelain", "--untracked-files=all").splitlines()
    for row in dirty:
        name = row[3:]
        if row[:3] != " M " or name not in MANIFESTS:
            raise RuntimeError("当前检出含本次发布之外的改动")
        if read_json(ROOT / name) != read_json(manifests / Path(name).name):
            raise RuntimeError("工作区清单与该候选不一致")


def archive_with_retry(*args):
    try:
        publish_channel(*args)
    except RetryableReleaseError:
        time.sleep(3)
        publish_channel(*args)


def publish(args, session):
    saved = read_json(session / "plan.json")
    wanted = saved["plan"]
    if args.execute:
        if not approval_matches(saved, args.approve, args.version):
            raise RuntimeError("需要当前候选的发布授权")
    delivery = Path(saved["delivery"])
    beta = release_versions()["beta"]
    plan, key, apk, report, manifests = stage_artifacts(
        session, delivery, beta, wanted["source"], wanted["branch"], SDK_TOOLS)
    if plan != wanted or key != saved["approval"]:
        raise RuntimeError("候选、版本或发布授权已变化")
    validate_checkout(plan, manifests)
    gate(args.version, delivery, manifests)
    if not args.execute:
        print(json.dumps({"state": "REHEARSED", "approval": key, **plan}, ensure_ascii=False))
        return

    status_path = session / "state.json"
    status = {"approval": key, "github": "PENDING", "gitee": "PENDING",
              "source_manifests": "PENDING", "device_validation": "UNVERIFIED"}
    if status_path.is_file():
        previous = read_json(status_path)
        if previous.get("approval") != key:
            raise RuntimeError("续传记录属于其他候选")
        status = previous

    def record(channel, value):
        status[channel] = value
        save_state(status_path, status)

    tag = "v" + args.version
    github = GitHub()
    urls = update_urls()
    for name in CHANNELS:
        try:
            with tempfile.TemporaryDirectory(prefix=f"campuskit-{name}-") as directory:
                temp = Path(directory)
                manifest = manifests / f"beta-{name}.json"
                data = read_json(manifest)
                selected = github
                if name == "github":
                    origin()
                    flag = github.api("actions/variables/CAMPUSKIT_BETA_PUBLISH_ENABLED")
                    if not flag.returncode and json.loads(flag.stdout)["value"].lower() == "true":
                        raise RuntimeError("GitHub 自动签名发布已启用，请先暂停它")
                    if flag.returncode and "HTTP 404" not in flag.stderr:
                        raise RuntimeError("无法核实 GitHub 自动发布开关")
                else:
                    token = os.environ.get("GITEE_TOKEN") or read_credential("CampusKit/GiteeToken")
                    if not token and getattr(args, "prompt_gitee", False) and sys.stdin.isatty():
                        token = secret("Gitee 发布令牌：")
                    if not token:
                        raise RuntimeError("缺少 Gitee 发布令牌")
                    selected = Gitee(token)
                preview = selected.get("preview")
                if preview is None:
                    raise RuntimeError("找不到现有 preview Release")
                pointer_url = urls[f"{name.upper()}_BETA"]
                stable_url = urls[f"{name.upper()}_RELEASE"]
                if read_pointer(stable_url, temp)["versionCode"] >= data["versionCode"]:
                    raise RuntimeError("正式渠道的版本代码已达到本次候选")
                if selected.pointer_asset(preview, "beta.json") is not None:
                    current = read_pointer(pointer_url, temp)
                    if current != data and (current["versionCode"] >= data["versionCode"]
                                            or current["version"] == data["version"]):
                        raise RuntimeError("线上已有更新或不同内容的同名 Beta")
                elif name == "github":
                    pending = selected.asset(preview, "beta.pending.json")
                    if pending is None:
                        raise RuntimeError("无法核实原 Beta 清单或中断的候选清单")
                    expected = temp / "beta.pending.json"
                    shutil.copy2(manifest, expected)
                    selected.verify(preview, pending, expected, temp)
                else:
                    raise RuntimeError("无法核实现有 Gitee Beta 清单")
                if name == "github":
                    push_github(plan, tag)
                else:
                    env = selected.git_env()
                    if not remote_tag(GITEE_GIT, tag, plan["source"], env):
                        run("git", "-c", "push.followTags=false", "push", GITEE_GIT,
                            f"{plan['source']}:refs/tags/{tag}", env=env)
                    if not remote_tag(GITEE_GIT, tag, plan["source"], env):
                        raise RuntimeError("Gitee 源码 tag 无法复核")
                export = temp / "archive"
                export.mkdir()
                release_apk = export / f"campuskit-{args.version}.apk"
                shutil.copy2(apk, release_apk)
                if sha256_file(release_apk) != plan["sha256"] or release_apk.stat().st_size != plan["bytes"]:
                    raise RuntimeError("准备上传的 APK 已偏离批准摘要")
                release_report = export / "build.json"
                shutil.copy2(report, release_report)
                beta_json = export / "beta.json"
                shutil.copy2(manifest, beta_json)
                notes = export / "notes.md"
                source_url = f"{CHANNELS[name]}/tree/{tag}"
                notes.write_text("\n".join(f"- {note}" for note in beta["notes"]) +
                                 f"\n\n源码 {source_url}\n提交 {plan['source']}\n"
                                 f"版本代码 {plan['versionCode']}\nSHA-256 {plan['sha256']}\n"
                                 "真机验收 UNVERIFIED\n", encoding="utf-8")
                archive_with_retry(selected, tag, notes, (release_apk, release_report, beta_json),
                                   beta_json, data, pointer_url, temp, lambda phase: record(name, phase))
                gate(args.version, delivery, manifests, remote=True, channels=(name,))
                record(name, "PASS")
        except (OSError, EOFError, RuntimeError, ValueError, KeyError, getpass.GetPassWarning,
                subprocess.SubprocessError) as error:
            record(name, "DEFERRED")
            hint = ""
            if re.search(r"清单|API 读取|RemoteDisconnected|Timeout|超时", str(error)):
                hint = "（重跑同一命令即可复核：这类错误也可能是 CDN 缓存滞后）"
            print(f"{name}: DEFERRED: {error}{hint}", file=sys.stderr)
            if os.environ.get("CAMPUSKIT_RELEASE_TRACE"):
                traceback.print_exc()

    successful = [name for name in CHANNELS if status[name] == "PASS"]
    if successful:
        try:
            origin()
            sync_manifests(plan, manifests, successful)
            record("source_manifests", "PASS")
        except (OSError, RuntimeError, subprocess.SubprocessError):
            record("source_manifests", "BLOCKED")
            raise
    print(json.dumps(status, ensure_ascii=False))
    if len(successful) != len(CHANNELS):
        raise RuntimeError("部分渠道延期；可用同一候选及授权续传")


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("phase", choices=("prepare", "publish", "release"))
    parser.add_argument("version")
    parser.add_argument("--code", type=int)
    parser.add_argument("--notes", action="append")
    parser.add_argument("--branch")
    parser.add_argument("--delivery", type=lambda value: Path(value).resolve())
    parser.add_argument("--authorize-local-commit", action="store_true")
    parser.add_argument("--authorize-signing", action="store_true")
    parser.add_argument("--prompt-gitee", action="store_true", help="仅在交互终端中输入 Gitee 令牌")
    parser.add_argument("--execute", action="store_true")
    parser.add_argument("--approve")
    parser.add_argument("--authorized", action="store_true", help=argparse.SUPPRESS)
    args = parser.parse_args(argv)
    try:
        if check_version_name(args.version, True) != args.version:
            raise RuntimeError("Beta 版本名无效")
        session = ROOT / "build/beta-publish" / args.version
        with lock_session():
            if args.phase == "release":
                if not (session / "plan.json").is_file():
                    args.authorize_local_commit = args.authorize_signing = True
                    prepare(args, session)
                args.execute = True
                args.approve = read_json(session / "plan.json")["approval"]
                publish(args, session)
            else:
                (prepare if args.phase == "prepare" else publish)(args, session)
    except (OSError, EOFError, ValueError, RuntimeError, KeyError, getpass.GetPassWarning,
            subprocess.SubprocessError) as error:
        print(f"BLOCKED: {error}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
