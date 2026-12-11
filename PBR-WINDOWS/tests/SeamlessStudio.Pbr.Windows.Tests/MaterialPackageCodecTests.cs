using System.IO.Compression;
using System.Security.Cryptography;
using System.Text;
using System.Text.Json;
using SeamlessStudio.Pbr.Windows.Services;
using Xunit;

namespace SeamlessStudio.Pbr.Windows.Tests;

public sealed class MaterialPackageCodecTests : IDisposable
{
    private readonly string _tempDir = Path.Combine(Path.GetTempPath(), "ss-pbr-pkg-tests-" + Guid.NewGuid().ToString("N")[..8]);

    public MaterialPackageCodecTests() => Directory.CreateDirectory(_tempDir);

    public void Dispose()
    {
        if (Directory.Exists(_tempDir))
            try { Directory.Delete(_tempDir, recursive: true); } catch { }
    }

    private static byte[] MakeSource(int w, int h)
    {
        var buf = new byte[w * h * 4];
        for (int i = 0; i < w * h; i++)
        {
            int p = i * 4;
            buf[p] = (byte)(i & 255);
            buf[p + 1] = (byte)((i * 3) & 255);
            buf[p + 2] = (byte)((i * 7) & 255);
            buf[p + 3] = 255;
        }
        return buf;
    }

    [Fact]
    public void WriteAndReadCanonicalPackage_RoundTripsFiveMapsOriginalSourceAndHashesForBothExtensions()
    {
        byte[] src = MakeSource(16, 16);
        var settings = new PbrGenerationSettings { DirectXNormal = true, HueShift = 25 };
        var maps = PbrMapGenerator.Generate(src, 16, 16, settings);
        var meta = new MaterialPackageMetadata("BrickTest", 3, 30, 30, 1.0, 0.65, "sphere", "perspective", "studio", 45, 1.2, 0.9);

        string ssmatPath = Path.Combine(_tempDir, "brick.ssmat");
        string zipPath = Path.Combine(_tempDir, "brick.zip");

        MaterialPackageCodec.WriteCanonicalPackage(ssmatPath, maps, settings, meta, src, 16, 16);
        MaterialPackageCodec.WriteCanonicalPackage(zipPath, maps, settings, meta, src, 16, 16);

        var importedSsmat = MaterialPackageCodec.ReadMaterialArchive(ssmatPath);
        var importedZip = MaterialPackageCodec.ReadMaterialArchive(zipPath);

        Assert.Equal("DirectX (-Y)", importedSsmat.NormalConvention);
        Assert.Equal(maps.BaseColor, importedSsmat.BaseColor);
        Assert.Equal(maps.Normal, importedSsmat.Normal);
        Assert.Equal(maps.HeightMap, importedSsmat.HeightMap);
        Assert.Equal(maps.Roughness, importedSsmat.Roughness);
        Assert.Equal(maps.Metallic, importedSsmat.Metallic);
        Assert.Equal(src, importedSsmat.OriginalSource);
        Assert.Equal(16, importedSsmat.OriginalSourceWidth);
        Assert.Equal(importedSsmat.BaseColor, importedZip.BaseColor);
    }

    [Fact]
    public void ReadMaterialArchive_ImportsLegacyAndroidZipMappingDisplacementToHeight()
    {
        byte[] albedoPng = MaterialPackageCodec.EncodeBgra32ToPngBytes(MakeSource(8, 8), 8, 8);
        byte[] heightPng = MaterialPackageCodec.EncodeBgra32ToPngBytes(MakeSource(8, 8).Select((_, i) => (byte)(i % 4 == 3 ? 255 : 210)).ToArray(), 8, 8);
        byte[] normalPng = MaterialPackageCodec.EncodeBgra32ToPngBytes(MakeSource(8, 8), 8, 8);
        byte[] roughPng = MaterialPackageCodec.EncodeBgra32ToPngBytes(MakeSource(8, 8), 8, 8);
        byte[] metalPng = MaterialPackageCodec.EncodeBgra32ToPngBytes(MakeSource(8, 8), 8, 8);

        string legacyPath = Path.Combine(_tempDir, "legacy_android.zip");
        using (var fs = File.Create(legacyPath))
        using (var zip = new ZipArchive(fs, ZipArchiveMode.Create))
        {
            void Add(string name, byte[] data)
            {
                var entry = zip.CreateEntry(name);
                using var s = entry.Open();
                s.Write(data, 0, data.Length);
            }
            Add("Albedo.png", albedoPng);
            Add("Normal.png", normalPng);
            Add("Displacement.png", heightPng);
            Add("Roughness.png", roughPng);
            Add("Metallic.png", metalPng);
            Add("material-settings.json", Encoding.UTF8.GetBytes("{\"version\":1}"));
        }

        var imported = MaterialPackageCodec.ReadMaterialArchive(legacyPath);
        Assert.Equal(8, imported.Width);
        Assert.Equal(210, imported.HeightMap[0]);
        Assert.Null(imported.OriginalSource);
    }

    [Fact]
    public void ReadMaterialArchive_RejectsTraversalDuplicateSymlinkHashMismatchAndUnsupportedVersion()
    {
        byte[] png8x8 = MaterialPackageCodec.EncodeBgra32ToPngBytes(MakeSource(8, 8), 8, 8);

        // 1. Traversal path
        string traversalZip = Path.Combine(_tempDir, "traversal.ssmat");
        using (var fs = File.Create(traversalZip))
        using (var zip = new ZipArchive(fs, ZipArchiveMode.Create))
        {
            var e = zip.CreateEntry("../evil.png");
            using var s = e.Open();
            s.Write(png8x8, 0, png8x8.Length);
        }
        Assert.Throws<InvalidDataException>(() => MaterialPackageCodec.ReadMaterialArchive(traversalZip));

        // 2. Duplicate normalized case-insensitive path
        string dupZip = Path.Combine(_tempDir, "dup.zip");
        using (var fs = File.Create(dupZip))
        using (var zip = new ZipArchive(fs, ZipArchiveMode.Create))
        {
            foreach (var name in new[] { "Albedo.png", "albedo.png" })
            {
                var e = zip.CreateEntry(name);
                using var s = e.Open();
                s.Write(png8x8, 0, png8x8.Length);
            }
        }
        Assert.Throws<InvalidDataException>(() => MaterialPackageCodec.ReadMaterialArchive(dupZip));

        // 3. Symlink ExternalAttributes
        string symZip = Path.Combine(_tempDir, "sym.ssmat");
        using (var fs = File.Create(symZip))
        using (var zip = new ZipArchive(fs, ZipArchiveMode.Create))
        {
            var e = zip.CreateEntry("textures/basecolor.png");
            e.ExternalAttributes = unchecked((int)0xA1FF0000u);
            using var s = e.Open();
            s.Write(png8x8, 0, png8x8.Length);
        }
        Assert.Throws<InvalidDataException>(() => MaterialPackageCodec.ReadMaterialArchive(symZip));

        // 4. SHA-256 mismatch
        string tamperZip = Path.Combine(_tempDir, "tamper.ssmat");
        var settings = new PbrGenerationSettings();
        var maps = PbrMapGenerator.Generate(MakeSource(8, 8), 8, 8, settings);
        var meta = new MaterialPackageMetadata("Tamper", 1, 30, 30, 1, 0.65, "sphere", "perspective", "studio");
        MaterialPackageCodec.WriteCanonicalPackage(tamperZip, maps, settings, meta);

        string tamperedOut = Path.Combine(_tempDir, "tampered_rewritten.ssmat");
        using (var srcFs = File.OpenRead(tamperZip))
        using (var srcZip = new ZipArchive(srcFs, ZipArchiveMode.Read))
        using (var dstFs = File.Create(tamperedOut))
        using (var dstZip = new ZipArchive(dstFs, ZipArchiveMode.Create))
        {
            foreach (var srcEntry in srcZip.Entries)
            {
                var dstEntry = dstZip.CreateEntry(srcEntry.FullName);
                using var ss = srcEntry.Open();
                using var ds = dstEntry.Open();
                if (srcEntry.FullName == "textures/normal.png")
                {
                    byte[] alt = MaterialPackageCodec.EncodeBgra32ToPngBytes(MakeSource(8, 8), 8, 8);
                    ds.Write(alt, 0, alt.Length);
                }
                else
                {
                    ss.CopyTo(ds);
                }
            }
        }
        Assert.Throws<InvalidDataException>(() => MaterialPackageCodec.ReadMaterialArchive(tamperedOut));

        // 5. Unsupported major version
        string futureZip = Path.Combine(_tempDir, "future.ssmat");
        using (var fs = File.Create(futureZip))
        using (var zip = new ZipArchive(fs, ZipArchiveMode.Create))
        {
            var manifest = Encoding.UTF8.GetBytes(JsonSerializer.Serialize(new
            {
                format = "seamless-studio-material",
                formatVersion = new { major = 2, minor = 0 },
                maps = new { }
            }));
            var me = zip.CreateEntry("manifest.json");
            using var ms = me.Open();
            ms.Write(manifest, 0, manifest.Length);
        }
        Assert.Throws<InvalidDataException>(() => MaterialPackageCodec.ReadMaterialArchive(futureZip));
    }

    [Fact]
    public void ReadMaterialArchive_RejectsDimensionMismatchBetweenChannels()
    {
        byte[] png8 = MaterialPackageCodec.EncodeBgra32ToPngBytes(MakeSource(8, 8), 8, 8);
        byte[] png16 = MaterialPackageCodec.EncodeBgra32ToPngBytes(MakeSource(16, 16), 16, 16);

        string badDims = Path.Combine(_tempDir, "mismatch.zip");
        using (var fs = File.Create(badDims))
        using (var zip = new ZipArchive(fs, ZipArchiveMode.Create))
        {
            void Add(string name, byte[] data)
            {
                var entry = zip.CreateEntry(name);
                using var s = entry.Open();
                s.Write(data, 0, data.Length);
            }
            Add("Albedo.png", png8);
            Add("Normal.png", png16);
            Add("Displacement.png", png8);
            Add("Roughness.png", png8);
            Add("Metallic.png", png8);
        }

        Assert.Throws<InvalidDataException>(() => MaterialPackageCodec.ReadMaterialArchive(badDims));
    }
}
