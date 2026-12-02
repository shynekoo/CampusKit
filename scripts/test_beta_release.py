# SPDX-License-Identifier: MPL-2.0
"""Offline tests for the local two-stage Beta publisher."""

import json
from urllib.error import HTTPError
from pathlib import Path
from tempfile import TemporaryDirectory
from types import SimpleNamespace
from unittest import TestCase, main
from unittest.mock import MagicMock, Mock, patch

import beta_channels as channels
import beta_release as beta
from check_release import github_asset_ranges


class WorkflowTests(TestCase):
    def setUp(self):
        self.tmp = TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name)
        self.session = self.root / "session"
        self.session.mkdir()
        self.config = {"version": "2.6.1-beta.5", "versionCode": 1907, "notes": ["preview"]}
        self.plan = {**self.config, "source": "a" * 40, "sha256": "f" * 64,
                     "branch": "refactor/build", "bytes": 123, "channels": beta.CHANNELS}
        self.delivery = self.root / "signed"
        self.delivery.mkdir()
        beta.write_json(self.delivery / f"科信小助手-{self.config['version']}.build.json", {"source_commit": self.plan["source"]})
        self.apk = self.delivery / "signed.apk"
        self.args = SimpleNamespace(version=self.config["version"], branch=self.plan["branch"],
                                    delivery=self.delivery, authorize_signing=False,
                                    approve=None, acceptance=None, execute=False)

    def staged(self):
        return self.plan, "approval", self.apk, self.root / "report", self.root / "manifests"

    def plan_file(self):
        beta.write_json(self.session / "plan.json", {"plan": self.plan,
                        "approval": "approval", "delivery": str(self.delivery)})

    def test_prepare_reuses_candidate_and_writes_plan_only_after_gate(self):
        with patch.multiple(beta, git=Mock(side_effect=["", self.plan["source"]]),
                            run=Mock(), configure_version=Mock(return_value=self.config),
                            check_version_code=Mock(), current_remote_max=Mock(return_value=1903),
                            build_signed=Mock(), stage_artifacts=Mock(return_value=self.staged()),
                            validate_checkout=Mock(), gate=Mock(side_effect=RuntimeError("gate failed"))):
            with self.assertRaisesRegex(RuntimeError, "gate failed"):
                beta.prepare(self.args, self.session)
            beta.build_signed.assert_not_called()
            self.assertFalse((self.session / "plan.json").exists())
            beta.gate.side_effect = None
            beta.git.side_effect = ["", self.plan["source"]]
            beta.prepare(self.args, self.session)
            self.assertEqual(beta.read_json(self.session / "plan.json")["plan"], self.plan)

    def test_rehearsal_runs_gate_without_remote_writes(self):
        self.plan_file()
        with patch.multiple(beta, release_versions=Mock(return_value={"beta": self.config}),
                            validate_checkout=Mock(), stage_artifacts=Mock(return_value=self.staged()),
                            gate=Mock(), origin=Mock(), push_github=Mock(), Gitee=Mock()):
            beta.publish(self.args, self.session)
            beta.gate.assert_called_once_with(self.args.version, self.delivery, self.root / "manifests")
            beta.origin.assert_not_called()
            beta.push_github.assert_not_called()
            beta.Gitee.assert_not_called()

    def test_new_candidate_runs_signed_gradle_entry_before_gate(self):
        self.args.delivery = None
        self.args.authorize_signing = True
        with patch.multiple(beta, git=Mock(side_effect=["", self.plan["source"]]),
                            run=Mock(), configure_version=Mock(return_value=self.config),
                            check_version_code=Mock(), current_remote_max=Mock(return_value=1903),
                            build_signed=Mock(), stage_artifacts=Mock(return_value=self.staged()), gate=Mock()):
            calls = Mock()
            for name in ("build_signed", "stage_artifacts", "gate"):
                calls.attach_mock(getattr(beta, name), name)
            beta.prepare(self.args, self.session)
            self.assertEqual([call[0] for call in calls.mock_calls],
                             ["build_signed", "stage_artifacts", "gate"])
            beta.build_signed.assert_called_once_with(self.session / "signed")

    def test_missing_approval_and_failed_gate_block_execution(self):
        self.plan_file()
        self.args.execute = True
        with patch.object(beta, "origin") as origin:
            with self.assertRaisesRegex(RuntimeError, "发布授权"):
                beta.publish(self.args, self.session)
            origin.assert_not_called()
        self.args.approve = "approval"
        with patch.multiple(beta, release_versions=Mock(return_value={"beta": self.config}),
                            validate_checkout=Mock(), stage_artifacts=Mock(return_value=self.staged()),
                            gate=Mock(side_effect=RuntimeError("gate")), origin=Mock()):
            with self.assertRaisesRegex(RuntimeError, "gate"):
                beta.publish(self.args, self.session)
            beta.origin.assert_not_called()

    def test_windows_vault_is_used_instead_of_prompt(self):
        with patch.dict(beta.os.environ, {"QZXY_KS_PASS": "", "CAMPUSKIT_KEYSTORE": "fixture-path"}), \
                patch.multiple(beta, read_credential=Mock(return_value="fixture"), secret=Mock(), build=Mock()):
            beta.build_signed(self.delivery)
            beta.read_credential.assert_called_once_with("CampusKit/ReleaseKeystore")
            beta.secret.assert_not_called()
            beta.build.assert_called_once_with("beta", self.delivery, True, offline=True, beta_candidate=True)

    def test_release_prepares_and_publishes_without_an_approval_flag(self):
        def finish_prepare(args, session):
            session.mkdir()
            beta.write_json(session / "plan.json", {"approval": "same-candidate"})
            self.assertTrue(args.authorize_local_commit and args.authorize_signing)

        def verify_publication(args, _session):
            self.assertTrue(args.execute)
            self.assertEqual(args.approve, "same-candidate")

        with patch.multiple(beta, ROOT=self.root, commit_workspace=Mock(),
                            prepare=Mock(side_effect=finish_prepare),
                            publish=Mock(side_effect=verify_publication)):
            self.assertEqual(beta.main(["release", self.args.version]), 0)
            beta.prepare.assert_called_once()
            beta.publish.assert_called_once()

    def test_transient_archive_failure_rechecks_the_same_candidate(self):
        with patch.object(beta, "publish_channel", side_effect=[channels.RetryableReleaseError("timeout"), None]) as run, \
                patch.object(beta.time, "sleep"):
            beta.archive_with_retry("same candidate")
            self.assertEqual(run.call_count, 2)
            run.assert_called_with("same candidate")

    def test_version_name_is_accepted_as_the_approval(self):
        saved = {"approval": "opaque-hash"}
        self.assertTrue(beta.approval_matches(saved, "2.6.1-beta.5", "2.6.1-beta.5"))
        self.assertTrue(beta.approval_matches(saved, "opaque-hash", "2.6.1-beta.5"))
        self.assertFalse(beta.approval_matches(saved, None, "2.6.1-beta.5"))
        self.assertFalse(beta.approval_matches(saved, "2.6.1-beta.4", "2.6.1-beta.5"))

    def test_commit_workspace_skips_a_clean_tree(self):
        with patch.object(beta, "git", Mock(return_value="")), \
                patch.multiple(beta, run=Mock(), python=Mock()):
            beta.commit_workspace("2.6.1-beta.5")
            beta.run.assert_not_called()

    def test_commit_workspace_stages_every_pending_change(self):
        status = " M client/a.kt\n?? docs/b.md"
        with patch.object(beta, "git", Mock(side_effect=["dirty", "", status])), \
                patch.multiple(beta, run=Mock(), python=Mock()):
            beta.commit_workspace("2.6.1-beta.5")
            beta.run.assert_any_call("git", "add", "-A")
            beta.python.assert_called_once_with("test_secrets.py", "--staged")

    def test_artifact_change_invalidates_approval(self):
        self.plan_file()
        changed = dict(self.plan, sha256="e" * 64)
        with patch.multiple(beta, release_versions=Mock(return_value={"beta": self.config}),
                            stage_artifacts=Mock(return_value=(changed, "different", self.apk, None, None)),
                            gate=Mock(), origin=Mock()):
            with self.assertRaisesRegex(RuntimeError, "已变化"):
                beta.publish(self.args, self.session)
            beta.gate.assert_not_called()
            beta.origin.assert_not_called()

    def test_channels_resume_independently_before_source_sync(self):
        self.plan_file()
        self.args.execute = True
        self.args.approve = "approval"
        self.apk.write_bytes(b"x" * self.plan["bytes"])
        report = self.root / "report"
        report.write_text("{}", encoding="utf-8")
        manifests = self.root / "manifests"
        manifests.mkdir()
        for name in beta.CHANNELS:
            beta.write_json(manifests / f"beta-{name}.json", self.config)
        gh, gitee = Mock(), Mock()
        gh.api.return_value = SimpleNamespace(returncode=1, stderr="HTTP 404")
        gitee.git_env.return_value = {}
        urls = {f"{name.upper()}_{kind}": f"https://example.invalid/{kind}"
                for name in beta.CHANNELS for kind in ("BETA", "RELEASE")}
        with patch.multiple(beta, release_versions=Mock(return_value={"beta": self.config}),
                            validate_checkout=Mock(), stage_artifacts=Mock(return_value=self.staged()),
                            gate=Mock(), origin=Mock(), GitHub=Mock(return_value=gh),
                            Gitee=Mock(return_value=gitee), read_credential=Mock(return_value="placeholder"),
                            read_pointer=Mock(return_value={"versionCode": 100, "version": "2.6.0"}),
                            update_urls=Mock(return_value=urls), sha256_file=Mock(return_value=self.plan["sha256"]),
                            remote_tag=Mock(return_value=True), push_github=Mock(),
                            publish_channel=Mock(side_effect=[None, RuntimeError("Gitee unavailable"), None, None]),
                            sync_manifests=Mock()):
            with self.assertRaisesRegex(RuntimeError, "部分渠道延期"):
                beta.publish(self.args, self.session)
            status = beta.read_json(self.session / "state.json")
            self.assertEqual((status["github"], status["gitee"]), ("PASS", "DEFERRED"))
            beta.sync_manifests.assert_called_once_with(self.plan, manifests, ["github"])
            beta.publish(self.args, self.session)
            status = beta.read_json(self.session / "state.json")
            self.assertEqual((status["github"], status["gitee"], status["source_manifests"]),
                             ("PASS", "PASS", "PASS"))
            self.assertEqual(beta.sync_manifests.call_count, 2)


class ChannelTests(TestCase):
    def setUp(self):
        sandbox = TemporaryDirectory()
        self.addCleanup(sandbox.cleanup)
        self.directory = Path(sandbox.name)
        self.apk = self.directory / "campuskit-2.6.1-beta.5.apk"
        self.apk.write_bytes(b"signed apk fixture")
        self.manifest = self.directory / "beta.json"
        self.data = {"version": "2.6.1-beta.5", "versionCode": 1907,
                     "url": "https://example.invalid/version.apk"}
        self.manifest.write_text(json.dumps(self.data), encoding="utf-8")
        self.old = dict(self.data, version="2.6.1-beta.4", versionCode=1903)
        self.current = self.old
        self.remote = Mock()
        self.release = {"tag": "version"}
        self.preview = {"tag": "preview"}
        self.assets = {}
        self.remote.get.side_effect = lambda tag: self.preview if tag == "preview" else self.release
        self.remote.editable.return_value = True
        self.remote.asset.side_effect = lambda release, name: self.assets.get(name)
        self.remote.upload.side_effect = lambda release, path: self.assets.update({path.name: path.read_bytes()})
        self.remote.verify.side_effect = self.verify
        self.remote.pointer_asset.return_value = "pointer"
        self.remote.replace_pointer.side_effect = self.update_pointer
        self.mark = Mock()

    def verify(self, release, value, path, temp):
        if value != path.read_bytes():
            raise RuntimeError("digest mismatch")

    def update_pointer(self, *unused):
        self.current = self.data

    def run_release(self):
        with patch.multiple(channels, verify_url=Mock(),
                            read_pointer=Mock(side_effect=lambda *a, **k: self.current)), \
                patch.object(channels.time, "sleep"):
            channels.publish_channel(self.remote, "v2.6.1-beta.5", self.directory / "notes",
                                     (self.apk, self.manifest), self.manifest, self.data,
                                     "https://example.invalid/preview", self.directory, self.mark)

    def test_retry_after_pointer_failure_does_not_reupload_and_checks_order(self):
        self.remote.replace_pointer.side_effect = RuntimeError("pointer unavailable")
        with self.assertRaisesRegex(RuntimeError, "unavailable"):
            self.run_release()
        self.assertEqual(self.remote.upload.call_count, 2)
        order = [call[0] for call in self.remote.method_calls]
        self.assertLess(order.index("upload"), order.index("replace_pointer"))
        self.remote.replace_pointer.side_effect = self.update_pointer
        self.run_release()
        self.run_release()
        self.assertEqual(self.remote.upload.call_count, 2)
        self.assertEqual(self.remote.replace_pointer.call_count, 2)

    def test_existing_different_apk_is_never_overwritten(self):
        self.assets[self.apk.name] = b"other package"
        with self.assertRaisesRegex(RuntimeError, "digest mismatch"):
            self.run_release()
        self.remote.upload.assert_not_called()
        self.remote.replace_pointer.assert_not_called()

    def test_pointer_newer_or_same_version_different_content_is_preserved(self):
        for incompatible in (dict(self.data, versionCode=2000), dict(self.data, url="https://other.invalid")):
            self.current = incompatible
            with self.assertRaisesRegex(RuntimeError, "同版本不同内容"):
                self.run_release()
            self.remote.replace_pointer.assert_not_called()

    def test_gitee_reuses_staged_pointer_after_interruption(self):
        remote = channels.Gitee("test-token")
        desired = {"id": 2, "browser_download_url": "https://example.invalid/new"}
        old = {"id": 1, "browser_download_url": "https://example.invalid/old"}
        preview = {"id": 4}
        with patch.multiple(remote, assets=Mock(return_value=[old, desired]),
                            upload=Mock(), verify=Mock(), request=Mock()), \
                patch.multiple(channels, remote_file=Mock(),
                               load_manifest=Mock(side_effect=[(self.old, ""), (self.data, "")])):
            self.assertEqual(remote.pointer_asset(preview, "beta.json"), old)
            remote.replace_pointer(preview, old, self.manifest, "https://example.invalid/preview", self.directory)
            remote.upload.assert_not_called()
            remote.verify.assert_called_once_with(preview, desired, self.manifest, self.directory)
            remote.request.assert_called_once_with("releases/4/attach_files/1", "DELETE")

    def test_gitee_release_targets_the_verified_version_tag(self):
        remote = channels.Gitee("test-token")
        notes = self.directory / "notes.md"
        notes.write_text("preview", encoding="utf-8")
        with patch.object(remote, "request", return_value={"id": 6}) as request:
            self.assertEqual(remote.create("v2.6.1-beta.5", notes), {"id": 6})
        path, method, payload = request.call_args.args
        self.assertEqual((path, method), ("releases", "POST"))
        self.assertEqual(json.loads(payload)["target_commitish"], "v2.6.1-beta.5")

    def test_github_reuses_staged_pointer_when_rename_was_interrupted(self):
        remote = channels.GitHub()
        pending = {"id": 9, "name": "beta.pending.json"}
        preview = {"tag_name": "preview", "assets": [pending]}
        with patch.multiple(remote, get=Mock(return_value=preview), upload=Mock(), verify=Mock(),
                            api=Mock(return_value=SimpleNamespace(returncode=0))):
            remote.replace_pointer(preview, None, self.manifest, "https://example.invalid/preview", self.directory)
            remote.upload.assert_not_called()
            remote.verify.assert_called_once()
            remote.api.assert_called_once_with("releases/assets/9", "--method", "PATCH", "-f", "name=beta.json")

    def test_github_finds_existing_draft_when_lookup_by_tag_returns_404(self):
        remote = channels.GitHub()
        draft = {"id": 32, "tag_name": "v2.6.1-beta.5", "draft": True, "assets": []}
        with patch.object(remote, "api", side_effect=[
            SimpleNamespace(returncode=1, stderr="HTTP 404"),
            SimpleNamespace(returncode=0, stdout=json.dumps(draft) + "\n"),
        ]) as api:
            self.assertEqual(remote.get(draft["tag_name"]), draft)
            self.assertEqual(api.call_args.args[:2], ("releases", "--paginate"))

    def test_github_fetch_reads_the_asset_through_the_api(self):
        remote = channels.GitHub()
        asset = {"id": 7, "name": "beta.json"}
        release = {"tag_name": "preview", "assets": [asset]}
        target = self.directory / "fetched.json"
        with patch.object(remote, "get", return_value=release), \
                patch.object(remote, "download_asset") as download:
            remote.fetch("https://github.com/shynekoo/CampusKit/releases/download/preview/beta.json",
                         target)
            download.assert_called_once_with(asset, target)

    def test_github_fetch_rejects_foreign_urls(self):
        with self.assertRaisesRegex(RuntimeError, "Release 下载地址"):
            channels.GitHub().fetch("https://example.invalid/beta.json", self.directory / "x")

    def test_github_range_rejects_an_incorrect_content_range(self):
        endpoint = "repos/owner/project/releases/assets/7"
        response = MagicMock(status=206, headers={"Content-Range": "bytes 1-3/3"})
        response.__enter__.return_value = response
        redirect = HTTPError("https://api.github.com/" + endpoint, 302, "Found", {
            "Location": "https://release-assets.githubusercontent.com/example",
        }, None)
        opener = Mock()
        opener.open.side_effect = [redirect, response]
        with patch("check_release.subprocess.check_output", return_value="fixture"), \
                patch("check_release.urllib.request.build_opener", return_value=opener):
            with self.assertRaisesRegex(ValueError, "分段范围"):
                github_asset_ranges(endpoint, 3, self.directory / "asset")
        request = opener.open.call_args.args[0]
        self.assertEqual(request.get_header("Range"), "bytes=0-2")
        self.assertIsNone(request.get_header("Authorization"))

    def test_fetch_file_falls_back_to_the_public_url(self):
        remote = Mock()
        remote.fetch.side_effect = RuntimeError("api down")
        target = self.directory / "fallback.json"
        with patch.object(channels, "remote_file") as fallback:
            channels.fetch_file(remote, "https://example.invalid/x", target)
            fallback.assert_called_once_with("https://example.invalid/x", target)

    def test_pointer_lag_is_retried_before_failing(self):
        fresh = {"versionCode": 2, "version": "v2"}
        stale = {"versionCode": 1, "version": "v1"}
        with patch.object(channels, "read_pointer", side_effect=[stale, stale, fresh]), \
                patch.object(channels.time, "sleep"):
            self.assertTrue(channels.pointer_matches(Mock(), "https://example.invalid", fresh,
                                                     self.directory))
        with patch.object(channels, "read_pointer", return_value=stale), \
                patch.object(channels.time, "sleep"):
            self.assertFalse(channels.pointer_matches(Mock(), "https://example.invalid", fresh,
                                                      self.directory))


if __name__ == "__main__":
    main()
