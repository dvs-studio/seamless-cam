namespace SeamlessStudio.Pbr.Windows.Models;

public sealed record PreviewMessage(
    int Version,
    string Type,
    string? DataUrl = null,
    string? FileName = null,
    string? Mode = null,
    double? FieldOfView = null
);

public sealed record PreviewStatusMessage(int Version, string Type, string Message);