package com.ferixmc.jixyoverlay.ai

import android.graphics.Bitmap
import com.ferixmc.jixyoverlay.BuildConfig
import com.ferixmc.jixyoverlay.util.BitmapPayload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Base64

object GeminiClient {
    suspend fun generate(prompt: String, image: Bitmap? = null, history: List<Pair<String, String>> = emptyList()): String = withContext(Dispatchers.IO) {
        val key = BuildConfig.GEMINI_API_KEY
        require(key.isNotBlank()) { "Gemini API key belum dikonfigurasi. Isi GEMINI_API_KEY di local.properties lalu build ulang." }
        val contents = JSONArray()
        history.takeLast(12).forEach { (role, text) ->
            contents.put(JSONObject().put("role", if (role == "assistant") "model" else "user").put("parts", JSONArray().put(JSONObject().put("text", text))))
        }
        val parts = JSONArray().put(JSONObject().put("text", prompt.ifBlank { "Jelaskan gambar ini secara ringkas." }))
        if (image != null) {
            val encoded = Base64.getEncoder().encodeToString(BitmapPayload.jpeg(image))
            val inline = JSONObject().put("mimeType", "image/jpeg").put("data", encoded)
            parts.put(JSONObject().put("inlineData", inline))
        }
        contents.put(JSONObject().put("role", "user").put("parts", parts))
        val body = JSONObject().put("contents", contents).put("generationConfig", JSONObject().put("temperature", 0.4).put("maxOutputTokens", 1024))
        val connection = (URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$key").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 45_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        try {
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val response = (if (status in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                val detail = runCatching { JSONObject(response).optJSONObject("error")?.optString("message") }.getOrNull()
                throw IllegalStateException(detail?.takeIf { it.isNotBlank() } ?: "Gemini API mengembalikan HTTP $status")
            }
            val candidates = JSONObject(response).optJSONArray("candidates") ?: JSONArray()
            val responseParts = candidates.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts") ?: JSONArray()
            val answer = buildString {
                for (i in 0 until responseParts.length()) append(responseParts.optJSONObject(i)?.optString("text").orEmpty())
            }.trim()
            answer.ifBlank { "Gemini tidak memberikan jawaban teks." }
        } finally {
            connection.disconnect()
        }
    }
}
