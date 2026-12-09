using System.Text.Json;
using Microsoft.Web.WebView2.Core;
using SeamlessStudio.Pbr.Windows.Models;

namespace SeamlessStudio.Pbr.Windows.Services;

/// <summary>Allow-listed, versioned messages between WPF and the bundled local preview.</summary>
public sealed class PreviewBridge
{
    private readonly CoreWebView2 _core;
    private static readonly JsonSerializerOptions JsonOptions = new(JsonSerializerDefaults.Web);

    public PreviewBridge(CoreWebView2 core)
    {
        _core = core;
        _core.WebMessageReceived += OnWebMessageReceived;
    }

    public event EventHandler<string>? StatusReceived;

    public void Send(PreviewMessage message)
    {
        if (message.Version != 1) throw new InvalidOperationException("Unsupported preview bridge version.");
        var allowed = message.Type is "loadImage" or "setPreviewMode" or "setCamera" or "setTheme" or "setRelief" or "setGeometry" or "setEditRepeat" or "setWorkspace" or "setMaps";
        if (!allowed) throw new InvalidOperationException("Preview message type is not allowed.");
        _core.PostWebMessageAsJson(JsonSerializer.Serialize(message, JsonOptions));
    }

    private void OnWebMessageReceived(object? sender, CoreWebView2WebMessageReceivedEventArgs e)
    {
        try
        {
            var payload = JsonSerializer.Deserialize<PreviewStatusMessage>(e.WebMessageAsJson, JsonOptions);
            if (payload is null || payload.Version != 1 || payload.Type != "status") return;
            StatusReceived?.Invoke(this, payload.Message);
        }
        catch (JsonException)
        {
            StatusReceived?.Invoke(this, "The preview returned an invalid status message.");
        }
    }

    public void Dispose() => _core.WebMessageReceived -= OnWebMessageReceived;
}