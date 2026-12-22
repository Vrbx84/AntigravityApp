package com.alam.antigravity.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.spacer
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alam.antigravity.R
import com.alam.antigravity.llm.ProviderConfig
import com.alam.antigravity.llm.ProviderRouter
import com.alam.antigravity.llm.WireProtocol
import com.alam.antigravity.ui.theme.Glass
import com.alam.antigravity.ui.theme.GlassCard
import com.alam.antigravity.ui.theme.AntigravityTheme
import kotlinx.coroutines.flow.collectAsStateWithLifecycle
import org.koin.androidx.compose.getViewModel

/**
 * ProvidersScreen - BYOK keys, 1-tap presets, Load Models, Test Ping, Failover order
 */
@Composable
fun ProvidersScreen(
    providerRouter: ProviderRouter = getViewModel(),
    modifier: Modifier = Modifier
) {
    val themeName by providerRouter.settingsStore?.theme?.collectAsStateWithLifecycle() ?: "OBSIDIAN_DARK"
    val providerConfigs = remember { mutableStateListOf<ProviderConfig>() }
    
    // Preset providers
    val presets = listOf(
        ProviderConfig("openrouter", "OpenRouter", "https://openrouter.ai/api/v1", WireProtocol.OPENAI_COMPATIBLE, extraHeaders = mapOf("HTTP-Referer" to "https://antigravity.app", "X-OpenRouter-Title" to "Antigravity")),
        ProviderConfig("nvidia", "NVIDIA NIM", "https://integrate.api.nvidia.com/v1", WireProtocol.OPENAI_COMPATIBLE),
        ProviderConfig("gemini", "Google Gemini", "https://generativelanguage.googleapis.com/v1beta", WireProtocol.GEMINI_NATIVE, authHeaderName = "x-goog-api-key", authPrefix = ""),
        ProviderConfig("anthropic", "Anthropic Claude", "https://api.anthropic.com/v1", WireProtocol.ANTHROPIC_NATIVE, authHeaderName = "x-api-key", authPrefix = ""),
        ProviderConfig("groq", "Groq", "https://api.groq.com/openai/v1", WireProtocol.OPENAI_COMPATIBLE),
        ProviderConfig("deepseek", "DeepSeek", "https://api.deepseek.com/v1", WireProtocol.OPENAI_COMPATIBLE),
        ProviderConfig("ollama", "Ollama/vLLM", "http://localhost:11434/v1", WireProtocol.OPENAI_COMPATIBLE, authPrefix = ""),
    )

    AntigravityTheme(themeName = themeName) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Text("API Keys & Models", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = AntigravityTheme.colorScheme.onBackground)
            Text("Add your API keys to enable providers. Keys are encrypted with AES-256-GCM in Android Keystore.", fontSize = 13.sp, color = AntigravityTheme.colorScheme.onSurfaceVariant)
            
            // Provider Cards
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(presets) { config ->
                    ProviderCard(
                        config = config,
                        themeName = themeName,
                        onSaveKey = { key ->
                            providerRouter.tinkVault?.storeKey(config.providerId, key)
                            providerRouter.modelDiscovery?.fetchProviderModels(config.providerId)
                        },
                        onLoadModels = { providerRouter.modelDiscovery?.fetchProviderModels(config.providerId) },
                        onTestPing = { 
                            providerRouter.adapters[config.providerId]?.ping()?.onSuccess { health ->
                                // Show toast/snackbar
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun ProviderCard(
    config: ProviderConfig,
    themeName: String,
    onSaveKey: (String) -> Unit,
    onLoadModels: () -> Unit,
    onTestPing: () -> Unit
) {
    var apiKey by remember { mutableStateOf("") }
    var showKey by remember { mutableStateOf(false) }
    var modelsLoaded by remember { mutableStateOf(false) }
    var models by remember { mutableStateOf<List<com.alam.antigravity.llm.ModelInfo>>(emptyList()) }
    
    GlassCard(themeName = themeName) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(config.displayName, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = AntigravityTheme.colorScheme.onSurface)
                    Text(config.baseUrl, fontSize = 11.sp, color = AntigravityTheme.colorScheme.onSurfaceVariant)
                }
                
                // Protocol badge
                GlassPill(themeName = themeName, selected = false, onClick = {}) {
                    Text(config.wireProtocol.name, fontSize = 10.sp, color = AntigravityTheme.colorScheme.onSurfaceVariant)
                }
            }
            
            androidx.compose.foundation.layout.Spacer(modifier = Modifier.height(12.dp))
            
            // API Key Input
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    placeholder = { Text("Enter API key (sk-or-..., nvapi-..., etc.)") },
                    singleLine = true,
                    visualTransformation = if (showKey) androidx.compose.material3.VisualTransformation.None else androidx.compose.material3.PasswordVisualTransformation(),
                    colors = androidx.compose.material3.TextFieldDefaults.textFieldColors(
                        containerColor = Color.Transparent,
                        focusedIndicatorColor = Color(0xFF2F71E3),
                        unfocusedIndicatorColor = AntigravityTheme.colorScheme.outlineVariant
                    )
                )
                
                IconButton(onClick = { showKey = !showKey }) {
                    Icon(painterResource(if (showKey) R.drawable.ic_visibility_off else R.drawable.ic_visibility), contentDescription = "Toggle visibility")
                }
                
                Button(onClick = { if (apiKey.isNotBlank()) onSaveKey(apiKey) }) {
                    Text("Save", fontSize = 12.sp)
                }
            }
            
            androidx.compose.foundation.layout.Spacer(modifier = Modifier.height(8.dp))
            
            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(onClick = onLoadModels) {
                    Text("Load Models", fontSize = 12.sp)
                }
                Button(onClick = onTestPing) {
                    Text("Test Ping", fontSize = 12.sp)
                }
            }
            
            // Models List
            if (modelsLoaded && models.isNotEmpty()) {
                androidx.compose.foundation.layout.Spacer(modifier = Modifier.height(12.dp))
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    models.forEach { model ->
                        GlassPill(themeName = themeName, selected = false, onClick = {}) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(model.name, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                    Text("${model.contextLength} tokens • ${if (model.supportsVision) "👁 " else ""}${if (model.supportsTools) "🔧 " else ""}${if (model.isFree) "FREE" else "PAID"}", fontSize = 10.sp, color = AntigravityTheme.colorScheme.onSurfaceVariant)
                                }
                                if (model.isExacto) {
                                    Text("EXACTO", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFF10B981))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}