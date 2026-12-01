package com.example.ai

import android.util.Log
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AtelierPalette
import com.example.data.DrawingTool
import com.example.data.WallStroke
import com.example.viewmodel.CameraState
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "StudioMuseViewModel"
private const val MODEL_NAME = "gemini-3.8-flash"
private const val AI_TIMEOUT_MS = 60_000L

data class SketchPromptIdea(
    val title: String,
    val idea: String,
    val techniqueTip: String,
    val suggestedColorName: String
)

sealed interface MuseStreamState {
    data object Idle : MuseStreamState
    data object Loading : MuseStreamState
    data class Streaming(val heading: String, val text: String) : MuseStreamState
    data class Success(val heading: String, val text: String) : MuseStreamState
    data class Error(val message: String) : MuseStreamState
}

sealed interface MusePromptsState {
    data object Idle : MusePromptsState
    data object Loading : MusePromptsState
    data class Success(val toolName: String, val ideas: List<SketchPromptIdea>) : MusePromptsState
    data class Error(val message: String) : MusePromptsState
}

class StudioMuseViewModel : ViewModel() {

    private val streamingMuseModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            systemInstruction = content {
                text(
                    "You are the PubWall Studio Muse — a warm, observant, concise art coach for " +
                        "a collaborative infinite drawing wall where artists sketch with tactile " +
                        "physical mediums (stone scratch, 2B graphite, vine charcoal, felt marker, " +
                        "sumi brush, and gouache paint). Keep responses vivid, encouraging, practical, " +
                        "and compact (under 140 words) with plain text formatting."
                )
            }
        )
    }

    private val sketchPromptsModel by lazy {
        val pigmentNames = AtelierPalette.pigments.map { it.name }
        val promptSchema = Schema.obj(
            properties = mapOf(
                "ideas" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "title" to Schema.string(description = "Short 2-5 word title for the sketch idea"),
                            "idea" to Schema.string(description = "One-sentence creative subject to draw on the shared wall"),
                            "techniqueTip" to Schema.string(description = "Brief tactile stroke technique tip for the equipped medium"),
                            "suggestedColorName" to Schema.enumeration(
                                values = pigmentNames,
                                description = "Best matching pigment name from the studio palette"
                            )
                        )
                    ),
                    description = "Exactly 3 distinct, creative sketching prompts"
                )
            )
        )
        val config = generationConfig {
            responseMimeType = "application/json"
            responseSchema = promptSchema
        }
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = config
        )
    }

    private val _streamState = MutableStateFlow<MuseStreamState>(MuseStreamState.Idle)
    val streamState: StateFlow<MuseStreamState> = _streamState.asStateFlow()

    private val _promptsState = MutableStateFlow<MusePromptsState>(MusePromptsState.Idle)
    val promptsState: StateFlow<MusePromptsState> = _promptsState.asStateFlow()

    private var activeStreamJob: Job? = null
    private var activePromptsJob: Job? = null

    fun analyzeCurrentWallView(
        strokes: List<WallStroke>,
        camera: CameraState,
        viewportSizePx: IntSize,
        equippedTool: DrawingTool
    ) {
        activeStreamJob?.cancel()
        activeStreamJob = viewModelScope.launch {
            _streamState.value = MuseStreamState.Loading
            val heading = "Wall View Critique"
            val accumulated = StringBuilder()
            try {
                val snapshot = withContext(Dispatchers.Default) {
                    WallSnapshotRenderer.renderViewportBitmap(strokes, camera, viewportSizePx)
                }
                val prompt = content {
                    image(snapshot)
                    text(
                        "Look at this section of the shared PubWall canvas (currently ${strokes.size} " +
                            "total strokes loaded, artist has ${equippedTool.displayName} equipped). " +
                            "Give: (1) a playful 3-5 word gallery title for what you see (or for a fresh " +
                            "blank limestone wall if empty), (2) one crisp visual observation, and (3) two " +
                            "fun ways to add onto this composition using ${equippedTool.displayName} in 5-10 strokes."
                    )
                }
                withTimeout(AI_TIMEOUT_MS) {
                    streamingMuseModel.generateContentStream(prompt).collect { chunk ->
                        val chunkText = chunk.text.orEmpty()
                        if (chunkText.isNotEmpty()) {
                            accumulated.append(chunkText)
                            _streamState.value = MuseStreamState.Streaming(heading, accumulated.toString())
                        }
                    }
                }
                if (accumulated.isNotBlank()) {
                    _streamState.value = MuseStreamState.Success(heading, accumulated.toString().trim())
                } else {
                    _streamState.value = MuseStreamState.Error("Gemini returned an empty response.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Wall view critique timed out", e)
                _streamState.value = MuseStreamState.Error(
                    "Wall analysis timed out after 60 seconds. Please try again."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Wall view critique failed", e)
                _streamState.value = MuseStreamState.Error(
                    e.localizedMessage ?: "Unable to analyze the wall view right now."
                )
            }
        }
    }

    fun askStudioMuse(question: String, equippedTool: DrawingTool, visibleStrokeCount: Int) {
        val trimmed = question.trim()
        if (trimmed.isEmpty()) return

        activeStreamJob?.cancel()
        activeStreamJob = viewModelScope.launch {
            _streamState.value = MuseStreamState.Loading
            val heading = "Studio Muse"
            val accumulated = StringBuilder()
            try {
                val promptText = "Context: Artist is on PubWall with ${equippedTool.displayName} " +
                    "(${equippedTool.subtitle}) equipped and $visibleStrokeCount strokes on the wall. " +
                    "Artist asks: $trimmed"
                withTimeout(AI_TIMEOUT_MS) {
                    streamingMuseModel.generateContentStream(promptText).collect { chunk ->
                        val chunkText = chunk.text.orEmpty()
                        if (chunkText.isNotEmpty()) {
                            accumulated.append(chunkText)
                            _streamState.value = MuseStreamState.Streaming(heading, accumulated.toString())
                        }
                    }
                }
                if (accumulated.isNotBlank()) {
                    _streamState.value = MuseStreamState.Success(heading, accumulated.toString().trim())
                } else {
                    _streamState.value = MuseStreamState.Error("Gemini returned an empty response.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Studio Muse stream timed out", e)
                _streamState.value = MuseStreamState.Error(
                    "Request timed out after 60 seconds. Please try again."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Studio Muse query failed", e)
                _streamState.value = MuseStreamState.Error(
                    e.localizedMessage ?: "Unable to reach Studio Muse right now."
                )
            }
        }
    }

    fun generateSketchPrompts(equippedTool: DrawingTool) {
        activePromptsJob?.cancel()
        activePromptsJob = viewModelScope.launch {
            _promptsState.value = MusePromptsState.Loading
            try {
                val prompt = "Generate 3 inventive, family-friendly drawing prompts designed specifically " +
                    "for sketching on a shared public limestone wall in 5 to 12 expressive strokes using " +
                    "${equippedTool.displayName} (${equippedTool.subtitle}). Make each prompt distinct " +
                    "(e.g., botanical/nature, whimsical architecture/objects, and playful line characters)."

                val response = withTimeout(AI_TIMEOUT_MS) {
                    sketchPromptsModel.generateContent(prompt)
                }
                val jsonText = response.text
                    ?: throw IllegalStateException("Model returned empty structured JSON.")

                val root = JSONObject(jsonText)
                val array = root.getJSONArray("ideas")
                val parsed = buildList {
                    for (i in 0 until array.length()) {
                        val obj = array.getJSONObject(i)
                        add(
                            SketchPromptIdea(
                                title = obj.getString("title"),
                                idea = obj.getString("idea"),
                                techniqueTip = obj.getString("techniqueTip"),
                                suggestedColorName = obj.getString("suggestedColorName")
                            )
                        )
                    }
                }
                if (parsed.isEmpty()) {
                    _promptsState.value = MusePromptsState.Error("No sketch ideas were returned.")
                } else {
                    _promptsState.value = MusePromptsState.Success(equippedTool.displayName, parsed)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Sketch prompt generation timed out", e)
                _promptsState.value = MusePromptsState.Error(
                    "Prompt generation timed out after 60 seconds. Please try again."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Sketch prompt generation failed", e)
                _promptsState.value = MusePromptsState.Error(
                    e.localizedMessage ?: "Failed to generate sketch ideas."
                )
            }
        }
    }

    fun clearResults() {
        activeStreamJob?.cancel()
        activePromptsJob?.cancel()
        _streamState.value = MuseStreamState.Idle
        _promptsState.value = MusePromptsState.Idle
    }
}
