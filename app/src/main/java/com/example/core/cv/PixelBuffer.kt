package com.example.core.cv

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Pure-Kotlin ARGB image buffer decoupling Computer Vision algorithms from Android Bitmap,
 * enabling fast deterministic JVM unit tests without native libraries or emulators.
 */
class PixelBuffer(
    val width: Int,
    val height: Int,
    val pixels: IntArray,
    /** Scale factor from this buffer's coordinates back to the original full-resolution image. */
    val scaleToOriginalX: Double = 1.0,
    val scaleToOriginalY: Double = 1.0
) {
    init {
        require(width > 0 && height > 0) { "PixelBuffer dimensions must be positive" }
        require(pixels.size >= width * height) { "PixelBuffer pixel array smaller than width * height" }
    }

    fun argb(x: Int, y: Int): Int {
        val cx = x.coerceIn(0, width - 1)
        val cy = y.coerceIn(0, height - 1)
        return pixels[cy * width + cx]
    }

    fun red(x: Int, y: Int): Int = (argb(x, y) shr 16) and 0xFF
    fun green(x: Int, y: Int): Int = (argb(x, y) shr 8) and 0xFF
    fun blue(x: Int, y: Int): Int = argb(x, y) and 0xFF

    fun luminance(x: Int, y: Int): Float {
        val c = argb(x, y)
        val r = (c shr 16) and 0xFF
        val g = (c shr 8) and 0xFF
        val b = c and 0xFF
        return (0.299f * r + 0.587f * g + 0.114f * b) / 255f
    }

    /** Returns HSV tuple (hue in [0,360), saturation in [0,1], value in [0,1]). */
    fun hsv(x: Int, y: Int): Hsv {
        val c = argb(x, y)
        return argbToHsv(c)
    }

    companion object {
        fun argbToHsv(argb: Int): Hsv {
            val r = ((argb shr 16) and 0xFF) / 255f
            val g = ((argb shr 8) and 0xFF) / 255f
            val b = (argb and 0xFF) / 255f
            val maxC = max(r, max(g, b))
            val minC = min(r, min(g, b))
            val delta = maxC - minC

            val h = when {
                delta < 1e-5f -> 0f
                maxC == r -> 60f * (((g - b) / delta) % 6f)
                maxC == g -> 60f * (((b - r) / delta) + 2f)
                else -> 60f * (((r - g) / delta) + 4f)
            }.let { if (it < 0f) it + 360f else it }

            val s = if (maxC < 1e-5f) 0f else delta / maxC
            return Hsv(h, s, maxC)
        }

        /** Estimates dominant background brightness (light vs dark chart). */
        fun estimateBackgroundLuminance(buffer: PixelBuffer): Float {
            var sum = 0f
            var count = 0
            val stepX = max(1, buffer.width / 32)
            val stepY = max(1, buffer.height / 32)
            var y = 0
            while (y < buffer.height) {
                var x = 0
                while (x < buffer.width) {
                    sum += buffer.luminance(x, y)
                    count++
                    x += stepX
                }
                y += stepY
            }
            return if (count > 0) sum / count else 1f
        }

        /** Returns true if pixel color is visually distinct from background luminance. */
        fun isForegroundPixel(hsv: Hsv, bgLuminance: Float, lum: Float): Boolean {
            return if (bgLuminance > 0.55f) {
                lum < bgLuminance - 0.14f || hsv.saturation > 0.28f
            } else {
                lum > bgLuminance + 0.14f || hsv.saturation > 0.28f
            }
        }

        /** Computes circular hue distance in degrees [0, 180]. */
        fun hueDistance(h1: Float, h2: Float): Float {
            val d = abs(h1 - h2)
            return min(d, 360f - d)
        }
    }
}

data class Hsv(val hue: Float, val saturation: Float, val value: Float)
