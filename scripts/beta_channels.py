# SPDX-License-Identifier: MPL-2.0
"""Remote release operations for the local, approved Beta workflow."""

import base64
import json
import os
import re
import subprocess
import time
import urllib.error
import urllib.parse
import urllib.request
import uuid

from build_gradle import ROOT
from check_release import download, load_manifest, sha256_file
from publish_beta import REPOSITORY

GITEE_REPO = "sun-heyue/CampusKit"
GITEE_GIT = f"https://gitee.com/{GITEE_REPO}.git"
GITEE_API = f"https://gitee.com/api/v5/repos/{GITEE_REPO}"

RELEASE_DOWNLOAD = re.compile(
    r"https://github\.com/[^/]+/[^/]+/releases/download/([^/?#]+)/([^?#]+)")


class RetryableReleaseError(RuntimeError):
    """A transient remote failure that can be retried by rereading the release."""


def remote_file(url, path):
    if not url.startswith("https://"):
        raise RuntimeError("附件下载地址必须使用 HTTPS")
    path.unlink(missing_ok=True)
    error = download(url, path, timeout=90)
    if error and re.search(r"HTTP (?:429|5\d\d)|URLError|TimeoutError", error):
        error = download(url, path, timeout=90)
    if error:
        raise RuntimeError(error)


def fetch_file(remote, url, path):
    """Read a release asset, preferring the channel API over the public CDN.

    Public download hosts reject some proxies and keep serving the previous
    generation of a rewritten asset, so an API read is both more reachable and
    more accurate. Channels without an API fetch fall back to the plain URL.
    """
    fetch = getattr(remote, "fetch", None)
    if fetch is not None:
        path.unlink(missing_ok=True)
        try:
            fetch(url, path)
            return
        except (RuntimeError, OSError):
            pass
    remote_file(url, path)


def verify_file(url, local, temp):
    remote = temp / "verify-asset"
    remote_file(url, remote)
    if remote.stat().st_size != local.stat().st_size or sha256_file(remote) != sha256_file(local):
        raise RuntimeError(f"远端附件内容不符：{local.name}")


def verify_url(remote, url, local, temp):
    remote_path = temp / "verify-url"
    fetch_file(remote, url, remote_path)
    if remote_path.stat().st_size != local.stat().st_size or sha256_file(remote_path) != sha256_file(local):
        raise RuntimeError(f"远端附件内容不符：{local.name}")


def publish_channel(remote, tag, notes, files, manifest, data, pointer_url, temp, mark):
    release = remote.get(tag)
    if release is None:
        release = remote.create(tag, notes)
    for path in files:
        existing = remote.asset(release, path.name)
        if existing is None:
            if not remote.editable(release):
                raise RuntimeError(f"已发布版本缺少归档附件：{path.name}")
            remote.upload(release, path)
            existing = remote.asset(release, path.name)
        if existing is None:
            raise RuntimeError(f"远端还未返回附件：{path.name}")
        remote.verify(release, existing, path, temp)
    remote.expose(release, tag)
    mark("ARCHIVED")
    verify_url(remote, data["url"], files[0], temp)

    preview = remote.get("preview")
    if preview is None:
        raise RuntimeError("找不到现有 preview Release")
    old = remote.pointer_asset(preview, manifest.name)
    if old is not None:
        try:
            current = read_pointer(pointer_url, temp, remote)
        except RuntimeError:
            raise RuntimeError("无法核实现有 preview 清单，保留现有附件") from None
        if current["versionCode"] >= data["versionCode"] or current["version"] == data["version"]:
            if current != data:
                raise RuntimeError("公开预览清单已是同版本不同内容，或已有更新的版本")
            mark("POINTER_UPDATED")
            return
    remote.replace_pointer(preview, old, manifest, pointer_url, temp)
    if not pointer_matches(remote, pointer_url, data, temp):
        raise RuntimeError("公开预览清单与本次候选不一致")
    mark("POINTER_UPDATED")


def pointer_matches(remote, url, data, temp, attempts=3):
    """Compare the pointer with the candidate, tolerating CDN lag after a rewrite."""
    for attempt in range(attempts):
        if read_pointer(url, temp, remote) == data:
            return True
        if attempt + 1 < attempts:
            time.sleep(2)
    return False


def read_pointer(url, temp, remote=None):
    path = temp / "observed-beta.json"
    if remote is None:
        remote_file(url, path)
    else:
        fetch_file(remote, url, path)
    data, error = load_manifest(path)
    if error:
        raise RuntimeError("远端清单无法解析")
    return data


class GitHub:
    def api(self, path, *args):
        return subprocess.run(["gh", "api", f"repos/{REPOSITORY}/{path}", *args],
                              cwd=ROOT, capture_output=True, text=True, encoding="utf-8")

    def command(self, *args):
        subprocess.run(["gh", "release", *args, "--repo", REPOSITORY], cwd=ROOT, check=True)

    def get(self, tag):
        info = self.api("releases/tags/" + tag)
        if not info.returncode:
            return json.loads(info.stdout)
        if "HTTP 404" not in info.stderr:
            raise RuntimeError("GitHub Release 查询失败")
        # The by-tag endpoint does not resolve unpublished drafts.
        drafts = self.api("releases", "--paginate", "--jq",
                          ".[] | select(.tag_name == " + json.dumps(tag) + ")")
        if drafts.returncode:
            raise RuntimeError("GitHub Release 草稿查询失败")
        matches = [json.loads(line) for line in drafts.stdout.splitlines() if line.strip()]
        if len(matches) > 1:
            raise RuntimeError("GitHub 存在多个同版本 Release")
        return matches[0] if matches else None

    def create(self, tag, notes):
        self.command("create", tag, "--verify-tag", "--prerelease", "--draft",
                     "--latest=false", "--title", tag[1:], "--notes-file", str(notes))
        release = self.get(tag)
        if release is None:
            raise RetryableReleaseError("GitHub 新草稿尚未可见")
        return release

    def asset(self, release, name):
        matches = [asset for asset in release["assets"] if asset["name"] == name]
        if len(matches) > 1:
            raise RuntimeError(f"GitHub 附件重名：{name}")
        return matches[0] if matches else None

    pointer_asset = asset

    def editable(self, release):
        return release["draft"]

    def upload(self, release, path):
        self.command("upload", release["tag_name"], str(path))
        release.update(self.get(release["tag_name"]))

    def verify(self, release, asset, path, temp):
        target = temp / f"{path.name}.remote"
        self.download_asset(asset, target)
        if sha256_file(target) != sha256_file(path) or target.stat().st_size != path.stat().st_size:
            raise RuntimeError(f"GitHub 附件内容不符：{path.name}")

    def download_asset(self, asset, target):
        """Read the stored bytes through the API, which avoids the release CDN."""
        target.unlink(missing_ok=True)
        result = subprocess.run(
            ["gh", "api", f"repos/{REPOSITORY}/releases/assets/{asset['id']}",
             "-H", "Accept: application/octet-stream"],
            cwd=ROOT, capture_output=True)
        if result.returncode or not result.stdout:
            raise RuntimeError(f"GitHub 附件经 API 读取失败：{asset.get('name', '')}")
        target.write_bytes(result.stdout)

    def fetch(self, url, target):
        """Resolve a release download URL to its asset and read it through the API."""
        match = RELEASE_DOWNLOAD.fullmatch(url)
        if match is None:
            raise RuntimeError("不是本仓库的 Release 下载地址")
        tag, name = match.group(1), urllib.parse.unquote(match.group(2))
        release = self.get(tag)
        asset = self.asset(release, name) if release else None
        if asset is None:
            raise RuntimeError(f"{tag} 没有附件 {name}")
        self.download_asset(asset, target)

    def expose(self, release, tag):
        if not release["prerelease"]:
            raise RuntimeError("GitHub 同名 Release 不是预发布")
        if release["draft"]:
            self.command("edit", tag, "--draft=false")

    def replace_pointer(self, preview, old, path, url, temp):
        # Keep the existing pointer until the new file is uploaded and verified by ID.
        staged = temp / "beta.pending.json"
        staged.write_bytes(path.read_bytes())
        existing = self.asset(preview, staged.name)
        if existing is None:
            self.upload(preview, staged)
            existing = self.asset(preview, staged.name)
        self.verify(preview, existing, staged, temp)
        refreshed = self.get("preview")
        current = self.pointer_asset(refreshed, path.name)
        if (current or {}).get("id") != (old or {}).get("id"):
            raise RuntimeError("GitHub preview 清单在校验期间已变化")
        if old is not None:
            result = self.api(f"releases/assets/{old['id']}", "--method", "DELETE")
            if result.returncode:
                raise RuntimeError("GitHub 无法移除旧 preview 清单")
        result = self.api(f"releases/assets/{existing['id']}", "--method", "PATCH", "-f", "name=beta.json")
        if result.returncode:
            raise RuntimeError("GitHub 无法切换 preview 清单；可重试已上传的候选附件")


class Gitee:
    def __init__(self, token):
        self.token = token
        # No redirect handler here: authorization stays at the API origin.
        self.opener = urllib.request.build_opener(NoRedirect())

    def request(self, path, method="GET", data=None, content_type="application/json", missing=False):
        request = urllib.request.Request(
            f"{GITEE_API}/{path}", data=data, method=method,
            headers={"Authorization": f"Bearer {self.token}", "Content-Type": content_type,
                     "User-Agent": "CampusKit-release"})
        try:
            with self.opener.open(request, timeout=90) as response:
                return json.load(response) if response.status != 204 else None
        except urllib.error.HTTPError as error:
            if missing and error.code == 404:
                return None
            failure = RetryableReleaseError if error.code == 429 or error.code >= 500 else RuntimeError
            raise failure(f"Gitee API {method} 返回 HTTP {error.code}") from None
        except (TimeoutError, urllib.error.URLError) as error:
            raise RetryableReleaseError(f"Gitee API {method} 未完成：{type(error).__name__}") from None
        except (OSError, ValueError) as error:
            raise RuntimeError(f"Gitee API {method} 未完成：{type(error).__name__}") from None

    def get(self, tag):
        return self.request(f"releases/tags/{tag}", missing=True)

    def create(self, tag, notes):
        # Gitee refuses a release without target_commitish; the tag itself is enough of a
        # target once the source tag has been pushed, and the API resolves it to that commit.
        data = {"tag_name": tag, "name": tag, "body": notes.read_text(encoding="utf-8"),
                "prerelease": True, "target_commitish": tag}
        return self.request("releases", "POST", json.dumps(data).encode("utf-8"))

    def assets(self, release, name):
        attachments = self.request(f"releases/{release['id']}/attach_files")
        return [asset for asset in attachments if asset["name"] == name]

    def asset(self, release, name):
        matches = self.assets(release, name)
        if len(matches) > 1:
            raise RuntimeError(f"Gitee 版本附件重名：{name}")
        return matches[0] if matches else None

    def pointer_asset(self, release, name):
        return min(self.assets(release, name), key=lambda asset: asset["id"], default=None)

    def editable(self, release):
        return release.get("prerelease") is True

    def upload(self, release, path):
        boundary = uuid.uuid4().hex
        head = (f"--{boundary}\r\nContent-Disposition: form-data; name=\"file\"; "
                f"filename=\"{path.name}\"\r\nContent-Type: application/octet-stream\r\n\r\n").encode()
        return self.request(f"releases/{release['id']}/attach_files", "POST",
                            head + path.read_bytes() + f"\r\n--{boundary}--\r\n".encode(),
                            f"multipart/form-data; boundary={boundary}")

    def download_url(self, release, asset):
        return f"{GITEE_API}/releases/{release['id']}/attach_files/{asset['id']}/download"

    def verify(self, release, asset, path, temp):
        verify_file(self.download_url(release, asset), path, temp)

    def expose(self, release, tag):
        if not self.editable(release):
            raise RuntimeError("Gitee 同名 Release 不是预发布")

    def replace_pointer(self, preview, old, path, url, temp):
        # Gitee selects the oldest attachment for the stable path. Verify the new
        # attachment through its independent URL before removing older pointers.
        candidates = self.assets(preview, path.name)
        matching = []
        for asset in candidates:
            target = temp / "gitee-preview-candidate.json"
            remote_file(self.download_url(preview, asset), target)
            data, error = load_manifest(target)
            desired = json.loads(path.read_text(encoding="utf-8"))
            if error:
                raise RuntimeError("Gitee 存在无法核实的同名清单")
            if data == desired:
                matching.append(asset)
            elif data["versionCode"] >= desired["versionCode"] or data["version"] == desired["version"]:
                raise RuntimeError("Gitee 存在同版本不同内容或更新的候选清单")
        if len(matching) > 1:
            raise RuntimeError("Gitee 有多份本次候选清单，需要先核对")
        new = matching[0] if matching else self.upload(preview, path)
        self.verify(preview, new, path, temp)
        for asset in candidates:
            if asset["id"] != new["id"]:
                self.request(f"releases/{preview['id']}/attach_files/{asset['id']}", "DELETE")

    def git_env(self):
        username = os.environ.get("GITEE_GIT_USERNAME", GITEE_REPO.split("/")[0])
        token = base64.b64encode(f"{username}:{self.token}".encode()).decode()
        env = dict(os.environ)
        count = int(env.get("GIT_CONFIG_COUNT", "0"))
        env.update({"GIT_CONFIG_COUNT": str(count + 1), f"GIT_CONFIG_KEY_{count}":
                    "http.https://gitee.com/.extraHeader", f"GIT_CONFIG_VALUE_{count}":
                    f"Authorization: Basic {token}", "GIT_TERMINAL_PROMPT": "0",
                    "GIT_TRACE_REDACT": "1"})
        return env


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None
