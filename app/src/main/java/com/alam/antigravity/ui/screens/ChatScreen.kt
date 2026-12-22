package com.alam.antigravity.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.spacer
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import com.alam.antigravity.R
import com.alam.antigravity.llm.ChatMessage
import com.alam.antigravity.llm.ModelInfo
import com.alam.antigravity.llm.ProviderRouter
import com.alam.antigravity.llm.SlotName
import com.alam.antigravity.ui.theme.Glass
import com.alam.antigravity.ui.theme.GlassCard
import com.alam.antigravity.ui.theme.GlassPill
import com.alam.antigravity.ui.theme.SlimFloatingComposer
import com.alam.antigravity.ui.theme.AntigravityTheme
import kotlinx.coroutines.flow.collectAsStateWithLifecycle
import org.koin.androidx.compose.getViewModel

/**
 * ChatScreen - Streaming messages, tool-call trace cards, diff viewer, slot picker pill
 */
@Composable
fun ChatScreen(
    providerRouter: ProviderRouter = getViewModel(),
    modifier: Modifier = Modifier
) {
    val themeName by providerRouter.settingsStore?.theme?.collectAsStateWithLifecycle() ?: "OBSIDIAN_DARK"
    val currentSlot by providerRouter.currentSlot.collectAsStateWithLifecycle()
    val activeAdapter by providerRouter.activeAdapter.collectAsStateWithLifecycle()

    var messageText by remember { mutableStateOf("") }
    var isStreaming by remember { mutableStateOf(false) }
    
    val messages = remember { mutableStateListOf<ChatMessage>() }
    
    AntigravityTheme(themeName = themeName) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Slot Picker Pill Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SlotName.values().forEach { slot ->
                    val isActive = slot == currentSlot
                    GlassPill(
                        themeName = themeName,
                        selected = isActive,
                        onClick = { providerRouter.setActiveSlot(slot) }
                    ) {
                        Text(
                            text = slot.name,
                            fontSize = 12.sp,
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                            color = if (isActive) Color.White else AntigravityTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                
                // Model Picker Pill
                GlassPill(themeName = themeName, selected = false, onClick = { /* TODO: Model picker */ }) {
                    Text(
                        text = activeAdapter?.providerId?.uppercase() ?: "SELECT MODEL",
                        fontSize = 12.sp,
                        color = AntigravityTheme.colorScheme.onSurfaceVariant
                    )
                    Icon(painterResource(R.drawable.ic_expand_more), contentDescription = null, tint = AntigravityTheme.colorScheme.onSurfaceVariant)
                }
            }
            
            // Messages List
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                reverseLayout = true
            ) {
                items(messages.reversed()) { message ->
                    MessageBubble(message = message, themeName = themeName)
                }
            }
            
            // Streaming indicator
            if (isStreaming) {
                GlassCard(themeName = themeName) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        androidx.compose.foundation.layout.Box(
                            modifier = Modifier.size(16.dp)
                                .background(Color(0xFF2F71E3), androidx.compose.foundation.shape.CircleShape)
                        )
                        Text("Streaming...", fontSize = 14.sp, color = AntigravityTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            
            // Composer Bar
            SlimFloatingComposer(themeName = themeName) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { /* Attach file */ }) {
                        Icon(painterResource(R.drawable.ic_attach), contentDescription = "Attach", tint = AntigravityTheme.colorScheme.onSurfaceVariant)
                    }
                    
                    androidx.compose.material3.TextField(
                        value = messageText,
                        onValueChange = { messageText = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        placeholder = { Text("Ask anything, @ to mention, / for actions") },
                        singleLine = true,
                        colors = androidx.compose.material3.TextFieldDefaults.textFieldColors(
                            containerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            disabledIndicatorColor = Color.Transparent
                        )
                    )
                    
                    IconButton(onClick = { /* Voice input */ }) {
                        Icon(painterResource(R.drawable.ic_mic), contentDescription = "Voice", tint = AntigravityTheme.colorScheme.onSurfaceVariant)
                    }
                    
                    IconButton(onClick = { 
                        if (messageText.isNotBlank()) {
                            sendMessage(messageText)
                            messageText = ""
                        }
                    }) {
                        Icon(painterResource(R.drawable.ic_send), contentDescription = "Send", tint = Color(0xFF2F71E3))
                    }
                }
            }
        }
    }
}

@Composable
fun MessageBubble(
    message: ChatMessage,
    themeName: String
) {
    val isUser = message.role == "user"
    
    GlassCard(themeName = themeName) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
            ) {
                Text(
                    text = message.role.uppercase(),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isUser) Color(0xFF2F71E3) else Color(0xFF10B981)
                )
            }
            
            androidx.compose.foundation.layout.Spacer(modifier = Modifier.height(8.dp))
            
            Text(
                text = message.content,
                fontSize = 14.sp,
                color = AntigravityTheme.colorScheme.onSurface
            )
            
            // Tool calls display
            message.toolCalls?.forEach { toolCall ->
                androidx.compose.foundation.layout.Spacer(modifier = Modifier.height(8.dp))
                ToolCallCard(toolCall = toolCall, themeName = themeName)
            }
        }
    }
}

@Composable
fun ToolCallCard(
    toolCall: com.alam.antigravity.llm.ToolCall,
    themeName: String
) {
    GlassCard(themeName = themeName) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "🔧 ${toolCall.function.name}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFF8B5CF6)
                )
                Text(
                    text = toolCall.id.takeLast(8),
                    fontSize = 10.sp,
                    color = AntigravityTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = toolCall.function.arguments,
                fontSize = 11.sp,
                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                color = AntigravityTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun Row(
    modifier: Modifier = Modifier,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
    verticalAlignment: Alignment.Vertical = Alignment.Top,
    content: @Composable () -> Unit
) = androidx.compose.foundation.layout.Row(modifier, horizontalArrangement, verticalAlignment, content)

private fun sendMessage(text: String) {
    // TODO: Implement streaming chat via providerRouter
}