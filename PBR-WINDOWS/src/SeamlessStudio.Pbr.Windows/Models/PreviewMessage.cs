namespace SeamlessStudio.Pbr.Windows.Models;

public sealed record PreviewMessage(
    int Version,
    string Type,
    string? DataUrl = null,
    string? FileName = null,
    string? Mode = null,
    double? FieldOfView = null,
    string? Geometry = null,
    string? Projection = null,
    bool? ReliefEnabled = null,
    double? ReliefDepth = null,
    double? ReliefMidpoint = null,
    string? ReliefQuality = null,
    int? UvTiling = null,
    bool? RepeatH = null,
    bool? RepeatV = null,
    int? TileCountX = null,
    int? TileCountY = null,
    string? Backdrop = null,
    string? Workspace = null,
    string? BaseColorDataUrl = null,
    string? NormalDataUrl = null,
    string? HeightDataUrl = null,
    string? RoughnessDataUrl = null,
    string? MetallicDataUrl = null
);

public sealed record PreviewStatusMessage(int Version, string Type, string Message);