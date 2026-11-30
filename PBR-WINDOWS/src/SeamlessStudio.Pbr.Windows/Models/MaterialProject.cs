namespace SeamlessStudio.Pbr.Windows.Models;

public sealed class MaterialProject
{
    public int SchemaVersion { get; set; } = 1;
    public string Name { get; set; } = "Untitled Material";
    public string? SourceFileName { get; set; }
    public int SourceWidth { get; set; }
    public int SourceHeight { get; set; }
    public string PreviewMode { get; set; } = "studio";
    public string Projection { get; set; } = "perspective";
    public double FieldOfView { get; set; } = 50;
    public string Theme { get; set; } = "graphite";
}