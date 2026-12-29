package com.example.domain

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Typeface
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.InputStream
import kotlin.math.min

enum class ImageFilter(val label: String) {
    ORIGINAL("Original"),
    NOIR("Noir"),
    CYBER("Cyber"),
    WARM("Warm"),
    VIVID("Vivid"),
    CRIMSON("Crimson")
}

enum class CropMode(val label: String) {
    FULL("Original"),
    SQUARE("1:1"),
    PORTRAIT("4:5"),
    WIDE("16:9")
}

data class ImageEditState(
    val rotationDegrees: Int = 0,
    val cropMode: CropMode = CropMode.FULL,
    val brightness: Float = 0f, // -100..100
    val contrast: Float = 1f,   // 0.5..1.8
    val filter: ImageFilter = ImageFilter.ORIGINAL,
    val overlayText: String = "",
    val textAtBottom: Boolean = true,
    val textIsCyan: Boolean = true
)

object ImageEditorEngine {

    fun decodeScaledBitmap(context: Context, uri: Uri, maxDim: Int = 1440): Bitmap? {
        return try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream: InputStream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            val w = boundsOpts.outWidth
            val h = boundsOpts.outHeight
            if (w <= 0 || h <= 0) return null

            var sample = 1
            while (w / sample > maxDim || h / sample > maxDim) sample *= 2

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return null

            val orientation = runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                } ?: ExifInterface.ORIENTATION_NORMAL
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

            applyExifOrientation(decoded, orientation)
        } catch (_: Exception) {
            null
        }
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.preScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.preScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return runCatching {
            val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (rotated != bitmap) bitmap.recycle()
            rotated
        }.getOrDefault(bitmap)
    }

    fun render(source: Bitmap, edit: ImageEditState): Bitmap {
        // 1. Rotate
        val rotated = if (edit.rotationDegrees % 360 != 0) {
            val matrix = Matrix().apply { postRotate(edit.rotationDegrees.toFloat()) }
            Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        } else {
            source
        }

        // 2. Crop
        val cropped = when (edit.cropMode) {
            CropMode.FULL -> rotated
            CropMode.SQUARE -> cropToAspect(rotated, 1f)
            CropMode.PORTRAIT -> cropToAspect(rotated, 4f / 5f)
            CropMode.WIDE -> cropToAspect(rotated, 16f / 9f)
        }

        // 3. Apply filter + brightness + contrast
        val out = Bitmap.createBitmap(cropped.width, cropped.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val cm = buildColorMatrix(edit.filter, edit.brightness, edit.contrast)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(cm)
        }
        canvas.drawBitmap(cropped, 0f, 0f, paint)

        // 4. Text overlay
        if (edit.overlayText.isNotBlank()) {
            val textSize = (min(out.width, out.height) * 0.068f).coerceIn(22f, 96f)
            val txtPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (edit.textIsCyan) Color.rgb(0, 212, 255) else Color.WHITE
                this.textSize = textSize
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
                setShadowLayer(8f, 0f, 2f, Color.BLACK)
            }
            val x = out.width / 2f
            val y = if (edit.textAtBottom) out.height - textSize * 1.0f else textSize * 1.4f
            canvas.drawText(edit.overlayText.take(48), x, y, txtPaint)
        }
        return out
    }

    private fun cropToAspect(src: Bitmap, targetRatio: Float): Bitmap {
        val currentRatio = src.width.toFloat() / src.height.toFloat()
        return if (currentRatio > targetRatio) {
            val newW = (src.height * targetRatio).toInt().coerceAtLeast(1)
            val x = (src.width - newW) / 2
            Bitmap.createBitmap(src, x, 0, newW, src.height)
        } else {
            val newH = (src.width / targetRatio).toInt().coerceAtLeast(1)
            val y = (src.height - newH) / 2
            Bitmap.createBitmap(src, 0, y, src.width, newH)
        }
    }

    private fun buildColorMatrix(filter: ImageFilter, brightness: Float, contrast: Float): ColorMatrix {
        val base = ColorMatrix()
        when (filter) {
            ImageFilter.ORIGINAL -> Unit
            ImageFilter.NOIR -> base.setSaturation(0f)
            ImageFilter.CYBER -> base.set(
                floatArrayOf(
                    0.85f, 0f, 0.25f, 0f, 0f,
                    0f, 1.08f, 0.2f, 0f, 0f,
                    0.15f, 0.1f, 1.35f, 0f, 12f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            ImageFilter.WARM -> base.set(
                floatArrayOf(
                    1.15f, 0f, 0f, 0f, 10f,
                    0f, 1.04f, 0f, 0f, 4f,
                    0f, 0f, 0.85f, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            ImageFilter.VIVID -> base.setSaturation(1.55f)
            ImageFilter.CRIMSON -> base.set(
                floatArrayOf(
                    1.32f, 0.1f, 0f, 0f, 16f,
                    0f, 0.78f, 0f, 0f, 0f,
                    0.05f, 0f, 0.88f, 0f, 6f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        }

        val c = contrast
        val t = (-.5f * c + .5f) * 255f + brightness
        val bc = ColorMatrix(
            floatArrayOf(
                c, 0f, 0f, 0f, t,
                0f, c, 0f, 0f, t,
                0f, 0f, c, 0f, t,
                0f, 0f, 0f, 1f, 0f
            )
        )
        base.postConcat(bc)
        return base
    }

    fun saveToGallery(context: Context, bitmap: Bitmap): String {
        val filename = "DIABLO_${System.currentTimeMillis()}.png"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, filename)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/DIABLO")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("Could not create MediaStore gallery entry.")

        context.contentResolver.openOutputStream(uri)?.use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        } ?: throw IllegalStateException("Could not open gallery output stream.")

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            context.contentResolver.update(uri, values, null, null)
        }
        return "Pictures/DIABLO/$filename"
    }
}
