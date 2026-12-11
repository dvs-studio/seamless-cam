using System;
using System.Collections.Generic;
using System.Text.Json;

namespace SeamlessStudio.Pbr.Windows.Services;

public enum EditCanvasTool
{
    NavigateOrPins,
    Eraser,
    CloneStamp
}

public enum CloneSampleMode
{
    ActiveLayer,
    VisibleComposite
}

public readonly record struct PixelPoint(double X, double Y);

public sealed record EditBrushSettings(
    double Size = 32.0,
    double Hardness = 0.75,
    double Opacity = 1.0,
    bool WrapEdges = true,
    CloneSampleMode SampleMode = CloneSampleMode.ActiveLayer);

public sealed record LayerOperationResult(bool Ok, string Reason, int ModifiedPixels = 0);

public sealed class EditLayer
{
    public string Id { get; }
    public string Name { get; set; }
    public int Width { get; }
    public int Height { get; }
    public bool Visible { get; set; }
    public bool Locked { get; set; }
    public byte[] BgraPixels { get; }

    public EditLayer(string id, string name, int width, int height, byte[]? bgraPixels = null, bool visible = true, bool locked = false)
    {
        if (width <= 0 || height <= 0) throw new ArgumentOutOfRangeException(nameof(width));
        int expected = checked(width * height * 4);
        Id = string.IsNullOrWhiteSpace(id) ? Guid.NewGuid().ToString("N")[..8] : id;
        Name = string.IsNullOrWhiteSpace(name) ? "Layer" : name.Trim();
        Width = width;
        Height = height;
        Visible = visible;
        Locked = locked;
        if (bgraPixels is not null)
        {
            if (bgraPixels.Length != expected)
                throw new ArgumentException("Layer pixel buffer length does not match dimensions.", nameof(bgraPixels));
            BgraPixels = (byte[])bgraPixels.Clone();
        }
        else
        {
            BgraPixels = new byte[expected];
        }
    }

    public EditLayer Clone(string? overrideId = null, string? overrideName = null, bool unlockCopy = false)
    {
        return new EditLayer(
            overrideId ?? Id,
            overrideName ?? Name,
            Width,
            Height,
            BgraPixels,
            Visible,
            unlockCopy ? false : Locked);
    }
}

/// <summary>
/// Pure-C# BGRA32 raster layer stack, Layer Lock guards, Eraser, Clone Stamp, and premultiplied-alpha
/// compositing matching docs/EDIT_LAYER_TOOLS_SPEC.md.
/// </summary>
public sealed class EditLayerStack
{
    private readonly List<EditLayer> _layers = new();
    private int _nextId = 2;

    public int Width { get; }
    public int Height { get; }
    public string ActiveLayerId { get; private set; }
    public IReadOnlyList<EditLayer> Layers => _layers;

    private EditLayerStack(int width, int height, string activeLayerId, int nextId, IEnumerable<EditLayer> layers)
    {
        Width = width;
        Height = height;
        ActiveLayerId = activeLayerId;
        _nextId = nextId;
        _layers.AddRange(layers);
    }

    public static EditLayerStack Create(byte[] baseBgra, int width, int height, string baseName = "Base Texture")
    {
        var baseLayer = new EditLayer("layer-1", baseName, width, height, baseBgra, visible: true, locked: false);
        return new EditLayerStack(width, height, baseLayer.Id, 2, new[] { baseLayer });
    }

    public static EditLayerStack FromSerialized(int width, int height, string activeLayerId, int nextId, IEnumerable<EditLayer> layers)
    {
        var list = new List<EditLayer>(layers);
        if (list.Count == 0) throw new InvalidOperationException("At least one layer is required.");
        string active = list.Exists(l => l.Id == activeLayerId) ? activeLayerId : list[^1].Id;
        return new EditLayerStack(width, height, active, Math.Max(nextId, list.Count + 1), list);
    }

    public EditLayerStack Clone()
    {
        var cloned = new List<EditLayer>(_layers.Count);
        foreach (var l in _layers) cloned.Add(l.Clone());
        return new EditLayerStack(Width, Height, ActiveLayerId, _nextId, cloned);
    }

    public EditLayer? GetActiveLayer()
    {
        var found = _layers.Find(l => l.Id == ActiveLayerId);
        return found ?? (_layers.Count > 0 ? _layers[^1] : null);
    }

    public LayerOperationResult SelectLayer(string layerId)
    {
        if (!_layers.Exists(l => l.Id == layerId))
            return new LayerOperationResult(false, "Layer not found.");
        ActiveLayerId = layerId;
        return new LayerOperationResult(true, string.Empty);
    }

    public LayerOperationResult AddEmptyLayer(string? name = null)
    {
        string id = $"layer-{_nextId++}";
        string cleanName = string.IsNullOrWhiteSpace(name) ? $"Layer {_layers.Count + 1}" : name.Trim();
        var layer = new EditLayer(id, cleanName, Width, Height, null, visible: true, locked: false);
        int activeIdx = _layers.FindIndex(l => l.Id == ActiveLayerId);
        int insertIdx = activeIdx >= 0 ? activeIdx + 1 : _layers.Count;
        _layers.Insert(insertIdx, layer);
        ActiveLayerId = id;
        return new LayerOperationResult(true, string.Empty);
    }

    public LayerOperationResult AddRasterLayer(byte[] bgraPixels, string? name = null)
    {
        if (bgraPixels is null || bgraPixels.LongLength != (long)Width * Height * 4)
            return new LayerOperationResult(false, "Raster layer dimensions do not match the document.");
        string id = $"layer-{_nextId++}";
        string cleanName = string.IsNullOrWhiteSpace(name) ? $"Layer {_layers.Count + 1}" : name.Trim();
        var layer = new EditLayer(id, cleanName, Width, Height, bgraPixels, visible: true, locked: false);
        int activeIdx = _layers.FindIndex(l => l.Id == ActiveLayerId);
        int insertIdx = activeIdx >= 0 ? activeIdx + 1 : _layers.Count;
        _layers.Insert(insertIdx, layer);
        ActiveLayerId = id;
        return new LayerOperationResult(true, string.Empty);
    }

    public LayerOperationResult RenameLayer(string layerId, string newName)
    {
        int idx = _layers.FindIndex(l => l.Id == layerId);
        if (idx < 0) return new LayerOperationResult(false, "Layer not found.");
        if (_layers[idx].Locked) return new LayerOperationResult(false, "Layer is locked. Unlock before renaming.");
        string clean = (newName ?? string.Empty).Trim();
        if (clean.Length == 0) return new LayerOperationResult(false, "Layer name cannot be empty.");
        _layers[idx].Name = clean.Length > 64 ? clean[..64] : clean;
        return new LayerOperationResult(true, string.Empty);
    }

    public LayerOperationResult DuplicateLayer(string layerId)
    {
        int idx = _layers.FindIndex(l => l.Id == layerId);
        if (idx < 0) return new LayerOperationResult(false, "Layer not found.");
        var src = _layers[idx];
        string id = $"layer-{_nextId++}";
        var copy = src.Clone(overrideId: id, overrideName: src.Name + " Copy", unlockCopy: true);
        _layers.Insert(idx + 1, copy);
        ActiveLayerId = id;
        return new LayerOperationResult(true, string.Empty);
    }

    public LayerOperationResult DeleteLayer(string layerId)
    {
        if (_layers.Count <= 1)
            return new LayerOperationResult(false, "At least one layer must remain.");
        int idx = _layers.FindIndex(l => l.Id == layerId);
        if (idx < 0) return new LayerOperationResult(false, "Layer not found.");
        if (_layers[idx].Locked)
            return new LayerOperationResult(false, "Layer is locked. Unlock before deleting.");
        _layers.RemoveAt(idx);
        if (ActiveLayerId == layerId)
        {
            int nextIdx = Math.Min(idx, _layers.Count - 1);
            ActiveLayerId = _layers[nextIdx].Id;
        }
        return new LayerOperationResult(true, string.Empty);
    }

    public LayerOperationResult MoveLayer(string layerId, int delta)
    {
        int idx = _layers.FindIndex(l => l.Id == layerId);
        if (idx < 0) return new LayerOperationResult(false, "Layer not found.");
        if (_layers[idx].Locked)
            return new LayerOperationResult(false, "Layer is locked. Unlock before reordering.");
        int targetIdx = idx + (delta > 0 ? 1 : -1);
        if (targetIdx < 0 || targetIdx >= _layers.Count)
            return new LayerOperationResult(false, "Layer is already at stack boundary.");
        if (_layers[targetIdx].Locked)
            return new LayerOperationResult(false, "Target stack slot belongs to a locked layer.");
        (_layers[idx], _layers[targetIdx]) = (_layers[targetIdx], _layers[idx]);
        return new LayerOperationResult(true, string.Empty);
    }

    public LayerOperationResult ToggleVisibility(string layerId)
    {
        int idx = _layers.FindIndex(l => l.Id == layerId);
        if (idx < 0) return new LayerOperationResult(false, "Layer not found.");
        _layers[idx].Visible = !_layers[idx].Visible;
        return new LayerOperationResult(true, string.Empty);
    }

    public LayerOperationResult ToggleLock(string layerId)
    {
        int idx = _layers.FindIndex(l => l.Id == layerId);
        if (idx < 0) return new LayerOperationResult(false, "Layer not found.");
        _layers[idx].Locked = !_layers[idx].Locked;
        return new LayerOperationResult(true, string.Empty);
    }

    /// <summary>
    /// Composites all visible layers bottom-to-top using premultiplied-alpha Porter-Duff source-over.
    /// Hidden layers are excluded; locked layers are included if Visible == true.
    /// </summary>
    public byte[] FlattenVisible()
    {
        int total = Width * Height;
        var pb = new double[total];
        var pg = new double[total];
        var pr = new double[total];
        var pa = new double[total];

        foreach (var layer in _layers)
        {
            if (!layer.Visible || layer.Width != Width || layer.Height != Height) continue;
            byte[] d = layer.BgraPixels;
            for (int i = 0; i < total; i++)
            {
                int p = i * 4;
                double sa = d[p + 3] / 255.0;
                if (sa <= 0) continue;
                double invSa = 1.0 - sa;
                pb[i] = (d[p] / 255.0) * sa + pb[i] * invSa;
                pg[i] = (d[p + 1] / 255.0) * sa + pg[i] * invSa;
                pr[i] = (d[p + 2] / 255.0) * sa + pr[i] * invSa;
                pa[i] = sa + pa[i] * invSa;
            }
        }

        var output = new byte[total * 4];
        for (int i = 0; i < total; i++)
        {
            int p = i * 4;
            double a = Math.Clamp(pa[i], 0.0, 1.0);
            if (a <= 1e-5)
            {
                output[p] = output[p + 1] = output[p + 2] = output[p + 3] = 0;
            }
            else
            {
                output[p] = (byte)Math.Clamp(Math.Round((pb[i] / a) * 255.0), 0, 255);
                output[p + 1] = (byte)Math.Clamp(Math.Round((pg[i] / a) * 255.0), 0, 255);
                output[p + 2] = (byte)Math.Clamp(Math.Round((pr[i] / a) * 255.0), 0, 255);
                output[p + 3] = (byte)Math.Clamp(Math.Round(a * 255.0), 0, 255);
            }
        }
        return output;
    }

    public LayerOperationResult ApplyEraserStroke(string layerId, IReadOnlyList<PixelPoint> points, EditBrushSettings brush)
    {
        int idx = _layers.FindIndex(l => l.Id == layerId);
        if (idx < 0) return new LayerOperationResult(false, "Layer not found.");
        var layer = _layers[idx];
        if (layer.Locked) return new LayerOperationResult(false, "Layer is locked. Unlock before erasing.");

        var (mask, changed) = RasterizeStrokeMask(Width, Height, points, brush);
        byte[] d = layer.BgraPixels;
        foreach (int pixelIdx in changed)
        {
            double w = mask[pixelIdx];
            if (w <= 0) continue;
            int p = pixelIdx * 4;
            byte newAlpha = (byte)Math.Clamp(Math.Round(d[p + 3] * (1.0 - w)), 0, 255);
            d[p + 3] = newAlpha;
            if (newAlpha == 0)
            {
                d[p] = 0;
                d[p + 1] = 0;
                d[p + 2] = 0;
            }
        }
        return new LayerOperationResult(true, string.Empty, changed.Count);
    }

    public LayerOperationResult ApplyCloneStampStroke(string layerId, IReadOnlyList<PixelPoint> points, PixelPoint sourcePoint, EditBrushSettings brush)
    {
        int idx = _layers.FindIndex(l => l.Id == layerId);
        if (idx < 0) return new LayerOperationResult(false, "Layer not found.");
        var layer = _layers[idx];
        if (layer.Locked) return new LayerOperationResult(false, "Layer is locked. Unlock before cloning.");
        if (!double.IsFinite(sourcePoint.X) || !double.IsFinite(sourcePoint.Y))
            return new LayerOperationResult(false, "Pick a clone source point first.");
        if (points.Count == 0)
            return new LayerOperationResult(false, "Missing stroke points.");

        byte[] src = brush.SampleMode == CloneSampleMode.VisibleComposite
            ? FlattenVisible()
            : (byte[])layer.BgraPixels.Clone();

        double offsetX = sourcePoint.X - points[0].X;
        double offsetY = sourcePoint.Y - points[0].Y;
        var (mask, changed) = RasterizeStrokeMask(Width, Height, points, brush);
        byte[] dst = layer.BgraPixels;

        foreach (int pixelIdx in changed)
        {
            double w = mask[pixelIdx];
            if (w <= 0) continue;
            int dx = pixelIdx % Width;
            int dy = pixelIdx / Width;
            int sx = (int)Math.Round(dx + offsetX);
            int sy = (int)Math.Round(dy + offsetY);
            if (brush.WrapEdges)
            {
                sx = WrapIndex(sx, Width);
                sy = WrapIndex(sy, Height);
            }
            else if (sx < 0 || sx >= Width || sy < 0 || sy >= Height)
            {
                continue;
            }

            int sp = (sy * Width + sx) * 4;
            int dp = pixelIdx * 4;
            double srcA = (src[sp + 3] / 255.0) * w;
            if (srcA <= 1e-5) continue;
            double dstA = dst[dp + 3] / 255.0;
            double outA = Math.Clamp(srcA + dstA * (1.0 - srcA), 0.0, 1.0);
            if (outA <= 1e-5)
            {
                dst[dp] = dst[dp + 1] = dst[dp + 2] = dst[dp + 3] = 0;
            }
            else
            {
                double invSrcA = 1.0 - srcA;
                dst[dp] = (byte)Math.Clamp(Math.Round((src[sp] * srcA + dst[dp] * dstA * invSrcA) / outA), 0, 255);
                dst[dp + 1] = (byte)Math.Clamp(Math.Round((src[sp + 1] * srcA + dst[dp + 1] * dstA * invSrcA) / outA), 0, 255);
                dst[dp + 2] = (byte)Math.Clamp(Math.Round((src[sp + 2] * srcA + dst[dp + 2] * dstA * invSrcA) / outA), 0, 255);
                dst[dp + 3] = (byte)Math.Clamp(Math.Round(outA * 255.0), 0, 255);
            }
        }
        return new LayerOperationResult(true, string.Empty, changed.Count);
    }

    public int NextId => _nextId;

    private static int WrapIndex(int idx, int size)
    {
        int m = idx % size;
        return m < 0 ? m + size : m;
    }

    private static double BrushFalloff(double distNorm, double hardness)
    {
        if (distNorm >= 1.0) return 0.0;
        double h = Math.Clamp(hardness, 0.0, 1.0);
        if (h >= 0.999 || distNorm <= h) return 1.0;
        double t = Math.Clamp((distNorm - h) / Math.Max(1e-4, 1.0 - h), 0.0, 1.0);
        return 1.0 - t * t * (3.0 - 2.0 * t);
    }

    private static (double[] mask, List<int> changed) RasterizeStrokeMask(int w, int h, IReadOnlyList<PixelPoint> points, EditBrushSettings brush)
    {
        double size = Math.Clamp(brush.Size, 1.0, 512.0);
        double radius = Math.Max(0.5, size * 0.5);
        double hardness = Math.Clamp(brush.Hardness, 0.0, 1.0);
        double opacity = Math.Clamp(brush.Opacity, 0.0, 1.0);
        var mask = new double[w * h];
        var changed = new List<int>();
        if (points.Count == 0 || opacity <= 0) return (mask, changed);

        int rCeil = (int)Math.Ceiling(radius);
        double rSq = radius * radius;
        var touched = new bool[w * h];

        void StampDab(double cx, double cy)
        {
            int minX = (int)Math.Floor(cx - rCeil);
            int maxX = (int)Math.Ceiling(cx + rCeil);
            int minY = (int)Math.Floor(cy - rCeil);
            int maxY = (int)Math.Ceiling(cy + rCeil);
            for (int py = minY; py <= maxY; py++)
            {
                if (!brush.WrapEdges && (py < 0 || py >= h)) continue;
                int iy = brush.WrapEdges ? WrapIndex(py, h) : py;
                double dy = (py + 0.5) - cy;
                for (int px = minX; px <= maxX; px++)
                {
                    if (!brush.WrapEdges && (px < 0 || px >= w)) continue;
                    double dx = (px + 0.5) - cx;
                    double dSq = dx * dx + dy * dy;
                    if (dSq > rSq) continue;
                    double distNorm = Math.Sqrt(dSq) / radius;
                    double wVal = BrushFalloff(distNorm, hardness) * opacity;
                    if (wVal <= 0) continue;
                    int ix = brush.WrapEdges ? WrapIndex(px, w) : px;
                    int idx = iy * w + ix;
                    if (wVal > mask[idx])
                    {
                        mask[idx] = wVal;
                        if (!touched[idx])
                        {
                            touched[idx] = true;
                            changed.Add(idx);
                        }
                    }
                }
            }
        }

        double step = Math.Max(1.0, radius * 0.25);
        for (int i = 0; i < points.Count; i++)
        {
            var curr = points[i];
            if (!double.IsFinite(curr.X) || !double.IsFinite(curr.Y)) continue;
            if (i == 0)
            {
                StampDab(curr.X, curr.Y);
            }
            else
            {
                var prev = points[i - 1];
                double dx = curr.X - prev.X;
                double dy = curr.Y - prev.Y;
                double dist = Math.Sqrt(dx * dx + dy * dy);
                int steps = Math.Max(1, (int)Math.Ceiling(dist / step));
                for (int s = 1; s <= steps; s++)
                {
                    double t = (double)s / steps;
                    StampDab(prev.X + dx * t, prev.Y + dy * t);
                }
            }
        }
        return (mask, changed);
    }
}

public sealed record EditableLayerDocumentDto(
    string Id,
    string Name,
    int Width,
    int Height,
    bool Visible,
    bool Locked,
    string PngBase64);

public sealed record EditableProjectDocumentDto(
    string Format,
    int Version,
    string SourceName,
    int SourceWidth,
    int SourceHeight,
    string OriginalPngBase64,
    string ActiveLayerId,
    int NextId,
    int SourceRevision,
    List<EditableLayerDocumentDto> Layers)
{
    public static string Serialize(EditableProjectDocumentDto doc) =>
        JsonSerializer.Serialize(doc, new JsonSerializerOptions { WriteIndented = true });

    public static EditableProjectDocumentDto? Deserialize(string json) =>
        JsonSerializer.Deserialize<EditableProjectDocumentDto>(json);

    public static EditableProjectDocumentDto ParseValidated(string json)
    {
        if (string.IsNullOrWhiteSpace(json))
            throw new System.IO.InvalidDataException("Project JSON is empty.");
        if (json.Length > 96 * 1024 * 1024)
            throw new System.IO.InvalidDataException("Project JSON exceeds size limit.");

        EditableProjectDocumentDto? doc;
        try
        {
            doc = Deserialize(json);
        }
        catch (JsonException ex)
        {
            throw new System.IO.InvalidDataException("Malformed project JSON.", ex);
        }

        if (doc is null)
            throw new System.IO.InvalidDataException("Invalid project JSON.");
        if (!string.Equals(doc.Format, "seamless-studio-windows-project", StringComparison.Ordinal))
            throw new System.IO.InvalidDataException("Unsupported project format.");
        if (doc.Version != 1)
            throw new System.IO.InvalidDataException($"Unsupported project version: {doc.Version}.");
        if (doc.SourceWidth <= 0 || doc.SourceHeight <= 0 ||
            doc.SourceWidth > 8192 || doc.SourceHeight > 8192 ||
            (long)doc.SourceWidth * doc.SourceHeight > 16_777_216)
            throw new System.IO.InvalidDataException("Project source dimensions are outside supported limits.");
        if (doc.Layers is null || doc.Layers.Count == 0 || doc.Layers.Count > 64)
            throw new System.IO.InvalidDataException("Project layer count must be between 1 and 64.");
        if (string.IsNullOrWhiteSpace(doc.OriginalPngBase64))
            throw new System.IO.InvalidDataException("Project is missing its original source image.");

        foreach (var layer in doc.Layers)
        {
            if (layer.Width != doc.SourceWidth || layer.Height != doc.SourceHeight)
                throw new System.IO.InvalidDataException($"Layer '{layer.Name}' dimensions do not match document dimensions.");
            if (string.IsNullOrWhiteSpace(layer.PngBase64))
                throw new System.IO.InvalidDataException($"Layer '{layer.Name}' is missing PNG pixel data.");
        }
        return doc;
    }
}
