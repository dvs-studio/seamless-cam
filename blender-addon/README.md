# Seamless Studio Material Importer (Blender Add-on)

Installable Blender 3.0–3.6+ add-on for importing Seamless Studio material packages from both `.ssmat` and `.zip` containers.

## Installation

1. Build or download `blender-addon/dist/seamless_studio_importer.zip`.
2. In Blender, open `Edit -> Preferences -> Add-ons -> Install...`.
3. Choose `seamless_studio_importer.zip` and enable **Material: Seamless Studio Material Importer**.

## Entry Points

- `File -> Import -> Seamless Studio Material (.ssmat / .zip)` (supports multi-select batch import)
- 3D Viewport / Shader Editor sidebar (`N`) -> **Seamless Studio** tab (package inspection, preview thumbnail or neutral fallback icon, channel review/reassignment, import mode & batch results)

## Supported Package Formats

- **Canonical (`manifest.json`)**: supports `.ssmat` and `.zip` identically (`format == "seamless-studio-material"`, major version `1`).
- **Legacy Android ZIP**: detects root-level `Albedo.*`, `Normal.png`, `Displacement.png` (mapped to semantic `height`), `Roughness.png`, `Metallic.png`, optional `material-settings.json`, `source_original.png`, `preview_tiled_3x3.png` regardless of `.zip` or `.ssmat` extension.

## Verification

Run the Python archive & mock-Blender unit tests:

```bash
python3 -m unittest discover -s blender-addon/tests -v
```

Interactive Blender 3.6 GUI import testing requires a Blender 3.0–3.6 installation (see root `README.md` / `ANDROID_COMPATIBILITY.md` for release gate status).
