package com.ferixmc.jixyoverlay.accessibility

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.accessibility.AccessibilityEvent
import java.io.IOException

object ScreenshotBridge {
    @Volatile private var instance: ScreenshotAccessibilityService? = null
    internal fun attach(service: ScreenshotAccessibilityService) { instance = service }
    internal fun detach(service: ScreenshotAccessibilityService) { if (instance === service) instance = null }
    fun request(callback: (Bitmap?, String?) -> Unit) {
        val current = instance
        if (current == null) callback(null, "Aktifkan layanan Jixys pada Pengaturan Aksesibilitas terlebih dahulu.")
        else current.captureLatest(callback)
    }
}

class ScreenshotAccessibilityService : AccessibilityService() {
    private val main = Handler(Looper.getMainLooper())
    override fun onServiceConnected() { super.onServiceConnected(); ScreenshotBridge.attach(this) }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    override fun onDestroy() {
        ScreenshotBridge.detach(this)
        main.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    fun captureLatest(callback: (Bitmap?, String?) -> Unit) {
        val startedAt = System.currentTimeMillis()
        val accepted = performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
        if (!accepted) {
            callback(null, "Android tidak menerima aksi screenshot. Coba lagi setelah layanan Accessibility aktif.")
            return
        }
        var attempts = 0
        val check = object : Runnable {
            override fun run() {
                attempts++
                try {
                    val screenshot = findRecentImage(startedAt)
                    if (screenshot != null) {
                        callback(screenshot, null)
                    } else if (attempts < 9) {
                        main.postDelayed(this, 700)
                    } else {
                        callback(null, "Screenshot tidak ditemukan di Galeri. Perangkat mungkin menampilkan pratinjau sistem tanpa menyimpan gambar. Simpan screenshot, lalu coba lagi.")
                    }
                } catch (e: SecurityException) {
                    callback(null, "Izin membaca gambar belum diberikan. Buka Jixys Overlay dan izinkan akses gambar.")
                } catch (e: Exception) {
                    callback(null, "Gagal membaca screenshot: ${e.message ?: "kesalahan media"}")
                }
            }
        }
        main.postDelayed(check, 900)
    }

    private fun findRecentImage(startedAt: Long): Bitmap? {
        val collection: Uri = if (Build.VERSION.SDK_INT >= 29) MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL) else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DATE_ADDED)
        val selection = "${MediaStore.Images.Media.DATE_ADDED} >= ?"
        val args = arrayOf((startedAt / 1000L).toString())
        contentResolver.query(collection, projection, selection, args, "${MediaStore.Images.Media.DATE_ADDED} DESC")?.use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID))
                val imageUri = Uri.withAppendedPath(collection, id.toString())
                val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                contentResolver.openInputStream(imageUri)?.use { BitmapFactory.decodeStream(it, null, options) }
                if (options.outWidth <= 0 || options.outHeight <= 0) continue
                options.inJustDecodeBounds = false
                var sampleSize = 1
                while (maxOf(options.outWidth, options.outHeight) / sampleSize > 2400) sampleSize *= 2
                options.inSampleSize = sampleSize
                return contentResolver.openInputStream(imageUri)?.use { BitmapFactory.decodeStream(it, null, options) }
            }
        }
        return null
    }
}
