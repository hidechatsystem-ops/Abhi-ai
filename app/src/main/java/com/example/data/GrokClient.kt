package com.example.data

import android.graphics.Bitmap
import android.util.Base64
import com.example.BuildConfig
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

/** Error returned by the Grok (xAI) API. */
class GrokApiException(val statusCode: Int, val detail: String) :
    Exception("Grok API error $statusCode: $detail")

/**
 * Minimal client for the Grok (xAI) Responses API with live web search.
 * The API key comes from GROK_API_KEY in the .env file (BuildConfig.GROK_API_KEY).
 */
class GrokClient {

    companion object {
        private const val BASE_URL = "https://api.grok.com/v1"
        const val CHAT_MODEL = "grok-4.7"
        const val IMAGE_MODEL = "grok-imagine-image"
        private val JSON = "application/json".toMediaType()

        val apiKey: String get() = BuildConfig.GROK_API_KEY.trim()
        val isConfigured: Boolean get() = apiKey.isNotEmpty()
    }

    private val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    data class Turn(val role: String, val text: String)

    private fun bitmapToDataUrl(bitmap: Bitmap): String {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
        return "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    /**
     * Streams a reply. [onDelta] receives the full text so far and the sources collected so far.
     * Must be called from a background (IO) thread.
     */
    suspend fun streamChat(
        systemInstruction: String,
        history: List<Turn>,
        userText: String,
        image: Bitmap?,
        onDelta: suspend (String, List<GroundingSource>) -> Unit
    ): Pair<String, List<GroundingSource>> {
        val input = JSONArray()
        input.put(JSONObject().put("role", "system").put("content", systemInstruction))
        history.forEach { turn ->
            input.put(
                JSONObject()
                    .put("role", if (turn.role == "model") "assistant" else "user")
                    .put("content", turn.text)
            )
        }
        val userContent: Any = if (image != null) {
            JSONArray()
                .put(JSONObject().put("type", "input_image").put("image_url", bitmapToDataUrl(image)))
                .put(JSONObject().put("type", "input_text").put("text", userText))
        } else {
            userText
        }
        input.put(JSONObject().put("role", "user").put("content", userContent))

        val body = JSONObject()
            .put("model", CHAT_MODEL)
            .put("input", input)
            .put("stream", true)
            .put("store", false)
            .put("tools", JSONArray().put(JSONObject().put("type", "web_search")))

        val request = Request.Builder()
            .url("$BASE_URL/responses")
            .header("Authorization", "Bearer $apiKey")
            .header("Accept", "text/event-stream")
            .post(body.toString().toRequestBody(JSON))
            .build()

        val text = StringBuilder()
        val sources = linkedMapOf<String, GroundingSource>()

        fun addCitation(obj: JSONObject?) {
            if (obj == null) return
            val url = obj.optString("url").takeIf { it.startsWith("http") } ?: return
            val title = obj.optString("title").takeIf { it.isNotBlank() } ?: url
            sources[url] = GroundingSource(title = title, url = url)
        }

        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw GrokApiException(response.code, extractError(response.body?.string().orEmpty()))
            }
            val source = response.body?.source() ?: throw GrokApiException(response.code, "Empty response")
            while (true) {
                currentCoroutineContext().ensureActive()
                val line = source.readUtf8Line() ?: break
                if (!line.startsWith("data:")) continue
                val data = line.removePrefix("data:").trim()
                if (data.isEmpty() || data == "[DONE]") continue
                val event = runCatching { JSONObject(data) }.getOrNull() ?: continue
                when (event.optString("type")) {
                    "response.output_text.delta" -> {
                        val delta = event.optString("delta")
                        if (delta.isNotEmpty()) {
                            text.append(delta)
                            onDelta(text.toString(), sources.values.toList())
                        }
                    }
                    "response.output_text.annotation.added" -> {
                        addCitation(event.optJSONObject("annotation"))
                        onDelta(text.toString(), sources.values.toList())
                    }
                    "response.completed" -> {
                        val output = event.optJSONObject("response")?.optJSONArray("output")
                        if (output != null) {
                            for (i in 0 until output.length()) {
                                val contents = output.optJSONObject(i)?.optJSONArray("content") ?: continue
                                for (j in 0 until contents.length()) {
                                    val ann = contents.optJSONObject(j)?.optJSONArray("annotations") ?: continue
                                    for (k in 0 until ann.length()) addCitation(ann.optJSONObject(k))
                                }
                            }
                        }
                    }
                    "error", "response.failed" -> {
                        val err = event.optJSONObject("error")
                            ?: event.optJSONObject("response")?.optJSONObject("error")
                        throw GrokApiException(500, err?.optString("message").orEmpty().ifBlank { data })
                    }
                }
            }
        }
        if (sources.isNotEmpty()) onDelta(text.toString(), sources.values.toList())
        return text.toString() to sources.values.toList()
    }

    /** Generates one image and returns its bytes. Must be called from a background thread. */
    fun generateImage(prompt: String): ByteArray {
        val body = JSONObject()
            .put("model", IMAGE_MODEL)
            .put("prompt", prompt)
            .put("n", 1)
            .put("response_format", "b64_json")
        val request = Request.Builder()
            .url("$BASE_URL/images/generations")
            .header("Authorization", "Bearer $apiKey")
            .post(body.toString().toRequestBody(JSON))
            .build()
        http.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw GrokApiException(response.code, extractError(raw))
            val item = JSONObject(raw).optJSONArray("data")?.optJSONObject(0)
                ?: throw GrokApiException(response.code, "No image returned")
            val b64 = item.optString("b64_json")
            if (b64.isNotBlank()) return Base64.decode(b64, Base64.DEFAULT)
            val url = item.optString("url")
            if (url.startsWith("http")) {
                http.newCall(Request.Builder().url(url).build()).execute().use { img ->
                    val bytes = img.body?.bytes()
                    if (img.isSuccessful && bytes != null) return bytes
                }
            }
            throw GrokApiException(response.code, "No image returned")
        }
    }

    private fun extractError(raw: String): String {
        val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return raw.take(300)
        val err = obj.opt("error")
        return when (err) {
            is JSONObject -> err.optString("message", raw)
            is String -> err
            else -> obj.optString("message", raw)
        }.take(300)
    }
}
