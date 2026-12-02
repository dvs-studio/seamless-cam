"""Pure-Python archive reader and validator for Seamless Studio (.ssmat / .zip) packages.

This module intentionally has zero dependency on Blender (`bpy`) so security checks,
manifest parsing, legacy layout detection, image header checks, and checksum validation
can execute under standard Python unit tests.
"""

from __future__ import annotations

import hashlib
import json
import re
import struct
import zipfile
from dataclasses import dataclass, field
from pathlib import Path, PurePosixPath
from typing import Any, Dict, List, Optional, Tuple


CANONICAL_FORMAT_ID = "seamless-studio-material"
SUPPORTED_MAJOR_VERSION = 1

SEMANTIC_CHANNELS = (
    "baseColor",
    "normal",
    "height",
    "roughness",
    "metallic",
    "ao",
    "emission",
    "bump",
)

CHANNEL_DEFAULT_COLOR_SPACE = {
    "baseColor": "sRGB",
    "normal": "Non-Color",
    "height": "Non-Color",
    "roughness": "Non-Color",
    "metallic": "Non-Color",
    "ao": "Non-Color",
    "emission": "sRGB",
    "bump": "Non-Color",
}

EXECUTABLE_EXTENSIONS = frozenset(
    {
        ".py",
        ".pyc",
        ".pyo",
        ".exe",
        ".bat",
        ".cmd",
        ".sh",
        ".ps1",
        ".vbs",
        ".js",
        ".mjs",
        ".dll",
        ".so",
        ".dylib",
        ".scr",
        ".msi",
        ".blend",
    }
)

LEGACY_CHANNEL_NAMES = {
    "albedo.png": "baseColor",
    "albedo.jpg": "baseColor",
    "albedo.jpeg": "baseColor",
    "basecolor.png": "baseColor",
    "basecolor.jpg": "baseColor",
    "basecolor.jpeg": "baseColor",
    "base_color.png": "baseColor",
    "base_color.jpg": "baseColor",
    "normal.png": "normal",
    "displacement.png": "height",
    "height.png": "height",
    "roughness.png": "roughness",
    "metallic.png": "metallic",
}

_WINDOWS_DRIVE_RE = re.compile(r"^[A-Za-z]:")
_SHA256_RE = re.compile(r"^[0-9a-fA-F]{64}$")


@dataclass(frozen=True)
class SecurityLimits:
    max_archive_bytes: int = 512 * 1024 * 1024
    max_entry_count: int = 256
    max_expanded_total_bytes: int = 1024 * 1024 * 1024
    max_single_image_bytes: int = 256 * 1024 * 1024
    max_manifest_bytes: int = 4 * 1024 * 1024
    max_image_dimension: int = 16384
    max_compression_ratio: float = 200.0
    max_path_length: int = 240


class PackageValidationError(Exception):
    """Raised when an archive violates format, integrity, or security rules."""


@dataclass(frozen=True)
class ImageHeaderInfo:
    format_name: str
    width: int
    height: int
    has_alpha: bool


@dataclass
class ParsedMapEntry:
    channel: str
    archive_path: str
    width: int
    height: int
    format_name: str
    has_alpha: bool
    color_space: str
    sha256: str
    byte_size: int
    normal_convention: Optional[str] = None
    height_scale: Optional[float] = None
    height_midpoint: Optional[float] = None
    source_revision: Optional[int] = None
    extra_metadata: Dict[str, Any] = field(default_factory=dict)


@dataclass
class ParsedPreviewAsset:
    archive_path: str
    width: int
    height: int
    format_name: str
    has_alpha: bool
    sha256: str
    byte_size: int
    alpha_background: bool = True


@dataclass
class ParsedMaterialPackage:
    archive_file: str
    archive_extension: str
    layout_kind: str  # "canonical" or "legacy_android"
    material_name: str
    format_version: str
    application_name: str
    application_version: str
    normal_convention: str
    height_scale: float
    height_midpoint: float
    maps: Dict[str, ParsedMapEntry]
    thumbnail: Optional[ParsedPreviewAsset]
    tiled_preview: Optional[ParsedPreviewAsset]
    source_original_path: Optional[str]
    all_entries: List[str]
    unassigned_image_entries: List[str]
    manifest_raw: Dict[str, Any]
    warnings: List[str] = field(default_factory=list)
    package_fingerprint: str = ""


def normalize_archive_path(raw_path: str, max_length: int = 240) -> str:
    """Validate and normalize an internal ZIP entry path. Rejects traversal, absolutes, drives, and NUL."""
    if not raw_path or "\x00" in raw_path:
        raise PackageValidationError(f"Invalid empty or NUL-containing archive path: {raw_path!r}")
    if len(raw_path) > max_length:
        raise PackageValidationError(f"Archive path exceeds maximum length ({max_length}): {raw_path!r}")
    if "\\" in raw_path:
        raise PackageValidationError(f"Backslashes are not allowed in archive paths: {raw_path!r}")
    if raw_path.startswith("/") or raw_path.startswith("//"):
        raise PackageValidationError(f"Absolute or UNC path is rejected: {raw_path!r}")
    if _WINDOWS_DRIVE_RE.match(raw_path):
        raise PackageValidationError(f"Drive-letter path is rejected: {raw_path!r}")

    stripped = raw_path.rstrip("/")
    parts = stripped.split("/")
    for part in parts:
        if part in ("", ".", ".."):
            raise PackageValidationError(f"Path traversal or empty segment rejected: {raw_path!r}")
    normalized = str(PurePosixPath(*parts))
    return normalized


def _is_zip_symlink(info: zipfile.ZipInfo) -> bool:
    unix_mode = (info.external_attr >> 16) & 0o170000
    return unix_mode == 0o120000


def inspect_image_header(data: bytes) -> ImageHeaderInfo:
    """Inspect PNG, JPEG, or WebP header without external dependencies."""
    if len(data) < 16:
        raise PackageValidationError("Image payload is truncated or too small to decode.")

    # PNG
    if data[:8] == b"\x89PNG\r\n\x1a\n":
        if len(data) < 29 or data[12:16] != b"IHDR":
            raise PackageValidationError("PNG file has malformed IHDR header.")
        width, height, bit_depth, color_type = struct.unpack(">IIBB", data[16:26])
        if width <= 0 or height <= 0:
            raise PackageValidationError("PNG reports invalid zero or negative dimensions.")
        has_alpha = color_type in (4, 6) or (b"tRNS" in data[:4096])
        return ImageHeaderInfo("PNG", width, height, has_alpha)

    # JPEG
    if data[:2] == b"\xff\xd8":
        pos = 2
        n = len(data)
        while pos + 4 <= n:
            if data[pos] != 0xFF:
                pos += 1
                continue
            while pos < n and data[pos] == 0xFF:
                pos += 1
            if pos >= n:
                break
            marker = data[pos]
            pos += 1
            if marker in (0xD8, 0xD9) or (0xD0 <= marker <= 0xD7):
                continue
            if pos + 2 > n:
                break
            seg_len = struct.unpack(">H", data[pos : pos + 2])[0]
            if seg_len < 2 or pos + seg_len > n:
                break
            if marker in (0xC0, 0xC1, 0xC2, 0xC3, 0xC5, 0xC6, 0xC7, 0xC9, 0xCA, 0xCB, 0xCD, 0xCE, 0xCF):
                if seg_len >= 7:
                    height, width = struct.unpack(">HH", data[pos + 3 : pos + 7])
                    if width <= 0 or height <= 0:
                        raise PackageValidationError("JPEG reports invalid dimensions.")
                    return ImageHeaderInfo("JPEG", width, height, False)
                break
            pos += seg_len
        raise PackageValidationError("JPEG file is missing a valid Start-of-Frame header.")

    # WebP (RIFF....WEBP)
    if data[:4] == b"RIFF" and data[8:12] == b"WEBP":
        chunk = data[12:16]
        if chunk == b"VP8X" and len(data) >= 30:
            flags = data[20]
            w_m1 = data[24] | (data[25] << 8) | (data[26] << 16)
            h_m1 = data[27] | (data[28] << 8) | (data[29] << 16)
            return ImageHeaderInfo("WEBP", w_m1 + 1, h_m1 + 1, bool(flags & 0x10))
        if chunk == b"VP8L" and len(data) >= 25 and data[20] == 0x2F:
            bits = struct.unpack("<I", data[21:25])[0]
            width = (bits & 0x3FFF) + 1
            height = ((bits >> 14) & 0x3FFF) + 1
            has_alpha = bool((bits >> 28) & 0x1)
            return ImageHeaderInfo("WEBP", width, height, has_alpha)
        if chunk == b"VP8 " and len(data) >= 30:
            if data[23:26] == b"\x9d\x01\x2a":
                w_raw, h_raw = struct.unpack("<HH", data[26:30])
                return ImageHeaderInfo("WEBP", w_raw & 0x3FFF, h_raw & 0x3FFF, False)

    raise PackageValidationError("Unsupported or unreadable image format (expected valid PNG, JPEG, or WebP).")


def _read_entry_bounded(zf: zipfile.ZipFile, info: zipfile.ZipInfo, max_bytes: int) -> bytes:
    chunks: List[bytes] = []
    total = 0
    with zf.open(info, "r") as stream:
        while True:
            chunk = stream.read(65536)
            if not chunk:
                break
            total += len(chunk)
            if total > max_bytes:
                raise PackageValidationError(
                    f"Entry {info.filename!r} exceeded maximum allowed decoded size ({max_bytes} bytes)."
                )
            chunks.append(chunk)
    return b"".join(chunks)


def _validate_and_index_entries(
    zf: zipfile.ZipFile, limits: SecurityLimits
) -> Dict[str, zipfile.ZipInfo]:
    infos = zf.infolist()
    if len(infos) > limits.max_entry_count:
        raise PackageValidationError(
            f"Archive contains {len(infos)} entries, exceeding limit of {limits.max_entry_count}."
        )

    indexed: Dict[str, zipfile.ZipInfo] = {}
    seen_lower: set[str] = set()
    total_expanded = 0

    for info in infos:
        if info.flag_bits & 0x1:
            raise PackageValidationError(f"Encrypted ZIP entry is not supported: {info.filename!r}")
        if _is_zip_symlink(info):
            raise PackageValidationError(f"Symbolic link entry rejected: {info.filename!r}")
        if info.is_dir():
            # Still check directory segment names for traversal
            if info.filename.rstrip("/"):
                normalize_archive_path(info.filename, limits.max_path_length)
            continue

        norm = normalize_archive_path(info.filename, limits.max_path_length)
        lower_norm = norm.lower()
        if norm in indexed or lower_norm in seen_lower:
            raise PackageValidationError(f"Duplicate normalized archive path rejected: {norm!r}")

        ext = Path(norm).suffix.lower()
        if ext in EXECUTABLE_EXTENSIONS:
            raise PackageValidationError(f"Executable or active payload entry rejected: {norm!r}")

        if info.file_size < 0 or info.compress_size < 0:
            raise PackageValidationError(f"Invalid entry size in archive: {norm!r}")

        total_expanded += info.file_size
        if total_expanded > limits.max_expanded_total_bytes:
            raise PackageValidationError(
                f"Expanded archive size exceeds limit ({limits.max_expanded_total_bytes} bytes)."
            )

        if info.compress_size > 0:
            ratio = info.file_size / float(info.compress_size)
            if ratio > limits.max_compression_ratio:
                raise PackageValidationError(
                    f"Suspicious compression ratio ({ratio:.1f}:1) on entry {norm!r}."
                )
        elif info.file_size > 0:
            raise PackageValidationError(f"Zero compressed size with non-zero payload rejected: {norm!r}")

        indexed[norm] = info
        seen_lower.add(lower_norm)

    return indexed


def _sha256_hex(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def _parse_format_version(raw: Any) -> Tuple[int, int]:
    if isinstance(raw, dict):
        major = raw.get("major")
        minor = raw.get("minor", 0)
        if not isinstance(major, int) or not isinstance(minor, int):
            raise PackageValidationError("Manifest formatVersion major/minor must be integers.")
        return major, minor
    if isinstance(raw, str):
        parts = raw.strip().split(".")
        if len(parts) >= 2 and parts[0].isdigit() and parts[1].isdigit():
            return int(parts[0]), int(parts[1])
        if parts[0].isdigit():
            return int(parts[0]), 0
    raise PackageValidationError(f"Malformed manifest formatVersion: {raw!r}")


def _validate_image_entry(
    zf: zipfile.ZipFile,
    info: zipfile.ZipInfo,
    limits: SecurityLimits,
    expected_sha256: Optional[str] = None,
) -> Tuple[ImageHeaderInfo, str, bytes]:
    raw = _read_entry_bounded(zf, info, limits.max_single_image_bytes)
    actual_sha = _sha256_hex(raw)
    if expected_sha256:
        if not _SHA256_RE.match(expected_sha256):
            raise PackageValidationError(f"Malformed expected SHA-256 value for {info.filename!r}.")
        if actual_sha.lower() != expected_sha256.lower():
            raise PackageValidationError(
                f"Checksum mismatch for {info.filename}: expected {expected_sha256[:12]}..., "
                f"got {actual_sha[:12]}...."
            )
    header = inspect_image_header(raw)
    if header.width > limits.max_image_dimension or header.height > limits.max_image_dimension:
        raise PackageValidationError(
            f"Image {info.filename} dimensions {header.width}x{header.height} exceed limit "
            f"({limits.max_image_dimension}px)."
        )
    return header, actual_sha, raw


def _parse_canonical_manifest(
    archive_path_str: str,
    zf: zipfile.ZipFile,
    entries: Dict[str, zipfile.ZipInfo],
    limits: SecurityLimits,
) -> ParsedMaterialPackage:
    manifest_bytes = _read_entry_bounded(zf, entries["manifest.json"], limits.max_manifest_bytes)
    try:
        manifest_text = manifest_bytes.decode("utf-8")
    except UnicodeDecodeError as exc:
        raise PackageValidationError(f"manifest.json is not valid UTF-8: {exc}") from exc
    try:
        manifest = json.loads(manifest_text)
    except json.JSONDecodeError as exc:
        raise PackageValidationError(f"manifest.json contains invalid JSON: {exc}") from exc
    if not isinstance(manifest, dict):
        raise PackageValidationError("manifest.json root must be a JSON object.")

    fmt = manifest.get("format")
    if fmt != CANONICAL_FORMAT_ID:
        raise PackageValidationError(
            f"Unsupported package format {fmt!r}; expected {CANONICAL_FORMAT_ID!r}."
        )

    major, minor = _parse_format_version(manifest.get("formatVersion"))
    if major != SUPPORTED_MAJOR_VERSION:
        raise PackageValidationError(
            f"Unsupported manifest major version {major} (supported major version: {SUPPORTED_MAJOR_VERSION})."
        )

    material_obj = manifest.get("material") if isinstance(manifest.get("material"), dict) else {}
    app_obj = manifest.get("application") if isinstance(manifest.get("application"), dict) else {}
    maps_obj = manifest.get("maps")
    if not isinstance(maps_obj, dict) or not maps_obj:
        raise PackageValidationError("manifest.json must declare a non-empty 'maps' object.")

    warnings: List[str] = []
    parsed_maps: Dict[str, ParsedMapEntry] = {}
    used_paths: set[str] = {"manifest.json"}
    detected_normal_convention = "opengl"
    detected_height_scale = 0.065
    detected_height_midpoint = 0.5

    for channel, descriptor in maps_obj.items():
        if channel not in SEMANTIC_CHANNELS:
            warnings.append(f"Ignored unknown map channel {channel!r} in manifest.")
            continue
        if not isinstance(descriptor, dict):
            raise PackageValidationError(f"Manifest map entry {channel!r} must be an object.")
        rel_path_raw = descriptor.get("path")
        if not isinstance(rel_path_raw, str):
            raise PackageValidationError(f"Manifest map {channel!r} is missing string 'path'.")
        rel_path = normalize_archive_path(rel_path_raw, limits.max_path_length)
        if rel_path not in entries:
            raise PackageValidationError(f"Manifest references missing map file {rel_path!r} for {channel}.")

        expected_sha = descriptor.get("sha256") if isinstance(descriptor.get("sha256"), str) else None
        header, actual_sha, raw_bytes = _validate_image_entry(zf, entries[rel_path], limits, expected_sha)
        used_paths.add(rel_path)

        decl_w = descriptor.get("width")
        decl_h = descriptor.get("height")
        if isinstance(decl_w, int) and isinstance(decl_h, int) and (decl_w != header.width or decl_h != header.height):
            warnings.append(
                f"{channel} image dimensions ({header.width}x{header.height}) differ from manifest ({decl_w}x{decl_h})."
            )

        color_space = str(descriptor.get("colorSpace") or CHANNEL_DEFAULT_COLOR_SPACE[channel])
        normal_conv = descriptor.get("normalConvention")
        if isinstance(normal_conv, str) and channel == "normal":
            detected_normal_convention = normal_conv.lower()

        h_scale = descriptor.get("heightScale")
        h_mid = descriptor.get("heightMidpoint")
        if channel == "height":
            if isinstance(h_scale, (int, float)):
                detected_height_scale = float(h_scale)
            if isinstance(h_mid, (int, float)):
                detected_height_midpoint = float(h_mid)

        rev = descriptor.get("sourceRevision")
        parsed_maps[channel] = ParsedMapEntry(
            channel=channel,
            archive_path=rel_path,
            width=header.width,
            height=header.height,
            format_name=header.format_name,
            has_alpha=header.has_alpha,
            color_space=color_space,
            sha256=actual_sha,
            byte_size=len(raw_bytes),
            normal_convention=str(normal_conv) if isinstance(normal_conv, str) else None,
            height_scale=float(h_scale) if isinstance(h_scale, (int, float)) else None,
            height_midpoint=float(h_mid) if isinstance(h_mid, (int, float)) else None,
            source_revision=int(rev) if isinstance(rev, int) else None,
            extra_metadata={k: v for k, v in descriptor.items()},
        )

    if not parsed_maps:
        raise PackageValidationError("manifest.json contains no supported PBR semantic maps.")

    dims = {(m.width, m.height) for m in parsed_maps.values()}
    if len(dims) > 1:
        dim_desc = ", ".join(f"{k}:{v.width}x{v.height}" for k, v in parsed_maps.items())
        warnings.append(f"Map dimension mismatch detected across channels ({dim_desc}).")

    # Optional preview/thumbnail & preview/tiled-preview (never blocks import if missing/corrupt)
    preview_obj = manifest.get("preview") if isinstance(manifest.get("preview"), dict) else {}
    thumbnail: Optional[ParsedPreviewAsset] = None
    thumb_rel_raw = preview_obj.get("thumbnailPath") or preview_obj.get("thumbnail")
    if not thumb_rel_raw and "preview/thumbnail.png" in entries:
        thumb_rel_raw = "preview/thumbnail.png"
    if isinstance(thumb_rel_raw, str) and thumb_rel_raw.strip():
        try:
            thumb_rel = normalize_archive_path(thumb_rel_raw, limits.max_path_length)
            if thumb_rel in entries:
                used_paths.add(thumb_rel)
                thumb_sha = preview_obj.get("thumbnailSha256") if isinstance(preview_obj.get("thumbnailSha256"), str) else None
                header, actual_sha, raw_bytes = _validate_image_entry(zf, entries[thumb_rel], limits, thumb_sha)
                thumbnail = ParsedPreviewAsset(
                    archive_path=thumb_rel,
                    width=header.width,
                    height=header.height,
                    format_name=header.format_name,
                    has_alpha=header.has_alpha,
                    sha256=actual_sha,
                    byte_size=len(raw_bytes),
                    alpha_background=bool(preview_obj.get("transparentBackground", True)),
                )
            else:
                warnings.append(f"Declared thumbnail {thumb_rel!r} not found in archive; using generic fallback.")
        except PackageValidationError as exc:
            warnings.append(f"Thumbnail skipped (using generic fallback): {exc}")

    tiled_preview: Optional[ParsedPreviewAsset] = None
    tiled_rel_raw = preview_obj.get("tiledPreviewPath") or preview_obj.get("tiledPreview")
    if not tiled_rel_raw and "preview/tiled-preview.png" in entries:
        tiled_rel_raw = "preview/tiled-preview.png"
    if isinstance(tiled_rel_raw, str) and tiled_rel_raw.strip():
        try:
            tiled_rel = normalize_archive_path(tiled_rel_raw, limits.max_path_length)
            if tiled_rel in entries:
                used_paths.add(tiled_rel)
                header, actual_sha, raw_bytes = _validate_image_entry(zf, entries[tiled_rel], limits, None)
                tiled_preview = ParsedPreviewAsset(
                    archive_path=tiled_rel,
                    width=header.width,
                    height=header.height,
                    format_name=header.format_name,
                    has_alpha=header.has_alpha,
                    sha256=actual_sha,
                    byte_size=len(raw_bytes),
                    alpha_background=False,
                )
        except PackageValidationError as exc:
            warnings.append(f"Tiled preview ignored: {exc}")

    src_obj = manifest.get("source") if isinstance(manifest.get("source"), dict) else {}
    src_orig_path: Optional[str] = None
    src_raw = src_obj.get("originalPath")
    if isinstance(src_raw, str) and src_raw in entries:
        src_orig_path = src_raw
        used_paths.add(src_raw)
    elif "source/original.png" in entries:
        src_orig_path = "source/original.png"
        used_paths.add("source/original.png")

    unassigned = [
        p
        for p in sorted(entries.keys())
        if p not in used_paths and Path(p).suffix.lower() in (".png", ".jpg", ".jpeg", ".webp")
    ]

    material_name = str(material_obj.get("name") or Path(archive_path_str).stem or "SeamlessMaterial")
    fp_hasher = hashlib.sha256()
    for ch in sorted(parsed_maps.keys()):
        fp_hasher.update(f"{ch}:{parsed_maps[ch].sha256};".encode("utf-8"))

    return ParsedMaterialPackage(
        archive_file=archive_path_str,
        archive_extension=Path(archive_path_str).suffix.lower(),
        layout_kind="canonical",
        material_name=material_name,
        format_version=f"{major}.{minor}",
        application_name=str(app_obj.get("name") or "Seamless Studio"),
        application_version=str(app_obj.get("version") or "unknown"),
        normal_convention=detected_normal_convention,
        height_scale=detected_height_scale,
        height_midpoint=detected_height_midpoint,
        maps=parsed_maps,
        thumbnail=thumbnail,
        tiled_preview=tiled_preview,
        source_original_path=src_orig_path,
        all_entries=sorted(entries.keys()),
        unassigned_image_entries=unassigned,
        manifest_raw=manifest,
        warnings=warnings,
        package_fingerprint=fp_hasher.hexdigest()[:16],
    )


def _parse_legacy_android_package(
    archive_path_str: str,
    zf: zipfile.ZipFile,
    entries: Dict[str, zipfile.ZipInfo],
    limits: SecurityLimits,
) -> ParsedMaterialPackage:
    lower_to_actual = {path.lower(): path for path in entries.keys()}
    warnings: List[str] = [
        "Legacy Android root-layout ZIP detected; converted Displacement.png -> height and mapped standard defaults."
    ]

    matched_paths: Dict[str, str] = {}
    for lower_key, semantic in LEGACY_CHANNEL_NAMES.items():
        if lower_key in lower_to_actual and semantic not in matched_paths:
            matched_paths[semantic] = lower_to_actual[lower_key]

    if not matched_paths:
        listed = ", ".join(sorted(entries.keys())[:10]) or "(empty archive)"
        raise PackageValidationError(
            "Unsupported archive: missing canonical 'manifest.json' and legacy root PBR maps "
            f"(expected Albedo.*, Normal.png, Displacement.png, Roughness.png, Metallic.png). Found: {listed}"
        )

    settings_data: Dict[str, Any] = {}
    settings_key = lower_to_actual.get("material-settings.json")
    if settings_key:
        try:
            raw_json = _read_entry_bounded(zf, entries[settings_key], limits.max_manifest_bytes).decode("utf-8")
            parsed_settings = json.loads(raw_json)
            if isinstance(parsed_settings, dict):
                settings_data = parsed_settings
        except Exception as exc:
            warnings.append(f"material-settings.json ignored due to parse error: {exc}")
    else:
        warnings.append("Legacy package has no material-settings.json; using default Seamless Studio colour-space and height parameters.")

    pbr_settings = settings_data.get("pbrSettings") if isinstance(settings_data.get("pbrSettings"), dict) else {}
    height_scale = float(pbr_settings.get("displacementScale", 0.065)) if isinstance(pbr_settings.get("displacementScale"), (int, float)) else 0.065

    parsed_maps: Dict[str, ParsedMapEntry] = {}
    used_paths: set[str] = set()
    if settings_key:
        used_paths.add(settings_key)

    for channel, rel_path in matched_paths.items():
        header, actual_sha, raw_bytes = _validate_image_entry(zf, entries[rel_path], limits, None)
        used_paths.add(rel_path)
        parsed_maps[channel] = ParsedMapEntry(
            channel=channel,
            archive_path=rel_path,
            width=header.width,
            height=header.height,
            format_name=header.format_name,
            has_alpha=header.has_alpha,
            color_space=CHANNEL_DEFAULT_COLOR_SPACE[channel],
            sha256=actual_sha,
            byte_size=len(raw_bytes),
            normal_convention="opengl" if channel == "normal" else None,
            height_scale=height_scale if channel == "height" else None,
            height_midpoint=0.5 if channel == "height" else None,
        )

    dims = {(m.width, m.height) for m in parsed_maps.values()}
    if len(dims) > 1:
        dim_desc = ", ".join(f"{k}:{v.width}x{v.height}" for k, v in parsed_maps.items())
        warnings.append(f"Map dimension mismatch across legacy maps ({dim_desc}).")

    tiled_preview: Optional[ParsedPreviewAsset] = None
    tiled_key = lower_to_actual.get("preview_tiled_3x3.png")
    if tiled_key:
        used_paths.add(tiled_key)
        try:
            header, actual_sha, raw_bytes = _validate_image_entry(zf, entries[tiled_key], limits, None)
            tiled_preview = ParsedPreviewAsset(
                archive_path=tiled_key,
                width=header.width,
                height=header.height,
                format_name=header.format_name,
                has_alpha=header.has_alpha,
                sha256=actual_sha,
                byte_size=len(raw_bytes),
                alpha_background=False,
            )
        except PackageValidationError as exc:
            warnings.append(f"Legacy tiled preview ignored: {exc}")

    src_orig = lower_to_actual.get("source_original.png")
    if src_orig:
        used_paths.add(src_orig)

    unassigned = [
        p
        for p in sorted(entries.keys())
        if p not in used_paths and Path(p).suffix.lower() in (".png", ".jpg", ".jpeg", ".webp")
    ]

    material_name = str(settings_data.get("materialName") or Path(archive_path_str).stem or "LegacyMaterial")
    fp_hasher = hashlib.sha256()
    for ch in sorted(parsed_maps.keys()):
        fp_hasher.update(f"{ch}:{parsed_maps[ch].sha256};".encode("utf-8"))

    return ParsedMaterialPackage(
        archive_file=archive_path_str,
        archive_extension=Path(archive_path_str).suffix.lower(),
        layout_kind="legacy_android",
        material_name=material_name,
        format_version="legacy",
        application_name="Seamless Texture Studio (Legacy Android)",
        application_version="legacy",
        normal_convention="opengl",
        height_scale=height_scale,
        height_midpoint=0.5,
        maps=parsed_maps,
        thumbnail=None,
        tiled_preview=tiled_preview,
        source_original_path=src_orig,
        all_entries=sorted(entries.keys()),
        unassigned_image_entries=unassigned,
        manifest_raw=settings_data,
        warnings=warnings,
        package_fingerprint=fp_hasher.hexdigest()[:16],
    )


def inspect_package(archive_path: str | Path, limits: Optional[SecurityLimits] = None) -> ParsedMaterialPackage:
    """Validate and inspect a .ssmat or .zip Seamless Studio material package."""
    limits = limits or SecurityLimits()
    path = Path(archive_path)
    if not path.is_file():
        raise PackageValidationError(f"Package file does not exist: {path}")

    size = path.stat().st_size
    if size <= 0:
        raise PackageValidationError(f"Package file is empty: {path}")
    if size > limits.max_archive_bytes:
        raise PackageValidationError(
            f"Archive size ({size} bytes) exceeds limit ({limits.max_archive_bytes} bytes)."
        )

    try:
        with zipfile.ZipFile(path, "r") as zf:
            entries = _validate_and_index_entries(zf, limits)
            if "manifest.json" in entries:
                return _parse_canonical_manifest(str(path), zf, entries, limits)
            return _parse_legacy_android_package(str(path), zf, entries, limits)
    except zipfile.BadZipFile as exc:
        raise PackageValidationError(f"File is not a valid ZIP/.ssmat archive: {exc}") from exc


def extract_validated_entries(
    archive_path: str | Path,
    entry_paths: List[str],
    destination_dir: str | Path,
    limits: Optional[SecurityLimits] = None,
) -> Dict[str, Path]:
    """Safely extract validated archive entries into destination_dir using collision-safe names."""
    limits = limits or SecurityLimits()
    dest = Path(destination_dir)
    dest.mkdir(parents=True, exist_ok=True)
    extracted: Dict[str, Path] = {}

    with zipfile.ZipFile(archive_path, "r") as zf:
        entries = _validate_and_index_entries(zf, limits)
        for rel in entry_paths:
            norm = normalize_archive_path(rel, limits.max_path_length)
            if norm not in entries:
                raise PackageValidationError(f"Requested entry missing from archive: {norm!r}")
            raw = _read_entry_bounded(zf, entries[norm], limits.max_single_image_bytes)
            sha_prefix = _sha256_hex(raw)[:12]
            safe_stem = re.sub(r"[^A-Za-z0-9._-]", "_", Path(norm).name)
            out_path = dest / f"{sha_prefix}_{safe_stem}"
            resolved_dest = dest.resolve()
            if not out_path.resolve().is_relative_to(resolved_dest):
                raise PackageValidationError(f"Extraction path escaped destination root: {out_path}")
            if not out_path.exists():
                out_path.write_bytes(raw)
            extracted[norm] = out_path
    return extracted
