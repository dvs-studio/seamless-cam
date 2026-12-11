using System;
using System.Collections.Generic;
using System.Globalization;
using System.IO;
using System.Text.Json;
using System.Windows;
using System.Windows.Media;

namespace SeamlessStudio.Pbr.Windows.Services;

public readonly record struct ThemeRgb(byte R, byte G, byte B)
{
    public string ToHex() => $"#{R:X2}{G:X2}{B:X2}";
    public Color ToColor() => Color.FromRgb(R, G, B);
}

public sealed record StudioThemeDefinition(
    string Id,
    string DisplayName,
    bool IsLight,
    string BackgroundHex,
    string SurfaceHex,
    string ElevatedHex,
    string BorderHex,
    string DefaultAccentHex,
    string TextHex,
    string MutedHex,
    string ViewportBgHex,
    string WarningHex,
    string SuccessHex);

public sealed record AppearanceSettings(
    string ThemeId = "graphite",
    string? CustomAccentHex = null,
    bool ArtworkEnabled = false,
    string? ArtworkPath = null,
    double ArtworkOpacity = 0.10)
{
    public double ClampedArtworkOpacity =>
        double.IsFinite(ArtworkOpacity) ? Math.Clamp(ArtworkOpacity, 0.03, 0.28) : 0.10;
}

public sealed record ResolvedThemePalette(
    StudioThemeDefinition BaseTheme,
    ThemeRgb Background,
    ThemeRgb Surface,
    ThemeRgb Elevated,
    ThemeRgb Border,
    ThemeRgb Accent,
    ThemeRgb AccentForeground,
    ThemeRgb Text,
    ThemeRgb Muted,
    ThemeRgb ViewportBg,
    ThemeRgb Warning,
    ThemeRgb Success,
    double AccentContrastRatio,
    bool AccentMeetsAaNormalText);

/// <summary>
/// Five documented desktop themes, WCAG contrast-aware accent foreground computation,
/// optional decorative artwork settings, and atomic LocalAppData persistence.
/// Changing appearance never triggers PBR map regeneration.
/// </summary>
public static class ThemeManager
{
    public const string DefaultThemeId = "graphite";

    private static readonly JsonSerializerOptions JsonOptions = new(JsonSerializerDefaults.Web)
    {
        WriteIndented = true
    };

    public static IReadOnlyList<StudioThemeDefinition> Presets { get; } =
    [
        new(
            Id: "graphite",
            DisplayName: "Graphite Studio (Default)",
            IsLight: false,
            BackgroundHex: "#121417",
            SurfaceHex: "#1B1F24",
            ElevatedHex: "#232830",
            BorderHex: "#2E3540",
            DefaultAccentHex: "#38BDF8",
            TextHex: "#ECEFF4",
            MutedHex: "#9AA4B2",
            ViewportBgHex: "#151A20",
            WarningHex: "#F59E0B",
            SuccessHex: "#22C55E"),
        new(
            Id: "midnight",
            DisplayName: "Midnight Blue",
            IsLight: false,
            BackgroundHex: "#0D1321",
            SurfaceHex: "#141D30",
            ElevatedHex: "#1C2841",
            BorderHex: "#2C3E5E",
            DefaultAccentHex: "#60A5FA",
            TextHex: "#EBF2FF",
            MutedHex: "#93A8C7",
            ViewportBgHex: "#0A101D",
            WarningHex: "#FBBF24",
            SuccessHex: "#34D399"),
        new(
            Id: "emerald",
            DisplayName: "Emerald Material",
            IsLight: false,
            BackgroundHex: "#0E1714",
            SurfaceHex: "#15221D",
            ElevatedHex: "#1D2F28",
            BorderHex: "#2C473D",
            DefaultAccentHex: "#34D399",
            TextHex: "#ECFDF5",
            MutedHex: "#94B8A8",
            ViewportBgHex: "#0B1310",
            WarningHex: "#FBBF24",
            SuccessHex: "#10B981"),
        new(
            Id: "bronze",
            DisplayName: "Bronze Atelier",
            IsLight: false,
            BackgroundHex: "#181411",
            SurfaceHex: "#221C17",
            ElevatedHex: "#2D241E",
            BorderHex: "#44362C",
            DefaultAccentHex: "#F59E0B",
            TextHex: "#FAF3EB",
            MutedHex: "#B8A898",
            ViewportBgHex: "#14100D",
            WarningHex: "#FB923C",
            SuccessHex: "#4ADE80"),
        new(
            Id: "porcelain",
            DisplayName: "Porcelain Light",
            IsLight: true,
            BackgroundHex: "#F3F5F8",
            SurfaceHex: "#FFFFFF",
            ElevatedHex: "#E6EBF2",
            BorderHex: "#CBD5E1",
            DefaultAccentHex: "#0284C7",
            TextHex: "#0F172A",
            MutedHex: "#475569",
            ViewportBgHex: "#E2E8F0",
            WarningHex: "#D97706",
            SuccessHex: "#16A34A")
    ];

    public static string GetDefaultSettingsPath() =>
        Path.Combine(StartupDiagnostics.DataRootPath, "appearance.json");

    public static StudioThemeDefinition GetPreset(string? themeId)
    {
        if (!string.IsNullOrWhiteSpace(themeId))
        {
            foreach (var preset in Presets)
            {
                if (string.Equals(preset.Id, themeId.Trim(), StringComparison.OrdinalIgnoreCase))
                    return preset;
            }
        }
        return Presets[0];
    }

    public static bool TryParseHexColor(string? hex, out ThemeRgb rgb)
    {
        rgb = default;
        if (string.IsNullOrWhiteSpace(hex)) return false;
        string trimmed = hex.Trim();
        if (trimmed.StartsWith('#')) trimmed = trimmed[1..];
        if (trimmed.Length != 6) return false;
        if (!byte.TryParse(trimmed[0..2], NumberStyles.HexNumber, CultureInfo.InvariantCulture, out byte r)) return false;
        if (!byte.TryParse(trimmed[2..4], NumberStyles.HexNumber, CultureInfo.InvariantCulture, out byte g)) return false;
        if (!byte.TryParse(trimmed[4..6], NumberStyles.HexNumber, CultureInfo.InvariantCulture, out byte b)) return false;
        rgb = new ThemeRgb(r, g, b);
        return true;
    }

    public static double ComputeRelativeLuminance(ThemeRgb c)
    {
        static double Channel(byte v)
        {
            double s = v / 255.0;
            return s <= 0.03928 ? s / 12.92 : Math.Pow((s + 0.055) / 1.055, 2.4);
        }
        return 0.2126 * Channel(c.R) + 0.7152 * Channel(c.G) + 0.0722 * Channel(c.B);
    }

    public static double ComputeContrastRatio(ThemeRgb a, ThemeRgb b)
    {
        double la = ComputeRelativeLuminance(a);
        double lb = ComputeRelativeLuminance(b);
        double lighter = Math.Max(la, lb);
        double darker = Math.Min(la, lb);
        return (lighter + 0.05) / (darker + 0.05);
    }

    public static (ThemeRgb Foreground, double ContrastRatio) ComputeContrastAwareForeground(ThemeRgb background)
    {
        var darkInk = new ThemeRgb(0x09, 0x13, 0x1B);
        var lightInk = new ThemeRgb(0xF8, 0xFA, 0xFC);
        double darkRatio = ComputeContrastRatio(background, darkInk);
        double lightRatio = ComputeContrastRatio(background, lightInk);
        return darkRatio >= lightRatio ? (darkInk, darkRatio) : (lightInk, lightRatio);
    }

    public static ResolvedThemePalette ResolvePalette(AppearanceSettings? settings)
    {
        var s = settings ?? new AppearanceSettings();
        var preset = GetPreset(s.ThemeId);
        TryParseHexColor(preset.BackgroundHex, out var bg);
        TryParseHexColor(preset.SurfaceHex, out var surface);
        TryParseHexColor(preset.ElevatedHex, out var elevated);
        TryParseHexColor(preset.BorderHex, out var border);
        TryParseHexColor(preset.DefaultAccentHex, out var accent);
        TryParseHexColor(preset.TextHex, out var text);
        TryParseHexColor(preset.MutedHex, out var muted);
        TryParseHexColor(preset.ViewportBgHex, out var viewportBg);
        TryParseHexColor(preset.WarningHex, out var warning);
        TryParseHexColor(preset.SuccessHex, out var success);

        if (TryParseHexColor(s.CustomAccentHex, out var customAccent))
            accent = customAccent;

        var (accentFg, contrastRatio) = ComputeContrastAwareForeground(accent);
        return new ResolvedThemePalette(
            BaseTheme: preset,
            Background: bg,
            Surface: surface,
            Elevated: elevated,
            Border: border,
            Accent: accent,
            AccentForeground: accentFg,
            Text: text,
            Muted: muted,
            ViewportBg: viewportBg,
            Warning: warning,
            Success: success,
            AccentContrastRatio: contrastRatio,
            AccentMeetsAaNormalText: contrastRatio >= 4.5);
    }

    public static void ApplyToResources(ResourceDictionary resources, AppearanceSettings settings)
    {
        ArgumentNullException.ThrowIfNull(resources);
        var palette = ResolvePalette(settings);

        static SolidColorBrush FrozenBrush(ThemeRgb rgb)
        {
            var brush = new SolidColorBrush(rgb.ToColor());
            brush.Freeze();
            return brush;
        }

        resources["StudioBackground"] = FrozenBrush(palette.Background);
        resources["StudioSurface"] = FrozenBrush(palette.Surface);
        resources["StudioElevated"] = FrozenBrush(palette.Elevated);
        resources["StudioBorder"] = FrozenBrush(palette.Border);
        resources["StudioAccent"] = FrozenBrush(palette.Accent);
        resources["StudioAccentForeground"] = FrozenBrush(palette.AccentForeground);
        resources["StudioText"] = FrozenBrush(palette.Text);
        resources["StudioMuted"] = FrozenBrush(palette.Muted);
        resources["StudioViewportBg"] = FrozenBrush(palette.ViewportBg);
        resources["StudioWarning"] = FrozenBrush(palette.Warning);
        resources["StudioSuccess"] = FrozenBrush(palette.Success);
    }

    public static AppearanceSettings LoadSettings(string? path = null)
    {
        string target = path ?? GetDefaultSettingsPath();
        try
        {
            if (!File.Exists(target)) return new AppearanceSettings();
            string json = File.ReadAllText(target);
            var parsed = JsonSerializer.Deserialize<AppearanceSettings>(json, JsonOptions);
            if (parsed is null) return new AppearanceSettings();
            return new AppearanceSettings(
                ThemeId: GetPreset(parsed.ThemeId).Id,
                CustomAccentHex: TryParseHexColor(parsed.CustomAccentHex, out var accent) ? accent.ToHex() : null,
                ArtworkEnabled: parsed.ArtworkEnabled,
                ArtworkPath: string.IsNullOrWhiteSpace(parsed.ArtworkPath) ? null : parsed.ArtworkPath,
                ArtworkOpacity: parsed.ClampedArtworkOpacity);
        }
        catch
        {
            return new AppearanceSettings();
        }
    }

    public static void SaveSettings(AppearanceSettings settings, string? path = null)
    {
        ArgumentNullException.ThrowIfNull(settings);
        string target = path ?? GetDefaultSettingsPath();
        string? dir = Path.GetDirectoryName(target);
        if (!string.IsNullOrWhiteSpace(dir))
            Directory.CreateDirectory(dir);

        var normalized = new AppearanceSettings(
            ThemeId: GetPreset(settings.ThemeId).Id,
            CustomAccentHex: TryParseHexColor(settings.CustomAccentHex, out var accent) ? accent.ToHex() : null,
            ArtworkEnabled: settings.ArtworkEnabled,
            ArtworkPath: string.IsNullOrWhiteSpace(settings.ArtworkPath) ? null : settings.ArtworkPath,
            ArtworkOpacity: settings.ClampedArtworkOpacity);

        string json = JsonSerializer.Serialize(normalized, JsonOptions);
        string tempPath = target + "." + Guid.NewGuid().ToString("N")[..8] + ".tmp";
        File.WriteAllText(tempPath, json);
        File.Move(tempPath, target, overwrite: true);
    }
}
