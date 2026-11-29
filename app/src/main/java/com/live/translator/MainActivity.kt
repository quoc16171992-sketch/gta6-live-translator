package com.live.translator

import android.app.Activity
import android.content.Intent
import android.content.SharedPreferences
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.Spinner
import android.widget.TextView

/**
 * Màn hình cài đặt:
 * 1. Nhập Gemini API key
 * 2. Chọn khoảng tự dịch (giây)
 * 3. Xin quyền SYSTEM_ALERT_WINDOW + MediaProjection (chụp màn hình)
 * 4. Bắt đầu OverlayService
 */
class MainActivity : Activity() {

    private lateinit var prefs: SharedPreferences
    private lateinit var keyInput: EditText
    private lateinit var intervalSpinner: Spinner
    private lateinit var status: TextView

    companion object {
        private const val REQ_CAPTURE = 1001
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            initUI(savedInstanceState)
        } catch (e: Exception) {
            android.util.Log.e("MainActivity", "onCreate failed", e)
            try {
                val tv = android.widget.TextView(this)
                tv.text = "Lỗi khởi tạo app: ${e.message}\n\nHãy gỡ và cài lại bản mới nhất."
                setContentView(tv)
            } catch (_: Exception) { /* ignore */ }
        }
    }

    private fun initUI(savedInstanceState: Bundle?) {
        prefs = getSharedPreferences("translator", MODE_PRIVATE)

        val root = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(40, 60, 40, 40)
            // fill screen
            layoutParams = android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT
            )
        }

        fun label(text: String) = TextView(this).apply {
            this.text = text; textSize = 15f
            setPadding(0, 20, 0, 8)
        }
        fun button(text: String, onClick: () -> Unit) = Button(this).apply {
            this.text = text; setPadding(0, 16, 0, 16)
            setOnClickListener { onClick() }
        }

        root.addView(label("🎮 GTA 6 Cloud — Live Translator"))
        root.addView(label("1) Gemini API key (aistudio.google.com/apikey)"))
        keyInput = EditText(this).apply { setText(prefs.getString("api_key", "")) }
        root.addView(keyInput)

        root.addView(label("2) Tự dịch mỗi bao lâu? (khuyên 5 giây)"))
        intervalSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity,
                android.R.layout.simple_spinner_item, listOf("3 giây", "5 giây", "8 giây", "10 giây"))
        }
        root.addView(intervalSpinner)

        root.addView(button("3) Cấp quyền hiện overlay") { requestOverlayPermission() })
        root.addView(button("▶ Bắt đầu dịch trực tiếp") { startTranslator() })
        root.addView(button("⏹ Dừng") {
            stopService(Intent(this, OverlayService::class.java))
            status?.text = "Đã dừng."
        })

        status = TextView(this).apply { text = ""; setPadding(0, 24, 0, 0) }
        root.addView(status)
        root.addView(label("Lưu ý: Android sẽ hỏi quyền chụp màn hình 1 lần. Game cloud có thể chặn chụp (ảnh đen) tuỳ dịch vụ. Độ trễ 2-4s là bình thường."))
        setContentView(root)
    }

    private fun requestOverlayPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        } else {
            status.text = "Đã có quyền overlay."
        }
    }

    private fun startTranslator() {
        val key = keyInput.text.toString().trim()
        if (key.isEmpty()) { status.text = "Nhập API key trước."; return }
        prefs.edit().putString("api_key", key).apply()

        val seconds = when (intervalSpinner.selectedItemPosition) {
            0 -> 3L; 1 -> 5L; 2 -> 8L; else -> 10L
        }

        try {
            val mgr = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            pendingSeconds = seconds
            startActivityForResult(mgr.createScreenCaptureIntent(), REQ_CAPTURE)
        } catch (e: Exception) {
            android.util.Log.e("MainActivity", "createScreenCaptureIntent failed", e)
            status.text = "Lỗi mở hộp thoại chụp màn hình: ${e.message}"
        }
    }

    private var pendingSeconds = 5L

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_CAPTURE) {
            if (resultCode != RESULT_OK || data == null) {
                status.text = "Bạn từ chối quyền chụp màn hình."
                return
            }
            val svc = Intent(this, OverlayService::class.java).apply {
                putExtra(OverlayService.EXTRA_RESULT_CODE, resultCode)
                putExtra(OverlayService.EXTRA_DATA, data)
                putExtra(OverlayService.EXTRA_INTERVAL_MS, pendingSeconds * 1000)
                putExtra(OverlayService.EXTRA_API_KEY, prefs.getString("api_key", ""))
                putExtra(OverlayService.EXTRA_TARGET_LANG, "Vietnamese")
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(svc)
                } else {
                    startService(svc)
                }
            } catch (e: Exception) {
                android.util.Log.e("MainActivity", "startForegroundService failed", e)
                status.text = "Lỗi khởi động service: ${e.message}"
                return
            }
            status.text = "Đang chạy. Mở game cloud lên — bản dịch sẽ hiện ở góc màn hình."
        }
    }
}
