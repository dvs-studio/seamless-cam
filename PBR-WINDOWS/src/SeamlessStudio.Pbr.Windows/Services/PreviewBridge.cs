using System.Text.Json;
using Microsoft.Web.WebView2.Core;
using SeamlessStudio.Pbr.Windows.Models;

namespace SeamlessStudio.Pbr.Windows.Services;

/// <summary>Allow-listed, versioned messages between WPF and the bundled local preview.</summary>
public sealed class PreviewBridge : IDisposable
{
    public const int SupportedVersion = 1;
    private static readonly JsonSerializerOptions JsonOptions = new(JsonSerializerDefaults.Web);

    private readonly CoreWebView2 _core;

    public PreviewBridge(CoreWebView2 core)
    {
        _core = core ?? throw new ArgumentNullException(nameof(core));
        _core.WebMessageReceived += OnWebMessageReceived;
    }

    public event EventHandler<string>? StatusReceived;

    public static bool IsAllowedMessageType(string? messageType) => messageType is
        "loadImage" or
        "setPreviewMode" or
        "setCamera" or
        "setTheme" or
        "setRelief" or
        "setGeometry" or
        "setEditRepeat" or
        "setWorkspace" or
        "setMaps" or
        "setEnvironment";

    public static void ValidateOutgoing(PreviewMessage message)
    {
        ArgumentNullException.ThrowIfNull(message);
        if (message.Version != SupportedVersion)
            throw new InvalidOperationException("Unsupported preview bridge version.");
        if (!IsAllowedMessageType(message.Type))
            throw new InvalidOperationException($"Preview message type '{message.Type}' is not allowed.");
    }

    public static string SerializeOutgoing(PreviewMessage message)
    {
        ValidateOutgoing(message);
        return JsonSerializer.Serialize(message, JsonOptions);
    }

    public static bool TryParseIncomingStatus(string? json, out string statusMessage)
    {
        statusMessage = string.Empty;
        if (string.IsNullOrWhiteSpace(json)) return false;
        try
        {
            var payload = JsonSerializer.Deserialize<PreviewStatusMessage>(json, JsonOptions);
            if (payload is null || payload.Version != SupportedVersion || payload.Type != "status" || string.IsNullOrWhiteSpace(payload.Message))
                return false;
            statusMessage = payload.Message;
            return true;
        }
        catch (JsonException)
        {
            return false;
        }
    }

    public void Send(PreviewMessage message)
    {
        string payload = SerializeOutgoing(message);
        _core.PostWebMessageAsJson(payload);
    }

    private void OnWebMessageReceived(object? sender, CoreWebView2WebMessageReceivedEventArgs e)
    {
        if (TryParseIncomingStatus(e.WebMessageAsJson, out string statusMessage))
        {
            StatusReceived?.Invoke(this, statusMessage);
        }
        else
        {
            StatusReceived?.Invoke(this, "The preview returned an invalid status message.");
        }
    }

    public void Dispose() => _core.WebMessageReceived -= OnWebMessageReceived;
}