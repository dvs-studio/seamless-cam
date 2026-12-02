"""Optional integration adapter for the Image Titan Blender add-on.

Detects Image Titan's three established node classes dynamically at runtime without
introducing a hard dependency or fabricating custom node classes.
"""

from __future__ import annotations

from dataclasses import dataclass
from typing import Any, List, Optional


ESTABLISHED_IMAGE_TITAN_NODES = (
    "Image Titan Image",
    "MixRGB-Titan",
    "Image Titan Environment",
)


@dataclass(frozen=True)
class ImageTitanStatus:
    available: bool
    detected_nodes: List[str]
    notice: str


def detect_image_titan(bpy_module: Any) -> ImageTitanStatus:
    """Inspect Blender's registered node classes to verify whether Image Titan is installed."""
    if bpy_module is None:
        return ImageTitanStatus(False, [], "Blender runtime unavailable; using standard nodes.")

    types_ns = getattr(bpy_module, "types", None)
    detected: List[str] = []
    if types_ns is not None:
        for node_name in ESTABLISHED_IMAGE_TITAN_NODES:
            # Blender registers bl_idname or class lookup; inspect both safe identifiers
            sanitized = node_name.replace(" ", "_").replace("-", "_")
            if hasattr(types_ns, node_name) or hasattr(types_ns, sanitized):
                detected.append(node_name)

    # Also scan ShaderNode subclasses when available
    node_cls = getattr(types_ns, "ShaderNode", None) if types_ns is not None else None
    if node_cls is not None and hasattr(node_cls, "__subclasses__"):
        stack = list(node_cls.__subclasses__())
        seen = set()
        while stack:
            sub = stack.pop()
            if sub in seen:
                continue
            seen.add(sub)
            bl_id = getattr(sub, "bl_idname", "")
            bl_label = getattr(sub, "bl_label", "")
            for target in ESTABLISHED_IMAGE_TITAN_NODES:
                if target in (bl_id, bl_label) and target not in detected:
                    detected.append(target)
            stack.extend(sub.__subclasses__())

    if detected:
        return ImageTitanStatus(
            available=True,
            detected_nodes=detected,
            notice=f"Image Titan nodes detected: {', '.join(detected)}.",
        )
    return ImageTitanStatus(
        available=False,
        detected_nodes=[],
        notice="Image Titan add-on not installed; building standard Blender Principled BSDF nodes.",
    )


def try_create_image_titan_texture_node(
    node_tree: Any,
    bl_image: Any,
    channel: str,
    location: tuple[float, float],
) -> Optional[Any]:
    """Instantiate an Image Titan Image node when supported by the active ShaderNodeTree."""
    try:
        node = node_tree.nodes.new("Image Titan Image")
    except Exception:
        return None

    node.location = location
    node.label = f"Titan {channel}"
    if hasattr(node, "image"):
        try:
            node.image = bl_image
        except Exception:
            pass
    return node
