package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import com.example.audio.LoudnessMasterDsp
import com.example.data.LocationScoutSpot
import com.example.data.StoryboardPayload
import com.example.data.StudioScene
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.GenerateContentResponse
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.LiveSession
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.liveGenerationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

private const val TAG = "GeminiStudioRepo"
private const val INLINE_MEDIA_MAX_BYTES = 18 * 1024 * 1024 // < 20 MB inline limit

enum class StudioImageResolution(val label: String, val size: ImageSize) {
    SIZE_1K("1K Fast", ImageSize.SIZE_1K),
    SIZE_2K("2K Crisp", ImageSize.SIZE_2K),
    SIZE_4K("4K Master", ImageSize.SIZE_4K)
}

enum class StudioAspect(val label: String, val ratio: AspectRatio) {
    LANDSCAPE_16X9("16:9 YouTube", AspectRatio.LANDSCAPE_16x9),
    PORTRAIT_9X16("9:16 Shorts", AspectRatio.PORTRAIT_9x16),
    SQUARE_1X1("1:1 Community", AspectRatio.SQUARE_1x1),
    LANDSCAPE_4X3("4:3 Studio", AspectRatio.LANDSCAPE_4x3)
}

data class ChatReply(
    val text: String,
    val modelUsed: String,
    val groundingUrls: List<String>
)

data class MediaAnalysisReport(
    val summary: String,
    val transcriptOrCaptions: String,
    val hookCritique: String,
    val yppSafetyNotes: String,
    val modelUsed: String
)

class GeminiStudioRepository {

    private val aiBackend by lazy { Firebase.ai(backend = GenerativeBackend.googleAI()) }

    private val storyboardSchema by lazy {
        Schema.obj(
            mapOf(
                "title" to Schema.string("High-CTR YouTube video title under 90 characters"),
                "hookSummary" to Schema.string("First 5-second visual + audio hook plan"),
                "description" to Schema.string("YouTube video description with chapters and value proposition"),
                "seoTags" to Schema.array(Schema.string("Relevant search keyword"), "5 to 12 YouTube tags"),
                "scenes" to Schema.array(
                    Schema.obj(
                        mapOf(
                            "index" to Schema.integer("1-based scene index"),
                            "title" to Schema.string("Concise scene label"),
                            "narration" to Schema.string("Original spoken narration (25-60 words)"),
                            "visualPrompt" to Schema.string("Cinematic visual prompt for 4K image synthesis"),
                            "captionOverlay" to Schema.string("Punchy on-screen caption (3-7 words)"),
                            "durationSeconds" to Schema.integer("Duration in seconds between 4 and 15"),
                            "shotType" to Schema.string("Camera framing such as WIDE_ESTABLISHING, MACRO_DETAIL, OVER_THE_SHOULDER, AERIAL_DRIFT"),
                            "musicMood" to Schema.string("BGM cue style")
                        )
                    ),
                    "4 to 8 cohesive storyboard scenes"
                )
            )
        )
    }

    private val locationScoutSchema by lazy {
        Schema.obj(
            mapOf(
                "spots" to Schema.array(
                    Schema.obj(
                        mapOf(
                            "name" to Schema.string("Location name"),
                            "city" to Schema.string("City and region"),
                            "latitude" to Schema.double("WGS84 latitude"),
                            "longitude" to Schema.double("WGS84 longitude"),
                            "goldenHourNotes" to Schema.string("Lighting angle and best filming window"),
                            "permitChecklist" to Schema.string("Tripod/drone/commercial filming considerations")
                        )
                    ),
                    "3 to 5 filmable real-world locations"
                )
            )
        )
    }

    private fun buildStoryboardModel(
        modelName: String,
        level: ThinkingLevel,
        includeMaxTokens: Boolean,
        useSearchGrounding: Boolean
    ): GenerativeModel {
        val sysPrompt = content {
            text(
                "You are an award-winning YouTube Creative Director and 4K cinematographer. " +
                    "Produce deeply original, human-insightful scripts and storyboards that comply with YouTube Partner Program " +
                    "originality standards (no repetitive filler, concrete examples, clear visual storytelling)."
            )
        }
        val config = generationConfig {
            responseMimeType = "application/json"
            responseSchema = storyboardSchema
            thinkingConfig = thinkingConfig { thinkingLevel = level }
            if (includeMaxTokens) {
                maxOutputTokens = 8192
            }
        }
        return aiBackend.generativeModel(
            modelName = modelName,
            generationConfig = config,
            systemInstruction = sysPrompt,
            tools = if (useSearchGrounding) listOf(Tool.googleSearch()) else null
        )
    }

    /**
     * Generates a structured storyboard with streaming collection and automatic split-timeout failover
     * from gemini-4-hydrogen (ThinkingLevel.LOW) to gemini-3.5-flash-lite (ThinkingLevel.MINIMAL),
     * or uses gemini-4-carbon (ThinkingLevel.HIGH) when Deep Strategy mode is requested.
     */
    suspend fun generateStoryboard(
        topic: String,
        niche: String,
        aspectRatio: String,
        targetFps: Int,
        deepStrategy: Boolean,
        useSearchGrounding: Boolean
    ): StoryboardPayload {
        val prompt = buildString {
            appendLine("Create a complete production storyboard for a YouTube video:")
            appendLine("Topic: $topic")
            appendLine("Channel Niche: $niche")
            appendLine("Aspect Ratio: $aspectRatio | Target Frame Rate: ${targetFps}fps 8-bit SDR")
            appendLine("Requirements: Distinct visual framing per scene, original analysis/commentary (YPP compliant), natural varied scene pacing.")
        }

        val primaryName = if (deepStrategy) "gemini-4-carbon" else "gemini-4-hydrogen"
        val primaryLevel = if (deepStrategy) ThinkingLevel.HIGH else ThinkingLevel.LOW
        val primaryTimeout = if (deepStrategy) 42_000L else 25_000L
        val fallbackTimeout = if (deepStrategy) 18_000L else 35_000L

        val primaryModel = buildStoryboardModel(
            modelName = primaryName,
            level = primaryLevel,
            includeMaxTokens = !deepStrategy,
            useSearchGrounding = useSearchGrounding
        )

        val (rawJson, modelUsed, sources) = try {
            withTimeout(primaryTimeout) {
                collectStreamedResponse(primaryModel, content { text(prompt) })
            }.let { Triple(it.first, primaryName, it.second) }
        } catch (e: CancellationException) {
            if (e !is TimeoutCancellationException) throw e
            Log.w(TAG, "$primaryName timed out; failing over to gemini-3.5-flash-lite", e)
            runFallbackStoryboard(prompt, useSearchGrounding, fallbackTimeout)
        } catch (e: Exception) {
            if (isTransientOrQuotaError(e)) {
                Log.w(TAG, "$primaryName transient/quota error; failing over to gemini-3.5-flash-lite", e)
                runFallbackStoryboard(prompt, useSearchGrounding, fallbackTimeout)
            } else {
                throw e
            }
        }

        return parseStoryboardJson(rawJson, modelUsed, sources)
    }

    private suspend fun runFallbackStoryboard(
        prompt: String,
        useSearchGrounding: Boolean,
        timeoutMs: Long
    ): Triple<String, String, List<String>> {
        val fallbackModel = buildStoryboardModel(
            modelName = "gemini-3.5-flash-lite",
            level = ThinkingLevel.MINIMAL,
            includeMaxTokens = true,
            useSearchGrounding = useSearchGrounding
        )
        return withTimeout(timeoutMs) {
            collectStreamedResponse(fallbackModel, content { text(prompt) })
        }.let { Triple(it.first, "gemini-3.5-flash-lite", it.second) }
    }

    private suspend fun collectStreamedResponse(
        model: GenerativeModel,
        input: Content
    ): Pair<String, List<String>> {
        val sb = StringBuilder()
        val urls = linkedSetOf<String>()
        model.generateContentStream(input).collect { chunk ->
            chunk.text?.let { sb.append(it) }
            extractGroundingUrls(chunk, urls)
        }
        return sb.toString() to urls.toList()
    }

    private fun parseStoryboardJson(
        rawJson: String,
        modelUsed: String,
        sources: List<String>
    ): StoryboardPayload {
        val root = JSONObject(rawJson)
        val title = root.optString("title", "Untitled Production").take(200)
        val hookSummary = root.optString("hookSummary", "")
        val description = root.optString("description", "")
        val tagsArr = root.optJSONArray("seoTags") ?: JSONArray()
        val seoTags = buildList {
            for (i in 0 until tagsArr.length()) {
                val t = tagsArr.optString(i).trim()
                if (t.isNotBlank()) add(t)
            }
        }
        val scenesArr = root.optJSONArray("scenes") ?: JSONArray()
        val scenes = buildList {
            for (i in 0 until scenesArr.length()) {
                val obj = scenesArr.optJSONObject(i) ?: continue
                add(
                    StudioScene(
                        index = obj.optInt("index", i + 1),
                        title = obj.optString("title", "Scene ${i + 1}"),
                        narration = obj.optString("narration", ""),
                        visualPrompt = obj.optString("visualPrompt", ""),
                        captionOverlay = obj.optString("captionOverlay", ""),
                        durationSeconds = obj.optInt("durationSeconds", 6).coerceIn(4, 15),
                        shotType = obj.optString("shotType", "WIDE_ESTABLISHING"),
                        musicMood = obj.optString("musicMood", "Ambient Synth")
                    )
                )
            }
        }
        if (scenes.isEmpty()) {
            throw IllegalStateException("Model returned an empty storyboard.")
        }
        return StoryboardPayload(
            title = title,
            hookSummary = hookSummary,
            seoTags = seoTags,
            description = description,
            scenes = scenes,
            modelUsed = modelUsed,
            groundingSources = sources
        )
    }

    /**
     * Synthesizes studio narration via gemini-3.8-flash-tts (ResponseModality.AUDIO) and writes a
     * standard 16-bit PCM WAV file ready for two-pass -14.0 LUFS mastering.
     */
    @OptIn(PublicPreviewAPI::class)
    suspend fun generateVoiceoverWav(
        scriptText: String,
        voiceName: String,
        outputWav: File,
        useLiteTts: Boolean = false
    ): File = withContext(Dispatchers.IO) {
        val modelName = if (useLiteTts) "gemini-3.8-flash-lite-tts" else "gemini-3.8-flash-tts"
        val ttsModel = aiBackend.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.AUDIO)
                speechConfig = SpeechConfig(voice = Voice(voiceName))
            }
        )
        val response = withTimeout(45_000L) {
            ttsModel.generateContent(scriptText)
        }
        val audioPart = response.candidates.firstOrNull()
            ?.content?.parts?.filterIsInstance<InlineDataPart>()
            ?.firstOrNull { it.mimeType.startsWith("audio/") }
            ?: throw IllegalStateException("TTS model $modelName did not return an audio payload.")

        val rawBytes = audioPart.inlineData
        outputWav.parentFile?.mkdirs()
        if (audioPart.mimeType.contains("wav", ignoreCase = true) ||
            (rawBytes.size >= 4 && String(rawBytes, 0, 4, Charsets.US_ASCII) == "RIFF")
        ) {
            outputWav.writeBytes(rawBytes)
        } else {
            // Convert raw 16-bit LE 24 kHz mono PCM from Gemini TTS into a valid RIFF WAV container
            val sampleCount = rawBytes.size / 2
            val samples = ShortArray(sampleCount)
            ByteBuffer.wrap(rawBytes, 0, sampleCount * 2)
                .order(ByteOrder.LITTLE_ENDIAN)
                .asShortBuffer()
                .get(samples)
            LoudnessMasterDsp.writePcm16Wav(
                file = outputWav,
                samples = samples,
                sampleRateHz = 24_000,
                channels = 1
            )
        }
        outputWav
    }

    /**
     * Generates a 1K/2K/4K image or thumbnail using gemini-nano-banana-2.1 or gemini-3-pro-image.
     * Never sets ThinkingLevel.LOW on gemini-nano-banana-2.1 and never falls back to fake Canvas art.
     */
    suspend fun generateImageAsset(
        prompt: String,
        aspect: StudioAspect,
        resolution: StudioImageResolution,
        useProImageModel: Boolean
    ): Pair<Bitmap, String> {
        val modelName = if (useProImageModel) "gemini-3-pro-image" else "gemini-nano-banana-2.1"
        val config = generationConfig {
            responseModalities = listOf(ResponseModality.IMAGE)
            imageConfig = ImageConfig.builder()
                .setAspectRatio(aspect.ratio)
                .setImageSize(resolution.size)
                .build()
        }
        val model = aiBackend.generativeModel(
            modelName = modelName,
            generationConfig = config
        )
        val response = withTimeout(60_000L) {
            model.generateContent(prompt)
        }
        val bitmap = response.candidates.firstOrNull()
            ?.content?.parts?.filterIsInstance<ImagePart>()
            ?.firstOrNull()?.image
            ?: throw IllegalStateException("$modelName returned no image output.")
        return bitmap to modelName
    }

    suspend fun editImageAsset(
        inputBitmap: Bitmap,
        editInstruction: String,
        aspect: StudioAspect,
        resolution: StudioImageResolution,
        useProImageModel: Boolean
    ): Pair<Bitmap, String> {
        val modelName = if (useProImageModel) "gemini-3-pro-image" else "gemini-nano-banana-2.1"
        val config = generationConfig {
            responseModalities = listOf(ResponseModality.IMAGE)
            imageConfig = ImageConfig.builder()
                .setAspectRatio(aspect.ratio)
                .setImageSize(resolution.size)
                .build()
        }
        val model = aiBackend.generativeModel(
            modelName = modelName,
            generationConfig = config
        )
        val response = withTimeout(60_000L) {
            model.generateContent(
                content {
                    image(inputBitmap)
                    text(editInstruction)
                }
            )
        }
        val bitmap = response.candidates.firstOrNull()
            ?.content?.parts?.filterIsInstance<ImagePart>()
            ?.firstOrNull()?.image
            ?: throw IllegalStateException("$modelName returned no edited image.")
        return bitmap to modelName
    }

    /**
     * Multi-turn creator brainstorm chat supporting Low-Latency (gemini-3.5-flash-lite),
     * Balanced (gemini-4-hydrogen), or Deep Strategy (gemini-4-carbon) + Google Search Grounding.
     */
    suspend fun sendCreatorChat(
        userPrompt: String,
        historyTurns: List<Pair<String, String>>,
        lowLatencyMode: Boolean,
        deepStrategyMode: Boolean,
        useSearchGrounding: Boolean
    ): ChatReply {
        val (primaryName, level, timeoutMs) = when {
            deepStrategyMode -> Triple("gemini-4-carbon", ThinkingLevel.HIGH, 45_000L)
            lowLatencyMode -> Triple("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, 20_000L)
            else -> Triple("gemini-4-hydrogen", ThinkingLevel.LOW, 25_000L)
        }

        val chatHistory = historyTurns.takeLast(8).map { (role, msg) ->
            content(role = role) { text(msg) }
        }
        val model = buildChatModel(primaryName, level, useSearchGrounding)

        return try {
            withTimeout(timeoutMs) {
                streamChatTurn(model, chatHistory, userPrompt, primaryName)
            }
        } catch (e: CancellationException) {
            if (e !is TimeoutCancellationException) throw e
            if (primaryName == "gemini-3.5-flash-lite") throw e
            val fallback = buildChatModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, useSearchGrounding)
            withTimeout(30_000L) {
                streamChatTurn(fallback, chatHistory, userPrompt, "gemini-3.5-flash-lite")
            }
        } catch (e: Exception) {
            if (!lowLatencyMode && isTransientOrQuotaError(e)) {
                val fallback = buildChatModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, useSearchGrounding)
                withTimeout(30_000L) {
                    streamChatTurn(fallback, chatHistory, userPrompt, "gemini-3.5-flash-lite")
                }
            } else {
                throw e
            }
        }
    }

    private fun buildChatModel(
        modelName: String,
        level: ThinkingLevel,
        useSearchGrounding: Boolean
    ): GenerativeModel {
        val config = generationConfig {
            thinkingConfig = thinkingConfig { thinkingLevel = level }
        }
        return aiBackend.generativeModel(
            modelName = modelName,
            generationConfig = config,
            systemInstruction = content {
                text("You are CreatorPulse Strategist, an expert YouTube producer, retention editor, and compliance advisor. Give crisp, actionable advice.")
            },
            tools = if (useSearchGrounding) listOf(Tool.googleSearch()) else null
        )
    }

    private suspend fun streamChatTurn(
        model: GenerativeModel,
        history: List<Content>,
        prompt: String,
        modelName: String
    ): ChatReply {
        val chat = model.startChat(history)
        val sb = StringBuilder()
        val urls = linkedSetOf<String>()
        chat.sendMessageStream(prompt).collect { chunk ->
            chunk.text?.let { sb.append(it) }
            extractGroundingUrls(chunk, urls)
        }
        return ChatReply(
            text = sb.toString().ifBlank { "No text generated." },
            modelUsed = modelName,
            groundingUrls = urls.toList()
        )
    }

    /**
     * Multimodal analyzer & transcriber using gemini-4-neon for video/audio/image URIs (< 20 MB inline limit).
     */
    suspend fun analyzeMediaUri(
        context: Context,
        mediaUri: Uri,
        mimeType: String,
        focusPrompt: String
    ): MediaAnalysisReport {
        val bytes = withContext(Dispatchers.IO) {
            context.contentResolver.openInputStream(mediaUri)?.use { it.readBytes() }
                ?: throw IllegalStateException("Unable to read selected media file.")
        }
        if (bytes.size > INLINE_MEDIA_MAX_BYTES) {
            throw IllegalArgumentException(
                "Selected clip is ${bytes.size / (1024 * 1024)} MB, exceeding the 18 MB inline analysis limit. Trim or select a shorter clip."
            )
        }

        val analysisSchema = Schema.obj(
            mapOf(
                "summary" to Schema.string("Concise creative and visual summary"),
                "transcriptOrCaptions" to Schema.string("Spoken transcript or visual shot log"),
                "hookCritique" to Schema.string("First-5-seconds YouTube retention critique and edit suggestions"),
                "yppSafetyNotes" to Schema.string("Ad-suitability, synthetic disclosure, and copyright observations")
            )
        )

        val model = aiBackend.generativeModel(
            modelName = "gemini-4-neon",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = analysisSchema
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
                maxOutputTokens = 4096
            }
        )

        val input = content {
            inlineData(bytes, mimeType)
            text(
                "Analyze this media asset for a YouTube creator. Focus request: " +
                    focusPrompt.ifBlank { "Provide transcript, pacing critique, and YPP ad-safety audit." }
            )
        }

        val sb = StringBuilder()
        withTimeout(45_000L) {
            model.generateContentStream(input).collect { chunk ->
                chunk.text?.let { sb.append(it) }
            }
        }
        val json = JSONObject(sb.toString())
        return MediaAnalysisReport(
            summary = json.optString("summary", ""),
            transcriptOrCaptions = json.optString("transcriptOrCaptions", ""),
            hookCritique = json.optString("hookCritique", ""),
            yppSafetyNotes = json.optString("yppSafetyNotes", ""),
            modelUsed = "gemini-4-neon"
        )
    }

    /**
     * Location Scout using gemini-4-hydrogen + Google Search Grounding to propose real filming spots.
     */
    suspend fun scoutFilmingLocations(cityOrVibeQuery: String): Pair<List<LocationScoutSpot>, List<String>> {
        val model = aiBackend.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = locationScoutSchema
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
                maxOutputTokens = 4096
            },
            tools = listOf(Tool.googleSearch())
        )
        val prompt = "Find 4 real-world, visually striking filming locations matching: '$cityOrVibeQuery'. " +
            "Provide accurate WGS84 coordinates, golden hour lighting tips, and public filming/tripod permit notes."

        val sb = StringBuilder()
        val urls = linkedSetOf<String>()
        withTimeout(30_000L) {
            model.generateContentStream(content { text(prompt) }).collect { chunk ->
                chunk.text?.let { sb.append(it) }
                extractGroundingUrls(chunk, urls)
            }
        }

        val arr = JSONObject(sb.toString()).optJSONArray("spots") ?: JSONArray()
        val spots = buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                add(
                    LocationScoutSpot(
                        name = obj.optString("name", "Spot ${i + 1}"),
                        city = obj.optString("city", ""),
                        latitude = obj.optDouble("latitude", 37.7749),
                        longitude = obj.optDouble("longitude", -122.4194),
                        goldenHourNotes = obj.optString("goldenHourNotes", ""),
                        permitChecklist = obj.optString("permitChecklist", "")
                    )
                )
            }
        }
        return spots to urls.toList()
    }

    @OptIn(PublicPreviewAPI::class)
    suspend fun connectLiveBrainstormSession(voiceName: String = "KORE"): LiveSession {
        val liveModel = aiBackend.liveModel(
            modelName = "gemini-4-live",
            generationConfig = liveGenerationConfig {
                responseModality = ResponseModality.AUDIO
                speechConfig = SpeechConfig(voice = Voice(voiceName))
            },
            systemInstruction = content {
                text(
                    "You are CreatorPulse Live Director. Brainstorm viral YouTube hooks, pacing improvements, " +
                        "and B-roll shots conversationally in short, energetic responses."
                )
            }
        )
        return liveModel.connect()
    }

    private fun extractGroundingUrls(chunk: GenerateContentResponse, target: MutableSet<String>) {
        val meta = chunk.candidates.firstOrNull()?.groundingMetadata ?: return
        meta.groundingChunks.forEach { groundingChunk ->
            val uri = groundingChunk.web?.uri
            if (!uri.isNullOrBlank()) target += uri
        }
    }

    private fun isTransientOrQuotaError(e: Throwable): Boolean {
        if (e is QuotaExceededException || e is ServerException) return true
        val msg = e.message?.lowercase().orEmpty()
        return msg.contains("429") || msg.contains("503") || msg.contains("unavailable") || msg.contains("quota")
    }
}
