# SPDX-License-Identifier: MPL-2.0
"""发布编排入口：把「先过闸门、再上传」变成单一调用路径。

Run with:
    python scripts/publish.py --channel beta --version 2.6.1-beta.1 --dry-run
    python scripts/publish.py --channel release --version 2.6.0 --dry-run

本脚本**不实现任何真实上传**（不 push / 不建 tag / 不建 Release / 不调 sites / 不调 Gitee API）。
它做三件事：
  1. 调用 `publish_gate.py` 做上传前阻断；闸门非 PASS 时立即退出非零，不打印任何上传指令。
  2. 闸门 PASS 时打印**逐渠道的上件顺序与注意事项**（dry-run），供发布者在确认后执行；
     顺序遵循 `docs/build-and-release.md`：先传 APK 资产，再用同名覆盖上传清单。
  3. 输出一份本次发布的状态记录（JSON），发布者保存后可在断点续传前重跑闸门复核。

为什么需要它：仓库此前没有独立发布脚本，上传动作由人/Agent 按清单手工执行，`publish_gate.py`
若只是「又一个可跑可不跑的脚本」，就挡不住跳过。把闸门放进唯一的发布入口，发布者从入口进来就
一定先过闸门。若发布者绕过本脚本直接调 `gh` / sites，本闸门无法强制——这是当前架构的已知边界，
见 `docs/security.md` 的发布闸门说明。

**失败与半发布**：三个渠道无法原子提交。若第 2/3 个渠道上传失败，不要继续，也不要回滚已上传
渠道（回滚会造成老版本重新可见）。保留本脚本输出的状态 JSON，修复后以相同版本重跑本脚本——
闸门会重新校验 APK 与六份清单，确认一致后再续传剩余渠道。清单在上传前已全部校验，不会出现
「A 渠道新包、B 渠道旧包」的静默错配。
"""

import argparse
import datetime
import json
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
GATE = ROOT / "scripts/publish_gate.py"

CHANNELS = {
    "beta": ["WorkBuddy 站点", "GitHub preview Release", "Gitee preview Release"],
    "release": ["GitHub v<version> Release", "Gitee release Release", "WorkBuddy 下载站"],
}


def main(argv=None):
    parser = argparse.ArgumentParser(description="发布编排入口（上传前强制安全闸门）")
    parser.add_argument("--channel", choices=["release", "beta"], required=True)
    parser.add_argument("--version", required=True)
    parser.add_argument("--remote", action="store_true", help="闸门同时复核线上清单与资产")
    parser.add_argument("--delivery-dir", type=Path)
    parser.add_argument("--manifests", type=Path)
    parser.add_argument("--defer", default="",
                        help="本轮明确不发布的清单名，逗号分隔（如 beta-gitee.json）；透传给闸门")
    parser.add_argument("--defer-reason", default="", help="延后原因；有 --defer 时必填")
    parser.add_argument("--dry-run", action="store_true", help="只校验并打印计划，不执行任何上传")
    args = parser.parse_args(argv)

    # 1. 唯一入口：闸门非 PASS 立即阻断，不输出任何上传指令。
    gate_cmd = [sys.executable, str(GATE), "--channel", args.channel,
                "--version", args.version, "--json"]
    if args.remote:
        gate_cmd.append("--remote")
    for flag, path in (("--delivery-dir", args.delivery_dir), ("--manifests", args.manifests)):
        if path is not None:
            gate_cmd += [flag, str(path.resolve())]
    if args.defer:
        gate_cmd += ["--defer", args.defer, "--defer-reason", args.defer_reason]
    gate = subprocess.run(gate_cmd, cwd=str(ROOT), capture_output=True, text=True)
    try:
        result = json.loads(gate.stdout)
    except ValueError:
        print("BLOCKED: 发布闸门没有返回可解析结果；不执行任何上传。")
        print((gate.stderr or gate.stdout)[-500:])
        return 1
    if result.get("status") != "PASS" or not result.get("can_publish"):
        print("BLOCKED: 发布闸门未通过（status=%s）；不执行任何上传。" % result.get("status"))
        for check in result.get("checks", []):
            if check["status"] != "PASS":
                print("  %-11s %s — %s" % (check["status"], check["check"], check["detail"]))
        return 1

    # 2. 闸门通过：记录状态；dry-run 模式下只打印计划。
    state = {"status": "PREPARED", "channel": args.channel, "version": args.version,
             "gate": result, "deferred": result.get("deferred", []),
             "prepared_at": datetime.datetime.now(datetime.timezone.utc).isoformat(),
             "dry_run": args.dry_run}
    print(json.dumps(state, ensure_ascii=False, indent=2))
    print("\n闸门通过。逐渠道上传顺序（本脚本不执行上传）：")
    for index, channel in enumerate(CHANNELS[args.channel], 1):
        print("  %d. %s —— 先传 APK 资产，再用同名覆盖上传清单" % (index, channel))
    for item in result.get("deferred", []):
        print("\n本轮延后（未上传，不得记作已发布）：%s\n  %s" % (item["check"], item["detail"]))
    print("\n失败处理：任一渠道失败即停止，保存上面的状态 JSON；修复后以相同版本重跑本脚本续传。")
    return 0


if __name__ == "__main__":
    sys.exit(main())
