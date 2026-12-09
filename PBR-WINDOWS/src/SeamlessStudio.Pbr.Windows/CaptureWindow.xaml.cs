using System;
using System.IO;
using System.Linq;
using System.Net;
using System.Net.Http;
using System.Text.Json;
using System.Threading;
using System.Threading.Tasks;
using System.Windows;
using Microsoft.Web.WebView2.Core;

namespace SeamlessStudio.Pbr.Windows;

/// <summary>
/// Isolated capture surface. Camera permission is granted only for the bundled local origin
/// while this modal window is alive. IP streams are fetched by the desktop host and reframed as
/// data URLs, avoiding browser CORS restrictions on local webcam devices.
/// </summary>
public partial class CaptureWindow : Window
{
    private readonly string _previewRoot;
    private readonly string _localHost;
    private readonly HttpClient _httpClient;
    private CoreWebView2? _core;
    private CancellationTokenSource? _ipStreamCancellation;
    public byte[]? CapturedImageBytes { get; private set; }

    public CaptureWindow(string previewRoot, string localHost)
    {
        InitializeComponent();
        _previewRoot = previewRoot;
        _localHost = localHost;
        _httpClient = new HttpClient(new HttpClientHandler
        {
            AutomaticDecompression = DecompressionMethods.GZip | DecompressionMethods.Deflate
        }) { Timeout = Timeout.InfiniteTimeSpan };
        Loaded += CaptureWindow_Loaded;
        Closed += (_, _) =>
        {
            _ipStreamCancellation?.Cancel();
            _httpClient.Dispose();
        };
    }

    private async void CaptureWindow_Loaded(object sender, RoutedEventArgs e)
    {
        try
        {
            if (!Directory.Exists(_previewRoot))
                throw new DirectoryNotFoundException("The bundled capture page is missing.");
            await CaptureWeb.EnsureCoreWebView2Async();
            _core = CaptureWeb.CoreWebView2;
            _core.Settings.AreDefaultContextMenusEnabled = false;
            _core.Settings.AreDefaultScriptDialogsEnabled = false;
            _core.Settings.IsZoomControlEnabled = false;
            _core.Settings.AreDevToolsEnabled = false;
            _core.SetVirtualHostNameToFolderMapping(
                _localHost, _previewRoot, CoreWebView2HostResourceAccessKind.DenyCors);
            _core.NavigationStarting += (_, args) =>
            {
                if (!Uri.TryCreate(args.Uri, UriKind.Absolute, out var uri) ||
                    !string.Equals(uri.Host, _localHost, StringComparison.OrdinalIgnoreCase))
                    args.Cancel = true;
            };
            _core.NewWindowRequested += (_, args) => args.Handled = true;
            _core.PermissionRequested += (_, args) =>
            {
                bool trustedOrigin = Uri.TryCreate(args.Uri, UriKind.Absolute, out var uri) &&
                    string.Equals(uri.Host, _localHost, StringComparison.OrdinalIgnoreCase);
                args.State = trustedOrigin && args.PermissionKind == CoreWebView2PermissionKind.Camera
                    ? CoreWebView2PermissionState.Allow
                    : CoreWebView2PermissionState.Deny;
            };
            _core.WebMessageReceived += Core_WebMessageReceived;
            _core.Navigate($"https://{_localHost}/capture.html");
        }
        catch (Exception ex)
        {
            MessageBox.Show(this, "The camera capture interface could not start:\n" + ex.Message,
                "Capture Texture", MessageBoxButton.OK, MessageBoxImage.Warning);
            DialogResult = false;
            Close();
        }
    }

    private void Core_WebMessageReceived(object? sender, CoreWebView2WebMessageReceivedEventArgs e)
    {
        try
        {
            using var document = JsonDocument.Parse(e.WebMessageAsJson);
            var root = document.RootElement;
            if (!root.TryGetProperty("version", out var version) || version.GetInt32() != 1 ||
                !root.TryGetProperty("type", out var typeElement)) return;
            string type = typeElement.GetString() ?? string.Empty;
            if (type == "connectIp")
            {
                string address = root.TryGetProperty("url", out var urlElement) ? urlElement.GetString() ?? "" : "";
                _ = ConnectIpAsync(address);
            }
            else if (type == "cancelIp")
            {
                _ipStreamCancellation?.Cancel();
                PostStatus("IP webcam connection stopped.");
            }
            else if (type == "captured")
            {
                string dataUrl = root.TryGetProperty("dataUrl", out var dataElement) ? dataElement.GetString() ?? "" : "";
                int comma = dataUrl.IndexOf(',');
                if (comma < 0 || !dataUrl.StartsWith("data:image/", StringComparison.OrdinalIgnoreCase))
                    throw new InvalidDataException("The captured frame is not an image data URL.");
                byte[] bytes = Convert.FromBase64String(dataUrl[(comma + 1)..]);
                if (bytes.Length == 0 || bytes.Length > 64L * 1024 * 1024 || !HasSupportedImageSignature(bytes))
                    throw new InvalidDataException("Captured image is invalid or exceeds 64 MiB.");
                CapturedImageBytes = bytes;
                DialogResult = true;
                Close();
            }
        }
        catch (Exception ex)
        {
            PostStatus("Capture message rejected: " + ex.Message);
        }
    }

    private async Task ConnectIpAsync(string address)
    {
        _ipStreamCancellation?.Cancel();
        _ipStreamCancellation?.Dispose();
        _ipStreamCancellation = new CancellationTokenSource();
        var token = _ipStreamCancellation.Token;
        if (!Uri.TryCreate(address, UriKind.Absolute, out var uri) ||
            (uri.Scheme != Uri.UriSchemeHttp && uri.Scheme != Uri.UriSchemeHttps) ||
            !string.IsNullOrEmpty(uri.UserInfo))
        {
            PostStatus("Enter a valid HTTP or HTTPS webcam URL. Credentials in the URL are not accepted.");
            return;
        }

        try
        {
            PostStatus("Connecting to IP webcam…");
            using var request = new HttpRequestMessage(HttpMethod.Get, uri);
            using var response = await _httpClient.SendAsync(
                request, HttpCompletionOption.ResponseHeadersRead, token);
            response.EnsureSuccessStatusCode();
            string mediaType = response.Content.Headers.ContentType?.MediaType?.ToLowerInvariant() ?? "";
            using var stream = await response.Content.ReadAsStreamAsync(token);

            if (mediaType.StartsWith("image/", StringComparison.Ordinal))
            {
                byte[] frame = await ReadBoundedAsync(stream, 64L * 1024 * 1024, token);
                if (!HasSupportedImageSignature(frame))
                    throw new InvalidDataException("The IP webcam response is not a supported image.");
                PostIpFrame(frame, mediaType);
                PostStatus("IP webcam snapshot ready · capture the current frame.");
                return;
            }

            if (mediaType.Contains("multipart") && mediaType.Contains("mixed"))
            {
                PostStatus("IP webcam connected · live MJPEG stream active.");
                await ReadMjpegFramesAsync(stream, token);
                PostStatus("IP webcam stream ended.");
                return;
            }

            throw new InvalidDataException(
                $"Unsupported IP webcam content type '{mediaType}'. Use an image snapshot URL or multipart MJPEG stream.");
        }
        catch (OperationCanceledException) when (token.IsCancellationRequested) { }
        catch (Exception ex)
        {
            PostStatus("IP webcam connection failed: " + ex.Message);
        }
    }

    private async Task ReadMjpegFramesAsync(Stream stream, CancellationToken token)
    {
        byte[] chunk = new byte[8192];
        using var frame = new MemoryStream();
        bool insideJpeg = false;
        int previous = -1;
        DateTime lastSent = DateTime.MinValue;

        while (true)
        {
            int read = await stream.ReadAsync(chunk.AsMemory(0, chunk.Length), token);
            if (read <= 0) break;
            for (int i = 0; i < read; i++)
            {
                byte value = chunk[i];
                if (!insideJpeg)
                {
                    if (previous == 0xFF && value == 0xD8)
                    {
                        frame.SetLength(0);
                        frame.WriteByte(0xFF);
                        frame.WriteByte(0xD8);
                        insideJpeg = true;
                    }
                    previous = value;
                    continue;
                }

                frame.WriteByte(value);
                if (frame.Length > 16L * 1024 * 1024)
                {
                    insideJpeg = false;
                    frame.SetLength(0);
                    previous = -1;
                    continue;
                }

                if (previous == 0xFF && value == 0xD9)
                {
                    var now = DateTime.UtcNow;
                    if ((now - lastSent).TotalMilliseconds >= 65)
                    {
                        PostIpFrame(frame.ToArray(), "image/jpeg");
                        lastSent = now;
                    }
                    insideJpeg = false;
                    frame.SetLength(0);
                    previous = -1;
                }
                else previous = value;
            }
        }
    }

    private static async Task<byte[]> ReadBoundedAsync(Stream stream, long maxBytes, CancellationToken token)
    {
        using var output = new MemoryStream();
        byte[] buffer = new byte[8192];
        while (true)
        {
            int read = await stream.ReadAsync(buffer.AsMemory(0, buffer.Length), token);
            if (read <= 0) break;
            if (output.Length + read > maxBytes) throw new InvalidDataException("IP webcam image exceeds 64 MiB.");
            output.Write(buffer, 0, read);
        }
        return output.ToArray();
    }

    private void PostIpFrame(byte[] bytes, string mime)
    {
        if (_core is null) return;
        string dataUrl = $"data:{mime};base64,{Convert.ToBase64String(bytes)}";
        string json = JsonSerializer.Serialize(new { version = 1, type = "ipFrame", dataUrl });
        Dispatcher.BeginInvoke(new Action(() => _core?.PostWebMessageAsJson(json)));
    }

    private void PostStatus(string message)
    {
        if (_core is null) return;
        string json = JsonSerializer.Serialize(new { version = 1, type = "status", message });
        Dispatcher.BeginInvoke(() => _core?.PostWebMessageAsJson(json));
    }

    private static bool HasSupportedImageSignature(byte[] bytes)
    {
        if (bytes.Length >= 8 && bytes.AsSpan(0, 8).SequenceEqual(new byte[] { 137, 80, 78, 71, 13, 10, 26, 10 })) return true;
        if (bytes.Length >= 3 && bytes[0] == 0xFF && bytes[1] == 0xD8 && bytes[2] == 0xFF) return true;
        if (bytes.Length >= 12 && bytes.AsSpan(0, 4).SequenceEqual("RIFF"u8) &&
            bytes.AsSpan(8, 4).SequenceEqual("WEBP"u8)) return true;
        if (bytes.Length >= 2 && bytes[0] == (byte)'B' && bytes[1] == (byte)'M') return true;
        return false;
    }

    private void Cancel_Click(object sender, RoutedEventArgs e)
    {
        DialogResult = false;
        Close();
    }
}