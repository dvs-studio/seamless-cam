using System.IO;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Controls.Primitives;
using System.Windows.Input;
using System.Windows.Media;
using System.Windows.Media.Imaging;
using System.Windows.Threading;
using Microsoft.Web.WebView2.Core;
using Microsoft.Web.WebView2.Wpf;
using Microsoft.Win32;
using SeamlessStudio.Pbr.Windows.Models;
using SeamlessStudio.Pbr.Windows.Services;
using SeamlessStudio.Pbr.Windows.ViewModels;

namespace SeamlessStudio.Pbr.Windows;

public partial class MainWindow : Window
{
    private const string LocalHost = "seamless.local";
    private readonly MainViewModel _viewModel = new();
    private PreviewBridge? _bridge;
    private bool _previewReady;
    private DispatcherTimer? _pbrRefreshTimer;
    private int _pbrGenerationToken;
    private PbrMapSet? _activePbrMaps;
    private AppearanceSettings _appearanceSettings = new();

    private string? _activeMatCapDataUrl;
    private string? _activeHdriDataUrl;

    private byte[]? _originalBgra;
    private byte[]? _activeBgra;
    private int _srcWidth;
    private int _srcHeight;
    private EditLayerStack? _layerStack;

    private readonly List<EditSnapshot> _undoStack = new();
    private readonly List<EditSnapshot> _redoStack = new();
    private bool _suppressLayerSelectionEvent;

    private PixelPoint? _cloneSourcePoint;
    private EditLayerStack? _strokePreStack;
    private string? _strokeLayerId;
    private PixelPoint? _strokeSourcePoint;
    private readonly List<PixelPoint> _strokePoints = new();

    private NormalizedPoint _pinTL = new(0.12, 0.12);
    private NormalizedPoint _pinTR = new(0.88, 0.12);
    private NormalizedPoint _pinBR = new(0.88, 0.88);
    private NormalizedPoint _pinBL = new(0.12, 0.88);

    private sealed record EditSnapshot(EditLayerStack LayerStack, int SourceRevision, string Label);

    public MainWindow()
    {
        StartupDiagnostics.Log("MainWindow constructor entered.");
        InitializeComponent();
        StartupDiagnostics.Log("MainWindow XAML initialization succeeded.");

        DataContext = _viewModel;
        _pbrRefreshTimer = new DispatcherTimer { Interval = TimeSpan.FromMilliseconds(280) };
        _pbrRefreshTimer.Tick += async (_, _) => { _pbrRefreshTimer.Stop(); await RegeneratePbrMapsAsync(); };

        SourceName.DataContext = _viewModel;
        SourceName.SetBinding(TextBlock.TextProperty, "SourceName");
        SourceDimensions.SetBinding(TextBlock.TextProperty, "Dimensions");
        StatusText.SetBinding(TextBlock.TextProperty, "Status");

        _appearanceSettings = ThemeManager.LoadSettings();
        ApplyAppearance(_appearanceSettings);
        SyncInitialControlStates();

        Loaded += MainWindow_Loaded;
        Closed += (_, _) => { _pbrRefreshTimer?.Stop(); _bridge?.Dispose(); };
        PreviewKeyDown += MainWindow_PreviewKeyDown;
        EditPreviewHost.SizeChanged += (_, _) => { UpdatePinVisuals(); UpdateBrushReticles(null); };
        EditTileImage.SizeChanged += (_, _) => { UpdatePinVisuals(); UpdateBrushReticles(null); };
    }

    private void SyncInitialControlStates()
    {
        SyncEditToolState();
        UpdateMirrorEdgeLabels();
        SyncBrushControlValues();
        SyncBrushOptions();
        SyncCloneSampleMode();
        SyncEnvironmentSliderLabels();
        UpdateEnvironmentStatusText();
        if (EditBackdropCombo is not null)
        {
            ApplyEditBackdropSelection();
        }
        if (PinCanvas is not null && TogglePinsCheck is not null)
        {
            PinCanvas.Visibility = TogglePinsCheck.IsChecked == true ? Visibility.Visible : Visibility.Collapsed;
        }
    }

    private void ApplyAppearance(AppearanceSettings settings)
    {
        _appearanceSettings = settings;
        if (Application.Current?.Resources is { } appResources)
        {
            ThemeManager.ApplyToResources(appResources, settings);
        }

        ApplyArtworkOverlay(settings);

        if (_previewReady && _bridge is not null)
        {
            var palette = ThemeManager.ResolvePalette(settings);
            _bridge.Send(new PreviewMessage(
                1,
                "setTheme",
                ThemeId: palette.BaseTheme.Id,
                ViewportBgHex: palette.ViewportBg.ToHex(),
                AccentHex: palette.Accent.ToHex(),
                TextHex: palette.Text.ToHex()));
        }
    }

    private void ApplyArtworkOverlay(AppearanceSettings settings)
    {
        if (WorkspaceArtworkImage is null) return;
        if (!settings.ArtworkEnabled || string.IsNullOrWhiteSpace(settings.ArtworkPath) || !File.Exists(settings.ArtworkPath))
        {
            WorkspaceArtworkImage.Source = null;
            WorkspaceArtworkImage.Visibility = Visibility.Collapsed;
            return;
        }

        try
        {
            byte[] bytes = File.ReadAllBytes(settings.ArtworkPath);
            var decoded = MaterialPackageCodec.DecodeImageBytesToBgra32(bytes);
            var bmp = BitmapSource.Create(decoded.Width, decoded.Height, 96, 96, PixelFormats.Bgra32, null, decoded.Bgra, decoded.Width * 4);
            bmp.Freeze();
            WorkspaceArtworkImage.Source = bmp;
            WorkspaceArtworkImage.Opacity = settings.ClampedArtworkOpacity;
            WorkspaceArtworkImage.Visibility = Visibility.Visible;
        }
        catch
        {
            WorkspaceArtworkImage.Source = null;
            WorkspaceArtworkImage.Visibility = Visibility.Collapsed;
        }
    }

    private void MainWindow_PreviewKeyDown(object sender, KeyEventArgs e)
    {
        if (e.Key == Key.Escape && _strokePreStack is not null)
        {
            CancelActiveStroke();
            e.Handled = true;
            return;
        }
        if ((Keyboard.Modifiers & ModifierKeys.Control) == ModifierKeys.Control)
        {
            if (e.Key == Key.Z && (Keyboard.Modifiers & ModifierKeys.Shift) == ModifierKeys.None)
            {
                Undo_Click(this, new RoutedEventArgs());
                e.Handled = true;
            }
            else if (e.Key == Key.Y || (e.Key == Key.Z && (Keyboard.Modifiers & ModifierKeys.Shift) == ModifierKeys.Shift))
            {
                Redo_Click(this, new RoutedEventArgs());
                e.Handled = true;
            }
        }
    }

    private async void MainWindow_Loaded(object sender, RoutedEventArgs e)
    {
        try
        {
            StartupDiagnostics.Log("MainWindow Loaded event entered.");
            var previewRoot = Path.Combine(AppContext.BaseDirectory, "Assets", "Preview");
            StartupDiagnostics.Log($"Bundled preview directory: {previewRoot}");
            if (!Directory.Exists(previewRoot))
                throw new DirectoryNotFoundException("The bundled local preview folder is missing.");

            string browserVersion = CoreWebView2Environment.GetAvailableBrowserVersionString();
            StartupDiagnostics.Log($"Detected WebView2 runtime version: {browserVersion}");

            string userDataFolder = StartupDiagnostics.WebView2UserDataFolder;
            Directory.CreateDirectory(userDataFolder);
            PreviewWeb.CreationProperties = new CoreWebView2CreationProperties
            {
                UserDataFolder = userDataFolder
            };
            StartupDiagnostics.Log($"WebView2 user-data directory: {userDataFolder}");

            await PreviewWeb.EnsureCoreWebView2Async();
            StartupDiagnostics.Log("WebView2 CoreWebView2 initialization succeeded.");
            var core = PreviewWeb.CoreWebView2;
            core.Settings.AreDefaultContextMenusEnabled = false;
            core.Settings.AreDefaultScriptDialogsEnabled = false;
            core.Settings.IsZoomControlEnabled = false;
#if !DEBUG
            core.Settings.AreDevToolsEnabled = false;
#endif
            core.SetVirtualHostNameToFolderMapping(LocalHost, previewRoot, CoreWebView2HostResourceAccessKind.DenyCors);
            core.NavigationStarting += (_, args) =>
            {
                if (!Uri.TryCreate(args.Uri, UriKind.Absolute, out var uri) ||
                    !string.Equals(uri.Host, LocalHost, StringComparison.OrdinalIgnoreCase))
                {
                    args.Cancel = true;
                    _viewModel.Status = "Blocked navigation outside the local preview.";
                }
            };
            core.NewWindowRequested += (_, args) => args.Handled = true;
            core.PermissionRequested += (_, args) => args.State = CoreWebView2PermissionState.Deny;
            core.DownloadStarting += (_, args) => args.Cancel = true;
            core.ProcessFailed += (_, _) =>
            {
                StartupDiagnostics.Log("WebView2 renderer process failed.");
                _previewReady = false;
                RendererStatus.Text = "Preview process stopped · restart preview";
            };
            _bridge = new PreviewBridge(core);
            _bridge.StatusReceived += (_, message) => Dispatcher.Invoke(() =>
            {
                RendererStatus.Text = message;
                if (message.StartsWith("Ready", StringComparison.OrdinalIgnoreCase))
                {
                    bool firstReady = !_previewReady;
                    _previewReady = true;
                    if (firstReady) SyncRendererState();
                }
            });
            core.DOMContentLoaded += (_, _) => Dispatcher.Invoke(() =>
            {
                StartupDiagnostics.Log("Bundled WebView2 preview DOMContentLoaded.");
                _previewReady = true;
                RendererStatus.Text = "Local WebGL2 + POM preview loaded";
                SyncRendererState();
            });
            core.Navigate($"https://{LocalHost}/index.html");
            StartupDiagnostics.Log("Navigation to the bundled local preview was requested.");
        }
        catch (Exception ex)
        {
            StartupDiagnostics.LogException("WebView2 preview initialization failed", ex);
            RendererStatus.Text = "Preview unavailable · see startup log";
            _viewModel.Status = $"The desktop editor opened, but its 3D preview could not start. Details: {StartupDiagnostics.LogFilePath}";
        }
    }

    private void SyncRendererState()
    {
        if (!_previewReady || _bridge is null) return;
        var palette = ThemeManager.ResolvePalette(_appearanceSettings);
        _bridge.Send(new PreviewMessage(
            1,
            "setTheme",
            ThemeId: palette.BaseTheme.Id,
            ViewportBgHex: palette.ViewportBg.ToHex(),
            AccentHex: palette.Accent.ToHex(),
            TextHex: palette.Text.ToHex()));

        SendGeometryState();
        SendReliefState();
        _bridge.Send(new PreviewMessage(
            1,
            "setEnvironment",
            Mode: _viewModel.PreviewMode,
            MatCapDataUrl: _activeMatCapDataUrl,
            HdriDataUrl: _activeHdriDataUrl,
            EnvRotationDeg: _viewModel.EnvRotationDeg,
            EnvExposure: _viewModel.EnvExposure,
            EnvIntensity: _viewModel.EnvIntensity));
        _bridge.Send(new PreviewMessage(1, "setPreviewMode", Mode: _viewModel.PreviewMode));

        if (_activePbrMaps is not null)
        {
            SendGeneratedMapsToPreview(_activePbrMaps);
        }
    }

    private void CaptureTexture_Click(object sender, RoutedEventArgs e)
    {
        string previewRoot = Path.Combine(AppContext.BaseDirectory, "Assets", "Preview");
        var capture = new CaptureWindow(previewRoot, LocalHost) { Owner = this };
        if (capture.ShowDialog() != true || capture.CapturedImageBytes is not { Length: > 0 } bytes)
            return;

        try
        {
            DecodeBgraForEdit(bytes);
            RefreshEditPreviewBitmap();
            RefreshLayerListUi();
            PushInitialHistory();
            _viewModel.SourceName = "Camera Capture " + DateTime.Now.ToString("yyyyMMdd-HHmmss") + ".png";
            _viewModel.Dimensions = $"{_srcWidth} × {_srcHeight} px · captured locally";
            SaveProjectMenuItem.IsEnabled = true;
            if (_previewReady && _bridge is not null)
            {
                string dataUrl = "data:image/png;base64," + Convert.ToBase64String(MaterialPackageCodec.EncodeBgra32ToPngBytes(_activeBgra!, _srcWidth, _srcHeight));
                _bridge.Send(new PreviewMessage(1, "loadImage", DataUrl: dataUrl, FileName: _viewModel.SourceName));
            }
            SchedulePbrGeneration();
            _viewModel.Status = "Camera frame captured locally · generating PBR maps";
        }
        catch (Exception ex)
        {
            _viewModel.Status = "Could not load camera frame: " + ex.Message;
        }
    }

    private async void OpenTexture_Click(object sender, RoutedEventArgs e)
    {
        var dialog = new OpenFileDialog
        {
            Title = "Open a local material texture",
            Filter = "Supported images|*.png;*.jpg;*.jpeg;*.webp;*.bmp;*.gif;*.tif;*.tiff|PNG image|*.png|JPEG image|*.jpg;*.jpeg|WebP image|*.webp|All files|*.*",
            CheckFileExists = true,
            Multiselect = false
        };
        if (dialog.ShowDialog(this) != true) return;

        try
        {
            var fileInfo = new FileInfo(dialog.FileName);
            if (fileInfo.Length <= 0 || fileInfo.Length > ImageSignatureValidator.MaxSourceBytes)
                throw new InvalidDataException("Choose a non-empty image no larger than 32 MiB.");

            var bytes = await File.ReadAllBytesAsync(dialog.FileName);
            var sig = ImageSignatureValidator.ValidateEncodedBytes(bytes, dialog.FileName);
            if (!sig.IsValid || sig.MimeType is null)
                throw new InvalidDataException(sig.Reason);

            DecodeBgraForEdit(bytes);
            RefreshEditPreviewBitmap();
            RefreshLayerListUi();
            PushInitialHistory();

            if (_previewReady && _bridge is not null)
            {
                var dataUrl = $"data:{sig.MimeType};base64,{Convert.ToBase64String(bytes)}";
                _bridge.Send(new PreviewMessage(1, "loadImage", DataUrl: dataUrl, FileName: Path.GetFileName(dialog.FileName)));
            }
            _viewModel.SourceName = Path.GetFileName(dialog.FileName);
            _viewModel.Dimensions = $"{_srcWidth} × {_srcHeight} px (RGBA alpha preserved)";
            _viewModel.Status = "Loaded local image · no upload or network request";
            SaveProjectMenuItem.IsEnabled = true;
            SchedulePbrGeneration();
        }
        catch (Exception ex) when (ex is IOException or UnauthorizedAccessException or InvalidDataException or NotSupportedException)
        {
            _viewModel.Status = "Could not open image: " + ex.Message;
        }
    }

    private void DecodeBgraForEdit(byte[] bytes)
    {
        var decoded = MaterialPackageCodec.DecodeImageBytesToBgra32(bytes);
        _srcWidth = decoded.Width;
        _srcHeight = decoded.Height;
        _originalBgra = decoded.Bgra;
        _layerStack = EditLayerStack.Create(decoded.Bgra, _srcWidth, _srcHeight, "Base Texture");
        _activeBgra = _layerStack.FlattenVisible();
        _cloneSourcePoint = null;
        _viewModel.SourceRevision = 1;
        _viewModel.PinOutWidth = _srcWidth;
        _viewModel.PinOutHeight = _srcHeight;
    }

    private void PushInitialHistory()
    {
        _undoStack.Clear();
        _redoStack.Clear();
        UpdateUndoRedoUi();
    }

    private void CommitLayerSnapshot(EditLayerStack preState, string label)
    {
        _undoStack.Add(new EditSnapshot(preState.Clone(), _viewModel.SourceRevision, label));
        if (_undoStack.Count > 20) _undoStack.RemoveAt(0);
        _redoStack.Clear();
        _viewModel.SourceRevision += 1;
        UpdateUndoRedoUi();
    }

    private void UpdateUndoRedoUi()
    {
        _viewModel.CanUndo = _undoStack.Count > 0;
        _viewModel.CanRedo = _redoStack.Count > 0;
        if (UndoButton is not null) UndoButton.IsEnabled = _viewModel.CanUndo;
        if (RedoButton is not null) RedoButton.IsEnabled = _viewModel.CanRedo;
    }

    private void Undo_Click(object sender, RoutedEventArgs e)
    {
        if (_layerStack is null || _undoStack.Count == 0) return;
        var prev = _undoStack[^1];
        _undoStack.RemoveAt(_undoStack.Count - 1);
        _redoStack.Add(new EditSnapshot(_layerStack.Clone(), _viewModel.SourceRevision, prev.Label));
        _layerStack = prev.LayerStack.Clone();
        _viewModel.SourceRevision = prev.SourceRevision;
        RefreshEditPreviewBitmap();
        RefreshLayerListUi();
        UpdateUndoRedoUi();
        _viewModel.Status = "Undid " + prev.Label;
    }

    private void Redo_Click(object sender, RoutedEventArgs e)
    {
        if (_layerStack is null || _redoStack.Count == 0) return;
        var next = _redoStack[^1];
        _redoStack.RemoveAt(_redoStack.Count - 1);
        _undoStack.Add(new EditSnapshot(_layerStack.Clone(), _viewModel.SourceRevision, next.Label));
        _layerStack = next.LayerStack.Clone();
        _viewModel.SourceRevision += 1;
        RefreshEditPreviewBitmap();
        RefreshLayerListUi();
        UpdateUndoRedoUi();
        _viewModel.Status = "Redid " + next.Label;
    }

    private void RefreshLayerListUi()
    {
        if (EditLayersList is null) return;
        _suppressLayerSelectionEvent = true;
        try
        {
            _viewModel.Layers.Clear();
            if (_layerStack is null)
            {
                if (EditActiveLayerBadge is not null) EditActiveLayerBadge.Text = "Layer: None";
                if (EditLockedBadge is not null) EditLockedBadge.Visibility = Visibility.Collapsed;
                return;
            }
            for (int i = _layerStack.Layers.Count - 1; i >= 0; i--)
            {
                var l = _layerStack.Layers[i];
                _viewModel.Layers.Add(new EditLayerItemViewModel(
                    l.Id, l.Name, l.Width, l.Height, l.Visible, l.Locked, l.Id == _layerStack.ActiveLayerId));
            }
            EditLayersList.ItemsSource = _viewModel.Layers;
            int selIdx = -1;
            for (int i = 0; i < _viewModel.Layers.Count; i++)
            {
                if (_viewModel.Layers[i].IsSelected) { selIdx = i; break; }
            }
            EditLayersList.SelectedIndex = selIdx;
            var active = _layerStack.GetActiveLayer();
            if (active is not null)
            {
                _viewModel.ActiveLayerSummary = "Layer: " + active.Name;
                _viewModel.ActiveLayerLocked = active.Locked;
                if (EditActiveLayerBadge is not null) EditActiveLayerBadge.Text = "Layer: " + active.Name;
                if (EditLockedBadge is not null) EditLockedBadge.Visibility = active.Locked ? Visibility.Visible : Visibility.Collapsed;
                if (RenameLayerBox is not null) RenameLayerBox.Text = active.Name;
            }
        }
        finally
        {
            _suppressLayerSelectionEvent = false;
        }
    }

    private void RefreshEditPreviewBitmap()
    {
        if (_layerStack is not null)
        {
            _activeBgra = _layerStack.FlattenVisible();
        }
        if (_activeBgra is null || _srcWidth <= 0 || _srcHeight <= 0) return;
        int rx = _viewModel.EditRepeatH ? _viewModel.EditTileCountX : 1;
        int ry = _viewModel.EditRepeatV ? _viewModel.EditTileCountY : 1;
        EditRepeatLabel.Text = (rx, ry) switch
        {
            (1, 1) => $"EDIT PREVIEW · 1×1 SINGLE (REV {_viewModel.SourceRevision})",
            (> 1, 1) => $"EDIT PREVIEW · {rx}×1 H-STRIP (PREVIEW ONLY)",
            (1, > 1) => $"EDIT PREVIEW · 1×{ry} V-STRIP (PREVIEW ONLY)",
            _ => $"EDIT PREVIEW · {rx}×{ry} 2D GRID (PREVIEW ONLY)"
        };

        var wb = new WriteableBitmap(_srcWidth, _srcHeight, 96, 96, PixelFormats.Bgra32, null);
        wb.WritePixels(new Int32Rect(0, 0, _srcWidth, _srcHeight), _activeBgra, _srcWidth * 4, 0);
        if (rx == 1 && ry == 1)
        {
            EditTileImage.Source = wb;
        }
        else
        {
            var drawing = new DrawingVisual();
            using (var ctx = drawing.RenderOpen())
            {
                var tileBrush = new ImageBrush(wb)
                {
                    TileMode = TileMode.Tile,
                    Viewport = new Rect(0, 0, 1.0 / rx, 1.0 / ry),
                    ViewportUnits = BrushMappingMode.RelativeToBoundingBox
                };
                ctx.DrawRectangle(tileBrush, null, new Rect(0, 0, _srcWidth * rx, _srcHeight * ry));
            }
            var rtb = new RenderTargetBitmap(
                Math.Min(2048, _srcWidth * rx),
                Math.Min(2048, _srcHeight * ry),
                96, 96, PixelFormats.Pbgra32);
            rtb.Render(drawing);
            EditTileImage.Source = rtb;
        }
        UpdatePinVisuals();
        UpdateBrushReticles(null);
    }

    private void MirrorEdgeSlider_Changed(object sender, RoutedEventArgs e)
    {
        if (!IsInitialized) return;
        UpdateMirrorEdgeLabels();
    }

    private void UpdateMirrorEdgeLabels()
    {
        if (MirrorSourceInsetSlider is null || MirrorBleedDistanceSlider is null || MirrorOpacitySlider is null || MirrorSoftnessSlider is null) return;
        if (MirrorSourceInsetLabel is not null) MirrorSourceInsetLabel.Text = $"Opposite Source Inset: {(int)MirrorSourceInsetSlider.Value} px";
        if (MirrorBleedDistanceLabel is not null) MirrorBleedDistanceLabel.Text = $"Bleed / Fade Distance: {(int)MirrorBleedDistanceSlider.Value} px";
        if (MirrorOpacityLabel is not null) MirrorOpacityLabel.Text = $"Mirrored Layer Opacity: {MirrorOpacitySlider.Value:P0}";
        if (MirrorSoftnessLabel is not null) MirrorSoftnessLabel.Text = $"Bleed Softness: {MirrorSoftnessSlider.Value:F2}";
    }

    private void ApplyMirroredEdgeBlend_Click(object sender, RoutedEventArgs e)
    {
        if (_layerStack is null)
        {
            _viewModel.Status = "Open a texture before applying mirrored edge blending.";
            return;
        }

        try
        {
            var preState = _layerStack.Clone();
            var source = _layerStack.FlattenVisible();
            var mirrored = MirroredEdgeBlender.Apply(
                source,
                _srcWidth,
                _srcHeight,
                (int)MirrorSourceInsetSlider.Value,
                (int)MirrorBleedDistanceSlider.Value,
                MirrorOpacitySlider.Value,
                MirrorSoftnessSlider.Value);

            if (source.AsSpan().SequenceEqual(mirrored))
            {
                _viewModel.Status = "Mirrored edge settings produced no pixel changes; no new layer was added.";
                return;
            }

            var result = _layerStack.AddRasterLayer(mirrored, "Mirrored Edge Bleed");
            if (!result.Ok) throw new InvalidOperationException(result.Reason);

            CommitLayerSnapshot(preState, "Create mirrored edge layer");
            _activeBgra = _layerStack.FlattenVisible();
            RefreshEditPreviewBitmap();
            RefreshLayerListUi();
            _viewModel.Status = $"Created non-destructive mirrored edge layer · inset {(int)MirrorSourceInsetSlider.Value}px · fade {(int)MirrorBleedDistanceSlider.Value}px · {_srcWidth}×{_srcHeight}";
        }
        catch (Exception ex)
        {
            _viewModel.Status = "Mirrored edge processing failed: " + ex.Message;
        }
    }

    private void SendCompositeToPbr_Click(object sender, RoutedEventArgs e)
    {
        if (_layerStack is null) { _viewModel.Status = "Open an image first."; return; }
        _activeBgra = _layerStack.FlattenVisible();
        if (_previewReady && _bridge is not null)
        {
            var png = MaterialPackageCodec.EncodeBgra32ToPngBytes(_activeBgra, _srcWidth, _srcHeight);
            var url = "data:image/png;base64," + Convert.ToBase64String(png);
            _bridge.Send(new PreviewMessage(1, "loadImage", DataUrl: url, FileName: _viewModel.SourceName));
        }
        SchedulePbrGeneration();
        _viewModel.Status = $"Sent visible layer composite (Rev {_viewModel.SourceRevision}) to PBR preview";
    }

    private async void SaveProject_Click(object sender, RoutedEventArgs e)
    {
        if (_originalBgra is null || _layerStack is null) { _viewModel.Status = "Open an image before saving."; return; }
        var dlg = new SaveFileDialog
        {
            Title = "Save editable layered project",
            Filter = "Seamless Studio Project JSON|*.ssproj.json|JSON file|*.json",
            FileName = Path.GetFileNameWithoutExtension(_viewModel.SourceName) + ".ssproj.json"
        };
        if (dlg.ShowDialog(this) != true) return;
        try
        {
            var layerDtos = new List<EditableLayerDocumentDto>(_layerStack.Layers.Count);
            foreach (var layer in _layerStack.Layers)
            {
                var pngBytes = MaterialPackageCodec.EncodeBgra32ToPngBytes(layer.BgraPixels, layer.Width, layer.Height);
                layerDtos.Add(new EditableLayerDocumentDto(
                    layer.Id, layer.Name, layer.Width, layer.Height, layer.Visible, layer.Locked, Convert.ToBase64String(pngBytes)));
            }
            var origPng = MaterialPackageCodec.EncodeBgra32ToPngBytes(_originalBgra, _srcWidth, _srcHeight);
            var doc = new EditableProjectDocumentDto(
                "seamless-studio-windows-project",
                1,
                _viewModel.SourceName,
                _srcWidth,
                _srcHeight,
                Convert.ToBase64String(origPng),
                _layerStack.ActiveLayerId,
                _layerStack.NextId,
                _viewModel.SourceRevision,
                layerDtos);
            await File.WriteAllTextAsync(dlg.FileName, EditableProjectDocumentDto.Serialize(doc));
            _viewModel.Status = $"Saved editable project with {layerDtos.Count} layer(s)";
        }
        catch (Exception ex)
        {
            _viewModel.Status = "Failed to save project: " + ex.Message;
        }
    }

    private async void LoadProject_Click(object sender, RoutedEventArgs e)
    {
        var dlg = new OpenFileDialog
        {
            Title = "Load editable layered project",
            Filter = "Seamless Studio Project|*.ssproj.json;*.json|All files|*.*",
            CheckFileExists = true
        };
        if (dlg.ShowDialog(this) != true) return;
        try
        {
            var json = await File.ReadAllTextAsync(dlg.FileName);
            var doc = EditableProjectDocumentDto.ParseValidated(json);

            var origBytes = Convert.FromBase64String(doc.OriginalPngBase64);
            var origDecoded = MaterialPackageCodec.DecodeImageBytesToBgra32(origBytes);
            var layers = new List<EditLayer>(doc.Layers.Count);
            foreach (var l in doc.Layers)
            {
                var lBytes = Convert.FromBase64String(l.PngBase64);
                var lDecoded = MaterialPackageCodec.DecodeImageBytesToBgra32(lBytes);
                layers.Add(new EditLayer(l.Id, l.Name, lDecoded.Width, lDecoded.Height, lDecoded.Bgra, l.Visible, l.Locked));
            }
            _srcWidth = origDecoded.Width;
            _srcHeight = origDecoded.Height;
            _originalBgra = origDecoded.Bgra;
            _layerStack = EditLayerStack.FromSerialized(_srcWidth, _srcHeight, doc.ActiveLayerId, doc.NextId, layers);
            _viewModel.SourceName = doc.SourceName;
            _viewModel.Dimensions = $"{_srcWidth} × {_srcHeight} px ({layers.Count} layer(s))";
            _viewModel.SourceRevision = Math.Max(1, doc.SourceRevision);
            _cloneSourcePoint = null;
            SaveProjectMenuItem.IsEnabled = true;
            RefreshEditPreviewBitmap();
            RefreshLayerListUi();
            PushInitialHistory();
            SendCompositeToPbr_Click(this, new RoutedEventArgs());
            _viewModel.Status = $"Loaded {Path.GetFileName(dlg.FileName)} ({layers.Count} layer(s))";
        }
        catch (Exception ex)
        {
            _viewModel.Status = "Could not load project: " + ex.Message;
        }
    }

    private void ExportTilePng_Click(object sender, RoutedEventArgs e)
    {
        if (_activeBgra is null) { _viewModel.Status = "Open an image before exporting."; return; }
        var dlg = new SaveFileDialog { Filter = "PNG Image|*.png", FileName = Path.GetFileNameWithoutExtension(_viewModel.SourceName) + "_edited.png" };
        if (dlg.ShowDialog(this) != true) return;
        File.WriteAllBytes(dlg.FileName, MaterialPackageCodec.EncodeBgra32ToPngBytes(_activeBgra, _srcWidth, _srcHeight));
        _viewModel.Status = "Exported RGBA PNG preserving alpha";
    }

    private void EditTool_Changed(object sender, RoutedEventArgs e)
    {
        if (!IsInitialized) return;
        SyncEditToolState();
    }

    private void SyncEditToolState()
    {
        if (ToolInspectRadio is null || ToolEraserRadio is null || ToolCloneRadio is null) return;
        if (ToolEraserRadio.IsChecked == true) _viewModel.ActiveBrushTool = EditCanvasTool.Eraser;
        else if (ToolCloneRadio.IsChecked == true) _viewModel.ActiveBrushTool = EditCanvasTool.CloneStamp;
        else _viewModel.ActiveBrushTool = EditCanvasTool.NavigateOrPins;

        _viewModel.PickingCloneSource = false;
        if (PickCloneSourceButton is not null)
        {
            PickCloneSourceButton.Visibility = _viewModel.ActiveBrushTool == EditCanvasTool.CloneStamp
                ? Visibility.Visible
                : Visibility.Collapsed;
        }
        UpdateBrushReticles(null);
    }

    private void PickCloneSource_Click(object sender, RoutedEventArgs e)
    {
        _viewModel.PickingCloneSource = !_viewModel.PickingCloneSource;
        _viewModel.Status = _viewModel.PickingCloneSource
            ? "Click on the Edit canvas to choose the Clone Stamp source point."
            : "Clone source selection cancelled.";
    }

    private void BrushSlider_Changed(object sender, RoutedPropertyChangedEventArgs<double> e)
    {
        if (!IsInitialized) return;
        SyncBrushControlValues();
    }

    private void SyncBrushControlValues()
    {
        if (BrushSizeSlider is null || BrushHardnessSlider is null || BrushOpacitySlider is null) return;
        _viewModel.BrushSize = BrushSizeSlider.Value;
        _viewModel.BrushHardness = BrushHardnessSlider.Value;
        _viewModel.BrushOpacity = BrushOpacitySlider.Value;
        if (BrushSizeLabel is not null) BrushSizeLabel.Text = $"Brush Size: {_viewModel.BrushSize:0} px";
        if (BrushHardnessLabel is not null) BrushHardnessLabel.Text = $"Hardness: {_viewModel.BrushHardness:0.00}";
        if (BrushOpacityLabel is not null) BrushOpacityLabel.Text = $"Opacity: {_viewModel.BrushOpacity * 100:0}%";
    }

    private void BrushOption_Changed(object sender, RoutedEventArgs e)
    {
        if (!IsInitialized) return;
        SyncBrushOptions();
    }

    private void SyncBrushOptions()
    {
        if (BrushWrapEdgesCheck is null) return;
        _viewModel.BrushWrapEdges = BrushWrapEdgesCheck.IsChecked == true;
    }

    private void CloneSampleMode_SelectionChanged(object sender, SelectionChangedEventArgs e)
    {
        if (!IsInitialized) return;
        SyncCloneSampleMode();
    }

    private void SyncCloneSampleMode()
    {
        if (CloneSampleModeCombo?.SelectedItem is ComboBoxItem item)
        {
            _viewModel.CloneSampleMode = string.Equals(item.Tag?.ToString(), "composite", StringComparison.OrdinalIgnoreCase)
                ? CloneSampleMode.VisibleComposite
                : CloneSampleMode.ActiveLayer;
        }
    }

    private void EditLayersList_SelectionChanged(object sender, SelectionChangedEventArgs e)
    {
        if (!IsInitialized || _suppressLayerSelectionEvent || _layerStack is null) return;
        if (EditLayersList.SelectedItem is EditLayerItemViewModel item)
        {
            _layerStack.SelectLayer(item.Id);
            RefreshLayerListUi();
        }
    }

    private void AddLayer_Click(object sender, RoutedEventArgs e)
    {
        if (_layerStack is null) return;
        var before = _layerStack.Clone();
        var res = _layerStack.AddEmptyLayer();
        if (res.Ok)
        {
            CommitLayerSnapshot(before, "Add layer");
            RefreshEditPreviewBitmap();
            RefreshLayerListUi();
            _viewModel.Status = "Added new transparent layer.";
        }
    }

    private void ResetSourceLayers_Click(object sender, RoutedEventArgs e)
    {
        if (_originalBgra is null || _layerStack is null) return;
        var before = _layerStack.Clone();
        _layerStack = EditLayerStack.Create((byte[])_originalBgra.Clone(), _srcWidth, _srcHeight, "Base Texture");
        CommitLayerSnapshot(before, "Reset to original source");
        RefreshEditPreviewBitmap();
        RefreshLayerListUi();
        _viewModel.Status = "Restored immutable original source to base layer.";
    }

    private void ToggleLayerVisibility_Click(object sender, RoutedEventArgs e)
    {
        if (_layerStack?.GetActiveLayer() is not { } active) return;
        var before = _layerStack.Clone();
        _layerStack.ToggleVisibility(active.Id);
        CommitLayerSnapshot(before, "Toggle layer visibility");
        RefreshEditPreviewBitmap();
        RefreshLayerListUi();
    }

    private void ToggleLayerLock_Click(object sender, RoutedEventArgs e)
    {
        if (_layerStack?.GetActiveLayer() is not { } active) return;
        var before = _layerStack.Clone();
        _layerStack.ToggleLock(active.Id);
        CommitLayerSnapshot(before, active.Locked ? "Lock layer" : "Unlock layer");
        RefreshLayerListUi();
        _viewModel.Status = active.Locked
            ? $"Locked {active.Name} (edits blocked)"
            : $"Unlocked {active.Name}";
    }

    private void DuplicateLayer_Click(object sender, RoutedEventArgs e)
    {
        if (_layerStack?.GetActiveLayer() is not { } active) return;
        var before = _layerStack.Clone();
        if (_layerStack.DuplicateLayer(active.Id).Ok)
        {
            CommitLayerSnapshot(before, "Duplicate layer");
            RefreshEditPreviewBitmap();
            RefreshLayerListUi();
        }
    }

    private void MoveLayerUp_Click(object sender, RoutedEventArgs e)
    {
        if (_layerStack?.GetActiveLayer() is not { } active) return;
        var before = _layerStack.Clone();
        var res = _layerStack.MoveLayer(active.Id, +1);
        if (!res.Ok) { _viewModel.Status = res.Reason; return; }
        CommitLayerSnapshot(before, "Move layer up");
        RefreshEditPreviewBitmap();
        RefreshLayerListUi();
    }

    private void MoveLayerDown_Click(object sender, RoutedEventArgs e)
    {
        if (_layerStack?.GetActiveLayer() is not { } active) return;
        var before = _layerStack.Clone();
        var res = _layerStack.MoveLayer(active.Id, -1);
        if (!res.Ok) { _viewModel.Status = res.Reason; return; }
        CommitLayerSnapshot(before, "Move layer down");
        RefreshEditPreviewBitmap();
        RefreshLayerListUi();
    }

    private void DeleteLayer_Click(object sender, RoutedEventArgs e)
    {
        if (_layerStack?.GetActiveLayer() is not { } active) return;
        var before = _layerStack.Clone();
        var res = _layerStack.DeleteLayer(active.Id);
        if (!res.Ok) { _viewModel.Status = res.Reason; return; }
        CommitLayerSnapshot(before, "Delete layer");
        RefreshEditPreviewBitmap();
        RefreshLayerListUi();
    }

    private void RenameLayer_Click(object sender, RoutedEventArgs e)
    {
        if (_layerStack?.GetActiveLayer() is not { } active || RenameLayerBox is null) return;
        var before = _layerStack.Clone();
        var res = _layerStack.RenameLayer(active.Id, RenameLayerBox.Text);
        if (!res.Ok) { _viewModel.Status = res.Reason; return; }
        CommitLayerSnapshot(before, "Rename layer");
        RefreshLayerListUi();
    }

    private PixelPoint? TryMapMouseToImagePixel(MouseEventArgs e)
    {
        if (_layerStack is null || EditTileImage.ActualWidth <= 1 || EditTileImage.ActualHeight <= 1) return null;
        var pos = e.GetPosition(EditTileImage);
        int rx = _viewModel.EditRepeatH ? _viewModel.EditTileCountX : 1;
        int ry = _viewModel.EditRepeatV ? _viewModel.EditTileCountY : 1;
        double u = (pos.X / EditTileImage.ActualWidth) * rx;
        double v = (pos.Y / EditTileImage.ActualHeight) * ry;
        if (u < 0 || u > rx || v < 0 || v > ry)
        {
            if (!_viewModel.BrushWrapEdges) return null;
        }
        u -= Math.Floor(u);
        v -= Math.Floor(v);
        return new PixelPoint(u * _srcWidth, v * _srcHeight);
    }

    private void UpdateBrushReticles(Point? mousePosOnOverlay)
    {
        if (BrushReticle is null || CloneSourceReticle is null) return;
        if (_layerStack is null || _viewModel.ActiveBrushTool == EditCanvasTool.NavigateOrPins)
        {
            BrushReticle.Visibility = Visibility.Collapsed;
            CloneSourceReticle.Visibility = Visibility.Collapsed;
            return;
        }
        double scale = EditTileImage.ActualWidth > 1 && _srcWidth > 0
            ? EditTileImage.ActualWidth / (_srcWidth * (_viewModel.EditRepeatH ? _viewModel.EditTileCountX : 1))
            : 1.0;
        double dia = Math.Max(8.0, _viewModel.BrushSize * scale);
        if (mousePosOnOverlay is Point p)
        {
            BrushReticle.Width = dia;
            BrushReticle.Height = dia;
            BrushReticle.Stroke = _viewModel.ActiveBrushTool == EditCanvasTool.Eraser ? Brushes.OrangeRed : Brushes.DeepSkyBlue;
            Canvas.SetLeft(BrushReticle, p.X - dia * 0.5);
            Canvas.SetTop(BrushReticle, p.Y - dia * 0.5);
            BrushReticle.Visibility = Visibility.Visible;
        }
        else
        {
            BrushReticle.Visibility = Visibility.Collapsed;
        }

        if (_viewModel.ActiveBrushTool == EditCanvasTool.CloneStamp && _cloneSourcePoint is PixelPoint sp && EditTileImage.ActualWidth > 1)
        {
            int rx = _viewModel.EditRepeatH ? _viewModel.EditTileCountX : 1;
            int ry = _viewModel.EditRepeatV ? _viewModel.EditTileCountY : 1;
            var origin = EditTileImage.TranslatePoint(new Point(0, 0), BrushOverlayCanvas);
            double tileW = EditTileImage.ActualWidth / rx;
            double tileH = EditTileImage.ActualHeight / ry;
            double sx = origin.X + (sp.X / _srcWidth) * tileW;
            double sy = origin.Y + (sp.Y / _srcHeight) * tileH;
            CloneSourceReticle.Width = dia;
            CloneSourceReticle.Height = dia;
            Canvas.SetLeft(CloneSourceReticle, sx - dia * 0.5);
            Canvas.SetTop(CloneSourceReticle, sy - dia * 0.5);
            CloneSourceReticle.Visibility = Visibility.Visible;
        }
        else
        {
            CloneSourceReticle.Visibility = Visibility.Collapsed;
        }
    }

    private EditBrushSettings CurrentBrushSettings() => new(
        _viewModel.BrushSize,
        _viewModel.BrushHardness,
        _viewModel.BrushOpacity,
        _viewModel.BrushWrapEdges,
        _viewModel.CloneSampleMode);

    private void EditTileImage_MouseLeftButtonDown(object sender, MouseButtonEventArgs e)
    {
        if (_layerStack is null || _viewModel.ActiveBrushTool == EditCanvasTool.NavigateOrPins) return;
        var pt = TryMapMouseToImagePixel(e);
        if (pt is null) return;

        bool altPressed = (Keyboard.Modifiers & ModifierKeys.Alt) == ModifierKeys.Alt;
        if (_viewModel.ActiveBrushTool == EditCanvasTool.CloneStamp && (_viewModel.PickingCloneSource || altPressed))
        {
            _cloneSourcePoint = pt.Value;
            _viewModel.PickingCloneSource = false;
            UpdateBrushReticles(e.GetPosition(BrushOverlayCanvas));
            _viewModel.Status = $"Clone source set at ({pt.Value.X:0}, {pt.Value.Y:0})";
            return;
        }

        var active = _layerStack.GetActiveLayer();
        if (active is null || active.Locked)
        {
            _viewModel.Status = "Selected layer is locked. Unlock before painting.";
            return;
        }
        if (_viewModel.ActiveBrushTool == EditCanvasTool.CloneStamp && _cloneSourcePoint is null)
        {
            _viewModel.Status = "Pick a Clone Stamp source point first (Alt+Click or Pick Clone Source button).";
            return;
        }

        _strokePreStack = _layerStack.Clone();
        _strokeLayerId = active.Id;
        _strokeSourcePoint = _cloneSourcePoint;
        _strokePoints.Clear();
        _strokePoints.Add(pt.Value);
        EditTileImage.CaptureMouse();
        ApplyCurrentStrokePreview();
    }

    private void EditTileImage_MouseMove(object sender, MouseEventArgs e)
    {
        UpdateBrushReticles(e.GetPosition(BrushOverlayCanvas));
        if (_strokePreStack is null || _strokeLayerId is null) return;
        var pt = TryMapMouseToImagePixel(e);
        if (pt is null) return;
        _strokePoints.Add(pt.Value);
        ApplyCurrentStrokePreview();
    }

    private void EditTileImage_MouseLeftButtonUp(object sender, MouseButtonEventArgs e)
    {
        if (_strokePreStack is null || _strokeLayerId is null || _layerStack is null) return;
        if (EditTileImage.IsMouseCaptured) EditTileImage.ReleaseMouseCapture();
        var pre = _strokePreStack;
        string label = _viewModel.ActiveBrushTool == EditCanvasTool.Eraser ? "Eraser stroke" : "Clone Stamp stroke";
        _strokePreStack = null;
        _strokeLayerId = null;
        _strokePoints.Clear();
        CommitLayerSnapshot(pre, label);
        RefreshEditPreviewBitmap();
        _viewModel.Status = $"{label} applied (Rev {_viewModel.SourceRevision})";
    }

    private void EditTileImage_MouseLeave(object sender, MouseEventArgs e)
    {
        if (_strokePreStack is null) UpdateBrushReticles(null);
    }

    private void CancelActiveStroke()
    {
        if (_strokePreStack is null) return;
        if (EditTileImage.IsMouseCaptured) EditTileImage.ReleaseMouseCapture();
        _layerStack = _strokePreStack;
        _strokePreStack = null;
        _strokeLayerId = null;
        _strokePoints.Clear();
        RefreshEditPreviewBitmap();
        _viewModel.Status = "Stroke cancelled";
    }

    private void ApplyCurrentStrokePreview()
    {
        if (_strokePreStack is null || _strokeLayerId is null) return;
        var working = _strokePreStack.Clone();
        var brush = CurrentBrushSettings();
        var res = _viewModel.ActiveBrushTool == EditCanvasTool.Eraser
            ? working.ApplyEraserStroke(_strokeLayerId, _strokePoints, brush)
            : working.ApplyCloneStampStroke(_strokeLayerId, _strokePoints, _strokeSourcePoint ?? _strokePoints[0], brush);
        if (res.Ok)
        {
            _layerStack = working;
            RefreshEditPreviewBitmap();
        }
    }

    private void EditRepeat_Changed(object sender, RoutedEventArgs e)
    {
        if (!IsInitialized || EditRepeatHCheck is null || EditRepeatVCheck is null) return;
        _viewModel.EditRepeatH = EditRepeatHCheck.IsChecked == true;
        _viewModel.EditRepeatV = EditRepeatVCheck.IsChecked == true;
        RefreshEditPreviewBitmap();
    }

    private void EditBackdrop_SelectionChanged(object sender, SelectionChangedEventArgs e)
    {
        if (!IsInitialized) return;
        ApplyEditBackdropSelection();
    }

    private void ApplyEditBackdropSelection()
    {
        if (EditBackdropCombo?.SelectedItem is not ComboBoxItem item || EditPreviewHost is null) return;
        var mode = item.Tag?.ToString() ?? "checker";
        _viewModel.EditBackdrop = mode;
        EditPreviewHost.Background = mode switch
        {
            "grey" => new SolidColorBrush(Color.FromRgb(0x6B, 0x72, 0x80)),
            "dark" => new SolidColorBrush(Color.FromRgb(0x14, 0x17, 0x1C)),
            "light" => new SolidColorBrush(Color.FromRgb(0xE5, 0xE7, 0xEB)),
            _ => BuildCheckerBrush()
        };
    }

    private static DrawingBrush BuildCheckerBrush()
    {
        var group = new DrawingGroup();
        group.Children.Add(new GeometryDrawing(new SolidColorBrush(Color.FromRgb(0x28, 0x2D, 0x35)), null, new RectangleGeometry(new Rect(0, 0, 16, 16))));
        var g2 = new GeometryGroup();
        g2.Children.Add(new RectangleGeometry(new Rect(0, 0, 8, 8)));
        g2.Children.Add(new RectangleGeometry(new Rect(8, 8, 8, 8)));
        group.Children.Add(new GeometryDrawing(new SolidColorBrush(Color.FromRgb(0x3B, 0x42, 0x4E)), null, g2));
        return new DrawingBrush(group) { TileMode = TileMode.Tile, Viewport = new Rect(0, 0, 20, 20), ViewportUnits = BrushMappingMode.Absolute };
    }

    private void TogglePins_Changed(object sender, RoutedEventArgs e)
    {
        if (!IsInitialized || PinCanvas is null || TogglePinsCheck is null) return;
        PinCanvas.Visibility = TogglePinsCheck.IsChecked == true ? Visibility.Visible : Visibility.Collapsed;
        UpdatePinVisuals();
    }

    private Rect GetRenderedEditImageBounds()
    {
        if (PinCanvas is null || PinCanvas.ActualWidth <= 1 || PinCanvas.ActualHeight <= 1) return Rect.Empty;
        if (EditTileImage is not null && EditTileImage.ActualWidth > 1 && EditTileImage.ActualHeight > 1)
        {
            var topLeft = EditTileImage.TranslatePoint(new Point(0, 0), PinCanvas);
            return new Rect(topLeft.X, topLeft.Y, EditTileImage.ActualWidth, EditTileImage.ActualHeight);
        }
        return new Rect(0, 0, PinCanvas.ActualWidth, PinCanvas.ActualHeight);
    }

    private void PinThumb_DragDelta(object sender, DragDeltaEventArgs e)
    {
        var bounds = GetRenderedEditImageBounds();
        if (sender is not Thumb t || bounds.IsEmpty || bounds.Width <= 1 || bounds.Height <= 1) return;
        double dx = e.HorizontalChange / bounds.Width;
        double dy = e.VerticalChange / bounds.Height;
        switch (t.Tag?.ToString())
        {
            case "TL": _pinTL = new(Math.Clamp(_pinTL.X + dx, -0.05, 1.05), Math.Clamp(_pinTL.Y + dy, -0.05, 1.05)); break;
            case "TR": _pinTR = new(Math.Clamp(_pinTR.X + dx, -0.05, 1.05), Math.Clamp(_pinTR.Y + dy, -0.05, 1.05)); break;
            case "BR": _pinBR = new(Math.Clamp(_pinBR.X + dx, -0.05, 1.05), Math.Clamp(_pinBR.Y + dy, -0.05, 1.05)); break;
            case "BL": _pinBL = new(Math.Clamp(_pinBL.X + dx, -0.05, 1.05), Math.Clamp(_pinBL.Y + dy, -0.05, 1.05)); break;
        }
        UpdatePinVisuals();
    }

    private void UpdatePinVisuals()
    {
        var bounds = GetRenderedEditImageBounds();
        if (bounds.IsEmpty) return;
        Point P(NormalizedPoint n) => new(bounds.X + n.X * bounds.Width, bounds.Y + n.Y * bounds.Height);
        var pts = new[] { P(_pinTL), P(_pinTR), P(_pinBR), P(_pinBL) };
        PinPolygon.Points = new PointCollection(pts);
        Thumb[] thumbs = { PinTL, PinTR, PinBR, PinBL };
        for (int i = 0; i < 4; i++)
        {
            Canvas.SetLeft(thumbs[i], pts[i].X - 11);
            Canvas.SetTop(thumbs[i], pts[i].Y - 11);
        }
        var res = PerspectivePinEngine.ValidateQuad(_pinTL, _pinTR, _pinBR, _pinBL);
        PinValidationText.Text = res.IsValid ? "Valid planar quad ready to rectify." : res.Reason;
    }

    private void ResetPins_Click(object sender, RoutedEventArgs e)
    {
        _pinTL = new(0.12, 0.12);
        _pinTR = new(0.88, 0.12);
        _pinBR = new(0.88, 0.88);
        _pinBL = new(0.12, 0.88);
        if (_originalBgra is not null && _layerStack is not null)
        {
            var before = _layerStack.Clone();
            _layerStack = EditLayerStack.Create((byte[])_originalBgra.Clone(), _srcWidth, _srcHeight, "Base Texture");
            CommitLayerSnapshot(before, "Reset pins & source");
            RefreshLayerListUi();
        }
        RefreshEditPreviewBitmap();
    }

    private void ApplyPins_Click(object sender, RoutedEventArgs e)
    {
        if (_originalBgra is null || _layerStack is null) { _viewModel.Status = "Open an image first."; return; }
        var check = PerspectivePinEngine.ValidateQuad(_pinTL, _pinTR, _pinBR, _pinBL);
        if (!check.IsValid) { PinValidationText.Text = check.Reason; return; }
        try
        {
            var before = _layerStack.Clone();
            bool transparentOut = PinTransparentOutsideCheck.IsChecked == true;
            var rectified = PerspectivePinEngine.RectifyBgra32(
                _originalBgra, _srcWidth, _srcHeight,
                _pinTL, _pinTR, _pinBR, _pinBL,
                _srcWidth, _srcHeight, transparentOut);
            _layerStack = EditLayerStack.Create(rectified, _srcWidth, _srcHeight, "Rectified Base");
            CommitLayerSnapshot(before, "Apply Perspective Pins");
            RefreshEditPreviewBitmap();
            RefreshLayerListUi();
            SendCompositeToPbr_Click(this, new RoutedEventArgs());
            _viewModel.Status = "Perspective Pins rectified via 3×3 planar homography.";
        }
        catch (Exception ex) { _viewModel.Status = "Rectification failed: " + ex.Message; }
    }

    private void PomControl_Changed(object sender, RoutedEventArgs e) { if (IsInitialized) SendReliefState(); }
    private void PomSlider_ValueChanged(object sender, RoutedPropertyChangedEventArgs<double> e) { if (IsInitialized) SendReliefState(); }
    private void PomQuality_SelectionChanged(object sender, SelectionChangedEventArgs e) { if (IsInitialized) SendReliefState(); }

    private void SendReliefState()
    {
        if (PomEnabledCheck is null || PomDepthSlider is null || PomMidpointSlider is null || PomQualityCombo is null) return;
        _viewModel.ReliefEnabled = PomEnabledCheck.IsChecked == true;
        _viewModel.ReliefDepth = PomDepthSlider.Value;
        _viewModel.ReliefMidpoint = PomMidpointSlider.Value;
        if (PomQualityCombo.SelectedItem is ComboBoxItem q) _viewModel.ReliefQuality = q.Tag?.ToString() ?? "medium";
        if (_previewReady && _bridge is not null)
        {
            _bridge.Send(new PreviewMessage(
                1, "setRelief",
                ReliefEnabled: _viewModel.ReliefEnabled,
                ReliefDepth: _viewModel.ReliefDepth,
                ReliefMidpoint: _viewModel.ReliefMidpoint,
                ReliefQuality: _viewModel.ReliefQuality));
        }
    }

    private void GeoSphere_Click(object sender, RoutedEventArgs e) { _viewModel.Geometry = "sphere"; SendGeometryState(); }
    private void GeoCube_Click(object sender, RoutedEventArgs e) { _viewModel.Geometry = "cube"; SendGeometryState(); }
    private void GeoPlane_Click(object sender, RoutedEventArgs e) { _viewModel.Geometry = "plane"; SendGeometryState(); }
    private void ToggleProjection_Click(object sender, RoutedEventArgs e)
    {
        _viewModel.Projection = _viewModel.Projection == "perspective" ? "orthographic" : "perspective";
        SendGeometryState();
    }

    private void PbrUvTiling_SelectionChanged(object sender, SelectionChangedEventArgs e)
    {
        if (!IsInitialized || PbrUvTilingCombo is null) return;
        if (PbrUvTilingCombo.SelectedItem is ComboBoxItem item && int.TryParse(item.Tag?.ToString(), out int t))
        {
            _viewModel.PbrUvTiling = t;
            SendGeometryState();
        }
    }

    private void SendGeometryState()
    {
        if (_previewReady && _bridge is not null)
        {
            _bridge.Send(new PreviewMessage(
                1, "setGeometry",
                Geometry: _viewModel.Geometry,
                Projection: _viewModel.Projection,
                UvTiling: _viewModel.PbrUvTiling));
        }
    }

    private void StudioMode_Click(object sender, RoutedEventArgs e) => SetPreviewMode("studio");
    private void MatCapMode_Click(object sender, RoutedEventArgs e) => SetPreviewMode("matcap");
    private void HdriMode_Click(object sender, RoutedEventArgs e) => SetPreviewMode("hdri");

    private void SetPreviewMode(string mode)
    {
        _viewModel.PreviewMode = mode;
        if (_previewReady && _bridge is not null)
            _bridge.Send(new PreviewMessage(1, "setPreviewMode", Mode: mode));
        UpdateEnvironmentStatusText();
        _viewModel.Status = mode switch
        {
            "matcap" => _viewModel.HasMatCap
                ? $"MatCap mode active · {_viewModel.MatCapName}"
                : "MatCap mode selected (no MatCap loaded · Studio lighting fallback active)",
            "hdri" => _viewModel.HasHdri
                ? $"HDRI prefiltered reflection active · {_viewModel.HdriName}"
                : "HDRI mode selected (no HDRI loaded · Studio lighting fallback active)",
            _ => "Studio 3-point lighting preview selected"
        };
    }

    private async void LoadMatCap_Click(object sender, RoutedEventArgs e)
    {
        var dialog = new OpenFileDialog
        {
            Title = "Load local MatCap sphere texture",
            Filter = "Supported images|*.png;*.jpg;*.jpeg;*.webp;*.bmp;*.gif;*.tif;*.tiff",
            CheckFileExists = true,
            Multiselect = false
        };
        if (dialog.ShowDialog(this) != true) return;

        try
        {
            var fileInfo = new FileInfo(dialog.FileName);
            if (fileInfo.Length <= 0 || fileInfo.Length > ImageSignatureValidator.MaxSourceBytes)
                throw new InvalidDataException("MatCap image must be non-empty and no larger than 32 MiB.");

            byte[] bytes = await File.ReadAllBytesAsync(dialog.FileName);
            var sig = ImageSignatureValidator.ValidateEncodedBytes(bytes, dialog.FileName);
            if (!sig.IsValid || sig.MimeType is null)
                throw new InvalidDataException(sig.Reason);

            var decoded = MaterialPackageCodec.DecodeImageBytesToBgra32(bytes);
            _activeMatCapDataUrl = $"data:{sig.MimeType};base64,{Convert.ToBase64String(bytes)}";
            _viewModel.HasMatCap = true;
            _viewModel.MatCapName = $"{Path.GetFileName(dialog.FileName)} ({decoded.Width}×{decoded.Height})";
            if (ClearMatCapButton is not null) ClearMatCapButton.IsEnabled = true;

            _viewModel.PreviewMode = "matcap";
            if (_previewReady && _bridge is not null)
            {
                _bridge.Send(new PreviewMessage(
                    1,
                    "setEnvironment",
                    Mode: "matcap",
                    MatCapDataUrl: _activeMatCapDataUrl,
                    EnvRotationDeg: _viewModel.EnvRotationDeg,
                    EnvExposure: _viewModel.EnvExposure,
                    EnvIntensity: _viewModel.EnvIntensity));
                _bridge.Send(new PreviewMessage(1, "setPreviewMode", Mode: "matcap"));
            }

            UpdateEnvironmentStatusText();
            _viewModel.Status = $"Loaded local MatCap asset · {_viewModel.MatCapName}";
        }
        catch (Exception ex) when (ex is IOException or UnauthorizedAccessException or InvalidDataException or NotSupportedException)
        {
            _viewModel.Status = "Could not load MatCap: " + ex.Message;
        }
    }

    private void ClearMatCap_Click(object sender, RoutedEventArgs e)
    {
        _activeMatCapDataUrl = null;
        _viewModel.HasMatCap = false;
        _viewModel.MatCapName = "None loaded (Studio fallback active)";
        if (ClearMatCapButton is not null) ClearMatCapButton.IsEnabled = false;
        if (_previewReady && _bridge is not null)
        {
            _bridge.Send(new PreviewMessage(1, "setEnvironment", ClearMatCap: true));
        }
        UpdateEnvironmentStatusText();
        _viewModel.Status = "Cleared MatCap texture · Studio lighting fallback restored";
    }

    private async void LoadHdri_Click(object sender, RoutedEventArgs e)
    {
        var dialog = new OpenFileDialog
        {
            Title = "Load local equirectangular environment image (HDRI / LDR 2:1 panorama)",
            Filter = "Supported images|*.png;*.jpg;*.jpeg;*.webp;*.bmp;*.gif;*.tif;*.tiff",
            CheckFileExists = true,
            Multiselect = false
        };
        if (dialog.ShowDialog(this) != true) return;

        try
        {
            var fileInfo = new FileInfo(dialog.FileName);
            if (fileInfo.Length <= 0 || fileInfo.Length > ImageSignatureValidator.MaxSourceBytes)
                throw new InvalidDataException("Environment image must be non-empty and no larger than 32 MiB.");

            byte[] bytes = await File.ReadAllBytesAsync(dialog.FileName);
            var sig = ImageSignatureValidator.ValidateEncodedBytes(bytes, dialog.FileName);
            if (!sig.IsValid || sig.MimeType is null)
                throw new InvalidDataException(sig.Reason);

            var decoded = MaterialPackageCodec.DecodeImageBytesToBgra32(bytes);
            _activeHdriDataUrl = $"data:{sig.MimeType};base64,{Convert.ToBase64String(bytes)}";
            _viewModel.HasHdri = true;
            _viewModel.HdriName = $"{Path.GetFileName(dialog.FileName)} ({decoded.Width}×{decoded.Height})";
            if (ClearHdriButton is not null) ClearHdriButton.IsEnabled = true;

            _viewModel.PreviewMode = "hdri";
            if (_previewReady && _bridge is not null)
            {
                _bridge.Send(new PreviewMessage(
                    1,
                    "setEnvironment",
                    Mode: "hdri",
                    HdriDataUrl: _activeHdriDataUrl,
                    EnvRotationDeg: _viewModel.EnvRotationDeg,
                    EnvExposure: _viewModel.EnvExposure,
                    EnvIntensity: _viewModel.EnvIntensity));
                _bridge.Send(new PreviewMessage(1, "setPreviewMode", Mode: "hdri"));
            }

            UpdateEnvironmentStatusText();
            _viewModel.Status = $"Loaded local equirectangular environment · prefiltering roughness mip chain";
        }
        catch (Exception ex) when (ex is IOException or UnauthorizedAccessException or InvalidDataException or NotSupportedException)
        {
            _viewModel.Status = "Could not load environment image: " + ex.Message;
        }
    }

    private void ClearHdri_Click(object sender, RoutedEventArgs e)
    {
        _activeHdriDataUrl = null;
        _viewModel.HasHdri = false;
        _viewModel.HdriName = "None loaded (Studio fallback active)";
        if (ClearHdriButton is not null) ClearHdriButton.IsEnabled = false;
        if (_previewReady && _bridge is not null)
        {
            _bridge.Send(new PreviewMessage(1, "setEnvironment", ClearHdri: true));
        }
        UpdateEnvironmentStatusText();
        _viewModel.Status = "Cleared environment image · Studio lighting fallback restored";
    }

    private void EnvSlider_ValueChanged(object sender, RoutedPropertyChangedEventArgs<double> e)
    {
        if (!IsInitialized) return;
        SyncEnvironmentSliderLabels();
        if (_previewReady && _bridge is not null)
        {
            _bridge.Send(new PreviewMessage(
                1,
                "setEnvironment",
                EnvRotationDeg: _viewModel.EnvRotationDeg,
                EnvExposure: _viewModel.EnvExposure,
                EnvIntensity: _viewModel.EnvIntensity));
        }
    }

    private void SyncEnvironmentSliderLabels()
    {
        if (EnvRotationSlider is null || EnvExposureSlider is null || EnvIntensitySlider is null) return;
        _viewModel.EnvRotationDeg = EnvRotationSlider.Value;
        _viewModel.EnvExposure = EnvExposureSlider.Value;
        _viewModel.EnvIntensity = EnvIntensitySlider.Value;
        if (EnvRotationLabel is not null) EnvRotationLabel.Text = $"Rot: {_viewModel.EnvRotationDeg:0}°";
        if (EnvExposureLabel is not null) EnvExposureLabel.Text = $"Exp: {_viewModel.EnvExposure:0.00}";
        if (EnvIntensityLabel is not null) EnvIntensityLabel.Text = $"Int: {_viewModel.EnvIntensity:0.00}";
    }

    private void UpdateEnvironmentStatusText()
    {
        if (EnvAssetStatusText is null) return;
        EnvAssetStatusText.Text = _viewModel.PreviewMode switch
        {
            "matcap" => _viewModel.HasMatCap
                ? $"Active MatCap: {_viewModel.MatCapName}"
                : "MatCap selected · no MatCap image loaded yet (using Studio fallback).",
            "hdri" => _viewModel.HasHdri
                ? $"Active HDRI (roughness-prefiltered): {_viewModel.HdriName}"
                : "HDRI selected · no equirectangular image loaded yet (using Studio fallback).",
            _ => (_viewModel.HasMatCap || _viewModel.HasHdri)
                ? $"Studio lighting active · MatCap: {(_viewModel.HasMatCap ? _viewModel.MatCapName : "None")} · HDRI: {(_viewModel.HasHdri ? _viewModel.HdriName : "None")}"
                : "Studio 3-point lighting · no custom MatCap or HDRI loaded."
        };
    }

    private void PbrParameter_Changed(object sender, RoutedEventArgs e)
    {
        if (!IsInitialized) return;
        SchedulePbrGeneration();
    }

    private void PbrParameter_SelectionChanged(object sender, SelectionChangedEventArgs e)
    {
        if (!IsInitialized) return;
        if (e.Source is ComboBox) SchedulePbrGeneration();
    }

    private void SchedulePbrGeneration()
    {
        if (_activeBgra is null || _pbrRefreshTimer is null) return;
        _pbrRefreshTimer.Stop();
        _pbrRefreshTimer.Start();
        _viewModel.Status = "PBR settings changed · generation queued";
    }

    private PbrGenerationSettings ReadPbrSettings()
    {
        string TagOf(ComboBox combo, string fallback) =>
            (combo.SelectedItem as ComboBoxItem)?.Tag?.ToString() ?? fallback;
        return new PbrGenerationSettings(
            InputBlack: ColorInputBlack.Value, InputWhite: ColorInputWhite.Value,
            Gamma: ColorGamma.Value, OutputBlack: ColorOutputBlack.Value,
            OutputWhite: ColorOutputWhite.Value, HueShift: ColorHue.Value,
            Saturation: ColorSaturation.Value, Lightness: ColorLightness.Value,
            NormalStrength: NormalStrength.Value, NormalDetail: NormalDetail.Value,
            NormalSmoothing: NormalSmoothing.Value, NormalContrast: NormalContrast.Value,
            InvertNormalGreen: NormalInvertGreen.IsChecked == true,
            DirectXNormal: TagOf(NormalConventionCombo, "opengl") == "directx",
            UseSobel: TagOf(NormalOperatorCombo, "scharr") == "sobel",
            HeightScale: HeightScale.Value, HeightMidpoint: HeightMidpoint.Value,
            HeightBlackLevel: HeightBlack.Value, HeightWhiteLevel: HeightWhite.Value,
            HeightContrast: HeightContrast.Value, HeightBrightness: HeightBrightness.Value,
            HeightSmoothing: HeightSmoothing.Value, HeightDetail: HeightDetail.Value,
            InvertHeight: HeightInvert.IsChecked == true,
            BaseRoughness: RoughBase.Value, RoughnessContrast: RoughContrast.Value,
            RoughnessFineVariation: RoughFine.Value, RoughnessLargeVariation: RoughLarge.Value,
            HighlightBehavior: RoughHighlight.Value, RoughnessSmoothing: RoughSmoothing.Value,
            InvertRoughness: RoughInvert.IsChecked == true,
            MetallicAmount: MetalAmount.Value, MetallicMaskStrength: MetalMask.Value,
            MetallicThreshold: MetalThreshold.Value, MetallicContrast: MetalContrast.Value,
            MetallicVariation: MetalVariation.Value);
    }

    private async void GeneratePbr_Click(object sender, RoutedEventArgs e)
    {
        _pbrRefreshTimer?.Stop();
        await RegeneratePbrMapsAsync();
    }

    private async Task RegeneratePbrMapsAsync()
    {
        if (_activeBgra is null || _srcWidth <= 0 || _srcHeight <= 0)
        {
            _viewModel.Status = "Open or capture a texture before generating PBR maps.";
            return;
        }

        int token = Interlocked.Increment(ref _pbrGenerationToken);
        byte[] source = (byte[])_activeBgra.Clone();
        var settings = ReadPbrSettings();
        int width = _srcWidth, height = _srcHeight;
        _viewModel.Status = $"Generating five PBR maps from {width}×{height} source pixels…";
        try
        {
            var maps = await Task.Run(() => PbrMapGenerator.Generate(source, width, height, settings));
            if (token != Volatile.Read(ref _pbrGenerationToken)) return;
            _activePbrMaps = maps;
            ShowSelectedMapPreview();
            SendGeneratedMapsToPreview(maps);
            _viewModel.Status = $"PBR maps ready · {width}×{height} · Base Color graded separately · {maps.NormalConvention} normals";
        }
        catch (Exception ex)
        {
            if (token == Volatile.Read(ref _pbrGenerationToken))
                _viewModel.Status = "PBR map generation failed: " + ex.Message;
        }
    }

    private static BitmapSource MapToBitmap(byte[] bgra, int width, int height)
    {
        var bitmap = BitmapSource.Create(width, height, 96, 96, PixelFormats.Bgra32, null, bgra, width * 4);
        bitmap.Freeze();
        return bitmap;
    }

    private void ShowSelectedMapPreview()
    {
        if (_activePbrMaps is null || Map2DPreview is null) return;
        string channel = _viewModel.Channel;
        byte[] pixels = channel switch
        {
            "Normal" => _activePbrMaps.Normal,
            "Height" => _activePbrMaps.HeightMap,
            "Roughness" => _activePbrMaps.Roughness,
            "Metallic" => _activePbrMaps.Metallic,
            _ => _activePbrMaps.BaseColor
        };
        Map2DPreview.Source = MapToBitmap(pixels, _activePbrMaps.Width, _activePbrMaps.Height);
        MapPreviewLabel.Text = $"{channel} · {_activePbrMaps.Width}×{_activePbrMaps.Height} · 2D map preview";
    }

    private static (byte[] pixels, int width, int height) ResizePreviewMap(byte[] source, int width, int height, int maximumEdge = 1024)
    {
        double scale = Math.Min(1.0, maximumEdge / (double)Math.Max(width, height));
        int targetWidth = Math.Max(1, (int)Math.Round(width * scale));
        int targetHeight = Math.Max(1, (int)Math.Round(height * scale));
        if (targetWidth == width && targetHeight == height) return ((byte[])source.Clone(), width, height);
        var output = new byte[targetWidth * targetHeight * 4];
        for (int y = 0; y < targetHeight; y++)
        for (int x = 0; x < targetWidth; x++)
        {
            double sx = (x + 0.5) * width / targetWidth - 0.5;
            double sy = (y + 0.5) * height / targetHeight - 0.5;
            int x0 = Math.Clamp((int)Math.Floor(sx), 0, width - 1);
            int y0 = Math.Clamp((int)Math.Floor(sy), 0, height - 1);
            int x1 = Math.Min(width - 1, x0 + 1), y1 = Math.Min(height - 1, y0 + 1);
            double tx = Math.Clamp(sx - Math.Floor(sx), 0, 1), ty = Math.Clamp(sy - Math.Floor(sy), 0, 1);
            int dst = (y * targetWidth + x) * 4;
            int p00 = (y0 * width + x0) * 4, p10 = (y0 * width + x1) * 4;
            int p01 = (y1 * width + x0) * 4, p11 = (y1 * width + x1) * 4;
            for (int c = 0; c < 4; c++)
            {
                double a = source[p00 + c] * (1 - tx) + source[p10 + c] * tx;
                double b = source[p01 + c] * (1 - tx) + source[p11 + c] * tx;
                output[dst + c] = (byte)Math.Clamp((int)Math.Round(a * (1 - ty) + b * ty), 0, 255);
            }
        }
        return (output, targetWidth, targetHeight);
    }

    private static string PngDataUrl(byte[] source, int width, int height)
    {
        var resized = ResizePreviewMap(source, width, height);
        return "data:image/png;base64," + Convert.ToBase64String(MaterialPackageCodec.EncodeBgra32ToPngBytes(resized.pixels, resized.width, resized.height));
    }

    private void SendGeneratedMapsToPreview(PbrMapSet maps)
    {
        if (!_previewReady || _bridge is null) return;
        _bridge.Send(new PreviewMessage(
            1, "setMaps",
            BaseColorDataUrl: PngDataUrl(maps.BaseColor, maps.Width, maps.Height),
            NormalDataUrl: PngDataUrl(maps.Normal, maps.Width, maps.Height),
            HeightDataUrl: PngDataUrl(maps.HeightMap, maps.Width, maps.Height),
            RoughnessDataUrl: PngDataUrl(maps.Roughness, maps.Width, maps.Height),
            MetallicDataUrl: PngDataUrl(maps.Metallic, maps.Width, maps.Height)));
    }

    private async void ExportPbrMaterial_Click(object sender, RoutedEventArgs e)
    {
        if (_activePbrMaps is null)
        {
            await RegeneratePbrMapsAsync();
            if (_activePbrMaps is null) return;
        }
        var dialog = new SaveFileDialog
        {
            Title = "Export five-map Seamless Studio material",
            Filter = "Seamless Material|*.ssmat|Standard ZIP|*.zip",
            FileName = Path.GetFileNameWithoutExtension(_viewModel.SourceName) + ".ssmat",
            AddExtension = true
        };
        if (dialog.ShowDialog(this) != true) return;
        try
        {
            var maps = _activePbrMaps;
            var settings = ReadPbrSettings();
            var metadata = new MaterialPackageMetadata(
                MaterialName: Path.GetFileNameWithoutExtension(dialog.FileName),
                SourceRevision: _viewModel.SourceRevision,
                MirrorSourceOffsetPx: (int)MirrorSourceInsetSlider.Value,
                MirrorBlendDistancePx: (int)MirrorBleedDistanceSlider.Value,
                MirrorOpacity: MirrorOpacitySlider.Value,
                MirrorSoftness: MirrorSoftnessSlider.Value,
                Geometry: _viewModel.Geometry,
                Projection: _viewModel.Projection,
                PreviewMode: _viewModel.PreviewMode,
                EnvRotationDeg: _viewModel.EnvRotationDeg,
                EnvExposure: _viewModel.EnvExposure,
                EnvIntensity: _viewModel.EnvIntensity);

            MaterialPackageCodec.WriteCanonicalPackage(
                dialog.FileName,
                maps,
                settings,
                metadata,
                _originalBgra,
                _srcWidth,
                _srcHeight);

            _viewModel.Status = $"Exported canonical five-map material package · {new FileInfo(dialog.FileName).Length / 1024:N0} KiB";
        }
        catch (Exception ex) { _viewModel.Status = "Material export failed: " + ex.Message; }
    }

    private async void ImportPbrMaterial_Click(object sender, RoutedEventArgs e)
    {
        var dialog = new OpenFileDialog
        {
            Title = "Import a Seamless Studio material package",
            Filter = "Seamless Material / ZIP|*.ssmat;*.zip|All files|*.*",
            CheckFileExists = true
        };
        if (dialog.ShowDialog(this) != true) return;
        try
        {
            PbrMapSet imported = await Task.Run(() => MaterialPackageCodec.ReadMaterialArchive(dialog.FileName));
            _activePbrMaps = imported;
            byte[] importSource = imported.OriginalSource ?? imported.BaseColor;
            _srcWidth = imported.OriginalSourceWidth > 0 ? imported.OriginalSourceWidth : imported.Width;
            _srcHeight = imported.OriginalSourceHeight > 0 ? imported.OriginalSourceHeight : imported.Height;
            _activeBgra = (byte[])importSource.Clone();
            _originalBgra = (byte[])importSource.Clone();
            _layerStack = EditLayerStack.Create(_activeBgra, _srcWidth, _srcHeight, "Imported Original Source");
            _viewModel.SourceName = Path.GetFileName(dialog.FileName);
            _viewModel.Dimensions = $"{_srcWidth} × {_srcHeight} px source · {imported.Width} × {imported.Height} px PBR maps";
            SaveProjectMenuItem.IsEnabled = true;
            RefreshEditPreviewBitmap();
            RefreshLayerListUi();
            PushInitialHistory();
            ShowSelectedMapPreview();
            SendGeneratedMapsToPreview(imported);
            _viewModel.Status = imported.OriginalSource is null
                ? "Imported five-map material package. No embedded original was present; source editing starts from Base Color."
                : "Imported five-map material package with preserved original source and independent Base Color.";
        }
        catch (Exception ex) { _viewModel.Status = "Material import failed: " + ex.Message; }
    }

    private void ChannelTabs_SelectionChanged(object sender, SelectionChangedEventArgs e)
    {
        if (!IsInitialized || e.Source != ChannelTabs || ChannelTabs.SelectedItem is not TabItem tab) return;
        _viewModel.Channel = tab.Header?.ToString() ?? "Base Color";
        ShowSelectedMapPreview();
    }

    private void Appearance_Click(object sender, RoutedEventArgs e)
    {
        var win = new AppearanceWindow(_appearanceSettings, ApplyAppearance) { Owner = this };
        if (win.ShowDialog() == true)
        {
            ApplyAppearance(win.ResultingSettings);
            var preset = ThemeManager.GetPreset(win.ResultingSettings.ThemeId);
            _viewModel.Status = $"Theme updated to {preset.DisplayName} (PBR maps preserved without regeneration)";
        }
    }

    private void About_Click(object sender, RoutedEventArgs e)
    {
        MessageBox.Show(this, "Seamless Studio · PBR Material Editor\nCreated by Victory Mino\nIndependent Windows WPF + WebGL2 + POM application.",
            "About Seamless Studio", MessageBoxButton.OK, MessageBoxImage.Information);
    }
}