# SPDX-License-Identifier: MPL-2.0
"""发布闸门元测试：验证「检查失败/跳过/缺失一律阻断，全部通过才放行」。

Run with: python scripts/test_publish_gate.py

使用临时目录 + 真实签名 APK 的副本，通过 monkeypatch `build_paths` 把产物指向临时目录；
没有本地产物时下载已发布 APK 并复核固定摘要；不写仓库、不上传、不构建。验证：
  1. gate=passed + 全部检查通过 → can_publish=True，退出 0
  2. gate=skipped（--skip-tests 产物）→ 阻断，退出非 0
  3. 清单 sha256 被改 → 阻断
  4. 产物缺失 → 阻断
  5. gate 字段缺失（旧构建）→ UNVERIFIED，阻断
  6. 声明延后却不写原因 → 阻断（不允许静默跳过某渠道）

版本号从 `beta.json` 读取，不写死；Gitee 未发布时按「声明延后」的方式透传，与真实发布一致。
"""

import json
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path
from release_test_fixture import beta_report, prepare_apk

ROOT = Path(__file__).resolve().parents[1]
GATE = ROOT / "scripts/publish_gate.py"
UPDATE = ROOT / "delivery/update"
BETA = json.loads((UPDATE / "beta.json").read_text(encoding="utf-8"))
VERSION = BETA["version"]
APK = ROOT / "delivery" / ("科信小助手-" + VERSION + ".apk")
BUILD = ROOT / "delivery" / ("科信小助手-" + VERSION + ".build.json")
GITEE = json.loads((UPDATE / "beta-gitee.json").read_text(encoding="utf-8"))
GITEE_LAGS = GITEE["version"] != VERSION


def run_gate(temp, extra=None):
    """在临时目录里跑闸门：把交付目录替换为 temp，避免触碰仓库产物。"""
    args = ["--channel", "beta", "--version", VERSION, "--json"]
    if GITEE_LAGS:
        args += ["--defer", "beta-gitee.json", "--defer-reason", "测试夹具：该渠道本轮不发布"]
    args += extra or []
    code = (
        "import sys, json; "
        "sys.path.insert(0, r'%s'); "
        "import publish_gate as g; "
        "from pathlib import Path; "
        "t = Path(r'%s'); "
        "g.DELIVERY = t; g.UPDATE = t / 'update'; "
        "sys.exit(g.main(%r))"
    ) % (str(ROOT / "scripts"), str(temp), args)
    proc = subprocess.run([sys.executable, "-c", code], cwd=str(ROOT),
                          capture_output=True, text=True)
    if proc.returncode not in (0, 1, 2):
        raise AssertionError("闸门异常退出 %d：%s" % (proc.returncode, proc.stderr[-600:]))
    try:
        return proc.returncode, json.loads(proc.stdout)
    except ValueError:
        return proc.returncode, {}


def setup(temp):
    (temp / "update").mkdir()
    for name in ("beta.json", "beta-github.json", "beta-gitee.json",
                 "update.json", "update-github.json", "update-gitee.json"):
        shutil.copyfile(UPDATE / name, temp / "update" / name)
    github = dict(BETA, url=f"https://github.com/shynekoo/CampusKit/releases/download/v{VERSION}/campuskit-{VERSION}.apk")
    (temp / "update/beta-github.json").write_text(json.dumps(github), encoding="utf-8")
    prepare_apk(BETA, temp / APK.name)
    build = beta_report(BETA)
    (temp / BUILD.name).write_text(json.dumps(build, ensure_ascii=False), encoding="utf-8")
    return build


def main():
    checked = 0
    with tempfile.TemporaryDirectory(prefix="qzxy-publish-gate-") as name:
        temp = Path(name)
        build = setup(temp)

        # 1. 全部通过 → 放行。
        code, result = run_gate(temp)
        assert code == 0 and result["can_publish"] is True, "基准用例应放行：%s" % result
        if GITEE_LAGS:
            assert result["deferred"], "Gitee 延后应出现在 deferred 里：%s" % result
        checked += 1

        # 2. --skip-tests 产物 → 阻断。
        skipped = dict(build, gate={"status": "skipped", "skip_tests": True, "checks": []})
        (temp / BUILD.name).write_text(json.dumps(skipped, ensure_ascii=False), encoding="utf-8")
        code, result = run_gate(temp)
        assert code != 0 and result.get("can_publish") is False, "调试包不应放行：%s" % result
        checked += 1
        (temp / BUILD.name).write_text(json.dumps(build, ensure_ascii=False), encoding="utf-8")

        # 3. 清单 sha256 被改 → 阻断。
        manifest = temp / "update" / "beta.json"
        original = manifest.read_text(encoding="utf-8")
        broken = json.loads(original)
        broken["sha256"] = "f" * 64
        manifest.write_text(json.dumps(broken, ensure_ascii=False), encoding="utf-8")
        code, result = run_gate(temp)
        assert code != 0 and result.get("can_publish") is False, "哈希被改不应放行：%s" % result
        checked += 1
        manifest.write_text(original, encoding="utf-8")

        # 4. gate 字段缺失 → UNVERIFIED 阻断。
        no_gate = dict(build)
        no_gate.pop("gate", None)
        (temp / BUILD.name).write_text(json.dumps(no_gate, ensure_ascii=False), encoding="utf-8")
        code, result = run_gate(temp)
        assert code != 0 and result.get("status") == "UNVERIFIED", "缺 gate 应 UNVERIFIED：%s" % result
        checked += 1
        (temp / BUILD.name).write_text(json.dumps(build, ensure_ascii=False), encoding="utf-8")

        # 5. 产物缺失 → 阻断。
        apk = temp / APK.name
        apk.rename(apk.with_suffix(".apk.bak"))
        code, result = run_gate(temp)
        assert code != 0 and result.get("can_publish") is False, "缺 APK 不应放行：%s" % result
        checked += 1
        apk.with_suffix(".apk.bak").rename(apk)

        # 6. 声明延后但不写原因 → 阻断（不允许静默跳过某渠道）。
        code, result = run_gate(temp, ["--defer", "beta-gitee.json", "--defer-reason", ""])
        assert code != 0, "延后缺原因应阻断：%s" % result
        checked += 1

    print("PASS: test_publish_gate（%d 项）" % checked)


if __name__ == "__main__":
    main()
