package com.zengzhihui.findit.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min

/**
 * 图片落盘。原图动辄几 MB，这里统一压到长边 1280、JPEG 88，
 * 单张 150KB 上下，500 张也就 70MB 左右，不会撑爆存储。
 */
object ImageStore {

    private const val DIR_NAME = "images"
    private const val MAX_EDGE = 1280
    private const val QUALITY = 88

    fun dir(context: Context): File {
        val d = File(context.filesDir, DIR_NAME)
        if (!d.exists()) d.mkdirs()
        return d
    }

    fun file(context: Context, name: String): File = File(dir(context), name)

    /** 把相册里的图存成本地文件，返回文件名；失败返回 null。 */
    fun save(context: Context, uri: Uri): String? {
        return try {
            val decoded = decode(context, uri) ?: return null
            val bmp = applyExifRotation(context, uri, decoded)
            val name = "img_${System.currentTimeMillis()}_${(100..999).random()}.jpg"
            FileOutputStream(File(dir(context), name)).use { out ->
                bmp.compress(Bitmap.CompressFormat.JPEG, QUALITY, out)
            }
            bmp.recycle()
            name
        } catch (t: Throwable) {
            android.util.Log.e("ImageStore", "save failed: ${t::class.java.simpleName} ${t.message}", t)
            null
        }
    }

    fun delete(context: Context, name: String?) {
        if (name.isNullOrBlank()) return
        runCatching { File(dir(context), name).delete() }
    }

    fun totalBytes(context: Context): Long =
        dir(context).listFiles()?.sumOf { it.length() } ?: 0L

    private fun decode(context: Context, uri: Uri): Bitmap? {
        // 先只读尺寸。注意 inJustDecodeBounds 模式下 decodeStream 必然返回 null，
        // 所以这里只能判断「流」是否为 null，不能把 decodeStream 的返回值当成结果。
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val probe = context.contentResolver.openInputStream(uri) ?: return null
        probe.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        // 按 2 的幂做采样，先大幅降低解码内存占用，避免大图 OOM
        var sample = 1
        val longEdge = max(bounds.outWidth, bounds.outHeight)
        while (longEdge / (sample * 2) >= MAX_EDGE) sample *= 2

        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        } ?: return null

        val le = max(decoded.width, decoded.height)
        if (le <= MAX_EDGE) return decoded

        val ratio = MAX_EDGE.toFloat() / le
        val w = max(1, (decoded.width * ratio).toInt())
        val h = max(1, (decoded.height * ratio).toInt())
        val scaled = Bitmap.createScaledBitmap(decoded, w, h, true)
        if (scaled !== decoded) decoded.recycle()
        return scaled
    }

    private fun applyExifRotation(context: Context, uri: Uri, bmp: Bitmap): Bitmap {
        val orientation = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                ExifInterface(input).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL
                )
            }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            else -> return bmp
        }
        val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
        if (rotated !== bmp) bmp.recycle()
        return rotated
    }
}
