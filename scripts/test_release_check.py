# SPDX-License-Identifier: MPL-2.0
"""发布一致性校验的元测试：正常 + 异常注入，验证闸门会 FAIL / UNVERIFIED 而不是误报 PASS。

Run with: python scripts/test_release_check.py

在临时目录里复制真实清单与构建报告，注入以下故障并断言退出码：
  - 清单 sha256 / bytes 被改 → FAIL（exit 1）
  - APK 哈希与清单不符    → FAIL（exit 1）
  - 版本隔离被破坏        → FAIL（exit 1）
  - 旧 APK 当新版本发布    → FAIL（exit 1）
  - 构建形态不对（只读包 / 带实验探测 / 带内部诊断）→ FAIL（exit 1）
  - 未声明就跳过某渠道清单 → FAIL（exit 1）；声明延后 → PASS 且列在 deferred
  - 清单缺失 / 工具不可用  → UNVERIFIED 或 FAIL，绝不 PASS（exit ≠ 0）

版本号从 `beta.json` 读取，不写死在测试里——否则每发一个预览版就要改一次测试。
只读：不修改仓库里的清单、APK 或构建报告，不联网、不发布。
"""

import json
import hashlib
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path
from unittest.mock import patch

import check_release
from release_test_fixture import beta_report, prepare_apk

ROOT = Path(__file__).resolve().parents[1]
CHECK = ROOT / "scripts/check_release.py"
UPDATE = ROOT / "delivery/update"
DELIVERY = ROOT / "delivery"

BASE = "beta.json"
BETA = json.loads((UPDATE / BASE).read_text(encoding="utf-8"))
VERSION = BETA["version"]
APK_NAME = "科信小助手-" + VERSION + ".apk"
BUILD_NAME = "科信小助手-" + VERSION + ".build.json"
RELEASE = json.loads((UPDATE / "update.json").read_text(encoding="utf-8"))
# 本轮 Gitee 未发布时，它的清单停在旧版本；测试按「是否与基准一致」决定是否需要声明延后。
GITEE = json.loads((UPDATE / "beta-gitee.json").read_text(encoding="utf-8"))
GITEE_LAGS = GITEE["version"] != VERSION
DEFER = ["--defer", "beta-gitee.json", "--defer-reason", "测试夹具：该渠道本轮不发布"] if GITEE_LAGS else []


def run(temp, *extra, defer=True):
    args = [sys.executable, str(CHECK), "--channel", "beta", "--local", "--json",
            "--manifests", str(temp / "update"), *extra]
    if defer:
        args += DEFER
    proc = subprocess.run(args, cwd=str(ROOT), capture_output=True, text=True)
    if proc.returncode not in (0, 1, 2):
        raise AssertionError("check_release 异常退出 %d：%s" % (proc.returncode, proc.stderr[-500:]))
    data = json.loads(proc.stdout)
    return proc.returncode, data


def setup(temp):
    (temp / "update").mkdir()
    for name in ("beta.json", "beta-github.json", "beta-gitee.json",
                 "update.json", "update-github.json", "update-gitee.json"):
        shutil.copyfile(UPDATE / name, temp / "update" / name)
    github = dict(BETA, url=f"https://github.com/shynekoo/CampusKit/releases/download/v{VERSION}/campuskit-{VERSION}.apk")
    (temp / "update/beta-github.json").write_text(json.dumps(github), encoding="utf-8")
    prepare_apk(BETA, temp / APK_NAME)
    build = beta_report(BETA)
    (temp / BUILD_NAME).write_text(json.dumps(build, ensure_ascii=False), encoding="utf-8")
    return build


def write_build(temp, build):
    (temp / BUILD_NAME).write_text(json.dumps(build, ensure_ascii=False), encoding="utf-8")


def check_remote_channels(temp):
    apk = b"sample APK for digest comparison"
    manifests = {
        f"beta-{host}.json": dict(BETA, url=f"https://{host}.example/campuskit.apk",
                                 bytes=len(apk), sha256=hashlib.sha256(apk).hexdigest())
        for host in ("github", "gitee")
    }

    def download(url, path, timeout=20):
        if url in (m["url"] for m in manifests.values()):
            path.write_bytes(apk if "github" in url else b"mismatched Gitee APK")
            return ""
        host = "github" if url.startswith("https://github.com/") else "gitee"
        assert url.startswith(f"https://{host}.com/") and url.endswith("/preview/beta.json")
        path.write_text(json.dumps(manifests[f"beta-{host}.json"]), encoding="utf-8")
        return ""

    report = check_release.Report("beta")
    with patch.object(check_release, "download", side_effect=download) as calls, \
            patch.object(check_release, "github_asset", return_value=False):
        check_release.verify_remote(report, "beta", manifests, temp)
    assert calls.call_count == 4
    assertions = {item["check"]: item["status"] for item in report.checks}
    assert assertions == {"remote:beta-github.json:manifest": "PASS",
                          "remote:beta-github.json:apk": "PASS",
                          "remote:beta-gitee.json:manifest": "PASS",
                          "remote:beta-gitee.json:apk": "FAIL"}, assertions
    assert report.status == "FAIL"


def main():
    checked = 0
    with tempfile.TemporaryDirectory(prefix="qzxy-release-check-") as name:
        temp = Path(name)
        build = setup(temp)
        apk = str(temp / APK_NAME)
        build_json = str(temp / BUILD_NAME)
        path = temp / "update" / BASE
        original = json.loads(path.read_text(encoding="utf-8"))

        # 1. 正常：全部一致 → PASS(0)。Gitee 延后已声明，只记 DEFERRED。
        code, data = run(temp, "--apk", apk, "--build-json", build_json)
        assert code == 0, "基准用例应 PASS：%s" % data
        if GITEE_LAGS:
            assert [d["check"] for d in data["deferred"]] == ["manifest:beta-gitee.json"], \
                "Gitee 延后应列在 deferred：%s" % data
        checked += 1

        # 2. 清单 sha256 被改 → FAIL(1)。
        broken = dict(original, sha256="0" * 64)
        path.write_text(json.dumps(broken, ensure_ascii=False), encoding="utf-8")
        code, data = run(temp, "--apk", apk, "--build-json", build_json)
        assert code == 1 and any("apk:digest" in c["check"] for c in data["checks"]), \
            "清单 sha256 被改应 FAIL：%s" % data
        checked += 1
        path.write_text(json.dumps(original, ensure_ascii=False), encoding="utf-8")

        # 3. bytes 被改 → FAIL(1)。
        broken = dict(original, bytes=original["bytes"] + 1)
        path.write_text(json.dumps(broken, ensure_ascii=False), encoding="utf-8")
        code, data = run(temp, "--apk", apk, "--build-json", build_json)
        assert code == 1, "bytes 被改应 FAIL：%s" % data
        checked += 1
        path.write_text(json.dumps(original, ensure_ascii=False), encoding="utf-8")

        # 4. 旧 APK 当新版本：用当前预览清单指向线上正式包 → FAIL(1)。
        old = temp / "old.apk"
        prepare_apk(RELEASE, old)
        code, data = run(temp, "--apk", str(old), "--build-json", build_json)
        assert code == 1 and any(c["check"] == "apk:version" for c in data["checks"]), \
            "旧 APK 当新版本应 FAIL：%s" % data
        checked += 1

        # 5. build.gate 缺失 → UNVERIFIED(2)，不是 PASS。
        no_gate = dict(build)
        no_gate.pop("gate", None)
        write_build(temp, no_gate)
        code, data = run(temp, "--apk", apk, "--build-json", build_json)
        assert code == 2 and data["status"] == "UNVERIFIED", \
            "缺 gate 应 UNVERIFIED：%s" % data
        checked += 1
        write_build(temp, build)

        # 6. gate.skip_tests=true → FAIL(1)：调试包不能发布。
        skipped = dict(build, gate={"status": "skipped", "skip_tests": True})
        write_build(temp, skipped)
        code, data = run(temp, "--apk", apk, "--build-json", build_json)
        assert code == 1 and any(c["check"] == "apk:build-gate" for c in data["checks"]), \
            "skip_tests 的包应 FAIL：%s" % data
        checked += 1
        write_build(temp, build)

        # 7. 版本隔离被破坏：beta 清单的版本号改成正式号 → FAIL(1)。
        crossed = dict(original, version=RELEASE["version"], versionCode=RELEASE["versionCode"])
        path.write_text(json.dumps(crossed, ensure_ascii=False), encoding="utf-8")
        code, data = run(temp, "--apk", apk, "--build-json", build_json)
        assert code == 1 and any("channel" in c["check"] for c in data["checks"]), \
            "渠道串号应 FAIL：%s" % data
        checked += 1
        path.write_text(json.dumps(original, ensure_ascii=False), encoding="utf-8")

        # 8. 构建形态：只读包（field_water_build=false）不得发布 → FAIL(1)。
        readonly = dict(build, field_water_build=False, mode="scan_device_profile_and_order_query_readonly")
        write_build(temp, readonly)
        code, data = run(temp, "--apk", apk, "--build-json", build_json)
        assert code == 1 and any(c["check"] == "apk:field-water" for c in data["checks"]), \
            "只读包应 FAIL：%s" % data
        checked += 1

        # 9. 构建形态：带实验性协议探测 → FAIL(1)。
        write_build(temp, dict(build, experimental_probe_build=True))
        code, data = run(temp, "--apk", apk, "--build-json", build_json)
        assert code == 1 and any(c["check"] == "apk:experimental-probe" for c in data["checks"]), \
            "带探测的包应 FAIL：%s" % data
        checked += 1

        # 10. 构建形态：带内部细节诊断 → FAIL(1)。
        write_build(temp, dict(build, diagnostics_detail=True))
        code, data = run(temp, "--apk", apk, "--build-json", build_json)
        assert code == 1 and any(c["check"] == "apk:diagnostics-detail" for c in data["checks"]), \
            "带内部诊断的包应 FAIL：%s" % data
        checked += 1
        write_build(temp, build)

        # 11. 未声明就跳过某渠道清单 → 不得 PASS；声明延后才放行（基准用例已覆盖放行侧）。
        if GITEE_LAGS:
            code, data = run(temp, "--apk", apk, "--build-json", build_json, defer=False)
            assert code == 1, "未声明延后却存在渠道差异，应 FAIL：%s" % data
            checked += 1
            # 12. 声明延后但不写原因 → 参数错误（exit 2），不允许静默跳过。
            proc = subprocess.run(
                [sys.executable, str(CHECK), "--channel", "beta", "--local", "--json",
                 "--manifests", str(temp / "update"), "--apk", apk, "--build-json", build_json,
                 "--defer", "beta-gitee.json"],
                cwd=str(ROOT), capture_output=True, text=True)
            assert proc.returncode == 2, "延后缺原因应参数报错：%s" % proc.stdout[-200:]
            checked += 1

        # Explicitly deferred default channel: still check the active APK against GitHub.
        args = ("--defer", "beta.json,beta-gitee.json", "--defer-reason", "测试夹具")
        code, data = run(temp, "--apk", apk, "--build-json", build_json, *args, defer=False)
        assert code == 0 and any(c["check"] == "apk:digest" and c["status"] == "PASS"
                                 for c in data["checks"]), data
        checked += 1
        write_build(temp, dict(build, sha256="0" * 64))
        code, data = run(temp, "--apk", apk, "--build-json", build_json, *args, defer=False)
        assert code == 1 and any(c["check"] == "apk:build-json" and c["status"] == "FAIL"
                                 for c in data["checks"]), data
        checked += 1
        write_build(temp, build)
        code, data = run(temp, "--apk", apk, "--build-json", build_json, "--defer",
                         "beta.json,beta-github.json,beta-gitee.json",
                         "--defer-reason", "测试夹具", defer=False)
        assert code == 2 and data["status"] == "UNVERIFIED", data
        checked += 1

        # 清单文件缺失 → FAIL 或 UNVERIFIED，绝不 PASS。
        path.unlink()
        code, data = run(temp, "--apk", apk, "--build-json", build_json)
        assert code != 0 and data["status"] in ("FAIL", "UNVERIFIED"), \
            "清单缺失不能 PASS：%s" % data
        checked += 1

        check_remote_channels(temp)
        checked += 1

    print("PASS: test_release_check（%d 项）" % checked)


if __name__ == "__main__":
    main()
