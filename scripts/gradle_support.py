# SPDX-License-Identifier: MPL-2.0
"""Stage the legacy APK inputs and validate Gradle APK candidates."""

import argparse
import base64
import hashlib
import os
import re
import subprocess
import sys
import tempfile
import xml.etree.ElementTree as ET
from io import BytesIO
from pathlib import Path
from zipfile import ZipFile, ZipInfo

from build_preview import check_route_boundary, check_version_code, check_version_name

ROOT = Path(__file__).resolve().parents[1]
MANIFEST = ROOT / "client/android/AndroidManifest.xml"
ANDROID = "{http://schemas.android.com/apk/res/android}"
TOOLS = "{http://schemas.android.com/tools}"
APP = "io.qzxy.lite.preview"
TEST_APP = "io.qzxy.lite.accounttests"
WATER = ("WaterActivity", "LifeWaterActivity")
DEVICE_TESTS = (ROOT / "client/androidTest/src", ROOT / "client/fieldtestTest/src")
ALIPAY = ROOT / "tools/alipay/alipaysdk-android-15.8.42.aar"
PDFBOX = ROOT / "tools/pdfbox/pdfbox-android-2.0.27.0.aar"
COMPOSE_JNI = {f"lib/{abi}/libandroidx.graphics.path.so"
               for abi in ("arm64-v8a", "armeabi-v7a", "x86", "x86_64")}
COMPOSE_SERVICES = {
    "META-INF/services/kotlinx.coroutines.CoroutineExceptionHandler":
        b"kotlinx.coroutines.android.AndroidExceptionPreHandler",
    "META-INF/services/kotlinx.coroutines.internal.MainDispatcherFactory":
        b"kotlinx.coroutines.android.AndroidDispatcherFactory",
}
COMPOSE_PROFILES = {"assets/dexopt/baseline.prof": b"pro\0",
                    "assets/dexopt/baseline.profm": b"prm\0"}
# 橘猫快跑：今日页入口直接打开的内置网页小游戏。仓库保留外置 mp3 便于审阅，构建时把页面与
# 三首背景乐合成单文件放进 assets，运行时不依赖网络，也不需要 WebView 读取本地文件。
GAME_DIR = ROOT / "games/orange-cat-run"
GAME_ASSET = "assets/orange-cat-run/index.html"
GAME_TRACKS = ("bgm/memories.mp3", "bgm/qifeng.mp3", "bgm/jybd.mp3")


def game_html():
    html = (GAME_DIR / "index.html").read_text(encoding="utf-8")
    for track in GAME_TRACKS:
        marker = "u:'" + track + "'"
        if html.count(marker) != 1:
            raise RuntimeError("橘猫快跑音轨配置与预期不符：" + track)
        encoded = base64.b64encode((GAME_DIR / track).read_bytes()).decode("ascii")
        html = html.replace(marker, marker + ",b:'" + encoded + "'")
    return html.encode("utf-8")


def digest(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def qualify(name):
    return APP + name if name.startswith(".") else name


def manifest_shape(water, internal):
    manifest = ET.parse(MANIFEST).getroot()
    manifest.attrib.pop("package")
    app = manifest.find("application")
    if internal:
        for permission in manifest.findall("uses-permission"):
            if permission.get(ANDROID + "name") == "android.permission.INTERNET":
                manifest.remove(permission)
        for activity in app.findall("activity"):
            app.remove(activity)
        for name in ("QzxyAlipayActivity", "TimetableActivity"):
            activity = ET.SubElement(app, "activity", {
                ANDROID + "name": f"{APP}.{name}", ANDROID + "exported": "false",
            })
            if name == "TimetableActivity":
                activity.set(ANDROID + "configChanges", "orientation|screenSize")
        ET.SubElement(manifest, "instrumentation", {
            ANDROID + "name": APP + ".AccountDeviceTests",
            ANDROID + "targetPackage": TEST_APP,
        })
    if water:
        ET.SubElement(app, "activity", {
            ANDROID + "name": f"{APP}.{WATER[0]}", ANDROID + "exported": "false",
            ANDROID + "configChanges": "orientation|screenSize",
        })
        ET.SubElement(app, "activity", {
            ANDROID + "name": f"{APP}.{WATER[1]}", ANDROID + "exported": "false",
        })
    return manifest


def write_manifest(manifest, path):
    ET.ElementTree(manifest).write(path, encoding="utf-8", xml_declaration=True)


def copy_classes(original, destination):
    # The legacy D8 path reads classes without packaging JAR service metadata.
    with ZipFile(original) as source, ZipFile(destination, "w") as target:
        for name in sorted(source.namelist()):
            if name.endswith(".class"):
                target.writestr(ZipInfo(name), source.read(name))


def prepare(output):
    jars = []
    for line in (ROOT / "gradle/legacy-dependencies.sha256").read_text().splitlines():
        expected, relative = line.split(maxsplit=1)
        path = ROOT / relative
        if not path.is_file() or digest(path) != expected:
            raise RuntimeError(f"Missing or mismatched pinned dependency: {relative}")
        if path.suffix == ".jar":
            jars.append(path)

    ET.register_namespace("android", ANDROID[1:-1])
    ET.register_namespace("tools", TOOLS[1:-1])
    output.mkdir(parents=True, exist_ok=True)
    base = manifest_shape(False, False)
    base.find("application").set(TOOLS + "remove", "android:appComponentFactory")
    # The offline screen needs neither background initialization nor a profile broadcast entry.
    for tag, name in (("provider", "androidx.startup.InitializationProvider"),
                      ("receiver", "androidx.profileinstaller.ProfileInstallReceiver")):
        ET.SubElement(base.find("application"), tag,
                      {ANDROID + "name": name, TOOLS + "node": "remove"})
    # The Compose screen does not register receivers through ContextCompat.
    for tag in ("permission", "uses-permission"):
        ET.SubElement(base, tag, {ANDROID + "name": "${applicationId}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
                                 TOOLS + "node": "remove"})
    write_manifest(base, output / "main.xml")
    campus = ET.Element("manifest")
    app = ET.SubElement(campus, "application")
    app.extend(manifest_shape(True, False).find("application").findall("activity")[-2:])
    write_manifest(campus, output / "campus.xml")

    device = manifest_shape(False, True)
    internal = ET.Element("manifest")
    ET.SubElement(internal, "uses-permission", {
        ANDROID + "name": "android.permission.INTERNET", TOOLS + "node": "remove",
    })
    app = ET.SubElement(internal, "application")
    device_activities = device.find("application").findall("activity")
    for activity in base.find("application").findall("activity"):
        name = qualify(activity.get(ANDROID + "name"))
        replacement = next((item for item in device_activities
                            if item.get(ANDROID + "name") == name), None)
        if replacement is None:
            replacement = ET.Element("activity", {ANDROID + "name": name, TOOLS + "node": "remove"})
        else:
            replacement.set(TOOLS + "node", "replace")
        app.append(replacement)
    internal.append(device.find("instrumentation"))
    write_manifest(internal, output / "internal.xml")

    jar_dir = output / "jars"
    jar_dir.mkdir(exist_ok=True)
    for jar in jars:
        copy_classes(jar, jar_dir / jar.name)
    with ZipFile(ALIPAY) as archive:
        copy_classes(BytesIO(archive.read("classes.jar")), jar_dir / "alipay-classes.jar")
    with ZipFile(PDFBOX) as archive:
        for member in archive.infolist():
            if member.filename.startswith("assets/") and not member.is_dir():
                archive.extract(member, output)
    game = output / GAME_ASSET
    game.parent.mkdir(parents=True, exist_ok=True)
    game.write_bytes(game_html())


def run_tests():
    env = dict(os.environ, QZXY_REQUIRE_SDK="1")
    subprocess.run([sys.executable, ROOT / "scripts/test_secrets.py", "--untracked"],
                   env=env, check=True)
    for name in ("test_build_config", "test_probe_boundary",
                 "test_diag_privacy", "test_diag_files", "test_webview_policy",
                 "test_ui_contract", "test_secrets_rules"):
        subprocess.run([sys.executable, ROOT / "scripts" / f"{name}.py"], env=env, check=True)


def component_names(xml_dump):
    components = {}
    pending = None
    for line in xml_dump.splitlines():
        tag = re.match(r"\s*E: ([\w-]+)(?:\s|$)", line)
        if tag:
            pending = tag.group(1)
        name = re.match(r'\s*A: (?:\S+:)?name\(0x[0-9a-f]+\)="([^"]+)"', line)
        if pending and name:
            components.setdefault(pending, set()).add(qualify(name.group(1)))
            pending = None
    return components


def check_candidate(folder, sdk, variant, version, code, *, stats_test=False):
    check_version_name(version, variant == "campusBeta")
    check_version_code(code, allowed_lower=False, existing_version=version)
    water = variant.startswith("campus")
    internal = variant == "campusInternal"
    application_id = TEST_APP if internal else APP
    if stats_test:
        if variant != "campusBeta":
            raise RuntimeError("Statistics test package requires campusBeta")
        application_id = "io.qzxy.lite.statstest"
    candidates = list(folder.glob("*.apk"))
    if len(candidates) != 1:
        raise RuntimeError(f"{variant}: expected exactly one APK")
    apk = candidates[0]
    aapt = sdk / "build-tools/36.0.0" / ("aapt2.exe" if os.name == "nt" else "aapt2")
    badging = subprocess.check_output([aapt, "dump", "badging", apk], encoding="utf-8")
    identity = f"package: name='{application_id}' versionCode='{code}' versionName='{version}'"
    if not badging.startswith(identity):
        raise RuntimeError(f"{variant}: unexpected APK identity")
    xml = subprocess.check_output([aapt, "dump", "xmltree", "--file", "AndroidManifest.xml", apk],
                                  encoding="utf-8")
    for field, level in (("minSdkVersion", 28), ("targetSdkVersion", 36)):
        if not re.search(rf"{field}\(0x[0-9a-f]+\)=(?:{level}|0x0*{level:x})\b", xml):
            raise RuntimeError(f"{variant}: unexpected {field}")
    if "application-debuggable" in badging or re.search(
            r"(?:debuggable|testOnly)\(0x[0-9a-f]+\)=(?:true|0xffffffff)\b", xml):
        raise RuntimeError(f"{variant}: unexpected debuggable or test-only APK")
    names = component_names(xml)
    expected = manifest_shape(water, internal)
    for tag in ("activity", "provider", "receiver", "service", "instrumentation", "uses-permission"):
        wanted = {qualify(item.get(ANDROID + "name")) for item in expected.iter(tag)}
        if names.get(tag, set()) != wanted:
            raise RuntimeError(f"{variant}: unexpected manifest {tag} declarations")

    with tempfile.TemporaryDirectory(prefix="campuskit-g1-dex-") as temp, ZipFile(apk) as archive:
        names = set(archive.namelist())
        if "resources.arsc" not in names:
            raise RuntimeError(f"{variant}: no compiled resource table")
        with ZipFile(PDFBOX) as dependency:
            expected_assets = {item.filename for item in dependency.infolist()
                               if item.filename.startswith("assets/") and not item.is_dir()}
            actual_assets = {item.filename for item in archive.infolist()
                             if item.filename.startswith("assets/") and not item.is_dir()}
            if any(asset not in actual_assets or archive.read(asset) != dependency.read(asset)
                   for asset in expected_assets):
                raise RuntimeError(f"{variant}: PDFBox assets differ from the pinned dependency")
        if GAME_ASSET not in actual_assets or archive.read(GAME_ASSET) != game_html():
            raise RuntimeError(f"{variant}: 橘猫快跑内置页面缺失或与仓库不一致")
        actual_assets = actual_assets - {GAME_ASSET}
        dex_dir = Path(temp)
        for name in names:
            if re.fullmatch(r"classes\d*\.dex", name):
                (dex_dir / name).write_bytes(archive.read(name))
        dex_files = list(dex_dir.glob("*.dex"))
        if not dex_files:
            raise RuntimeError(f"{variant}: no DEX files")
        check_route_boundary(dex_dir, water)
        dex_bytes = b"".join(item.read_bytes() for item in dex_files)
        compose = b"Lio/qzxy/lite/preview/ComposeChangelog;" in dex_bytes
        profiles = COMPOSE_PROFILES if compose else {}
        if actual_assets - expected_assets != profiles.keys() or any(
                not archive.read(name).startswith(magic) for name, magic in profiles.items()):
            raise RuntimeError(f"{variant}: unexpected baseline profile assets")
        native = {name for name in names if name.startswith("lib/") and not name.endswith("/")}
        if native != (COMPOSE_JNI if compose else set()):
            raise RuntimeError(f"{variant}: unexpected JNI libraries")
        services = {name: archive.read(name).strip() for name in names
                    if name.startswith("META-INF/services/") and not name.endswith("/")}
        if services != (COMPOSE_SERVICES if compose else {}):
            raise RuntimeError(f"{variant}: unexpected Java service metadata")
        checks = [(f"L{APP.replace('.', '/')}/{name};".encode(), water) for name in WATER]
        checks += [(f"L{APP.replace('.', '/')}/{source.stem};".encode(), internal)
                   for directory in DEVICE_TESTS for source in directory.rglob("*.java")]
        if any((marker in dex_bytes) != required for marker, required in checks):
            raise RuntimeError(f"{variant}: unexpected water or device test entry")

    if compose:
        zipalign = aapt.with_name("zipalign.exe" if os.name == "nt" else "zipalign")
        subprocess.run([zipalign, "-c", "-P", "16", "4", apk], check=True)
    subprocess.run([sys.executable, ROOT / "scripts/test_secrets.py", "--apk", apk, "--quiet"], check=True)
    print(f"PASS: {variant}: identity, manifest, DEX, assets, JNI and APK scan")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="command", required=True)
    commands.add_parser("prepare").add_argument("output", type=Path)
    commands.add_parser("test")
    candidate = commands.add_parser("check")
    candidate.add_argument("folder", type=Path)
    candidate.add_argument("sdk", type=Path)
    candidate.add_argument("variant", choices=("campusRelease", "campusBeta", "readonlyDebug", "campusInternal"))
    candidate.add_argument("version")
    candidate.add_argument("code", type=int)
    candidate.add_argument("--stats-test", action="store_true")
    args = parser.parse_args()
    if args.command == "prepare":
        prepare(args.output)
    elif args.command == "test":
        run_tests()
    else:
        check_candidate(args.folder, args.sdk, args.variant, args.version, args.code,
                        stats_test=args.stats_test)


if __name__ == "__main__":
    main()
