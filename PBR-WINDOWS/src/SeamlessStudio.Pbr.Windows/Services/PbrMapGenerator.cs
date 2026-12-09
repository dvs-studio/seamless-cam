using System;

namespace SeamlessStudio.Pbr.Windows.Services;

/// <summary>
/// Product-local deterministic PBR generation. Source pixels are immutable; Base Color grading
/// is applied to a separate buffer while all data maps are derived from the ungraded source.
/// Input/output buffers use WPF BGRA32 byte order.
/// </summary>
public sealed record PbrGenerationSettings(
    double InputBlack = 0, double InputWhite = 1, double Gamma = 1,
    double OutputBlack = 0, double OutputWhite = 1,
    double HueShift = 0, double Saturation = 1, double Lightness = 0,
    double NormalStrength = 2.5, double NormalDetail = 0.35, double NormalSmoothing = 0.15,
    double NormalContrast = 1, bool InvertNormalGreen = false,
    bool DirectXNormal = false, bool UseSobel = false,
    double HeightScale = 0.5, double HeightMidpoint = 0.5, double HeightBlackLevel = 0, double HeightWhiteLevel = 1,
    double HeightContrast = 1, double HeightBrightness = 0,
    double HeightSmoothing = 0.1, double HeightDetail = 0.3,
    bool InvertHeight = false,
    double BaseRoughness = 0.55, double RoughnessContrast = 1.1,
    double RoughnessFineVariation = 0.25, double RoughnessLargeVariation = 0.2,
    double HighlightBehavior = 0.5, double RoughnessSmoothing = 0.1,
    bool InvertRoughness = false,
    double MetallicAmount = 0, double MetallicMaskStrength = 0.6,
    double MetallicThreshold = 0.62, double MetallicContrast = 1.2,
    double MetallicVariation = 0.15, int Seed = 1337);

public sealed record PbrMapSet(
    int Width, int Height,
    byte[] BaseColor, byte[] Normal, byte[] HeightMap,
    byte[] Roughness, byte[] Metallic,
    string NormalConvention = "OpenGL (+Y)",
    byte[]? OriginalSource = null,
    int OriginalSourceWidth = 0,
    int OriginalSourceHeight = 0);

public static class PbrMapGenerator
{
    public const int MaximumDimension = 8192;
    public const long MaximumPixels = 16_777_216;

    public static PbrMapSet Generate(byte[] sourceBgra, int width, int height, PbrGenerationSettings? settings = null)
    {
        ValidateSource(sourceBgra, width, height);
        var s = settings ?? new PbrGenerationSettings();
        var lum = BuildLuminance(sourceBgra, width, height);
        var baseColor = ApplyBaseColor(sourceBgra, width, height, s);
        var heightMap = BuildHeight(lum, width, height, s);
        var normal = BuildNormal(lum, width, height, s);
        var roughness = BuildRoughness(lum, width, height, s);
        var metallic = BuildMetallic(lum, width, height, s);
        return new PbrMapSet(width, height, baseColor, normal, heightMap, roughness, metallic,
            s.DirectXNormal ? "DirectX (-Y)" : "OpenGL (+Y)");
    }

    public static byte[] ApplyBaseColor(byte[] sourceBgra, int width, int height, PbrGenerationSettings s)
    {
        ValidateSource(sourceBgra, width, height);
        var output = new byte[sourceBgra.Length];
        double inBlack = Clamp(s.InputBlack, 0, 0.98);
        double inWhite = Clamp(s.InputWhite, inBlack + 0.02, 1);
        double invRange = 1 / (inWhite - inBlack);
        double invGamma = 1 / Clamp(s.Gamma, 0.1, 5);
        double outBlack = Clamp(s.OutputBlack, 0, 0.98);
        double outWhite = Clamp(s.OutputWhite, outBlack + 0.02, 1);
        double outRange = outWhite - outBlack;
        double saturation = Clamp(s.Saturation, 0, 2.5);
        double lightness = Clamp(s.Lightness, -0.6, 0.6);
        for (int p = 0; p < sourceBgra.Length; p += 4)
        {
            double b = ApplyLevels(sourceBgra[p] / 255.0, inBlack, invRange, invGamma, outBlack, outRange);
            double g = ApplyLevels(sourceBgra[p + 1] / 255.0, inBlack, invRange, invGamma, outBlack, outRange);
            double r = ApplyLevels(sourceBgra[p + 2] / 255.0, inBlack, invRange, invGamma, outBlack, outRange);
            var (h, sat, l) = RgbToHsl(r, g, b);
            h = Wrap01(h + s.HueShift / 360.0);
            (r, g, b) = HslToRgb(h, Clamp(sat * saturation, 0, 1), Clamp(l + lightness, 0, 1));
            output[p] = ToByte(b); output[p + 1] = ToByte(g); output[p + 2] = ToByte(r);
            output[p + 3] = sourceBgra[p + 3];
        }
        return output;
    }

    private static byte[] BuildHeight(float[] lum, int w, int h, PbrGenerationSettings s)
    {
        int radius = (int)Math.Round(Clamp(s.HeightSmoothing * 3, 0, 4));
        var smooth = Blur(lum, w, h, radius);
        var coarse = s.HeightDetail > 0.001 ? Blur(smooth, w, h, 3) : smooth;
        double black = Clamp(s.HeightBlackLevel, 0, 0.98);
        double white = Clamp(s.HeightWhiteLevel, black + 0.02, 1);
        double inv = 1 / (white - black);
        double mid = Clamp(s.HeightMidpoint, 0.1, 0.9);
        double contrast = Clamp(s.HeightContrast, 0.1, 3);
        double brightness = Clamp(s.HeightBrightness, -0.5, 0.5);
        double scale = Clamp(s.HeightScale, 0, 1.5);
        var output = new byte[w * h * 4];
        for (int i = 0; i < w * h; i++)
        {
            double v = smooth[i] + (smooth[i] - coarse[i]) * Clamp(s.HeightDetail, 0, 1.5) * 2;
            v = Clamp((v - black) * inv, 0, 1);
            v = Clamp((v - mid) * contrast + mid + brightness, 0, 1);
            v = Clamp(mid + (v - mid) * scale, 0, 1);
            if (s.InvertHeight) v = 1 - v;
            WriteGray(output, i, ToByte(v));
        }
        return output;
    }

    private static byte[] BuildNormal(float[] lum, int w, int h, PbrGenerationSettings s)
    {
        var smooth = Blur(lum, w, h, (int)Math.Round(Clamp(s.NormalSmoothing * 3, 0, 4)));
        var coarse = s.NormalSmoothing > 0.001 ? Blur(smooth, w, h, 2) : smooth;
        var fine = new float[w * h];
        double detail = Clamp(s.NormalDetail, 0, 1.5);
        double contrast = Clamp(s.NormalContrast, 0.2, 3);
        for (int i = 0; i < fine.Length; i++)
            fine[i] = (float)Clamp((smooth[i] - 0.5) * contrast + 0.5 + (smooth[i] - coarse[i]) * detail * 2.2, 0, 1);

        double strength = Clamp(s.NormalStrength, 0.05, 10);
        int ySign = (s.DirectXNormal ^ s.InvertNormalGreen) ? -1 : 1;
        double sx = w / (double)Math.Max(1, Math.Min(w, h));
        double sy = h / (double)Math.Max(1, Math.Min(w, h));
        var output = new byte[w * h * 4];
        for (int y = 0; y < h; y++)
        {
            int ym = Wrap(y - 1, h), yp = Wrap(y + 1, h);
            for (int x = 0; x < w; x++)
            {
                int xm = Wrap(x - 1, w), xp = Wrap(x + 1, w);
                double tl = fine[ym * w + xm], tc = fine[ym * w + x], tr = fine[ym * w + xp];
                double ml = fine[y * w + xm], mr = fine[y * w + xp];
                double bl = fine[yp * w + xm], bc = fine[yp * w + x], br = fine[yp * w + xp];
                double dx = s.UseSobel
                    ? (tr + 2 * mr + br - tl - 2 * ml - bl) / 4 * sx
                    : (3 * tr + 10 * mr + 3 * br - 3 * tl - 10 * ml - 3 * bl) / 16 * sx;
                double dy = s.UseSobel
                    ? (bl + 2 * bc + br - tl - 2 * tc - tr) / 4 * sy
                    : (3 * bl + 10 * bc + 3 * br - 3 * tl - 10 * tc - 3 * tr) / 16 * sy;
                double nx = -dx * strength, ny = -dy * strength * ySign, nz = 1;
                double invLen = 1 / Math.Sqrt(nx * nx + ny * ny + nz * nz);
                int p = (y * w + x) * 4;
                output[p + 2] = ToByte(nx * invLen * 0.5 + 0.5);
                output[p + 1] = ToByte(ny * invLen * 0.5 + 0.5);
                output[p] = ToByte(nz * invLen * 0.5 + 0.5);
                output[p + 3] = 255;
            }
        }
        EnforcePeriodicEdges(output, w, h);
        return output;
    }

    private static byte[] BuildRoughness(float[] lum, int w, int h, PbrGenerationSettings s)
    {
        var field = Blur(lum, w, h, (int)Math.Round(Clamp(s.RoughnessSmoothing * 3, 0, 4)));
        var output = new byte[w * h * 4];
        double baseline = Clamp(s.BaseRoughness, 0, 1);
        double contrast = Clamp(s.RoughnessContrast, 0.1, 3);
        double fine = Clamp(s.RoughnessFineVariation, 0, 1);
        double large = Clamp(s.RoughnessLargeVariation, 0, 1);
        double highlightExponent = 0.45 + (1 - Clamp(s.HighlightBehavior, 0, 1)) * 1.15;
        for (int y = 0; y < h; y++)
        for (int x = 0; x < w; x++)
        {
            int i = y * w + x;
            double u = (x + 0.5) / w, v = (y + 0.5) / h;
            double micro = 1 - field[i];
            double n1 = (PeriodicNoise(u, v, 16, s.Seed + 503) - 0.5) * fine;
            double n2 = (PeriodicNoise(u, v, 3, s.Seed + 907) - 0.5) * large;
            double value = Clamp((baseline + (micro - 0.5) * 0.45 + n1 + n2 - 0.5) * contrast + 0.5, 0.02, 1);
            value = Clamp(Math.Pow(value, highlightExponent), 0.02, 1);
            if (s.InvertRoughness) value = 1 - value;
            WriteGray(output, i, ToByte(value));
        }
        return output;
    }

    private static byte[] BuildMetallic(float[] lum, int w, int h, PbrGenerationSettings s)
    {
        var output = new byte[w * h * 4];
        double amount = Clamp(s.MetallicAmount, 0, 1);
        double mask = Clamp(s.MetallicMaskStrength, 0, 1);
        double threshold = Clamp(s.MetallicThreshold, 0, 1);
        double contrast = Clamp(s.MetallicContrast, 0.1, 3);
        double variation = Clamp(s.MetallicVariation, 0, 1);
        for (int y = 0; y < h; y++)
        for (int x = 0; x < w; x++)
        {
            int i = y * w + x;
            double n = (PeriodicNoise((x + 0.5) / w, (y + 0.5) / h, 6, s.Seed + 1201) - 0.5) * variation;
            double maskValue = Clamp((lum[i] + n - threshold) * (contrast * 4) + 0.5, 0, 1);
            double value = Clamp(amount * (1 - mask) + amount * maskValue * mask, 0, 1);
            WriteGray(output, i, ToByte(value));
        }
        return output;
    }

    private static float[] BuildLuminance(byte[] src, int w, int h)
    {
        var result = new float[w * h];
        for (int i = 0; i < result.Length; i++)
        {
            int p = i * 4;
            double r = src[p + 2] / 255.0;
            double g = src[p + 1] / 255.0;
            double b = src[p] / 255.0;
            result[i] = (float)Clamp(0.2126 * r + 0.7152 * g + 0.0722 * b, 0, 1);
        }
        return result;
    }

    private static float[] Blur(float[] src, int w, int h, int radius)
    {
        if (radius <= 0) return (float[])src.Clone();
        var tmp = new float[src.Length]; var dst = new float[src.Length];
        int diameter = radius * 2 + 1;
        for (int y = 0; y < h; y++)
        for (int x = 0; x < w; x++)
        {
            double sum = 0;
            for (int k = -radius; k <= radius; k++) sum += src[y * w + Wrap(x + k, w)];
            tmp[y * w + x] = (float)(sum / diameter);
        }
        for (int y = 0; y < h; y++)
        for (int x = 0; x < w; x++)
        {
            double sum = 0;
            for (int k = -radius; k <= radius; k++) sum += tmp[Wrap(y + k, h) * w + x];
            dst[y * w + x] = (float)(sum / diameter);
        }
        return dst;
    }

    private static double PeriodicNoise(double u, double v, int period, int seed)
    {
        double x = u * period, y = v * period;
        int ix = (int)Math.Floor(x), iy = (int)Math.Floor(y);
        double tx = Smooth(x - ix), ty = Smooth(y - iy);
        double a = Lerp(Hash(ix, iy, period, seed), Hash(ix + 1, iy, period, seed), tx);
        double b = Lerp(Hash(ix, iy + 1, period, seed), Hash(ix + 1, iy + 1, period, seed), tx);
        return Lerp(a, b, ty);
    }

    private static double Hash(int x, int y, int period, int seed)
    {
        unchecked
        {
            uint a = (uint)Wrap(x, period), b = (uint)Wrap(y, period);
            uint h = a ^ (b * 0x9E3779B1u) ^ (uint)seed;
            h ^= h >> 13; h *= 0x85EBCA6Bu; h ^= h >> 16;
            return h / (double)uint.MaxValue;
        }
    }

    private static void EnforcePeriodicEdges(byte[] d, int w, int h)
    {
        for (int y = 0; y < h; y++)
        {
            int l = (y * w) * 4, r = (y * w + w - 1) * 4;
            AveragePixel(d, l, r);
        }
        for (int x = 0; x < w; x++)
        {
            int t = x * 4, b = ((h - 1) * w + x) * 4;
            AveragePixel(d, t, b);
        }
    }

    private static void AveragePixel(byte[] d, int a, int b)
    {
        for (int c = 0; c < 3; c++)
        {
            byte avg = (byte)((d[a + c] + d[b + c] + 1) / 2);
            d[a + c] = avg; d[b + c] = avg;
        }
    }

    private static void WriteGray(byte[] output, int pixel, byte value)
    {
        int p = pixel * 4;
        output[p] = output[p + 1] = output[p + 2] = value;
        output[p + 3] = 255;
    }

    private static double ApplyLevels(double x, double black, double inverseRange, double inverseGamma, double outputBlack, double outputRange)
    {
        double normalized = Clamp((x - black) * inverseRange, 0, 1);
        double linear = Math.Pow(normalized, 2.2);
        double graded = Math.Pow(linear, inverseGamma);
        double encoded = Math.Pow(Clamp(graded, 0, 1), 1 / 2.2);
        return Clamp(outputBlack + encoded * outputRange, 0, 1);
    }

    private static (double h, double s, double l) RgbToHsl(double r, double g, double b)
    {
        double max = Math.Max(r, Math.Max(g, b)), min = Math.Min(r, Math.Min(g, b));
        double l = (max + min) * 0.5, d = max - min;
        if (d < 1e-8) return (0, 0, l);
        double sat = l > 0.5 ? d / (2 - max - min) : d / (max + min);
        double h = max == r ? (g - b) / d + (g < b ? 6 : 0)
            : max == g ? (b - r) / d + 2 : (r - g) / d + 4;
        return (h / 6, sat, l);
    }

    private static (double r, double g, double b) HslToRgb(double h, double s, double l)
    {
        if (s < 1e-8) return (l, l, l);
        double q = l < 0.5 ? l * (1 + s) : l + s - l * s;
        double p = 2 * l - q;
        return (Hue(p, q, h + 1.0 / 3), Hue(p, q, h), Hue(p, q, h - 1.0 / 3));
    }

    private static double Hue(double p, double q, double t)
    {
        if (t < 0) t += 1; if (t > 1) t -= 1;
        if (t < 1.0 / 6) return p + (q - p) * 6 * t;
        if (t < 0.5) return q;
        if (t < 2.0 / 3) return p + (q - p) * (2.0 / 3 - t) * 6;
        return p;
    }

        private static double Smooth(double x) => x * x * (3 - 2 * x);
    private static double Lerp(double a, double b, double t) => a + (b - a) * t;
    private static double Wrap01(double x) => x - Math.Floor(x);
    private static int Wrap(int x, int size) { int m = x % size; return m < 0 ? m + size : m; }
    private static double Clamp(double x, double min, double max) => double.IsFinite(x) ? Math.Clamp(x, min, max) : min;
    private static byte ToByte(double x) => (byte)Math.Clamp((int)Math.Round(Clamp(x, 0, 1) * 255), 0, 255);

    private static void ValidateSource(byte[] source, int width, int height)
    {
        if (source is null) throw new ArgumentNullException(nameof(source));
        if (width <= 0 || height <= 0 || width > MaximumDimension || height > MaximumDimension ||
            (long)width * height > MaximumPixels || source.LongLength != (long)width * height * 4)
            throw new ArgumentException("PBR source must be a valid BGRA32 image up to 8192 px per side and 16 megapixels.");
    }
}