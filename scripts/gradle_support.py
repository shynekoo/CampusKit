# SPDX-License-Identifier: MPL-2.0
"""Stage the legacy APK inputs and validate unsigned Gradle candidates."""

import argparse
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


def check_candidate(folder, sdk, variant, version, code):
    check_version_name(version, variant == "campusBeta")
    check_version_code(code, allowed_lower=False)
    water = variant.startswith("campus")
    internal = variant == "campusInternal"
    application_id = TEST_APP if internal else APP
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
    for field, level in (("minSdkVersion", "28"), ("targetSdkVersion", "36")):
        if not re.search(rf"{field}\(0x[0-9a-f]+\)={level}\b", xml):
            raise RuntimeError(f"{variant}: unexpected {field}")
    if "application-debuggable" in badging:
        raise RuntimeError(f"{variant}: unexpected debuggable APK")
    names = component_names(xml)
    expected = manifest_shape(water, internal)
    for tag in ("activity", "provider", "receiver", "service", "instrumentation", "uses-permission"):
        wanted = {qualify(item.get(ANDROID + "name")) for item in expected.iter(tag)}
        if names.get(tag, set()) != wanted:
            raise RuntimeError(f"{variant}: unexpected manifest {tag} declarations")

    with tempfile.TemporaryDirectory(prefix="campuskit-g1-dex-") as temp, ZipFile(apk) as archive:
        if any(name.startswith("META-INF/services/") for name in archive.namelist()):
            raise RuntimeError(f"{variant}: unexpected Java service metadata")
        dex_dir = Path(temp)
        for name in archive.namelist():
            if re.fullmatch(r"classes\d*\.dex", name):
                (dex_dir / name).write_bytes(archive.read(name))
        dex_files = list(dex_dir.glob("*.dex"))
        if not dex_files:
            raise RuntimeError(f"{variant}: no DEX files")
        check_route_boundary(dex_dir, water)
        dex_bytes = b"".join(item.read_bytes() for item in dex_files)
        checks = [(f"L{APP.replace('.', '/')}/{name};".encode(), water) for name in WATER]
        checks += [(f"L{APP.replace('.', '/')}/{source.stem};".encode(), internal)
                   for directory in DEVICE_TESTS for source in directory.rglob("*.java")]
        if any((marker in dex_bytes) != required for marker, required in checks):
            raise RuntimeError(f"{variant}: unexpected water or device test entry")

    subprocess.run([sys.executable, ROOT / "scripts/test_secrets.py", "--apk", apk, "--quiet"], check=True)
    print(f"PASS: {variant}: identity, manifest, DEX boundary and APK scan")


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
    args = parser.parse_args()
    if args.command == "prepare":
        prepare(args.output)
    elif args.command == "test":
        run_tests()
    else:
        check_candidate(args.folder, args.sdk, args.variant, args.version, args.code)


if __name__ == "__main__":
    main()
