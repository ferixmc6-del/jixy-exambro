package com.ferixmc.jixyoverlay.ai

import android.graphics.Bitmap
import com.ferixmc.jixyoverlay.BuildConfig
import com.ferixmc.jixyoverlay.util.BitmapPayload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Base64

object GroqClient {
    private const val ENDPOINT = "https://api.groq.com/openai/v1/chat/completions"
    private const val MODEL = "qwen/qwen3.8-27b"

    suspend fun generate(
        prompt: String,
        image: Bitmap? = null,
        history: List<Pair<String, String>> = emptyList()
    ): String = withContext(Dispatchers.IO) {
        val key = BuildConfig.GROQ_API_KEY
        require(key.isNotBlank()) {
            "Kunci API Groq belum dikonfigurasi. Isi GROQ_API_KEY di local.properties atau environment lalu build ulang."
        }

        val messages = JSONArray()
        history.takeLast(12).forEach { (role, text) ->
            val normalizedRole = if (role.equals("assistant", ignoreCase = true)) "assistant" else "user"
            messages.put(JSONObject().put("role", normalizedRole).put("content", text))
        }

        val userContent = JSONArray().put(
            JSONObject()
                .put("type", "text")
                .put("text", prompt.ifBlank { "Jelaskan gambar ini secara ringkas." })
        )
        if (image != null) {
            val encoded = Base64.getEncoder().encodeToString(BitmapPayload.jpeg(image))
            userContent.put(
                JSONObject()
                    .put("type", "image_url")
                    .put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$encoded"))
            )
        }
        messages.put(JSONObject().put("role", "user").put("content", userContent))

        val payload = JSONObject()
            .put("model", MODEL)
            .put("messages", messages)
            .put("temperature", 0.4)
            .put("max_completion_tokens", 1024)
            .toString()
            .toByteArray(Charsets.UTF_8)

        val endpoint = URL(ENDPOINT)
        val maxRetries = 2
        for (attempt in 0..maxRetries) {
            val connection = (endpoint.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 20_000
                readTimeout = 45_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Authorization", "Bearer $key")
            }
            var retryDelayMillis: Long? = null
            val answer = try {
                connection.outputStream.use { it.write(payload) }
                val status = connection.responseCode
                val response = (if (status in 200..299) connection.inputStream else connection.errorStream)
                    ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                if (status !in 200..299) {
                    val detail = runCatching {
                        JSONObject(response).optJSONObject("error")?.optString("message")
                    }.getOrNull()
                    if ((status == 429 || status in 500..599) && attempt < maxRetries) {
                        retryDelayMillis = connection.getHeaderField("Retry-After")
                            ?.toLongOrNull()
                            ?.coerceIn(1L, 10L)
                            ?.times(1_000L)
                            ?: (1_000L * (1L shl attempt))
                        null
                    } else {
                        throw IllegalStateException(
                            detail?.takeIf { it.isNotBlank() }
                                ?: "Groq API mengembalikan HTTP $status"
                        )
                    }
                } else {
                    val choices = JSONObject(response).optJSONArray("choices") ?: JSONArray()
                    val content = choices.optJSONObject(0)
                        ?.optJSONObject("message")
                        ?.opt("content")
                    when (content) {
                        is String -> content.trim().ifBlank { "Groq tidak memberikan jawaban teks." }
                        is JSONArray -> buildString {
                            for (i in 0 until content.length()) {
                                val part = content.optJSONObject(i)
                                if (part?.optString("type") == "text") append(part.optString("text"))
                            }
                        }.trim().ifBlank { "Groq tidak memberikan jawaban teks." }
                        else -> "Groq tidak memberikan jawaban teks."
                    }
                }
            } finally {
                connection.disconnect()
            }
            if (answer != null) return@withContext answer
            delay(retryDelayMillis ?: 1_000L)
        }
        throw IllegalStateException("Groq sementara sibuk setelah beberapa percobaan. Silakan coba lagi nanti.")
    }
}
