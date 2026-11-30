# PBR-WINDOWS feature index

Current status is Scaffold unless explicitly marked implemented. The Windows source is not yet a parity-complete PBR editor.

| Feature | Status | Entry point |
|---|---|---|
| WPF app shell | Scaffold | MainWindow.xaml / MainWindow.xaml.cs |
| Local WebView2 preview host | Scaffold | PreviewHost / preview assets |
| Local image open | Planned | MainWindow file command |
| Five PBR map generators | Planned | PbrEngine |
| 2D centred channel preview | Planned | MapPreviewView |
| WebGL2 sphere | Starter preview | Assets/Preview/preview.js |
| Perspective FOV / orthographic | Planned | Preview bridge |
| MatCap | Planned | Preview renderer |
| Equirectangular HDRI | Planned | Preview renderer |
| PMREM roughness prefilter | Planned | Preview renderer |
| WPF theme presets | Planned | ThemeService |
| Undo/redo | Planned | CommandHistory |
| Workspace presets | Planned | WorkspaceService |
| .ssmat import/export | Planned | MaterialArchiveService |
| Android output parity | Not verified | tests/fixtures |

Update this index whenever source changes. Don't mark a UI placeholder complete.