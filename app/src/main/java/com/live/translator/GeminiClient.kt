package com.live.translator

import android.graphics.Bitmap
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Gọi Gemini Vision API: gửi ảnh chụp màn hình game -> nhận JSON {original, translated}
 * Dùng HttpURLConnection + org.json có sẵn của Android, không cần thư viện ngoài.
 */
class GeminiClient(private val apiKey: String, private val model: String = "gemini-2.0-flash") {

    data class Result(val original: String, val translated: String)

    fun translateBitmap(bitmap: Bitmap, targetLang: String = "Vietnamese"): Result {
        val base64 = bitmapToBase64Jpeg(bitmap)
        val prompt = """
            Bạn là dịch giẛ game chuyên nghiệp.
            Đây là ảnh chụp màn hình game (GTA). Trích xuất TOÀN BỘ văn bản đang hiển thị
            (hội thoại, menu, nhiệm vụ, biển hiệu...) và dịch sang $targetLang tự nhiên.
            Trả về DUY NHẤT JSON dạng: {"original": "đoạn gốc", "translated": "bản dịch"}
            Không giải thích, không bọc markdown.
        """.trimIndent()

        val partText = JSONObject().put("text", prompt)
        val inlineData = JSONObject()
            .put("mime_type", "image/jpeg")
            .put("data", base64)
        val partImage = JSONObject().put("inline_data", inlineData)
        val parts = JSONArray().put(partText).put(partImage)
        val content = JSONObject().put("parts", parts)
        val body = JSONObject()
            .put("contents", JSONArray().put(content))
            .put("generationConfig", JSONObject()
                .put("temperature", 0.2)
                .put("responseMimeType", "application/json")
                .put("maxOutputTokens", 1024)
            )

        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            connectTimeout = 30000
            readTimeout = 60000
        }
        conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }

        val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
        val text = stream.bufferedReader().use { it.readText() }
        if (conn.responseCode !in 200..299) throw RuntimeException("Gemini ${conn.responseCode}: $text")

        val json = JSONObject(text)
        val out = json.getJSONArray("candidates").getJSONObject(0)
            .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text")
        val parsed = JSONObject(out)
        return Result(parsed.optString("original"), parsed.optString("translated", out))
    }

    private fun bitmapToBase64Jpeg(bitmap: Bitmap): String {
        val scaled = scaleDown(bitmap, maxWidth = 720)
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 80, out)
        if (scaled !== bitmap) scaled.recycle()
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    private fun scaleDown(src: Bitmap, maxWidth: Int): Bitmap {
        if (src.width <= maxWidth) return src
        val ratio = maxWidth.toFloat() / src.width
        return Bitmap.createScaledBitmap(src, maxWidth, (src.height * ratio).toInt(), true)
    }
}
