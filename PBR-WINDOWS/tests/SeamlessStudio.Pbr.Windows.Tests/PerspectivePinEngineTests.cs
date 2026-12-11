using SeamlessStudio.Pbr.Windows.Services;
using Xunit;

namespace SeamlessStudio.Pbr.Windows.Tests;

public sealed class PerspectivePinEngineTests
{
    [Fact]
    public void ValidateQuad_AcceptsConvexAndRejectsTwistedCollinearDegenerateQuads()
    {
        Assert.True(PerspectivePinEngine.ValidateQuad(
            new(0.1, 0.1), new(0.9, 0.15), new(0.85, 0.9), new(0.12, 0.85)).IsValid);

        // Twisted butterfly quad
        Assert.False(PerspectivePinEngine.ValidateQuad(
            new(0.1, 0.1), new(0.9, 0.9), new(0.9, 0.1), new(0.1, 0.9)).IsValid);

        // Collinear edge
        Assert.False(PerspectivePinEngine.ValidateQuad(
            new(0.1, 0.1), new(0.5, 0.5), new(0.9, 0.9), new(0.1, 0.9)).IsValid);

        // Zero-area tiny quad
        Assert.False(PerspectivePinEngine.ValidateQuad(
            new(0.5, 0.5), new(0.505, 0.5), new(0.505, 0.505), new(0.5, 0.505)).IsValid);
    }

    [Fact]
    public void SolveHomography_MapsUnitSquareCornersAccurately()
    {
        var tl = new NormalizedPoint(0.2, 0.1);
        var tr = new NormalizedPoint(0.8, 0.25);
        var br = new NormalizedPoint(0.9, 0.85);
        var bl = new NormalizedPoint(0.15, 0.9);

        double[]? h = PerspectivePinEngine.SolveHomography(tl, tr, br, bl);
        Assert.NotNull(h);

        static NormalizedPoint Apply(double[] m, double u, double v)
        {
            double d = m[6] * u + m[7] * v + m[8];
            return new((m[0] * u + m[1] * v + m[2]) / d, (m[3] * u + m[4] * v + m[5]) / d);
        }

        var mappedTl = Apply(h!, 0, 0);
        var mappedBr = Apply(h!, 1, 1);
        Assert.InRange(Math.Abs(mappedTl.X - tl.X), 0, 1e-6);
        Assert.InRange(Math.Abs(mappedTl.Y - tl.Y), 0, 1e-6);
        Assert.InRange(Math.Abs(mappedBr.X - br.X), 0, 1e-6);
        Assert.InRange(Math.Abs(mappedBr.Y - br.Y), 0, 1e-6);
    }

    [Fact]
    public void RectifyBgra32_RespectsTransparentOutsideAndResamplesWithinBounds()
    {
        const int w = 32, h = 32;
        var src = new byte[w * h * 4];
        for (int i = 0; i < w * h; i++)
        {
            src[i * 4 + 2] = 240;
            src[i * 4 + 3] = 255;
        }

        // Quad extends outside [0,1] on top-left corner
        byte[] rectifiedTransparent = PerspectivePinEngine.RectifyBgra32(
            src, w, h, new(-0.4, -0.4), new(0.9, 0.1), new(0.9, 0.9), new(0.1, 0.9), w, h, transparentOutside: true);
        Assert.Equal(0, rectifiedTransparent[3]);

        byte[] rectifiedClamped = PerspectivePinEngine.RectifyBgra32(
            src, w, h, new(-0.4, -0.4), new(0.9, 0.1), new(0.9, 0.9), new(0.1, 0.9), w, h, transparentOutside: false);
        Assert.Equal(255, rectifiedClamped[3]);
    }
}
