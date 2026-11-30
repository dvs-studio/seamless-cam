# Windows API guide

## WPF
WPF owns windows, DPI, keyboard, menus, file dialogs, clipboard, shell operations, user preferences and local project persistence. Use async file I/O for large images and keep decode/generation work off the UI dispatcher.

## WebView2
Use the evergreen WebView2 Runtime installed on supported Windows systems. Initialize asynchronously. Map a product-local folder using CoreWebView2.SetVirtualHostNameToFolderMapping. The mapped origin is only a local route; it is not a public website.

Disable external navigation, untrusted new windows, external downloads and unreviewed permission requests. Do not allow remote HTML. Create a versioned allow-listed bridge. Validate and bound every received message. Avoid arbitrary ExecuteScriptAsync strings; serialize payloads with System.Text.Json.

## Files
Use Microsoft.Win32.OpenFileDialog and SaveFileDialog. Accept only documented formats and validate content signatures, not file extension alone. Never trust a path received from renderer JavaScript.

## WPF / GPU choices
WebView2/WebGL2 is the selected first renderer. D3DImage is a WPF route for Direct3D9 interop, but adds interop and resource-synchronization complexity. D3D11/OpenGL2 may be considered for a native renderer after measured profiling. Do not mix several APIs in the initial build.

## Shell integration
Only expose Explorer reveal/open actions through explicit WPF commands. No renderer-originated shell process launches.