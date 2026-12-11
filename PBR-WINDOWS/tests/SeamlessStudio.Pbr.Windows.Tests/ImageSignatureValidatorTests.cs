using SeamlessStudio.Pbr.Windows.Services;
using Xunit;

namespace SeamlessStudio.Pbr.Windows.Tests;

public sealed class ImageSignatureValidatorTests
{
    [Fact]
    public void DetectMime_RecognizesAllSupportedSignatures()
    {
        Assert.Equal("image/png", ImageSignatureValidator.DetectMime([137, 80, 78, 71, 13, 10, 26, 10, 0, 0]));
        Assert.Equal("image/jpeg", ImageSignatureValidator.DetectMime([0xFF, 0xD8, 0xFF, 0xE0]));
        Assert.Equal("image/webp", ImageSignatureValidator.DetectMime("RIFF\0\0\0\0WEBP"u8));
        Assert.Equal("image/bmp", ImageSignatureValidator.DetectMime("BM\0\0"u8));
        Assert.Equal("image/gif", ImageSignatureValidator.DetectMime("GIF89a"u8));
        Assert.Equal("image/tiff", ImageSignatureValidator.DetectMime([(byte)'I', (byte)'I', 42, 0]));
        Assert.Null(ImageSignatureValidator.DetectMime("not-an-image"u8));
    }

    [Fact]
    public void ValidateEncodedBytes_RejectsEmptyOversizedCorruptAndMismatchedExtensions()
    {
        Assert.False(ImageSignatureValidator.ValidateEncodedBytes([]).IsValid);
        Assert.False(ImageSignatureValidator.ValidateEncodedBytes("<html>bad</html>"u8).IsValid);

        byte[] pngHeader = [137, 80, 78, 71, 13, 10, 26, 10, 0, 0];
        Assert.True(ImageSignatureValidator.ValidateEncodedBytes(pngHeader, "tile.png", rejectExtensionMismatch: true).IsValid);
        Assert.False(ImageSignatureValidator.ValidateEncodedBytes(pngHeader, "renamed.jpg", rejectExtensionMismatch: true).IsValid);

        var oversized = ImageSignatureValidator.ValidateEncodedBytes(new byte[128], maxBytes: 64);
        Assert.False(oversized.IsValid);
    }

    [Theory]
    [InlineData(1024, 1024, true)]
    [InlineData(8192, 2048, true)]
    [InlineData(8192, 4096, false)] // 33.5 MP > 16 MP cap
    [InlineData(8193, 16, false)]   // > 8192 px edge cap
    [InlineData(0, 16, false)]
    public void ValidateDecodedDimensions_EnforcesEdgeAndMegapixelBounds(int w, int h, bool expectedValid)
    {
        Assert.Equal(expectedValid, ImageSignatureValidator.ValidateDecodedDimensions(w, h).IsValid);
    }
}
