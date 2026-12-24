package com.pocketagent.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketagent.app.data.ChatMessage
import com.pocketagent.app.data.EngineMode
import com.pocketagent.app.data.MessageSender
import com.pocketagent.app.data.OrbState
import com.pocketagent.app.engine.EngineStatus
import com.pocketagent.app.ui.components.VoiceOrb
import com.pocketagent.app.ui.theme.AccentBlue
import com.pocketagent.app.ui.theme.AccentCyan
import com.pocketagent.app.ui.theme.AccentViolet
import com.pocketagent.app.ui.theme.StatusAmber
import com.pocketagent.app.ui.theme.StatusGreen
import com.pocketagent.app.ui.theme.StatusRed
import com.pocketagent.app.ui.theme.SurfaceCard
import com.pocketagent.app.ui.theme.SurfaceDeep
import com.pocketagent.app.ui.theme.SurfaceElevated
import com.pocketagent.app.ui.theme.TextPrimary
import com.pocketagent.app.ui.theme.TextSecondary

@Composable
fun HomeScreen(
    messages: List<ChatMessage>,
    engineStatus: EngineStatus,
    orbState: OrbState,
    isLiveCallActive: Boolean,
    isMuted: Boolean,
    onSendPrompt: (String) -> Unit,
    onToggleLiveCall: () -> Unit,
    onToggleMute: () -> Unit,
    modifier: Modifier = Modifier
) {
    var inputText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        SurfaceDeep,
                        Color(0xFF0A0F1D),
                        SurfaceDeep
                    )
                )
            )
            .imePadding()
    ) {
        // Engine status pill
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            val badgeColor = if (engineStatus.mode == EngineMode.NATIVE_LLAMA_CPP) StatusGreen else StatusAmber
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(SurfaceCard)
                    .border(1.dp, badgeColor.copy(alpha = 0.35f), RoundedCornerShape(50))
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(badgeColor)
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    text = engineStatus.badgeText,
                    color = badgeColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.6.sp
                )
            }
        }

        // Animated voice orb hero
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            VoiceOrb(
                orbState = orbState,
                size = if (isLiveCallActive) 148.dp else 124.dp,
                onClick = onToggleLiveCall
            )
            Text(
                text = when {
                    isLiveCallActive && isMuted -> "Live Call • Muted"
                    orbState == OrbState.LISTENING -> "Listening..."
                    orbState == OrbState.THINKING -> "Thinking..."
                    else -> "Tap orb to start Live Call"
                },
                color = TextSecondary,
                fontSize = 13.sp
            )
        }

        // Conversation stream
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(messages, key = { it.id }) { msg ->
                MessageBubble(message = msg)
            }
        }

        // Bottom pill input bar with Mic & Live Call buttons
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            shape = RoundedCornerShape(28.dp),
            color = SurfaceElevated,
            tonalElevation = 6.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 1.dp,
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                AccentCyan.copy(alpha = 0.35f),
                                AccentBlue.copy(alpha = 0.35f),
                                AccentViolet.copy(alpha = 0.35f)
                            )
                        ),
                        shape = RoundedCornerShape(28.dp)
                    )
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = if (isLiveCallActive) onToggleMute else onToggleLiveCall,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = if (isLiveCallActive && isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                        contentDescription = if (isMuted) "Unmute microphone" else "Voice input",
                        tint = if (isLiveCallActive && !isMuted) AccentCyan else TextSecondary
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (inputText.isEmpty()) {
                        Text(
                            text = "Ask or command your device...",
                            color = TextSecondary.copy(alpha = 0.7f),
                            fontSize = 14.sp
                        )
                    }
                    BasicTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        textStyle = TextStyle(color = TextPrimary, fontSize = 14.sp),
                        cursorBrush = SolidColor(AccentCyan),
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (inputText.isNotBlank()) {
                    IconButton(
                        onClick = {
                            onSendPrompt(inputText)
                            inputText = ""
                        },
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(listOf(AccentBlue, AccentViolet))
                            )
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send prompt",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                } else {
                    IconButton(
                        onClick = onToggleLiveCall,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(
                                if (isLiveCallActive) {
                                    SolidColor(StatusRed)
                                } else {
                                    Brush.linearGradient(listOf(AccentCyan, AccentBlue, AccentViolet))
                                }
                            )
                    ) {
                        Icon(
                            imageVector = if (isLiveCallActive) Icons.Default.CallEnd else Icons.Default.Call,
                            contentDescription = if (isLiveCallActive) "End Live Call" else "Start Live Call",
                            tint = Color.White,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageBubble(message: ChatMessage) {
    val isUser = message.sender == MessageSender.USER
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.84f)
                .clip(
                    RoundedCornerShape(
                        topStart = 18.dp,
                        topEnd = 18.dp,
                        bottomStart = if (isUser) 18.dp else 6.dp,
                        bottomEnd = if (isUser) 6.dp else 18.dp
                    )
                )
                .background(
                    if (isUser) {
                        Brush.linearGradient(listOf(Color(0xFF1F3B78), Color(0xFF392B75)))
                    } else {
                        SolidColor(SurfaceCard)
                    }
                )
                .border(
                    width = 1.dp,
                    color = if (isUser) AccentBlue.copy(alpha = 0.4f) else Color.White.copy(alpha = 0.06f),
                    shape = RoundedCornerShape(
                        topStart = 18.dp,
                        topEnd = 18.dp,
                        bottomStart = if (isUser) 18.dp else 6.dp,
                        bottomEnd = if (isUser) 6.dp else 18.dp
                    )
                )
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            if (!message.actionBadge.isNullOrBlank()) {
                Text(
                    text = message.actionBadge,
                    color = AccentCyan,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.7.sp
                )
                Spacer(Modifier.height(4.dp))
            }
            Text(
                text = message.text,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
                lineHeight = 20.sp
            )
        }
    }
}
