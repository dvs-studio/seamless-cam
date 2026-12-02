#!/usr/bin/env python3
"""Packages seamless_studio_importer into blender-addon/dist/seamless_studio_importer.zip deterministically."""

from __future__ import annotations

import zipfile
from pathlib import Path


ROOT = Path(__file__).resolve().parent.parent
SRC_PKG = ROOT / "seamless_studio_importer"
DIST_ZIP = ROOT / "dist" / "seamless_studio_importer.zip"
FIXED_ZIP_TIME = (2026, 12, 2, 0, 0, 0)


def build_zip() -> Path:
    DIST_ZIP.parent.mkdir(parents=True, exist_ok=True)
    files = sorted(
        p
        for p in SRC_PKG.rglob("*")
        if p.is_file() and "__pycache__" not in p.parts and not p.name.endswith(".pyc")
    )
    with zipfile.ZipFile(DIST_ZIP, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=9) as zf:
        for file_path in files:
            arcname = f"seamless_studio_importer/{file_path.relative_to(SRC_PKG).as_posix()}"
            info = zipfile.ZipInfo(arcname, date_time=FIXED_ZIP_TIME)
            info.compress_type = zipfile.ZIP_DEFLATED
            info.external_attr = (0o644 & 0xFFFF) << 16
            zf.writestr(info, file_path.read_bytes())
    return DIST_ZIP


if __name__ == "__main__":
    out = build_zip()
    print(f"Built {out} ({out.stat().st_size} bytes)")
