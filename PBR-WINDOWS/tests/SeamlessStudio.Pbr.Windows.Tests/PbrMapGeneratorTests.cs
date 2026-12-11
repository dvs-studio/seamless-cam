using SeamlessStudio.Pbr.Windows.Services;
using Xunit;

namespace SeamlessStudio.Pbr.Windows.Tests;

public sealed class PbrMapGeneratorTests
{
    private static byte[] MakePattern(int w, int h)
    {
        var buf = new byte[w * h * 4];
        for (int y = 0; y < h; y++)
        for (int x = 0; x < w; x++)
        {
            int p = (y * w + x) * 4;
            buf[p] = (byte)((x * 11 + y * 5) & 255);
            buf[p + 1] = (byte)((x * 3 + y * 13) & 255);
            buf[p + 2] = (byte)((x * 17 + y * 7) & 255);
            buf[p + 3] = (byte)(x == 0 ? 110 : 255);
        }
        return buf;
    }

    [Fact]
    public void Generate_ProducesFiveMapsWithExpectedDimensionsAndImmutableSource()
    {
        byte[] src = MakePattern(32, 24);
        byte[] snapshot = (byte[])src.Clone();

        var maps = PbrMapGenerator.Generate(src, 32, 24, new PbrGenerationSettings());

        Assert.Equal(32, maps.Width);
        Assert.Equal(24, maps.Height);
        Assert.Equal(src.Length, maps.BaseColor.Length);
        Assert.Equal(src.Length, maps.Normal.Length);
        Assert.Equal(src.Length, maps.HeightMap.Length);
        Assert.Equal(src.Length, maps.Roughness.Length);
        Assert.Equal(src.Length, maps.Metallic.Length);
        Assert.Equal(snapshot, src);
        Assert.Equal("OpenGL (+Y)", maps.NormalConvention);
    }

    [Fact]
    public void BaseColorGrading_PreservesAlphaAndDoesNotAlterDataMaps()
    {
        byte[] src = MakePattern(24, 24);
        var defaultSettings = new PbrGenerationSettings();
        var gradedSettings = defaultSettings with { HueShift = 45, Saturation = 1.6, Gamma = 1.4, InputBlack = 0.08 };

        var baseline = PbrMapGenerator.Generate(src, 24, 24, defaultSettings);
        var graded = PbrMapGenerator.Generate(src, 24, 24, gradedSettings);

        Assert.NotEqual(baseline.BaseColor, graded.BaseColor);
        Assert.Equal(src[3], graded.BaseColor[3]);
        Assert.Equal(baseline.Normal, graded.Normal);
        Assert.Equal(baseline.HeightMap, graded.HeightMap);
        Assert.Equal(baseline.Roughness, graded.Roughness);
        Assert.Equal(baseline.Metallic, graded.Metallic);
    }

    [Fact]
    public void NormalConvention_DirectXMirrorsOpenGlGreenChannelAndInvertHeightFlipsScalarValues()
    {
        byte[] src = MakePattern(32, 32);
        var glMaps = PbrMapGenerator.Generate(src, 32, 32, new PbrGenerationSettings());
        var dxMaps = PbrMapGenerator.Generate(src, 32, 32, new PbrGenerationSettings { DirectXNormal = true, InvertHeight = true });

        Assert.Equal("DirectX (-Y)", dxMaps.NormalConvention);
        int maxGreenDiff = 0;
        int maxHeightSumError = 0;
        for (int i = 0; i < glMaps.Normal.Length; i += 4)
        {
            maxGreenDiff = Math.Max(maxGreenDiff, Math.Abs(255 - glMaps.Normal[i + 1] - dxMaps.Normal[i + 1]));
            maxHeightSumError = Math.Max(maxHeightSumError, Math.Abs(255 - (glMaps.HeightMap[i] + dxMaps.HeightMap[i])));
        }
        Assert.InRange(maxGreenDiff, 0, 2);
        Assert.InRange(maxHeightSumError, 0, 2);
    }

    [Fact]
    public void MetallicMask_ZeroAmountStaysBlackAndNonZeroRespondsToLuminance()
    {
        byte[] src = MakePattern(24, 24);
        var zero = PbrMapGenerator.Generate(src, 24, 24, new PbrGenerationSettings { MetallicAmount = 0 });
        for (int i = 0; i < zero.Metallic.Length; i += 4)
        {
            Assert.Equal(0, zero.Metallic[i]);
            Assert.Equal(255, zero.Metallic[i + 3]);
        }

        var metal = PbrMapGenerator.Generate(src, 24, 24, new PbrGenerationSettings { MetallicAmount = 0.85, MetallicThreshold = 0.3 });
        Assert.Contains(metal.Metallic, b => b > 100);
    }

    [Theory]
    [InlineData(0, 16)]
    [InlineData(16, 0)]
    [InlineData(8193, 4)]
    public void Generate_InvalidDimensions_ThrowsArgumentException(int width, int height)
    {
        var buf = new byte[Math.Max(4, width * Math.Max(1, height) * 4)];
        Assert.Throws<ArgumentException>(() => PbrMapGenerator.Generate(buf, width, height));
    }
}
