using SeamlessStudio.Pbr.Windows.Services;
using Xunit;

namespace SeamlessStudio.Pbr.Windows.Tests;

public sealed class MirroredEdgeBlenderTests
{
    private static byte[] MakeSource(int w, int h)
    {
        var buf = new byte[w * h * 4];
        for (int y = 0; y < h; y++)
        for (int x = 0; x < w; x++)
        {
            int p = (y * w + x) * 4;
            buf[p] = (byte)((x * 9 + y * 3) & 255);
            buf[p + 1] = (byte)((x * 5 + y * 13) & 255);
            buf[p + 2] = (byte)((x * 17 + y * 7) & 255);
            buf[p + 3] = (byte)((x + y) % 3 == 0 ? 128 : 255);
        }
        return buf;
    }

    [Fact]
    public void ZeroOpacity_ReturnsExactCopyWithoutMutatingSource()
    {
        byte[] src = MakeSource(48, 48);
        byte[] snapshot = (byte[])src.Clone();

        byte[] result = MirroredEdgeBlender.Apply(src, 48, 48, sourceInsetPx: 8, bleedDistancePx: 12, opacity: 0.0, softness: 0.65);

        Assert.Equal(snapshot, src);
        Assert.Equal(snapshot, result);
        Assert.NotSame(src, result);
    }

    [Fact]
    public void FullOpacity_MatchesOppositeBordersPreservesCenterAndKeepsAlphaInRange()
    {
        const int w = 64, h = 48;
        byte[] src = MakeSource(w, h);
        byte[] snapshot = (byte[])src.Clone();

        byte[] output = MirroredEdgeBlender.Apply(src, w, h, sourceInsetPx: 6, bleedDistancePx: 10, opacity: 1.0, softness: 0.65);

        Assert.Equal(snapshot, src);
        Assert.NotEqual(snapshot, output);

        for (int y = 0; y < h; y++)
        {
            int left = y * w * 4;
            int right = (y * w + w - 1) * 4;
            for (int c = 0; c < 4; c++)
                Assert.Equal(output[left + c], output[right + c]);
        }

        for (int x = 0; x < w; x++)
        {
            int top = x * 4;
            int bottom = ((h - 1) * w + x) * 4;
            for (int c = 0; c < 4; c++)
                Assert.Equal(output[top + c], output[bottom + c]);
        }

        int center = ((h / 2) * w + w / 2) * 4;
        for (int c = 0; c < 4; c++)
            Assert.Equal(snapshot[center + c], output[center + c]);

        for (int i = 3; i < output.Length; i += 4)
            Assert.InRange(output[i], 128, 255);
    }
}
