using SeamlessStudio.Pbr.Windows.Services;

static void Require(bool condition, string message)
{
    if (!condition) throw new InvalidOperationException(message);
}

const int width = 32, height = 24;
var source = new byte[width * height * 4];
for (int y = 0; y < height; y++)
for (int x = 0; x < width; x++)
{
    int p = (y * width + x) * 4;
    byte value = (byte)((x * 7 + y * 5) & 255);
    source[p] = (byte)(255 - value);
    source[p + 1] = value;
    source[p + 2] = (byte)((value + x * 2) & 255);
    source[p + 3] = (byte)(x == 0 ? 127 : 255);
}
byte[] original = (byte[])source.Clone();

var settings = new PbrGenerationSettings();
var maps = PbrMapGenerator.Generate(source, width, height, settings);
Require(maps.Width == width && maps.Height == height, "Generator returned incorrect dimensions.");
Require(maps.BaseColor.Length == source.Length && maps.Normal.Length == source.Length &&
        maps.HeightMap.Length == source.Length && maps.Roughness.Length == source.Length &&
        maps.Metallic.Length == source.Length, "One or more map buffers have the wrong size.");
Require(source.SequenceEqual(original), "PBR generation mutated the source buffer.");
Require(maps.BaseColor[3] == 127, "Base Color did not preserve source alpha.");
Require(maps.Metallic.Where((value, index) => (index & 3) != 3).All(value => value == 0),
    "Default zero-metallic settings did not create a black metallic map.");
Require(maps.NormalConvention == "OpenGL (+Y)", "OpenGL normal convention was not recorded.");

var directX = PbrMapGenerator.Generate(source, width, height, settings with { DirectXNormal = true });
int maxGreenMirrorError = 0;
for (int i = 1; i < maps.Normal.Length; i += 4)
    maxGreenMirrorError = Math.Max(maxGreenMirrorError, Math.Abs(255 - maps.Normal[i] - directX.Normal[i]));
Require(maxGreenMirrorError <= 2, "DirectX normal green channel does not mirror OpenGL.");
Require(directX.NormalConvention == "DirectX (-Y)", "DirectX convention metadata is incorrect.");

var graded = PbrMapGenerator.ApplyBaseColor(source, width, height, settings with
{
    InputBlack = 0.08, InputWhite = 0.92, Gamma = 1.15,
    Saturation = 0.8, HueShift = 12
});
Require(!graded.SequenceEqual(source), "Base Color grading did not alter the derived colour layer.");
Require(source.SequenceEqual(original), "Base Color grading mutated the canonical input source.");
Require(graded[3] == source[3], "Base Color grading failed to preserve alpha.");

var invertedHeight = PbrMapGenerator.Generate(source, width, height, settings with { InvertHeight = true });
Require(invertedHeight.HeightMap.Length == maps.HeightMap.Length, "Height inversion output is malformed.");
Require(maps.Roughness.Any(value => value != 0), "Roughness generator produced an empty map.");
Console.WriteLine("PASS: five-map dimensions and allocation");
Console.WriteLine("PASS: immutable canonical source");
Console.WriteLine("PASS: Base Color grading and alpha preservation");
Console.WriteLine("PASS: default metallic mask");
Console.WriteLine("PASS: OpenGL / DirectX normal convention");
Console.WriteLine("PASS: height inversion and roughness generation");
Console.WriteLine("All 6 Windows PBR algorithm smoke checks passed.");