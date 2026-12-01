package com.ferixmc.jixyoverlay.overlay

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.foundation.Image

internal data class ChatMessage(
    val id: Long,
    val speaker: String,
    val text: String,
    val isLoading: Boolean = false
)

@Composable
internal fun ChatOverlay(
    messages: List<ChatMessage>,
    selectedImage: Bitmap?,
    onSend: (String) -> Unit,
    onPickImage: () -> Unit,
    onClose: () -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    onInteractionStart: () -> Unit,
    onDrag: (Float, Float) -> Unit,
    onInteractionEnd: () -> Unit,
    onResize: (Float, Float) -> Unit
) {
    val ink = Color(0xFF0F0F0F)
    val panel = Color(0xFF1E1E1E)
    val cyan = Color(0xFF00E5FF)
    val listState = rememberLazyListState()
    var draft by remember { mutableStateOf("") }
    val imeBottom = WindowInsets.ime.getBottom(LocalDensity.current)
    val isLoading = messages.any { it.isLoading }
    val pulseTransition = rememberInfiniteTransition(label = "send-button-pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(650, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "send-button-scale"
    )

    LaunchedEffect(messages.size, messages.lastOrNull()?.text, imeBottom) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }

    val submit = {
        if (draft.isNotBlank() || selectedImage != null) {
            val text = draft.trim()
            draft = ""
            onSend(text)
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(background = ink, surface = panel, primary = cyan, onPrimary = ink, onSurface = Color.White)) {
        Box(
            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(24.dp)).background(panel)
        ) {
            Column(
                modifier = Modifier.fillMaxSize().imePadding().padding(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxHeight().pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { onInteractionStart() },
                                onDragEnd = onInteractionEnd,
                                onDragCancel = onInteractionEnd,
                                onDrag = { change, amount ->
                                    change.consume()
                                    onDrag(amount.x, amount.y)
                                }
                            )
                        },
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text("JixyGPT", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                    Box(
                        modifier = Modifier.size(42.dp).clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF343638)).clickable(onClick = onClose),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("×", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    }
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxWidth().weight(1f).padding(top = 8.dp, bottom = 8.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(messages, key = { it.id }) { message ->
                        val mine = message.speaker == "Kamu"
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start
                        ) {
                            AnimatedVisibility(
                                visible = true,
                                enter = fadeIn(animationSpec = tween(220)) +
                                    slideInVertically(animationSpec = tween(220)) { height -> height / 3 }
                            ) {
                                Surface(
                                    modifier = Modifier.widthIn(max = 300.dp),
                                    color = if (mine) Color(0xFF303436) else Color(0xFF242729),
                                    shape = RoundedCornerShape(16.dp)
                                ) {
                                    Column(Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                                        Text(message.speaker, color = if (mine) Color(0xFFBFC9CC) else cyan, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                        Text(message.text, color = Color.White, fontSize = 14.sp, lineHeight = 19.sp)
                                    }
                                }
                            }
                        }
                    }
                }

                if (selectedImage != null) {
                    Image(
                        bitmap = selectedImage.asImageBitmap(),
                        contentDescription = "Pratinjau gambar lampiran",
                        modifier = Modifier.padding(start = 4.dp, bottom = 7.dp).size(64.dp).clip(RoundedCornerShape(12.dp)),
                        contentScale = ContentScale.Crop
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(end = 22.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp, max = 112.dp),
                        color = Color(0xFF303234),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), contentAlignment = Alignment.CenterStart) {
                            if (draft.isBlank()) Text("Tanya JixyGPT…", color = Color.LightGray, fontSize = 14.sp)
                            BasicTextField(
                                value = draft,
                                onValueChange = { draft = it },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 28.dp, max = 96.dp)
                                    .onFocusChanged { onFocusChanged(it.isFocused) },
                                textStyle = TextStyle(color = Color.White, fontSize = 14.sp, lineHeight = 19.sp),
                                cursorBrush = SolidColor(cyan),
                                maxLines = 4,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(onSend = { submit() })
                            )
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    ChatAction("＋", "Pilih gambar", onPickImage)
                    Spacer(Modifier.width(6.dp))
                    ChatAction("↑", "Kirim pesan", submit, scale = if (isLoading) pulseScale else 1f)
                }
            }

            Box(
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 3.dp, bottom = 3.dp)
                    .size(22.dp).pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { onInteractionStart() },
                            onDragEnd = onInteractionEnd,
                            onDragCancel = onInteractionEnd,
                            onDrag = { change, amount ->
                                change.consume()
                                onResize(amount.x, amount.y)
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val stroke = 2.dp.toPx()
                    val inset = 3.dp.toPx()
                    for (line in 0..2) {
                        val offset = line * 5.dp.toPx()
                        drawLine(
                            color = cyan,
                            start = androidx.compose.ui.geometry.Offset(size.width - inset - offset, size.height - inset),
                            end = androidx.compose.ui.geometry.Offset(size.width - inset, size.height - inset - offset),
                            strokeWidth = stroke
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatAction(label: String, description: String, onClick: () -> Unit, scale: Float = 1f) {
    Box(
        modifier = Modifier.size(44.dp).scale(scale).clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF303234)).clickable(onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = Color(0xFF00E5FF), fontSize = 23.sp, fontWeight = FontWeight.Bold)
    }
}
