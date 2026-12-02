"""Seamless Studio Material Package Importer (.ssmat / .zip) for Blender 3.0–3.6+."""

bl_info = {
    "name": "Seamless Studio Material Importer",
    "author": "Seamless Texture Studio",
    "version": (1, 0, 0),
    "blender": (3, 0, 0),
    "location": "File > Import > Seamless Studio Material (.ssmat / .zip) & Sidebar > Seamless Studio",
    "description": "Import Seamless Studio .ssmat and .zip PBR material packages (canonical manifest + legacy Android ZIPs).",
    "warning": "",
    "category": "Material",
}

from pathlib import Path
from typing import Dict, List, Optional

try:
    import bpy
    import bpy.utils.previews
    from bpy.props import (
        BoolProperty,
        CollectionProperty,
        EnumProperty,
        IntProperty,
        PointerProperty,
        StringProperty,
    )
    from bpy.types import Operator, OperatorFileListElement, Panel, PropertyGroup
    _HAS_BPY = True
except ImportError:
    bpy = None  # type: ignore[assignment]
    _HAS_BPY = False

from .archive_reader import (
    PackageValidationError,
    ParsedMaterialPackage,
    SEMANTIC_CHANNELS,
    inspect_package,
)
from .image_titan_adapter import detect_image_titan
from .material_builder import BuildOptions, build_blender_material, _get_cache_dir
from .preview_helper import extract_ui_thumbnail_png, resolve_preview_summary


_PREVIEW_COLLECTIONS: Dict[str, object] = {}
_INSPECTED_CACHE: Dict[str, ParsedMaterialPackage] = {}


if _HAS_BPY:
    def _get_preview_collection() -> bpy.utils.previews.ImagePreviewCollection:
        pcoll = _PREVIEW_COLLECTIONS.get("main")
        if pcoll is None:
            pcoll = bpy.utils.previews.new()
            _PREVIEW_COLLECTIONS["main"] = pcoll
        return pcoll  # type: ignore[return-value]


    class SeamlessStudioChannelAssignment(PropertyGroup):
        channel: StringProperty(name="Channel")
        archive_path: StringProperty(name="Archive Entry")
        dimensions: StringProperty(name="Dimensions")
        color_space: StringProperty(name="Color Space")


    class SeamlessStudioBatchReportItem(PropertyGroup):
        filename: StringProperty(name="File")
        status: StringProperty(name="Status")
        material_name: StringProperty(name="Material")
        summary: StringProperty(name="Summary")


    class SeamlessStudioImporterSettings(PropertyGroup):
        active_package_path: StringProperty(
            name="Package File",
            description="Selected .ssmat or .zip material package",
            subtype="FILE_PATH",
        )
        import_mode: EnumProperty(
            name="Import Target",
            items=[
                ("NEW_MATERIAL", "New Material", "Create a new Principled BSDF material"),
                ("UPDATE_ACTIVE", "Update Active Material", "Rebuild the active object's material node tree"),
                ("MAPS_ONLY", "Maps Only", "Load validated textures into bpy.data.images without building nodes"),
            ],
            default="NEW_MATERIAL",
        )
        height_mode: EnumProperty(
            name="Height Routing",
            items=[
                ("DISPLACEMENT", "Displacement", "Route height map through Material Output Displacement (scale & midlevel)"),
                ("BUMP", "Bump", "Route height map through a Bump node into Principled BSDF Normal"),
            ],
            default="DISPLACEMENT",
        )
        pack_images: BoolProperty(
            name="Pack Images Into .blend",
            description="Embed imported maps inside the Blender file so moving the source package does not break links",
            default=True,
        )
        invert_normal_green: BoolProperty(
            name="Convert DirectX -> OpenGL (-Y to +Y)",
            description="Explicitly invert the Normal green channel instead of keeping raw green orientation",
            default=False,
        )
        use_image_titan: BoolProperty(
            name="Prefer Image Titan Nodes",
            description="Use Image Titan texture nodes when the Image Titan add-on is detected; falls back cleanly otherwise",
            default=False,
        )
        use_tiled_mapping: BoolProperty(
            name="Add UV Mapping Node",
            description="Insert TexCoord + Mapping nodes for easy viewport tiling",
            default=True,
        )

        inspected_material_name: StringProperty(name="Material Name")
        inspected_layout: StringProperty(name="Layout")
        inspected_normal_convention: StringProperty(name="Normal Convention")
        inspected_thumb_key: StringProperty(name="Preview Key")
        inspected_thumb_is_fallback: BoolProperty(name="Fallback Icon", default=True)
        inspected_tiled_info: StringProperty(name="Tiled Preview Info")
        inspected_warnings: StringProperty(name="Warnings")
        inspected_error: StringProperty(name="Error")
        channel_assignments: CollectionProperty(type=SeamlessStudioChannelAssignment)
        batch_reports: CollectionProperty(type=SeamlessStudioBatchReportItem)
        active_report_index: IntProperty(default=0)


    def _populate_inspection(context: bpy.types.Context, archive_path: str) -> Optional[ParsedMaterialPackage]:
        settings = context.scene.seamless_studio_importer
        settings.active_package_path = archive_path
        settings.channel_assignments.clear()
        settings.inspected_warnings = ""
        settings.inspected_error = ""
        settings.inspected_material_name = ""
        settings.inspected_layout = ""
        settings.inspected_normal_convention = ""
        settings.inspected_tiled_info = ""

        try:
            pkg = inspect_package(archive_path)
        except PackageValidationError as exc:
            settings.inspected_error = str(exc)
            return None
        except Exception as exc:
            settings.inspected_error = f"Unexpected read failure: {exc}"
            return None

        _INSPECTED_CACHE[archive_path] = pkg
        settings.inspected_material_name = pkg.material_name
        settings.inspected_layout = f"{pkg.layout_kind} (v{pkg.format_version})"
        settings.inspected_normal_convention = pkg.normal_convention
        settings.inspected_warnings = " | ".join(pkg.warnings)

        for ch in SEMANTIC_CHANNELS:
            item = settings.channel_assignments.add()
            item.channel = ch
            entry = pkg.maps.get(ch)
            if entry is not None:
                item.archive_path = entry.archive_path
                item.dimensions = f"{entry.width}x{entry.height}"
                item.color_space = entry.color_space
            else:
                item.archive_path = ""
                item.dimensions = "-"
                item.color_space = "-"

        summary = resolve_preview_summary(pkg)
        if summary["has_tiled_preview"]:
            tw, th = summary["tiled_preview_dimensions"]  # type: ignore[misc]
            settings.inspected_tiled_info = f"3x3 Tiled Preview ({tw}x{th})"

        try:
            cache_dir = _get_cache_dir(bpy)
            png_path, is_fallback = extract_ui_thumbnail_png(pkg, cache_dir / "previews")
            pcoll = _get_preview_collection()
            key = f"thumb_{pkg.package_fingerprint}_{'fb' if is_fallback else 'real'}"
            if key not in pcoll:
                pcoll.load(key, str(png_path), "IMAGE")
            settings.inspected_thumb_key = key
            settings.inspected_thumb_is_fallback = is_fallback
        except Exception:
            settings.inspected_thumb_key = ""
            settings.inspected_thumb_is_fallback = True

        return pkg


    class SEAMLESS_STUDIO_OT_inspect_package(Operator):
        """Inspect a Seamless Studio .ssmat or .zip package before creating shader nodes"""

        bl_idname = "seamless_studio.inspect_package"
        bl_label = "Inspect Material Package"
        bl_options = {"REGISTER"}

        filepath: StringProperty(subtype="FILE_PATH")
        filter_glob: StringProperty(default="*.ssmat;*.zip", options={"HIDDEN"})

        def invoke(self, context, event):
            context.window_manager.fileselect_add(self)
            return {"RUNNING_MODAL"}

        def execute(self, context):
            pkg = _populate_inspection(context, self.filepath)
            if pkg is None:
                self.report({"ERROR"}, context.scene.seamless_studio_importer.inspected_error or "Invalid package")
                return {"CANCELLED"}
            self.report({"INFO"}, f"Inspected {pkg.material_name} ({len(pkg.maps)} maps)")
            return {"FINISHED"}


    class SEAMLESS_STUDIO_OT_apply_inspected(Operator):
        """Import the currently inspected package using the reviewed channel assignments"""

        bl_idname = "seamless_studio.apply_inspected_package"
        bl_label = "Import Reviewed Package"
        bl_options = {"REGISTER", "UNDO"}

        def execute(self, context):
            settings = context.scene.seamless_studio_importer
            path = settings.active_package_path
            if not path:
                self.report({"ERROR"}, "Select and inspect a .ssmat or .zip package first.")
                return {"CANCELLED"}

            pkg = _INSPECTED_CACHE.get(path) or _populate_inspection(context, path)
            if pkg is None:
                self.report({"ERROR"}, settings.inspected_error or "Could not parse package.")
                return {"CANCELLED"}

            overrides = {
                item.channel: item.archive_path.strip()
                for item in settings.channel_assignments
            }
            options = BuildOptions(
                import_mode=settings.import_mode,
                height_mode=settings.height_mode,
                pack_images=settings.pack_images,
                invert_normal_green=settings.invert_normal_green,
                use_image_titan=settings.use_image_titan,
                use_tiled_mapping=settings.use_tiled_mapping,
                channel_overrides=overrides,
            )
            active_obj = context.active_object
            active_mat = active_obj.active_material if active_obj else None
            result = build_blender_material(bpy, pkg, options=options, active_material=active_mat)

            if result.status == "IMPORTED" and settings.import_mode == "NEW_MATERIAL" and active_obj and hasattr(active_obj.data, "materials"):
                mat = bpy.data.materials.get(result.material_name)
                if mat is not None:
                    active_obj.active_material = mat

            settings.batch_reports.clear()
            rep = settings.batch_reports.add()
            rep.filename = Path(path).name
            rep.status = result.status
            rep.material_name = result.material_name
            rep.summary = " | ".join(result.warnings) if result.warnings else f"{len(result.assigned_channels)} maps linked"

            if result.status == "FAILED":
                self.report({"ERROR"}, rep.summary)
                return {"CANCELLED"}
            self.report({"INFO"}, f"{result.material_name}: {result.status}")
            return {"FINISHED"}


    class SEAMLESS_STUDIO_OT_import_packages(Operator):
        """Import one or more Seamless Studio (.ssmat / .zip) material packages"""

        bl_idname = "seamless_studio.import_material_packages"
        bl_label = "Seamless Studio Material (.ssmat / .zip)"
        bl_options = {"REGISTER", "UNDO"}

        filepath: StringProperty(subtype="FILE_PATH")
        directory: StringProperty(subtype="DIR_PATH")
        files: CollectionProperty(type=OperatorFileListElement)
        filter_glob: StringProperty(default="*.ssmat;*.zip", options={"HIDDEN"})

        import_mode: EnumProperty(
            name="Import Target",
            items=[
                ("NEW_MATERIAL", "New Material", "Create a new Principled BSDF material"),
                ("UPDATE_ACTIVE", "Update Active Material", "Update active object's material"),
                ("MAPS_ONLY", "Maps Only", "Load image datablocks only"),
            ],
            default="NEW_MATERIAL",
        )
        height_mode: EnumProperty(
            name="Height Routing",
            items=[
                ("DISPLACEMENT", "Displacement", "ShaderNodeDisplacement to Material Output"),
                ("BUMP", "Bump", "ShaderNodeBump into Principled BSDF Normal"),
            ],
            default="DISPLACEMENT",
        )
        pack_images: BoolProperty(name="Pack Images Into .blend", default=True)
        invert_normal_green: BoolProperty(name="Convert DirectX -> OpenGL (-Y to +Y)", default=False)
        use_image_titan: BoolProperty(name="Prefer Image Titan Nodes", default=False)

        def invoke(self, context, event):
            context.window_manager.fileselect_add(self)
            return {"RUNNING_MODAL"}

        def execute(self, context):
            settings = context.scene.seamless_studio_importer
            targets: List[Path] = []
            if self.files:
                base_dir = Path(self.directory)
                for f in self.files:
                    if f.name:
                        targets.append(base_dir / f.name)
            elif self.filepath:
                targets.append(Path(self.filepath))

            if not targets:
                self.report({"ERROR"}, "No .ssmat or .zip packages selected.")
                return {"CANCELLED"}

            settings.batch_reports.clear()
            imported_count = 0
            warn_count = 0
            fail_count = 0
            last_valid_path: Optional[str] = None
            active_obj = context.active_object
            active_mat = active_obj.active_material if active_obj else None

            for pkg_path in targets:
                rep = settings.batch_reports.add()
                rep.filename = pkg_path.name
                try:
                    pkg = inspect_package(pkg_path)
                    options = BuildOptions(
                        import_mode=self.import_mode,
                        height_mode=self.height_mode,
                        pack_images=self.pack_images,
                        invert_normal_green=self.invert_normal_green,
                        use_image_titan=self.use_image_titan,
                        use_tiled_mapping=settings.use_tiled_mapping,
                    )
                    res = build_blender_material(bpy, pkg, options=options, active_material=active_mat)
                    rep.status = res.status
                    rep.material_name = res.material_name
                    rep.summary = " | ".join(res.warnings) if res.warnings else f"{len(res.assigned_channels)} maps linked"
                    last_valid_path = str(pkg_path)
                    if res.status == "WARNINGS":
                        warn_count += 1
                    elif res.status == "IMPORTED":
                        imported_count += 1
                    else:
                        fail_count += 1

                    if (
                        len(targets) == 1
                        and res.status != "FAILED"
                        and self.import_mode == "NEW_MATERIAL"
                        and active_obj is not None
                        and hasattr(active_obj.data, "materials")
                    ):
                        mat = bpy.data.materials.get(res.material_name)
                        if mat is not None:
                            active_obj.active_material = mat
                except PackageValidationError as exc:
                    fail_count += 1
                    rep.status = "FAILED"
                    rep.material_name = pkg_path.stem
                    rep.summary = str(exc)
                except Exception as exc:
                    fail_count += 1
                    rep.status = "FAILED"
                    rep.material_name = pkg_path.stem
                    rep.summary = f"Unexpected failure: {exc}"

            if last_valid_path:
                _populate_inspection(context, last_valid_path)

            msg = f"Batch import complete: {imported_count} imported, {warn_count} warnings, {fail_count} failed."
            self.report({"WARNING"} if fail_count or warn_count else {"INFO"}, msg)
            return {"FINISHED"}


    def _draw_package_panel(layout: bpy.types.UILayout, context: bpy.types.Context) -> None:
        settings = context.scene.seamless_studio_importer

        row = layout.row(align=True)
        row.operator(SEAMLESS_STUDIO_OT_import_packages.bl_idname, text="Batch Import (.ssmat / .zip)", icon="IMPORT")
        row.operator(SEAMLESS_STUDIO_OT_inspect_package.bl_idname, text="Inspect", icon="FILEBROWSER")

        box = layout.box()
        box.label(text="Import Settings", icon="PREFERENCES")
        box.prop(settings, "import_mode")
        box.prop(settings, "height_mode")
        box.prop(settings, "pack_images")
        box.prop(settings, "invert_normal_green")
        box.prop(settings, "use_tiled_mapping")

        titan = detect_image_titan(bpy)
        sub = box.row()
        sub.enabled = titan.available
        sub.prop(settings, "use_image_titan")
        if not titan.available:
            box.label(text="Image Titan absent: standard Principled BSDF active", icon="INFO")

        if settings.inspected_error:
            err_box = layout.box()
            err_box.label(text=settings.inspected_error, icon="ERROR")

        if settings.inspected_material_name:
            prev_box = layout.box()
            prev_box.label(text=f"Package: {settings.inspected_material_name}", icon="MATERIAL")
            prev_box.label(text=f"Layout: {settings.inspected_layout} | Normal: {settings.inspected_normal_convention}")

            pcoll = _get_preview_collection()
            if settings.inspected_thumb_key and settings.inspected_thumb_key in pcoll:
                prev_box.template_icon(icon_value=pcoll[settings.inspected_thumb_key].icon_id, scale=5.0)
                prev_box.label(
                    text="Fallback neutral sphere preview" if settings.inspected_thumb_is_fallback else "Embedded 360° sphere thumbnail",
                    icon="SPHERE",
                )
            if settings.inspected_tiled_info:
                prev_box.label(text=settings.inspected_tiled_info, icon="TEXTURE")
            if settings.inspected_warnings:
                prev_box.label(text=settings.inspected_warnings[:140], icon="ERROR")

            prev_box.label(text="Semantic Channel Review (editable paths):")
            for item in settings.channel_assignments:
                crow = prev_box.row(align=True)
                crow.label(text=f"{item.channel}:")
                crow.prop(item, "archive_path", text="")
                crow.label(text=f"{item.dimensions} ({item.color_space})")

            prev_box.operator(SEAMLESS_STUDIO_OT_apply_inspected.bl_idname, icon="NODE_MATERIAL")

        if settings.batch_reports:
            rep_box = layout.box()
            rep_box.label(text="Recent Import Results", icon="LINENUMBERS_ON")
            for rep in settings.batch_reports:
                icon = "CHECKMARK" if rep.status == "IMPORTED" else ("ERROR" if rep.status == "WARNINGS" else "CANCEL")
                rep_box.label(text=f"[{rep.status}] {rep.filename}: {rep.summary[:80]}", icon=icon)


    class SEAMLESS_STUDIO_PT_view3d_panel(Panel):
        bl_label = "Seamless Studio Importer"
        bl_idname = "SEAMLESS_STUDIO_PT_view3d_panel"
        bl_space_type = "VIEW_3D"
        bl_region_type = "UI"
        bl_category = "Seamless Studio"

        def draw(self, context):
            _draw_package_panel(self.layout, context)


    class SEAMLESS_STUDIO_PT_shader_panel(Panel):
        bl_label = "Seamless Studio Importer"
        bl_idname = "SEAMLESS_STUDIO_PT_shader_panel"
        bl_space_type = "NODE_EDITOR"
        bl_region_type = "UI"
        bl_category = "Seamless Studio"

        def draw(self, context):
            _draw_package_panel(self.layout, context)


    def _menu_func_import(self, context):
        self.layout.operator(
            SEAMLESS_STUDIO_OT_import_packages.bl_idname,
            text="Seamless Studio Material (.ssmat / .zip)",
        )


    _CLASSES = (
        SeamlessStudioChannelAssignment,
        SeamlessStudioBatchReportItem,
        SeamlessStudioImporterSettings,
        SEAMLESS_STUDIO_OT_inspect_package,
        SEAMLESS_STUDIO_OT_apply_inspected,
        SEAMLESS_STUDIO_OT_import_packages,
        SEAMLESS_STUDIO_PT_view3d_panel,
        SEAMLESS_STUDIO_PT_shader_panel,
    )


def register():
    if not _HAS_BPY:
        raise RuntimeError("Blender bpy module is required to register Seamless Studio Importer.")
    for cls in _CLASSES:
        bpy.utils.register_class(cls)
    bpy.types.Scene.seamless_studio_importer = PointerProperty(type=SeamlessStudioImporterSettings)
    bpy.types.TOPBAR_MT_file_import.append(_menu_func_import)


def unregister():
    if not _HAS_BPY:
        return
    bpy.types.TOPBAR_MT_file_import.remove(_menu_func_import)
    if hasattr(bpy.types.Scene, "seamless_studio_importer"):
        del bpy.types.Scene.seamless_studio_importer
    for pcoll in _PREVIEW_COLLECTIONS.values():
        bpy.utils.previews.remove(pcoll)  # type: ignore[arg-type]
    _PREVIEW_COLLECTIONS.clear()
    _INSPECTED_CACHE.clear()
    for cls in reversed(_CLASSES):
        bpy.utils.unregister_class(cls)


if __name__ == "__main__":
    register()
