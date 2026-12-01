using System;

namespace SeamlessStudio.Pbr.Windows.Services;

public readonly record struct NormalizedPoint(double X, double Y);

public readonly record struct QuadValidationResult(bool IsValid, double Area, string Reason);

/// <summary>
/// Four-corner planar homography solver and premultiplied-alpha inverse rectifier
/// matching docs/DISPLACEMENT_AND_TILE_EDITING_SPEC.md.
/// </summary>
public static class PerspectivePinEngine
{
    public static QuadValidationResult ValidateQuad(
        NormalizedPoint tl,
        NormalizedPoint tr,
        NormalizedPoint br,
        NormalizedPoint bl)
    {
        Span<NormalizedPoint> pts = stackalloc NormalizedPoint[] { tl, tr, br, bl };
        foreach (var p in pts)
        {
            if (!double.IsFinite(p.X) || !double.IsFinite(p.Y))
                return new QuadValidationResult(false, 0, "Pin coordinates must be finite.");
        }
        if (SegmentsIntersect(tl, tr, br, bl) || SegmentsIntersect(tr, br, bl, tl))
            return new QuadValidationResult(false, 0, "Pins cross each other; keep TL/TR/BR/BL untwisted.");

        int pos = 0, neg = 0;
        double area2 = 0;
        for (int i = 0; i < 4; i++)
        {
            var a = pts[i];
            var b = pts[(i + 1) % 4];
            var c = pts[(i + 2) % 4];
            double cross = Orient(a, b, c);
            if (cross > 1e-5) pos++;
            else if (cross < -1e-5) neg++;
            else return new QuadValidationResult(false, 0, "Collinear corner pins cannot form a rectangle.");
            area2 += a.X * b.Y - b.X * a.Y;
        }
        if (pos != 4 && neg != 4)
            return new QuadValidationResult(false, 0, "Perspective quad must be convex.");

        double area = Math.Abs(area2) * 0.5;
        if (area < 0.002)
            return new QuadValidationResult(false, area, "Perspective quad is too small or degenerate.");

        return new QuadValidationResult(true, area, string.Empty);
    }

    public static double[]? SolveHomography(
        NormalizedPoint tl,
        NormalizedPoint tr,
        NormalizedPoint br,
        NormalizedPoint bl)
    {
        if (!ValidateQuad(tl, tr, br, bl).IsValid) return null;
        var corr = new (double u, double v, double x, double y)[]
        {
            (0, 0, tl.X, tl.Y),
            (1, 0, tr.X, tr.Y),
            (1, 1, br.X, br.Y),
            (0, 1, bl.X, bl.Y)
        };

        var a = new double[8, 8];
        var b = new double[8];
        for (int i = 0; i < 4; i++)
        {
            var (u, v, x, y) = corr[i];
            int r0 = i * 2;
            a[r0, 0] = u; a[r0, 1] = v; a[r0, 2] = 1; a[r0, 6] = -x * u; a[r0, 7] = -x * v; b[r0] = x;
            int r1 = r0 + 1;
            a[r1, 3] = u; a[r1, 4] = v; a[r1, 5] = 1; a[r1, 6] = -y * u; a[r1, 7] = -y * v; b[r1] = y;
        }

        const int n = 8;
        for (int col = 0; col < n; col++)
        {
            int pivot = col;
            double best = Math.Abs(a[col, col]);
            for (int r = col + 1; r < n; r++)
            {
                if (Math.Abs(a[r, col]) > best) { best = Math.Abs(a[r, col]); pivot = r; }
            }
            if (best < 1e-10) return null;
            if (pivot != col)
            {
                for (int c = col; c < n; c++) (a[col, c], a[pivot, c]) = (a[pivot, c], a[col, c]);
                (b[col], b[pivot]) = (b[pivot], b[col]);
            }
            double diag = a[col, col];
            for (int r = col + 1; r < n; r++)
            {
                double f = a[r, col] / diag;
                for (int c = col; c < n; c++) a[r, c] -= f * a[col, c];
                b[r] -= f * b[col];
            }
        }

        var h = new double[9];
        for (int r = n - 1; r >= 0; r--)
        {
            double sum = b[r];
            for (int c = r + 1; c < n; c++) sum -= a[r, c] * h[c];
            h[r] = sum / a[r, r];
        }
        h[8] = 1.0;
        return h;
    }

    public static byte[] RectifyBgra32(
        byte[] srcBgra,
        int srcWidth,
        int srcHeight,
        NormalizedPoint tl,
        NormalizedPoint tr,
        NormalizedPoint br,
        NormalizedPoint bl,
        int outWidth,
        int outHeight,
        bool transparentOutside)
    {
        var h = SolveHomography(tl, tr, br, bl)
            ?? throw new InvalidOperationException("Perspective pins do not form a valid convex quad.");

        var dst = new byte[outWidth * outHeight * 4];
        for (int y = 0; y < outHeight; y++)
        {
            double v = (y + 0.5) / outHeight;
            for (int x = 0; x < outWidth; x++)
            {
                double u = (x + 0.5) / outWidth;
                double denom = h[6] * u + h[7] * v + h[8];
                double sx = Math.Abs(denom) > 1e-8 ? (h[0] * u + h[1] * v + h[2]) / denom : 0.5;
                double sy = Math.Abs(denom) > 1e-8 ? (h[3] * u + h[4] * v + h[5]) / denom : 0.5;
                var px = SamplePremulBilinearBgra(srcBgra, srcWidth, srcHeight, sx * srcWidth - 0.5, sy * srcHeight - 0.5, transparentOutside);
                int idx = (y * outWidth + x) * 4;
                dst[idx] = px.b;
                dst[idx + 1] = px.g;
                dst[idx + 2] = px.r;
                dst[idx + 3] = px.a;
            }
        }
        return dst;
    }

    private static (byte b, byte g, byte r, byte a) SamplePremulBilinearBgra(
        byte[] src,
        int w,
        int h,
        double fx,
        double fy,
        bool transparentOutside)
    {
        int x0 = (int)Math.Floor(fx);
        int y0 = (int)Math.Floor(fy);
        double tx = fx - x0;
        double ty = fy - y0;

        int Index(int ix, int iy)
        {
            if (transparentOutside && (ix < 0 || ix >= w || iy < 0 || iy >= h)) return -1;
            int cx = Math.Clamp(ix, 0, w - 1);
            int cy = Math.Clamp(iy, 0, h - 1);
            return (cy * w + cx) * 4;
        }

        Span<int> indices = stackalloc int[] { Index(x0, y0), Index(x0 + 1, y0), Index(x0, y0 + 1), Index(x0 + 1, y0 + 1) };
        Span<double> weights = stackalloc double[] { (1 - tx) * (1 - ty), tx * (1 - ty), (1 - tx) * ty, tx * ty };

        double pb = 0, pg = 0, pr = 0, pa = 0;
        for (int i = 0; i < 4; i++)
        {
            int idx = indices[i];
            if (idx < 0) continue;
            double wt = weights[i];
            double a = src[idx + 3] / 255.0;
            pb += (src[idx] / 255.0) * a * wt;
            pg += (src[idx + 1] / 255.0) * a * wt;
            pr += (src[idx + 2] / 255.0) * a * wt;
            pa += a * wt;
        }
        if (pa <= 1e-5) return (0, 0, 0, 0);
        return (
            (byte)Math.Clamp(Math.Round((pb / pa) * 255.0), 0, 255),
            (byte)Math.Clamp(Math.Round((pg / pa) * 255.0), 0, 255),
            (byte)Math.Clamp(Math.Round((pr / pa) * 255.0), 0, 255),
            (byte)Math.Clamp(Math.Round(pa * 255.0), 0, 255)
        );
    }

    private static double Orient(NormalizedPoint a, NormalizedPoint b, NormalizedPoint c) =>
        (b.X - a.X) * (c.Y - a.Y) - (b.Y - a.Y) * (c.X - a.X);

    private static bool SegmentsIntersect(NormalizedPoint a1, NormalizedPoint a2, NormalizedPoint b1, NormalizedPoint b2)
    {
        double o1 = Orient(a1, a2, b1), o2 = Orient(a1, a2, b2);
        double o3 = Orient(b1, b2, a1), o4 = Orient(b1, b2, a2);
        return (o1 * o2 < 0) && (o3 * o4 < 0);
    }
}
