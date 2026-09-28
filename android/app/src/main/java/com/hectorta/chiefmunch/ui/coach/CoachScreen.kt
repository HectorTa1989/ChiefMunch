package com.hectorta.chiefmunch.ui.coach

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.*
import com.hectorta.chiefmunch.AppContainer
import com.hectorta.chiefmunch.models.ChatMessage
import com.hectorta.chiefmunch.ui.theme.*
import java.text.SimpleDateFormat
import java.util.*

// ─────────────────────────────────────────────────────────────
// Coach Screen — matches ai_nutrition_coach_chat_1/2 stitch
// Dark bg, cyan AI bubbles (dark text on cyan), dark user bubbles
// ─────────────────────────────────────────────────────────────

@Composable
fun CoachScreen(container: AppContainer) {
    val vm: CoachViewModel = androidx.lifecycle.viewmodel.compose.viewModel {
        CoachViewModel(container)
    }
    val messages by vm.messages.collectAsState()
    val isTyping by vm.isTyping.collectAsState()
    var inputText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val keyboard = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }

    // Auto-scroll to latest message
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size - 1)
    }

    // The nav host ignores the Scaffold padding, so keep the input bar clear of the
    // bottom tab bar (64.dp above the system nav bar) and, while typing, of the keyboard.
    @OptIn(ExperimentalLayoutApi::class)
    val imeVisible = WindowInsets.isImeVisible

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgBase)
            .statusBarsPadding()
            .then(
                if (imeVisible) Modifier.imePadding()
                else Modifier.navigationBarsPadding().padding(bottom = 64.dp)
            )
    ) {
        // ── Header bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(BgSurface)
                .border(
                    width = 0.5.dp,
                    color = BgOverlay
                )
                .padding(vertical = 14.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    "ChiefMunch AI Coach",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                )
            }
        }

        // ── Message list
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Group timestamp at top
            if (messages.isNotEmpty()) {
                item {
                    Text(
                        text = formatTimestamp(messages.first().timestamp.toEpochMilli()),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Spacer(Modifier.height(4.dp))
                }
            }

            items(messages, key = { it.id }) { msg ->
                ChatBubble(message = msg)
            }

            if (isTyping) {
                item { TypingIndicator() }
            }
        }

        // ── Input bar — matches stitch bottom bar design
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(BgSurface)
                .border(
                    width = 0.5.dp,
                    color = BgOverlay
                )
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = {
                    Text("Type your message...", color = TextMuted)
                },
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focusRequester),
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CyanAccent,
                    unfocusedBorderColor = BgOverlay,
                    focusedContainerColor = BgSurface2,
                    unfocusedContainerColor = BgSurface2,
                    cursorColor = CyanAccent,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                ),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = {
                    if (inputText.isNotBlank()) {
                        vm.sendMessage(inputText.trim())
                        inputText = ""
                        keyboard?.hide()
                    }
                })
            )

            Spacer(Modifier.width(8.dp))

            // Send button
            IconButton(
                onClick = {
                    if (inputText.isNotBlank()) {
                        vm.sendMessage(inputText.trim())
                        inputText = ""
                        keyboard?.hide()
                    }
                },
                modifier = Modifier
                    .size(44.dp)
                    .background(
                        if (inputText.isNotBlank()) CyanAccent else BgSurface2,
                        CircleShape
                    )
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Send",
                    tint = if (inputText.isNotBlank()) BgBase else TextMuted,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(Modifier.width(6.dp))

            // Voice button
            IconButton(
                onClick = vm::startVoiceInput,
                modifier = Modifier.size(44.dp)
            ) {
                Icon(
                    Icons.Default.Mic,
                    contentDescription = "Voice",
                    tint = CyanAccent,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────
// Chat Bubble
// AI (left): cyan fill, dark text, chef "C" avatar
// User (right): dark surface fill, light text
// ─────────────────────────────────────────────────────────────

@Composable
private fun ChatBubble(message: ChatMessage) {
    val isAI = !message.isFromUser

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isAI) Arrangement.Start else Arrangement.End,
        verticalAlignment = Alignment.Bottom
    ) {
        if (isAI) {
            // Chef avatar
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .background(CyanAccent, CircleShape)
            ) {
                Text(
                    "C",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.ExtraBold,
                        color = BgBase,
                        fontSize = 18.sp
                    )
                )
            }
            Spacer(Modifier.width(8.dp))
        }

        Box(
            modifier = Modifier
                .widthIn(max = 280.dp)
                .clip(
                    RoundedCornerShape(
                        topStart = if (isAI) 4.dp else 18.dp,
                        topEnd = 18.dp,
                        bottomStart = 18.dp,
                        bottomEnd = if (isAI) 18.dp else 4.dp
                    )
                )
                .background(if (isAI) CyanAccent else BgSurface2)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Text(
                text = message.content,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isAI) BgBase else TextPrimary
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────
// Typing indicator (three dots pulsing)
// ─────────────────────────────────────────────────────────────

@Composable
private fun TypingIndicator() {
    val infiniteTransition = rememberInfiniteTransition(label = "typing")
    val alpha by infiniteTransition.animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "alpha"
    )

    Row(
        verticalAlignment = Alignment.Bottom
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(36.dp)
                .background(CyanAccent, CircleShape)
        ) {
            Text("C", style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.ExtraBold, color = BgBase, fontSize = 18.sp
            ))
        }
        Spacer(Modifier.width(8.dp))
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(18.dp))
                .background(CyanAccent)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(3) { i ->
                val dotAlpha by rememberInfiniteTransition(label = "dot$i").animateFloat(
                    initialValue = 0.3f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(500, delayMillis = i * 150),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "dot${i}alpha"
                )
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .background(BgBase.copy(alpha = dotAlpha), CircleShape)
                )
            }
        }
    }
}

private fun formatTimestamp(ts: Long): String {
    val sdf = SimpleDateFormat("EEEE, h:mm a", Locale.getDefault())
    return sdf.format(Date(ts))
}
