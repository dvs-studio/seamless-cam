"""Blender Principled BSDF material and image datablock builder."""

from __future__ import annotations

import os
from dataclasses import dataclass, field
from pathlib import Path
from typing import Any, Dict, List, Optional

from .archive_reader import (
    CHANNEL_DEFAULT_COLOR_SPACE,
    ParsedMaterialPackage,
    extract_validated_entries,
)
from .image_titan_adapter import detect_image_titan, try_create_image_titan_texture_node


@dataclass
class BuildOptions:
    import_mode: str = "NEW_MATERIAL"  # NEW_MATERIAL | UPDATE_ACTIVE | MAPS_ONLY
    height_mode: str = "DISPLACEMENT"  # DISPLACEMENT | BUMP
    pack_images: bool = True
    invert_normal_green: bool = False
    use_image_titan: bool = False
    use_tiled_mapping: bool = True
    channel_overrides: Dict[str, str] = field(default_factory=dict)  # channel -> archive_path (or "" to unbind)


@dataclass
class ImportBuildResult:
    status: str  # "IMPORTED" | "WARNINGS" | "FAILED"
    material_name: str
    assigned_channels: Dict[str, str]
    image_names: Dict[str, str]
    warnings: List[str] = field(default_factory=list)
    used_image_titan: bool = False


def resolve_effective_channels(
    pkg: ParsedMaterialPackage,
    overrides: Optional[Dict[str, str]] = None,
) -> Dict[str, str]:
    """Resolve effective semantic channel -> archive_path mapping with manual overrides taking priority."""
    effective: Dict[str, str] = {ch: entry.archive_path for ch, entry in pkg.maps.items()}
    if not overrides:
        return effective
    valid_entries = set(pkg.all_entries)
    for ch, target_path in overrides.items():
        if not target_path:
            effective.pop(ch, None)
        elif target_path in valid_entries:
            effective[ch] = target_path
    return effective


def _get_cache_dir(bpy_module: Any) -> Path:
    utils = getattr(bpy_module, "utils", None)
    if utils is not None and hasattr(utils, "user_resource"):
        base = utils.user_resource("DATAFILES", path="seamless_studio_importer_cache", create=True)
        if base:
            return Path(base)
    fallback = Path(os.path.expanduser("~")) / ".cache" / "seamless_studio_importer"
    fallback.mkdir(parents=True, exist_ok=True)
    return fallback


def _get_or_load_image_datablock(
    bpy_module: Any,
    disk_path: Path,
    datablock_hint: str,
    sha256_hex: str,
    color_space: str,
    pack_image: bool,
) -> Any:
    """Reuse an existing bpy.data.images datablock ONLY if content SHA-256 matches; avoid collisions."""
    images = bpy_module.data.images
    for existing in images:
        if existing.get("ssmat_sha256") == sha256_hex:
            try:
                existing.colorspace_settings.name = color_space
            except Exception:
                pass
            return existing

    # Avoid clobbering unrelated datablocks sharing the same base name
    candidate_name = datablock_hint
    if candidate_name in images:
        candidate_name = f"{datablock_hint}_{sha256_hex[:8]}"

    loaded = images.load(str(disk_path), check_existing=False)
    loaded.name = candidate_name
    loaded["ssmat_sha256"] = sha256_hex
    try:
        loaded.colorspace_settings.name = color_space
    except Exception:
        pass

    if pack_image:
        try:
            loaded.pack()
        except Exception:
            pass
    return loaded


def _first_socket(node: Any, *names: str) -> Optional[Any]:
    for name in names:
        sock = node.inputs.get(name)
        if sock is not None:
            return sock
    return None


def _build_normal_invert_green_nodes(nodes: Any, links: Any, base_x: float, base_y: float) -> tuple[Any, Any]:
    """Insert an explicit G-channel invert (1 - G) node chain for DirectX <-> OpenGL conversion."""
    try:
        sep = nodes.new("ShaderNodeSeparateColor")
        comb = nodes.new("ShaderNodeCombineColor")
    except Exception:
        sep = nodes.new("ShaderNodeSeparateRGB")
        comb = nodes.new("ShaderNodeCombineRGB")
    inv = nodes.new("ShaderNodeMath")
    inv.operation = "SUBTRACT"
    inv.inputs[0].default_value = 1.0

    sep.location = (base_x, base_y)
    inv.location = (base_x + 170, base_y - 40)
    comb.location = (base_x + 340, base_y)

    links.new(sep.outputs[0], comb.inputs[0])
    links.new(sep.outputs[1], inv.inputs[1])
    links.new(inv.outputs[0], comb.inputs[1])
    links.new(sep.outputs[2], comb.inputs[2])
    return sep.inputs[0], comb.outputs[0]


def build_blender_material(
    bpy_module: Any,
    pkg: ParsedMaterialPackage,
    options: Optional[BuildOptions] = None,
    active_material: Optional[Any] = None,
) -> ImportBuildResult:
    """Create or update a Blender Principled BSDF material (or maps-only datablocks) from a parsed package."""
    opts = options or BuildOptions()
    warnings = list(pkg.warnings)
    effective_channels = resolve_effective_channels(pkg, opts.channel_overrides)
    if not effective_channels:
        return ImportBuildResult(
            status="FAILED",
            material_name=pkg.material_name,
            assigned_channels={},
            image_names={},
            warnings=warnings + ["No texture channels selected for import."],
        )

    cache_dir = _get_cache_dir(bpy_module)
    extracted = extract_validated_entries(
        pkg.archive_file,
        sorted(set(effective_channels.values())),
        cache_dir,
    )

    loaded_images: Dict[str, Any] = {}
    image_names: Dict[str, str] = {}
    safe_mat_prefix = "".join(c if c.isalnum() or c in "._-" else "_" for c in pkg.material_name) or "SeamlessMaterial"

    for channel, rel_path in effective_channels.items():
        disk_path = extracted[rel_path]
        parsed_meta = pkg.maps.get(channel)
        color_space = parsed_meta.color_space if parsed_meta else CHANNEL_DEFAULT_COLOR_SPACE.get(channel, "Non-Color")
        sha_hex = parsed_meta.sha256 if parsed_meta else disk_path.name.split("_", 1)[0]
        if channel == "baseColor" and color_space.lower() not in ("srgb",):
            color_space = "sRGB"
        elif channel in ("normal", "height", "roughness", "metallic", "ao", "bump"):
            color_space = "Non-Color"

        hint = f"{safe_mat_prefix}_{channel}"
        img_db = _get_or_load_image_datablock(
            bpy_module=bpy_module,
            disk_path=disk_path,
            datablock_hint=hint,
            sha256_hex=sha_hex,
            color_space=color_space,
            pack_image=opts.pack_images,
        )
        img_db["ssmat_source_entry"] = rel_path
        img_db["ssmat_channel"] = channel
        loaded_images[channel] = img_db
        image_names[channel] = img_db.name

    if opts.import_mode == "MAPS_ONLY":
        status = "WARNINGS" if warnings else "IMPORTED"
        return ImportBuildResult(
            status=status,
            material_name=pkg.material_name,
            assigned_channels=effective_channels,
            image_names=image_names,
            warnings=warnings,
        )

    # Select target Material
    if opts.import_mode == "UPDATE_ACTIVE" and active_material is not None:
        mat = active_material
    else:
        mat = bpy_module.data.materials.new(name=pkg.material_name)

    mat.use_nodes = True
    nt = mat.node_tree
    nodes = nt.nodes
    links = nt.links
    nodes.clear()

    # Record provenance metadata (never persist temporary local cache paths)
    mat["ssmat_format"] = "seamless-studio-material"
    mat["ssmat_layout"] = pkg.layout_kind
    mat["ssmat_format_version"] = pkg.format_version
    mat["ssmat_fingerprint"] = pkg.package_fingerprint
    mat["ssmat_normal_convention"] = pkg.normal_convention
    mat["ssmat_height_scale"] = float(pkg.height_scale)
    mat["ssmat_height_midpoint"] = float(pkg.height_midpoint)
    for ch, rel_path in effective_channels.items():
        mat[f"ssmat_map_{ch}"] = rel_path

    titan_status = detect_image_titan(bpy_module) if opts.use_image_titan else None
    used_titan = bool(titan_status and titan_status.available)
    if opts.use_image_titan and titan_status and not titan_status.available:
        warnings.append(titan_status.notice)

    out_node = nodes.new("ShaderNodeOutputMaterial")
    out_node.location = (620, 0)

    bsdf = nodes.new("ShaderNodeBsdfPrincipled")
    bsdf.location = (280, 0)
    links.new(bsdf.outputs["BSDF"], out_node.inputs["Surface"])

    # UV coordinates + optional Mapping node
    tex_coord = nodes.new("ShaderNodeTexCoord")
    tex_coord.location = (-860, 0)
    uv_source_socket = tex_coord.outputs["UV"]
    if opts.use_tiled_mapping:
        mapping = nodes.new("ShaderNodeMapping")
        mapping.location = (-660, 0)
        links.new(tex_coord.outputs["UV"], mapping.inputs["Vector"])
        uv_source_socket = mapping.outputs["Vector"]

    def make_tex_node(channel: str, y_pos: float) -> Any:
        img = loaded_images[channel]
        if used_titan:
            titan_node = try_create_image_titan_texture_node(nt, img, channel, (-380, y_pos))
            if titan_node is not None:
                vec_in = _first_socket(titan_node, "Vector", "UV")
                if vec_in is not None:
                    links.new(uv_source_socket, vec_in)
                return titan_node
        tex = nodes.new("ShaderNodeTexImage")
        tex.location = (-380, y_pos)
        tex.image = img
        tex.label = channel
        links.new(uv_source_socket, tex.inputs["Vector"])
        return tex

    def out_color_socket(tex_node: Any) -> Any:
        return tex_node.outputs.get("Color") or tex_node.outputs[0]

    # Base Color (+ optional AO multiply ONLY if ao actually exists)
    if "baseColor" in loaded_images:
        base_tex = make_tex_node("baseColor", 340)
        base_socket = out_color_socket(base_tex)
        if "ao" in loaded_images:
            ao_tex = make_tex_node("ao", 180)
            mix_ao = nodes.new("ShaderNodeMixRGB")
            mix_ao.blend_type = "MULTIPLY"
            mix_ao.inputs["Fac"].default_value = 1.0
            mix_ao.location = (-40, 280)
            links.new(base_socket, mix_ao.inputs[1])
            links.new(out_color_socket(ao_tex), mix_ao.inputs[2])
            links.new(mix_ao.outputs[0], bsdf.inputs["Base Color"])
        else:
            links.new(base_socket, bsdf.inputs["Base Color"])
    elif "ao" in loaded_images:
        ao_tex = make_tex_node("ao", 240)
        links.new(out_color_socket(ao_tex), bsdf.inputs["Base Color"])

    if "metallic" in loaded_images:
        met_tex = make_tex_node("metallic", 60)
        links.new(out_color_socket(met_tex), bsdf.inputs["Metallic"])

    if "roughness" in loaded_images:
        rough_tex = make_tex_node("roughness", -180)
        links.new(out_color_socket(rough_tex), bsdf.inputs["Roughness"])

    if "emission" in loaded_images:
        emi_tex = make_tex_node("emission", -400)
        emi_input = _first_socket(bsdf, "Emission", "Emission Color")
        if emi_input is not None:
            links.new(out_color_socket(emi_tex), emi_input)

    # Normal chain (+ optional explicit green-channel inversion; optional bump only when present)
    normal_target_socket: Optional[Any] = None
    if "normal" in loaded_images:
        norm_tex = make_tex_node("normal", -620)
        normal_color = out_color_socket(norm_tex)
        if opts.invert_normal_green or pkg.normal_convention in ("directx", "-y"):
            if opts.invert_normal_green:
                in_sock, out_sock = _build_normal_invert_green_nodes(nodes, links, -160, -620)
                links.new(normal_color, in_sock)
                normal_color = out_sock
            else:
                warnings.append(
                    "Normal map declares DirectX (-Y) convention; green channel was NOT silently inverted. "
                    "Enable 'Convert DirectX -> OpenGL (-Y to +Y)' if needed."
                )

        norm_map = nodes.new("ShaderNodeNormalMap")
        norm_map.location = (60, -620)
        links.new(normal_color, norm_map.inputs["Color"])
        normal_target_socket = norm_map.outputs["Normal"]

    # Height / Displacement vs Bump routing
    if "height" in loaded_images:
        height_tex = make_tex_node("height", -880)
        if opts.height_mode == "BUMP":
            bump_node = nodes.new("ShaderNodeBump")
            bump_node.location = (180, -820)
            bump_node.inputs["Strength"].default_value = min(1.0, max(0.05, pkg.height_scale * 4.0))
            links.new(out_color_socket(height_tex), bump_node.inputs["Height"])
            if normal_target_socket is not None:
                links.new(normal_target_socket, bump_node.inputs["Normal"])
            normal_target_socket = bump_node.outputs["Normal"]
        else:
            disp_node = nodes.new("ShaderNodeDisplacement")
            disp_node.location = (320, -480)
            disp_node.inputs["Midlevel"].default_value = float(pkg.height_midpoint)
            disp_node.inputs["Scale"].default_value = float(pkg.height_scale)
            links.new(out_color_socket(height_tex), disp_node.inputs["Height"])
            links.new(disp_node.outputs["Displacement"], out_node.inputs["Displacement"])
            try:
                mat.cycles.displacement_method = "DISPLACEMENT"
            except Exception:
                pass
    elif "bump" in loaded_images:
        bump_tex = make_tex_node("bump", -880)
        bump_node = nodes.new("ShaderNodeBump")
        bump_node.location = (180, -820)
        links.new(out_color_socket(bump_tex), bump_node.inputs["Height"])
        if normal_target_socket is not None:
            links.new(normal_target_socket, bump_node.inputs["Normal"])
        normal_target_socket = bump_node.outputs["Normal"]

    if normal_target_socket is not None:
        links.new(normal_target_socket, bsdf.inputs["Normal"])

    status = "WARNINGS" if warnings else "IMPORTED"
    return ImportBuildResult(
        status=status,
        material_name=mat.name,
        assigned_channels=effective_channels,
        image_names=image_names,
        warnings=warnings,
        used_image_titan=used_titan,
    )
