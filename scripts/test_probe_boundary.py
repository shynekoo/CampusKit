# SPDX-License-Identifier: MPL-2.0
"""确认实验性协议探测已经从代码里删除，并且不会被重新带回来。

Run with: python scripts/test_probe_boundary.py

协议探测会真的向设备发一次带控制效果的开启请求（`cnt=1`），所以它不属于发布功能，已整体
删除。这个守卫检查四件事：

1. 源码——`client/` 下不再有探测类、探测入口，也没有隔离的 experimental 源集。
2. 正常用水——`LifeWaterProtocol` 只走 `LifeDeviceHttp`，用水页的诊断菜单只剩两项只读操作。
3. 构建——`build_preview.py` 不再接受 `--experimental-probe`，但仍对产物断言「探测指纹必须为 0」。
4. 仓库——除本脚本与文档中的删除记录外，没有任何 Java/Python 源文件引用探测类名。

第 3 条是产物级的，静态检查只是它的补充：真正的拦截发生在 dex 上。
"""
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
FIELD = ROOT / "client/fieldtest/src/io/qzxy/lite/preview"
BUILD = ROOT / "scripts/build_preview.py"

PROBE = "LifeProtocolProbe"
ENTRY = "LifeProbeEntry"
LABEL = "协议探测"


def source(path):
    assert path.is_file(), "缺少文件：%s" % path.relative_to(ROOT)
    return path.read_text(encoding="utf-8")


def main():
    checked = 0

    # 1. 探测类、入口与隔离源集都不存在了。
    assert not (FIELD / (PROBE + ".java")).exists(), "探测实现仍在正式源集里"
    assert not (FIELD / (ENTRY + ".java")).exists(), "诊断菜单入口类未删除"
    assert not (ROOT / "client/fieldtest/experimental").exists(), \
        "client/fieldtest/experimental 仍存在：隔离源集应随探测功能一起删除"
    checked += 3

    # 2. 正常用水只依赖传输层，不依赖探测类，也没有探测文案。
    protocol = source(FIELD / "LifeWaterProtocol.java")
    assert PROBE not in protocol, "LifeWaterProtocol 仍引用 %s" % PROBE
    assert "LifeDeviceHttp.get" in protocol, "LifeWaterProtocol 应通过 LifeDeviceHttp 发请求"
    checked += 2

    rail = source(FIELD / "LifeWaterActivity.java")
    for needle in (PROBE, ENTRY, LABEL, "mode/start"):
        assert needle not in rail, "LifeWaterActivity 仍包含 %s" % needle
        checked += 1
    # 菜单只剩两项本地只读操作：复制诊断、读取设备状态。多出第三项就说明有人把入口放回来了。
    assert '"复制诊断信息","读取设备状态（只读）"' in rail, "用水页的诊断菜单应只剩两项只读操作"
    checked += 1

    # 3. 传输层的约束没被顺手改掉。
    transport = source(FIELD / "LifeDeviceHttp.java")
    assert PROBE not in transport, "LifeDeviceHttp 不应反向依赖探测类"
    for needle, reason in (("setInstanceFollowRedirects(false)", "不跟随重定向"),
                           ("setConnectTimeout(15000)", "连接超时"),
                           ("setReadTimeout(15000)", "读取超时"),
                           ("1024*1024", "应答上限")):
        assert needle in transport, "LifeDeviceHttp 缺少%s（%s）" % (reason, needle)
        checked += 1

    # 4. 构建脚本：开关删掉了，产物断言留着。
    build = BUILD.read_text(encoding="utf-8")
    assert "--experimental-probe" not in build, "build_preview.py 仍接受 --experimental-probe"
    assert "FIELD_EXPERIMENTAL" not in build, "build_preview.py 仍引用实验源集"
    for needle, reason in (("PROBE_ONLY", "产物指纹"),
                           ("Build contains the removed experimental protocol probe", "产物必为 0 的断言"),
                           ('"experimental_probe_build": False', "构建报告如实写未编入")):
        assert needle in build, "build_preview.py 缺少%s（%s）" % (reason, needle)
        checked += 1
    checked += 2

    # 5. 全仓库源码不得再出现探测类名。文档里的删除记录可以有，代码里不可以。
    offenders = []
    # build_preview.py 与本文自己会保留指纹字符串（产物断言需要它），其余源码不许出现。
    allowed = {Path(__file__).resolve(), BUILD.resolve()}
    for pattern in ("client/**/*.java", "client/**/*.kt", "scripts/*.py"):
        for path in sorted(ROOT.glob(pattern)):
            if path.resolve() in allowed:
                continue
            if PROBE in path.read_text(encoding="utf-8", errors="ignore"):
                offenders.append(path.relative_to(ROOT).as_posix())
    assert not offenders, "以下源码仍在引用 %s：%s" % (PROBE, ", ".join(offenders))
    checked += 1

    print("PASS: %d 项实验性协议探测删除守卫（源码 / 入口 / 构建断言）" % checked)


if __name__ == "__main__":
    main()
