"""Thumbnail verification and generic neutral fallback generation for Blender UI."""

from __future__ import annotations

import zlib
import struct
from pathlib import Path
from typing import Dict, Optional, Tuple

from .archive_reader import ParsedMaterialPackage, extract_validated_entries


def build_fallback_sphere_png_bytes(size: int = 64) -> bytes:
    """Create a small deterministic RGBA PNG of a neutral shaded material sphere over transparent background."""
    rows = bytearray()
    half = (size - 1) * 0.5
    radius = size * 0.42
    lx, ly, lz = 0.52, -0.58, 0.62
    ln = (lx * lx + ly * ly + lz * lz) ** 0.5
    lx, ly, lz = lx / ln, ly / ln, lz / ln

    for y in range(size):
        rows.append(0)  # PNG filter type None
        dy = (y - half) / radius
        for x in range(size):
            dx = (x - half) / radius
            r2 = dx * dx + dy * dy
            if r2 > 1.0:
                rows.extend((0, 0, 0, 0))
                continue
            nz = (1.0 - r2) ** 0.5
            ndotl = max(0.0, dx * lx + dy * ly + nz * lz)
            rim = (1.0 - nz) ** 2.2
            shade = min(1.0, 0.20 + 0.68 * ndotl + 0.14 * rim)
            val = int(round(shade * 230))
            rows.extend((val, val + 6 if val < 249 else 255, min(255, val + 12), 255))

    def chunk(tag: bytes, payload: bytes) -> bytes:
        body = tag + payload
        return struct.pack(">I", len(payload)) + body + struct.pack(">I", zlib.crc32(body) & 0xFFFFFFFF)

    ihdr = struct.pack(">IIBBBBB", size, size, 8, 6, 0, 0, 0)
    idat = zlib.compress(bytes(rows), 6)
    return b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", ihdr) + chunk(b"IDAT", idat) + chunk(b"IEND", b"")


def resolve_preview_summary(pkg: ParsedMaterialPackage) -> Dict[str, object]:
    """Return UI-ready preview state without assuming a thumbnail file exists or decoded."""
    has_thumb = pkg.thumbnail is not None
    has_tiled = pkg.tiled_preview is not None
    return {
        "has_sphere_thumbnail": has_thumb,
        "uses_fallback_icon": not has_thumb,
        "thumbnail_dimensions": (pkg.thumbnail.width, pkg.thumbnail.height) if pkg.thumbnail else (64, 64),
        "thumbnail_alpha": pkg.thumbnail.has_alpha if pkg.thumbnail else True,
        "has_tiled_preview": has_tiled,
        "tiled_preview_dimensions": (pkg.tiled_preview.width, pkg.tiled_preview.height) if pkg.tiled_preview else None,
        "channel_count": len(pkg.maps),
        "normal_convention": pkg.normal_convention,
    }


def extract_ui_thumbnail_png(
    pkg: ParsedMaterialPackage,
    cache_dir: str | Path,
) -> Tuple[Path, bool]:
    """Extract declared sphere thumbnail or materialize neutral generic PNG in cache_dir.

    Returns (png_path, is_fallback).
    """
    cache = Path(cache_dir)
    cache.mkdir(parents=True, exist_ok=True)
    if pkg.thumbnail is not None:
        try:
            extracted = extract_validated_entries(pkg.archive_file, [pkg.thumbnail.archive_path], cache)
            out = extracted.get(pkg.thumbnail.archive_path)
            if out and out.is_file():
                return out, False
        except Exception:
            pass

    fallback_path = cache / "seamless_studio_generic_sphere.png"
    if not fallback_path.is_file():
        fallback_path.write_bytes(build_fallback_sphere_png_bytes(64))
    return fallback_path, True
