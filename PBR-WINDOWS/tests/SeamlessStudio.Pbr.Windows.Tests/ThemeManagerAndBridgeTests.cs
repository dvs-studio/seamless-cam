using SeamlessStudio.Pbr.Windows.Models;
using SeamlessStudio.Pbr.Windows.Services;
using Xunit;

namespace SeamlessStudio.Pbr.Windows.Tests;

public sealed class ThemeManagerAndBridgeTests : IDisposable
{
    private readonly string _tempDir = Path.Combine(Path.GetTempPath(), "ss-theme-tests-" + Guid.NewGuid().ToString("N")[..8]);

    public ThemeManagerAndBridgeTests() => Directory.CreateDirectory(_tempDir);

    public void Dispose()
    {
        if (Directory.Exists(_tempDir))
            try { Directory.Delete(_tempDir, recursive: true); } catch { }
    }

    [Fact]
    public void Presets_ContainFiveDocumentedThemesAndPorcelainLightVariant()
    {
        Assert.Equal(5, ThemeManager.Presets.Count);
        var ids = ThemeManager.Presets.Select(p => p.Id).ToArray();
        Assert.Contains("graphite", ids);
        Assert.Contains("midnight", ids);
        Assert.Contains("emerald", ids);
        Assert.Contains("bronze", ids);
        Assert.Contains("porcelain", ids);

        Assert.False(ThemeManager.GetPreset("graphite").IsLight);
        Assert.True(ThemeManager.GetPreset("porcelain").IsLight);
    }

    [Fact]
    public void AccentForeground_SelectsContrastOptimalInkAndValidatesWcagRatio()
    {
        Assert.True(ThemeManager.TryParseHexColor("#FEF08A", out var brightYellow));
        var (fgForYellow, ratioYellow) = ThemeManager.ComputeContrastAwareForeground(brightYellow);
        Assert.Equal(new ThemeRgb(0x09, 0x13, 0x1B), fgForYellow);
        Assert.True(ratioYellow >= 10.0);

        Assert.True(ThemeManager.TryParseHexColor("1E3A8A", out var deepBlue));
        var (fgForBlue, ratioBlue) = ThemeManager.ComputeContrastAwareForeground(deepBlue);
        Assert.Equal(new ThemeRgb(0xF8, 0xFA, 0xFC), fgForBlue);
        Assert.True(ratioBlue >= 7.0);

        Assert.False(ThemeManager.TryParseHexColor("not-hex", out _));
    }

    [Fact]
    public void SaveAndLoadSettings_RoundTripsThemeAccentAndArtworkOrFallsBackOnCorruption()
    {
        string settingsPath = Path.Combine(_tempDir, "appearance.json");
        var settings = new AppearanceSettings("emerald", "#22D3EE", true, @"C:\art\studio.png", 0.18);

        ThemeManager.SaveSettings(settings, settingsPath);
        var loaded = ThemeManager.LoadSettings(settingsPath);
        Assert.Equal("emerald", loaded.ThemeId);
        Assert.Equal("#22D3EE", loaded.CustomAccentHex);
        Assert.True(loaded.ArtworkEnabled);
        Assert.Equal(0.18, loaded.ArtworkOpacity, 3);

        File.WriteAllText(settingsPath, "{corrupt json");
        var fallback = ThemeManager.LoadSettings(settingsPath);
        Assert.Equal("graphite", fallback.ThemeId);
        Assert.False(fallback.ArtworkEnabled);
    }

    [Fact]
    public void PreviewBridge_EnforcesAllowListAndVersionAndParsesStatusMessages()
    {
        string envJson = PreviewBridge.SerializeOutgoing(new PreviewMessage(
            1, "setEnvironment", Mode: "hdri", HdriDataUrl: "data:image/png;base64,AAAA", EnvRotationDeg: 90, EnvExposure: 1.5, EnvIntensity: 1.1));
        Assert.Contains("\"setEnvironment\"", envJson);

        string themeJson = PreviewBridge.SerializeOutgoing(new PreviewMessage(
            1, "setTheme", ThemeId: "porcelain", ViewportBgHex: "#E2E8F0"));
        Assert.Contains("\"setTheme\"", themeJson);

        Assert.Throws<InvalidOperationException>(() =>
            PreviewBridge.ValidateOutgoing(new PreviewMessage(2, "setPreviewMode")));

        Assert.Throws<InvalidOperationException>(() =>
            PreviewBridge.ValidateOutgoing(new PreviewMessage(1, "executeShell")));

        Assert.True(PreviewBridge.TryParseIncomingStatus("{\"version\":1,\"type\":\"status\",\"message\":\"Ready\"}", out var status));
        Assert.Equal("Ready", status);

        Assert.False(PreviewBridge.TryParseIncomingStatus("{\"version\":1,\"type\":\"other\",\"message\":\"Ignored\"}", out _));
        Assert.False(PreviewBridge.TryParseIncomingStatus("{broken", out _));
    }
}
