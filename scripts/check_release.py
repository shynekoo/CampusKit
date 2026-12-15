# SPDX-License-Identifier: MPL-2.0
"""发布一致性闸门：APK、更新清单、签名与 SHA-256 的机器可读校验。

Run with:
    python scripts/check_release.py --channel beta --local           # 本地构建产物 + 六份清单
    python scripts/check_release.py --channel release --local
    python scripts/check_release.py --channel beta --remote          # 在线清单 + 资产（可下载）
    python scripts/check_release.py --manifest PATH --apk PATH --build-json PATH --local

退出码（CI / 发布脚本按此阻断）：
    0 = PASS          所有必需检查通过；
    1 = FAIL          明确发现不一致 / 签名错误 / 版本隔离被破坏；
    2 = UNVERIFIED    必要信息无法取得（工具缺失、网络不通、文件不存在），**不等于 PASS**。

设计原则：
  - 校验强度与客户端 `UpdateCheck.verifyPackage` 对齐：清单的 sha256/bytes 必须与实际包一致，
    签名证书必须与基线一致，包名与 versionCode 必须匹配。
  - FAIL 与 UNVERIFIED 分开：网络暂时不可用时不能伪造 PASS，也不能把它说成「校验失败」。
  - 版本隔离：正式版清单不能是 beta 名，beta 清单必须是 beta 名；同一 versionCode 不能同时
    出现在正式与预览渠道；旧 versionCode 不能在发布清单里被当成新版本重新发布。
  - 不修改任何文件、不联网上传、不执行签名/发布动作；--remote 只做 GET。
"""

import argparse
import hashlib
import json
import os
import re
import subprocess
import sys
import tempfile
import urllib.error
import urllib.parse
import urllib.request
import os
import zipfile
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
UPDATE_DIR = ROOT / "delivery/update"
DELIVERY = ROOT / "delivery"
SDK_TOOLS = Path(os.environ.get("QZXY_ANDROID_SDK") or os.environ.get("ANDROID_HOME")
                 or ROOT / "tools/android-sdk") / "build-tools/36.0.0"
AAPT2 = SDK_TOOLS / ("aapt2.exe" if os.name == "nt" else "aapt2")
APKSIGNER_JAR = SDK_TOOLS / "lib/apksigner.jar"

BETA_VERSION = re.compile(r"^[0-9]{1,2}(\.[0-9]{1,2}){2}-beta\.[1-9][0-9]{0,2}$")
RELEASE_VERSION = re.compile(r"^[0-9]{1,2}(\.[0-9]{1,2}){1,2}$")
LEGACY_VERSION = re.compile(r"^[0-9]{1,2}(\.[0-9]{1,2}){3}$")
SHA256 = re.compile(r"^[0-9a-f]{64}$")
# 签名证书基线：来自已发布且经 `apksigner verify` 验证的正式包，指纹写在源码可读处。
# 换签名密钥必须显式更新这里，并在 CHANGELOG 说明——否则任何换签都会被判为 FAIL。
EXPECTED_SIGNER_SHA256 = "13b968929f5b60e5cf6b5b67a5131678ab80a36f771c07dd93a9624d7ebd4209"
EXPECTED_PACKAGE = "io.qzxy.lite.preview"

MANIFESTS = {
    "release": ["update.json", "update-github.json", "update-gitee.json"],
    "beta": ["beta.json", "beta-github.json", "beta-gitee.json"],
}
# 三个渠道清单除 url 外必须完全一致——否则某一渠道的用户会拿到不同版本或不同摘要。
COMMON_FIELDS = ("version", "versionCode", "bytes", "sha256")

PASS, FAIL, UNVERIFIED = "PASS", "FAIL", "UNVERIFIED"
# DEFERRED：本轮**明确声明**不发布的渠道（`--defer`）。它既不是 PASS 也不是 UNVERIFIED：
# 前者会把「没发」说成「发好了」，后者会让整次发布被一条已知的待办卡死。只有调用方在命令行
# 点名并给出理由时才会出现，报告里逐条列出，不允许用它顶替任何一项真实检查。
DEFERRED = "DEFERRED"


class Report:
    def __init__(self, channel):
        self.channel = channel
        self.checks = []

    def add(self, name, status, detail=""):
        self.checks.append({"check": name, "status": status, "detail": detail})
        return status == FAIL

    def note(self, name, detail):
        return self.add(name, UNVERIFIED, detail)

    def ok(self, name, detail=""):
        return self.add(name, PASS, detail)

    def fail(self, name, detail):
        return self.add(name, FAIL, detail)

    def defer(self, name, detail):
        """本轮不发布的渠道：单独记账，不参与 PASS/UNVERIFIED 判定。"""
        return self.add(name, DEFERRED, detail)

    @property
    def deferred(self):
        return [{"check": c["check"], "detail": c["detail"]}
                for c in self.checks if c["status"] == DEFERRED]

    @property
    def status(self):
        if any(c["status"] == FAIL for c in self.checks):
            return FAIL
        if any(c["status"] == UNVERIFIED for c in self.checks):
            return UNVERIFIED
        return PASS

    def to_dict(self):
        return {"status": self.status, "channel": self.channel,
                "deferred": self.deferred, "checks": self.checks}

    def render(self):
        lines = ["%s: release consistency (channel=%s)" % (self.status, self.channel)]
        for check in self.checks:
            lines.append("  %-11s %s%s" % (check["status"], check["check"],
                                           " — " + check["detail"] if check["detail"] else ""))
        return "\n".join(lines)


def sha256_file(path):
    with path.open("rb") as source:
        return hashlib.file_digest(source, "sha256").hexdigest()


def load_manifest(path):
    try:
        data = json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError) as error:
        return None, "无法读取清单 %s：%s" % (path.name, error)
    missing = [key for key in ("version", "versionCode", "bytes", "sha256", "url", "notes")
               if key not in data]
    if missing:
        return None, "%s 缺字段：%s" % (path.name, ",".join(missing))
    if not isinstance(data["notes"], list) or not data["notes"]:
        return None, "%s 的 notes 为空" % path.name
    if not isinstance(data["versionCode"], int) or data["versionCode"] < 1:
        return None, "%s 的 versionCode 非法" % path.name
    if not isinstance(data["bytes"], int) or data["bytes"] < 1:
        return None, "%s 的 bytes 非法" % path.name
    if not isinstance(data["sha256"], str) or not SHA256.match(data["sha256"]):
        return None, "%s 的 sha256 非法" % path.name
    if not isinstance(data["url"], str) or not data["url"].startswith("https://"):
        return None, "%s 的 url 不是 https" % path.name
    return data, ""


def manifest_kind(version, channel):
    if BETA_VERSION.match(version):
        return "beta"
    if RELEASE_VERSION.match(version):
        return "release"
    if LEGACY_VERSION.match(version):
        return "legacy"
    return "unknown"


def apk_metadata(path):
    """返回 (metadata, error)。error 非空表示工具缺失或 APK 损坏（UNVERIFIED）。"""
    if not path.is_file():
        return None, "APK 不存在：%s" % path
    if not AAPT2.is_file() or not APKSIGNER_JAR.is_file():
        return None, "Android SDK 构建工具缺失；无法读取 APK 元数据（不是校验失败）"
    try:
        badging = subprocess.run([str(AAPT2), "dump", "badging", str(path)],
                                 capture_output=True, text=True, check=True,
                                 encoding="utf-8", errors="replace").stdout
    except (OSError, subprocess.CalledProcessError):
        return None, "aapt2 dump badging 失败：%s" % path.name
    first = next((line for line in badging.splitlines() if line.startswith("package:")), "")
    name = re.search(r"name='([^']+)'", first)
    code = re.search(r"versionCode='([0-9]+)'", first)
    version = re.search(r"versionName='([^']+)'", first)
    if not (name and code and version):
        return None, "aapt2 输出里读不到包名 / versionCode / versionName"
    try:
        verify = subprocess.run(["java", "-jar", str(APKSIGNER_JAR),
                                 "verify", "--print-certs", str(path)],
                                capture_output=True, text=True, check=True,
                                encoding="utf-8", errors="replace").stdout
    except (OSError, subprocess.CalledProcessError):
        return None, "apksigner verify 失败（签名无效或工具不可用）：%s" % path.name
    signers = re.findall(r"Signer #\d+ certificate SHA-256 digest:\s*([0-9a-f]{64})", verify)
    return {"package": name.group(1), "versionCode": int(code.group(1)),
            "version": version.group(1), "signers": signers,
            "sha256": sha256_file(path), "bytes": path.stat().st_size}, ""


def check_manifest_group(report, channel, manifests, defer=(), reason=""):
    """六份清单的字段一致性与版本隔离。

    `defer` 里点名的清单本轮不发布：不读、不比对、只记一条 DEFERRED。这样「Gitee 还没发」
    不会被伪装成「三渠道一致」，也不会因为一份已知的待办把整次发布卡死。
    """
    deferred = set(defer or ())
    loaded = {}
    for name in MANIFESTS[channel]:
        if name in deferred:
            report.defer("manifest:" + name,
                         "本轮不发布该渠道，未参与一致性比对（%s）" % (reason or "未写原因"))
            continue
        path = manifests / name
        data, error = load_manifest(path)
        if error:
            report.fail("manifest:" + name, error)
            continue
        loaded[name] = data
        kind = manifest_kind(data["version"], channel)
        want = channel
        if kind != want:
            report.fail("manifest:%s:channel" % name,
                        "%s 的 version=%s 属于 %s 渠道，期望 %s"
                        % (name, data["version"], kind, want))
        else:
            report.ok("manifest:%s:channel" % name)
    # 参与比对的清单必须齐全；全部延后等于「什么都没验证」。
    expected = [name for name in MANIFESTS[channel] if name not in deferred]
    if not expected:
        report.note("manifest:group", "该渠道全部清单被延后，本轮没有可校验的清单")
        return loaded
    if len(loaded) != len(expected):
        report.note("manifest:group", "部分清单不可用，跳过跨渠道比对")
        return loaded
    # 三渠道除 url 外必须同版本同摘要同大小。
    baseline_name = expected[0]
    baseline = loaded[baseline_name]
    for name, data in loaded.items():
        differences = [key for key in COMMON_FIELDS if data[key] != baseline[key]]
        if differences:
            report.fail("manifest:%s:cross-channel" % name,
                        "与 %s 不一致：%s" % (baseline_name, ",".join(differences)))
        else:
            report.ok("manifest:%s:cross-channel" % name)
    return loaded


def check_version_isolation(report, manifests, all_channel_manifests):
    """正式版与 Beta 的版本隔离：同一 versionCode 不得同时出现在两个渠道。

    注意：项目已发布的历史状态是 Beta(237) > 正式(236)——beta 先于正式发出。
    这是既有事实，新构建的「正式号必须高于所有 beta」由 `build_preview.check_version_code`
    保证；这里不把历史状态判成当前发布失败，只在报告里如实记录，避免所有发布被历史卡死。
    """
    release_codes = {d["versionCode"] for d in all_channel_manifests["release"].values()}
    beta_codes = {d["versionCode"] for d in all_channel_manifests["beta"].values()}
    if not release_codes or not beta_codes:
        report.note("version:isolation", "正式/Beta 清单不齐全，无法比对")
        return
    overlap = release_codes & beta_codes
    if overlap:
        report.fail("version:isolation", "正式与 Beta 共用 versionCode：%s" % sorted(overlap))
        return
    detail = "正式 %s / Beta %s" % (sorted(release_codes), sorted(beta_codes))
    if min(release_codes) < max(beta_codes):
        detail += "（历史状态：Beta 版本号高于正式，属已发布事实；新构建须由 build_preview 保证反超）"
    report.ok("version:isolation", detail)


def check_old_apk(report, manifests, loaded, all_channel_manifests):
    """旧包重发检测：清单声明的版本不能指向另一个版本的 APK。

    三渠道清单除 url 外本就应当一致，所以不能拿清单之间相同来判重发。真正的风险是
    「version=2.6.0 的清单指向一个实际 versionName=2.5.9 的包」——见 apk:version/apk:digest
    的比对。这里额外检查：清单 url 的文件名里若带版本号，必须与清单 version 对应。
    """
    checked = 0
    for channel, group in all_channel_manifests.items():
        for name, data in group.items():
            url_name = data["url"].split("?")[0].rsplit("/", 1)[-1]
            found = re.findall(r"(\d+\.\d+\.\d+(?:-beta\.\d+)?)", url_name)
            if found and found[0] != data["version"]:
                report.fail("version:republish:%s" % name,
                            "%s 的 url 文件名带版本 %s，与清单 version=%s 不符（疑似旧包重发）"
                            % (name, found[0], data["version"]))
                return
            checked += 1
    report.ok("version:republish", "%d 份清单的 url 文件名版本与清单一致" % checked)


def check_apk_against_manifest(report, data, apk, build_json, channel="beta"):
    """APK 元数据 / 签名 / 摘要 / 大小，与清单和 .build.json 三方比对。"""
    meta, error = apk_metadata(apk)
    if error:
        report.note("apk:metadata", error)
        return
    report.ok("apk:metadata", "package=%s versionCode=%d version=%s"
              % (meta["package"], meta["versionCode"], meta["version"]))
    if meta["package"] != EXPECTED_PACKAGE:
        report.fail("apk:package", "包名 %s 与基线 %s 不一致" % (meta["package"], EXPECTED_PACKAGE))
    else:
        report.ok("apk:package")
    signers = set(meta["signers"])
    if len(signers) != 1 or signers != {EXPECTED_SIGNER_SHA256}:
        report.fail("apk:signature", "签名证书与发行基线不一致")
    else:
        report.ok("apk:signature")
    if meta["versionCode"] != data["versionCode"] or meta["version"] != data["version"]:
        report.fail("apk:version",
                    "APK(%s,%d) 与清单(%s,%d) 不一致"
                    % (meta["version"], meta["versionCode"], data["version"], data["versionCode"]))
    else:
        report.ok("apk:version")
    if meta["bytes"] != data["bytes"] or meta["sha256"] != data["sha256"]:
        report.fail("apk:digest",
                    "APK 实际 %d 字节 / %s，清单写 %d 字节 / %s"
                    % (meta["bytes"], meta["sha256"][:12], data["bytes"], data["sha256"][:12]))
    else:
        report.ok("apk:digest")
    if build_json is None:
        report.note("apk:build-json", "未提供 .build.json，跳过产物报告比对（不是 PASS）")
        return
    # .build.json 结构与更新清单不同，单独读。
    try:
        build = json.loads(build_json.read_text(encoding="utf-8"))
    except (OSError, ValueError) as error:
        report.note("apk:build-json", "无法读取 .build.json：%s" % error)
        return
    if build.get("sha256") != meta["sha256"] or build.get("bytes") != meta["bytes"]:
        report.fail("apk:build-json", ".build.json 的 sha256/bytes 与 APK 不一致")
    else:
        report.ok("apk:build-json", "版本 %s / 渠道 %s" % (build.get("version"), build.get("channel")))
    gate = build.get("gate")
    if gate is None:
        # 整改前生成的 .build.json 没有 gate 字段：这是「无法证明闸门通过」，不是「闸门失败」。
        report.note("apk:build-gate", ".build.json 缺少 gate 字段（旧构建产物，无法证明闸门通过）")
    elif not isinstance(gate, dict) or gate.get("status") != "passed":
        report.fail("apk:build-gate", ".build.json 的闸门状态不是 passed：%s" % gate)
    else:
        report.ok("apk:build-gate", "gate.status=passed")
    check_build_shape(report, build, channel)


def check_build_shape(report, build, channel):
    """分发包的形态约束：有用水功能、无实验代码、无内部诊断、渠道标记正确。

    这四项在 `.build.json` 里是可机读的，所以「这个包是不是正常发布构建」不该靠发布者记得
    命令行——只要报告里的形态不对，闸门就拦住。`--field-water` 的名字像现场测试开关，实际是
    **正常发布的必带参数**（它才把 `client/fieldtest` 的用水控制编进包）；不带它产出的是只读包，
    2.5.7 就是这样丢过一次扫码后跳转用水的功能。
    """
    mode = build.get("mode")
    if mode != "campus_release":
        report.fail("apk:build-mode",
                    "mode=%s；分发包必须是 campus_release（即带 --field-water）" % (mode,))
    else:
        report.ok("apk:build-mode", "campus_release")
    if build.get("field_water_build") is not True:
        report.fail("apk:field-water",
                    "field_water_build=%s；不带 --field-water 的只读包缺少用水控制"
                    % (build.get("field_water_build"),))
    else:
        report.ok("apk:field-water")
    if build.get("experimental_probe_build") is not False:
        report.fail("apk:experimental-probe",
                    "experimental_probe_build=%s；实验性协议探测不得进入分发包"
                    % (build.get("experimental_probe_build"),))
    else:
        report.ok("apk:experimental-probe")
    if build.get("diagnostics_detail") is not False:
        report.fail("apk:diagnostics-detail",
                    "diagnostics_detail=%s；内部细节诊断只允许 --diagnostics 排障构建"
                    % (build.get("diagnostics_detail"),))
    else:
        report.ok("apk:diagnostics-detail")
    if build.get("channel") != channel:
        report.fail("apk:build-channel",
                    "构建报告渠道是 %s，本次按 %s 发布" % (build.get("channel"), channel))
    else:
        report.ok("apk:build-channel", channel)


def download(url, target, timeout=20):
    req = urllib.request.Request(url, headers={"User-Agent": "CampusKit-release-check/1.0"})
    try:
        with urllib.request.urlopen(req, timeout=timeout) as response, target.open("wb") as sink:
            while True:
                chunk = response.read(65536)
                if not chunk:
                    break
                sink.write(chunk)
        return ""
    except urllib.error.HTTPError as error:
        return "下载失败：HTTP %d" % error.code
    except (urllib.error.URLError, OSError, ValueError) as error:
        return "下载失败：%s" % type(error).__name__


GITHUB_ASSET = re.compile(
    r"https://github\.com/([^/]+)/([^/]+)/releases/download/([^/?#]+)/([^/?#]+)")


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None


def github_asset_ranges(endpoint, size, target):
    """Read an authenticated GitHub asset using bounded CDN requests."""
    token = subprocess.check_output(["gh", "auth", "token", "--hostname", "github.com"],
                                    stderr=subprocess.DEVNULL, text=True, timeout=15).strip()
    opener = urllib.request.build_opener(NoRedirect)
    request = urllib.request.Request(f"https://api.github.com/{endpoint}", headers={
        "Authorization": "Bearer " + token, "Accept": "application/octet-stream",
        "User-Agent": "CampusKit-release-check/1.0",
    })
    try:
        with opener.open(request, timeout=25):
            return False
    except urllib.error.HTTPError as response:
        with response:
            url = response.headers.get("Location") if response.code == 302 else None
    address = urllib.parse.urlsplit(url or "")
    if address.scheme != "https" or address.netloc not in {
        "release-assets.githubusercontent.com", "objects.githubusercontent.com",
    }:
        return False

    chunk_size = 128 * 1024

    def read_part(start):
        end = min(start + chunk_size, size) - 1
        part = urllib.request.Request(url, headers={"Range": f"bytes={start}-{end}",
                                                    "User-Agent": "CampusKit-release-check/1.0"})
        for attempt in range(2):
            try:
                with opener.open(part, timeout=35) as response:
                    expected = end - start + 1
                    full_response = response.status == 200 and expected == size
                    matching_range = (response.status == 206 and
                                      response.headers.get("Content-Range") == f"bytes {start}-{end}/{size}")
                    if not (full_response or matching_range):
                        raise ValueError("GitHub 返回的分段范围不符")
                    data = response.read(expected + 1)
                    if len(data) != expected:
                        raise ValueError("GitHub 返回的分段大小不符")
                    return data
            except (urllib.error.URLError, OSError):
                if attempt == 1:
                    raise

    with ThreadPoolExecutor(max_workers=12) as pool, target.open("wb") as sink:
        for part in pool.map(read_part, range(0, size, chunk_size)):
            sink.write(part)
    return target.stat().st_size == size


def download_github_asset(owner, repo, asset_id, size, target):
    endpoint = f"repos/{urllib.parse.quote(owner, safe='')}/{urllib.parse.quote(repo, safe='')}/releases/assets/{int(asset_id)}"
    if 0 < size <= 128 * 1024 * 1024:
        try:
            if github_asset_ranges(endpoint, size, target):
                return True
        except (OSError, ValueError, subprocess.SubprocessError):
            pass
    try:
        with target.open("wb") as sink:
            saved = subprocess.run(
                ["gh", "api", endpoint, "-H", "Accept: application/octet-stream"],
                stdout=sink, stderr=subprocess.PIPE, timeout=90)
    except (OSError, subprocess.SubprocessError):
        return False
    return not saved.returncode and size > 0 and target.stat().st_size == size


def github_asset(url, target):
    """Save a release asset through the GitHub API when the CDN read fails.

    The public {@code releases/download} route answers through a CDN that some networks
    cannot reach or reach only very slowly, while {@code gh api} uses the API host. Both
    paths return the same bytes, and the caller still checks the size and SHA-256 against
    the manifest, so this is a transport fallback, not a weaker check. Returns whether the
    file was written.
    """
    match = GITHUB_ASSET.fullmatch(url)
    if match:
        owner, repo, tag, name = match.groups()
        endpoint = f"repos/{owner}/{repo}/releases/tags/{urllib.parse.unquote(tag)}"
    else:
        match = re.fullmatch(r"https://github\.com/([^/]+)/([^/]+)/releases/latest/download/([^/?#]+)", url)
        if not match:
            return False
        owner, repo, name = match.groups()
        endpoint = f"repos/{owner}/{repo}/releases/latest"
    try:
        listing = subprocess.run(
            ["gh", "api", endpoint, "--jq", '.assets | map({id, name, size})'],
            capture_output=True, text=True, timeout=30)
    except (OSError, subprocess.SubprocessError):
        return False
    if listing.returncode:
        return None if "Not Found" in (listing.stderr or "") else False
    try:
        archive = next((asset for asset in json.loads(listing.stdout)
                        if asset["name"] == urllib.parse.unquote(name)), None)
        return archive is not None and download_github_asset(owner, repo, archive["id"], archive["size"], target)
    except (KeyError, TypeError, ValueError):
        return False


def fetch(url, target, timeout=20):
    """Read an address, preferring the GitHub API for release assets.

    {@code releases/download} answers through a CDN that is unreachable or very slow on
    some networks, and it can also serve a stale generation of a rewritten asset. The API
    route returns the same bytes, so it is tried first and the public URL stays the
    fallback for every other host.
    """
    result = github_asset(url, target)
    if result is True:
        return ""
    if result is None:
        return "下载失败：HTTP 404"
    return download(url, target, timeout=timeout)


def update_urls():
    source = ROOT / "client/core/src/io/qzxy/lite/core/UpdateSources.java"
    return dict(re.findall(r'\b((?:WORKBUDDY|GITHUB|GITEE)_(?:RELEASE|BETA))\s*=\s*"([^"]+)"',
                           source.read_text(encoding="utf-8")))


def require_new_github_version(version, code, path):
    urls = update_urls()
    for key in ("GITHUB_RELEASE", "GITHUB_BETA"):
        error = fetch(urls[key], path)
        if error:
            # 固定 preview tag 尚无 Release 时 GitHub 返回 404：视为没有已发布的预览清单，
            # 仍不放过网络不可核实（UNVERIFIED）与正式清单缺失。
            if key == "GITHUB_BETA" and error == "下载失败：HTTP 404":
                continue
            raise RuntimeError(f"{key} 线上版本无法核实：{error}")
        published, error = load_manifest(path)
        if error or published["versionCode"] >= code or published["version"] == version:
            raise RuntimeError(f"{key} 线上清单异常、版本名已发布或版本号未递增")


def verify_remote(report, channel, loaded, tmp):
    """按客户端的更新地址复核每份参与发布的清单。"""
    urls = update_urls()
    for name, local in loaded.items():
        host = name.removesuffix(".json").partition("-")[2] or "workbuddy"
        url = urls.get(f"{host.upper()}_{channel.upper()}")
        if not url or not url.startswith("https://"):
            report.note(f"remote:{name}:manifest", "客户端更新地址不可用")
            continue
        verify_remote_manifest(report, name, url, local, tmp)


def verify_remote_manifest(report, name, url, local, tmp):
    check = f"remote:{name}"
    path = tmp / ("remote-" + name)
    error = fetch(url, path)
    if error:
        report.note(check + ":manifest", error)
        return
    remote, error = load_manifest(path)
    if error:
        report.fail(check + ":manifest", error)
        return
    diff = [key for key in (*COMMON_FIELDS, "url") if remote[key] != local[key]]
    if diff:
        report.fail(check + ":manifest", "线上与本地清单不一致：%s" % ",".join(diff))
        return
    report.ok(check + ":manifest")
    apk = tmp / (name + ".apk")
    error = fetch(remote["url"], apk, timeout=45)
    if error:
        report.note(check + ":apk", error + "（不能据此判定 PASS）")
        return
    if sha256_file(apk) != remote["sha256"] or apk.stat().st_size != remote["bytes"]:
        report.fail(check + ":apk", "线上 APK 的 sha256/bytes 与清单不一致")
    else:
        report.ok(check + ":apk")


def resolve_local_apk(manifests, data, channel, explicit, version_hint=None):
    if explicit:
        return Path(explicit)
    version = version_hint or data["version"]
    exact = DELIVERY / ("科信小助手-" + version + ".apk")
    if exact.is_file():
        return exact
    # 渠道内已发布产物的固定 ASCII 名（下载站 / GitHub / Gitee）。
    for name in sorted(manifests.glob("*.apk")):
        if version in name.name:
            return name
    return Path("__missing__.apk")


def resolve_build_json(manifests, data, explicit, version_hint=None):
    if explicit:
        return Path(explicit)
    version = version_hint or data["version"]
    exact = DELIVERY / ("科信小助手-" + version + ".build.json")
    return exact if exact.is_file() else None


def main(argv=None):
    parser = argparse.ArgumentParser(description="发布一致性校验（APK / 清单 / 签名 / 摘要）")
    parser.add_argument("--channel", choices=["release", "beta"], default="release")
    parser.add_argument("--local", action="store_true", help="校验本地构建产物与源码树清单")
    parser.add_argument("--remote", action="store_true", help="校验线上清单与资产（只 GET）")
    parser.add_argument("--manifests", default=str(UPDATE_DIR), help="清单目录")
    parser.add_argument("--manifest", help="只校验指定清单（覆盖 --channel 的清单组）")
    parser.add_argument("--apk", help="指定 APK（否则按版本名在 delivery/ 查找）")
    parser.add_argument("--build-json", help="指定 .build.json（否则按版本名查找）")
    parser.add_argument("--json", action="store_true", help="输出机器可读 JSON")
    parser.add_argument("--defer", default="",
                        help="本轮明确不发布的清单名，逗号分隔（如 beta-gitee.json）；"
                             "被延后的清单记 DEFERRED，不参与一致性比对")
    parser.add_argument("--defer-reason", default="",
                        help="延后原因，写进报告；有 --defer 时必须给出，避免静默跳过")
    args = parser.parse_args(argv)

    if not args.local and not args.remote:
        parser.error("至少指定 --local 或 --remote")
    defer = tuple(name.strip() for name in args.defer.split(",") if name.strip())
    unknown = [name for name in defer if name not in sum(MANIFESTS.values(), [])]
    if unknown:
        parser.error("--defer 里有未知清单：%s" % ",".join(unknown))
    if defer and not args.defer_reason.strip():
        parser.error("--defer 必须同时给 --defer-reason，写明本轮为什么发不了该渠道")
    manifests = Path(args.manifests)
    report = Report(args.channel)

    # 另一个渠道的清单只读字段，不把它的失败混进本渠道报告。
    all_channel = {}
    for channel in ("release", "beta"):
        all_channel[channel] = {}
        for name in MANIFESTS[channel]:
            data, _ = load_manifest(manifests / name)
            if data:
                all_channel[channel][name] = data
    loaded = check_manifest_group(report, args.channel, manifests, defer, args.defer_reason)
    check_version_isolation(report, manifests, all_channel)
    check_old_apk(report, manifests, loaded, all_channel)

    with tempfile.TemporaryDirectory(prefix="campuskit-release-check-") as temp:
        tmp = Path(temp)
        if args.local:
            base = next((name for name in MANIFESTS[args.channel] if name not in defer), None)
            data = loaded.get(base)
            if data is None:
                report.note("apk:metadata", "基准清单不可用，无法定位 APK")
            else:
                build = resolve_build_json(manifests, data, args.build_json)
                # 清单版本与构建报告版本不一致时，用清单版本定位——这个不一致本身会在
                # apk:version / apk:build-json 里被抓到，不能被「按报告版本找包」掩盖。
                apk = resolve_local_apk(manifests, data, args.channel, args.apk,
                                        version_hint=data["version"])
                check_apk_against_manifest(report, data, apk, build, args.channel)
        if args.remote:
            verify_remote(report, args.channel, loaded, tmp)

    status = report.status
    if args.json:
        print(json.dumps(report.to_dict(), ensure_ascii=False, indent=2))
    else:
        print(report.render())
    return {PASS: 0, FAIL: 1, UNVERIFIED: 2}[status]


if __name__ == "__main__":
    sys.exit(main())
