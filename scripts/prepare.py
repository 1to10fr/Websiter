"""Turns incoming/ (site.zip or site/, config.json, icon.png) into the Android template's inputs."""
import json
import os
import re
import shutil
import stat
import sys
import zipfile
from pathlib import Path, PurePosixPath

ROOT = Path(__file__).resolve().parent.parent
INCOMING = ROOT / "incoming"
MAIN = ROOT / "template/app/src/main"
UNPACKED = ROOT / ".unpacked"
LIMIT = 200 * 1024 * 1024


def fail(message):
    sys.exit(f"::error::{message}")


def unpack():
    shutil.rmtree(UNPACKED, ignore_errors=True)
    if (INCOMING / "site.zip").is_file():
        with zipfile.ZipFile(INCOMING / "site.zip") as archive:
            if sum(i.file_size for i in archive.infolist()) > LIMIT:
                fail("Site is larger than 200 MB unpacked")
            for info in archive.infolist():
                path = PurePosixPath(info.filename.replace("\\", "/"))
                if path.is_absolute() or ".." in path.parts:
                    fail("The zip contains an unsafe path")
                if info.is_dir() or "__MACOSX" in path.parts or stat.S_ISLNK(info.external_attr >> 16):
                    continue
                target = UNPACKED.joinpath(*path.parts)
                target.parent.mkdir(parents=True, exist_ok=True)
                with archive.open(info) as source, open(target, "wb") as out:
                    shutil.copyfileobj(source, out)
    elif (INCOMING / "site").is_dir():
        shutil.copytree(INCOMING / "site", UNPACKED)
    else:
        fail("Nothing to build: add incoming/site.zip or incoming/site/")


def main():
    config = json.loads((INCOMING / "config.json").read_text("utf-8"))
    name = re.sub(r"[\x00-\x1f\x7f]", "", str(config.get("appName", ""))).strip().lstrip("@?")[:50] or "My App"
    app_id = str(config.get("appId", "")).strip()
    if not re.fullmatch(r"[a-z][a-z0-9_]*(\.[a-z][a-z0-9_]*)+", app_id):
        fail("Package ID must look like com.example.app")
    version = re.sub(r"[^0-9A-Za-z._-]", "", str(config.get("version") or "1.0")) or "1.0"

    unpack()
    pages = sorted(UNPACKED.rglob("index.html"), key=lambda p: (len(p.parts), str(p)))
    if not pages:
        fail("No index.html found")
    shutil.copytree(pages[0].parent, MAIN / "assets/www", dirs_exist_ok=True)

    icon = INCOMING / "icon.png"
    if icon.is_file():
        if not icon.read_bytes().startswith(b"\x89PNG"):
            fail("The icon must be a PNG")
        (MAIN / "res/drawable/ic_launcher.xml").unlink()
        (MAIN / "res/drawable-nodpi").mkdir(exist_ok=True)
        shutil.copy(icon, MAIN / "res/drawable-nodpi/ic_launcher.png")

    with open(os.environ.get("GITHUB_ENV", os.devnull), "a", encoding="utf-8") as env:
        env.write(f"APP_NAME={name}\nAPP_ID={app_id}\nAPP_VERSION={version}\n")


main()
