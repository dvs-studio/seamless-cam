# PBR-WINDOWS feature index

| Feature | Status | Entry point |
|---|---|---|
| WPF shell and theme token starter | Scaffold | App.xaml, MainWindow.xaml |
| Local WebView2 host mapping | Implemented scaffold | MainWindow.xaml.cs:MainWindow_Loaded |
| External navigation/new-window/permission/download blocking | Implemented scaffold | MainWindow_Loaded |
| Typed versioned WebView2 bridge | Implemented scaffold | Services/PreviewBridge.cs |
| Local image opening | Implemented scaffold | OpenPreviewImageAsync |
| File signature and 32 MiB bound | Implemented scaffold | DetectImageMime, OpenPreviewImageAsync |
| WebGL2 sphere preview | Starter | Assets/Preview/preview.js |
| Independent base/MatCap/environment textures | Starter | preview.js:setImage |
| Five PBR CPU map generators | Planned | PbrEngine |
| Per-map 2D preview and channel controls | Planned | MapPreviewView |
| Perspective FOV and orthographic control | Planned | PreviewBridge |
| Roughness-prefiltered environment PMREM | Planned | Preview renderer |
| Full theme manager/artwork skin | Planned | ThemeService |
| Undo/redo command history | Planned | CommandHistory |
| Workspace and lighting presets | Planned | WorkspaceService |
| .ssmat import/export | Planned | MaterialArchiveService |
| Android numerical parity | Not verified | tests/fixtures |

Do not mark a placeholder as finished. Update this table with the exact implementing symbol.