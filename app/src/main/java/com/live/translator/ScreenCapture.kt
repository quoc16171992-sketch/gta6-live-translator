package com.live.translator

import android.content.Context
import android.graphics.Bitmap
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.view.WindowManager

/**
 * Chụp màn hình bằng MediaProjection (cần user cấp quyền 1 lần trong MainActivity).
 * Lấy 1 frame mới nhất từ ImageReader rồi trả Bitmap, sau đó đóng virtual display.
 */
class ScreenCapture(context: Context, private val projection: MediaProjection) {

    private val appContext = context.applicationContext

    fun captureOnce(): Bitmap? {
        val wm = appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getMetrics(metrics)
        val w = metrics.widthPixels
        val h = metrics.heightPixels
        val density = metrics.densityDpi

        val reader = ImageReader.newInstance(w, h, android.graphics.PixelFormat.RGBA_8888, 2)
        var virtualDisplay: VirtualDisplay? = null
        var result: Bitmap? = null

        return try {
            virtualDisplay = projection.createVirtualDisplay(
                "LiveTranslator", w, h, density,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface, null, Handler(Looper.getMainLooper())
            )
            var image = reader.acquireLatestImage()
            if (image == null) {
                Thread.sleep(600)
                image = reader.acquireLatestImage()
            }
            if (image == null || image.planes.isEmpty()) return null
            val plane = image.planes[0]
            val buffer = plane.buffer
            val pixelStride = plane.rowStride
            val rowPadding = pixelStride - w * 4
            val bmp = try {
                Bitmap.createBitmap(w + rowPadding / 4, h, Bitmap.Config.ARGB_8888)
            } catch (e: Exception) { image.close(); return null }
            bmp.copyPixelsFromBuffer(buffer)
            image.close()
            result = if (rowPadding == 0) bmp else Bitmap.createBitmap(bmp, 0, 0, w, h)
            if (result !== bmp) bmp.recycle()
            result
        } catch (e: Exception) {
            null
        } finally {
            virtualDisplay?.release()
            reader.close()
        }
    }
}
