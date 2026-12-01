# SPDX-License-Identifier: MPL-2.0
"""Regression cases for the Gradle Beta entry points. No signing or upload."""

import os
import subprocess
import tempfile
from pathlib import Path
from unittest import TestCase, main
from unittest.mock import patch
from zipfile import ZipFile

import build_gradle
import check_release
import publish_beta
from build_preview import PROBE_ONLY, check_route_boundary, check_version_code, check_version_name
from check_release import sha256_file
from publish_gate import run_json
from test_secrets_rules import POSITIVE


class BetaReleaseTests(TestCase):
    def test_wrong_channel_and_tag_are_rejected(self):
        with self.assertRaises(RuntimeError):
            publish_beta.beta_entry("v" + build_gradle.release_versions()["release"]["version"])
        with self.assertRaises(RuntimeError):
            check_version_name("2.6.1-beta.0", True)
        with self.assertRaises(RuntimeError):
            check_version_code(1, allowed_lower=False)

    def test_pr_and_dispatch_cannot_publish(self):
        for event in ("pull_request", "workflow_dispatch"):
            with patch.dict(os.environ, {"GITHUB_ACTIONS": "true", "GITHUB_EVENT_NAME": event,
                                         "GITHUB_REPOSITORY": publish_beta.REPOSITORY,
                                         "GITHUB_REF": "refs/tags/v2.6.1-beta.4"}):
                with self.assertRaises(RuntimeError):
                    publish_beta.validate_push("v2.6.1-beta.4", "irrelevant")

    def test_missing_signing_inputs(self):
        with patch.dict(os.environ, {"CAMPUSKIT_KEYSTORE": "", "QZXY_KS_PASS": ""}):
            with self.assertRaises(RuntimeError):
                build_gradle.signing_inputs()

    def test_missing_report_blocks_before_github(self):
        with tempfile.TemporaryDirectory() as temp, patch.object(publish_beta, "gh") as github:
            directory = Path(temp)
            with self.assertRaises(FileNotFoundError):
                publish_beta.publish(directory, directory, False, {})
            github.assert_not_called()

    def test_report_commit_and_digest_are_bound(self):
        beta = publish_beta.beta_entry()
        with tempfile.TemporaryDirectory() as temp:
            apk = Path(temp) / "candidate.apk"
            apk.write_bytes(b"test fixture")
            report = {"builder": "gradle", "variant": "campusBeta", "channel": "beta",
                      "artifact": apk.name, "version": beta["version"],
                      "version_code": beta["versionCode"], "sha256": sha256_file(apk),
                      "bytes": apk.stat().st_size, "source_commit": "current"}
            publish_beta.validate_report(report, apk, beta, "current")
            with self.assertRaises(RuntimeError):
                publish_beta.validate_report(report, apk, beta, "different")
            apk.write_bytes(b"Test fixture")
            with self.assertRaises(RuntimeError):
                publish_beta.validate_report(report, apk, beta, "current")

    def test_security_scan_still_blocks_apk_payload(self):
        with tempfile.TemporaryDirectory() as temp:
            apk = Path(temp) / "fixture.apk"
            with ZipFile(apk, "w") as archive:
                archive.writestr("assets/example.txt", POSITIVE[0][1])
            status, data = run_json("test_secrets", "--all-files", apk)
            self.assertEqual(status, "FAIL", data)

    def test_removed_probe_marker_stops_dex_gate(self):
        with tempfile.TemporaryDirectory() as temp:
            directory = Path(temp)
            (directory / "classes.dex").write_bytes(PROBE_ONLY[0].encode("ascii"))
            with self.assertRaisesRegex(RuntimeError, "removed experimental protocol probe"):
                check_route_boundary(directory, False)

    def test_remote_failure_and_stale_version_block(self):
        beta = publish_beta.beta_entry()
        with tempfile.TemporaryDirectory() as temp:
            path = Path(temp) / "remote.json"
            with patch.object(check_release, "download", return_value="offline"):
                with self.assertRaises(RuntimeError):
                    check_release.require_new_github_version(beta["version"], beta["versionCode"], path)
            with patch.object(check_release, "download", return_value=""), patch.object(
                    check_release, "load_manifest", return_value=({"versionCode": beta["versionCode"]}, "")):
                with self.assertRaises(RuntimeError):
                    check_release.require_new_github_version(beta["version"], beta["versionCode"], path)

    def test_failed_gate_stops_rehearsal_and_preserves_channel_status(self):
        beta = publish_beta.beta_entry()
        with tempfile.TemporaryDirectory() as temp:
            directory = Path(temp)
            report = directory / f"科信小助手-{beta['version']}.build.json"
            report.write_text('{"bytes": 20, "sha256": "test fixture"}', encoding="utf-8")
            state = {"github": "BLOCKED", "gitee": "DEFERRED", "workbuddy": "DEFERRED"}
            failure = subprocess.CalledProcessError(1, "publish gate")
            with (
                patch.object(publish_beta, "validate_report"),
                patch.object(publish_beta, "verify_signature"),
                patch.object(publish_beta, "check_candidate"),
                patch.object(publish_beta, "gh") as github,
                patch.object(publish_beta.subprocess, "run", side_effect=failure),
                patch.object(publish_beta, "git", return_value="current"),
            ):
                with self.assertRaises(subprocess.CalledProcessError):
                    publish_beta.publish(directory, directory, False, state)
                github.assert_not_called()
            self.assertEqual(state, {"github": "BLOCKED", "gitee": "DEFERRED", "workbuddy": "DEFERRED"})


if __name__ == "__main__":
    main()
