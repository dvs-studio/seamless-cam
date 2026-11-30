using System.IO;
using System.Text.Json;
using System.Windows;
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

    public MainWindow()
    {
        InitializeComponent();
        DataContext = _viewModel;
        SourceName.DataContext = _viewModel;
        SourceName.SetBinding(System.Windows.Controls.TextBlock.TextProperty, "SourceName");
        SourceDimensions.SetBinding(System.Windows.Controls.TextBlock.TextProperty, "Dimensions");
        StatusText.SetBinding(System.Windows.Controls.TextBlock.TextProperty, "Status");
        Loaded += MainWindow_Loaded;
        Closed += (_, _) => _bridge?.Dispose();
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
                RendererStatus.Text = "Local WebGL preview loaded";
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
        if (!_previewReady || _bridge is null)
        {
            _viewModel.Status = "Wait for the local preview to finish loading.";
            return;
        }

        var dialog = new OpenFileDialog
        {
            Title = "Open a local material texture",
            Filter = "Supported images|*.png;*.jpg;*.jpeg;*.webp|PNG image|*.png|JPEG image|*.jpg;*.jpeg|WebP image|*.webp|All files|*.*",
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
            var mime = DetectImageMime(bytes);
            if (mime is null)
                throw new InvalidDataException("The file signature is not a supported PNG, JPEG or WebP image.");

            var dataUrl = $"data:{mime};base64,{Convert.ToBase64String(bytes)}";
            _bridge.Send(new PreviewMessage(1, "loadImage", DataUrl: dataUrl, FileName: Path.GetFileName(dialog.FileName)));
            _viewModel.SourceName = Path.GetFileName(dialog.FileName);
            _viewModel.Dimensions = "Image sent to local preview · dimensions pending";
            _viewModel.Status = "Loaded local image bytes · no upload or network request";
        }
        catch (Exception ex) when (ex is IOException or UnauthorizedAccessException or InvalidDataException)
        {
            _viewModel.Status = "Could not open image: " + ex.Message;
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
            "matcap" => "MatCap preview mode · local preview approximation",
            "hdri" => "Environment preview mode · roughness prefiltering is a future feature",
            _ => "Studio lighting preview selected"
        };
    }

    private void ChannelTabs_SelectionChanged(object sender, System.Windows.Controls.SelectionChangedEventArgs e)
    {
        if (e.Source != ChannelTabs || ChannelTabs.SelectedItem is not System.Windows.Controls.TabItem tab) return;
        _viewModel.Channel = tab.Header?.ToString() ?? "Base Color";
        MapDimensions.Text = "Map generation is not yet implemented in this scaffold.";
    }

    private void Appearance_Click(object sender, RoutedEventArgs e)
    {
        MessageBox.Show(this,
            "The five Material theme presets and artwork skin are specified for this product. The native theme editor will be implemented with the full settings panel.",
            "Appearance", MessageBoxButton.OK, MessageBoxImage.Information);
    }

    private void About_Click(object sender, RoutedEventArgs e)
    {
        MessageBox.Show(this, "Seamless Studio · PBR Material Editor\nCreated by Victory Mino\nIndependent Windows application scaffold.",
            "About Seamless Studio", MessageBoxButton.OK, MessageBoxImage.Information);
    }
}