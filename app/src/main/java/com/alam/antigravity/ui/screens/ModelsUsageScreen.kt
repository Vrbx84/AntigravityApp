package com.alam.antigravity.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alam.antigravity.data.prefs.SettingsSnapshot
import com.alam.antigravity.llm.ModelInfo
import com.alam.antigravity.llm.ModelSlot
import com.alam.antigravity.llm.ModelsFetchResult
import com.alam.antigravity.llm.PingResult
import com.alam.antigravity.llm.ProviderConfig
import com.alam.antigravity.llm.ProviderPresets
import com.alam.antigravity.llm.WireProtocol
import com.alam.antigravity.ui.MainUiState
import com.alam.antigravity.ui.components.IconKind
import com.alam.antigravity.ui.components.VectorIcon
import com.alam.antigravity.ui.theme.GlassCard
import com.alam.antigravity.ui.theme.GlassPill
import com.alam.antigravity.ui.theme.LocalGlassPalette
import kotlinx.coroutines.launch

private enum class HubTab(val label: String) {
    PROVIDERS("Providers"),
    SLOTS("Slots"),
    USAGE("Usage")
}

@Composable
fun ModelsUsageScreen(
    ui: MainUiState,
    settings: SettingsSnapshot,
    maskedKeyFor: (String) -> String,
    hasKeyFor: (String) -> Boolean,
    onBack: () -> Unit,
    onSaveProvider: (ProviderConfig, String?) -> Unit,
    onDeleteProvider: (String) -> Unit,
    onToggleEnabled: (ProviderConfig) -> Unit,
    onMovePriority: (ProviderConfig, Boolean) -> Unit,
    onSelectModel: (ProviderConfig, String) -> Unit,
    onTestPing: suspend (ProviderConfig) -> PingResult,
    onLoadModels: suspend (ProviderConfig) -> ModelsFetchResult,
    onBindSlot: (ModelSlot, String, String) -> Unit
) {
    val p = LocalGlassPalette.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf(HubTab.PROVIDERS) }
    var editingProvider by remember { mutableStateOf<ProviderConfig?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var modelPickerFor by remember { mutableStateOf<ProviderConfig?>(null) }
    var busyProviderId by remember { mutableStateOf<String?>(null) }
    var statusMessages by remember { mutableStateOf<Map<String, Pair<Boolean, String>>>(emptyMap()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(p.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(p.glassTop)
                        .border(1.dp, p.glassBorder, CircleShape)
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    VectorIcon(IconKind.BACK, p.textPrimary, size = 18.dp)
                }
                Column {
                    Text("Models & Usage", color = p.textPrimary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Text("BYOK Multi-Provider Hub (AES-256-GCM)", color = p.textSecondary, fontSize = 11.sp)
                }
            }

            if (tab == HubTab.PROVIDERS) {
                GlassPill(
                    selected = true,
                    onClick = { editingProvider = null; showAddDialog = true },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        VectorIcon(IconKind.PLUS, p.accent, size = 14.dp)
                        Text("Add", color = p.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }

        // Segmented Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(p.surface)
                .border(1.dp, p.glassBorder, RoundedCornerShape(14.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            HubTab.entries.forEach { t ->
                val active = tab == t
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) p.accent else Color.Transparent)
                        .clickable { tab = t }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = t.label,
                        color = if (active) Color.White else p.textSecondary,
                        fontSize = 12.5.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }
        }

        when (tab) {
            HubTab.PROVIDERS -> {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 1-Tap Presets Strip
                    item {
                        Text("Quick Add Preset", color = p.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ProviderPresets.all.forEach { preset ->
                                GlassPill(
                                    onClick = {
                                        editingProvider = ProviderConfig(
                                            displayName = preset.displayName,
                                            protocol = preset.protocol,
                                            baseUrl = preset.baseUrl,
                                            selectedModel = preset.defaultModel,
                                            authHeaderName = preset.authHeaderName,
                                            authPrefix = preset.authPrefix,
                                            extraHeadersJson = preset.extraHeadersJson,
                                            requiresKey = preset.requiresKey
                                        )
                                        showAddDialog = true
                                    },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp)
                                ) {
                                    Text("${preset.badge} · ${preset.displayName}", color = p.textPrimary, fontSize = 11.5.sp)
                                }
                            }
                        }
                    }

                    if (ui.providers.isEmpty()) {
                        item {
                            GlassCard(cornerRadius = 16.dp) {
                                Text("No providers yet", color = p.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "Tap any preset above (OpenRouter, NVIDIA NIM, Gemini, Claude, OpenAI, Groq, DeepSeek, Ollama, or Custom) to add your own API key.",
                                    color = p.textSecondary,
                                    fontSize = 12.5.sp,
                                    lineHeight = 18.sp
                                )
                            }
                        }
                    } else {
                        items(ui.providers, key = { it.id }) { provider ->
                            val idx = ui.providers.indexOf(provider)
                            val keySaved = !provider.requiresKey || hasKeyFor(provider.id)
                            val busy = busyProviderId == provider.id
                            val status = statusMessages[provider.id]

                            GlassCard(
                                cornerRadius = 16.dp,
                                highlighted = provider.enabled && keySaved && provider.selectedModel.isNotBlank()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = provider.displayName,
                                            color = p.textPrimary,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "${provider.protocol.label} · ${if (provider.requiresKey) maskedKeyFor(provider.id).ifBlank { "No key" } else "No key needed"}",
                                            color = if (keySaved) p.textSecondary else p.warning,
                                            fontSize = 11.sp
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .clickable(enabled = idx > 0) { onMovePriority(provider, true) },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            VectorIcon(IconKind.UP, if (idx > 0) p.textPrimary else p.textSecondary.copy(0.3f), 14.dp)
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .clickable(enabled = idx < ui.providers.lastIndex) { onMovePriority(provider, false) },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            VectorIcon(IconKind.DOWN, if (idx < ui.providers.lastIndex) p.textPrimary else p.textSecondary.copy(0.3f), 14.dp)
                                        }
                                        Switch(
                                            checked = provider.enabled,
                                            onCheckedChange = { onToggleEnabled(provider) },
                                            colors = SwitchDefaults.colors(
                                                checkedThumbColor = Color.White,
                                                checkedTrackColor = p.accent
                                            )
                                        )
                                    }
                                }

                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Model: ${provider.selectedModel.ifBlank { "(none selected)" }}",
                                    color = p.textPrimary,
                                    fontSize = 12.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (provider.totalCalls > 0L || provider.cachedModels.isNotEmpty()) {
                                    Text(
                                        text = "${provider.cachedModels.size} cached · ${provider.totalCalls} calls · ${provider.avgLatencyMs}ms avg",
                                        color = p.textSecondary,
                                        fontSize = 11.sp
                                    )
                                }

                                // Non-truncated expandable status / error line
                                val displayMsg = status?.second ?: provider.lastError.takeIf { it.isNotBlank() }
                                val isOk = status?.first ?: false
                                if (!displayMsg.isNullOrBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (isOk) p.success.copy(0.12f) else p.danger.copy(0.12f))
                                            .border(1.dp, if (isOk) p.success.copy(0.4f) else p.danger.copy(0.4f), RoundedCornerShape(10.dp))
                                            .padding(8.dp)
                                    ) {
                                        Text(
                                            text = displayMsg,
                                            color = if (isOk) p.success else p.danger,
                                            fontSize = 11.5.sp,
                                            lineHeight = 16.sp
                                        )
                                    }
                                }

                                Spacer(Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    GlassPill(
                                        onClick = {
                                            if (!busy) {
                                                scope.launch {
                                                    busyProviderId = provider.id
                                                    val res = onLoadModels(provider)
                                                    busyProviderId = null
                                                    statusMessages = statusMessages + (provider.id to (res.success to res.message))
                                                    if (res.success) {
                                                        modelPickerFor = provider.copy(cachedModels = res.models)
                                                    }
                                                }
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        if (busy) {
                                            CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 1.5.dp, color = p.accent)
                                        } else {
                                            Text("Load Models", color = p.textPrimary, fontSize = 11.sp)
                                        }
                                    }
                                    if (provider.cachedModels.isNotEmpty()) {
                                        GlassPill(
                                            onClick = { modelPickerFor = provider },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            Text("Pick (${provider.cachedModels.size})", color = p.textPrimary, fontSize = 11.sp)
                                        }
                                    }
                                    GlassPill(
                                        onClick = {
                                            if (!busy) {
                                                scope.launch {
                                                    busyProviderId = provider.id
                                                    val res = onTestPing(provider)
                                                    busyProviderId = null
                                                    statusMessages = statusMessages + (provider.id to (res.success to "${res.latencyMs}ms · ${res.message}"))
                                                }
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text("Ping", color = p.accent, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                    }
                                    Spacer(Modifier.weight(1f))
                                    Text(
                                        text = "Edit",
                                        color = p.textSecondary,
                                        fontSize = 11.5.sp,
                                        modifier = Modifier
                                            .clickable {
                                                editingProvider = provider
                                                showAddDialog = true
                                            }
                                            .padding(horizontal = 6.dp, vertical = 4.dp)
                                    )
                                    VectorIcon(
                                        IconKind.TRASH,
                                        p.danger.copy(alpha = 0.85f),
                                        size = 15.dp,
                                        modifier = Modifier
                                            .clickable { onDeleteProvider(provider.id) }
                                            .padding(2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HubTab.SLOTS -> {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Text(
                            text = "Assign specific providers & models to workflow slots. Auto uses your highest-priority ready provider with failover.",
                            color = p.textSecondary,
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp
                        )
                    }
                    items(ModelSlot.entries) { slot ->
                        val binding = settings.slotBindings[slot].orEmpty()
                        val boundProvider = binding.substringBefore('|', "")
                        val boundModel = binding.substringAfter('|', "")
                        val providerName = ui.providers.firstOrNull { it.id == boundProvider }?.displayName

                        GlassCard(cornerRadius = 16.dp) {
                            Text(slot.title, color = p.textPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                            Text(slot.subtitle, color = p.textSecondary, fontSize = 11.5.sp)
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = if (providerName != null && boundModel.isNotBlank()) {
                                    "Bound: $providerName · $boundModel"
                                } else {
                                    "Bound: Auto (priority failover)"
                                },
                                color = if (providerName != null) p.accent else p.textSecondary,
                                fontSize = 12.sp
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                GlassPill(
                                    selected = binding.isBlank(),
                                    onClick = { onBindSlot(slot, "", "") },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text("Auto", color = p.textPrimary, fontSize = 11.sp)
                                }
                                ui.providers.filter { it.enabled && it.selectedModel.isNotBlank() }.forEach { prov ->
                                    val targetModel = if (slot == ModelSlot.VISION) {
                                        prov.cachedModels.firstOrNull { it.supportsVision }?.id ?: prov.selectedModel
                                    } else prov.selectedModel
                                    val isSelected = boundProvider == prov.id && boundModel == targetModel
                                    GlassPill(
                                        selected = isSelected,
                                        onClick = { onBindSlot(slot, prov.id, targetModel) },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text("${prov.displayName} · ${targetModel.substringAfterLast('/').take(16)}", color = p.textPrimary, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            HubTab.USAGE -> {
                val totalCalls = ui.providers.sumOf { it.totalCalls }.coerceAtLeast(0L)
                val totalTokens = ui.providers.sumOf { it.totalPromptTokens + it.totalCompletionTokens }

                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        GlassCard(cornerRadius = 18.dp) {
                            Text("Token & Call Overview", color = p.textPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                UsageRing(label = "Calls", valueText = "$totalCalls", progress = (totalCalls / 100f).coerceIn(0.08f, 1f), color = p.accent)
                                UsageRing(label = "Tokens", valueText = formatShortCount(totalTokens), progress = (totalTokens / 50_000f).coerceIn(0.08f, 1f), color = p.success)
                                UsageRing(label = "Keys", valueText = "${ui.storedKeyCount}", progress = (ui.storedKeyCount / 6f).coerceIn(0.08f, 1f), color = p.warning)
                            }
                        }
                    }

                    if (ui.providers.isNotEmpty()) {
                        item {
                            Text("Per Provider", color = p.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                        items(ui.providers, key = { "u_${it.id}" }) { prov ->
                            val tok = prov.totalPromptTokens + prov.totalCompletionTokens
                            GlassCard(cornerRadius = 14.dp, contentPadding = PaddingValues(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(prov.displayName, color = p.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                                        Text("${prov.totalCalls} calls · ${prov.avgLatencyMs}ms avg", color = p.textSecondary, fontSize = 11.sp)
                                    }
                                    Text("${formatShortCount(tok)} tok", color = p.accent, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }

                    if (ui.usageLogs.isNotEmpty()) {
                        item {
                            Text("Recent Requests", color = p.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                        items(ui.usageLogs, key = { it.id }) { log ->
                            GlassCard(cornerRadius = 12.dp, contentPadding = PaddingValues(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${log.providerName} · ${log.modelId.substringAfterLast('/')}",
                                        color = p.textPrimary,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = if (log.success) "${log.latencyMs}ms" else "FAIL",
                                        color = if (log.success) p.success else p.danger,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                if (!log.success && log.errorSummary.isNotBlank()) {
                                    Text(log.errorSummary, color = p.danger.copy(0.9f), fontSize = 10.5.sp, lineHeight = 14.sp)
                                } else {
                                    Text(
                                        "${log.promptTokens} in / ${log.completionTokens} out · ${formatRelativeAge(log.createdAt)}",
                                        color = p.textSecondary,
                                        fontSize = 10.5.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        ProviderEditDialog(
            initial = editingProvider,
            hasExistingKey = editingProvider?.let { hasKeyFor(it.id) } ?: false,
            maskedExistingKey = editingProvider?.let { maskedKeyFor(it.id) } ?: "",
            onDismiss = { showAddDialog = false },
            onSave = { cfg, newKey ->
                onSaveProvider(cfg, newKey)
                showAddDialog = false
            }
        )
    }

    modelPickerFor?.let { prov ->
        ModelPickerDialog(
            providerName = prov.displayName,
            models = prov.cachedModels,
            currentModel = prov.selectedModel,
            onDismiss = { modelPickerFor = null },
            onPick = { chosen ->
                onSelectModel(prov, chosen)
                modelPickerFor = null
            }
        )
    }
}

@Composable
private fun UsageRing(label: String, valueText: String, progress: Float, color: Color) {
    val p = LocalGlassPalette.current
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(modifier = Modifier.size(68.dp), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round)
                drawArc(
                    color = p.glassBorderStrong,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = stroke
                )
                drawArc(
                    color = color,
                    startAngle = -90f,
                    sweepAngle = 360f * progress.coerceIn(0f, 1f),
                    useCenter = false,
                    style = stroke
                )
            }
            Text(valueText, color = p.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        Text(label, color = p.textSecondary, fontSize = 11.5.sp)
    }
}

@Composable
private fun ProviderEditDialog(
    initial: ProviderConfig?,
    hasExistingKey: Boolean,
    maskedExistingKey: String,
    onDismiss: () -> Unit,
    onSave: (ProviderConfig, String?) -> Unit
) {
    val p = LocalGlassPalette.current
    var name by remember { mutableStateOf(initial?.displayName ?: "") }
    var baseUrl by remember { mutableStateOf(initial?.baseUrl ?: "https://openrouter.ai/api/v1") }
    var model by remember { mutableStateOf(initial?.selectedModel ?: "") }
    var protocol by remember { mutableStateOf(initial?.protocol ?: WireProtocol.OPENAI_COMPATIBLE) }
    var requiresKey by remember { mutableStateOf(initial?.requiresKey ?: true) }
    var apiKey by remember { mutableStateOf("") }
    var showKey by remember { mutableStateOf(false) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = p.accent,
        unfocusedBorderColor = p.glassBorderStrong,
        focusedTextColor = p.textPrimary,
        unfocusedTextColor = p.textPrimary,
        focusedLabelColor = p.accent,
        unfocusedLabelColor = p.textSecondary,
        cursorColor = p.accent
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.surface,
        title = { Text(if (initial == null || initial.id.isBlank()) "Add Provider" else "Configure Provider", color = p.textPrimary, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Display Name") }, singleLine = true, colors = fieldColors, modifier = Modifier.fillMaxWidth())
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    WireProtocol.entries.forEach { wp ->
                        GlassPill(
                            selected = protocol == wp,
                            onClick = { protocol = wp },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(wp.label, color = p.textPrimary, fontSize = 11.sp)
                        }
                    }
                }
                OutlinedTextField(value = baseUrl, onValueChange = { baseUrl = it }, label = { Text("Base URL") }, singleLine = true, colors = fieldColors, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = model, onValueChange = { model = it }, label = { Text("Model ID (or Load Models after save)") }, singleLine = true, colors = fieldColors, modifier = Modifier.fillMaxWidth())
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Requires API Key", color = p.textPrimary, fontSize = 13.sp)
                    Switch(checked = requiresKey, onCheckedChange = { requiresKey = it }, colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = p.accent))
                }
                if (requiresKey) {
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = { Text(if (hasExistingKey) "New key (saved: $maskedExistingKey)" else "API Key (encrypted via Keystore)") },
                        singleLine = true,
                        visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            Text(
                                text = if (showKey) "Hide" else "Show",
                                color = p.accent,
                                fontSize = 11.sp,
                                modifier = Modifier.clickable { showKey = !showKey }.padding(horizontal = 8.dp)
                            )
                        },
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanName = name.trim().ifBlank { "Custom Provider" }
                    val cleanUrl = baseUrl.trim()
                    if (cleanUrl.isNotBlank()) {
                        val baseCfg = initial ?: ProviderConfig(displayName = cleanName, baseUrl = cleanUrl)
                        val updated = baseCfg.copy(
                            displayName = cleanName,
                            protocol = protocol,
                            baseUrl = cleanUrl,
                            selectedModel = model.trim(),
                            requiresKey = requiresKey,
                            authHeaderName = when (protocol) {
                                WireProtocol.GEMINI_NATIVE -> "x-goog-api-key"
                                WireProtocol.ANTHROPIC_NATIVE -> "x-api-key"
                                WireProtocol.OPENAI_COMPATIBLE -> baseCfg.authHeaderName.ifBlank { "Authorization" }
                            },
                            authPrefix = when (protocol) {
                                WireProtocol.GEMINI_NATIVE, WireProtocol.ANTHROPIC_NATIVE -> ""
                                WireProtocol.OPENAI_COMPATIBLE -> baseCfg.authPrefix.ifBlank { "Bearer " }
                            }
                        )
                        val keyToSave = when {
                            apiKey.isNotBlank() -> apiKey.trim()
                            !requiresKey -> ""
                            else -> null
                        }
                        onSave(updated, keyToSave)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = p.accent)
            ) {
                Text("Save", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = p.textSecondary) }
        }
    )
}

@Composable
private fun ModelPickerDialog(
    providerName: String,
    models: List<ModelInfo>,
    currentModel: String,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit
) {
    val p = LocalGlassPalette.current
    var query by remember { mutableStateOf("") }
    val filtered = remember(models, query) {
        if (query.isBlank()) models
        else models.filter {
            it.id.contains(query.trim(), ignoreCase = true) ||
                it.name.contains(query.trim(), ignoreCase = true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.surface,
        title = { Text("Pick Model · $providerName", color = p.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 16.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Filter ${models.size} models…") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = p.accent,
                        unfocusedBorderColor = p.glassBorderStrong,
                        focusedTextColor = p.textPrimary,
                        unfocusedTextColor = p.textPrimary,
                        cursorColor = p.accent
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(modifier = Modifier.height(320.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(filtered.take(200), key = { it.id }) { m ->
                        val selected = m.id == currentModel
                        GlassCard(
                            cornerRadius = 12.dp,
                            contentPadding = PaddingValues(10.dp),
                            highlighted = selected,
                            onClick = { onPick(m.id) }
                        ) {
                            Text(
                                text = m.id,
                                color = p.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (m.isFree) Text("FREE", color = p.success, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                                if (m.supportsVision) Text("VISION", color = p.accent, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                                if (m.supportsTools) Text("TOOLS", color = p.warning, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                                if (m.contextLength > 0) Text("${m.contextLength / 1000}K ctx", color = p.textSecondary, fontSize = 9.5.sp)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = p.textSecondary) }
        }
    )
}

private fun formatShortCount(count: Long): String = when {
    count >= 1_000_000L -> String.format("%.1fM", count / 1_000_000.0)
    count >= 1_000L -> String.format("%.1fK", count / 1_000.0)
    else -> count.toString()
}
