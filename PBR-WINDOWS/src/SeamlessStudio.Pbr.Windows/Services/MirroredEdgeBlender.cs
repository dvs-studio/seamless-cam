using System;

namespace SeamlessStudio.Pbr.Windows.Services;

/// <summary>
/// Non-destructive mirror-opposite-edge blend for BGRA32 tile images.
/// Samples the flipped opposite side into a new pixel buffer, with an eased
/// edge overlay that fades into the original image toward the tile centre.
/// </summary>
public static class MirroredEdgeBlender
{
    public static byte[] Apply(
        byte[] sourceBgra, int width, int height,
        int sourceInsetPx = 30, int bleedDistancePx = 30,
        double opacity = 1.0, double softness = 0.65)
    {
        Validate(sourceBgra, width, height);
        if (width < 2 || height < 2) return (byte[])sourceBgra.Clone();

        int maxX = Math.Max(1, width / 2);
        int maxY = Math.Max(1, height / 2);
        int bandX = Math.Clamp(bleedDistancePx, 1, maxX);
        int bandY = Math.Clamp(bleedDistancePx, 1, maxY);
        int insetX = Math.Clamp(sourceInsetPx, 0, Math.Max(0, maxX - bandX));
        int insetY = Math.Clamp(sourceInsetPx, 0, Math.Max(0, maxY - bandY));
        double strength = Clamp(opacity, 0, 1);
        double soft = Clamp(softness, 0.05, 1);
        if (strength <= 0) return (byte[])sourceBgra.Clone();

        var output = new byte[sourceBgra.Length];
        for (int y = 0; y < height; y++)
        {
            int dy = Math.Min(y, height - 1 - y);
            double wy = Weight(dy, bandY, strength, soft);
            int my = y < height / 2
                ? Math.Clamp(height - 1 - insetY - y, 0, height - 1)
                : Math.Clamp(insetY + height - 1 - y, 0, height - 1);

            for (int x = 0; x < width; x++)
            {
                int dx = Math.Min(x, width - 1 - x);
                double wx = Weight(dx, bandX, strength, soft);
                int mx = x < width / 2
                    ? Math.Clamp(width - 1 - insetX - x, 0, width - 1)
                    : Math.Clamp(insetX + width - 1 - x, 0, width - 1);

                int current = (y * width + x) * 4;
                int horizontal = (y * width + mx) * 4;
                int vertical = (my * width + x) * 4;
                int diagonal = (my * width + mx) * 4;
                uint upper = BlendPacked(ReadPacked(sourceBgra, current), ReadPacked(sourceBgra, horizontal), wx);
                uint lower = BlendPacked(ReadPacked(sourceBgra, vertical), ReadPacked(sourceBgra, diagonal), wx);
                WritePacked(output, current, BlendPacked(upper, lower, wy));
            }
        }

        // Match opposing border pixels exactly using premultiplied-alpha averaging.
        for (int y = 0; y < height; y++)
            AveragePair(output, (y * width) * 4, (y * width + width - 1) * 4);
        for (int x = 0; x < width; x++)
            AveragePair(output, x * 4, ((height - 1) * width + x) * 4);

        return output;
    }

    private static double Weight(int distance, int band, double opacity, double softness)
    {
        if (distance >= band) return 0;
        double t = 1.0 - distance / (double)band;
        double smooth = t * t * (3.0 - 2.0 * t);
        double cosine = 0.5 - 0.5 * Math.Cos(Math.PI * smooth);
        return Clamp(Math.Pow(cosine, 1.5 - softness * 0.9) * opacity, 0, 1);
    }

    // Packed BGRA avoids allocating intermediate arrays for each pixel.
    private static uint ReadPacked(byte[] pixels, int p) =>
        (uint)(pixels[p] | (pixels[p + 1] << 8) | (pixels[p + 2] << 16) | (pixels[p + 3] << 24));

    private static void WritePacked(byte[] pixels, int p, uint value)
    {
        pixels[p] = (byte)value;
        pixels[p + 1] = (byte)(value >> 8);
        pixels[p + 2] = (byte)(value >> 16);
        pixels[p + 3] = (byte)(value >> 24);
    }

    private static uint BlendPacked(uint a, uint b, double weight)
    {
        double t = Clamp(weight, 0, 1);
        if (t <= 0) return a;
        if (t >= 1) return b;
        double aa = ((a >> 24) & 255) / 255.0;
        double ab = ((b >> 24) & 255) / 255.0;
        double outA = aa * (1 - t) + ab * t;
        if (outA <= 1e-8) return 0;

        double bluePremul = ((a & 255) / 255.0) * aa * (1 - t) + ((b & 255) / 255.0) * ab * t;
        double greenPremul = (((a >> 8) & 255) / 255.0) * aa * (1 - t) + (((b >> 8) & 255) / 255.0) * ab * t;
        double redPremul = (((a >> 16) & 255) / 255.0) * aa * (1 - t) + (((b >> 16) & 255) / 255.0) * ab * t;
        byte blue = ToByte(bluePremul / outA);
        byte green = ToByte(greenPremul / outA);
        byte red = ToByte(redPremul / outA);
        byte alpha = ToByte(outA);
        return (uint)(blue | (green << 8) | (red << 16) | (alpha << 24));
    }

    private static void AveragePair(byte[] pixels, int a, int b)
    {
        uint average = BlendPacked(ReadPacked(pixels, a), ReadPacked(pixels, b), 0.5);
        WritePacked(pixels, a, average);
        WritePacked(pixels, b, average);
    }

    private static byte ToByte(double value) => (byte)Math.Clamp((int)Math.Round(Clamp(value, 0, 1) * 255), 0, 255);
    private static double Clamp(double value, double min, double max) => double.IsFinite(value) ? Math.Clamp(value, min, max) : min;

    private static void Validate(byte[] source, int width, int height)
    {
        if (source is null) throw new ArgumentNullException(nameof(source));
        if (width < 1 || height < 1 || width > 8192 || height > 8192 ||
            (long)width * height > 16_777_216 || source.LongLength != (long)width * height * 4)
            throw new ArgumentException("Expected a valid BGRA32 tile up to 16 megapixels.");
    }
}