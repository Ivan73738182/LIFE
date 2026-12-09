package com.ivan.girlslife

import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

// Собирает треугольники: на каждую вершину x y z r g b
class MeshBuilder {
    var data = FloatArray(1 shl 15)
    var size = 0
    var vertices = 0

    fun clear() {
        size = 0
        vertices = 0
    }

    private fun vert(x: Float, y: Float, z: Float, r: Float, g: Float, b: Float) {
        if (size + 6 > data.size) data = data.copyOf(max(data.size * 2, size + 6))
        data[size++] = x
        data[size++] = y
        data[size++] = z
        data[size++] = r
        data[size++] = g
        data[size++] = b
        vertices++
    }

    private fun face(px: FloatArray, py: FloatArray, pz: FloatArray, idx: IntArray,
                     r: Float, g: Float, b: Float, shade: Float) {
        val order = intArrayOf(idx[0], idx[1], idx[2], idx[0], idx[2], idx[3])
        for (i in order) vert(px[i], py[i], pz[i], r * shade, g * shade, b * shade)
    }

    // Коробка с центром в (baseX + повёрнутое смещение, oy, baseZ + ...), повёрнутая на yaw вокруг оси Y
    fun boxRot(baseX: Float, baseZ: Float, yaw: Float,
               ox: Float, oy: Float, oz: Float,
               sx: Float, sy: Float, sz: Float,
               r: Float, g: Float, b: Float) {
        val c = cos(yaw)
        val s = sin(yaw)
        val cx = baseX + ox * c + oz * s
        val cz = baseZ - ox * s + oz * c
        val hx = sx / 2f
        val hy = sy / 2f
        val hz = sz / 2f
        val px = FloatArray(8)
        val py = FloatArray(8)
        val pz = FloatArray(8)
        for (i in 0 until 8) {
            val lx = if ((i and 1) == 0) -hx else hx
            val ly = if ((i and 2) == 0) -hy else hy
            val lz = if ((i and 4) == 0) -hz else hz
            px[i] = cx + lx * c + lz * s
            py[i] = oy + ly
            pz[i] = cz - lx * s + lz * c
        }
        face(px, py, pz, intArrayOf(1, 3, 7, 5), r, g, b, 0.85f)
        face(px, py, pz, intArrayOf(0, 4, 6, 2), r, g, b, 0.7f)
        face(px, py, pz, intArrayOf(2, 6, 7, 3), r, g, b, 1.0f)
        face(px, py, pz, intArrayOf(0, 1, 5, 4), r, g, b, 0.45f)
        face(px, py, pz, intArrayOf(4, 5, 7, 6), r, g, b, 0.8f)
        face(px, py, pz, intArrayOf(0, 2, 3, 1), r, g, b, 0.6f)
    }

    // Коробка по осям мира
    fun box(x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float,
            r: Float, g: Float, b: Float) {
        boxRot((x0 + x1) / 2f, (z0 + z1) / 2f, 0f, 0f, (y0 + y1) / 2f, 0f,
            x1 - x0, y1 - y0, z1 - z0, r, g, b)
    }
}
