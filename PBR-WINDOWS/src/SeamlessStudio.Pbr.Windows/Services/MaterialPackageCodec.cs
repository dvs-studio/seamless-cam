using System;
using System.Collections.Generic;
using System.IO;
using System.IO.Compression;
using System.Linq;
using System.Security.Cryptography;
using System.Text.Json;
using System.Windows;
using System.Windows.Media;
using System.Windows.Media.Imaging;

namespace SeamlessStudio.Pbr.Windows.Services;

public sealed record MaterialPackageMetadata(
    string MaterialName,
    int SourceRevision,
    int MirrorSourceOffsetPx,
    int MirrorBlendDistancePx,
    double MirrorOpacity,
    double MirrorSoftness,
    string Geometry,
    string Projection,
    string PreviewMode,
    double EnvRotationDeg = 0,
    double EnvExposure = 1.0,
    double EnvIntensity = 1.0);

public sealed record DecodedBgraImage(byte[] Bgra, int Width, int Height);

/// <summary>
/// Canonical `.ssmat` / `.zip` material package serializer and hardened importer,
/// including legacy Android ZIP fallback per docs/SHARED_MATERIAL_FORMAT.md.
/// Distinct from `.ssproj.json` layered projects.
/// </summary>
public static class MaterialPackageCodec
{
    public const long MaxArchiveBytes = 256L * 1024 * 1024;
    public const int MaxEntryCount = 64;
    public const long MaxEntryUncompressedBytes = 64L * 1024 * 1024;
    public const double MaxCompressionRatio = 100.0;

    private static readonly JsonSerializerOptions IndentedJson = new() { WriteIndented = true };

    public static DecodedBgraImage DecodeImageBytesToBgra32(byte[] bytes)
    {
        var sig = ImageSignatureValidator.ValidateEncodedBytes(bytes);
        if (!sig.IsValid) throw new InvalidDataException(sig.Reason);

        using var ms = new MemoryStream(bytes);
        var decoder = BitmapDecoder.Create(ms, BitmapCreateOptions.PreservePixelFormat, BitmapCacheOption.OnLoad);
        if (decoder.Frames.Count == 0)
            throw new InvalidDataException("Image container has no readable frames.");

        var frame = decoder.Frames[0];
        var dim = ImageSignatureValidator.ValidateDecodedDimensions(frame.PixelWidth, frame.PixelHeight);
        if (!dim.IsValid) throw new InvalidDataException(dim.Reason);

        var converted = new FormatConvertedBitmap(frame, PixelFormats.Bgra32, null, 0);
        int w = converted.PixelWidth;
        int h = converted.PixelHeight;
        int stride = checked(w * 4);
        var buf = new byte[checked(h * stride)];
        converted.CopyPixels(buf, stride, 0);
        return new DecodedBgraImage(buf, w, h);
    }

    public static byte[] EncodeBgra32ToPngBytes(byte[] bgra, int width, int height)
    {
        var dim = ImageSignatureValidator.ValidateDecodedDimensions(width, height);
        if (!dim.IsValid) throw new ArgumentException(dim.Reason);
        if (bgra is null || bgra.LongLength != (long)width * height * 4)
            throw new ArgumentException("BGRA buffer length does not match dimensions.", nameof(bgra));

        var bitmap = BitmapSource.Create(width, height, 96, 96, PixelFormats.Bgra32, null, bgra, width * 4);
        bitmap.Freeze();
        var encoder = new PngBitmapEncoder();
        encoder.Frames.Add(BitmapFrame.Create(bitmap));
        using var ms = new MemoryStream();
        encoder.Save(ms);
        return ms.ToArray();
    }

    public static object BuildCanonicalPbrSettings(PbrGenerationSettings s) => new
    {
        albedo = new
        {
            hueShift = s.HueShift,
            saturation = s.Saturation,
            lightness = s.Lightness,
            inputBlack = s.InputBlack,
            inputWhite = s.InputWhite,
            gamma = s.Gamma,
            outputBlack = s.OutputBlack,
            outputWhite = s.OutputWhite
        },
        normal = new
        {
            strength = s.NormalStrength,
            fineDetail = s.NormalDetail,
            smoothing = s.NormalSmoothing,
            contrast = s.NormalContrast,
            invertGreen = s.InvertNormalGreen,
            convention = s.DirectXNormal ? "DIRECTX" : "OPENGL",
            @operator = s.UseSobel ? "SOBEL" : "SCHARR"
        },
        height = new
        {
            heightScale = s.HeightScale,
            midpoint = s.HeightMidpoint,
            contrast = s.HeightContrast,
            brightness = s.HeightBrightness,
            blackLevel = s.HeightBlackLevel,
            whiteLevel = s.HeightWhiteLevel,
            fineDetail = s.HeightDetail,
            smoothing = s.HeightSmoothing,
            invertHeight = s.InvertHeight
        },
        roughness = new
        {
            baseRoughness = s.BaseRoughness,
            contrast = s.RoughnessContrast,
            fineVariation = s.RoughnessFineVariation,
            largeVariation = s.RoughnessLargeVariation,
            highlightBehavior = s.HighlightBehavior,
            smoothing = s.RoughnessSmoothing,
            invert = s.InvertRoughness
        },
        metallic = new
        {
            metallicAmount = s.MetallicAmount,
            maskStrength = s.MetallicMaskStrength,
            threshold = s.MetallicThreshold,
            contrast = s.MetallicContrast,
            variation = s.MetallicVariation
        }
    };

    public static void WriteCanonicalPackage(
        string outputPath,
        PbrMapSet maps,
        PbrGenerationSettings settings,
        MaterialPackageMetadata metadata,
        byte[]? originalSourceBgra = null,
        int originalWidth = 0,
        int originalHeight = 0,
        Func<byte[], int, int, byte[]>? pngEncoder = null)
    {
        ArgumentException.ThrowIfNullOrWhiteSpace(outputPath);
        ArgumentNullException.ThrowIfNull(maps);
        ArgumentNullException.ThrowIfNull(settings);
        ArgumentNullException.ThrowIfNull(metadata);

        var encode = pngEncoder ?? EncodeBgra32ToPngBytes;
        var files = new Dictionary<string, byte[]>
        {
            ["baseColor"] = encode(maps.BaseColor, maps.Width, maps.Height),
            ["normal"] = encode(maps.Normal, maps.Width, maps.Height),
            ["height"] = encode(maps.HeightMap, maps.Width, maps.Height),
            ["roughness"] = encode(maps.Roughness, maps.Width, maps.Height),
            ["metallic"] = encode(maps.Metallic, maps.Width, maps.Height)
        };

        byte[]? originalSourcePng = originalSourceBgra is not null && originalWidth > 0 && originalHeight > 0
            ? encode(originalSourceBgra, originalWidth, originalHeight)
            : null;

        var descriptors = new Dictionary<string, object>();
        foreach (var item in files)
        {
            string relative = "textures/" + (item.Key == "baseColor" ? "basecolor" : item.Key) + ".png";
            descriptors[item.Key] = new
            {
                path = relative,
                width = maps.Width,
                height = maps.Height,
                bitDepth = 8,
                pixelFormat = "RGBA8",
                colorSpace = item.Key == "baseColor" ? "sRGB" : "Non-Color",
                normalConvention = item.Key == "normal" ? (settings.DirectXNormal ? "directx" : "opengl") : null,
                wrapMode = "repeat",
                sourceRevision = metadata.SourceRevision,
                heightScale = item.Key == "height" ? settings.HeightScale : (double?)null,
                heightMidpoint = item.Key == "height" ? settings.HeightMidpoint : (double?)null,
                sha256 = Convert.ToHexString(SHA256.HashData(item.Value)).ToLowerInvariant()
            };
        }

        var manifest = new
        {
            format = "seamless-studio-material",
            formatVersion = new { major = 1, minor = 0 },
            application = new { name = "Seamless Studio", version = "1.0.0", platform = "windows" },
            material = new { name = metadata.MaterialName, createdAt = DateTimeOffset.UtcNow.ToString("O"), notes = "Generated by PBR-WINDOWS" },
            source = new
            {
                width = originalWidth > 0 ? originalWidth : maps.Width,
                height = originalHeight > 0 ? originalHeight : maps.Height,
                originalPath = originalSourcePng is null ? null : "source/original.png",
                sourceRevision = metadata.SourceRevision
            },
            seamless = new
            {
                algorithm = "mirror-opposite-edges",
                version = 1,
                @params = new
                {
                    seamAlgorithm = "MIRRORED_OPPOSITE_EDGES",
                    mirrorSourceOffsetPx = metadata.MirrorSourceOffsetPx,
                    mirrorBlendDistancePx = metadata.MirrorBlendDistancePx,
                    mirrorOpacity = metadata.MirrorOpacity,
                    blendSoftness = metadata.MirrorSoftness
                }
            },
            maps = descriptors,
            pbrSettings = BuildCanonicalPbrSettings(settings),
            preview = new { geometry = metadata.Geometry, projection = metadata.Projection },
            environment = new
            {
                mode = metadata.PreviewMode,
                rotationDeg = metadata.EnvRotationDeg,
                exposure = metadata.EnvExposure,
                intensity = metadata.EnvIntensity
            },
            portability = new { relativePathsOnly = true }
        };

        byte[] manifestBytes = JsonSerializer.SerializeToUtf8Bytes(manifest, IndentedJson);
        string? dir = Path.GetDirectoryName(outputPath);
        if (!string.IsNullOrWhiteSpace(dir)) Directory.CreateDirectory(dir);

        string tempPath = outputPath + "." + Guid.NewGuid().ToString("N")[..8] + ".tmp";
        try
        {
            using (var file = new FileStream(tempPath, FileMode.Create, FileAccess.Write, FileShare.None))
            using (var archive = new ZipArchive(file, ZipArchiveMode.Create, leaveOpen: false))
            {
                AddZipEntry(archive, "manifest.json", manifestBytes);
                foreach (var item in files)
                    AddZipEntry(archive, "textures/" + (item.Key == "baseColor" ? "basecolor" : item.Key) + ".png", item.Value);
                if (originalSourcePng is not null)
                    AddZipEntry(archive, "source/original.png", originalSourcePng);
            }
            File.Move(tempPath, outputPath, overwrite: true);
        }
        finally
        {
            if (File.Exists(tempPath))
            {
                try { File.Delete(tempPath); } catch { }
            }
        }
    }

    public static PbrMapSet ReadMaterialArchive(string path, Func<byte[], DecodedBgraImage>? imageDecoder = null)
    {
        if (string.IsNullOrWhiteSpace(path) || !File.Exists(path))
            throw new FileNotFoundException("Material archive was not found.", path);

        var fileInfo = new FileInfo(path);
        if (fileInfo.Length <= 0 || fileInfo.Length > MaxArchiveBytes)
            throw new InvalidDataException("Material archive must be non-empty and no larger than 256 MiB.");

        var decode = imageDecoder ?? DecodeImageBytesToBgra32;
        using var file = new FileStream(path, FileMode.Open, FileAccess.Read, FileShare.Read);
        using var archive = new ZipArchive(file, ZipArchiveMode.Read, leaveOpen: false);

        if (archive.Entries.Count is < 1 or > MaxEntryCount)
            throw new InvalidDataException("Archive entry count is outside safe limits.");

        long declaredExpanded = 0;
        var entryByNormalizedPath = new Dictionary<string, ZipArchiveEntry>(StringComparer.OrdinalIgnoreCase);

        foreach (var entry in archive.Entries)
        {
            string normalizedName = NormalizeAndValidateEntryPath(entry.FullName);
            if (!entryByNormalizedPath.TryAdd(normalizedName, entry))
                throw new InvalidDataException($"Archive contains duplicate normalized paths: {normalizedName}");

            if (IsSymlinkEntry(entry))
                throw new InvalidDataException($"Archive contains a disallowed symbolic link entry: {normalizedName}");

            if (entry.IsEncrypted)
                throw new InvalidDataException($"Archive contains an encrypted entry: {normalizedName}");

            if (entry.Length < 0 || entry.Length > MaxEntryUncompressedBytes)
                throw new InvalidDataException($"Archive entry exceeds the 64 MiB limit: {normalizedName}");

            if (entry.Length > 1024 * 1024 && entry.CompressedLength > 0 &&
                entry.Length / (double)entry.CompressedLength > MaxCompressionRatio)
                throw new InvalidDataException($"Archive entry exceeds the safe compression ratio: {normalizedName}");

            declaredExpanded += entry.Length;
            if (declaredExpanded > MaxArchiveBytes)
                throw new InvalidDataException("Archive exceeds the expanded size limit.");
        }

        if (entryByNormalizedPath.TryGetValue("manifest.json", out var manifestEntry))
        {
            return ReadCanonicalPackage(entryByNormalizedPath, manifestEntry, decode);
        }

        return ReadLegacyAndroidZipPackage(entryByNormalizedPath, decode);
    }

    private static PbrMapSet ReadCanonicalPackage(
        IReadOnlyDictionary<string, ZipArchiveEntry> entries,
        ZipArchiveEntry manifestEntry,
        Func<byte[], DecodedBgraImage> decode)
    {
        byte[] manifestBytes = ReadEntryBytesBounded(manifestEntry, 2L * 1024 * 1024);
        using var document = JsonDocument.Parse(manifestBytes);
        var root = document.RootElement;

        if (!root.TryGetProperty("format", out var formatEl) || formatEl.GetString() != "seamless-studio-material")
            throw new InvalidDataException("Unsupported material package format.");

        if (!root.TryGetProperty("formatVersion", out var verEl) ||
            !verEl.TryGetProperty("major", out var majorEl) ||
            majorEl.GetInt32() != 1)
            throw new InvalidDataException("Unsupported material package major version.");

        if (!root.TryGetProperty("maps", out var mapContainer))
            throw new InvalidDataException("Manifest is missing the maps block.");

        byte[] ReadMap(string semantic, string fallbackRelativePath)
        {
            string? relative = null;
            string? expectedHash = null;
            if (mapContainer.TryGetProperty(semantic, out var descriptor))
            {
                if (!descriptor.TryGetProperty("path", out var pathEl) || pathEl.ValueKind != JsonValueKind.String)
                    throw new InvalidDataException($"Manifest map '{semantic}' is missing a valid path.");
                relative = pathEl.GetString();
                if (descriptor.TryGetProperty("sha256", out var hashEl) && hashEl.ValueKind == JsonValueKind.String)
                    expectedHash = hashEl.GetString();
            }

            relative ??= fallbackRelativePath;
            string normalizedRelative = NormalizeAndValidateRelativeManifestPath(relative);
            if (!entries.TryGetValue(normalizedRelative, out var entry))
                throw new InvalidDataException($"Missing {semantic} texture: {relative}");

            byte[] bytes = ReadEntryBytesBounded(entry, MaxEntryUncompressedBytes);
            if (bytes.Length == 0)
                throw new InvalidDataException($"Invalid empty {semantic} texture.");

            if (!string.IsNullOrWhiteSpace(expectedHash))
            {
                byte[] expectedBytes;
                try
                {
                    expectedBytes = Convert.FromHexString(expectedHash.Trim());
                }
                catch (FormatException)
                {
                    throw new InvalidDataException($"Malformed SHA-256 hex digest for {semantic} map.");
                }

                byte[] actualBytes = SHA256.HashData(bytes);
                if (expectedBytes.Length != actualBytes.Length ||
                    !CryptographicOperations.FixedTimeEquals(expectedBytes, actualBytes))
                    throw new InvalidDataException($"SHA-256 mismatch for {semantic} map.");
            }
            return bytes;
        }

        var baseColor = decode(ReadMap("baseColor", "textures/basecolor.png"));
        var normal = decode(ReadMap("normal", "textures/normal.png"));
        var height = decode(ReadMap("height", "textures/height.png"));
        var rough = decode(ReadMap("roughness", "textures/roughness.png"));
        var metal = decode(ReadMap("metallic", "textures/metallic.png"));

        foreach (var m in new[] { normal, height, rough, metal })
        {
            if (m.Width != baseColor.Width || m.Height != baseColor.Height)
                throw new InvalidDataException("Material map dimensions do not match; automatic stretching is not allowed.");
        }

        string convention = "OpenGL (+Y)";
        if (mapContainer.TryGetProperty("normal", out var nd) && nd.TryGetProperty("normalConvention", out var nc))
        {
            string? encodedConvention = nc.GetString();
            convention = string.Equals(encodedConvention, "directx", StringComparison.OrdinalIgnoreCase) ||
                         string.Equals(encodedConvention, "DirectX (-Y)", StringComparison.OrdinalIgnoreCase)
                ? "DirectX (-Y)" : "OpenGL (+Y)";
        }

        byte[]? originalSource = null;
        int originalWidth = 0, originalHeight = 0;
        if (root.TryGetProperty("source", out var sourceMetadata) &&
            sourceMetadata.TryGetProperty("originalPath", out var originalPathElement) &&
            originalPathElement.ValueKind == JsonValueKind.String)
        {
            string originalPath = originalPathElement.GetString() ?? string.Empty;
            if (!string.IsNullOrWhiteSpace(originalPath))
            {
                string normOriginal = NormalizeAndValidateRelativeManifestPath(originalPath);
                if (!entries.TryGetValue(normOriginal, out var originalEntry))
                    throw new InvalidDataException("The manifest references a missing original source.");

                byte[] origBytes = ReadEntryBytesBounded(originalEntry, MaxEntryUncompressedBytes);
                var decodedOriginal = decode(origBytes);
                originalSource = decodedOriginal.Bgra;
                originalWidth = decodedOriginal.Width;
                originalHeight = decodedOriginal.Height;

                if (sourceMetadata.TryGetProperty("width", out var sw) &&
                    sourceMetadata.TryGetProperty("height", out var sh) &&
                    (sw.GetInt32() != originalWidth || sh.GetInt32() != originalHeight))
                    throw new InvalidDataException("Original source dimensions do not match the manifest.");
            }
        }

        return new PbrMapSet(
            baseColor.Width, baseColor.Height,
            baseColor.Bgra, normal.Bgra, height.Bgra, rough.Bgra, metal.Bgra,
            convention, originalSource, originalWidth, originalHeight);
    }

    private static PbrMapSet ReadLegacyAndroidZipPackage(
        IReadOnlyDictionary<string, ZipArchiveEntry> entries,
        Func<byte[], DecodedBgraImage> decode)
    {
        ZipArchiveEntry FindRequired(string nameA, string? nameB = null)
        {
            if (entries.TryGetValue(nameA, out var hit)) return hit;
            if (nameB is not null && entries.TryGetValue(nameB, out var hitB)) return hitB;
            throw new InvalidDataException($"Package lacks canonical manifest.json and legacy entry {nameA}.");
        }

        var baseColor = decode(ReadEntryBytesBounded(FindRequired("Albedo.png", "Albedo.jpg"), MaxEntryUncompressedBytes));
        var normal = decode(ReadEntryBytesBounded(FindRequired("Normal.png"), MaxEntryUncompressedBytes));
        var height = decode(ReadEntryBytesBounded(FindRequired("Displacement.png"), MaxEntryUncompressedBytes));
        var rough = decode(ReadEntryBytesBounded(FindRequired("Roughness.png"), MaxEntryUncompressedBytes));
        var metal = decode(ReadEntryBytesBounded(FindRequired("Metallic.png"), MaxEntryUncompressedBytes));

        foreach (var m in new[] { normal, height, rough, metal })
        {
            if (m.Width != baseColor.Width || m.Height != baseColor.Height)
                throw new InvalidDataException("Legacy material map dimensions do not match; automatic stretching is not allowed.");
        }

        byte[]? originalSource = null;
        int originalWidth = 0, originalHeight = 0;
        if (entries.TryGetValue("source_original.png", out var origEntry))
        {
            var decodedOrig = decode(ReadEntryBytesBounded(origEntry, MaxEntryUncompressedBytes));
            originalSource = decodedOrig.Bgra;
            originalWidth = decodedOrig.Width;
            originalHeight = decodedOrig.Height;
        }

        return new PbrMapSet(
            baseColor.Width, baseColor.Height,
            baseColor.Bgra, normal.Bgra, height.Bgra, rough.Bgra, metal.Bgra,
            "OpenGL (+Y)", originalSource, originalWidth, originalHeight);
    }

    private static string NormalizeAndValidateEntryPath(string rawFullName)
    {
        if (string.IsNullOrWhiteSpace(rawFullName) || rawFullName.Contains('\\'))
            throw new InvalidDataException("Archive contains an empty or backslash path.");

        if (rawFullName.StartsWith('/') || rawFullName.Contains(':'))
            throw new InvalidDataException($"Archive contains an unsafe absolute or drive path: {rawFullName}");

        var parts = rawFullName.Split('/');
        if (parts.Any(p => p is ".." or "."))
            throw new InvalidDataException($"Archive contains traversal segments: {rawFullName}");

        return rawFullName;
    }

    private static string NormalizeAndValidateRelativeManifestPath(string rawPath)
    {
        if (string.IsNullOrWhiteSpace(rawPath) ||
            rawPath.Contains("..") ||
            rawPath.StartsWith('/') ||
            rawPath.StartsWith('\\') ||
            rawPath.Contains(':') ||
            rawPath.Contains('\\'))
            throw new InvalidDataException($"Manifest contains an unsafe path: {rawPath}");

        var parts = rawPath.Split('/');
        if (parts.Any(p => p is "" or "." or ".."))
            throw new InvalidDataException($"Manifest contains an invalid relative path: {rawPath}");

        return rawPath;
    }

    private static bool IsSymlinkEntry(ZipArchiveEntry entry)
    {
        uint unixMode = ((uint)entry.ExternalAttributes >> 16) & 0xF000u;
        return unixMode == 0xA000u;
    }

    private static byte[] ReadEntryBytesBounded(ZipArchiveEntry entry, long maxBytes)
    {
        using var stream = entry.Open();
        using var ms = new MemoryStream();
        byte[] buffer = new byte[81920];
        long total = 0;
        int read;
        while ((read = stream.Read(buffer, 0, buffer.Length)) > 0)
        {
            total += read;
            if (total > maxBytes)
                throw new InvalidDataException($"Archive entry '{entry.FullName}' exceeds runtime expanded byte budget.");
            ms.Write(buffer, 0, read);
        }
        if (total > 1024 * 1024 && entry.CompressedLength > 0 && total / (double)entry.CompressedLength > MaxCompressionRatio)
            throw new InvalidDataException($"Archive entry '{entry.FullName}' exceeded safe decompression ratio.");
        return ms.ToArray();
    }

    private static void AddZipEntry(ZipArchive archive, string name, byte[] bytes)
    {
        var entry = archive.CreateEntry(name, CompressionLevel.Optimal);
        using var stream = entry.Open();
        stream.Write(bytes, 0, bytes.Length);
    }
}
