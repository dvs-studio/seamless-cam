using SeamlessStudio.Pbr.Windows.Services;
using Xunit;

namespace SeamlessStudio.Pbr.Windows.Tests;

public sealed class EditLayerEngineTests
{
    private static byte[] MakeSolidBgra(int w, int h, byte b, byte g, byte r, byte a)
    {
        var buf = new byte[w * h * 4];
        for (int i = 0; i < buf.Length; i += 4)
        {
            buf[i] = b;
            buf[i + 1] = g;
            buf[i + 2] = r;
            buf[i + 3] = a;
        }
        return buf;
    }

    [Fact]
    public void LayerCrud_LockGuardsAndCompositeVisibilityWorkDeterministically()
    {
        byte[] basePixels = MakeSolidBgra(16, 16, 20, 40, 200, 255);
        var stack = EditLayerStack.Create(basePixels, 16, 16);

        Assert.Single(stack.Layers);
        Assert.False(stack.DeleteLayer("layer-1").Ok);

        Assert.True(stack.AddEmptyLayer("Overlay").Ok);
        Assert.Equal(2, stack.Layers.Count);
        string overlayId = stack.ActiveLayerId;

        Assert.True(stack.ToggleLock(overlayId).Ok);
        Assert.False(stack.RenameLayer(overlayId, "Blocked").Ok);
        Assert.False(stack.DeleteLayer(overlayId).Ok);
        Assert.False(stack.MoveLayer(overlayId, -1).Ok);

        Assert.True(stack.DuplicateLayer(overlayId).Ok);
        Assert.Equal(3, stack.Layers.Count);
        Assert.False(stack.GetActiveLayer()!.Locked);

        Assert.True(stack.ToggleLock(overlayId).Ok);
        Assert.True(stack.RenameLayer(overlayId, "Renamed Overlay").Ok);
        Assert.Equal("Renamed Overlay", stack.Layers[1].Name);
    }

    [Fact]
    public void EraserStroke_RespectsLockWrapEdgesAndPremultipliedTransparency()
    {
        byte[] basePixels = MakeSolidBgra(32, 32, 100, 150, 200, 255);
        var stack = EditLayerStack.Create(basePixels, 32, 32);
        string id = stack.ActiveLayerId;

        Assert.True(stack.ToggleLock(id).Ok);
        Assert.False(stack.ApplyEraserStroke(id, new[] { new PixelPoint(0, 16) }, new EditBrushSettings(Size: 10, Hardness: 1, Opacity: 1)).Ok);
        Assert.True(stack.ToggleLock(id).Ok);

        var res = stack.ApplyEraserStroke(id, new[] { new PixelPoint(0, 16) }, new EditBrushSettings(Size: 10, Hardness: 1, Opacity: 1, WrapEdges: true));
        Assert.True(res.Ok);
        Assert.True(res.ModifiedPixels > 0);

        byte[] flat = stack.FlattenVisible();
        // Both x=0 and wrapped opposite edge x=31 at y=16 should be erased.
        int leftIdx = (16 * 32 + 0) * 4;
        int rightIdx = (16 * 32 + 31) * 4;
        Assert.Equal(0, flat[leftIdx + 3]);
        Assert.Equal(0, flat[rightIdx + 3]);
    }

    [Fact]
    public void CloneStamp_VisibleCompositeSamplesLowerLayersIntoUpperTransparentLayer()
    {
        byte[] bottom = MakeSolidBgra(24, 24, 50, 220, 40, 255);
        var stack = EditLayerStack.Create(bottom, 24, 24, "Bottom");
        Assert.True(stack.AddEmptyLayer("Patch").Ok);
        string patchId = stack.ActiveLayerId;

        var compositeBrush = new EditBrushSettings(Size: 6, Hardness: 1, Opacity: 1, WrapEdges: true, SampleMode: CloneSampleMode.VisibleComposite);
        var res = stack.ApplyCloneStampStroke(patchId, new[] { new PixelPoint(12, 12) }, new PixelPoint(4, 4), compositeBrush);
        Assert.True(res.Ok);

        int center = (12 * 24 + 12) * 4;
        var patchLayer = stack.GetActiveLayer()!;
        Assert.Equal(220, patchLayer.BgraPixels[center + 1]);
        Assert.Equal(255, patchLayer.BgraPixels[center + 3]);
    }

    [Fact]
    public void ProjectDocumentCodec_ValidatesFormatVersionDimensionsAndLayers()
    {
        var valid = new EditableProjectDocumentDto(
            "seamless-studio-windows-project", 1, "brick.png", 16, 16, "AQID", "layer-1", 2, 1,
            new List<EditableLayerDocumentDto> { new("layer-1", "Base", 16, 16, true, false, "AQID") });

        string json = EditableProjectDocumentDto.Serialize(valid);
        var roundTripped = EditableProjectDocumentDto.ParseValidated(json);
        Assert.Equal("brick.png", roundTripped.SourceName);
        Assert.Single(roundTripped.Layers);

        var wrongFormat = valid with { Format = "other-app" };
        Assert.Throws<InvalidDataException>(() => EditableProjectDocumentDto.ParseValidated(EditableProjectDocumentDto.Serialize(wrongFormat)));

        var wrongVersion = valid with { Version = 99 };
        Assert.Throws<InvalidDataException>(() => EditableProjectDocumentDto.ParseValidated(EditableProjectDocumentDto.Serialize(wrongVersion)));

        var wrongLayerDim = valid with
        {
            Layers = new List<EditableLayerDocumentDto> { new("layer-1", "Base", 32, 16, true, false, "AQID") }
        };
        Assert.Throws<InvalidDataException>(() => EditableProjectDocumentDto.ParseValidated(EditableProjectDocumentDto.Serialize(wrongLayerDim)));

        Assert.Throws<InvalidDataException>(() => EditableProjectDocumentDto.ParseValidated("{not valid json"));
    }
}
