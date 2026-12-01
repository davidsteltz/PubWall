package com.example.ui.sheets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.outlined.ImageSearch
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ai.MusePromptsState
import com.example.ai.MuseStreamState
import com.example.ai.SketchPromptIdea
import com.example.data.AtelierPalette
import com.example.data.DrawingTool
import com.example.ui.theme.CharcoalPanel
import com.example.ui.theme.EspressoInk
import com.example.ui.theme.LimestoneBorder
import com.example.ui.theme.LimestoneCanvas
import com.example.ui.theme.LimestonePaperLight
import com.example.ui.theme.OchreContainer
import com.example.ui.theme.OchreGold
import com.example.ui.theme.TerracottaPrimary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioMuseSheet(
    equippedTool: DrawingTool,
    streamState: MuseStreamState,
    promptsState: MusePromptsState,
    onAnalyzeWallView: () -> Unit,
    onGenerateSketchPrompts: () -> Unit,
    onAskQuestion: (String) -> Unit,
    onApplyPigment: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var questionDraft by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = LimestonePaperLight
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            color = CharcoalPanel,
                            shape = CircleShape,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    tint = OchreGold,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = stringResource(R.string.muse_title),
                                style = MaterialTheme.typography.headlineSmall,
                                color = EspressoInk
                            )
                            Text(
                                text = stringResource(R.string.muse_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Quick AI Action Buttons: Vision Wall Critique + Medium Sketch Ideas
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onAnalyzeWallView,
                        enabled = streamState !is MuseStreamState.Loading && streamState !is MuseStreamState.Streaming,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EspressoInk,
                            contentColor = LimestonePaperLight
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("muse_analyze_wall_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ImageSearch,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.muse_analyze_wall),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    FilledTonalButton(
                        onClick = onGenerateSketchPrompts,
                        enabled = promptsState !is MusePromptsState.Loading,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("muse_generate_ideas_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Lightbulb,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.muse_sketch_ideas),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }

            // Ask the Studio Muse Input
            item {
                Surface(
                    color = LimestoneCanvas,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, LimestoneBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = questionDraft,
                            onValueChange = { if (it.length <= 240) questionDraft = it },
                            placeholder = {
                                Text(
                                    text = "Ask about ${equippedTool.shortName} technique or ideas…",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("muse_question_input")
                        )
                        IconButton(
                            onClick = {
                                val q = questionDraft.trim()
                                if (q.isNotEmpty()) {
                                    onAskQuestion(q)
                                    questionDraft = ""
                                }
                            },
                            enabled = questionDraft.isNotBlank() &&
                                streamState !is MuseStreamState.Loading &&
                                streamState !is MuseStreamState.Streaming,
                            modifier = Modifier.testTag("muse_send_question_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = stringResource(R.string.muse_send_question),
                                tint = if (questionDraft.isNotBlank()) TerracottaPrimary else EspressoInk.copy(alpha = 0.35f)
                            )
                        }
                    }
                }
            }

            // Streaming / Vision Response Card
            when (streamState) {
                MuseStreamState.Idle -> Unit
                MuseStreamState.Loading -> {
                    item {
                        Surface(
                            color = CharcoalPanel,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("muse_stream_loading")
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = OchreGold
                                )
                                Text(
                                    text = stringResource(R.string.muse_thinking),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = LimestonePaperLight
                                )
                            }
                        }
                    }
                }
                is MuseStreamState.Streaming -> {
                    item {
                        MuseResponseCard(
                            heading = streamState.heading,
                            body = streamState.text,
                            isStreaming = true
                        )
                    }
                }
                is MuseStreamState.Success -> {
                    item {
                        MuseResponseCard(
                            heading = streamState.heading,
                            body = streamState.text,
                            isStreaming = false
                        )
                    }
                }
                is MuseStreamState.Error -> {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("muse_stream_error")
                        ) {
                            Text(
                                text = streamState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }
            }

            // Structured JSON Sketch Prompt Cards
            when (promptsState) {
                MusePromptsState.Idle -> Unit
                MusePromptsState.Loading -> {
                    item {
                        Surface(
                            color = LimestoneCanvas,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, LimestoneBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = TerracottaPrimary
                                )
                                Text(
                                    text = "Sketching ideas for ${equippedTool.displayName}…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = EspressoInk
                                )
                            }
                        }
                    }
                }
                is MusePromptsState.Error -> {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("muse_prompts_error")
                        ) {
                            Text(
                                text = promptsState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }
                is MusePromptsState.Success -> {
                    item {
                        Text(
                            text = "Ideas for ${promptsState.toolName}",
                            style = MaterialTheme.typography.titleMedium,
                            color = EspressoInk
                        )
                    }
                    items(promptsState.ideas) { idea ->
                        SketchPromptCard(
                            idea = idea,
                            onApplyPigment = { argb ->
                                onApplyPigment(argb)
                                onDismiss()
                            }
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun MuseResponseCard(
    heading: String,
    body: String,
    isStreaming: Boolean
) {
    Surface(
        color = CharcoalPanel,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, OchreGold.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("muse_response_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = OchreGold,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = heading.uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = OchreContainer
                )
                if (isStreaming) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(12.dp),
                        strokeWidth = 1.8.dp,
                        color = OchreGold
                    )
                }
            }
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = LimestonePaperLight
            )
        }
    }
}

@Composable
private fun SketchPromptCard(
    idea: SketchPromptIdea,
    onApplyPigment: (Long) -> Unit
) {
    val pigment = remember(idea.suggestedColorName) {
        AtelierPalette.pigments.firstOrNull {
            it.name.equals(idea.suggestedColorName, ignoreCase = true)
        }
    }
    Surface(
        color = LimestoneCanvas,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, LimestoneBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = idea.title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = EspressoInk
            )
            Text(
                text = idea.idea,
                style = MaterialTheme.typography.bodyMedium,
                color = EspressoInk
            )
            Text(
                text = "Tip: ${idea.techniqueTip}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (pigment != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Surface(
                    color = LimestonePaperLight,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, LimestoneBorder),
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable { onApplyPigment(pigment.argb) }
                        .testTag("muse_apply_pigment_${pigment.name.lowercase().replace(" ", "_")}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(pigment.color)
                                .border(1.dp, EspressoInk.copy(alpha = 0.25f), CircleShape)
                        )
                        Text(
                            text = "Use ${pigment.name}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TerracottaPrimary
                        )
                    }
                }
            }
        }
    }
}
