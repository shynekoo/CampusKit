# SPDX-License-Identifier: MPL-2.0
"""敏感信息守卫的元测试：证明规则真能抓到泄漏，也不会把协议常量误判成泄漏。

Run with: python scripts/test_secrets_rules.py

`test_secrets.py` 是发布闸门，但如果规则写错（前缀拼错、正则失效、allowlist 过宽），
它仍会每天打印 PASS——一个永远绿灯的闸门比没有闸门更危险。这里在临时目录里注入已知
形态的假凭据，逐个验证守卫确实失败；同时喂入项目里的真实协议常量形态，验证不误报。

所有值都是测试夹具，不是真实凭据。脚本不访问网络、不修改仓库文件。
"""

import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SCRIPT = ROOT / "scripts/test_secrets.py"

# (夹具名, 内容, 期望命中片段) —— 命中片段只需出现在失败文本里。
POSITIVE = (
    ("私钥块", "key = \"-----BEGIN RSA PRIVATE KEY-----\"\n", "私钥块"),
    ("GitHub 令牌", "token = \"ghp_" + "A" * 30 + "\"\n", "GitHub 令牌"),
    ("GitLab 令牌", "token = \"glpat-" + "b" * 24 + "\"\n", "GitLab 个人令牌"),
    ("npm 令牌", "token = \"npm_" + "c" * 36 + "\"\n", "npm 令牌"),
    ("JWT", "Authorization = \"Bearer " + "d" * 26 + "\"\n", "Bearer 令牌"),
    ("JWT 本体", "jwt = \"eyJ" + "e" * 12 + ".eyJ" + "f" * 12 + ".sig" + "g" * 12 + "\"\n", "JWT"),
    # 通用敏感字段：键名 + 长字面量，且不含占位提示词。
    ("通用 api_key", 'api_key = "' + "h" * 28 + '"\n', "敏感字段赋值"),
    ("通用 client_secret", 'clientSecret: "' + "i" * 30 + '"\n', "敏感字段赋值"),
    ("AWS AccessKey", "ak = \"AKIA" + "J" * 16 + "\"\n", "AWS AccessKey"),
    ("腾讯云 SecretId", "id = \"AKID" + "K" * 20 + "\"\n", "腾讯云 SecretId"),
    ("Slack Webhook", "url = \"https://hooks.slack.com/services/T" + "L" * 12
     + "/B" + "M" * 12 + "/" + "N" * 24 + "\"\n", "Slack Webhook"),
)

# 这些是项目里真实存在的合法形态：协议常量、测试占位值、第三方固定常量。
NEGATIVE = (
    ("测试占位 secret", "const secret = 'test-secret-value-0123456789';\n"),
    ("MD5 协议盐", 'String salt = "klcx";\n'),
    ("慧生活 R1 常量", 'AUTH_INFO = "app_id=xxx&sign_type=RSA2&target_id=yyy"\n'),
    ("普通版本号", 'version = "2.6.1-beta.1"\n'),
)


def run_guard(root, *extra):
    proc = subprocess.run([sys.executable, str(SCRIPT), "--all-files", "--json",
                           str(root), *extra], cwd=str(ROOT), capture_output=True, text=True)
    if proc.returncode not in (0, 1):
        raise AssertionError("守卫异常退出 %d：%s" % (proc.returncode, proc.stderr[-400:]))
    import json
    return proc.returncode, json.loads(proc.stdout)


def main():
    checked = 0
    temp = Path(tempfile.mkdtemp(prefix="qzxy-secrets-rules-"))
    try:
        payload = temp / "payload.txt"
        for name, content, marker in POSITIVE:
            payload.write_text(content, encoding="utf-8")
            code, result = run_guard(temp)
            assert code == 1, "%s 未被拦截：守卫返回 0（漏报）" % name
            assert any(marker in line for line in result["failures"]), \
                "%s 被拦截但原因不对：%s" % (name, result["failures"][:2])
            checked += 1

        for name, content in NEGATIVE:
            payload.write_text(content, encoding="utf-8")
            code, result = run_guard(temp)
            assert code == 0, "%s 被误报：%s" % (name, result["failures"][:2])
            checked += 1

        # 空目录必须通过，且失败时返回非零——这两条是 CI 正确判定闸门的前提。
        payload.unlink(missing_ok=True)
        code, result = run_guard(temp)
        assert code == 0, "空目录应通过"
        checked += 1
    finally:
        shutil.rmtree(temp, ignore_errors=True)

    print("PASS: test_secrets_rules（%d 项：%d 正例 + %d 反例 + 1 空目录）"
          % (checked, len(POSITIVE), len(NEGATIVE)))


if __name__ == "__main__":
    main()
