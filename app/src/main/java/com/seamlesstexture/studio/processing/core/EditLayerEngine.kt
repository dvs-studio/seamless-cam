package com.seamlesstexture.studio.processing.core

import com.seamlesstexture.studio.model.CloneSampleMode
import com.seamlesstexture.studio.model.EditBrushSettings
import com.seamlesstexture.studio.model.EditLayerMetadata
import com.seamlesstexture.studio.model.EditLayerUiItem
import java.util.UUID
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Pure-JVM RGBA raster layer stack supporting Layer Lock, Eraser (alpha-clearing),
 * Clone Stamp (explicit source pick, constant per-stroke offset, active/composite sampling,
 * seamless periodic wrapping), Undo/Redo snapshots, and visible-only flattening.
 */
data class EditLayer(
    val id: String,
    val name: String,
    val visible: Boolean = true,
    val locked: Boolean = false,
    val buffer: PixelBuffer
) {
    fun toMetadata(assetFileName: String = ""): EditLayerMetadata = EditLayerMetadata(
        id = id,
        name = name,
        visible = visible,
        locked = locked,
        width = buffer.width,
        height = buffer.height,
        assetFileName = assetFileName
    )
}

data class LayerOpResult(
    val stack: EditLayerStack,
    val changed: Boolean,
    val message: String? = null
)

data class EditLayerStack(
    val width: Int,
    val height: Int,
    val layers: List<EditLayer>,
    val activeLayerId: String
) {
    val activeLayer: EditLayer?
        get() = layers.firstOrNull { it.id == activeLayerId } ?: layers.lastOrNull()

    fun uiItems(): List<EditLayerUiItem> = layers.map {
        EditLayerUiItem(
            id = it.id,
            name = it.name,
            visible = it.visible,
            locked = it.locked,
            isActive = it.id == activeLayerId
        )
    }

    fun selectLayer(layerId: String): EditLayerStack {
        return if (layers.any { it.id == layerId }) copy(activeLayerId = layerId) else this
    }

    fun addEmptyLayer(name: String? = null): LayerOpResult {
        val nextId = "layer_${UUID.randomUUID().toString().take(8)}"
        val resolvedName = name?.trim()?.takeIf { it.isNotEmpty() } ?: "Paint ${layers.size + 1}"
        val emptyBuf = PixelBuffer(width, height, IntArray(width * height))
        val newLayer = EditLayer(id = nextId, name = resolvedName, visible = true, locked = false, buffer = emptyBuf)
        val insertIdx = (layers.indexOfFirst { it.id == activeLayerId }.takeIf { it >= 0 } ?: (layers.size - 1)) + 1
        val nextList = layers.toMutableList().apply { add(insertIdx.coerceIn(0, size), newLayer) }
        return LayerOpResult(copy(layers = nextList, activeLayerId = nextId), changed = true)
    }

    fun renameLayer(layerId: String, newName: String): LayerOpResult {
        val clean = newName.trim()
        if (clean.isEmpty()) return LayerOpResult(this, changed = false, message = "Layer name cannot be blank.")
        val target = layers.firstOrNull { it.id == layerId }
            ?: return LayerOpResult(this, changed = false, message = "Layer not found.")
        if (target.locked) {
            return LayerOpResult(this, changed = false, message = "Layer \"${target.name}\" is locked; unlock before renaming.")
        }
        val next = layers.map { if (it.id == layerId) it.copy(name = clean) else it }
        return LayerOpResult(copy(layers = next), changed = true)
    }

    fun duplicateLayer(layerId: String): LayerOpResult {
        val idx = layers.indexOfFirst { it.id == layerId }
        if (idx < 0) return LayerOpResult(this, changed = false, message = "Layer not found.")
        val src = layers[idx]
        val nextId = "layer_${UUID.randomUUID().toString().take(8)}"
        val dup = EditLayer(
            id = nextId,
            name = "${src.name} Copy",
            visible = src.visible,
            locked = false,
            buffer = src.buffer.deepCopy()
        )
        val nextList = layers.toMutableList().apply { add(idx + 1, dup) }
        return LayerOpResult(copy(layers = nextList, activeLayerId = nextId), changed = true)
    }

    fun deleteLayer(layerId: String): LayerOpResult {
        val target = layers.firstOrNull { it.id == layerId }
            ?: return LayerOpResult(this, changed = false, message = "Layer not found.")
        if (target.locked) {
            return LayerOpResult(this, changed = false, message = "Layer \"${target.name}\" is locked; unlock to delete.")
        }
        if (layers.size <= 1) {
            return LayerOpResult(this, changed = false, message = "Keep at least one layer in the stack.")
        }
        val next = layers.filterNot { it.id == layerId }
        val nextActive = if (activeLayerId == layerId) next.last().id else activeLayerId
        return LayerOpResult(copy(layers = next, activeLayerId = nextActive), changed = true)
    }

    fun moveLayer(layerId: String, delta: Int): LayerOpResult {
        val idx = layers.indexOfFirst { it.id == layerId }
        if (idx < 0) return LayerOpResult(this, changed = false)
        val target = layers[idx]
        if (target.locked) {
            return LayerOpResult(this, changed = false, message = "Layer \"${target.name}\" is locked; unlock before reordering.")
        }
        val dest = (idx + delta).coerceIn(0, layers.lastIndex)
        if (dest == idx) return LayerOpResult(this, changed = false)
        if (layers[dest].locked) {
            return LayerOpResult(this, changed = false, message = "Cannot swap past locked layer \"${layers[dest].name}\".")
        }
        val mutable = layers.toMutableList()
        val removed = mutable.removeAt(idx)
        mutable.add(dest, removed)
        return LayerOpResult(copy(layers = mutable), changed = true)
    }

    fun toggleVisibility(layerId: String): LayerOpResult {
        var found = false
        val next = layers.map {
            if (it.id == layerId) {
                found = true
                it.copy(visible = !it.visible)
            } else {
                it
            }
        }
        return LayerOpResult(copy(layers = next), changed = found)
    }

    fun toggleLock(layerId: String): LayerOpResult {
        var found = false
        val next = layers.map {
            if (it.id == layerId) {
                found = true
                it.copy(locked = !it.locked)
            } else {
                it
            }
        }
        return LayerOpResult(copy(layers = next), changed = found)
    }

    fun deepCopyBuffers(): EditLayerStack = copy(
        layers = layers.map { it.copy(buffer = it.buffer.deepCopy()) }
    )

    /**
     * Flatten ONLY visible layers (bottom-to-top, Porter-Duff Source-Over in premultiplied RGBA).
     * Hidden layers are excluded. Editable layers remain untouched.
     */
    fun flattenVisible(): PixelBuffer {
        val out = IntArray(width * height)
        for (layer in layers) {
            if (!layer.visible) continue
            val src = layer.buffer.pixels
            for (i in out.indices) {
                out[i] = compositeOverPremul(out[i], src[i])
            }
        }
        return PixelBuffer(width, height, out)
    }

    fun resized(newWidth: Int, newHeight: Int): EditLayerStack {
        val w = newWidth.coerceAtLeast(1)
        val h = newHeight.coerceAtLeast(1)
        if (w == width && h == height) return this
        val resizedLayers = layers.map { layer ->
            layer.copy(buffer = layer.buffer.resized(w, h))
        }
        return EditLayerStack(width = w, height = h, layers = resizedLayers, activeLayerId = activeLayerId)
    }

    fun applyEraserStroke(
        points: List<Pair<Float, Float>>,
        settings: EditBrushSettings
    ): LayerOpResult {
        val target = activeLayer ?: return LayerOpResult(this, changed = false, message = "No active layer.")
        if (target.locked) {
            return LayerOpResult(this, changed = false, message = "Layer \"${target.name}\" is locked.")
        }
        if (points.isEmpty()) return LayerOpResult(this, changed = false)

        val nextPixels = target.buffer.pixels.copyOf()
        val radius = (settings.sizePx * 0.5f).coerceAtLeast(0.5f)
        val hardness = settings.hardness.coerceIn(0f, 1f)
        val opacity = settings.opacity.coerceIn(0.01f, 1f)
        val wrap = settings.wrapSeamless
        val steps = sampleStrokeSegments(points, spacing = maxOf(1f, radius * 0.35f))
        val rCeil = ceil(radius).toInt()

        for ((cx, cy) in steps) {
            val minY = floor(cy).toInt() - rCeil
            val maxY = floor(cy).toInt() + rCeil
            val minX = floor(cx).toInt() - rCeil
            val maxX = floor(cx).toInt() + rCeil
            for (y in minY..maxY) {
                val wy = if (wrap) wrapCoord(y, height) else if (y in 0 until height) y else continue
                val rowOff = wy * width
                for (x in minX..maxX) {
                    val wx = if (wrap) wrapCoord(x, width) else if (x in 0 until width) x else continue
                    val dist = hypot((x + 0.5f - cx), (y + 0.5f - cy))
                    val w = brushWeight(dist, radius, hardness, opacity)
                    if (w <= 0f) continue
                    val idx = rowOff + wx
                    val argb = nextPixels[idx]
                    val oldA = PixelBuffer.alpha(argb)
                    if (oldA == 0) continue
                    val newA = (oldA * (1f - w)).roundToInt().coerceIn(0, 255)
                    nextPixels[idx] = if (newA == 0) {
                        0
                    } else {
                        PixelBuffer.argb(
                            newA,
                            PixelBuffer.red(argb),
                            PixelBuffer.green(argb),
                            PixelBuffer.blue(argb)
                        )
                    }
                }
            }
        }

        val updatedBuffer = PixelBuffer(width, height, nextPixels)
        val nextLayers = layers.map { if (it.id == target.id) it.copy(buffer = updatedBuffer) else it }
        return LayerOpResult(copy(layers = nextLayers), changed = true)
    }

    fun applyCloneStampStroke(
        points: List<Pair<Float, Float>>,
        sourceX: Float,
        sourceY: Float,
        settings: EditBrushSettings
    ): LayerOpResult {
        val target = activeLayer ?: return LayerOpResult(this, changed = false, message = "No active layer.")
        if (target.locked) {
            return LayerOpResult(this, changed = false, message = "Layer \"${target.name}\" is locked.")
        }
        if (points.isEmpty()) return LayerOpResult(this, changed = false)

        val snapshotSrc = when (settings.sampleMode) {
            CloneSampleMode.ACTIVE_LAYER -> target.buffer
            CloneSampleMode.VISIBLE_COMPOSITE -> flattenVisible()
        }

        val startDst = points.first()
        val offsetX = sourceX - startDst.first
        val offsetY = sourceY - startDst.second

        val nextPixels = target.buffer.pixels.copyOf()
        val radius = (settings.sizePx * 0.5f).coerceAtLeast(0.5f)
        val hardness = settings.hardness.coerceIn(0f, 1f)
        val opacity = settings.opacity.coerceIn(0.01f, 1f)
        val wrap = settings.wrapSeamless
        val steps = sampleStrokeSegments(points, spacing = maxOf(1f, radius * 0.35f))
        val rCeil = ceil(radius).toInt()

        for ((cx, cy) in steps) {
            val minY = floor(cy).toInt() - rCeil
            val maxY = floor(cy).toInt() + rCeil
            val minX = floor(cx).toInt() - rCeil
            val maxX = floor(cx).toInt() + rCeil
            for (y in minY..maxY) {
                val wy = if (wrap) wrapCoord(y, height) else if (y in 0 until height) y else continue
                val rowOff = wy * width
                for (x in minX..maxX) {
                    val wx = if (wrap) wrapCoord(x, width) else if (x in 0 until width) x else continue
                    val dist = hypot((x + 0.5f - cx), (y + 0.5f - cy))
                    val w = brushWeight(dist, radius, hardness, opacity)
                    if (w <= 0f) continue

                    val sx = x + offsetX
                    val sy = y + offsetY
                    if (!wrap && (sx < 0f || sx >= width.toFloat() || sy < 0f || sy >= height.toFloat())) {
                        continue
                    }
                    val sampled = samplePremulBilinear(snapshotSrc, sx, sy, wrap)
                    val idx = rowOff + wx
                    nextPixels[idx] = lerpPremulArgb(nextPixels[idx], sampled, w)
                }
            }
        }

        val updatedBuffer = PixelBuffer(width, height, nextPixels)
        val nextLayers = layers.map { if (it.id == target.id) it.copy(buffer = updatedBuffer) else it }
        return LayerOpResult(copy(layers = nextLayers), changed = true)
    }

    companion object {
        fun fromSource(source: PixelBuffer, baseName: String = "Source"): EditLayerStack {
            val baseLayer = EditLayer(
                id = "layer_base_${UUID.randomUUID().toString().take(8)}",
                name = baseName.ifBlank { "Source" },
                visible = true,
                locked = false,
                buffer = source.deepCopy()
            )
            return EditLayerStack(
                width = source.width,
                height = source.height,
                layers = listOf(baseLayer),
                activeLayerId = baseLayer.id
            )
        }

        fun wrapCoord(v: Int, limit: Int): Int {
            val m = v % limit
            return if (m < 0) m + limit else m
        }

        private fun brushWeight(dist: Float, radius: Float, hardness: Float, opacity: Float): Float {
            if (dist > radius) return 0f
            if (hardness >= 0.999f) return opacity
            val inner = radius * hardness
            if (dist <= inner) return opacity
            val t = ((dist - inner) / (radius - inner).coerceAtLeast(1e-4f)).coerceIn(0f, 1f)
            val smooth = 1f - (3f * t * t - 2f * t * t * t)
            return (opacity * smooth).coerceIn(0f, 1f)
        }

        private fun sampleStrokeSegments(
            points: List<Pair<Float, Float>>,
            spacing: Float
        ): List<Pair<Float, Float>> {
            if (points.size <= 1) return points
            val out = mutableListOf<Pair<Float, Float>>()
            out.add(points.first())
            var prev = points.first()
            for (i in 1 until points.size) {
                val cur = points[i]
                val dx = cur.first - prev.first
                val dy = cur.second - prev.second
                val dist = hypot(dx, dy)
                if (dist > spacing) {
                    val count = ceil(dist / spacing).toInt()
                    for (step in 1..count) {
                        val t = step.toFloat() / count.toFloat()
                        out.add((prev.first + dx * t) to (prev.second + dy * t))
                    }
                } else {
                    out.add(cur)
                }
                prev = cur
            }
            return out
        }

        fun compositeOverPremul(dstArgb: Int, srcArgb: Int): Int {
            val sa = PixelBuffer.alpha(srcArgb) / 255f
            if (sa <= 0f) return dstArgb
            if (sa >= 1f) return srcArgb
            val da = PixelBuffer.alpha(dstArgb) / 255f
            val invSa = 1f - sa
            val outA = sa + da * invSa
            if (outA <= 1e-6f) return 0
            val sr = PixelBuffer.red(srcArgb) * sa
            val sg = PixelBuffer.green(srcArgb) * sa
            val sb = PixelBuffer.blue(srcArgb) * sa
            val dr = PixelBuffer.red(dstArgb) * da
            val dg = PixelBuffer.green(dstArgb) * da
            val db = PixelBuffer.blue(dstArgb) * da
            val r = ((sr + dr * invSa) / outA).roundToInt().coerceIn(0, 255)
            val g = ((sg + dg * invSa) / outA).roundToInt().coerceIn(0, 255)
            val b = ((sb + db * invSa) / outA).roundToInt().coerceIn(0, 255)
            val a = (outA * 255f).roundToInt().coerceIn(0, 255)
            return PixelBuffer.argb(a, r, g, b)
        }

        private fun lerpPremulArgb(dstArgb: Int, srcArgb: Int, weight: Float): Int {
            val t = weight.coerceIn(0f, 1f)
            if (t <= 0f) return dstArgb
            if (t >= 1f) return srcArgb
            val da = PixelBuffer.alpha(dstArgb) / 255f
            val sa = PixelBuffer.alpha(srcArgb) / 255f
            val outA = da * (1f - t) + sa * t
            if (outA <= 1e-6f) return 0
            val pr = PixelBuffer.red(dstArgb) * da * (1f - t) + PixelBuffer.red(srcArgb) * sa * t
            val pg = PixelBuffer.green(dstArgb) * da * (1f - t) + PixelBuffer.green(srcArgb) * sa * t
            val pb = PixelBuffer.blue(dstArgb) * da * (1f - t) + PixelBuffer.blue(srcArgb) * sa * t
            return PixelBuffer.argb(
                (outA * 255f).roundToInt().coerceIn(0, 255),
                (pr / outA).roundToInt().coerceIn(0, 255),
                (pg / outA).roundToInt().coerceIn(0, 255),
                (pb / outA).roundToInt().coerceIn(0, 255)
            )
        }

        private fun samplePremulBilinear(buf: PixelBuffer, fx: Float, fy: Float, wrap: Boolean): Int {
            val w = buf.width
            val h = buf.height
            val x0 = floor(fx).toInt()
            val y0 = floor(fy).toInt()
            val tx = fx - x0
            val ty = fy - y0

            fun at(x: Int, y: Int): Int {
                val px = if (wrap) wrapCoord(x, w) else x.coerceIn(0, w - 1)
                val py = if (wrap) wrapCoord(y, h) else y.coerceIn(0, h - 1)
                return buf.pixels[py * w + px]
            }

            val c00 = at(x0, y0)
            val c10 = at(x0 + 1, y0)
            val c01 = at(x0, y0 + 1)
            val c11 = at(x0 + 1, y0 + 1)

            val w00 = (1f - tx) * (1f - ty)
            val w10 = tx * (1f - ty)
            val w01 = (1f - tx) * ty
            val w11 = tx * ty

            val a00 = PixelBuffer.alpha(c00) / 255f * w00
            val a10 = PixelBuffer.alpha(c10) / 255f * w10
            val a01 = PixelBuffer.alpha(c01) / 255f * w01
            val a11 = PixelBuffer.alpha(c11) / 255f * w11
            val outA = a00 + a10 + a01 + a11
            if (outA <= 1e-6f) return 0

            val r = PixelBuffer.red(c00) * a00 + PixelBuffer.red(c10) * a10 + PixelBuffer.red(c01) * a01 + PixelBuffer.red(c11) * a11
            val g = PixelBuffer.green(c00) * a00 + PixelBuffer.green(c10) * a10 + PixelBuffer.green(c01) * a01 + PixelBuffer.green(c11) * a11
            val b = PixelBuffer.blue(c00) * a00 + PixelBuffer.blue(c10) * a10 + PixelBuffer.blue(c01) * a01 + PixelBuffer.blue(c11) * a11
            return PixelBuffer.argb(
                (outA * 255f).roundToInt().coerceIn(0, 255),
                (r / outA).roundToInt().coerceIn(0, 255),
                (g / outA).roundToInt().coerceIn(0, 255),
                (b / outA).roundToInt().coerceIn(0, 255)
            )
        }
    }
}
