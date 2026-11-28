package com.seamlesstexture.studio.gl

import com.seamlesstexture.studio.model.PreviewGeometry
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Generates vertex + tangent + bitangent + UV + normal + index buffers for Cube, Sphere, and Plane.
 * Stride per vertex: 14 floats = pos(3), normal(3), uv(2), tangent(3), bitangent(3).
 */
object PbrMeshBuilder {

    const val STRIDE_FLOATS = 14
    const val STRIDE_BYTES = STRIDE_FLOATS * 4

    data class MeshData(
        val vertices: FloatArray,
        val indices: ShortArray
    )

    fun build(geometry: PreviewGeometry): MeshData = when (geometry) {
        PreviewGeometry.CUBE -> buildCube()
        PreviewGeometry.SPHERE -> buildSphere(stacks = 40, slices = 56)
        PreviewGeometry.PLANE -> buildPlane()
    }

    private fun buildPlane(): MeshData {
        val s = 1.25f
        val verts = floatArrayOf(
            -s, -s, 0f, 0f, 0f, 1f, 0f, 1f, 1f, 0f, 0f, 0f, 1f, 0f,
            s, -s, 0f, 0f, 0f, 1f, 1f, 1f, 1f, 0f, 0f, 0f, 1f, 0f,
            s, s, 0f, 0f, 0f, 1f, 1f, 0f, 1f, 0f, 0f, 0f, 1f, 0f,
            -s, s, 0f, 0f, 0f, 1f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f
        )
        val idx = shortArrayOf(0, 1, 2, 0, 2, 3)
        return MeshData(verts, idx)
    }

    private fun buildCube(): MeshData {
        val h = 0.85f
        val faces = listOf(
            // normal, tangent, bitangent, 4 corners
            FaceDef(floatArrayOf(0f, 0f, 1f), floatArrayOf(1f, 0f, 0f), floatArrayOf(0f, 1f, 0f),
                arrayOf(floatArrayOf(-h, -h, h), floatArrayOf(h, -h, h), floatArrayOf(h, h, h), floatArrayOf(-h, h, h))),
            FaceDef(floatArrayOf(0f, 0f, -1f), floatArrayOf(-1f, 0f, 0f), floatArrayOf(0f, 1f, 0f),
                arrayOf(floatArrayOf(h, -h, -h), floatArrayOf(-h, -h, -h), floatArrayOf(-h, h, -h), floatArrayOf(h, h, -h))),
            FaceDef(floatArrayOf(1f, 0f, 0f), floatArrayOf(0f, 0f, -1f), floatArrayOf(0f, 1f, 0f),
                arrayOf(floatArrayOf(h, -h, h), floatArrayOf(h, -h, -h), floatArrayOf(h, h, -h), floatArrayOf(h, h, h))),
            FaceDef(floatArrayOf(-1f, 0f, 0f), floatArrayOf(0f, 0f, 1f), floatArrayOf(0f, 1f, 0f),
                arrayOf(floatArrayOf(-h, -h, -h), floatArrayOf(-h, -h, h), floatArrayOf(-h, h, h), floatArrayOf(-h, h, -h))),
            FaceDef(floatArrayOf(0f, 1f, 0f), floatArrayOf(1f, 0f, 0f), floatArrayOf(0f, 0f, -1f),
                arrayOf(floatArrayOf(-h, h, h), floatArrayOf(h, h, h), floatArrayOf(h, h, -h), floatArrayOf(-h, h, -h))),
            FaceDef(floatArrayOf(0f, -1f, 0f), floatArrayOf(1f, 0f, 0f), floatArrayOf(0f, 0f, 1f),
                arrayOf(floatArrayOf(-h, -h, -h), floatArrayOf(h, -h, -h), floatArrayOf(h, -h, h), floatArrayOf(-h, -h, h)))
        )

        val uvs = arrayOf(
            floatArrayOf(0f, 1f),
            floatArrayOf(1f, 1f),
            floatArrayOf(1f, 0f),
            floatArrayOf(0f, 0f)
        )

        val verts = FloatArray(faces.size * 4 * STRIDE_FLOATS)
        val idx = ShortArray(faces.size * 6)
        var vPtr = 0
        var iPtr = 0

        faces.forEachIndexed { faceIdx, face ->
            for (c in 0 until 4) {
                val p = face.corners[c]
                val uv = uvs[c]
                System.arraycopy(p, 0, verts, vPtr, 3); vPtr += 3
                System.arraycopy(face.normal, 0, verts, vPtr, 3); vPtr += 3
                System.arraycopy(uv, 0, verts, vPtr, 2); vPtr += 2
                System.arraycopy(face.tangent, 0, verts, vPtr, 3); vPtr += 3
                System.arraycopy(face.bitangent, 0, verts, vPtr, 3); vPtr += 3
            }
            val base = (faceIdx * 4).toShort()
            idx[iPtr++] = base
            idx[iPtr++] = (base + 1).toShort()
            idx[iPtr++] = (base + 2).toShort()
            idx[iPtr++] = base
            idx[iPtr++] = (base + 2).toShort()
            idx[iPtr++] = (base + 3).toShort()
        }
        return MeshData(verts, idx)
    }

    private fun buildSphere(stacks: Int, slices: Int): MeshData {
        val radius = 1.0f
        val vertCount = (stacks + 1) * (slices + 1)
        val verts = FloatArray(vertCount * STRIDE_FLOATS)
        var vPtr = 0

        for (i in 0..stacks) {
            val v = i.toFloat() / stacks.toFloat()
            val phi = v * PI.toFloat()
            val sinPhi = sin(phi)
            val cosPhi = cos(phi)

            for (j in 0..slices) {
                val u = j.toFloat() / slices.toFloat()
                val theta = u * (2.0 * PI).toFloat()
                val sinTheta = sin(theta)
                val cosTheta = cos(theta)

                val nx = sinPhi * cosTheta
                val ny = cosPhi
                val nz = sinPhi * sinTheta

                val px = radius * nx
                val py = radius * ny
                val pz = radius * nz

                // Tangent along increasing u (theta)
                val tx = -sinTheta
                val ty = 0f
                val tz = cosTheta

                // Bitangent = cross(N, T)
                val bx = ny * tz - nz * ty
                val by = nz * tx - nx * tz
                val bz = nx * ty - ny * tx

                verts[vPtr++] = px; verts[vPtr++] = py; verts[vPtr++] = pz
                verts[vPtr++] = nx; verts[vPtr++] = ny; verts[vPtr++] = nz
                verts[vPtr++] = u * 2.0f; verts[vPtr++] = v * 2.0f
                verts[vPtr++] = tx; verts[vPtr++] = ty; verts[vPtr++] = tz
                verts[vPtr++] = bx; verts[vPtr++] = by; verts[vPtr++] = bz
            }
        }

        val indices = ShortArray(stacks * slices * 6)
        var iPtr = 0
        for (i in 0 until stacks) {
            for (j in 0 until slices) {
                val first = (i * (slices + 1) + j).toShort()
                val second = (first + slices + 1).toShort()
                indices[iPtr++] = first
                indices[iPtr++] = second
                indices[iPtr++] = (first + 1).toShort()

                indices[iPtr++] = second
                indices[iPtr++] = (second + 1).toShort()
                indices[iPtr++] = (first + 1).toShort()
            }
        }
        return MeshData(verts, indices)
    }

    private class FaceDef(
        val normal: FloatArray,
        val tangent: FloatArray,
        val bitangent: FloatArray,
        val corners: Array<FloatArray>
    )
}
