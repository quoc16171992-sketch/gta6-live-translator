package com.live.translator

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.concurrent.Executors

/**
 * Service chạy nền:
 * - Foreground notification để Android không kill
 * - Vòng lặp: chụp màn hình -> Gemini dịch -> hiện overlay, mỗi [intervalMs]
 * - Overlay: bubble kéo thả + panel bản dịch đè lên game
 */
class OverlayService : Service() {

    companion object {
        const val EXTRA_RESULT_CODE = "resultCode"
        const val EXTRA_DATA = "data"
        const val EXTRA_INTERVAL_MS = "intervalMs"
        const val EXTRA_API_KEY = "apiKey"
        const val EXTRA_TARGET_LANG = "targetLang"
    }

    private var projection: MediaProjection? = null
    private var capture: ScreenCapture? = null
    private var handler: Handler? = null
    private var running = false
    private var intervalMs = 5000L
    private var apiKey = ""
    private var targetLang = "Vietnamese"
    private val executor = Executors.newSingleThreadExecutor()

    private var windowManager: WindowManager? = null
    private var overlayView: View? = null
    private var resultText: TextView? = null
    private var statusText: TextView? = null

    private val loop = object : Runnable {
        override fun run() {
            if (!running) return
            translateOnce()
            handler?.postDelayed(this, intervalMs)
        }
    }

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        intervalMs = intent?.getLongExtra(EXTRA_INTERVAL_MS, 5000L) ?: 5000L
        apiKey = intent?.getStringExtra(EXTRA_API_KEY) ?: ""
        targetLang = intent?.getStringExtra(EXTRA_TARGET_LANG) ?: "Vietnamese"

        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, 0) ?: 0
        val data: Intent? = if (Build.VERSION.SDK_INT >= 33) {
            intent?.getParcelableExtra(EXTRA_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION") intent?.getParcelableExtra(EXTRA_DATA)
        }

        if (projection == null && data != null) {
            try {
                val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                projection = mgr.getMediaProjection(resultCode, data)
                capture = ScreenCapture(this, projection!!)
            } catch (e: Exception) {
                android.util.Log.e("OverlayService", "getMediaProjection failed", e)
                stopSelf()
                return START_NOT_STICKY
            }
        }

        try {
            startForegroundNotification()
            createOverlay()
        } catch (e: Exception) {
            android.util.Log.e("OverlayService", "onStartCommand init failed", e)
            stopSelf()
            return START_NOT_STICKY
        }
        if (!running) {
            running = true
            handler = Handler(Looper.getMainLooper())
            handler?.post(loop)
        }
        return START_STICKY
    }

    private fun translateOnce() {
        val cap = capture ?: return
        executor.execute {
            try {
                setStatus("Đang chụp + dịch...")
                val bmp = cap.captureOnce() ?: run { setStatus("Không chụp được màn hình."); return@execute }
                val result = GeminiClient(apiKey).translateBitmap(bmp, targetLang)
                bmp.recycle()
                runOnUi { resultText?.text = result.translated; setStatus("Cập nhật ${System.currentTimeMillis() % 100000}") }
            } catch (e: Exception) {
                runOnUi { setStatus("Lỗi: ${e.message}") }
            }
        }
    }

    private fun runOnUi(block: () -> Unit) {
        Handler(Looper.getMainLooper()).post(block)
    }

    private fun setStatus(msg: String) = runOnUi { statusText?.text = msg }

    private fun startForegroundNotification() {
        try {
            val channelId = "live_translator"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val ch = NotificationChannel(channelId, "Live Translator", NotificationManager.IMPORTANCE_LOW)
                (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(ch)
            }
            val n = Notification.Builder(this, channelId)
                .setContentTitle("Đang dịch trực tiếp")
                .setContentText("Overlay đang chạy trên game")
                .setSmallIcon(android.R.drawable.ic_menu_view)
                .build()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(1, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
            } else {
                startForeground(1, n)
            }
        } catch (e: Exception) {
            android.util.Log.e("OverlayService", "startForeground failed", e)
        }
    }

    private fun createOverlay() {
        if (overlayView != null) return
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = 120
        }

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(0xE6000000.toInt())
                cornerRadius = 24f
            }
            setPadding(24, 16, 24, 16)
        }

        statusText = TextView(this).apply {
            text = "Đang khởi động..."
            setTextColor(0xFFFFC107.toInt())
            textSize = 12f
        }
        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }
        resultText = TextView(this).apply {
            text = "Bản dịch sẽ hiện ở đây..."
            setTextColor(0xFFFFFFFF.toInt())
            textSize = 16f
        }
        scroll.addView(resultText)
        val close = TextView(this).apply {
            text = "⏹ Dừng dịch"
            setTextColor(0xFFFF5252.toInt())
            textSize = 14f
            setOnClickListener { stopSelf() }
        }
        box.addView(statusText)
        box.addView(scroll)
        box.addView(close)
        overlayView = box
        windowManager?.addView(box, params)

        // Kéo thả overlay bằng cách chạm vào status
        statusText?.setOnTouchListener(dragListener(params))
    }

    private fun dragListener(params: WindowManager.LayoutParams): View.OnTouchListener {
        var startX = 0; var startY = 0; var origX = 0; var origY = 0
        return View.OnTouchListener { _, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> { startX = ev.rawX.toInt(); startY = ev.rawY.toInt(); origX = params.x; origY = params.y; true }
                MotionEvent.ACTION_MOVE -> {
                    params.x = origX + (ev.rawX - startX).toInt()
                    params.y = origY + (ev.rawY - startY).toInt()
                    windowManager?.updateViewLayout(overlayView, params); true
                }
                else -> false
            }
        }
    }

    override fun onDestroy() {
        running = false
        handler?.removeCallbacks(loop)
        executor.shutdownNow()
        try { overlayView?.let { windowManager?.removeView(it) } } catch (_: Exception) {}
        try { projection?.stop() } catch (_: Exception) {}
        super.onDestroy()
    }
}
