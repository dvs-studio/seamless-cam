# PBR-WINDOWS code bookmarks

- App.xaml — StudioBackground/Surface/Accent/Text resource tokens; target control styles.
- MainWindow.xaml — native desktop top bar, preview, channel navigation and status layout.
- MainWindow.xaml.cs:MainWindow_Loaded — WebView2 runtime init, local virtual host, navigation and permission restrictions.
- MainWindow.xaml.cs:OpenPreviewImageAsync — native file picker, 32 MiB limit, signature validation and local data transfer.
- MainWindow.xaml.cs:DetectImageMime — PNG/JPEG/WebP magic bytes.
- MainWindow.xaml.cs:SetPreviewMode — local preview mode message.
- Models/PreviewMessage.cs — versioned bridge message data.
- Services/PreviewBridge.cs:Send — allow-listed WPF-to-preview messages.
- Services/PreviewBridge.cs:OnWebMessageReceived — validated preview status callback.
- ViewModels/MainViewModel.cs — observable source/channel/status state.
- Assets/Preview/index.html — local preview document and CSP.
- Assets/Preview/preview.js — WebGL2 shader, mesh, texture slots, camera and message listener.
- Assets/Preview/preview.css — isolated renderer background and status overlay.
- SeamlessStudio.Pbr.Windows.csproj — WPF target and pinned WebView2 version.
- .github/workflows/pbr-windows-build.yml (repository root) — manual-only CI gate. GitHub will not discover workflow files nested in PBR-WINDOWS/.