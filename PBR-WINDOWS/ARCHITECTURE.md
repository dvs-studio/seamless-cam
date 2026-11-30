undefined

## Current source scaffold

WPF creates a local virtual-host mapping for `Assets/Preview`, opens its own `index.html` and sends allow-listed `PreviewMessage` records via `CoreWebView2.PostWebMessageAsJson`. Browser preview messages are parsed as `PreviewStatusMessage`. Image bytes are read by WPF only after a native OpenFileDialog selection, checked by file signature and size, then passed as a data URL. The page has no filesystem or network bridge. It is a starter preview; the CPU PBR generators and 2D maps are not yet present.
