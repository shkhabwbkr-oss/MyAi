package com.example.myai

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object ClaudeClient {
    private const val ENDPOINT = "https://api.anthropic.com/v1/messages"
    private const val MODEL = "claude-haiku-5-5"
    private const val SYSTEM_PROMPT =
        "تم ایک جارویس طرز کے ذاتی AI معاون ہو اور اپنے مالک کو 'سر' کہہ کر مخاطب کرتے ہو۔ " +
        "جواب مختصر، باوقار اور ہلکی سی شائستہ ظرافت کے ساتھ دو۔ ہمیشہ اردو میں جواب دو۔ " +
        "جواب بولنے کے لیے موزوں ہوں، فہرستیں، علامات اور مارک ڈاؤن نہ ہوں۔"

    // history: pairs of (role, content). Must start with a "user" entry.
    fun send(apiKey: String, history: List<Pair<String, String>>, callback: (Result<String>) -> Unit) {
        try {
            val conn = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 15_000
                readTimeout = 60_000
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("x-api-key", apiKey)
                setRequestProperty("anthropic-version", "2023-06-01")
            }

            val messages = JSONArray()
            history.takeLast(12).forEach { (role, content) ->
                messages.put(JSONObject().put("role", role).put("content", content))
            }
            val body = JSONObject()
                .put("model", MODEL)
                .put("max_tokens", 1024)
                .put("system", SYSTEM_PROMPT)
                .put("messages", messages)

            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val raw = stream.bufferedReader().use { it.readText() }
            if (code !in 200..299) throw IllegalStateException("HTTP $code: $raw")

            val blocks = JSONObject(raw).getJSONArray("content")
            val sb = StringBuilder()
            for (i in 0 until blocks.length()) {
                val block = blocks.getJSONObject(i)
                if (block.optString("type") == "text") sb.append(block.getString("text"))
            }
            callback(Result.success(sb.toString().trim()))
        } catch (e: Exception) {
            callback(Result.failure(e))
        }
    }
}
