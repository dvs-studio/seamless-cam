# PBR-WINDOWS security boundaries

- No advertising SDK, analytics, telemetry, cloud upload or external script.
- WebView2 maps only its local product assets; block all remote navigation and unapproved new windows.
- Use explicit navigation allow-list and a strict Content Security Policy in the local HTML.
- Bridge is versioned, typed, allow-listed and validates all payload fields.
- Do not expose arbitrary file paths, shell execution, PowerShell, process launch, clipboard or unrestricted filesystem APIs to JavaScript.
- WPF alone handles native dialogs. Validate extension and file signature. Bound decoded dimensions/memory.
- Treat .ssmat ZIPs and images as hostile input. Reject traversal, symlinks, zip bombs, oversized entries, duplicate paths and hash mismatches.
- Do not use dynamic code evaluation or remote module loading.
- Pin package versions and review transitive dependencies. Keep production signing keys in external secrets.