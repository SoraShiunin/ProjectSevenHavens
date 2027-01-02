"""Build the Blood libraries and package ProjectSevenHavens without modifying src/."""
from __future__ import annotations

import argparse
import os
from pathlib import Path
import platform
import re
import shutil
import subprocess
import sys
import tempfile
import xml.etree.ElementTree as ET
import zipfile


ROOT = Path(__file__).resolve().parent
TARGET = ROOT / "target"
NATIVE = TARGET / "native"
LIBRARIES = {"windows-x64": "havens.dll", "linux-x64": "libhavens.so"}


def prepare(stage: Path) -> None:
    shutil.copytree(ROOT / "src", stage / "src")
    shutil.copyfile(ROOT / "pom.xml", stage / "pom.xml")
    subprocess.run([sys.executable, "-I", "-B", str(ROOT / "blood/bindings.py"), str(stage)], check=True)


def check_binary(name: str, data: bytes) -> None:
    if name == "havens.dll":
        offset = int.from_bytes(data[60:64], "little")
        valid = (data[:2] == b"MZ" and data[offset:offset+6] == b"PE\0\0\x64\x86"
                 and int.from_bytes(data[offset+22:offset+24], "little") & 0x2000)
    else:
        valid = (data[:7] == b"\x7fELF\x02\x01\x01" and data[16:20] == b"\x03\0\x3e\0")
    if not valid:
        raise SystemExit(f"Wrong native library format or architecture for {name}")


def native(stage: Path, target: str | None) -> None:
    if not target:
        if platform.machine().lower() not in ("amd64", "x86_64") or platform.system() not in ("Linux", "Windows"):
            raise SystemExit("Use a supported x64 host or specify a cross-compilation target")
        target = platform.system().lower() + "-x64"
    lib = LIBRARIES[target]
    env = os.environ.copy()
    env.setdefault("BLOOD_CPU", "generic")
    env.setdefault("BLOOD_OFFLINE", "1")
    manifest = (stage / "havens/package.blood").read_text(encoding="utf-8")
    pin = re.search(r'^\s*toolchain:\s*"([^"]+)"', manifest, re.MULTILINE)
    if not pin:
        raise SystemExit("Missing Blood compiler version in blood/core/package.blood")
    compiler = subprocess.check_output(["blood", "--version"], cwd=stage / "havens", env=env, text=True)
    if compiler.split()[:2] != ["blood", pin[1]]:
        raise SystemExit(f"Use Blood {pin[1]} for this revision. Found {compiler.strip()}")
    subprocess.run(["blood", "build", "havens", "--emit", "cdylib", "--target", target,
                    "--emit-header", str(stage / "havens.h"), "-o", str(stage / lib)],
                   cwd=stage / "havens", env=env, check=True)
    check_binary(lib, (stage / lib).read_bytes())
    NATIVE.mkdir(exist_ok=True)
    os.replace(stage / lib, NATIVE / lib)
    print("Built", NATIVE / lib)


def package(stage: Path, maven_args: list[str]) -> None:
    for lib in LIBRARIES.values():
        path = NATIVE / lib
        if not path.is_file():
            raise SystemExit(f"Build both native libraries from this revision first. Missing {path}")
        data = path.read_bytes()
        check_binary(lib, data)
        (stage / "src/main/resources" / lib).write_bytes(data)
    mvn = shutil.which("mvn.cmd" if os.name == "nt" else "mvn")
    if not mvn:
        raise SystemExit("Add Maven 3.9.9 to PATH")
    version = ET.parse(stage / "pom.xml").findtext("{*}version")
    subprocess.run([mvn, "-B", "-ntp", *maven_args, "clean", "package"], cwd=stage, check=True)
    jar = f"ProjectSevenHavens-{version}.jar"
    artifact = stage / "target" / jar
    with zipfile.ZipFile(artifact) as z:
        if f"version: {version}" not in z.read("plugin.yml").decode().splitlines():
            raise SystemExit("Invalid plugin version")
        for lib in LIBRARIES.values():
            if z.read(lib) != (NATIVE / lib).read_bytes():
                raise SystemExit(f"Packaged library mismatch for {lib}")
        for required in ("META-INF/NOTICE.txt", "META-INF/licenses/Blood/LICENSE",
                         "META-INF/licenses/Blood/THIRD-PARTY-NOTICES.md",
                         "META-INF/licenses/Blood/UNICODE-LICENSE.txt",
                         "com/projectsevenhavens/ProjectSevenHavens.class",
                         "com/projectsevenhavens/util/BloodRules.class"):
            z.getinfo(required)
    os.replace(artifact, TARGET / jar)
    print("Packaged", TARGET / jar)


def main() -> None:
    cli = argparse.ArgumentParser(description=__doc__)
    modes = cli.add_subparsers(dest="action", required=True)
    modes.add_parser("native").add_argument("--target", choices=LIBRARIES)
    modes.add_parser("package").add_argument("maven_args", nargs=argparse.REMAINDER)
    args = cli.parse_args()
    TARGET.mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory(dir=TARGET, prefix="stage-") as work:
        stage = Path(work)
        prepare(stage)
        if args.action == "native":
            native(stage, args.target)
        else:
            flags = args.maven_args
            package(stage, flags[1:] if flags[:1] == ["--"] else flags)


if __name__ == "__main__":
    main()
