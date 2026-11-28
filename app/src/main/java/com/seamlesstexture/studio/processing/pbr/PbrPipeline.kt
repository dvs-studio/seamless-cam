package com.seamlesstexture.studio.processing.pbr

import com.seamlesstexture.studio.model.PbrMapType
import com.seamlesstexture.studio.model.PbrMaterialSettings
import com.seamlesstexture.studio.processing.core.PixelBuffer

data class GeneratedPbrSet(
    val albedo: PixelBuffer,
    val normal: PixelBuffer,
    val displacement: PixelBuffer,
    val roughness: PixelBuffer,
    val metallic: PixelBuffer
) {
    fun getMap(type: PbrMapType): PixelBuffer = when (type) {
        PbrMapType.ALBEDO -> albedo
        PbrMapType.NORMAL -> normal
        PbrMapType.DISPLACEMENT -> displacement
        PbrMapType.ROUGHNESS -> roughness
        PbrMapType.METALLIC -> metallic
    }

    fun withUpdatedMap(type: PbrMapType, buffer: PixelBuffer): GeneratedPbrSet = when (type) {
        PbrMapType.ALBEDO -> copy(albedo = buffer)
        PbrMapType.NORMAL -> copy(normal = buffer)
        PbrMapType.DISPLACEMENT -> copy(displacement = buffer)
        PbrMapType.ROUGHNESS -> copy(roughness = buffer)
        PbrMapType.METALLIC -> copy(metallic = buffer)
    }
}

object PbrPipeline {

    fun generateAll(
        seamlessBase: PixelBuffer,
        settings: PbrMaterialSettings,
        seed: Long,
        onProgress: ((Float) -> Unit)? = null
    ): GeneratedPbrSet {
        onProgress?.invoke(0.1f)
        val albedo = AlbedoProcessor.generate(seamlessBase, settings.albedo)
        onProgress?.invoke(0.3f)
        val normal = NormalMapGenerator.generate(seamlessBase, settings.normal)
        onProgress?.invoke(0.55f)
        val displacement = HeightMapGenerator.generate(seamlessBase, settings.height)
        onProgress?.invoke(0.75f)
        val roughness = RoughnessMapGenerator.generate(seamlessBase, settings.roughness, seed)
        onProgress?.invoke(0.9f)
        val metallic = MetallicMapGenerator.generate(seamlessBase, settings.metallic, seed)
        onProgress?.invoke(1.0f)
        return GeneratedPbrSet(albedo, normal, displacement, roughness, metallic)
    }

    fun generateSingle(
        seamlessBase: PixelBuffer,
        type: PbrMapType,
        settings: PbrMaterialSettings,
        seed: Long
    ): PixelBuffer = when (type) {
        PbrMapType.ALBEDO -> AlbedoProcessor.generate(seamlessBase, settings.albedo)
        PbrMapType.NORMAL -> NormalMapGenerator.generate(seamlessBase, settings.normal)
        PbrMapType.DISPLACEMENT -> HeightMapGenerator.generate(seamlessBase, settings.height)
        PbrMapType.ROUGHNESS -> RoughnessMapGenerator.generate(seamlessBase, settings.roughness, seed)
        PbrMapType.METALLIC -> MetallicMapGenerator.generate(seamlessBase, settings.metallic, seed)
    }
}
