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

class MainActivity : Activity() {

    private lateinit var prefs: SharedPreferences
    private lateinit var keyInput: EditText
    private lateinit var intervalSpinner: Spinner
    private lateinit var status: TextView
    private var pendingSeconds = 5L

    companion object {
        private const val REQ_CAPTURE = 1001
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("translator", MODE_PRIVATE)

        val root = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(40, 60, 40, 40)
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

        root.addView(label("GTA 6 Cloud - Live Translator"))
        root.addView(label("1) Gemini API key (aistudio.google.com/apikey)"))
        keyInput = EditText(this).apply { setText(prefs.getString("api_key", "")) }
        root.addView(keyInput)

        root.addView(label("2) Tu dich moi bao lau? (khuyen 5 giay)"))
        intervalSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity,
                android.R.layout.simple_spinner_item, listOf("3 giay", "5 giay", "8 giay", "10 giay"))
        }
        root.addView(intervalSpinner)

        root.addView(button("3) Cap quyen hien overlay") { requestOverlayPermission() })
        root.addView(button("Bat dau dich truc tiep") { startTranslator() })
        root.addView(button("Dung") {
            stopService(Intent(this, OverlayService::class.java))
            status.text = "Da dung."
        })

        status = TextView(this).apply { text = ""; setPadding(0, 24, 0, 0) }
        root.addView(status)
        root.addView(label("Luu y: Android se hoi quyen chup man hinh 1 lan. Game cloud co the chan chup (anh den) tuy dich vu. Do tre 2-4s la binh thuong."))
        setContentView(root)
    }

    private fun requestOverlayPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        } else {
            status.text = "Da co quyen overlay."
        }
    }

    private fun startTranslator() {
        val key = keyInput.text.toString().trim()
        if (key.isEmpty()) { status.text = "Nhap API key truoc."; return }
        prefs.edit().putString("api_key", key).apply()

        val seconds = when (intervalSpinner.selectedItemPosition) {
            0 -> 3L; 1 -> 5L; 2 -> 8L; else -> 10L
        }

        val mgr = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        pendingSeconds = seconds
        startActivityForResult(mgr.createScreenCaptureIntent(), REQ_CAPTURE)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_CAPTURE) {
            if (resultCode != RESULT_OK || data == null) {
                status.text = "Ban tu choi quyen chup man hinh."
                return
            }
            val svc = Intent(this, OverlayService::class.java).apply {
                putExtra(OverlayService.EXTRA_RESULT_CODE, resultCode)
                putExtra(OverlayService.EXTRA_DATA, data)
                putExtra(OverlayService.EXTRA_INTERVAL_MS, pendingSeconds * 1000)
                putExtra(OverlayService.EXTRA_API_KEY, prefs.getString("api_key", ""))
                putExtra(OverlayService.EXTRA_TARGET_LANG, "Vietnamese")
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(svc)
            } else {
                startService(svc)
            }
            status.text = "Dang chay. Mo game cloud len - ban dich se hien o goc man hinh."
        }
    }
}
