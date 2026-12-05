# SPDX-License-Identifier: MPL-2.0
"""Populate an isolated test directory with an already published APK."""

import shutil

from check_release import DELIVERY, UPDATE_DIR, fetch, load_manifest, sha256_file


def prepare_apk(manifest, target):
    version = manifest["version"]
    local = DELIVERY / f"科信小助手-{version}.apk"
    if local.is_file():
        shutil.copyfile(local, target)
    else:
        name = "beta-github.json" if "-beta." in version else "update-github.json"
        github, error = load_manifest(UPDATE_DIR / name)
        if not error and github["version"] == version and github["sha256"] == manifest["sha256"]:
            url = github["url"]
        elif "-beta." in version:
            # A not-yet-published beta may be available only under the moving preview tag.
            # The preview manifest still pins the exact version, byte count, and digest below.
            url = ("https://github.com/shynekoo/CampusKit/releases/download/preview/"
                   f"campuskit-{version}.apk")
        else:
            url = ("https://github.com/shynekoo/CampusKit/releases/download/"
                   f"v{version}/campuskit-{version}.apk")
        error = fetch(url, target, timeout=90)
        if error:
            raise RuntimeError(f"无法取得公开发布的测试 APK {version}：{error}")
    if target.stat().st_size != manifest["bytes"] or sha256_file(target) != manifest["sha256"]:
        raise RuntimeError(f"测试 APK {version} 与已发布清单不一致")


def beta_report(manifest):
    # The assertions exercise real APK verification and inject controlled report states.
    return {"version": manifest["version"], "channel": "beta", "mode": "campus_release",
            "sha256": manifest["sha256"], "bytes": manifest["bytes"], "field_water_build": True,
            "experimental_probe_build": False, "diagnostics_detail": False,
            "gate": {"status": "passed", "skip_tests": False,
                     "checks": ["test_secrets", "test_core", "test_secrets:apk"]}}
