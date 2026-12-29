package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Log
import com.example.core.cv.PixelBuffer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Manages importing, EXIF normalization, memory-safe display decoding, thumbnailing,
 * and analysis PixelBuffer creation without duplicating or blocking the main thread.
 */
class ImageManager(private val context: Context) {

    data class ImportedImage(
        val filePath: String,
        val thumbnailPath: String?,
        val widthPx: Int,
        val heightPx: Int
    )

    private fun projectDir(projectId: String): File {
        val dir = File(context.filesDir, "projects/$projectId")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    /** Copies the user-selected URI safely into private app storage and normalizes EXIF rotation. */
    suspend fun importImageForProject(projectId: String, uri: Uri): ImportedImage =
        withContext(Dispatchers.IO) {
            val dir = projectDir(projectId)
            val tempFile = File(dir, "temp_import")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempFile).use { output -> input.copyTo(output) }
            } ?: error("خواندن تصویر انتخاب‌شده ممکن نیست.")

            val decoded = decodeSampledBitmap(tempFile.absolutePath, maxDim = 2048)
                ?: error("قالب تصویر پشتیبانی نمی‌شود یا فایل آسیب دیده است.")
            val rotated = applyExifRotation(tempFile.absolutePath, decoded)
            if (rotated !== decoded) decoded.recycle()

            val targetFile = File(dir, "original.png")
            FileOutputStream(targetFile).use { out ->
                rotated.compress(Bitmap.CompressFormat.PNG, 100, out)
            }

            val thumbFile = File(dir, "thumb.png")
            val thumbBitmap = scaleDown(rotated, maxDim = 360)
            FileOutputStream(thumbFile).use { out ->
                thumbBitmap.compress(Bitmap.CompressFormat.PNG, 90, out)
            }
            if (thumbBitmap !== rotated) thumbBitmap.recycle()

            val width = rotated.width
            val height = rotated.height
            rotated.recycle()
            tempFile.delete()

            ImportedImage(
                filePath = targetFile.absolutePath,
                thumbnailPath = thumbFile.absolutePath,
                widthPx = width,
                heightPx = height
            )
        }

    /** Copies an existing project's image folder when duplicating a project. */
    suspend fun copyProjectImages(sourceProjectId: String, targetProjectId: String): Pair<String?, String?> =
        withContext(Dispatchers.IO) {
            val srcDir = projectDir(sourceProjectId)
            val dstDir = projectDir(targetProjectId)
            val srcOrig = File(srcDir, "original.png")
            val srcThumb = File(srcDir, "thumb.png")
            val dstOrig = if (srcOrig.exists()) {
                val f = File(dstDir, "original.png")
                srcOrig.copyTo(f, overwrite = true)
                f.absolutePath
            } else null
            val dstThumb = if (srcThumb.exists()) {
                val f = File(dstDir, "thumb.png")
                srcThumb.copyTo(f, overwrite = true)
                f.absolutePath
            } else null
            dstOrig to dstThumb
        }

    suspend fun deleteProjectFiles(projectId: String) = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.filesDir, "projects/$projectId")
            if (dir.exists()) dir.deleteRecursively()
        }
    }

    /** Decodes a memory-safe bitmap for interactive Canvas display. */
    suspend fun loadDisplayBitmap(path: String, maxDim: Int = 1800): Bitmap? =
        withContext(Dispatchers.IO) {
            if (!File(path).exists()) return@withContext null
            decodeSampledBitmap(path, maxDim)
        }

    /**
     * Loads a downsampled [PixelBuffer] for fast CV analysis while preserving exact coordinate
     * scale factors back to the full calibrated image resolution.
     */
    suspend fun loadAnalysisBuffer(path: String, maxDim: Int = 900): PixelBuffer? =
        withContext(Dispatchers.IO) {
            val file = File(path)
            if (!file.exists()) return@withContext null

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            val origW = bounds.outWidth
            val origH = bounds.outHeight
            if (origW <= 0 || origH <= 0) return@withContext null

            val bmp = decodeSampledBitmap(path, maxDim) ?: return@withContext null
            val bw = bmp.width
            val bh = bmp.height
            val pixels = IntArray(bw * bh)
            bmp.getPixels(pixels, 0, bw, 0, 0, bw, bh)
            bmp.recycle()

            PixelBuffer(
                width = bw,
                height = bh,
                pixels = pixels,
                scaleToOriginalX = origW.toDouble() / bw.toDouble(),
                scaleToOriginalY = origH.toDouble() / bh.toDouble()
            )
        }

    /** Creates a temporary file URI in cache/camera for capturing a photo with TakePicture. */
    fun createCameraCaptureFile(): File {
        val dir = File(context.cacheDir, "camera")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "capture_${System.currentTimeMillis()}.jpg")
    }

    private fun decodeSampledBitmap(path: String, maxDim: Int): Bitmap? {
        return try {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, options)
            var sampleSize = 1
            while (options.outWidth / sampleSize > maxDim * 2 || options.outHeight / sampleSize > maxDim * 2) {
                sampleSize *= 2
            }
            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val raw = BitmapFactory.decodeFile(path, decodeOptions) ?: return null
            scaleDown(raw, maxDim).also { scaled ->
                if (scaled !== raw) raw.recycle()
            }
        } catch (oom: OutOfMemoryError) {
            Log.e("ImageManager", "Low memory while decoding $path", oom)
            null
        }
    }

    private fun scaleDown(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val longest = maxOf(w, h)
        if (longest <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / longest.toFloat()
        return Bitmap.createScaledBitmap(
            bitmap,
            (w * ratio).toInt().coerceAtLeast(1),
            (h * ratio).toInt().coerceAtLeast(1),
            true
        )
    }

    private fun applyExifRotation(path: String, bitmap: Bitmap): Bitmap {
        return try {
            val exif = ExifInterface(path)
            val orientation = exif.getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
            val degrees = when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
            if (degrees == 0f) return bitmap
            val matrix = Matrix().apply { postRotate(degrees) }
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        } catch (_: Exception) {
            bitmap
        }
    }
}
