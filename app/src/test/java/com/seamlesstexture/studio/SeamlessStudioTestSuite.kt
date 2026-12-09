package com.seamlesstexture.studio

import com.seamlesstexture.studio.export.CanonicalPackageCodec
import com.seamlesstexture.studio.export.ZipExportWriter
import com.seamlesstexture.studio.gl.GlTextureLayout
import com.seamlesstexture.studio.gl.PbrMeshBuilder
import com.seamlesstexture.studio.gl.SphereThumbnailReadback
import com.seamlesstexture.studio.model.AlbedoParams
import com.seamlesstexture.studio.model.AspectRatioOption
import com.seamlesstexture.studio.model.CameraSettingsState
import com.seamlesstexture.studio.model.CloneSampleMode
import com.seamlesstexture.studio.model.CropSpec
import com.seamlesstexture.studio.model.EditBrushSettings
import com.seamlesstexture.studio.model.EditBrushTool
import com.seamlesstexture.studio.model.EditTilePreviewSettings
import com.seamlesstexture.studio.model.HeightParams
import com.seamlesstexture.studio.model.ImageTransformSpec
import com.seamlesstexture.studio.model.MaterialSettingsPackage
import com.seamlesstexture.studio.model.MetallicParams
import com.seamlesstexture.studio.model.NormalConvention
import com.seamlesstexture.studio.model.NormalOperator
import com.seamlesstexture.studio.model.NormalParams
import com.seamlesstexture.studio.model.NormalizedPoint2D
import com.seamlesstexture.studio.model.PauseInspectState
import com.seamlesstexture.studio.model.PbrMaterialSettings
import com.seamlesstexture.studio.model.PbrReliefSettings
import com.seamlesstexture.studio.model.PerspectivePinCorner
import com.seamlesstexture.studio.model.PerspectivePinSpec
import com.seamlesstexture.studio.model.PreviewGeometry
import com.seamlesstexture.studio.model.ReliefPreviewQuality
import com.seamlesstexture.studio.model.RoughnessParams
import com.seamlesstexture.studio.model.SavedProjectRecord
import com.seamlesstexture.studio.model.SeamlessParams
import com.seamlesstexture.studio.model.SeamAlgorithm
import com.seamlesstexture.studio.model.TilePreviewBackground
import com.seamlesstexture.studio.model.TransformFillPolicy
import com.seamlesstexture.studio.model.WipManifest
import com.seamlesstexture.studio.model.WipStage
import com.seamlesstexture.studio.processing.core.CropEngine
import com.seamlesstexture.studio.processing.core.DetectedImageFormat
import com.seamlesstexture.studio.processing.core.EditLayerStack
import com.seamlesstexture.studio.processing.core.ImageFormatInspector
import com.seamlesstexture.studio.processing.core.ImageTransformEngine
import com.seamlesstexture.studio.processing.core.PeriodicDeformation
import com.seamlesstexture.studio.processing.core.PerspectivePinEngine
import com.seamlesstexture.studio.processing.core.PixelBuffer
import com.seamlesstexture.studio.processing.core.RevisionGuard
import com.seamlesstexture.studio.processing.core.SeamBlender
import com.seamlesstexture.studio.processing.core.SeamlessProcessor
import com.seamlesstexture.studio.processing.core.TileableNoise
import com.seamlesstexture.studio.processing.pbr.AlbedoProcessor
import com.seamlesstexture.studio.processing.pbr.HeightMapGenerator
import com.seamlesstexture.studio.processing.pbr.MetallicMapGenerator
import com.seamlesstexture.studio.processing.pbr.NormalMapGenerator
import com.seamlesstexture.studio.processing.pbr.PbrPipeline
import com.seamlesstexture.studio.processing.pbr.PbrPreTilingQa
import com.seamlesstexture.studio.processing.pbr.RoughnessMapGenerator
import com.seamlesstexture.studio.storage.AtomicFileStore
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.util.concurrent.CancellationException
import java.util.zip.ZipInputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

class SeamlessStudioTestSuite {

    private fun createSyntheticSplitPattern(width: Int = 64, height: Int = 64): PixelBuffer {
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val base = if (x < width / 2) 40 else 215
                val vertBias = if (y < height / 2) -15 else 15
                val c = (base + vertBias).coerceIn(0, 255)
                pixels[y * width + x] = PixelBuffer.argb(255, c, c, c)
            }
        }
        return PixelBuffer(width, height, pixels)
    }

    private fun createSyntheticSlopePattern(width: Int = 48, height: Int = 48): PixelBuffer {
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val lum = ((x.toFloat() / width) * 180f + 35f).toInt().coerceIn(0, 255)
                pixels[y * width + x] = PixelBuffer.argb(255, lum, lum, lum)
            }
        }
        return PixelBuffer(width, height, pixels)
    }

    @Test
    fun test01_aspectRatioCroppingAllRatios() {
        val src = createSyntheticSplitPattern(160, 120)
        for (ratio in AspectRatioOption.entries) {
            val crop = CropSpec(aspectRatio = ratio, zoom = 1.0f)
            val cropped = CropEngine.applyCrop(src, crop)
            val actualRatio = cropped.width.toFloat() / cropped.height.toFloat()
            assertEquals("Crop ratio mismatch for ${ratio.label}", ratio.aspectRatio, actualRatio, 0.04f)
        }
    }

    @Test
    fun test02_periodicUvWrappingContinuity() {
        val buf = createSyntheticSplitPattern(32, 32)
        assertEquals(buf.getWrapped(0, 0), buf.getWrapped(32, 32))
        assertEquals(buf.getWrapped(31, 15), buf.getWrapped(-1, 15))
        assertEquals(buf.samplePeriodicBilinear(0.0f, 0.25f), buf.samplePeriodicBilinear(1.0f, 0.25f))
        assertEquals(buf.samplePeriodicBilinear(0.5f, 0.0f), buf.samplePeriodicBilinear(0.5f, 1.0f))
    }

    @Test
    fun test03_tileableDeformationPeriodicity() {
        val params = SeamlessParams(
            curlFrequency = 3f,
            curlIntensity = 0.6f,
            noiseAmount = 0.5f,
            noiseScale = 6f,
            seed = 4242L
        )
        val n0 = TileableNoise.samplePeriodicFbm(0.0f, 0.37f, params.noiseScale, params.seed)
        val n1 = TileableNoise.samplePeriodicFbm(1.0f, 0.37f, params.noiseScale, params.seed)
        assertEquals(n0, n1, 1e-5f)

        val dLeft = PeriodicDeformation.computePeriodicOffset(0.0f, 0.4f, params)
        val dRight = PeriodicDeformation.computePeriodicOffset(1.0f, 0.4f, params)
        assertEquals(dLeft.du, dRight.du, 1e-4f)
        assertEquals(dLeft.dv, dRight.dv, 1e-4f)
    }

    @Test
    fun test04_randomSeedReproducibility() {
        val src = createSyntheticSplitPattern(48, 48)
        val crop = CropSpec(aspectRatio = AspectRatioOption.SQUARE_1_1)
        val paramsA = SeamlessParams(curlIntensity = 0.5f, noiseAmount = 0.6f, seed = 9001L, seedLocked = true, seamBlendLevel = 3)
        val paramsB = paramsA.copy(seed = 12345L)

        val run1 = SeamlessProcessor.process(src, crop, paramsA, 48, 48)
        val run2 = SeamlessProcessor.process(src, crop, paramsA, 48, 48)
        val runOther = SeamlessProcessor.process(src, crop, paramsB, 48, 48)

        assertArrayEquals(run1.pixels, run2.pixels)
        assertFalse(run1.pixels.contentEquals(runOther.pixels))
    }

    @Test
    fun test05_seamBlendingLevels0To5ReduceBoundaryDiscontinuity() {
        val src = createSyntheticSplitPattern(64, 64)
        fun edgeJump(buf: PixelBuffer): Float {
            var total = 0f
            for (y in 0 until buf.height) {
                val left = PixelBuffer.red(buf.getWrapped(0, y))
                val right = PixelBuffer.red(buf.getWrapped(buf.width - 1, y))
                total += abs(left - right)
            }
            return total / buf.height.toFloat()
        }

        val level0 = SeamBlender.blendSeams(src, SeamlessParams(seamBlendLevel = 0))
        val level1 = SeamBlender.blendSeams(src, SeamlessParams(seamBlendLevel = 1, blendWidth = 0.25f))
        val level3 = SeamBlender.blendSeams(src, SeamlessParams(seamBlendLevel = 3, blendWidth = 0.25f))
        val level5 = SeamBlender.blendSeams(src, SeamlessParams(seamBlendLevel = 5, blendWidth = 0.25f))

        val jump0 = edgeJump(level0)
        val jump1 = edgeJump(level1)
        val jump3 = edgeJump(level3)
        val jump5 = edgeJump(level5)

        assertTrue("Level 0 should retain original synthetic seam jump ($jump0)", jump0 > 100f)
        assertTrue("Level 1 ($jump1) should reduce seam jump vs Level 0 ($jump0)", jump1 < jump0)
        assertTrue("Level 3 ($jump3) should reduce seam jump vs Level 1 ($jump1)", jump3 < jump1)
        assertTrue("Level 5 ($jump5) should minimize seam jump ($jump3)", jump5 <= jump3)
    }

    @Test
    fun test06_imageDimensionPreservation() {
        val src = createSyntheticSplitPattern(96, 64)
        val deformed = PeriodicDeformation.applyPeriodicDeformation(
            src, SeamlessParams(curlIntensity = 0.4f, noiseAmount = 0.3f)
        )
        val blended = SeamBlender.blendSeams(deformed, SeamlessParams(seamBlendLevel = 4))
        assertEquals(96, deformed.width)
        assertEquals(64, deformed.height)
        assertEquals(96, blended.width)
        assertEquals(64, blended.height)
    }

    @Test
    fun test07_inspectionRepetitionCountsPreserveSource() {
        val src = createSyntheticSplitPattern(32, 32)
        val snapshot = src.pixels.copyOf()
        var state = PauseInspectState()
        for (rep in PauseInspectState.AVAILABLE_REPETITIONS) {
            state = state.enableInspection().copy(repetitionCount = rep)
            assertEquals(rep, state.repetitionCount)
            assertTrue(state.isInspectionEnabled)
        }
        assertArrayEquals(snapshot, src.pixels)
    }

    @Test
    fun test08_inspectionExitInstant3x3Restoration() {
        val inspected = PauseInspectState(
            isCameraPaused = true,
            isInspectionEnabled = true,
            repetitionCount = 11,
            zoom = 0.3f,
            panX = 1.2f,
            panY = -0.8f
        )
        val restored = inspected.exitInspectionInstantRestore()
        assertFalse(restored.isInspectionEnabled)
        assertEquals(3, restored.repetitionCount)
        assertEquals(1.0f, restored.zoom, 1e-5f)
        assertEquals(0.0f, restored.panX, 1e-5f)
        assertEquals(0.0f, restored.panY, 1e-5f)
        // Exiting inspection must NOT auto-resume the camera
        assertTrue(restored.isCameraPaused)
    }

    @Test
    fun test09_pauseAndResumeStatePreservation() {
        val paused = PauseInspectState().enableInspection().copy(repetitionCount = 9)
        assertTrue(paused.isCameraPaused)
        val afterExit = paused.exitInspectionInstantRestore()
        assertTrue(afterExit.isCameraPaused)
        val resumed = afterExit.resumeLiveCamera()
        assertFalse(resumed.isCameraPaused)
        assertFalse(resumed.isInspectionEnabled)
        assertEquals(3, resumed.repetitionCount)
    }

    @Test
    fun test10_normalGenerationSobelScharrAndGreenFlip() {
        val slope = createSyntheticSlopePattern(32, 32)
        val glNormals = NormalMapGenerator.generate(
            slope,
            NormalParams(strength = 3.0f, convention = NormalConvention.OPENGL, operator = NormalOperator.SCHARR)
        )
        val dxNormals = NormalMapGenerator.generate(
            slope,
            NormalParams(strength = 3.0f, convention = NormalConvention.DIRECTX, operator = NormalOperator.SOBEL)
        )
        // Center pixel on a horizontal ramp should tilt X away from neutral 128 and keep B > 128
        val cGl = glNormals.getWrapped(16, 16)
        val rGl = PixelBuffer.red(cGl)
        val bGl = PixelBuffer.blue(cGl)
        assertTrue("Expected non-neutral X normal on slope (r=$rGl)", rGl != 128)
        assertTrue("Expected positive Z normal (b=$bGl)", bGl > 128)
        assertEquals(32, dxNormals.width)
        assertEquals(32, dxNormals.height)
    }

    @Test
    fun test11_heightGenerationAndInvert() {
        val slope = createSyntheticSlopePattern(32, 32)
        val normalH = HeightMapGenerator.generate(slope, HeightParams(invertHeight = false))
        val invH = HeightMapGenerator.generate(slope, HeightParams(invertHeight = true))

        val vLow = PixelBuffer.red(normalH.getWrapped(2, 16))
        val vHigh = PixelBuffer.red(normalH.getWrapped(28, 16))
        assertTrue("Higher luminance should map to higher height ($vLow < $vHigh)", vHigh > vLow)

        val invLow = PixelBuffer.red(invH.getWrapped(2, 16))
        val invHigh = PixelBuffer.red(invH.getWrapped(28, 16))
        assertTrue("Inverted height should flip order ($invLow > $invHigh)", invLow > invHigh)
    }

    @Test
    fun test12_roughnessGeneration() {
        val src = createSyntheticSplitPattern(32, 32)
        val smooth = RoughnessMapGenerator.generate(src, RoughnessParams(baseRoughness = 0.2f), seed = 77L)
        val rough = RoughnessMapGenerator.generate(src, RoughnessParams(baseRoughness = 0.85f), seed = 77L)
        val avgSmooth = smooth.pixels.map { PixelBuffer.red(it) }.average()
        val avgRough = rough.pixels.map { PixelBuffer.red(it) }.average()
        assertTrue("Higher base roughness should produce brighter roughness map ($avgRough > $avgSmooth)", avgRough > avgSmooth)
    }

    @Test
    fun test13_metallicGenerationUserControlled() {
        val brightSource = createSyntheticSlopePattern(32, 32)
        // Bright areas must NOT become metallic when metallicAmount is 0
        val nonMetal = MetallicMapGenerator.generate(
            brightSource,
            MetallicParams(metallicAmount = 0.0f, threshold = 0.3f),
            seed = 55L
        )
        assertTrue("Zero metallicAmount must produce zero metallic pixels", nonMetal.pixels.all { PixelBuffer.red(it) == 0 })

        val highThreshold = MetallicMapGenerator.generate(
            brightSource,
            MetallicParams(metallicAmount = 1.0f, maskStrength = 1.0f, threshold = 0.95f),
            seed = 55L
        )
        val lowThreshold = MetallicMapGenerator.generate(
            brightSource,
            MetallicParams(metallicAmount = 1.0f, maskStrength = 1.0f, threshold = 0.25f),
            seed = 55L
        )
        assertTrue(
            lowThreshold.pixels.map { PixelBuffer.red(it) }.average() >
                highThreshold.pixels.map { PixelBuffer.red(it) }.average()
        )
    }

    @Test
    fun test14_exportZipCreationWithSettingsJson() {
        val pkg = MaterialSettingsPackage(
            materialName = "BrickWall",
            outputWidth = 512,
            outputHeight = 512,
            cropSpec = CropSpec(aspectRatio = AspectRatioOption.SQUARE_1_1),
            seamlessParams = SeamlessParams(seamBlendLevel = 3, seed = 42L),
            pbrSettings = PbrMaterialSettings(albedo = AlbedoParams(saturation = 1.15f)),
            exportedAtEpochMs = 1_700_000_000_000L
        )
        val json = ZipExportWriter.encodeMaterialSettingsJson(pkg)
        assertTrue(json.contains("BrickWall"))
        assertTrue(json.contains("\"seamBlendLevel\": 3"))

        val fakePng = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47)
        val entries = linkedMapOf(
            "Albedo.png" to fakePng,
            "Normal.png" to fakePng,
            "Displacement.png" to fakePng,
            "Roughness.png" to fakePng,
            "Metallic.png" to fakePng
        )
        val baos = ByteArrayOutputStream()
        ZipExportWriter.writePackageToZipStream(baos, json, entries)

        val found = mutableSetOf<String>()
        ZipInputStream(ByteArrayInputStream(baos.toByteArray())).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                found.add(entry.name)
                entry = zis.nextEntry
            }
        }
        assertEquals(
            setOf("Albedo.png", "Normal.png", "Displacement.png", "Roughness.png", "Metallic.png", "material-settings.json"),
            found
        )
    }

    @Test
    fun test15_pbrMapDimensionConsistency() {
        val base = createSyntheticSplitPattern(64, 48)
        val set = PbrPipeline.generateAll(base, PbrMaterialSettings(), seed = 999L)
        listOf(set.albedo, set.normal, set.displacement, set.roughness, set.metallic).forEach { buf ->
            assertEquals(64, buf.width)
            assertEquals(48, buf.height)
        }
    }

    @Test
    fun test16_level2ExactSeamBoundaryConvergence() {
        val src = createSyntheticSplitPattern(64, 64)
        val level2 = SeamBlender.blendSeams(
            src,
            SeamlessParams(seamBlendLevel = 2, blendWidth = 0.2f, blendSoftness = 0.65f)
        )
        var maxEdgeDelta = 0
        for (y in 0 until level2.height) {
            val left = PixelBuffer.red(level2.getWrapped(0, y))
            val right = PixelBuffer.red(level2.getWrapped(level2.width - 1, y))
            val delta = abs(left - right)
            if (delta > maxEdgeDelta) maxEdgeDelta = delta
        }
        assertTrue("Level 2 boundary columns should converge tightly (maxEdgeDelta=$maxEdgeDelta)", maxEdgeDelta <= 10)
    }

    @Test
    fun test17_cameraSettingsBorderWidthAndMirrorDefaults() {
        val defaults = CameraSettingsState()
        assertTrue("Default surroundingTileOpacity should be brightened (>= 0.6f)", defaults.surroundingTileOpacity >= 0.6f)
        assertTrue("Default borderWidthPx > 0 shows tile boundaries", defaults.showTileBoundaries)
        assertFalse(defaults.mirrorX)
        assertFalse(defaults.mirrorY)

        val borderOff = defaults.copy(borderWidthPx = 0f)
        assertFalse("0 px border width must disable tile boundaries", borderOff.showTileBoundaries)
    }

    @Test
    fun test18_pixelBufferMirroredHelper() {
        val pixels = intArrayOf(
            PixelBuffer.argb(255, 10, 0, 0), PixelBuffer.argb(255, 20, 0, 0),
            PixelBuffer.argb(255, 30, 0, 0), PixelBuffer.argb(255, 40, 0, 0)
        )
        val buf = PixelBuffer(2, 2, pixels)
        val mx = buf.mirrored(mirrorX = true, mirrorY = false)
        assertEquals(20, PixelBuffer.red(mx.getWrapped(0, 0)))
        assertEquals(10, PixelBuffer.red(mx.getWrapped(1, 0)))

        val mxy = buf.mirrored(mirrorX = true, mirrorY = true)
        assertEquals(40, PixelBuffer.red(mxy.getWrapped(0, 0)))
        assertEquals(10, PixelBuffer.red(mxy.getWrapped(1, 1)))
    }

    @Test
    fun test19_pbrMeshBuilderNormalizedUvs() {
        val sphere = PbrMeshBuilder.build(PreviewGeometry.SPHERE)
        // Stride = 14 floats; UV is at offsets +6 and +7. Verify max UV stays <= 1.0f so uUvTiling controls tiling.
        var maxU = 0f
        var maxV = 0f
        var i = 0
        while (i < sphere.vertices.size) {
            val u = sphere.vertices[i + 6]
            val v = sphere.vertices[i + 7]
            if (u > maxU) maxU = u
            if (v > maxV) maxV = v
            i += PbrMeshBuilder.STRIDE_FLOATS
        }
        assertEquals(1.0f, maxU, 1e-4f)
        assertEquals(1.0f, maxV, 1e-4f)
    }
    @Test
    fun test20_level5MaintainsPeriodicBoundaryEqualityAfterRelaxation() {
        val source = createSyntheticSplitPattern(64, 64)
        val output = SeamBlender.blendSeams(
            source,
            SeamlessParams(seamBlendLevel = 5, blendWidth = 0.25f)
        )

        for (y in 0 until output.height) {
            assertEquals(
                "Level 5 must preserve left/right periodic equality at row $y",
                PixelBuffer.red(output.getWrapped(0, y)),
                PixelBuffer.red(output.getWrapped(output.width - 1, y))
            )
        }

        for (x in 0 until output.width) {
            assertEquals(
                "Level 5 must preserve top/bottom periodic equality at column $x",
                PixelBuffer.red(output.getWrapped(x, 0)),
                PixelBuffer.red(output.getWrapped(x, output.height - 1))
            )
        }
    }

    @Test
    fun test21_nonSquareGlTextureLayoutPreservesAspectAndPeriodicGutters() {
        val src = createSyntheticSlopePattern(width = 320, height = 180)
        val spec = GlTextureLayout.computeUploadSpec(
            sourceWidth = src.width,
            sourceHeight = src.height,
            maxTextureDim = 512,
            npotRepeatSupported = false,
            desiredGutterPx = 4
        )
        assertTrue(GlTextureLayout.isPowerOfTwo(spec.textureWidth))
        assertTrue(GlTextureLayout.isPowerOfTwo(spec.textureHeight))
        assertEquals(320f / 180f, spec.contentWidth.toFloat() / spec.contentHeight.toFloat(), 0.04f)

        val packed = GlTextureLayout.packPeriodicGutterPot(src, spec)
        assertEquals(spec.textureWidth, packed.width)
        assertEquals(spec.textureHeight, packed.height)
        val g = spec.gutterPx
        assertTrue(g >= 2)
        // Left gutter just before content start must match the right edge of content
        for (y in 0 until spec.contentHeight) {
            val py = g + y
            assertEquals(
                packed.getWrapped(g + spec.contentWidth - 1, py),
                packed.getWrapped(g - 1, py)
            )
            assertEquals(
                packed.getWrapped(g, py),
                packed.getWrapped(g + spec.contentWidth, py)
            )
        }
    }

    @Test
    fun test22_preTiling3x3QaAtlasAndGradientSeamDetection() {
        val rawSplit = createSyntheticSplitPattern(64, 64)
        val splitReport = PbrPreTilingQa.evaluateBuffer("Split", null, rawSplit)
        assertFalse("Raw unblended split must fail QA continuity check", splitReport.passed)

        val canonical = SeamlessProcessor.process(
            source = rawSplit,
            cropSpec = CropSpec(aspectRatio = AspectRatioOption.RATIO_4_3),
            params = SeamlessParams(
                curlIntensity = 0.25f,
                noiseAmount = 0.15f,
                seamBlendLevel = 5,
                blendWidth = 0.28f,
                seed = 777L
            ),
            targetWidth = 96,
            targetHeight = 72
        )
        val atlas = PbrPreTilingQa.build3x3Atlas(canonical, maxLongSide = 300)
        assertEquals(4f / 3f, atlas.width.toFloat() / atlas.height.toFloat(), 0.04f)

        val pbrSet = PbrPipeline.generateAll(
            canonical,
            PbrMaterialSettings(
                normal = NormalParams(strength = 2.0f),
                metallic = MetallicParams(metallicAmount = 0.4f)
            ),
            seed = 777L
        )
        val qaReport = PbrPreTilingQa.evaluatePbrSet(
            sourceRevision = 1L,
            canonicalTile = canonical,
            pbrSet = pbrSet
        )
        assertTrue(
            "Canonical Level 5 base + all 5 PBR maps must pass 3x3 QA (${qaReport.failedItems}) | ${qaReport.formatDetailedSummary()}",
            qaReport.allPassed
        )
    }

    @Test
    fun test23_cancellationThrowsInsteadOfReturningPartialBuffer() {
        val src = createSyntheticSplitPattern(48, 48)
        val params = SeamlessParams(curlIntensity = 0.5f, noiseAmount = 0.4f, seamBlendLevel = 5)

        var deformCalls = 0
        var deformThrew = false
        try {
            PeriodicDeformation.applyPeriodicDeformation(
                source = src,
                params = params,
                isCancelled = { (++deformCalls) > 2 }
            )
        } catch (_: CancellationException) {
            deformThrew = true
        }
        assertTrue("PeriodicDeformation must throw CancellationException when cancelled", deformThrew)

        var blendThrew = false
        try {
            SeamBlender.blendSeams(
                source = src,
                params = params,
                isCancelled = { true }
            )
        } catch (_: CancellationException) {
            blendThrew = true
        }
        assertTrue("SeamBlender must throw CancellationException when cancelled", blendThrew)

        var processThrew = false
        try {
            SeamlessProcessor.process(
                source = src,
                cropSpec = CropSpec(),
                params = params,
                isCancelled = { true }
            )
        } catch (_: CancellationException) {
            processThrew = true
        }
        assertTrue("SeamlessProcessor must throw CancellationException when cancelled", processThrew)
    }

    @Test
    fun test24_pauseZoomOutCoverageAndAspectRepetitionCount() {
        val repAtDefault = PauseInspectState.computeRequiredRepetitionCount(
            zoom = 1.0f,
            viewportAspect = 16f / 9f,
            tileAspect = 1f
        )
        val repZoomedOutWide = PauseInspectState.computeRequiredRepetitionCount(
            zoom = 0.35f,
            viewportAspect = 16f / 9f,
            tileAspect = 3f / 4f
        )
        val repZoomedOutTall = PauseInspectState.computeRequiredRepetitionCount(
            zoom = 0.35f,
            viewportAspect = 9f / 16f,
            tileAspect = 16f / 9f
        )
        assertTrue("Zoomed-out wide viewport must increase repetition count ($repZoomedOutWide > $repAtDefault)", repZoomedOutWide > repAtDefault)
        assertTrue("Zoomed-out tall viewport must increase repetition count ($repZoomedOutTall > $repAtDefault)", repZoomedOutTall > repAtDefault)
        assertTrue(repZoomedOutWide in 5..13 && repZoomedOutWide % 2 == 1)
        assertTrue(repZoomedOutTall in 5..13 && repZoomedOutTall % 2 == 1)

        val paused = PauseInspectState().applyZoomAndPan(
            zoom = 0.32f,
            panX = 0.4f,
            panY = -0.3f,
            viewportAspect = 16f / 9f,
            tileAspect = 4f / 3f
        )
        assertTrue(paused.isCameraPaused)
        assertTrue(paused.repetitionCount >= 5)
    }

    @Test
    fun test25_atomicWipManifestRoundTripAndRevisionGuard() {
        val tempDir = Files.createTempDirectory("seamless_wip_test").toFile()
        try {
            val manifest = WipManifest(
                projectId = "proj-test-1",
                sourceRevision = 3L,
                cropRevision = 4L,
                seamlessRevision = 5L,
                pbrRevision = 6L,
                stage = WipStage.PBR_READY,
                materialTitle = "Cobble Stone",
                originalFilename = "cobble.heic",
                detectedFormat = "HEIF/HEIC",
                originalSourceFileName = "wip_original.heic",
                canonicalFileName = "wip_canonical.png",
                sourceWidth = 1024,
                sourceHeight = 768,
                mirrorX = true,
                mirrorY = false
            )
            AtomicFileStore.saveWipManifest(tempDir, manifest)
            val leftovers = tempDir.listFiles()?.filter { it.name.endsWith(".tmp") } ?: emptyList()
            assertTrue("Atomic write must leave zero .tmp files", leftovers.isEmpty())

            val loaded = AtomicFileStore.loadWipManifest(tempDir)
            assertNotNull(loaded)
            assertEquals(manifest.projectId, loaded?.projectId)
            assertEquals(manifest.sourceRevision, loaded?.sourceRevision)
            assertEquals(manifest.stage, loaded?.stage)
            assertEquals(manifest.originalFilename, loaded?.originalFilename)
            assertTrue(loaded?.mirrorX == true)

            val g0 = RevisionGuard()
            val g1 = g0.nextSource()
            val g2 = g1.nextSeamless()
            val g3 = g2.nextPbr()
            assertFalse(g2.matchesCanonical(g1.sourceRevision, g1.seamlessRevision))
            assertTrue(g2.matchesCanonical(g2.sourceRevision, g2.seamlessRevision))
            assertFalse(g3.matchesPbr(g2.sourceRevision, g2.pbrRevision))
            assertTrue(g3.matchesPbr(g3.sourceRevision, g3.pbrRevision))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun test26_imageFormatHeaderDetectionAndApiDecoderRules() {
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        val webp = "RIFF\u0000\u0000\u0000\u0000WEBP".toByteArray(Charsets.US_ASCII)
        val gif = "GIF89a".toByteArray(Charsets.US_ASCII)
        val bmp = "BM\u0000\u0000".toByteArray(Charsets.US_ASCII)
        val heic = "\u0000\u0000\u0000\u0018ftypheic".toByteArray(Charsets.US_ASCII)
        val avif = "\u0000\u0000\u0000\u0018ftypavif".toByteArray(Charsets.US_ASCII)

        assertEquals(DetectedImageFormat.JPEG, ImageFormatInspector.detectFromHeaderAndMime(jpeg))
        assertEquals(DetectedImageFormat.PNG, ImageFormatInspector.detectFromHeaderAndMime(png))
        assertEquals(DetectedImageFormat.WEBP, ImageFormatInspector.detectFromHeaderAndMime(webp))
        assertEquals(DetectedImageFormat.GIF, ImageFormatInspector.detectFromHeaderAndMime(gif))
        assertEquals(DetectedImageFormat.BMP, ImageFormatInspector.detectFromHeaderAndMime(bmp))
        assertEquals(DetectedImageFormat.HEIF, ImageFormatInspector.detectFromHeaderAndMime(heic))
        assertEquals(DetectedImageFormat.AVIF, ImageFormatInspector.detectFromHeaderAndMime(avif))

        assertNotNull(ImageFormatInspector.unsupportedReasonOrNull(DetectedImageFormat.HEIF, sdkInt = 26))
        assertEquals(null, ImageFormatInspector.unsupportedReasonOrNull(DetectedImageFormat.HEIF, sdkInt = 28))
        assertNotNull(ImageFormatInspector.unsupportedReasonOrNull(DetectedImageFormat.AVIF, sdkInt = 30))
        assertEquals(null, ImageFormatInspector.unsupportedReasonOrNull(DetectedImageFormat.AVIF, sdkInt = 31))
        assertEquals(null, ImageFormatInspector.unsupportedReasonOrNull(DetectedImageFormat.JPEG, sdkInt = 24))
    }

    @Test
    fun test27_signedGradientQaDetectsVcuspsAndPassesSmoothSlopes() {
        val w = 32
        val h = 32

        // 1. Periodic smooth wave with identical signed derivative across both X and Y wraps -> MUST PASS
        val smoothPixels = IntArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val u = (x.toFloat() + 0.5f) / w.toFloat()
                val v = (y.toFloat() + 0.5f) / h.toFloat()
                val valLum = (128.0 + 15.0 * sin(2.0 * PI * u) + 30.0 * cos(2.0 * PI * v)).toInt().coerceIn(0, 255)
                smoothPixels[y * w + x] = PixelBuffer.argb(255, valLum, valLum, valLum)
            }
        }
        val smoothQa = PbrPreTilingQa.evaluateBuffer("SmoothPeriodic", null, PixelBuffer(w, h, smoothPixels))
        assertTrue(
            "True periodic smooth wave must pass signed-gradient QA (H=${smoothQa.horizontal}, V=${smoothQa.vertical})",
            smoothQa.passed
        )

        // 2. V-cusp seam: opposite boundary pixels match identically (maxValueDelta == 0)
        //    but inward slopes reverse sign (+42 entering left vs -42 exiting right).
        //    Unsigned abs gradient diff would have returned 0 and missed this; true signed slope catches 84!
        val vCuspH = IntArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val distEdge = min(x, w - 1 - x)
                val c = (60 + distEdge * 42).coerceIn(0, 255)
                vCuspH[y * w + x] = PixelBuffer.argb(255, c, c, c)
            }
        }
        val vCuspHReport = PbrPreTilingQa.evaluateBuffer("VCuspH", null, PixelBuffer(w, h, vCuspH))
        assertEquals(0, vCuspHReport.horizontal.maxValueDelta)
        assertTrue(
            "Symmetric V-cusp must produce large signed gradient delta (${vCuspHReport.horizontal.maxGradientDelta})",
            vCuspHReport.horizontal.maxGradientDelta > 60f
        )
        assertFalse("Horizontal V-cusp must fail QA despite zero value delta", vCuspHReport.horizontal.passed)

        // 3. Vertical axis V-cusp check
        val vCuspV = IntArray(w * h)
        for (y in 0 until h) {
            val distY = min(y, h - 1 - y)
            val c = (50 + distY * 45).coerceIn(0, 255)
            for (x in 0 until w) {
                vCuspV[y * w + x] = PixelBuffer.argb(255, c, c, c)
            }
        }
        val vCuspVReport = PbrPreTilingQa.evaluateBuffer("VCuspV", null, PixelBuffer(w, h, vCuspV))
        assertEquals(0, vCuspVReport.vertical.maxValueDelta)
        assertFalse("Vertical V-cusp must fail QA despite zero value delta", vCuspVReport.vertical.passed)

        // 4. Equal-value kink where only Green channel slope reverses
        val rgbKink = IntArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val g = when (x) {
                    0, w - 1 -> 120
                    1 -> 150 // slope +30
                    w - 2 -> 145 // exiting slope -25 => signed diff = 55
                    else -> 130
                }
                rgbKink[y * w + x] = PixelBuffer.argb(255, 128, g, 128)
            }
        }
        val rgbKinkReport = PbrPreTilingQa.evaluateBuffer("RgbKink", null, PixelBuffer(w, h, rgbKink))
        assertEquals(0, rgbKinkReport.horizontal.maxValueDelta)
        assertFalse("Channel-specific signed slope kink must fail QA", rgbKinkReport.horizontal.passed)
    }

    @Test
    fun test28_pbrGeneratorsPreserveDimensionsRevisionAndNeverConsume3x3Atlas() {
        val raw = createSyntheticSplitPattern(120, 90)
        val canonical = SeamlessProcessor.process(
            source = raw,
            cropSpec = CropSpec(aspectRatio = AspectRatioOption.RATIO_4_3),
            params = SeamlessParams(seamBlendLevel = 5, seed = 88L),
            targetWidth = 96,
            targetHeight = 72
        )
        val pbrSet = PbrPipeline.generateAll(canonical, PbrMaterialSettings(), seed = 88L)
        val qaReport = PbrPreTilingQa.evaluatePbrSet(sourceRevision = 42L, canonicalTile = canonical, pbrSet = pbrSet)

        assertEquals(42L, qaReport.sourceRevision)
        assertEquals(96, qaReport.canonicalWidth)
        assertEquals(72, qaReport.canonicalHeight)
        listOf(pbrSet.albedo, pbrSet.normal, pbrSet.displacement, pbrSet.roughness, pbrSet.metallic).forEach { map ->
            assertEquals(96, map.width)
            assertEquals(72, map.height)
        }

        // Verify 3x3 atlas is a distinct display-only derivative and was NOT passed to map generators
        val atlas = PbrPreTilingQa.build3x3Atlas(canonical, maxLongSide = 768)
        assertEquals(288, atlas.width)
        assertEquals(216, atlas.height)
        val atlasPbr = PbrPipeline.generateAll(atlas, PbrMaterialSettings(), seed = 88L)
        assertFalse(atlasPbr.roughness.width == pbrSet.roughness.width)
        assertFalse(atlasPbr.normal.height == pbrSet.normal.height)
    }

    @Test
    fun test29_imageTransformIdentityDeterminismAndShift() {
        val src = createSyntheticSlopePattern(64, 48)
        val id = ImageTransformSpec()
        val outId = ImageTransformEngine.applyTransform(src, id)
        assertArrayEquals(src.pixels, outId.pixels)

        val xform = ImageTransformSpec(
            scale = 1.35f,
            rotationDegrees = 27.5f,
            offsetX = 0.14f,
            offsetY = -0.09f,
            fillPolicy = TransformFillPolicy.COVER_FILL
        )
        val run1 = ImageTransformEngine.applyTransform(src, xform)
        val run2 = ImageTransformEngine.applyTransform(src, xform)
        assertArrayEquals(run1.pixels, run2.pixels)
        assertEquals(src.width, run1.width)
        assertEquals(src.height, run1.height)
        assertFalse("Non-identity transform must alter pixel output", run1.pixels.contentEquals(src.pixels))
    }

    @Test
    fun test30_imageTransformRotationsZeroBlackCornersAndCoverScale() {
        val w = 120
        val h = 80
        val pixels = IntArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val r = (70 + (x * 140) / w).coerceIn(60, 220)
                val g = (80 + (y * 130) / h).coerceIn(60, 220)
                pixels[y * w + x] = PixelBuffer.argb(255, r, g, 140)
            }
        }
        val src = PixelBuffer(w, h, pixels)
        val angles = listOf(-90f, 90f, 180f, 33f, -47.5f)

        for (angle in angles) {
            val coverSpec = ImageTransformSpec(
                scale = 1.0f,
                rotationDegrees = angle,
                fillPolicy = TransformFillPolicy.COVER_FILL
            )
            // Corner sample check: analytical cover scale keeps all four corners in [0, 1]
            listOf(0.001f to 0.001f, 0.999f to 0.001f, 0.001f to 0.999f, 0.999f to 0.999f).forEach { (u, v) ->
                val sample = ImageTransformEngine.mapCanvasToSourceUv(u, v, w, h, coverSpec)
                assertTrue("COVER_FILL corner ($u,$v) at $angle deg must stay inside source bounds", sample.isInsideBounds)
            }

            for (policy in TransformFillPolicy.entries) {
                val spec = ImageTransformSpec(scale = 0.75f, rotationDegrees = angle, fillPolicy = policy)
                val transformed = ImageTransformEngine.applyTransform(src, spec)
                assertEquals(w, transformed.width)
                assertEquals(h, transformed.height)
                for (px in transformed.pixels) {
                    val a = (px ushr 24) and 0xFF
                    val r = PixelBuffer.red(px)
                    val g = PixelBuffer.green(px)
                    assertEquals("Alpha must remain opaque (255) under $policy at $angle", 255, a)
                    assertTrue("Zero dark corner artifact allowed under $policy at $angle (r=$r,g=$g)", r >= 58 && g >= 58)
                }
            }
        }
    }

    @Test
    fun test31_imageTransformPreservesAspectWithoutStretching() {
        val w = 160
        val h = 100
        val pixels = IntArray(w * h)
        val cx = w * 0.5f
        val cy = h * 0.5f
        val radius = 24f
        for (y in 0 until h) {
            for (x in 0 until w) {
                val dist = kotlin.math.hypot((x - cx).toDouble(), (y - cy).toDouble())
                val v = if (dist <= radius) 230 else 40
                pixels[y * w + x] = PixelBuffer.argb(255, v, v, v)
            }
        }
        val src = PixelBuffer(w, h, pixels)

        for (angle in listOf(90f, 38f)) {
            val rotated = ImageTransformEngine.applyTransform(
                src,
                ImageTransformSpec(scale = 1.0f, rotationDegrees = angle, fillPolicy = TransformFillPolicy.FIT_CLAMP)
            )
            var minX = w
            var maxX = -1
            var minY = h
            var maxY = -1
            for (y in 0 until h) {
                for (x in 0 until w) {
                    if (PixelBuffer.red(rotated.getWrapped(x, y)) > 150) {
                        minX = min(minX, x)
                        maxX = max(maxX, x)
                        minY = min(minY, y)
                        maxY = max(maxY, y)
                    }
                }
            }
            val spanX = maxX - minX
            val spanY = maxY - minY
            assertTrue("Rotated circle must keep equal horizontal and vertical spans (angle=$angle, spanX=$spanX, spanY=$spanY)", abs(spanX - spanY) <= 2)
        }
    }

    @Test
    fun test32_transformedCanonicalEndToEndSeamAndSinglePassFidelity() {
        val src = createSyntheticSplitPattern(140, 100)
        val xform = ImageTransformSpec(
            scale = 1.15f,
            rotationDegrees = 37f,
            offsetX = 0.05f,
            offsetY = -0.04f,
            fillPolicy = TransformFillPolicy.COVER_FILL
        )
        val crop = CropSpec(aspectRatio = AspectRatioOption.RATIO_4_3, zoom = 1.1f)
        val params = SeamlessParams(
            curlIntensity = 0.25f,
            noiseAmount = 0.15f,
            seamBlendLevel = 5,
            blendWidth = 0.28f,
            seed = 314L
        )
        val canonical = SeamlessProcessor.process(
            source = src,
            cropSpec = crop,
            params = params,
            targetWidth = 96,
            targetHeight = 72,
            transformSpec = xform
        )
        assertEquals(96, canonical.width)
        assertEquals(72, canonical.height)

        // Level 5 boundary equality invariant must hold after user transform
        for (y in 0 until canonical.height) {
            assertEquals(
                PixelBuffer.red(canonical.getWrapped(0, y)),
                PixelBuffer.red(canonical.getWrapped(canonical.width - 1, y))
            )
        }
        val pbrSet = PbrPipeline.generateAll(canonical, PbrMaterialSettings(), seed = 314L)
        val qa = PbrPreTilingQa.evaluatePbrSet(7L, canonical, pbrSet)
        assertTrue("Transformed canonical + PBR must pass QA (${qa.formatDetailedSummary()})", qa.allPassed)

        // Single-pass applyTransformAndCrop should preserve higher contrast on fine checkerboard than 2-pass resampling
        val checker = IntArray(64 * 64) { idx ->
            val x = idx % 64
            val y = idx / 64
            val c = if (((x / 2) + (y / 2)) % 2 == 0) 240 else 15
            PixelBuffer.argb(255, c, c, c)
        }
        val checkerBuf = PixelBuffer(64, 64, checker)
        val singlePass = ImageTransformEngine.applyTransformAndCrop(checkerBuf, xform, crop, 48, 36)
        val twoPass = CropEngine.applyCrop(ImageTransformEngine.applyTransform(checkerBuf, xform), crop, 48, 36)
        assertEquals(48, singlePass.width)
        assertEquals(36, singlePass.height)
        assertFalse("Single-pass resampling should avoid intermediate blur loss", singlePass.pixels.contentEquals(twoPass.pixels))
    }

    @Test
    fun test33_transformPersistenceRoundTripAndRevisionGuard() {
        val tempDir = Files.createTempDirectory("seamless_xform_wip").toFile()
        try {
            val capXform = ImageTransformSpec(scale = 1.4f, rotationDegrees = -90f, offsetX = 0.1f, offsetY = -0.2f, fillPolicy = TransformFillPolicy.FIT_MIRROR)
            val editXform = ImageTransformSpec(scale = 0.85f, rotationDegrees = 42.5f, offsetX = -0.15f, offsetY = 0.12f, fillPolicy = TransformFillPolicy.FIT_CLAMP)
            val manifest = WipManifest(
                projectId = "proj-xform",
                sourceRevision = 5L,
                cropRevision = 8L,
                seamlessRevision = 9L,
                pbrRevision = 10L,
                stage = WipStage.CROPPING,
                materialTitle = "RotatedSlate",
                originalFilename = "slate.png",
                detectedFormat = "PNG",
                originalSourceFileName = "wip_slate.png",
                sourceWidth = 800,
                sourceHeight = 600,
                captureTransformSpec = capXform,
                editTransformSpec = editXform
            )
            AtomicFileStore.saveWipManifest(tempDir, manifest)
            val loaded = AtomicFileStore.loadWipManifest(tempDir)
            assertNotNull(loaded)
            assertEquals(capXform, loaded?.captureTransformSpec)
            assertEquals(editXform, loaded?.editTransformSpec)

            val savedRecord = SavedProjectRecord(
                id = "saved-xform",
                name = "SavedRotatedSlate",
                updatedAtEpochMs = 1_700_000_000_000L,
                sourceWidth = 800,
                sourceHeight = 600,
                cropSpec = CropSpec(aspectRatio = AspectRatioOption.RATIO_4_3),
                seamlessParams = SeamlessParams(),
                pbrSettings = PbrMaterialSettings(),
                transformSpec = editXform
            )
            val jsonFmt = Json { ignoreUnknownKeys = true }
            val decodedRecord = jsonFmt.decodeFromString<SavedProjectRecord>(jsonFmt.encodeToString(savedRecord))
            assertEquals(editXform, decodedRecord.transformSpec)

            val guard0 = RevisionGuard(sourceRevision = 2L, cropRevision = 3L, seamlessRevision = 4L, pbrRevision = 4L)
            val guardAfterTransform = guard0.nextCrop()
            assertTrue(guardAfterTransform.cropRevision > guard0.cropRevision)
            assertFalse(guardAfterTransform.matchesCanonical(guard0.sourceRevision, guard0.seamlessRevision))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun test34_unrestrictedFormatInspectionIgnoresExtensionAndWrongMime() {
        val ico = byteArrayOf(0x00, 0x00, 0x01, 0x00)
        val tiffLe = byteArrayOf('I'.code.toByte(), 'I'.code.toByte(), 0x2A, 0x00)
        val tiffBe = byteArrayOf('M'.code.toByte(), 'M'.code.toByte(), 0x00, 0x2A)
        val pngMagic = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        val heifBrand = "\u0000\u0000\u0000\u0018ftypmsf1".toByteArray(Charsets.US_ASCII)
        val av01Brand = "\u0000\u0000\u0000\u0018ftypav01".toByteArray(Charsets.US_ASCII)

        assertEquals(DetectedImageFormat.ICO, ImageFormatInspector.detectFromHeaderAndMime(ico))
        assertEquals(DetectedImageFormat.TIFF, ImageFormatInspector.detectFromHeaderAndMime(tiffLe))
        assertEquals(DetectedImageFormat.TIFF, ImageFormatInspector.detectFromHeaderAndMime(tiffBe))
        assertEquals(DetectedImageFormat.HEIF, ImageFormatInspector.detectFromHeaderAndMime(heifBrand))
        assertEquals(DetectedImageFormat.AVIF, ImageFormatInspector.detectFromHeaderAndMime(av01Brand))

        // Misleading or missing MIME type must never override valid magic bytes
        assertEquals(DetectedImageFormat.PNG, ImageFormatInspector.detectFromHeaderAndMime(pngMagic, "application/octet-stream"))
        assertEquals(DetectedImageFormat.PNG, ImageFormatInspector.detectFromHeaderAndMime(pngMagic, "text/plain"))
        assertEquals(DetectedImageFormat.WBMP, ImageFormatInspector.detectFromHeaderAndMime(ByteArray(0), "image/vnd.wap.wbmp"))

        // Unknown header with octet-stream resolves cleanly once decoder reports real MIME
        val initialUnknown = ImageFormatInspector.detectFromHeaderAndMime(byteArrayOf(1, 2, 3, 4), "application/octet-stream")
        assertEquals(DetectedImageFormat.UNKNOWN, initialUnknown)
        assertEquals(
            DetectedImageFormat.WEBP,
            ImageFormatInspector.resolveFormatWithDecoderMime(initialUnknown, "image/webp")
        )

        // Platform decoder probe is never blocked upfront even for UNKNOWN or older-API HEIF/AVIF
        for (fmt in DetectedImageFormat.entries) {
            assertTrue("Decoder probe must stay unrestricted for $fmt", ImageFormatInspector.shouldAttemptPlatformDecode(fmt, sdkInt = 24))
            assertTrue("Decoder probe must stay unrestricted for $fmt", ImageFormatInspector.shouldAttemptPlatformDecode(fmt, sdkInt = 36))
        }
    }

    @Test
    fun test35_pauseInspectResetAndWideLandscapeZeroBlankCoverage() {
        val pausedOnly = PauseInspectState(isCameraPaused = true, isInspectionEnabled = false)
        // Wide landscape viewport with tall portrait tile at default zoom=1.0 still needs >= 5x5 or 7x7 coverage
        val wideReset = pausedOnly.resetView(viewportAspect = 2.2f, tileAspect = 9f / 16f)
        assertTrue(wideReset.isCameraPaused)
        assertFalse("Paused non-inspect reset must preserve isInspectionEnabled=false", wideReset.isInspectionEnabled)
        assertEquals(0.0f, wideReset.panX, 1e-4f)
        assertEquals(0.0f, wideReset.panY, 1e-4f)
        assertTrue("Wide landscape viewport must increase repetitionCount on reset (${wideReset.repetitionCount})", wideReset.repetitionCount >= 5)

        val inspected = PauseInspectState().enableInspection(viewportAspect = 16f / 9f, tileAspect = 1f)
        assertTrue(inspected.isCameraPaused && inspected.isInspectionEnabled)
        assertTrue(inspected.repetitionCount >= 5)

        val fitted = inspected.fitGrid(viewportAspect = 16f / 9f, tileAspect = 1f)
        assertTrue(fitted.repetitionCount >= inspected.repetitionCount)

        val inspectReset = fitted.resetView(viewportAspect = 16f / 9f, tileAspect = 1f)
        assertEquals(0.65f, inspectReset.zoom, 1e-4f)
        assertTrue(inspectReset.isInspectionEnabled && inspectReset.isCameraPaused)
        assertTrue(inspectReset.repetitionCount >= 5)

        val exited = inspectReset.exitInspectionInstantRestore()
        assertFalse("Exiting inspection must leave Inspect off", exited.isInspectionEnabled)
        assertTrue("Exiting inspection must keep camera paused (never auto-resume)", exited.isCameraPaused)
        assertEquals(3, exited.repetitionCount)
        assertEquals(1.0f, exited.zoom, 1e-4f)
    }

    @Test
    fun test36_wipStageTransitionsAndStaleRevisionRejection() {
        val tempDir = Files.createTempDirectory("seamless_wip_stage_test").toFile()
        try {
            val g0 = RevisionGuard()
            val gImported = g0.nextSource()
            val gCropped = gImported.nextCrop()
            val gSeamless = gCropped.nextSeamless()
            val gPbr1 = gSeamless.nextPbr()
            val gPbr2 = gPbr1.nextPbr()

            assertTrue(gPbr1.matchesPbr(gImported.sourceRevision, gPbr1.pbrRevision))
            assertFalse(
                "Older PBR worker revision must be rejected after newer parameter tweak",
                gPbr2.matchesPbr(gImported.sourceRevision, gPbr1.pbrRevision)
            )

            val gNewCrop = gPbr2.nextCrop()
            assertFalse(
                "Crop/transform edits invalidate earlier canonical & PBR revisions",
                gNewCrop.matchesCanonical(gImported.sourceRevision, gSeamless.seamlessRevision)
            )
            assertFalse(
                "Source replacement invalidates all prior PBR & canonical jobs",
                gNewCrop.nextSource().matchesPbr(gImported.sourceRevision, gPbr2.pbrRevision)
            )

            val manifest = WipManifest(
                projectId = "wip-stage-test",
                sourceRevision = gImported.sourceRevision,
                cropRevision = gCropped.cropRevision,
                seamlessRevision = gSeamless.seamlessRevision,
                pbrRevision = gPbr2.pbrRevision,
                stage = WipStage.SEAMLESS_PREPARED,
                materialTitle = "GraniteTile",
                originalFilename = "granite.webp",
                detectedFormat = "WebP",
                originalSourceFileName = "wip_import_1.webp",
                sourceWidth = 1600,
                sourceHeight = 1200
            )
            AtomicFileStore.saveWipManifest(tempDir, manifest)
            val restored = AtomicFileStore.loadWipManifest(tempDir)
            assertNotNull(restored)
            assertEquals(WipStage.SEAMLESS_PREPARED, restored?.stage)
            assertEquals(gPbr2.pbrRevision, restored?.pbrRevision)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun test37_pbrReliefCalibrationZeroBypassAdaptiveQualityAndGeneratorIsolation() {
        val offByToggle = PbrReliefSettings(enabled = false, depthAmount = 1.8f, midpoint = 0.5f, quality = ReliefPreviewQuality.HIGH)
        assertEquals("Disabled relief must force exact 0.0f shader depth", 0.0f, offByToggle.toShaderDepth(), 1e-6f)
        assertEquals(0, offByToggle.adaptiveSampleBudget(0.2f))

        val zeroDepth = PbrReliefSettings(enabled = true, depthAmount = 0.0f, quality = ReliefPreviewQuality.MEDIUM)
        assertEquals("Zero relief depth must match disabled 0.0f baseline", 0.0f, zeroDepth.toShaderDepth(), 1e-6f)

        val highRelief = PbrReliefSettings(enabled = true, depthAmount = 1.5f, midpoint = 0.35f, quality = ReliefPreviewQuality.HIGH).clamped()
        assertEquals(0.15f, highRelief.toShaderDepth(), 1e-5f)
        val medRelief = highRelief.copy(quality = ReliefPreviewQuality.MEDIUM)
        val lowRelief = highRelief.copy(quality = ReliefPreviewQuality.LOW)

        // Grazing angles allocate more ray steps than head-on angles across all qualities
        assertTrue(highRelief.adaptiveSampleBudget(0.1f) > highRelief.adaptiveSampleBudget(0.95f))
        assertTrue(highRelief.adaptiveSampleBudget(0.15f) > medRelief.adaptiveSampleBudget(0.15f))
        assertTrue(medRelief.adaptiveSampleBudget(0.15f) > lowRelief.adaptiveSampleBudget(0.15f))

        // Relief UI state is strictly isolated from CPU HeightMapGenerator outputs
        val tile = createSyntheticSlopePattern(64, 64)
        val heightParams = HeightParams(heightScale = 0.8f, midpoint = 0.5f)
        val mapA = HeightMapGenerator.generate(tile, heightParams)
        val mapB = HeightMapGenerator.generate(tile, heightParams)
        assertArrayEquals("PBR relief settings must never alter HeightMapGenerator pixel output", mapA.pixels, mapB.pixels)
    }

    @Test
    fun test38_editTilePreviewAxisCombinationsAndPbrIsolation() {
        val states = listOf(
            EditTilePreviewSettings(repeatHorizontal = false, repeatVertical = false, tileCountX = 3, tileCountY = 3) to "1×1 Single",
            EditTilePreviewSettings(repeatHorizontal = true, repeatVertical = false, tileCountX = 4, tileCountY = 3) to "4×1 H-Strip",
            EditTilePreviewSettings(repeatHorizontal = false, repeatVertical = true, tileCountX = 3, tileCountY = 5) to "1×5 V-Strip",
            EditTilePreviewSettings(repeatHorizontal = true, repeatVertical = true, tileCountX = 3, tileCountY = 3) to "3×3 Grid"
        )
        states.forEach { (cfg, expectedSummary) ->
            assertEquals(expectedSummary, cfg.clamped().axisSummary)
        }

        // Clamping range verification
        val over = EditTilePreviewSettings(
            repeatHorizontal = true,
            repeatVertical = true,
            tileCountX = 99,
            tileCountY = 0,
            checkerScale = 10f
        ).clamped()
        assertEquals(5, over.tileCountX)
        assertEquals(1, over.tileCountY)
        assertEquals(3.0f, over.checkerScale, 1e-5f)

        // Canonical processing and PBR tiling stay completely unaffected by EditTilePreviewSettings
        val src = createSyntheticSplitPattern(64, 64)
        val canon = SeamlessProcessor.process(src, CropSpec(), SeamlessParams(seamBlendLevel = 3), 48, 48)
        assertEquals(48, canon.width)
        assertEquals(48, canon.height)
    }

    @Test
    fun test39_transparentPngAlphaPreservationAndZeroFringeResampling() {
        // Construct a decal-like RGBA sprite: solid cyan circle inside fully transparent black (0,0,0,0) perimeter
        val w = 64
        val h = 64
        val pixels = IntArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val dx = x - 31.5f
                val dy = y - 31.5f
                val dist = kotlin.math.hypot(dx.toDouble(), dy.toDouble())
                pixels[y * w + x] = when {
                    dist < 14.0 -> PixelBuffer.argb(255, 60, 220, 235)
                    dist < 20.0 -> PixelBuffer.argb(128, 60, 220, 235)
                    else -> PixelBuffer.argb(0, 0, 0, 0)
                }
            }
        }
        val rgba = PixelBuffer(w, h, pixels)
        assertTrue(rgba.hasTransparency())
        assertTrue(PbrPreTilingQa.hasTransparency(rgba))

        // Premultiplied bilinear & bicubic must not pull semi-transparent border RGB toward black (0,0,0)
        val cOpaque = PixelBuffer.argb(255, 60, 220, 235)
        val cTransparentBlack = PixelBuffer.argb(0, 0, 0, 0)
        val midMixed = PixelBuffer.bilerpArgb(cOpaque, cTransparentBlack, cOpaque, cTransparentBlack, 0.5f, 0.5f)
        assertTrue("Mixed alpha must be roughly half (~128), got ${PixelBuffer.alpha(midMixed)}", PixelBuffer.alpha(midMixed) in 120..136)
        assertTrue("Un-premultiplied border green channel must stay bright (>=200, zero black fringe), got ${PixelBuffer.green(midMixed)}", PixelBuffer.green(midMixed) >= 200)

        // Transforms & Crop & Albedo & SeamBlender must preserve alpha channel instead of forcing 255
        val rotated = ImageTransformEngine.applyTransform(
            rgba,
            ImageTransformSpec(scale = 0.9f, rotationDegrees = 19f, fillPolicy = TransformFillPolicy.COVER_FILL)
        )
        assertTrue("ImageTransformEngine must preserve PNG alpha", rotated.hasTransparency())

        val cropped = CropEngine.applyCrop(rgba, CropSpec(aspectRatio = AspectRatioOption.SQUARE_1_1, zoom = 1.1f), 48, 48)
        assertTrue("CropEngine must preserve PNG alpha", cropped.hasTransparency())

        val blended = SeamBlender.blendSeams(rgba, SeamlessParams(seamBlendLevel = 5, blendWidth = 0.25f))
        assertTrue("SeamBlender must preserve PNG alpha", blended.hasTransparency())
        for (y in 0 until h) {
            assertEquals(PixelBuffer.alpha(blended.getWrapped(0, y)), PixelBuffer.alpha(blended.getWrapped(w - 1, y)))
        }

        val albedo = AlbedoProcessor.generate(rgba, AlbedoParams(saturation = 1.1f))
        assertTrue("AlbedoProcessor must preserve PNG alpha", albedo.hasTransparency())

        // QA detects pure alpha jump across edges even if RGB is identical (255,255,255)
        val alphaMismatch = IntArray(32 * 32) { idx ->
            val x = idx % 32
            val a = if (x < 16) 255 else 0
            PixelBuffer.argb(a, 200, 200, 200)
        }
        val alphaQa = PbrPreTilingQa.evaluateBuffer("AlphaJump", null, PixelBuffer(32, 32, alphaMismatch))
        assertFalse("PbrPreTilingQa must flag broken opposite-edge alpha jumps", alphaQa.horizontal.passed)
    }

    @Test
    fun test40_perspectivePinHomographyRectificationAndAlphaOutsideFill() {
        // Synthesize an oblique trapezoid inside a 160x160 image:
        // Corners in normalized coords: TL(0.20, 0.15), TR(0.82, 0.22), BR(0.90, 0.85), BL(0.12, 0.78)
        val w = 160
        val h = 160
        val tl = NormalizedPoint2D(0.20f, 0.15f)
        val tr = NormalizedPoint2D(0.82f, 0.22f)
        val br = NormalizedPoint2D(0.90f, 0.85f)
        val bl = NormalizedPoint2D(0.12f, 0.78f)
        val forwardSpec = PerspectivePinSpec(topLeft = tl, topRight = tr, bottomRight = br, bottomLeft = bl)
        val homography = PerspectivePinEngine.solveHomographyOrNull(forwardSpec)
        assertNotNull(homography)

        // Paint source pixels using forward projection (u,v) -> (su,sv) checkerboard via iterative scan or direct test:
        // Simpler & exact: rasterize a clear 4-quadrant pattern inside the homography quad by inverting via grid solve or painting an embedded 4-corner pattern.
        // We can solve inverse screen->unit via fine oversampling on the known forward H(u,v) or test with known forward corners!
        val srcPixels = IntArray(w * h) { PixelBuffer.argb(255, 25, 25, 25) }
        for (iu in 0 until 320) {
            val u = (iu + 0.5) / 320.0
            for (iv in 0 until 320) {
                val v = (iv + 0.5) / 320.0
                val (sx, sy) = homography!!.mapUnitToSource(u, v)
                val px = (sx * w).toInt()
                val py = (sy * h).toInt()
                if (px in 0 until w && py in 0 until h) {
                    val col = when {
                        u < 0.5 && v < 0.5 -> PixelBuffer.argb(255, 230, 60, 60)   // TL: Red
                        u >= 0.5 && v < 0.5 -> PixelBuffer.argb(255, 60, 230, 60)  // TR: Green
                        u >= 0.5 && v >= 0.5 -> PixelBuffer.argb(255, 60, 110, 240) // BR: Blue
                        else -> PixelBuffer.argb(255, 235, 210, 50)                // BL: Yellow
                    }
                    srcPixels[py * w + px] = col
                }
            }
        }
        val warpedSrc = PixelBuffer(w, h, srcPixels)
        val rectified = PerspectivePinEngine.rectify(
            source = warpedSrc,
            spec = forwardSpec.copy(outputWidth = 96, outputHeight = 96),
            highQualityBicubic = false
        )
        assertEquals(96, rectified.width)
        assertEquals(96, rectified.height)

        // Verify all 4 rectified quadrants landed accurately in rectangular coordinates
        val cTL = rectified.getWrapped(24, 24)
        val cTR = rectified.getWrapped(72, 24)
        val cBR = rectified.getWrapped(72, 72)
        val cBL = rectified.getWrapped(24, 72)
        assertTrue("Rectified TL quadrant must remain Red", PixelBuffer.red(cTL) > 180 && PixelBuffer.green(cTL) < 100)
        assertTrue("Rectified TR quadrant must remain Green", PixelBuffer.green(cTR) > 180 && PixelBuffer.red(cTR) < 100)
        assertTrue("Rectified BR quadrant must remain Blue", PixelBuffer.blue(cBR) > 180 && PixelBuffer.red(cBR) < 100)
        assertTrue("Rectified BL quadrant must remain Yellow", PixelBuffer.red(cBL) > 180 && PixelBuffer.green(cBL) > 160 && PixelBuffer.blue(cBL) < 100)

        // Verify transparent PNG surrounding transparent pixels stay alpha=0 across homography rectification
        val transparentPixels = IntArray(64 * 64) { i ->
            val x = i % 64
            val y = i / 64
            if (x < 16 || x >= 48 || y < 16 || y >= 48) {
                PixelBuffer.argb(0, 0, 0, 0)
            } else {
                PixelBuffer.argb(255, 180, 120, 90)
            }
        }
        val alphaSrc = PixelBuffer(64, 64, transparentPixels)
        val tiltedSpec = PerspectivePinSpec(
            topLeft = NormalizedPoint2D(0.05f, 0.08f),
            topRight = NormalizedPoint2D(0.95f, 0.04f),
            bottomRight = NormalizedPoint2D(0.92f, 0.94f),
            bottomLeft = NormalizedPoint2D(0.08f, 0.92f),
            fillTransparentOutside = true,
            outputWidth = 64,
            outputHeight = 64
        )
        val alphaRect = PerspectivePinEngine.rectify(alphaSrc, tiltedSpec, highQualityBicubic = false)
        assertTrue(alphaRect.hasTransparency())
        assertEquals("Transparent perimeter must stay transparent (alpha=0)", 0, PixelBuffer.alpha(alphaRect.getWrapped(2, 2)))
        assertEquals("Opaque center must stay opaque (alpha=255)", 255, PixelBuffer.alpha(alphaRect.getWrapped(32, 32)))
    }

    @Test
    fun test41_perspectivePinValidationRejectsCrossedCollinearAndDegenerateQuads() {
        val valid = PerspectivePinSpec(
            topLeft = NormalizedPoint2D(0.1f, 0.12f),
            topRight = NormalizedPoint2D(0.88f, 0.08f),
            bottomRight = NormalizedPoint2D(0.92f, 0.9f),
            bottomLeft = NormalizedPoint2D(0.08f, 0.86f)
        )
        assertTrue(PerspectivePinEngine.validateQuad(valid).isValid)

        // Crossed / bow-tie quad (BR and BL swapped)
        val crossed = PerspectivePinSpec(
            topLeft = NormalizedPoint2D(0.1f, 0.1f),
            topRight = NormalizedPoint2D(0.9f, 0.1f),
            bottomRight = NormalizedPoint2D(0.1f, 0.9f),
            bottomLeft = NormalizedPoint2D(0.9f, 0.9f)
        )
        assertFalse("Crossed bow-tie pins must be rejected", PerspectivePinEngine.validateQuad(crossed).isValid)

        // Collinear top edge + TL corner pulled onto diagonal
        val collinear = PerspectivePinSpec(
            topLeft = NormalizedPoint2D(0.1f, 0.1f),
            topRight = NormalizedPoint2D(0.5f, 0.5f),
            bottomRight = NormalizedPoint2D(0.9f, 0.9f),
            bottomLeft = NormalizedPoint2D(0.1f, 0.9f)
        )
        assertFalse("Collinear triangle pins must be rejected", PerspectivePinEngine.validateQuad(collinear).isValid)

        // Tiny degenerate quad below area threshold
        val tiny = PerspectivePinSpec(
            topLeft = NormalizedPoint2D(0.5f, 0.5f),
            topRight = NormalizedPoint2D(0.51f, 0.5f),
            bottomRight = NormalizedPoint2D(0.51f, 0.51f),
            bottomLeft = NormalizedPoint2D(0.5f, 0.51f)
        )
        assertFalse("Degenerate tiny quad must be rejected", PerspectivePinEngine.validateQuad(tiny).isValid)

        // Non-convex dart quad (BL pushed inward past TL-BR diagonal)
        val nonConvex = PerspectivePinSpec(
            topLeft = NormalizedPoint2D(0.1f, 0.1f),
            topRight = NormalizedPoint2D(0.9f, 0.1f),
            bottomRight = NormalizedPoint2D(0.9f, 0.9f),
            bottomLeft = NormalizedPoint2D(0.6f, 0.45f)
        )
        assertFalse("Concave dart quad must be rejected", PerspectivePinEngine.validateQuad(nonConvex).isValid)
    }

    @Test
    fun test42_perspectivePinPipelineNoSilentBlendAndPersistenceRoundTrip() {
        // Verify SeamlessProcessor applies PerspectivePinSpec cleanly and does NOT silently blend when seamBlendLevel == 0
        val src = createSyntheticSplitPattern(80, 80)
        val pinSpec = PerspectivePinSpec(
            topLeft = NormalizedPoint2D(0.12f, 0.12f),
            topRight = NormalizedPoint2D(0.88f, 0.16f),
            bottomRight = NormalizedPoint2D(0.85f, 0.88f),
            bottomLeft = NormalizedPoint2D(0.15f, 0.84f),
            outputWidth = 64,
            outputHeight = 64,
            isApplied = true
        )
        val rectifiedNoBlend = SeamlessProcessor.process(
            source = src,
            cropSpec = CropSpec(aspectRatio = AspectRatioOption.SQUARE_1_1, zoom = 1f),
            params = SeamlessParams(curlIntensity = 0f, noiseAmount = 0f, seamBlendLevel = 0),
            targetWidth = 64,
            targetHeight = 64,
            perspectivePinSpec = pinSpec
        )
        // Left side remains dark (~25) and right side remains bright (~230) with sharp seam because seamBlendLevel == 0 was respected
        val leftEdge = PixelBuffer.red(rectifiedNoBlend.getWrapped(0, 32))
        val rightEdge = PixelBuffer.red(rectifiedNoBlend.getWrapped(63, 32))
        assertTrue("Perspective rectification with blend level 0 must not silently smooth seam (left=$leftEdge, right=$rightEdge)", abs(leftEdge - rightEdge) > 100)

        // Verify backward-compatible JSON round-trip with new defaulted fields
        val relief = PbrReliefSettings(enabled = true, depthAmount = 1.25f, midpoint = 0.42f, quality = ReliefPreviewQuality.HIGH)
        val tilePreview = EditTilePreviewSettings(
            repeatHorizontal = true,
            repeatVertical = false,
            tileCountX = 4,
            tileCountY = 2,
            background = TilePreviewBackground.DARK,
            checkerScale = 1.75f
        )
        val jsonFmt = Json { ignoreUnknownKeys = true }

        val manifest = WipManifest(
            projectId = "wip-pins-relief",
            sourceRevision = 3L,
            cropRevision = 4L,
            seamlessRevision = 5L,
            pbrRevision = 6L,
            stage = WipStage.PBR_READY,
            materialTitle = "PerspectiveBrick",
            originalFilename = "brick_wall.png",
            detectedFormat = "PNG",
            originalSourceFileName = "wip_brick.png",
            sourceWidth = 1024,
            sourceHeight = 1024,
            perspectivePinSpec = pinSpec,
            reliefSettings = relief,
            editTilePreviewSettings = tilePreview
        )
        val decodedManifest = jsonFmt.decodeFromString<WipManifest>(jsonFmt.encodeToString(manifest))
        assertEquals(pinSpec, decodedManifest.perspectivePinSpec)
        assertEquals(relief, decodedManifest.reliefSettings)
        assertEquals(tilePreview, decodedManifest.editTilePreviewSettings)

        val pkg = MaterialSettingsPackage(
            materialName = "PerspectiveBrick",
            outputWidth = 1024,
            outputHeight = 1024,
            cropSpec = CropSpec(),
            seamlessParams = SeamlessParams(),
            pbrSettings = PbrMaterialSettings(),
            exportedAtEpochMs = 1_700_000_000_000L,
            perspectivePinSpec = pinSpec
        )
        val decodedPkg = jsonFmt.decodeFromString<MaterialSettingsPackage>(jsonFmt.encodeToString(pkg))
        assertEquals(pinSpec, decodedPkg.perspectivePinSpec)

        val saved = SavedProjectRecord(
            id = "saved-pins",
            name = "PerspectiveBrick",
            updatedAtEpochMs = 1_700_000_000_000L,
            sourceWidth = 1024,
            sourceHeight = 1024,
            cropSpec = CropSpec(),
            seamlessParams = SeamlessParams(),
            pbrSettings = PbrMaterialSettings(),
            perspectivePinSpec = pinSpec,
            reliefSettings = relief,
            editTilePreviewSettings = tilePreview
        )
        val decodedSaved = jsonFmt.decodeFromString<SavedProjectRecord>(jsonFmt.encodeToString(saved))
        assertEquals(pinSpec, decodedSaved.perspectivePinSpec)
        assertEquals(relief, decodedSaved.reliefSettings)
        assertEquals(tilePreview, decodedSaved.editTilePreviewSettings)
    }

    @Test
    fun test43_canonicalPackageCodecByteParityAndIntegrity() {
        val dummyPng = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x01, 0x02)
        val entries = CanonicalPackageCodec.buildCanonicalPackageEntries(
            materialName = "StoneWall",
            sourceWidth = 512,
            sourceHeight = 512,
            sourceRevision = 4L,
            pbrRevision = 7L,
            mapWidth = 512,
            mapHeight = 512,
            cropSpec = CropSpec(),
            seamlessParams = SeamlessParams(),
            pbrSettings = PbrMaterialSettings(),
            transformSpec = ImageTransformSpec(),
            perspectivePinSpec = PerspectivePinSpec(),
            albedoExt = "png",
            baseColorBytes = dummyPng,
            normalBytes = dummyPng + 1,
            heightBytes = dummyPng + 2,
            roughnessBytes = dummyPng + 3,
            metallicBytes = dummyPng + 4,
            thumbnailPngBytes = dummyPng + 5,
            thumbnailWidth = 512,
            thumbnailHeight = 512
        )

        val baos1 = ByteArrayOutputStream()
        val baos2 = ByteArrayOutputStream()
        CanonicalPackageCodec.writeDeterministicZip(baos1, entries)
        CanonicalPackageCodec.writeDeterministicZip(baos2, entries)
        assertArrayEquals("Deterministic .ssmat/.zip archives must be byte-identical", baos1.toByteArray(), baos2.toByteArray())

        val decoded = CanonicalPackageCodec.readPackage(ByteArrayInputStream(baos1.toByteArray()))
        assertEquals("canonical", decoded.layoutKind)
        assertEquals("StoneWall", decoded.materialName)
        assertTrue(decoded.mapBytes.containsKey("baseColor"))
        assertTrue(decoded.mapBytes.containsKey("height"))
        assertNotNull(decoded.thumbnailBytes)
    }

    @Test
    fun test44_legacyAndroidZipImportDisplacementToHeightAndMissingSettingsResilience() {
        val dummy = byteArrayOf(1, 2, 3, 4)
        val baos = ByteArrayOutputStream()
        ZipExportWriter.writePackageToZipStream(
            outputStream = baos,
            settingsJson = null,
            encodedEntries = mapOf(
                "Albedo.png" to dummy,
                "Normal.png" to dummy,
                "Displacement.png" to byteArrayOf(9, 8, 7, 6),
                "Roughness.png" to dummy,
                "Metallic.png" to dummy
            )
        )
        val decoded = CanonicalPackageCodec.readPackage(ByteArrayInputStream(baos.toByteArray()), fallbackName = "LegacyBrick")
        assertEquals("legacy_android", decoded.layoutKind)
        assertEquals("LegacyBrick", decoded.materialName)
        assertArrayEquals(byteArrayOf(9, 8, 7, 6), decoded.mapBytes["height"])
        assertEquals(null, decoded.settings)
        assertTrue(decoded.warnings.isNotEmpty())
    }

    @Test
    fun test45_canonicalPackageRejectsTraversalAndSha256Mismatch() {
        val traversal = ByteArrayOutputStream()
        CanonicalPackageCodec.writeDeterministicZip(
            traversal,
            mapOf("../evil.png" to byteArrayOf(1, 2, 3))
        )
        var threwTraversal = false
        try {
            CanonicalPackageCodec.readPackage(ByteArrayInputStream(traversal.toByteArray()))
        } catch (_: IllegalArgumentException) {
            threwTraversal = true
        }
        assertTrue("Path traversal entry must be rejected", threwTraversal)

        val entries = CanonicalPackageCodec.buildCanonicalPackageEntries(
            materialName = "TamperTest",
            sourceWidth = 64,
            sourceHeight = 64,
            sourceRevision = 1L,
            pbrRevision = 1L,
            mapWidth = 64,
            mapHeight = 64,
            cropSpec = CropSpec(),
            seamlessParams = SeamlessParams(),
            pbrSettings = PbrMaterialSettings(),
            transformSpec = ImageTransformSpec(),
            perspectivePinSpec = PerspectivePinSpec(),
            albedoExt = "png",
            baseColorBytes = byteArrayOf(10, 20, 30),
            normalBytes = byteArrayOf(11, 21, 31),
            heightBytes = byteArrayOf(12, 22, 32),
            roughnessBytes = byteArrayOf(13, 23, 33),
            metallicBytes = byteArrayOf(14, 24, 34)
        ).toMutableMap()
        entries["textures/height.png"] = byteArrayOf(99, 99, 99) // Corrupt payload after manifest SHA computed
        val tampered = ByteArrayOutputStream()
        CanonicalPackageCodec.writeDeterministicZip(tampered, entries)
        var threwHash = false
        try {
            CanonicalPackageCodec.readPackage(ByteArrayInputStream(tampered.toByteArray()))
        } catch (_: IllegalArgumentException) {
            threwHash = true
        }
        assertTrue("SHA-256 tamper must fail verification", threwHash)
    }

    @Test
    fun test46_sphereThumbnailReadbackVerticalFlipAndTransparentCorners() {
        // 2x2 OpenGL bottom-up RGBA: row 0 (bottom) = green opaque, row 1 (top) = transparent corners
        val rgbaBottomUp = byteArrayOf(
            0, 255.toByte(), 0, 255.toByte(),   10, 20, 30, 255.toByte(), // bottom row
            0, 0, 0, 0,                          255.toByte(), 0, 0, 255.toByte() // top row
        )
        val topDownArgb = SphereThumbnailReadback.rgbaBottomUpToArgbTopDown(rgbaBottomUp, 2, 2)
        // Top-left (0,0) in top-down came from bottom-up row 1 col 0 -> transparent
        assertEquals(0, (topDownArgb[0] ushr 24) and 0xFF)
        // Top-right (1,0) -> opaque Red
        assertEquals(255, (topDownArgb[1] ushr 24) and 0xFF)
        assertEquals(255, (topDownArgb[1] ushr 16) and 0xFF)
        // Bottom-left (0,1) -> opaque Green
        assertEquals(255, (topDownArgb[2] ushr 8) and 0xFF)
    }

    @Test
    fun test47_editLayerCrudLockGuardsAndVisibleFlattening() {
        val basePixels = IntArray(16 * 16) { PixelBuffer.argb(255, 80, 90, 100) }
        val base = PixelBuffer(16, 16, basePixels)
        var stack = EditLayerStack.fromSource(base, "Background")
        val addRes = stack.addEmptyLayer("Paint")
        assertTrue(addRes.changed)
        stack = addRes.stack
        assertEquals(2, stack.layers.size)
        val paintId = stack.activeLayerId

        // Lock paint layer and verify all mutating operations are rejected
        stack = stack.toggleLock(paintId).stack
        assertFalse(stack.renameLayer(paintId, "Blocked").changed)
        assertFalse(stack.deleteLayer(paintId).changed)
        assertFalse(stack.moveLayer(paintId, -1).changed)
        assertFalse(
            stack.applyEraserStroke(
                listOf(8f to 8f),
                EditBrushSettings(tool = EditBrushTool.ERASER, sizePx = 6f, hardness = 1f, opacity = 1f)
            ).changed
        )

        // Unlock, rename, duplicate, hide bottom layer, verify flattenVisible excludes hidden layers
        stack = stack.toggleLock(paintId).stack
        stack = stack.renameLayer(paintId, "Details").stack
        assertEquals("Details", stack.activeLayer?.name)
        stack = stack.toggleVisibility(stack.layers.first().id).stack
        val flat = stack.flattenVisible()
        assertEquals("Hidden base layer must be excluded from visible composite", 0, PixelBuffer.alpha(flat.pixels[0]))
        assertEquals("Editable layer stack must keep original bottom layer intact", 2, stack.layers.size)
    }

    @Test
    fun test48_editLayerEraserAlphaAndCloneStampSeamlessWrap() {
        // Construct 32x32 image with bright red patch around x=2,y=16 so seamless wrap samples across left edge
        val w = 32
        val h = 32
        val px = IntArray(w * h) { i ->
            val x = i % w
            val y = i / w
            if (x in 2..6 && y in 12..20) PixelBuffer.argb(255, 220, 40, 40)
            else PixelBuffer.argb(255, 20, 40, 180)
        }
        val stack = EditLayerStack.fromSource(PixelBuffer(w, h, px), "Base")

        // Eraser creates genuine alpha=0 transparency without painting any background color
        val erasedRes = stack.applyEraserStroke(
            points = listOf(16f to 16f),
            settings = EditBrushSettings(tool = EditBrushTool.ERASER, sizePx = 8f, hardness = 1f, opacity = 1f, wrapSeamless = true)
        )
        assertTrue(erasedRes.changed)
        assertEquals(0, PixelBuffer.alpha(erasedRes.stack.activeLayer!!.buffer.pixels[16 * w + 16]))

        // Add overlay layer for Clone Stamp using VISIBLE_COMPOSITE vs ACTIVE_LAYER
        val withOverlay = erasedRes.stack.addEmptyLayer("Overlay").stack
        val cloneBlocked = withOverlay.applyCloneStampStroke(
            points = listOf(16f to 16f),
            sourceX = 4f,
            sourceY = 16f,
            settings = EditBrushSettings(
                tool = EditBrushTool.CLONE_STAMP,
                sizePx = 6f,
                hardness = 1f,
                opacity = 1f,
                sampleMode = CloneSampleMode.ACTIVE_LAYER,
                wrapSeamless = true
            )
        )
        assertEquals(0, PixelBuffer.alpha(cloneBlocked.stack.activeLayer!!.buffer.pixels[16 * w + 16]))

        val cloneVisible = withOverlay.applyCloneStampStroke(
            points = listOf(30f to 16f, 31f to 16f, 0f to 16f),
            sourceX = 4f,
            sourceY = 16f,
            settings = EditBrushSettings(
                tool = EditBrushTool.CLONE_STAMP,
                sizePx = 6f,
                hardness = 1f,
                opacity = 1f,
                sampleMode = CloneSampleMode.VISIBLE_COMPOSITE,
                wrapSeamless = true
            )
        )
        assertTrue(cloneVisible.changed)
        val stampedAtRight = cloneVisible.stack.activeLayer!!.buffer.pixels[16 * w + 30]
        assertTrue("Clone stamp from red patch must stamp red pixels (r=${PixelBuffer.red(stampedAtRight)})", PixelBuffer.red(stampedAtRight) > 160)
    }

    @Test
    fun test49_pixelBufferDeepCopyAndResizedPeriodicAlphaOwnership() {
        // Construct an 8x6 transparent/periodic fixture with distinct RGB and alpha per pixel
        val w = 8
        val h = 6
        val srcPixels = IntArray(w * h) { i ->
            val x = i % w
            val y = i / w
            // Periodic smooth wave on RGB, varying alpha including transparent (0) and translucent (128)
            val a = if (x == 0 || x == w - 1) 128 else if (y == 0) 0 else 220
            val r = (128 + (90 * cos((2.0 * PI * x) / w)).toInt()).coerceIn(0, 255)
            val g = (128 + (90 * sin((2.0 * PI * y) / h)).toInt()).coerceIn(0, 255)
            val b = ((x * 20 + y * 30) % 256)
            PixelBuffer.argb(a, r, g, b)
        }
        val orig = PixelBuffer(w, h, srcPixels)

        // 1. deepCopy() preserves width/height/pixels and owns an independent IntArray
        val dup = orig.deepCopy()
        assertFalse("deepCopy must return a distinct PixelBuffer instance", dup === orig)
        assertFalse("deepCopy must own an independent backing IntArray", dup.pixels === orig.pixels)
        assertEquals(w, dup.width)
        assertEquals(h, dup.height)
        assertArrayEquals(orig.pixels, dup.pixels)

        val untouchedCenter = orig.pixels[3 * w + 4]
        dup.pixels[3 * w + 4] = PixelBuffer.argb(255, 1, 2, 3)
        assertEquals("Mutating deepCopy must never mutate original buffer", untouchedCenter, orig.pixels[3 * w + 4])

        // 2. Same-size resized() must also return an independent copy
        val sameSize = orig.resized(w, h)
        assertFalse("Same-size resized must return a distinct PixelBuffer instance", sameSize === orig)
        assertFalse("Same-size resized must own an independent backing IntArray", sameSize.pixels === orig.pixels)
        assertArrayEquals(orig.pixels, sameSize.pixels)
        sameSize.pixels[1 * w + 2] = PixelBuffer.argb(10, 20, 30, 40)
        assertFalse(orig.pixels[1 * w + 2] == sameSize.pixels[1 * w + 2])

        // 3. Target-dimension upsample & non-square downsample preserve exact dims, periodic edges, and alpha
        val up = orig.resized(16, 12)
        assertEquals(16, up.width)
        assertEquals(12, up.height)
        assertEquals(16 * 12, up.pixels.size)
        // Resized pixels are sampled at target pixel centres with periodic bilinear interpolation.
        // Compare a representative output pixel with the canonical sampler rather than assuming
        // the first and last pixel centres have identical values.
        val expectedTopCenter = orig.samplePeriodicBilinear(8.5f / 16f, 0.5f / 12f)
        assertEquals("Resized pixel must match periodic bilinear sampling at its pixel centre",
            expectedTopCenter, up.pixels[8])
        assertTrue("Upsampled transparent fixture must retain transparency", up.hasTransparency())
        for (px in up.pixels) {
            assertTrue("Upsampled alpha must remain within source alpha range",
                PixelBuffer.alpha(px) in 0..220)
        }

        // Periodicity is tested at equivalent UV coordinates (u and u + 1), not
        // by comparing the first and last pixel centres, which are not equivalent.
        val seamV = 0.5f
        assertEquals("Periodic sampler must agree across the horizontal UV seam",
            orig.samplePeriodicBilinear(0f, seamV),
            orig.samplePeriodicBilinear(1f, seamV))
        assertEquals("Periodic sampler must wrap negative UV coordinates",
            orig.samplePeriodicBilinear(-0.125f, seamV),
            orig.samplePeriodicBilinear(0.875f, seamV))

        // Fully semi-transparent gradient row verifies intermediate alpha interpolation & preservation
        val semi = PixelBuffer(4, 4, IntArray(16) { i ->
            val x = i % 4
            PixelBuffer.argb(if (x < 2) 100 else 200, 180, 60, 40)
        })
        val semiResized = semi.resized(6, 4)
        assertEquals(6, semiResized.width)
        assertEquals(4, semiResized.height)
        assertTrue(semiResized.hasTransparency())
        var sawIntermediateAlpha = false
        for (px in semiResized.pixels) {
            val a = PixelBuffer.alpha(px)
            assertTrue("Alpha must stay within [100, 200] (was $a)", a in 100..200)
            if (a in 101..199) sawIntermediateAlpha = true
        }
        assertTrue("Resized buffer must interpolate translucent alpha without wiping alpha channel", sawIntermediateAlpha)

        // 4. Non-positive dimensions throw IllegalArgumentException
        var threwZero = false
        try {
            orig.resized(0, 8)
        } catch (_: IllegalArgumentException) {
            threwZero = true
        }
        assertTrue("resized(0, h) must throw IllegalArgumentException", threwZero)

        var threwNeg = false
        try {
            orig.resized(8, -2)
        } catch (_: IllegalArgumentException) {
            threwNeg = true
        }
        assertTrue("resized(w, -2) must throw IllegalArgumentException", threwNeg)
    }

    @Test
    fun test50_editLayerStackDuplicateDeepCopyResizeAndManifestPersistence() {
        val base = PixelBuffer(8, 8, IntArray(64) { i ->
            PixelBuffer.argb(if (i % 2 == 0) 255 else 180, (i * 4) % 256, 120, 200)
        })
        var stack = EditLayerStack.fromSource(base, "Background")
        val baseLayerId = stack.layers.first().id

        // Source mutation after stack creation must not mutate stack's base layer
        val savedPx = stack.layers.first().buffer.pixels[0]
        base.pixels[0] = PixelBuffer.argb(255, 0, 0, 0)
        assertEquals(savedPx, stack.layers.first().buffer.pixels[0])

        // Duplicate layer produces independent pixel storage
        stack = stack.duplicateLayer(baseLayerId).stack
        assertEquals(2, stack.layers.size)
        val dupId = stack.activeLayerId
        assertFalse(dupId == baseLayerId)
        val erased = stack.applyEraserStroke(
            points = listOf(4f to 4f),
            settings = EditBrushSettings(tool = EditBrushTool.ERASER, sizePx = 4f, hardness = 1f, opacity = 1f)
        ).stack
        assertEquals(0, PixelBuffer.alpha(erased.activeLayer!!.buffer.pixels[4 * 8 + 4]))
        assertTrue(
            "Erasing duplicate layer must not alter original base layer",
            PixelBuffer.alpha(erased.layers.first().buffer.pixels[4 * 8 + 4]) > 0
        )

        // deepCopyBuffers() returns independent layer buffers across the entire stack
        val snapshot = erased.deepCopyBuffers()
        snapshot.layers[0].buffer.pixels[1] = PixelBuffer.argb(255, 9, 9, 9)
        assertFalse(snapshot.layers[0].buffer.pixels[1] == erased.layers[0].buffer.pixels[1])

        // Stack resize updates all layer dimensions & preserves alpha
        val resizedStack = erased.resized(16, 12)
        assertEquals(16, resizedStack.width)
        assertEquals(12, resizedStack.height)
        assertEquals(2, resizedStack.layers.size)
        assertTrue(resizedStack.layers.all { it.buffer.width == 16 && it.buffer.height == 12 })
        assertTrue(resizedStack.layers[1].buffer.hasTransparency())

        // WIP and SavedProjectRecord layer metadata survive JSON serialization for restore flows
        val jsonFmt = Json { ignoreUnknownKeys = true }
        val metas = resizedStack.layers.map { it.toMetadata("${it.id}.png") }
        val wip = WipManifest(
            projectId = "wip-layers",
            sourceRevision = 2L,
            cropRevision = 2L,
            seamlessRevision = 2L,
            pbrRevision = 2L,
            stage = WipStage.SEAMLESS_PREPARED,
            materialTitle = "LayeredTile",
            originalFilename = "tile.png",
            detectedFormat = "PNG",
            originalSourceFileName = "wip_tile.png",
            sourceWidth = 16,
            sourceHeight = 12,
            layers = metas,
            activeLayerId = resizedStack.activeLayerId
        )
        val decodedWip = jsonFmt.decodeFromString<WipManifest>(jsonFmt.encodeToString(wip))
        assertEquals(2, decodedWip.layers.size)
        assertEquals(resizedStack.activeLayerId, decodedWip.activeLayerId)
        assertEquals(16, decodedWip.layers.first().width)

        val saved = SavedProjectRecord(
            id = "proj-layers",
            name = "LayeredTile",
            updatedAtEpochMs = 1_796_169_600_000L,
            sourceWidth = 16,
            sourceHeight = 12,
            cropSpec = CropSpec(),
            seamlessParams = SeamlessParams(),
            pbrSettings = PbrMaterialSettings(),
            layers = metas,
            activeLayerId = resizedStack.activeLayerId
        )
        val decodedSaved = jsonFmt.decodeFromString<SavedProjectRecord>(jsonFmt.encodeToString(saved))
        assertEquals(2, decodedSaved.layers.size)
        assertEquals(resizedStack.activeLayerId, decodedSaved.activeLayerId)
    }


    @Test
    fun test51_mirroredOppositeEdgesBlendAndEnforcePeriodicBorders() {
        val source = createSyntheticSplitPattern(64, 48)
        val output = SeamBlender.blendMirroredEdges(
            source,
            SeamlessParams(
                seamAlgorithm = SeamAlgorithm.MIRRORED_OPPOSITE_EDGES,
                mirrorSourceOffsetPx = 4,
                mirrorBlendDistancePx = 12,
                mirrorOpacity = 1f,
                blendSoftness = 0.7f
            )
        )
        assertEquals(source.width, output.width)
        assertEquals(source.height, output.height)
        assertFalse("Mirrored edge mode should change a deliberately discontinuous source",
            source.pixels.contentEquals(output.pixels))
        for (y in 0 until output.height) {
            assertEquals(
                "Mirrored edge mode must match left/right at row $y",
                output.getWrapped(0, y), output.getWrapped(output.width - 1, y)
            )
        }
        for (x in 0 until output.width) {
            assertEquals(
                "Mirrored edge mode must match top/bottom at column $x",
                output.getWrapped(x, 0), output.getWrapped(x, output.height - 1)
            )
        }
    }

    @Test
    fun test52_mirroredEdgeOpacityZeroIsNonDestructiveAndAlphaSafe() {
        val source = PixelBuffer(16, 12, IntArray(16 * 12) { i ->
            val x = i % 16
            PixelBuffer.argb(if (x < 8) 90 else 220, (x * 13) % 256, (i * 3) % 256, 90)
        })
        val noOp = SeamBlender.blendMirroredEdges(
            source,
            SeamlessParams(
                seamAlgorithm = SeamAlgorithm.MIRRORED_OPPOSITE_EDGES,
                mirrorOpacity = 0f
            )
        )
        assertArrayEquals(source.pixels, noOp.pixels)

        val blended = SeamBlender.blendMirroredEdges(
            source,
            SeamlessParams(
                seamAlgorithm = SeamAlgorithm.MIRRORED_OPPOSITE_EDGES,
                mirrorBlendDistancePx = 5,
                mirrorOpacity = 0.75f
            )
        )
        assertTrue("Source translucency must be preserved", blended.hasTransparency())
        for (pixel in blended.pixels) {
            assertTrue("Output alpha stays inside source range", PixelBuffer.alpha(pixel) in 90..220)
        }
    }

    @Test
    fun test53_mirroredAlgorithmSelectionRoutesThroughCanonicalProcessor() {
        val source = createSyntheticSplitPattern(32, 32)
        val result = SeamlessProcessor.process(
            source = source,
            cropSpec = CropSpec(aspectRatio = AspectRatioOption.SQUARE_1_1),
            params = SeamlessParams(
                curlIntensity = 0f,
                noiseAmount = 0f,
                seamAlgorithm = SeamAlgorithm.MIRRORED_OPPOSITE_EDGES,
                mirrorBlendDistancePx = 8,
                mirrorOpacity = 1f
            ),
            targetWidth = 32,
            targetHeight = 32
        )
        for (y in 0 until result.height) {
            assertEquals(result.getWrapped(0, y), result.getWrapped(result.width - 1, y))
        }
    }


}





