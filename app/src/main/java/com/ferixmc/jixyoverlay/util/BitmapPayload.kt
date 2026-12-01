package com.ferixmc.jixyoverlay.util

import android.graphics.Bitmap
import java.io.ByteArrayOutputStream

object BitmapPayload {
    fun jpeg(bitmap: Bitmap, maxDimension: Int = 1440, maxBytes: Int = 1_350_000): ByteArray {
        val scale = minOf(1f, maxDimension.toFloat() / maxOf(bitmap.width, bitmap.height))
        val resized = if (scale < 1f) Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt().coerceAtLeast(1), (bitmap.height * scale).toInt().coerceAtLeast(1), true) else bitmap
        try {
            var quality = 84
            var bytes: ByteArray
            do {
                val output = ByteArrayOutputStream()
                resized.compress(Bitmap.CompressFormat.JPEG, quality, output)
                bytes = output.toByteArray()
                quality -= 8
            } while (bytes.size > maxBytes && quality >= 44)
            return bytes
        } finally {
            if (resized !== bitmap && !resized.isRecycled) resized.recycle()
        }
    }
}
