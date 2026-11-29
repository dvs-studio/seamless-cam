package com.seamlesstexture.studio

import com.seamlesstexture.studio.export.ZipExportWriter
import com.seamlesstexture.studio.gl.GlTextureLayout
import com.seamlesstexture.studio.gl.PbrMeshBuilder
import com.seamlesstexture.studio.model.AlbedoParams
import com.seamlesstexture.studio.model.AspectRatioOption
import com.seamlesstexture.studio.model.CameraSettingsState
import com.seamlesstexture.studio.model.CropSpec
import com.seamlesstexture.studio.model.HeightParams
import com.seamlesstexture.studio.model.MaterialSettingsPackage
import com.seamlesstexture.studio.model.MetallicParams
import com.seamlesstexture.studio.model.NormalConvention
import com.seamlesstexture.studio.model.NormalOperator
import com.seamlesstexture.studio.model.NormalParams
import com.seamlesstexture.studio.model.PauseInspectState
import com.seamlesstexture.studio.model.PbrMaterialSettings
import com.seamlesstexture.studio.model.PreviewGeometry
import com.seamlesstexture.studio.model.RoughnessParams
import com.seamlesstexture.studio.model.SeamlessParams
import com.seamlesstexture.studio.model.WipManifest
import com.seamlesstexture.studio.model.WipStage
import com.seamlesstexture.studio.processing.core.CropEngine
import com.seamlesstexture.studio.processing.core.DetectedImageFormat
import com.seamlesstexture.studio.processing.core.ImageFormatInspector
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
import kotlin.math.abs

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
            cropSpec = CropSpec(aspectRatio = AspectRatioOption.LANDSCAPE_4_3),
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
        assertTrue("Canonical Level 5 base + all 5 PBR maps must pass 3x3 QA (${qaReport.failedItems})", qaReport.allPassed)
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

}
