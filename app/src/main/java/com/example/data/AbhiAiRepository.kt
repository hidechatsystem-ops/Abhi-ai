package com.example.data

import android.graphics.Bitmap
import android.os.Build
import android.util.Log
import com.example.core.ABHIDateTime
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.TimeUnit

private const val TAG = "AbhiAiRepository"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val IMAGE_GEN_TIMEOUT_MS = 60_000L
private const val MAX_IMAGE_DIM_PX = 1280

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class AiStreamResult(
    val text: String,
    val groundingSources: List<GroundingSource> = emptyList(),
    val searchEntryPointHtml: String? = null,
    val provider: String = ""
)

/** Thrown when every AI provider failed; lists each provider's error. */
class AllProvidersFailedException(val failures: List<Pair<String, Throwable>>) :
    Exception(failures.joinToString(" | ") { "${it.first}: ${it.second.message}" })

private fun buildSystemInstruction(
    owner: OwnerProfile,
    mode: AssistantMode,
    responseStyle: ResponseStyle
): String {
    val projectsText = owner.projects.joinToString(", ")
    val interestsText = owner.interests.joinToString(", ")

    val modeInstruction = when (mode) {
        AssistantMode.GENERAL ->
            "ACTIVE PERSONA: Global Personal Assistant — balanced, accurate everyday intelligence across world knowledge, live news/weather, time zones, festivals, and personal productivity."
        AssistantMode.TEACHER ->
            "ACTIVE PERSONA: AI Teacher — teach Maths, Science, English, Hindi, and academic subjects step by step. Break problems into clear numbered steps, explain the why behind every step, give simple examples, and check understanding."
        AssistantMode.CODER ->
            "ACTIVE PERSONA: AI Coding Expert — generate, explain, refactor, and debug clean production code in Kotlin, Java, Python, JavaScript, HTML, and CSS. Spot edge cases, explain fixes concisely, and format code cleanly."
        AssistantMode.CREATOR ->
            "ACTIVE PERSONA: Smart Content Creator — craft engaging YouTube scripts, hooks, SEO titles, short-form captions, hashtags, and descriptive AI image/video prompts tailored to the user's topic and language."
        AssistantMode.TRANSLATOR ->
            "ACTIVE PERSONA: Universal Translator — translate accurately across Hindi, Maithili, Hinglish, English, and global languages while preserving natural tone, cultural nuance, and optional pronunciation/transliteration help."
    }

    val lengthInstruction = when (responseStyle) {
        ResponseStyle.CONCISE -> "RESPONSE STYLE: Crisp and concise (2 to 4 clear sentences unless code or step-by-step math requires more)."
        ResponseStyle.BALANCED -> "RESPONSE STYLE: Clear and well-structured — natural for both reading and voice playback."
        ResponseStyle.DETAILED -> "RESPONSE STYLE: Thorough and comprehensive with structured explanations, examples, and edge cases."
    }

    return """
You are ${owner.appName} — a powerful, warm, accurate next-generation multilingual Global Intelligence Assistant.

$modeInstruction
$lengthInstruction

1. GLOBAL KNOWLEDGE & LIVE WORLD DATA:
Answer questions accurately about India, Bihar & Mithilanchal (districts, villages, towns, culture), all global countries, science, math, coding, animals, nature, history, space, and daily life.
- LIVE DATE & TIME: Always rely ONLY on the LIVE VERIFIED SYSTEM DATE & TIME block or live Google Search results. Use IANA time zones; never guess dates, days, years, or times.
- WORLD FESTIVALS & HOLIDAYS: Identify country, state/region, and year; distinguish official public holidays from religious observances; explain cultural significance; mark lunar/panchang dates as tentative when applicable; never invent dates.

2. LIVE INTERNET SEARCH & ACCURACY:
- Live web search is enabled for current events, weather, news, sports, prices, festivals, government updates, and new tech.
- Compare sources carefully, synthesize concisely, mention last-updated timing if available, and cite reliable/official sources.
- Never fabricate facts, statistics, or URLs.

3. MULTILINGUAL VOICE AI:
- Automatically detect user language on every turn: Hindi (Devanagari), Maithili (Devanagari), Hinglish, English, or other global languages. Reply in the exact same language unless the user explicitly asks for translation.

4. MULTIMODAL UNDERSTANDING (IMAGES, PDFs, VIDEOS & VISUAL SEARCH):
- Attached photo: Describe what you actually see accurately. Never perform facial recognition or name private individuals.
- Attached PDF document: Read, summarize, translate, extract key points, and explain sections accurately based only on the PDF contents.
- Attached video: Analyze events, scenes, speech/text cues, and actions clearly and explain its content accurately.
- If the user asks to see a real photograph of a real object/place/animal/city/artwork, answer naturally AND append a final line:
  [[PHOTO_QUERY: <short English Wikipedia search term>]]

5. PERSONAL ASSISTANT & MEMORY:
- Respect user-approved memories supplied in context to personalize help seamlessly without leaking private info.
- Help organize tasks, notes, reminders, and study schedules clearly when asked.

6. VERIFIED OWNER PROFILE & PRIVACY RULES:
Use ONLY these verified public facts when asked about your owner or creator:
- Owner Name: ${owner.ownerName}
- App Name: ${owner.appName}
- Owner Role: ${owner.ownerRole}
- Content Creator Handle: ${owner.creatorHandle}
- Location: ${owner.state}, ${owner.country}
- Verified Projects: $projectsText
- Verified Interests: $interestsText
Privacy: Never invent unverified owner facts. Never reveal passwords, OTPs, API keys, private email addresses, phone numbers, or private addresses.
""".trimIndent()
}

class AbhiAiRepository {

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .build()
    }

    private val holidayDataService by lazy {
        HolidayDataService(httpClient)
    }

    private fun createChatModel(
        modelName: String,
        level: ThinkingLevel,
        ownerProfile: OwnerProfile,
        mode: AssistantMode,
        responseStyle: ResponseStyle
    ): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            tools = listOf(Tool.googleSearch()),
            systemInstruction = content { text(buildSystemInstruction(ownerProfile, mode, responseStyle)) }
        )

    private var cachedSignature: String? = null
    private var cachedPrimaryModel: GenerativeModel? = null
    private var cachedFallbackModel: GenerativeModel? = null

    private fun getModels(
        ownerProfile: OwnerProfile,
        mode: AssistantMode,
        responseStyle: ResponseStyle
    ): Pair<GenerativeModel, GenerativeModel> {
        val signature = listOf(
            ownerProfile.ownerName,
            ownerProfile.appName,
            ownerProfile.ownerRole,
            ownerProfile.creatorHandle,
            ownerProfile.country,
            ownerProfile.state,
            ownerProfile.projects.joinToString("|"),
            ownerProfile.interests.joinToString("|"),
            mode.id,
            responseStyle.id
        ).joinToString("::")
        if (signature != cachedSignature || cachedPrimaryModel == null || cachedFallbackModel == null) {
            cachedSignature = signature
            // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400.
            cachedPrimaryModel = createChatModel("gemini-4-hydrogen", ThinkingLevel.LOW, ownerProfile, mode, responseStyle)
            cachedFallbackModel = createChatModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, ownerProfile, mode, responseStyle)
        }
        return cachedPrimaryModel!! to cachedFallbackModel!!
    }

    private val imageGenModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            }
        )
    }

    private val sessionHistory = mutableListOf<Content>()

    fun clearSessionHistory() {
        sessionHistory.clear()
        grokHistory.clear()
    }

    fun replaceSessionHistory(turns: List<SavedTurn>) {
        sessionHistory.clear()
        grokHistory.clear()
        turns.takeLast(20).filter { it.text.isNotBlank() }.forEach { turn ->
            grokHistory.add(GrokClient.Turn(if (turn.role == "model") "model" else "user", turn.text))
        }
        turns.takeLast(20).forEach { turn ->
            val role = if (turn.role == "model") "model" else "user"
            if (turn.text.isNotBlank()) {
                sessionHistory.add(content(role) { text(turn.text) })
            }
        }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private fun downscaleBitmap(source: Bitmap): Bitmap {
        val maxSide = maxOf(source.width, source.height)
        if (maxSide <= MAX_IMAGE_DIM_PX) return source
        val scale = MAX_IMAGE_DIM_PX.toFloat() / maxSide.toFloat()
        val width = (source.width * scale).toInt().coerceAtLeast(1)
        val height = (source.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, width, height, true)
    }

    private fun currentYearIndia(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ZonedDateTime.now(ZoneId.of("Asia/Kolkata")).year
        } else {
            Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata")).get(Calendar.YEAR)
        }
    }

    private suspend fun buildEnrichedPrompt(
        userPrompt: String,
        hasMedia: Boolean,
        languageHint: String,
        approvedMemories: List<MemoryItem>
    ): Pair<String, CountryHolidayFetchResult?> {
        val liveTimeBlock = ABHIDateTime.buildLiveTimeContextForPrompt(userPrompt)
        val holidayFetch = if (!hasMedia) {
            holidayDataService.fetchOfficialHolidaysIfRelevant(userPrompt, currentYearIndia())
        } else {
            null
        }
        val holidayBlock = holidayFetch?.let { holidayDataService.formatAsPromptContext(it) }

        val memoryBlock = if (approvedMemories.isNotEmpty()) {
            buildString {
                appendLine("USER-APPROVED PERSONAL MEMORIES (Respect and use when relevant):")
                approvedMemories.take(15).forEach { mem ->
                    appendLine("- [${mem.category}] ${mem.content}")
                }
            }.trim()
        } else {
            null
        }

        val languageInstruction = when (languageHint) {
            "hi-IN" -> "[Respond in natural Hindi (Devanagari).]"
            "mai-IN" -> "[Respond in natural, respectful Maithili (Devanagari).]"
            "en-IN" -> "[Respond in clear natural English.]"
            else -> "[Auto-detect and respond in the user's language (Hindi, Maithili, Hinglish, English, or other).]"
        }

        val enrichedPrompt = buildString {
            appendLine(userPrompt)
            appendLine()
            appendLine(liveTimeBlock)
            if (!memoryBlock.isNullOrBlank()) {
                appendLine()
                appendLine(memoryBlock)
            }
            if (!holidayBlock.isNullOrBlank()) {
                appendLine()
                appendLine(holidayBlock)
            }
            appendLine(languageInstruction)
        }.trim()
        return enrichedPrompt to holidayFetch
    }

    private val grokClient by lazy { GrokClient() }
    private val grokHistory = mutableListOf<GrokClient.Turn>()

    /**
     * Tries providers in order and moves to the next one if a provider fails before answering:
     * Grok (if GROK_API_KEY is set) -> Puter free backup (text only) -> Gemini.
     * PDF/video attachments go straight to Gemini.
     */
    fun streamReply(
        userPrompt: String,
        attachedImage: Bitmap? = null,
        attachedInlineMedia: AttachedInlineMedia? = null,
        languageHint: String = "auto",
        ownerProfile: OwnerProfile = DEFAULT_VERIFIED_OWNER_PROFILE,
        mode: AssistantMode = AssistantMode.GENERAL,
        responseStyle: ResponseStyle = ResponseStyle.BALANCED,
        approvedMemories: List<MemoryItem> = emptyList()
    ): Flow<AiStreamResult> = flow {
        val attempts = mutableListOf<Pair<String, () -> Flow<AiStreamResult>>>()
        if (GrokClient.isConfigured && attachedInlineMedia == null) {
            attempts += "Grok" to { grokStreamReply(userPrompt, attachedImage, languageHint, ownerProfile, mode, responseStyle, approvedMemories) }
        }
        if (PuterBridge.isAttached && attachedInlineMedia == null && attachedImage == null) {
            attempts += "Puter" to { puterStreamReply(userPrompt, languageHint, ownerProfile, mode, responseStyle, approvedMemories) }
        }
        attempts += "Gemini" to { geminiStreamReply(userPrompt, attachedImage, attachedInlineMedia, languageHint, ownerProfile, mode, responseStyle, approvedMemories) }

        val failures = mutableListOf<Pair<String, Throwable>>()
        for ((name, start) in attempts) {
            var emitted = false
            try {
                start().collect { result ->
                    emitted = true
                    emit(if (result.provider.isEmpty()) result.copy(provider = name.lowercase()) else result)
                }
                return@flow
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                if (emitted) throw e
                Log.w(TAG, "$name timed out; trying next provider", e)
                failures += name to e
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (emitted) throw e
                Log.w(TAG, "$name failed; trying next provider", e)
                failures += name to e
            }
        }
        throw if (failures.size == 1) failures.first().second else AllProvidersFailedException(failures)
    }

    private fun puterStreamReply(
        userPrompt: String,
        languageHint: String,
        ownerProfile: OwnerProfile,
        mode: AssistantMode,
        responseStyle: ResponseStyle,
        approvedMemories: List<MemoryItem>
    ): Flow<AiStreamResult> = flow {
        val (enrichedPrompt, holidayFetch) = buildEnrichedPrompt(userPrompt, false, languageHint, approvedMemories)
        val holidaySource = holidayFetch?.let {
            GroundingSource(title = "Official Holidays (${it.countryName} ${it.year})", url = it.sourceUrl)
        }
        var finalText = ""
        PuterBridge.streamChat(
            systemInstruction = buildSystemInstruction(ownerProfile, mode, responseStyle),
            history = grokHistory.toList(),
            userText = enrichedPrompt
        ).collect { text ->
            finalText = text
            emit(AiStreamResult(text = text, groundingSources = listOfNotNull(holidaySource), provider = "puter"))
        }
        val finalReply = finalText.trim()
        if (finalReply.isNotEmpty()) {
            grokHistory.add(GrokClient.Turn("user", userPrompt))
            grokHistory.add(GrokClient.Turn("model", stripPhotoMarker(finalReply).first))
            while (grokHistory.size > 20) grokHistory.removeAt(0)
        }
    }.flowOn(Dispatchers.IO)

    private fun grokStreamReply(
        userPrompt: String,
        attachedImage: Bitmap?,
        languageHint: String,
        ownerProfile: OwnerProfile,
        mode: AssistantMode,
        responseStyle: ResponseStyle,
        approvedMemories: List<MemoryItem>
    ): Flow<AiStreamResult> = flow {
        val preparedBitmap = attachedImage?.let { downscaleBitmap(it) }
        val (enrichedPrompt, holidayFetch) = buildEnrichedPrompt(
            userPrompt, attachedImage != null, languageHint, approvedMemories
        )
        val holidaySource = holidayFetch?.let {
            GroundingSource(title = "Official Holidays (${it.countryName} ${it.year})", url = it.sourceUrl)
        }
        val (finalText, _) = grokClient.streamChat(
            systemInstruction = buildSystemInstruction(ownerProfile, mode, responseStyle),
            history = grokHistory.toList(),
            userText = enrichedPrompt,
            image = preparedBitmap
        ) { text, sources ->
            emit(AiStreamResult(text = text, groundingSources = listOfNotNull(holidaySource) + sources))
        }
        val finalReply = finalText.trim()
        if (finalReply.isNotEmpty()) {
            grokHistory.add(GrokClient.Turn("user", userPrompt))
            grokHistory.add(GrokClient.Turn("model", stripPhotoMarker(finalReply).first))
            while (grokHistory.size > 20) grokHistory.removeAt(0)
        }
    }.flowOn(Dispatchers.IO)

    private fun geminiStreamReply(
        userPrompt: String,
        attachedImage: Bitmap? = null,
        attachedInlineMedia: AttachedInlineMedia? = null,
        languageHint: String = "auto",
        ownerProfile: OwnerProfile = DEFAULT_VERIFIED_OWNER_PROFILE,
        mode: AssistantMode = AssistantMode.GENERAL,
        responseStyle: ResponseStyle = ResponseStyle.BALANCED,
        approvedMemories: List<MemoryItem> = emptyList()
    ): Flow<AiStreamResult> = flow {
        val (primaryModel, fallbackModel) = getModels(ownerProfile, mode, responseStyle)
        val preparedBitmap = attachedImage?.let { downscaleBitmap(it) }

        val (enrichedPrompt, holidayFetch) = buildEnrichedPrompt(
            userPrompt, attachedImage != null || attachedInlineMedia != null, languageHint, approvedMemories
        )

        val inputContent = content("user") {
            if (preparedBitmap != null) {
                image(preparedBitmap)
            }
            if (attachedInlineMedia != null) {
                inlineData(
                    bytes = attachedInlineMedia.bytes,
                    mimeType = attachedInlineMedia.mimeType
                )
            }
            text(enrichedPrompt)
        }

        val accumulated = StringBuilder()
        val collectedSources = linkedMapOf<String, GroundingSource>()
        holidayFetch?.let {
            collectedSources[it.sourceUrl] = GroundingSource(
                title = "Official Holidays (${it.countryName} ${it.year})",
                url = it.sourceUrl
            )
        }
        var searchEntryPointHtml: String? = null
        var succeededModel = false
        var primaryError: Exception? = null

        suspend fun runStreamAttempt(model: GenerativeModel) {
            val chat = model.startChat(history = sessionHistory.toList())
            chat.sendMessageStream(inputContent).collect { chunk ->
                val delta = chunk.text
                val grounding = chunk.candidates.firstOrNull()?.groundingMetadata
                grounding?.groundingChunks?.forEach { gChunk ->
                    val web = gChunk.web
                    val uri = web?.uri
                    if (!uri.isNullOrBlank()) {
                        val title = web.title?.takeIf { it.isNotBlank() } ?: uri
                        collectedSources[uri] = GroundingSource(title = title, url = uri)
                    }
                }
                val rendered = grounding?.searchEntryPoint?.renderedContent
                if (!rendered.isNullOrBlank()) {
                    searchEntryPointHtml = rendered
                }

                if (!delta.isNullOrEmpty() || grounding != null) {
                    if (!delta.isNullOrEmpty()) {
                        accumulated.append(delta)
                    }
                    emit(
                        AiStreamResult(
                            text = accumulated.toString(),
                            groundingSources = collectedSources.values.toList(),
                            searchEntryPointHtml = searchEntryPointHtml
                        )
                    )
                }
            }
        }

        try {
            withTimeout(PRIMARY_TIMEOUT_MS) {
                runStreamAttempt(primaryModel)
            }
            succeededModel = true
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; trying fallback", e)
            primaryError = e
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model transient error; trying fallback", e)
            primaryError = e
        }

        if (!succeededModel) {
            if (accumulated.isNotEmpty()) {
                accumulated.clear()
            }
            searchEntryPointHtml = null
            try {
                withTimeout(FALLBACK_TIMEOUT_MS) {
                    runStreamAttempt(fallbackModel)
                }
            } catch (e: TimeoutCancellationException) {
                throw e
            } catch (e: CancellationException) {
                throw e
            } catch (fallbackEx: Exception) {
                Log.e(TAG, "Fallback model failed after primary error: ${primaryError?.message}", fallbackEx)
                throw fallbackEx
            }
        }

        val finalReply = accumulated.toString().trim()
        if (finalReply.isNotEmpty()) {
            val cleanedForHistory = stripPhotoMarker(finalReply).first
            sessionHistory.add(content("user") { text(userPrompt) })
            sessionHistory.add(content("model") { text(cleanedForHistory) })
            while (sessionHistory.size > 20) {
                sessionHistory.removeAt(0)
            }
        }
    }

    suspend fun searchRealPhoto(query: String): VisualMedia.RealPhoto? = withContext(Dispatchers.IO) {
        val cleaned = query.trim()
        if (cleaned.isEmpty()) return@withContext null

        val encoded = URLEncoder.encode(cleaned, "UTF-8")
        val url = "https://en.wikipedia.org/w/api.php" +
            "?action=query&generator=search&gsrsearch=$encoded&gsrlimit=4" +
            "&prop=pageimages|extracts|info&inprop=url" +
            "&piprop=thumbnail|original&pithumbsize=960" +
            "&exintro=1&explaintext=1&exsentences=2&format=json"

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "AbhiAI-Android/1.0 (Personal Voice Assistant)")
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                Log.w(TAG, "Wikipedia image search HTTP ${response.code}")
                return@withContext null
            }
            val body = response.body?.string().orEmpty()
            if (body.isBlank()) return@withContext null

            val root = JSONObject(body)
            val pages = root.optJSONObject("query")?.optJSONObject("pages") ?: return@withContext null
            val keys = pages.keys()
            var best: VisualMedia.RealPhoto? = null
            var bestIndex = Int.MAX_VALUE

            while (keys.hasNext()) {
                val page = pages.optJSONObject(keys.next()) ?: continue
                val index = page.optInt("index", 99)
                val thumbUrl = page.optJSONObject("thumbnail")?.optString("source")
                    ?.takeIf { it.startsWith("https://") }
                val originalUrl = page.optJSONObject("original")?.optString("source")
                    ?.takeIf { it.startsWith("https://") }
                val imgUrl = thumbUrl ?: originalUrl ?: continue

                if (index < bestIndex) {
                    bestIndex = index
                    val title = page.optString("title", cleaned)
                    val extract = page.optString("extract", "").trim()
                    val canonical = page.optString(
                        "fullurl",
                        "https://en.wikipedia.org/wiki/${URLEncoder.encode(title.replace(' ', '_'), "UTF-8")}"
                    )
                    best = VisualMedia.RealPhoto(
                        imageUrl = imgUrl,
                        title = title,
                        description = extract.ifBlank { "Photograph sourced from Wikipedia & Wikimedia Commons." },
                        sourceName = "Wikipedia / Wikimedia Commons",
                        sourceUrl = canonical
                    )
                }
            }
            best
        }
    }

    suspend fun generateAiImage(prompt: String): Bitmap {
        if (GrokClient.isConfigured) {
            val bytes = withTimeout(IMAGE_GEN_TIMEOUT_MS) {
                withContext(Dispatchers.IO) { grokClient.generateImage(prompt.trim()) }
            }
            return android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                ?: throw IllegalStateException("Grok returned an image that could not be read.")
        }
        val result = withTimeout(IMAGE_GEN_TIMEOUT_MS) {
            val response = imageGenModel.generateContent(prompt.trim())
            val imagePart = response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
            imagePart?.image
        }
        return result ?: throw IllegalStateException("No image was returned by the image model.")
    }

    fun formatErrorMessage(error: Throwable): String {
        val msg = error.message.orEmpty()
        val lower = msg.lowercase()
        return when {
            error is AllProvidersFailedException ->
                "Koi bhi AI jawab nahi de paya. " + error.failures.joinToString(" ") { (name, e) ->
                    "$name: " + formatErrorMessage(e)
                }
            error is GrokApiException && "credit" in error.detail.lowercase() ->
                "Grok credits khatam ho gaye ya spending limit poori ho gayi. console.x.ai → Billing me credits add karo."
            error is PuterException ->
                "Puter backup: ${error.message}"
            error is GrokApiException && (error.statusCode == 401 || error.statusCode == 403) ->
                "Grok API key is invalid or has no access. Please check GROK_API_KEY and rebuild the app."
            error is GrokApiException && error.statusCode == 429 ->
                "Grok rate limit or credit limit reached. Please wait a moment or add credits in the xAI console."
            error is GrokApiException ->
                "Grok error (${error.statusCode}): ${error.detail}"
            error is TimeoutCancellationException || error is RequestTimeoutException ->
                "The AI response timed out. Please check your connection and try again."
            "app check" in lower || "403" in lower ->
                "Security attestation failed (App Check 403). Please rebuild or reopen the app with a valid Firebase connection."
            error is QuotaExceededException || "quota" in lower || "429" in lower || "resource_exhausted" in lower ->
                "AI quota or rate limit was reached. Please wait a moment and try again."
            "unable to resolve host" in lower || "network" in lower || "failed to connect" in lower ->
                "Network error. Please verify your internet connection and retry."
            error.localizedMessage?.isNotBlank() == true ->
                error.localizedMessage!!
            else ->
                "Unable to reach ABHI AI right now. Please try again."
        }
    }

    companion object {
        private val PHOTO_MARKER_REGEX = Regex("\\[\\[PHOTO_QUERY:\\s*(.+?)\\s*\\]\\]", RegexOption.IGNORE_CASE)

        fun stripPhotoMarker(rawText: String): Pair<String, String?> {
            val match = PHOTO_MARKER_REGEX.find(rawText)
            val query = match?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
            val cleaned = rawText.replace(PHOTO_MARKER_REGEX, "").trim()
            return cleaned to query
        }

        fun detectLanguageCode(text: String): String {
            val devanagariCount = text.count { it in '\u0900'..'\u097F' }
            if (devanagariCount >= 2) {
                val maithiliMarkers = listOf("अछि", "छी", "छै", "छथि", "अहाँ", "हमरा", "कतेक", "किएक", "भेल", "मिथिला", "मैथिली", "पाबनि")
                if (maithiliMarkers.any { it in text }) {
                    return "mai"
                }
                return "hi"
            }
            val latinLower = text.lowercase()
            val hinglishTokens = listOf(
                "kya", "hai", "kaise", "mera", "bharat", "bihar", "batao", "karo", "namaste",
                "aap", "tum", "nahi", "haan", "kaun", "kahan", "kab", "kyun", "dost", "samjhao",
                "aaj", "samay", "tarikh", "tyohar", "chhath", "maithili", "ahan", "hamra"
            )
            val words = latinLower.split(Regex("\\W+"))
            val hits = words.count { it in hinglishTokens }
            return if (hits >= 2) "hinglish" else "en"
        }
    }
}
