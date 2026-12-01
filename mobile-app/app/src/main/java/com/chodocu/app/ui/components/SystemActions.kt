package com.chodocu.app.ui.components

import android.content.ActivityNotFoundException
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * Mở ứng dụng gọi điện với số đã điền sẵn — người dùng tự bấm gọi nên app không cần quyền CALL_PHONE.
 * Trả về false nếu máy không có ứng dụng gọi điện (ví dụ máy tính bảng).
 */
fun Context.openDialer(phone: String): Boolean = try {
    startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${phone.trim()}")))
    true
} catch (e: ActivityNotFoundException) {
    false
}

/**
 * Tải ảnh từ [imageUrl] (ví dụ ảnh VietQR) và lưu thẳng vào Thư viện ảnh (Pictures/ChoDoCu).
 * Trên Android 10+ (API 29+) không cần xin quyền lưu trữ.
 */
suspend fun Context.saveImageUrlToGallery(imageUrl: String, fileName: String): Boolean = withContext(Dispatchers.IO) {
    try {
        val conn = (URL(imageUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 15_000
            requestMethod = "GET"
        }
        val bytes = try {
            if (conn.responseCode !in 200..299) return@withContext false
            conn.inputStream.use { it.readBytes() }
        } finally {
            conn.disconnect()
        }
        if (bytes.isEmpty()) return@withContext false

        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "$fileName.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/ChoDoCu")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val resolver = contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@withContext false
        resolver.openOutputStream(uri)?.use { out -> out.write(bytes) } ?: return@withContext false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        true
    } catch (_: Exception) {
        false
    }
}
