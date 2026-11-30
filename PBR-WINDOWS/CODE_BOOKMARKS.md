# PBR-WINDOWS code bookmarks

Bookmark stable symbols and ownership, not only line numbers.

- src/SeamlessStudio.Pbr.Windows/App.xaml — WPF application resources and theme dictionary.
- src/SeamlessStudio.Pbr.Windows/MainWindow.xaml — desktop layout; MainWindow.xaml.cs — application startup, WebView2 local host, file dialog and preview bridge.
- src/SeamlessStudio.Pbr.Windows/ViewModels/MainViewModel.cs — observable editor state and selected channel.
- src/SeamlessStudio.Pbr.Windows/Models/MaterialProject.cs — material settings and preview metadata.
- src/SeamlessStudio.Pbr.Windows/Services/PreviewBridge.cs — typed, versioned bridge messages.
- src/SeamlessStudio.Pbr.Windows/Services/LocalProjectService.cs — local project reads/writes and validation.
- Assets/Preview/index.html — local WebView2 surface.
- Assets/Preview/preview.js — WebGL context, shaders, mesh, camera and texture lifecycle.
- Assets/Preview/preview.css — renderer canvas and status overlays.
- Assets/Icons/ — WPF application icons.
- tests/ — Windows-only automated tests and fixture data.

Refresh this document when symbols or source paths change.