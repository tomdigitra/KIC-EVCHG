package com.tompark.evcharge

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayOutputStream

object ImageUtil {

    /** 사진을 maxSide 이하로 줄여 읽고, EXIF 방향대로 바로 세운다. */
    fun load(context: Context, uri: Uri, maxSide: Int = 2000): Bitmap {
        val cr = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bmp = cr.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, opts) }
            ?: error("사진을 읽을 수 없습니다")

        val rotation = cr.openInputStream(uri).use { s ->
            if (s == null) 0 else when (ExifInterface(s).getAttributeInt(
                ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        }
        if (rotation == 0) return bmp
        val m = Matrix().apply { postRotate(rotation.toFloat()) }
        return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
    }

    /** 지정 영역을 잘라 긴 변이 targetSide가 되도록 확대/축소한다. */
    fun crop(src: Bitmap, box: KwhParser.Box, targetSide: Int = 1200): Bitmap {
        val cut = Bitmap.createBitmap(src, box.left, box.top, box.width, box.height)
        val scale = targetSide.toFloat() / maxOf(cut.width, cut.height)
        return Bitmap.createScaledBitmap(cut, (cut.width * scale).toInt(), (cut.height * scale).toInt(), true)
    }

    /** 업로드용 JPEG (긴 변 1600px, 품질 85). */
    fun toJpeg(src: Bitmap, maxSide: Int = 1600, quality: Int = 88): ByteArray {
        val scale = maxSide.toFloat() / maxOf(src.width, src.height)
        val bmp = if (scale < 1f)
            Bitmap.createScaledBitmap(src, (src.width * scale).toInt(), (src.height * scale).toInt(), true)
        else src
        return ByteArrayOutputStream().use { out ->
            bmp.compress(Bitmap.CompressFormat.JPEG, quality, out)
            out.toByteArray()
        }
    }
}
