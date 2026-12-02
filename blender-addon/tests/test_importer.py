"""Unit tests for Seamless Studio Blender Material Package Importer.

Covers §9 of docs/BLENDER_MATERIAL_PACKAGE_IMPORTER_SPEC.md using pure Python stdlib
and a lightweight mock bpy runtime for material node wiring & datablock deduplication tests.
"""

from __future__ import annotations

import hashlib
import json
import shutil
import struct
import sys
import tempfile
import unittest
import zipfile
import zlib
from pathlib import Path
from types import SimpleNamespace


REPO_ROOT = Path(__file__).resolve().parents[2]
ADDON_PARENT = REPO_ROOT / "blender-addon"
if str(ADDON_PARENT) not in sys.path:
    sys.path.insert(0, str(ADDON_PARENT))

from seamless_studio_importer.archive_reader import (  # noqa: E402
    PackageValidationError,
    SecurityLimits,
    inspect_package,
)
from seamless_studio_importer.image_titan_adapter import detect_image_titan  # noqa: E402
from seamless_studio_importer.material_builder import (  # noqa: E402
    BuildOptions,
    build_blender_material,
)
from seamless_studio_importer.preview_helper import (  # noqa: E402
    build_fallback_sphere_png_bytes,
    extract_ui_thumbnail_png,
    resolve_preview_summary,
)


def make_png(width: int = 8, height: int = 8, rgba: tuple[int, int, int, int] = (128, 128, 128, 255)) -> bytes:
    row = bytes([0]) + bytes(rgba) * width
    raw = row * height

    def chunk(tag: bytes, payload: bytes) -> bytes:
        body = tag + payload
        return struct.pack(">I", len(payload)) + body + struct.pack(">I", zlib.crc32(body) & 0xFFFFFFFF)

    ihdr = struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0)
    return b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", ihdr) + chunk(b"IDAT", zlib.compress(raw)) + chunk(b"IEND", b"")


def write_canonical_package(
    dest: Path,
    *,
    include_thumbnail: bool = True,
    corrupt_thumbnail: bool = False,
    include_ao: bool = False,
    tamper_checksum: bool = False,
    major_version: int = 1,
    normal_convention: str = "opengl",
    height_dim: tuple[int, int] = (8, 8),
) -> Path:
    base_png = make_png(8, 8, (180, 120, 90, 255))
    norm_png = make_png(8, 8, (128, 128, 255, 255))
    height_png = make_png(height_dim[0], height_dim[1], (140, 140, 140, 255))
    rough_png = make_png(8, 8, (160, 160, 160, 255))
    metal_png = make_png(8, 8, (0, 0, 0, 255))
    thumb_png = b"not-a-valid-png" if corrupt_thumbnail else make_png(32, 32, (200, 180, 160, 255))

    def desc(path: str, payload: bytes, w: int, h: int, cs: str, **extra) -> dict:
        digest = hashlib.sha256(payload).hexdigest()
        if tamper_checksum and path.endswith("basecolor.png"):
            digest = "0" * 64
        out = {
            "path": path,
            "width": w,
            "height": h,
            "colorSpace": cs,
            "bitDepth": 8,
            "pixelFormat": "RGBA8",
            "sha256": digest,
        }
        out.update(extra)
        return out

    maps = {
        "baseColor": desc("textures/basecolor.png", base_png, 8, 8, "sRGB"),
        "normal": desc("textures/normal.png", norm_png, 8, 8, "Non-Color", normalConvention=normal_convention),
        "height": desc("textures/height.png", height_png, height_dim[0], height_dim[1], "Non-Color", heightScale=0.08, heightMidpoint=0.5),
        "roughness": desc("textures/roughness.png", rough_png, 8, 8, "Non-Color"),
        "metallic": desc("textures/metallic.png", metal_png, 8, 8, "Non-Color"),
    }

    payloads = {
        "textures/basecolor.png": base_png,
        "textures/normal.png": norm_png,
        "textures/height.png": height_png,
        "textures/roughness.png": rough_png,
        "textures/metallic.png": metal_png,
    }
    if include_ao:
        ao_png = make_png(8, 8, (220, 220, 220, 255))
        maps["ao"] = desc("textures/ao.png", ao_png, 8, 8, "Non-Color")
        payloads["textures/ao.png"] = ao_png

    preview_obj = {"geometry": "sphere"}
    if include_thumbnail:
        preview_obj["thumbnailPath"] = "preview/thumbnail.png"
        preview_obj["transparentBackground"] = True
        payloads["preview/thumbnail.png"] = thumb_png

    manifest = {
        "format": "seamless-studio-material",
        "formatVersion": {"major": major_version, "minor": 0},
        "application": {"name": "Seamless Texture Studio", "version": "1.0.0"},
        "material": {"name": "BrickWall"},
        "maps": maps,
        "preview": preview_obj,
        "portability": {"relativePathsOnly": True},
    }
    payloads["manifest.json"] = json.dumps(manifest, indent=2).encode("utf-8")

    with zipfile.ZipFile(dest, "w", compression=zipfile.ZIP_DEFLATED) as zf:
        for arc, data in payloads.items():
            zf.writestr(arc, data)
    return dest


def write_legacy_package(dest: Path, include_settings: bool = True) -> Path:
    entries = {
        "Albedo.png": make_png(16, 16, (150, 90, 70, 255)),
        "Normal.png": make_png(16, 16, (128, 128, 255, 255)),
        "Displacement.png": make_png(16, 16, (120, 120, 120, 255)),
        "Roughness.png": make_png(16, 16, (180, 180, 180, 255)),
        "Metallic.png": make_png(16, 16, (0, 0, 0, 255)),
        "preview_tiled_3x3.png": make_png(24, 24, (150, 90, 70, 255)),
    }
    if include_settings:
        entries["material-settings.json"] = json.dumps(
            {"materialName": "LegacyBrick", "pbrSettings": {"displacementScale": 0.05}}
        ).encode("utf-8")
    with zipfile.ZipFile(dest, "w") as zf:
        for name, data in entries.items():
            zf.writestr(name, data)
    return dest


# --- Minimal Mock bpy for Blender node wiring tests without Blender GUI ---

class MockSocket:
    def __init__(self, name: str, node: "MockNode"):
        self.name = name
        self.node = node
        self.default_value = None


class MockSocketDict(list):
    def get(self, key: str):
        for s in self:
            if s.name == key:
                return s
        return None

    def __getitem__(self, key):
        if isinstance(key, int):
            return super().__getitem__(key)
        sock = self.get(key)
        if sock is None:
            sock = MockSocket(key, self._owner)
            self.append(sock)
        return sock


class MockNode:
    def __init__(self, bl_idname: str):
        self.bl_idname = bl_idname
        self.location = (0, 0)
        self.label = ""
        self.image = None
        self.blend_type = "MIX"
        self.operation = "ADD"
        self.inputs = MockSocketDict()
        self.inputs._owner = self
        self.outputs = MockSocketDict()
        self.outputs._owner = self
        if bl_idname == "ShaderNodeTexImage":
            self.inputs.append(MockSocket("Vector", self))
            self.outputs.append(MockSocket("Color", self))
        elif bl_idname == "ShaderNodeTexCoord":
            self.outputs.append(MockSocket("UV", self))
        elif bl_idname == "ShaderNodeMapping":
            self.inputs.append(MockSocket("Vector", self))
            self.outputs.append(MockSocket("Vector", self))
        elif bl_idname == "ShaderNodeBsdfPrincipled":
            for s in ("Base Color", "Metallic", "Roughness", "Normal", "Emission Color"):
                self.inputs.append(MockSocket(s, self))
            self.outputs.append(MockSocket("BSDF", self))
        elif bl_idname == "ShaderNodeNormalMap":
            self.inputs.append(MockSocket("Color", self))
            self.outputs.append(MockSocket("Normal", self))
        elif bl_idname == "ShaderNodeDisplacement":
            for s in ("Height", "Midlevel", "Scale"):
                self.inputs.append(MockSocket(s, self))
            self.outputs.append(MockSocket("Displacement", self))
        elif bl_idname == "ShaderNodeBump":
            for s in ("Strength", "Height", "Normal"):
                self.inputs.append(MockSocket(s, self))
            self.outputs.append(MockSocket("Normal", self))
        elif bl_idname == "ShaderNodeOutputMaterial":
            for s in ("Surface", "Displacement"):
                self.inputs.append(MockSocket(s, self))
        elif bl_idname in ("ShaderNodeSeparateColor", "ShaderNodeSeparateRGB"):
            self.inputs.append(MockSocket("Color", self))
            self.outputs.extend([MockSocket("R", self), MockSocket("G", self), MockSocket("B", self)])
        elif bl_idname in ("ShaderNodeCombineColor", "ShaderNodeCombineRGB"):
            self.inputs.extend([MockSocket("R", self), MockSocket("G", self), MockSocket("B", self)])
            self.outputs.append(MockSocket("Color", self))
        elif bl_idname == "ShaderNodeMath":
            self.inputs.extend([MockSocket("Value0", self), MockSocket("Value1", self)])
            self.outputs.append(MockSocket("Value", self))
        elif bl_idname == "ShaderNodeMixRGB":
            self.inputs.extend([MockSocket("Fac", self), MockSocket("Color1", self), MockSocket("Color2", self)])
            self.outputs.append(MockSocket("Color", self))


class MockNodes(list):
    def new(self, bl_idname: str) -> MockNode:
        node = MockNode(bl_idname)
        self.append(node)
        return node


class MockLinks(list):
    def new(self, from_sock: MockSocket, to_sock: MockSocket):
        self.append((from_sock, to_sock))


class MockMaterial(dict):
    def __init__(self, name: str):
        super().__init__()
        self.name = name
        self.use_nodes = False
        self.cycles = SimpleNamespace(displacement_method="BUMP")
        self.node_tree = SimpleNamespace(nodes=MockNodes(), links=MockLinks())


class MockImage(dict):
    def __init__(self, filepath: str):
        super().__init__()
        self.filepath = filepath
        self.name = Path(filepath).name
        self.packed = False
        self.colorspace_settings = SimpleNamespace(name="sRGB")

    def pack(self):
        self.packed = True


class MockImageCollection(list):
    def __contains__(self, name: object) -> bool:
        return any(img.name == name for img in self)

    def load(self, filepath: str, check_existing: bool = False) -> MockImage:
        img = MockImage(filepath)
        self.append(img)
        return img


class MockMaterialCollection(list):
    def new(self, name: str) -> MockMaterial:
        mat = MockMaterial(name)
        self.append(mat)
        return mat


def make_mock_bpy(cache_dir: Path):
    images = MockImageCollection()
    materials = MockMaterialCollection()
    return SimpleNamespace(
        data=SimpleNamespace(images=images, materials=materials),
        utils=SimpleNamespace(user_resource=lambda *_args, **_kw: str(cache_dir)),
        types=SimpleNamespace(ShaderNode=type("MockShaderNode", (), {})),
    )


class BlenderImporterTests(unittest.TestCase):
    def setUp(self):
        self.tmp = Path(tempfile.mkdtemp(prefix="ssmat_test_"))

    def tearDown(self):
        shutil.rmtree(self.tmp, ignore_errors=True)

    def test_canonical_ssmat_and_zip_rename_invariance(self):
        ssmat = write_canonical_package(self.tmp / "brick.ssmat")
        zipped = self.tmp / "brick.zip"
        shutil.copy2(ssmat, zipped)

        p1 = inspect_package(ssmat)
        p2 = inspect_package(zipped)

        self.assertEqual(p1.layout_kind, "canonical")
        self.assertEqual(p2.layout_kind, "canonical")
        self.assertEqual(set(p1.maps.keys()), {"baseColor", "normal", "height", "roughness", "metallic"})
        self.assertEqual(p1.maps["baseColor"].color_space, "sRGB")
        self.assertEqual(p1.maps["height"].color_space, "Non-Color")
        self.assertEqual(p1.package_fingerprint, p2.package_fingerprint)
        self.assertIsNotNone(p1.thumbnail)
        self.assertNotIn("ao", p1.maps)
        self.assertNotIn("emission", p1.maps)

    def test_legacy_android_zip_with_and_without_settings_and_ssmat_rename(self):
        leg_with = write_legacy_package(self.tmp / "legacy_with.zip", include_settings=True)
        leg_without = write_legacy_package(self.tmp / "legacy_without.zip", include_settings=False)
        leg_renamed = self.tmp / "legacy_renamed.ssmat"
        shutil.copy2(leg_without, leg_renamed)

        for path, expected_name in (
            (leg_with, "LegacyBrick"),
            (leg_without, "legacy_without"),
            (leg_renamed, "legacy_renamed"),
        ):
            parsed = inspect_package(path)
            self.assertEqual(parsed.layout_kind, "legacy_android")
            self.assertEqual(parsed.material_name, expected_name)
            self.assertEqual(parsed.maps["height"].archive_path, "Displacement.png")
            self.assertEqual(parsed.maps["baseColor"].color_space, "sRGB")
            self.assertIsNotNone(parsed.tiled_preview)

    def test_missing_and_corrupt_thumbnail_use_generic_fallback_without_blocking(self):
        no_thumb = write_canonical_package(self.tmp / "no_thumb.ssmat", include_thumbnail=False)
        bad_thumb = write_canonical_package(self.tmp / "bad_thumb.ssmat", include_thumbnail=True, corrupt_thumbnail=True)

        for pkg_path in (no_thumb, bad_thumb):
            parsed = inspect_package(pkg_path)
            self.assertIsNone(parsed.thumbnail)
            self.assertEqual(len(parsed.maps), 5)
            summary = resolve_preview_summary(parsed)
            self.assertTrue(summary["uses_fallback_icon"])
            fb_path, is_fb = extract_ui_thumbnail_png(parsed, self.tmp / "ui_cache")
            self.assertTrue(is_fb)
            self.assertTrue(fb_path.is_file())
            self.assertTrue(build_fallback_sphere_png_bytes(32).startswith(b"\x89PNG"))

    def test_security_and_validation_rejections(self):
        # 1. Checksum mismatch
        bad_sha = write_canonical_package(self.tmp / "bad_sha.ssmat", tamper_checksum=True)
        with self.assertRaises(PackageValidationError):
            inspect_package(bad_sha)

        # 2. Unsupported major version
        bad_ver = write_canonical_package(self.tmp / "bad_ver.ssmat", major_version=9)
        with self.assertRaises(PackageValidationError):
            inspect_package(bad_ver)

        # 3. Path traversal
        trav = self.tmp / "trav.zip"
        with zipfile.ZipFile(trav, "w") as zf:
            zf.writestr("../escape.png", make_png())
        with self.assertRaises(PackageValidationError):
            inspect_package(trav)

        # 4. Duplicate normalized path
        dup = self.tmp / "dup.zip"
        with zipfile.ZipFile(dup, "w") as zf:
            zf.writestr("Albedo.png", make_png())
            zf.writestr("albedo.png", make_png())
        with self.assertRaises(PackageValidationError):
            inspect_package(dup)

        # 5. Executable payload rejected
        exe_pkg = self.tmp / "exe.zip"
        with zipfile.ZipFile(exe_pkg, "w") as zf:
            zf.writestr("Albedo.png", make_png())
            zf.writestr("payload.py", b"print('unsafe')")
        with self.assertRaises(PackageValidationError):
            inspect_package(exe_pkg)

        # 6. Oversized archive limit
        small_limit = SecurityLimits(max_archive_bytes=100)
        with self.assertRaises(PackageValidationError):
            inspect_package(write_canonical_package(self.tmp / "ok.ssmat"), limits=small_limit)

        # 7. Malformed manifest JSON
        bad_json = self.tmp / "malformed.ssmat"
        with zipfile.ZipFile(bad_json, "w") as zf:
            zf.writestr("manifest.json", b"{not-valid-json")
        with self.assertRaises(PackageValidationError):
            inspect_package(bad_json)

    def test_dimension_mismatch_warns_without_inventing_absent_channels(self):
        mismatch = write_canonical_package(self.tmp / "dim_mismatch.ssmat", height_dim=(16, 16), include_ao=False)
        parsed = inspect_package(mismatch)
        self.assertTrue(any("mismatch" in w.lower() for w in parsed.warnings))
        self.assertNotIn("ao", parsed.maps)

    def test_blender_material_builder_node_wiring_pack_dedup_and_directx_notice(self):
        pkg_path = write_canonical_package(
            self.tmp / "studio_brick.ssmat",
            normal_convention="directx",
            include_ao=False,
        )
        parsed = inspect_package(pkg_path)
        mock_bpy = make_mock_bpy(self.tmp / "cache")

        titan_status = detect_image_titan(mock_bpy)
        self.assertFalse(titan_status.available)

        res1 = build_blender_material(
            mock_bpy,
            parsed,
            options=BuildOptions(pack_images=True, height_mode="DISPLACEMENT", use_image_titan=True),
        )
        self.assertEqual(res1.status, "WARNINGS")
        self.assertFalse(res1.used_image_titan)
        self.assertTrue(any("DirectX" in w for w in res1.warnings))
        self.assertEqual(len(mock_bpy.data.materials), 1)
        self.assertEqual(len(mock_bpy.data.images), 5)
        self.assertTrue(all(img.packed for img in mock_bpy.data.images))

        mat = mock_bpy.data.materials[0]
        nodes = mat.node_tree.nodes
        bl_ids = [n.bl_idname for n in nodes]
        self.assertIn("ShaderNodeBsdfPrincipled", bl_ids)
        self.assertIn("ShaderNodeNormalMap", bl_ids)
        self.assertIn("ShaderNodeDisplacement", bl_ids)
        self.assertNotIn("ShaderNodeBump", bl_ids)
        self.assertNotIn("ShaderNodeMixRGB", bl_ids)  # No AO was in archive!

        disp_node = next(n for n in nodes if n.bl_idname == "ShaderNodeDisplacement")
        self.assertAlmostEqual(disp_node.inputs["Scale"].default_value, 0.08)
        self.assertAlmostEqual(disp_node.inputs["Midlevel"].default_value, 0.5)

        # Verify colour spaces
        img_by_name = {img["ssmat_channel"]: img for img in mock_bpy.data.images}
        self.assertEqual(img_by_name["baseColor"].colorspace_settings.name, "sRGB")
        for non_col in ("normal", "height", "roughness", "metallic"):
            self.assertEqual(img_by_name[non_col].colorspace_settings.name, "Non-Color")

        # Re-importing same package must reuse image datablocks cleanly (no duplicate images)
        res2 = build_blender_material(mock_bpy, parsed, options=BuildOptions(pack_images=True))
        self.assertEqual(len(mock_bpy.data.images), 5)
        self.assertEqual(len(mock_bpy.data.materials), 2)
        self.assertEqual(res2.image_names["baseColor"], res1.image_names["baseColor"])


if __name__ == "__main__":
    unittest.main()
