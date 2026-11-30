undefined

## Scaffold smoke tests

- Confirm WebView2 local origin is `https://seamless.local/` and external navigation is canceled.
- Confirm the page loads without CDN access.
- Open a PNG/JPEG/WebP within 32 MiB and verify it displays in the sphere.
- Try a renamed text file, invalid bytes and a file over the bound; each must be rejected.
- Load a MatCap and an equirectangular image independently and verify they do not overwrite base colour.
- Confirm no image bytes or paths are posted to an external host.
