using System;
using System.IO;
using System.Windows;
using System.Windows.Controls;
using Microsoft.Win32;
using SeamlessStudio.Pbr.Windows.Services;

namespace SeamlessStudio.Pbr.Windows;

public partial class AppearanceWindow : Window
{
    private readonly AppearanceSettings _initialSettings;
    private readonly Action<AppearanceSettings> _liveApplyCallback;
    private AppearanceSettings _draft;
    private bool _accepted;

    public AppearanceSettings ResultingSettings => _draft;

    public AppearanceWindow(AppearanceSettings currentSettings, Action<AppearanceSettings> liveApplyCallback)
    {
        InitializeComponent();
        _initialSettings = currentSettings ?? new AppearanceSettings();
        _liveApplyCallback = liveApplyCallback ?? throw new ArgumentNullException(nameof(liveApplyCallback));
        _draft = _initialSettings;

        ThemePresetCombo.ItemsSource = ThemeManager.Presets;
        SyncUiFromDraft();
        Closed += (_, _) =>
        {
            if (!_accepted)
            {
                _liveApplyCallback(_initialSettings);
            }
        };
    }

    private void SyncUiFromDraft()
    {
        ThemePresetCombo.SelectedValue = ThemeManager.GetPreset(_draft.ThemeId).Id;
        CustomAccentBox.Text = _draft.CustomAccentHex ?? string.Empty;
        ArtworkEnabledCheck.IsChecked = _draft.ArtworkEnabled;
        ArtworkOpacitySlider.Value = _draft.ClampedArtworkOpacity;
        UpdateArtworkLabels();
        UpdateContrastReadout();
    }

    private void UpdateArtworkLabels()
    {
        ArtworkOpacityLabel.Text = $"Artwork Opacity: {_draft.ClampedArtworkOpacity * 100:0}%";
        ArtworkPathText.Text = string.IsNullOrWhiteSpace(_draft.ArtworkPath)
            ? "No artwork image selected"
            : Path.GetFileName(_draft.ArtworkPath);
    }

    private void UpdateContrastReadout()
    {
        var palette = ThemeManager.ResolvePalette(_draft);
        string status = palette.AccentMeetsAaNormalText ? "WCAG AA OK" : "Low contrast (<4.5:1)";
        ContrastReadoutText.Text = $"· {palette.AccentContrastRatio:F2}:1 ({status})";
    }

    private void ApplyDraftLive()
    {
        if (!IsInitialized) return;
        UpdateArtworkLabels();
        UpdateContrastReadout();
        _liveApplyCallback(_draft);
    }

    private void ThemePresetCombo_SelectionChanged(object sender, SelectionChangedEventArgs e)
    {
        if (!IsInitialized || ThemePresetCombo.SelectedValue is not string themeId) return;
        _draft = _draft with { ThemeId = themeId };
        ApplyDraftLive();
    }

    private void CustomAccentBox_TextChanged(object sender, TextChangedEventArgs e)
    {
        if (!IsInitialized) return;
        string raw = CustomAccentBox.Text.Trim();
        if (string.IsNullOrEmpty(raw))
        {
            _draft = _draft with { CustomAccentHex = null };
            ApplyDraftLive();
            return;
        }
        if (ThemeManager.TryParseHexColor(raw, out var rgb))
        {
            _draft = _draft with { CustomAccentHex = rgb.ToHex() };
            ApplyDraftLive();
        }
    }

    private void ResetAccent_Click(object sender, RoutedEventArgs e)
    {
        _draft = _draft with { CustomAccentHex = null };
        CustomAccentBox.Text = string.Empty;
        ApplyDraftLive();
    }

    private void ArtworkOption_Changed(object sender, RoutedEventArgs e)
    {
        if (!IsInitialized) return;
        _draft = _draft with { ArtworkEnabled = ArtworkEnabledCheck.IsChecked == true };
        ApplyDraftLive();
    }

    private void ArtworkOpacitySlider_ValueChanged(object sender, RoutedPropertyChangedEventArgs<double> e)
    {
        if (!IsInitialized) return;
        _draft = _draft with { ArtworkOpacity = Math.Clamp(ArtworkOpacitySlider.Value, 0.03, 0.28) };
        ApplyDraftLive();
    }

    private async void BrowseArtwork_Click(object sender, RoutedEventArgs e)
    {
        var dialog = new OpenFileDialog
        {
            Title = "Choose background artwork image",
            Filter = "Supported images|*.png;*.jpg;*.jpeg;*.webp;*.bmp;*.gif;*.tif;*.tiff",
            CheckFileExists = true,
            Multiselect = false
        };
        if (dialog.ShowDialog(this) != true) return;

        try
        {
            var bytes = await File.ReadAllBytesAsync(dialog.FileName);
            var sig = ImageSignatureValidator.ValidateEncodedBytes(bytes, dialog.FileName);
            if (!sig.IsValid) throw new InvalidDataException(sig.Reason);
            var decoded = MaterialPackageCodec.DecodeImageBytesToBgra32(bytes);
            if (decoded.Width <= 0 || decoded.Height <= 0) throw new InvalidDataException("Invalid artwork dimensions.");

            _draft = _draft with { ArtworkPath = dialog.FileName, ArtworkEnabled = true };
            ArtworkEnabledCheck.IsChecked = true;
            ApplyDraftLive();
        }
        catch (Exception ex)
        {
            MessageBox.Show(this, "Could not load artwork image: " + ex.Message, "Appearance", MessageBoxButton.OK, MessageBoxImage.Warning);
        }
    }

    private void ClearArtwork_Click(object sender, RoutedEventArgs e)
    {
        _draft = _draft with { ArtworkEnabled = false, ArtworkPath = null };
        ArtworkEnabledCheck.IsChecked = false;
        ApplyDraftLive();
    }

    private void ResetDefaults_Click(object sender, RoutedEventArgs e)
    {
        _draft = new AppearanceSettings();
        SyncUiFromDraft();
        ApplyDraftLive();
    }

    private void Cancel_Click(object sender, RoutedEventArgs e)
    {
        _accepted = false;
        DialogResult = false;
    }

    private void SaveApply_Click(object sender, RoutedEventArgs e)
    {
        _accepted = true;
        ThemeManager.SaveSettings(_draft);
        _liveApplyCallback(_draft);
        DialogResult = true;
    }
}
