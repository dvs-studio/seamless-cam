package com.seamlesstexture.studio

import com.seamlesstexture.studio.export.ZipExportWriter
import com.seamlesstexture.studio.gl.GlTextureLayout
import com.seamlesstexture.studio.gl.PbrMeshBuilder
import com.seamlesstexture.studio.model.AlbedoParams
import com.seamlesstexture.studio.model.AspectRatioOption
import com.seamlesstexture.studio.model.CameraSettingsState
import com.seamlesstexture.studio.model.CropSpec
import com.seamlesstexture.studio.model.HeightParams
import com.seamlesstexture.studio.model.ImageTransformSpec
import com.seamlesstexture.studio.model.MaterialSettingsPackage
import com.seamlesstexture.studio.model.MetallicParams
import com.seamlesstexture.studio.model.NormalConvention
import com.seamlesstexture.studio.model.NormalOperator
import com.seamlesstexture.studio.model.NormalParams
import com.seamlesstexture.studio.model.PauseInspectState
import com.seamlesstexture.studio.model.PbrMaterialSettings
import com.seamlesstexture.studio.model.PreviewGeometry
import com.seamlesstexture.studio.model.RoughnessParams
import com.seamlesstexture.studio.model.SavedProjectRecord
import com.seamlesstexture.studio.model.SeamlessParams
import com.seamlesstexture.studio.model.TransformFillPolicy
import com.seamlesstexture.studio.model.WipManifest
import com.seamlesstexture.studio.model.WipStage
import com.seamlesstexture.studio.processing.core.CropEngine
import com.seamlesstexture.studio.processing.core.DetectedImageFormat
import com.seamlesstexture.studio.processing.core.ImageFormatInspector
import com.seamlesstexture.studio.processing.core.ImageTransformEngine
import com.seamlesstexture.studio.processing.core.PeriodicDeformation
import com.seamlesstexture.studio.processing.core.PixelBuffer
import com.seamlesstexture.studio.processing.core.RevisionGuard
import com.seamlesstexture.studio.processing.core.SeamBlender
import com.seamlesstexture.studio.processing.core.SeamlessProcessor
import com.seamlesstexture.studio.processing.core.TileableNoise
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

}



