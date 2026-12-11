using System;
using System.IO;

namespace SeamlessStudio.Pbr.Windows.Services;

public sealed record ImageValidationResult(bool IsValid, string? MimeType, string Reason);

/// <summary>
/// Pure magic-byte signature, extension consistency, and bounded size/dimension checks
/// for local textures, MatCaps, equirectangular HDRIs, and decorative theme artwork.
/// </summary>
public static class ImageSignatureValidator
{
    public const long MaxSourceBytes = 32L * 1024 * 1024;
    public const int MaxDimension = 8192;
    public const long MaxPixels = 16_777_216;

    public static string? DetectMime(ReadOnlySpan<byte> data)
    {
        if (data.Length >= 8 &&
            data[0] == 137 && data[1] == 80 && data[2] == 78 && data[3] == 71 &&
            data[4] == 13 && data[5] == 10 && data[6] == 26 && data[7] == 10)
            return "image/png";

        if (data.Length >= 3 && data[0] == 0xFF && data[1] == 0xD8 && data[2] == 0xFF)
            return "image/jpeg";

        if (data.Length >= 12 &&
            data[0] == (byte)'R' && data[1] == (byte)'I' && data[2] == (byte)'F' && data[3] == (byte)'F' &&
            data[8] == (byte)'W' && data[9] == (byte)'E' && data[10] == (byte)'B' && data[11] == (byte)'P')
            return "image/webp";

        if (data.Length >= 2 && data[0] == (byte)'B' && data[1] == (byte)'M')
            return "image/bmp";

        if (data.Length >= 6 &&
            data[0] == (byte)'G' && data[1] == (byte)'I' && data[2] == (byte)'F' && data[3] == (byte)'8' &&
            (data[4] == (byte)'7' || data[4] == (byte)'9') && data[5] == (byte)'a')
            return "image/gif";

        if (data.Length >= 4 &&
            ((data[0] == (byte)'I' && data[1] == (byte)'I' && data[2] == 42 && data[3] == 0) ||
             (data[0] == (byte)'M' && data[1] == (byte)'M' && data[2] == 0 && data[3] == 42)))
            return "image/tiff";

        return null;
    }

    public static string? ExpectedMimeForExtension(string? fileNameOrPath)
    {
        if (string.IsNullOrWhiteSpace(fileNameOrPath)) return null;
        return Path.GetExtension(fileNameOrPath).ToLowerInvariant() switch
        {
            ".png" => "image/png",
            ".jpg" or ".jpeg" => "image/jpeg",
            ".webp" => "image/webp",
            ".bmp" => "image/bmp",
            ".gif" => "image/gif",
            ".tif" or ".tiff" => "image/tiff",
            _ => null
        };
    }

    public static ImageValidationResult ValidateEncodedBytes(
        ReadOnlySpan<byte> data,
        string? fileName = null,
        long maxBytes = MaxSourceBytes,
        bool rejectExtensionMismatch = false)
    {
        if (data.Length <= 0)
            return new ImageValidationResult(false, null, "Image file is empty.");

        if (data.Length > maxBytes)
            return new ImageValidationResult(false, null, $"Image exceeds the {maxBytes / (1024 * 1024)} MiB size limit.");

        string? mime = DetectMime(data);
        if (mime is null)
            return new ImageValidationResult(false, null, "The file signature is not a supported PNG, JPEG, WebP, BMP, GIF or TIFF image.");

        if (rejectExtensionMismatch)
        {
            string? expectedMime = ExpectedMimeForExtension(fileName);
            if (expectedMime is not null && !string.Equals(expectedMime, mime, StringComparison.OrdinalIgnoreCase))
                return new ImageValidationResult(false, mime, $"File extension expects {expectedMime}, but magic signature is {mime}.");
        }

        return new ImageValidationResult(true, mime, string.Empty);
    }

    public static ImageValidationResult ValidateDecodedDimensions(int width, int height)
    {
        if (width <= 0 || height <= 0)
            return new ImageValidationResult(false, null, "Decoded image has invalid dimensions.");

        if (width > MaxDimension || height > MaxDimension || (long)width * height > MaxPixels)
            return new ImageValidationResult(false, null, $"Decoded image ({width}x{height}) exceeds the {MaxDimension}px / {MaxPixels / 1_000_000}MP limit.");

        return new ImageValidationResult(true, null, string.Empty);
    }
}
