using System.ComponentModel;
using System.Runtime.CompilerServices;

namespace SeamlessStudio.Pbr.Windows.ViewModels;

public sealed class MainViewModel : INotifyPropertyChanged
{
    private string _sourceName = "No image selected";
    private string _dimensions = "Choose a local image to begin.";
    private string _status = "Ready · local workspace";
    private string _channel = "Base Color";
    private string _previewMode = "studio";

    public string SourceName { get => _sourceName; set => Set(ref _sourceName, value); }
    public string Dimensions { get => _dimensions; set => Set(ref _dimensions, value); }
    public string Status { get => _status; set => Set(ref _status, value); }
    public string Channel { get => _channel; set => Set(ref _channel, value); }
    public string PreviewMode { get => _previewMode; set => Set(ref _previewMode, value); }

    public event PropertyChangedEventHandler? PropertyChanged;
    private void Set<T>(ref T field, T value, [CallerMemberName] string? name = null)
    {
        if (EqualityComparer<T>.Default.Equals(field, value)) return;
        field = value;
        PropertyChanged?.Invoke(this, new PropertyChangedEventArgs(name));
    }
}