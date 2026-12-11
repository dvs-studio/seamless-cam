using System.Collections.ObjectModel;
using System.ComponentModel;
using System.Runtime.CompilerServices;
using SeamlessStudio.Pbr.Windows.Services;

namespace SeamlessStudio.Pbr.Windows.ViewModels;

public sealed record EditLayerItemViewModel(
    string Id,
    string Name,
    int Width,
    int Height,
    bool Visible,
    bool Locked,
    bool IsSelected)
{
    public string DisplayTitle =>
        (Visible ? "" : "[Hidden] ") + Name + (Locked ? " [Locked]" : "");
}

public sealed class MainViewModel : INotifyPropertyChanged
{
    private string _sourceName = "No image selected";
    private string _dimensions = "Choose a local image to begin.";
    private string _status = "Ready · local workspace";
    private string _channel = "Base Color";
    private string _previewMode = "studio";
    private string _geometry = "sphere";
    private string _projection = "perspective";
    private int _pbrUvTiling = 1;

    private string _matCapName = "None loaded (Studio fallback active)";
    private string _hdriName = "None loaded (Studio fallback active)";
    private bool _hasMatCap;
    private bool _hasHdri;
    private double _envRotationDeg;
    private double _envExposure = 1.0;
    private double _envIntensity = 1.0;

    private bool _reliefEnabled = true;
    private double _reliefDepth = 0.65;
    private double _reliefMidpoint = 0.50;
    private string _reliefQuality = "medium";

    private bool _editRepeatH;
    private bool _editRepeatV;
    private int _editTileCountX = 3;
    private int _editTileCountY = 3;
    private string _editBackdrop = "checker";
    private bool _pinTransparentOutside = true;
    private bool _pinLockAspect;
    private int _pinOutWidth = 1024;
    private int _pinOutHeight = 1024;

    private EditCanvasTool _activeBrushTool = EditCanvasTool.NavigateOrPins;
    private double _brushSize = 32.0;
    private double _brushHardness = 0.75;
    private double _brushOpacity = 1.0;
    private bool _brushWrapEdges = true;
    private CloneSampleMode _cloneSampleMode = CloneSampleMode.ActiveLayer;
    private bool _pickingCloneSource;
    private int _sourceRevision;
    private string _activeLayerSummary = "Layer: None";
    private bool _activeLayerLocked;
    private bool _canUndo;
    private bool _canRedo;

    public ObservableCollection<EditLayerItemViewModel> Layers { get; } = new();

    public string SourceName { get => _sourceName; set => Set(ref _sourceName, value); }
    public string Dimensions { get => _dimensions; set => Set(ref _dimensions, value); }
    public string Status { get => _status; set => Set(ref _status, value); }
    public string Channel { get => _channel; set => Set(ref _channel, value); }
    public string PreviewMode { get => _previewMode; set => Set(ref _previewMode, value); }
    public string Geometry { get => _geometry; set => Set(ref _geometry, value); }
    public string Projection { get => _projection; set => Set(ref _projection, value); }
    public int PbrUvTiling { get => _pbrUvTiling; set => Set(ref _pbrUvTiling, Math.Clamp(value, 1, 6)); }

    public string MatCapName { get => _matCapName; set => Set(ref _matCapName, value); }
    public string HdriName { get => _hdriName; set => Set(ref _hdriName, value); }
    public bool HasMatCap { get => _hasMatCap; set => Set(ref _hasMatCap, value); }
    public bool HasHdri { get => _hasHdri; set => Set(ref _hasHdri, value); }
    public double EnvRotationDeg { get => _envRotationDeg; set => Set(ref _envRotationDeg, Math.Clamp(value, 0, 360)); }
    public double EnvExposure { get => _envExposure; set => Set(ref _envExposure, Math.Clamp(value, 0.25, 3.0)); }
    public double EnvIntensity { get => _envIntensity; set => Set(ref _envIntensity, Math.Clamp(value, 0.0, 2.5)); }

    public bool ReliefEnabled { get => _reliefEnabled; set => Set(ref _reliefEnabled, value); }
    public double ReliefDepth { get => _reliefDepth; set => Set(ref _reliefDepth, Math.Clamp(value, 0, 2.0)); }
    public double ReliefMidpoint { get => _reliefMidpoint; set => Set(ref _reliefMidpoint, Math.Clamp(value, 0.1, 0.9)); }
    public string ReliefQuality { get => _reliefQuality; set => Set(ref _reliefQuality, value); }

    public bool EditRepeatH { get => _editRepeatH; set => Set(ref _editRepeatH, value); }
    public bool EditRepeatV { get => _editRepeatV; set => Set(ref _editRepeatV, value); }
    public int EditTileCountX { get => _editTileCountX; set => Set(ref _editTileCountX, Math.Clamp(value, 1, 5)); }
    public int EditTileCountY { get => _editTileCountY; set => Set(ref _editTileCountY, Math.Clamp(value, 1, 5)); }
    public string EditBackdrop { get => _editBackdrop; set => Set(ref _editBackdrop, value); }
    public bool PinTransparentOutside { get => _pinTransparentOutside; set => Set(ref _pinTransparentOutside, value); }
    public bool PinLockAspect { get => _pinLockAspect; set => Set(ref _pinLockAspect, value); }
    public int PinOutWidth { get => _pinOutWidth; set => Set(ref _pinOutWidth, Math.Clamp(value, 64, 4096)); }
    public int PinOutHeight { get => _pinOutHeight; set => Set(ref _pinOutHeight, Math.Clamp(value, 64, 4096)); }

    public EditCanvasTool ActiveBrushTool { get => _activeBrushTool; set => Set(ref _activeBrushTool, value); }
    public double BrushSize { get => _brushSize; set => Set(ref _brushSize, Math.Clamp(value, 2.0, 256.0)); }
    public double BrushHardness { get => _brushHardness; set => Set(ref _brushHardness, Math.Clamp(value, 0.0, 1.0)); }
    public double BrushOpacity { get => _brushOpacity; set => Set(ref _brushOpacity, Math.Clamp(value, 0.05, 1.0)); }
    public bool BrushWrapEdges { get => _brushWrapEdges; set => Set(ref _brushWrapEdges, value); }
    public CloneSampleMode CloneSampleMode { get => _cloneSampleMode; set => Set(ref _cloneSampleMode, value); }
    public bool PickingCloneSource { get => _pickingCloneSource; set => Set(ref _pickingCloneSource, value); }
    public int SourceRevision { get => _sourceRevision; set => Set(ref _sourceRevision, value); }
    public string ActiveLayerSummary { get => _activeLayerSummary; set => Set(ref _activeLayerSummary, value); }
    public bool ActiveLayerLocked { get => _activeLayerLocked; set => Set(ref _activeLayerLocked, value); }
    public bool CanUndo { get => _canUndo; set => Set(ref _canUndo, value); }
    public bool CanRedo { get => _canRedo; set => Set(ref _canRedo, value); }

    public event PropertyChangedEventHandler? PropertyChanged;
    private void Set<T>(ref T field, T value, [CallerMemberName] string? name = null)
    {
        if (EqualityComparer<T>.Default.Equals(field, value)) return;
        field = value;
        PropertyChanged?.Invoke(this, new PropertyChangedEventArgs(name));
    }
}