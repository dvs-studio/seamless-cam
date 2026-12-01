using System.IO;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Controls.Primitives;
using System.Windows.Media;
using System.Windows.Media.Imaging;
using Microsoft.Web.WebView2.Core;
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

    private byte[]? _originalBgra;
    private byte[]? _activeBgra;
    private int _srcWidth;
    private int _srcHeight;

    private NormalizedPoint _pinTL = new(0.12, 0.12);
    private NormalizedPoint _pinTR = new(0.88, 0.12);
    private NormalizedPoint _pinBR = new(0.88, 0.88);
    private NormalizedPoint _pinBL = new(0.12, 0.88);

    public MainWindow()
    {
        InitializeComponent();
        DataContext = _viewModel;
        SourceName.DataContext = _viewModel;
        SourceName.SetBinding(TextBlock.TextProperty, "SourceName");
        SourceDimensions.SetBinding(TextBlock.TextProperty, "Dimensions");
        StatusText.SetBinding(TextBlock.TextProperty, "Status");
        Loaded += MainWindow_Loaded;
        Closed += (_, _) => _bridge?.Dispose();
        EditPreviewHost.SizeChanged += (_, _) => UpdatePinVisuals();
        EditTileImage.SizeChanged += (_, _) => UpdatePinVisuals();
    }

    private async void MainWindow_Loaded(object sender, RoutedEventArgs e)
    {
        try
        {
            var previewRoot = Path.Combine(AppContext.BaseDirectory, "Assets", "Preview");
            if (!Directory.Exists(previewRoot))
                throw new DirectoryNotFoundException("The bundled local preview folder is missing.");

            await PreviewWeb.EnsureCoreWebView2Async();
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
                _previewReady = false;
                RendererStatus.Text = "Preview process stopped · restart preview";
            };
            _bridge = new PreviewBridge(core);
            _bridge.StatusReceived += (_, message) => Dispatcher.Invoke(() =>
            {
                RendererStatus.Text = message;
                if (message.StartsWith("Ready", StringComparison.OrdinalIgnoreCase)) _previewReady = true;
            });
            core.DOMContentLoaded += (_, _) => Dispatcher.Invoke(() =>
            {
                _previewReady = true;
                RendererStatus.Text = "Local WebGL2 + POM preview loaded";
            });
            core.Navigate($"https://{LocalHost}/index.html");
        }
        catch (Exception ex)
        {
            RendererStatus.Text = "Preview unavailable";
            _viewModel.Status = "WebView2 preview could not start: " + ex.Message;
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
            const long maxSourceBytes = 32L * 1024 * 1024;
            if (fileInfo.Length <= 0 || fileInfo.Length > maxSourceBytes)
                throw new InvalidDataException("Choose a non-empty image no larger than 32 MiB.");

            var bytes = await File.ReadAllBytesAsync(dialog.FileName);
            var mime = DetectImageMime(bytes)
                ?? throw new InvalidDataException("The file signature is not a supported PNG, JPEG, WebP, BMP, GIF or TIFF image.");

            DecodeBgraForEdit(bytes);
            RefreshEditPreviewBitmap();

            if (_previewReady && _bridge is not null)
            {
                var dataUrl = $"data:{mime};base64,{Convert.ToBase64String(bytes)}";
                _bridge.Send(new PreviewMessage(1, "loadImage", DataUrl: dataUrl, FileName: Path.GetFileName(dialog.FileName)));
            }
            _viewModel.SourceName = Path.GetFileName(dialog.FileName);
            _viewModel.Dimensions = $"{_srcWidth} × {_srcHeight} px (RGBA alpha preserved)";
            _viewModel.Status = "Loaded local image · no upload or network request";
        }
        catch (Exception ex) when (ex is IOException or UnauthorizedAccessException or InvalidDataException or NotSupportedException)
        {
            _viewModel.Status = "Could not open image: " + ex.Message;
        }
    }

    private void DecodeBgraForEdit(byte[] bytes)
    {
        using var ms = new MemoryStream(bytes);
        var decoder = BitmapDecoder.Create(ms, BitmapCreateOptions.PreservePixelFormat, BitmapCacheOption.OnLoad);
        var frame = decoder.Frames[0];
        var converted = new FormatConvertedBitmap(frame, PixelFormats.Bgra32, null, 0);
        _srcWidth = converted.PixelWidth;
        _srcHeight = converted.PixelHeight;
        int stride = _srcWidth * 4;
        var buf = new byte[_srcHeight * stride];
        converted.CopyPixels(buf, stride, 0);
        _originalBgra = buf;
        _activeBgra = (byte[])buf.Clone();
        _viewModel.PinOutWidth = _srcWidth;
        _viewModel.PinOutHeight = _srcHeight;
    }

    private void RefreshEditPreviewBitmap()
    {
        if (_activeBgra is null || _srcWidth <= 0 || _srcHeight <= 0) return;
        int rx = _viewModel.EditRepeatH ? _viewModel.EditTileCountX : 1;
        int ry = _viewModel.EditRepeatV ? _viewModel.EditTileCountY : 1;
        EditRepeatLabel.Text = (rx, ry) switch
        {
            (1, 1) => "EDIT PREVIEW · 1×1 SINGLE (PREVIEW ONLY)",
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
    }

    private void ExportTilePng_Click(object sender, RoutedEventArgs e)
    {
        if (_activeBgra is null) { _viewModel.Status = "Open an image before exporting."; return; }
        var dlg = new SaveFileDialog { Filter = "PNG Image|*.png", FileName = Path.GetFileNameWithoutExtension(_viewModel.SourceName) + "_edited.png" };
        if (dlg.ShowDialog(this) != true) return;
        var wb = new WriteableBitmap(_srcWidth, _srcHeight, 96, 96, PixelFormats.Bgra32, null);
        wb.WritePixels(new Int32Rect(0, 0, _srcWidth, _srcHeight), _activeBgra, _srcWidth * 4, 0);
        var enc = new PngBitmapEncoder();
        enc.Frames.Add(BitmapFrame.Create(wb));
        using var fs = File.Create(dlg.FileName);
        enc.Save(fs);
        _viewModel.Status = "Exported RGBA PNG preserving alpha";
    }

    private void EditRepeat_Changed(object sender, RoutedEventArgs e)
    {
        _viewModel.EditRepeatH = EditRepeatHCheck.IsChecked == true;
        _viewModel.EditRepeatV = EditRepeatVCheck.IsChecked == true;
        RefreshEditPreviewBitmap();
    }

    private void EditBackdrop_SelectionChanged(object sender, SelectionChangedEventArgs e)
    {
        if (EditBackdropCombo.SelectedItem is not ComboBoxItem item || EditPreviewHost is null) return;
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
        if (PinCanvas is null) return;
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
        if (_originalBgra is not null) _activeBgra = (byte[])_originalBgra.Clone();
        RefreshEditPreviewBitmap();
    }

    private void ApplyPins_Click(object sender, RoutedEventArgs e)
    {
        if (_originalBgra is null) { _viewModel.Status = "Open an image first."; return; }
        var check = PerspectivePinEngine.ValidateQuad(_pinTL, _pinTR, _pinBR, _pinBL);
        if (!check.IsValid) { PinValidationText.Text = check.Reason; return; }
        try
        {
            bool transparentOut = PinTransparentOutsideCheck.IsChecked == true;
            _activeBgra = PerspectivePinEngine.RectifyBgra32(
                _originalBgra, _srcWidth, _srcHeight,
                _pinTL, _pinTR, _pinBR, _pinBL,
                _srcWidth, _srcHeight, transparentOut);
            RefreshEditPreviewBitmap();
            if (_previewReady && _bridge is not null)
            {
                var wb = new WriteableBitmap(_srcWidth, _srcHeight, 96, 96, PixelFormats.Bgra32, null);
                wb.WritePixels(new Int32Rect(0, 0, _srcWidth, _srcHeight), _activeBgra, _srcWidth * 4, 0);
                var enc = new PngBitmapEncoder();
                enc.Frames.Add(BitmapFrame.Create(wb));
                using var ms = new MemoryStream();
                enc.Save(ms);
                var url = "data:image/png;base64," + Convert.ToBase64String(ms.ToArray());
                _bridge.Send(new PreviewMessage(1, "loadImage", DataUrl: url, FileName: _viewModel.SourceName));
            }
            _viewModel.Status = "Perspective Pins rectified via 3×3 planar homography.";
        }
        catch (Exception ex) { _viewModel.Status = "Rectification failed: " + ex.Message; }
    }

    private void PomControl_Changed(object sender, RoutedEventArgs e) => SendReliefState();
    private void PomSlider_ValueChanged(object sender, RoutedPropertyChangedEventArgs<double> e) => SendReliefState();
    private void PomQuality_SelectionChanged(object sender, SelectionChangedEventArgs e) => SendReliefState();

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

    private static string? DetectImageMime(ReadOnlySpan<byte> data)
    {
        if (data.Length >= 8 && data[..8].SequenceEqual(new byte[] { 137, 80, 78, 71, 13, 10, 26, 10 }))
            return "image/png";
        if (data.Length >= 3 && data[0] == 0xFF && data[1] == 0xD8 && data[2] == 0xFF)
            return "image/jpeg";
        if (data.Length >= 12 &&
            data[..4].SequenceEqual("RIFF"u8) && data.Slice(8, 4).SequenceEqual("WEBP"u8))
            return "image/webp";
        if (data.Length >= 2 && data[0] == (byte)'B' && data[1] == (byte)'M')
            return "image/bmp";
        if (data.Length >= 6 && data[..4].SequenceEqual("GIF8"u8))
            return "image/gif";
        if (data.Length >= 4 && ((data[0] == 'I' && data[1] == 'I' && data[2] == 42 && data[3] == 0) ||
            (data[0] == 'M' && data[1] == 'M' && data[2] == 0 && data[3] == 42)))
            return "image/tiff";
        return null;
    }

    private void StudioMode_Click(object sender, RoutedEventArgs e) => SetPreviewMode("studio");
    private void MatCapMode_Click(object sender, RoutedEventArgs e) => SetPreviewMode("matcap");
    private void HdriMode_Click(object sender, RoutedEventArgs e) => SetPreviewMode("hdri");

    private void SetPreviewMode(string mode)
    {
        _viewModel.PreviewMode = mode;
        if (_previewReady && _bridge is not null)
            _bridge.Send(new PreviewMessage(1, "setPreviewMode", Mode: mode));
        _viewModel.Status = mode switch
        {
            "matcap" => "MatCap preview mode · view-space normal approximation",
            "hdri" => "Environment preview mode · unprefiltered preview",
            _ => "Studio lighting preview selected"
        };
    }

    private void ChannelTabs_SelectionChanged(object sender, SelectionChangedEventArgs e)
    {
        if (e.Source != ChannelTabs || ChannelTabs.SelectedItem is not TabItem tab) return;
        _viewModel.Channel = tab.Header?.ToString() ?? "Base Color";
    }

    private void Appearance_Click(object sender, RoutedEventArgs e)
    {
        MessageBox.Show(this,
            "Theme presets and appearance skin remain isolated per PBR-WINDOWS UI guide.",
            "Appearance", MessageBoxButton.OK, MessageBoxImage.Information);
    }

    private void About_Click(object sender, RoutedEventArgs e)
    {
        MessageBox.Show(this, "Seamless Studio · PBR Material Editor\nCreated by Victory Mino\nIndependent Windows WPF + WebGL2 + POM application.",
            "About Seamless Studio", MessageBoxButton.OK, MessageBoxImage.Information);
    }
}