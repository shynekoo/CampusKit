# SPDX-License-Identifier: MPL-2.0
"""上传前阻断闸门：任何APK/清单在写往 GitHub、Gitee、下载站之前必须先过这里。

Run with:
    python scripts/publish_gate.py --channel beta  --version 2.6.1-beta.1
    python scripts/publish_gate.py --channel release --version 2.6.0
    python scripts/publish_gate.py --channel beta --version 2.6.1-beta.1 --remote

设计要点：
  - 只读构建产物与清单，不上传、不改文件、不签名。
  - 三道独立检查，全部通过才返回 0：
      1. `.build.json` 的 gate.status == passed 且 skip_tests == false（调试包不可发布）；
      2. 对最终 APK 再跑一次 `test_secrets.py --apk`（防止中间产物/清单被替换）；
      3. `check_release.py` 校验包名、versionCode、签名证书、SHA-256、大小与三渠道清单。
  - 任一检查 FAIL / UNVERIFIED / 结果缺失 → 返回非零，调用方（发布脚本）必须据此阻断。
  - `--remote` 打开线上清单/资产复核；网络失败如实报 UNVERIFIED 并阻断，不伪造 PASS。
  - 本项目发布跨 GitHub/Gitee/下载站，无法做到原子。闸门在**上传前**一次性判定全部渠道；
    若某渠道上传中途失败，调用方应保留本闸门的输出（JSON），用相同版本重跑闸门后再续传——
    清单在上传前已全部校验一致，不会出现「A 渠道新包、B 渠道旧包」的静默半发布。
"""

import argparse
import json
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
DELIVERY = ROOT / "delivery"
UPDATE = ROOT / "delivery/update"
PASS, FAIL, UNVERIFIED = "PASS", "FAIL", "UNVERIFIED"
# 与 check_release 的 DEFERRED 同义：本轮点名不发的渠道。它不参与 PASS/UNVERIFIED 判定，
# 只出现在报告的 deferred 列表里——「没发」既不写成「发好了」，也不让整次发布被它卡死。
DEFERRED = "DEFERRED"


def build_paths(version):
    apk = DELIVERY / ("科信小助手-" + version + ".apk")
    build_json = DELIVERY / ("科信小助手-" + version + ".build.json")
    return apk, build_json


def run_json(script, *args, timeout=180):
    try:
        proc = subprocess.run([sys.executable, str(ROOT / "scripts" / (script + ".py")),
                               *map(str, args), "--json"], cwd=str(ROOT), capture_output=True, text=True,
                              timeout=timeout)
    except (OSError, subprocess.TimeoutExpired) as error:
        return UNVERIFIED, {"error": str(error)}
    if proc.returncode not in (0, 1, 2):
        return UNVERIFIED, {"error": (proc.stderr or proc.stdout)[-500:]}
    try:
        data = json.loads(proc.stdout)
    except ValueError:
        return UNVERIFIED, {"error": "非 JSON 输出：" + proc.stdout[-300:]}
    return {0: PASS, 1: FAIL, 2: UNVERIFIED}[proc.returncode], data


def defer_args(args):
    """把本轮延后的渠道原样透传给 check_release。"""
    if not args.defer:
        return []
    return ["--defer", args.defer, "--defer-reason", args.defer_reason]


def main(argv=None):
    parser = argparse.ArgumentParser(description="发布前安全闸门（上传前阻断）")
    parser.add_argument("--channel", choices=["release", "beta"], required=True)
    parser.add_argument("--version", required=True, help="与 APK / .build.json 文件名一致的版本")
    parser.add_argument("--remote", action="store_true", help="同时复核线上清单与资产")
    parser.add_argument("--delivery-dir", type=Path)
    parser.add_argument("--manifests", type=Path, default=UPDATE)
    parser.add_argument("--json", action="store_true", help="输出机器可读 JSON")
    parser.add_argument("--defer", default="",
                        help="本轮明确不发布的清单名，逗号分隔；透传给 check_release 记 DEFERRED")
    parser.add_argument("--defer-reason", default="", help="延后原因；有 --defer 时必填")
    args = parser.parse_args(argv)

    apk, build_json = build_paths(args.version)
    if args.delivery_dir is not None:
        apk, build_json = (args.delivery_dir.resolve() / path.name for path in (apk, build_json))
    checks = []
    deferred = []
    if args.defer and not args.defer_reason.strip():
        print("BLOCKED: --defer 必须同时给 --defer-reason，写明本轮为什么发不了该渠道。")
        return 1

    def record(name, status, detail=""):
        checks.append({"check": name, "status": status, "detail": detail})

    # 1. 构建闸门状态：artifact 与报告必须同时存在；gate 必须是 passed 且未跳过测试。
    if not build_json.is_file() or not apk.is_file():
        record("build-gate", UNVERIFIED,
               "缺少产物：apk=%s build_json=%s" % (apk.is_file(), build_json.is_file()))
    else:
        try:
            build = json.loads(build_json.read_text(encoding="utf-8"))
        except (OSError, ValueError) as error:
            record("build-gate", UNVERIFIED, "无法读取 .build.json：%s" % error)
        else:
            gate = build.get("gate")
            if not isinstance(gate, dict):
                record("build-gate", UNVERIFIED, ".build.json 无 gate 字段（无法证明闸门通过）")
            elif gate.get("status") != "passed" or gate.get("skip_tests") is not False:
                record("build-gate", FAIL,
                       "gate=%s（skip_tests=%s）；--skip-tests 产物只能内部调试"
                       % (gate.get("status"), gate.get("skip_tests")))
            else:
                record("build-gate", PASS, "checks=%s" % ",".join(gate.get("checks", [])))
            if build.get("version") != args.version:
                record("build-version", FAIL,
                       ".build.json 版本 %s 与请求 %s 不一致" % (build.get("version"), args.version))

    # 2. APK 级敏感信息复扫：与构建时那次独立，防止产物被替换。
    if apk.is_file():
        status, data = run_json("test_secrets", "--all-files", str(apk))
        record("apk-secrets", status,
               "; ".join(data.get("failures", []))[:300] if status != PASS else "无命中")
    else:
        record("apk-secrets", UNVERIFIED, "APK 不存在，无法复查")

    # 3. 发布一致性：包名 / 版本 / 签名 / 摘要 / 六份清单 / 版本隔离。
    # 显式传 --manifests，保证 mock/dry-run 用的是本次闸门看到的清单，而不是代码默认目录。
    status, data = run_json("check_release", "--channel", args.channel, "--local",
                            "--manifests", str(args.manifests.resolve()), "--apk", str(apk),
                            "--build-json", str(build_json), *defer_args(args))
    deferred = data.get("deferred", [])
    record("release-consistency", status,
           "; ".join("%s:%s" % (c["check"], c["status"])
                     for c in data.get("checks", []) if c["status"] != PASS)[:400]
           if status != PASS else "全部一致")
    if args.remote:
        status, data = run_json("check_release", "--channel", args.channel, "--remote",
                                "--manifests", str(args.manifests.resolve()),
                                *defer_args(args))
        record("remote-consistency", status,
               "; ".join("%s:%s" % (c["check"], c["status"])
                         for c in data.get("checks", []) if c["status"] != PASS)[:400]
               if status != PASS else "线上清单与资产一致")

    if any(c["status"] == FAIL for c in checks):
        overall = FAIL
    elif any(c["status"] == UNVERIFIED for c in checks):
        overall = UNVERIFIED
    else:
        overall = PASS

    result = {"status": overall, "channel": args.channel, "version": args.version,
              "can_publish": overall == PASS, "deferred": deferred, "checks": checks}
    if args.json:
        print(json.dumps(result, ensure_ascii=False, indent=2))
    else:
        print("%s: publish gate (channel=%s, version=%s)" % (overall, args.channel, args.version))
        for check in checks:
            print("  %-11s %s%s" % (check["status"], check["check"],
                                    " — " + check["detail"] if check["detail"] else ""))
        for item in deferred:
            print("  %-11s %s — %s" % (DEFERRED, item["check"], item["detail"]))
        print("can_publish=%s" % result["can_publish"])
    # PASS=0；FAIL=1；UNVERIFIED=2——调用方一律按非零阻断，不把 UNVERIFIED 当成功。
    return {PASS: 0, FAIL: 1, UNVERIFIED: 2}[overall]


if __name__ == "__main__":
    sys.exit(main())
