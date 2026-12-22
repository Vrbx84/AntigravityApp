package com.alam.antigravity.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.alam.antigravity.llm.ModelSlot
import com.alam.antigravity.ui.screens.ChatScreen
import com.alam.antigravity.ui.screens.HomeScreen
import com.alam.antigravity.ui.screens.ModelsUsageScreen
import com.alam.antigravity.ui.screens.SettingsScreen
import com.alam.antigravity.ui.theme.AntigravityTheme
import com.alam.antigravity.ui.theme.GlassCard
import com.alam.antigravity.ui.theme.LocalGlassPalette

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AntigravityRoot()
        }
    }
}

@Composable
private fun AntigravityRoot(vm: AntigravityViewModel = viewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val settings by vm.settingsState.collectAsStateWithLifecycle()
    var showSlotPicker by remember { mutableStateOf(false) }

    AntigravityTheme(
        themeId = settings.themeId,
        strongContrast = settings.contrast == "STRONG"
    ) {
        val p = LocalGlassPalette.current
        val activeLabel = remember(ui.providers, ui.activeSlot, settings.slotBindings) {
            vm.activeModelLabel()
        }

        BackHandler(enabled = ui.screen != AppScreen.HOME) {
            vm.navigateBack()
        }

        Box(modifier = Modifier.fillMaxSize()) {
            when (ui.screen) {
                AppScreen.HOME -> HomeScreen(
                    ui = ui,
                    settings = settings,
                    activeModelLabel = activeLabel,
                    onOpenSettings = { vm.navigate(AppScreen.SETTINGS) },
                    onOpenModels = { vm.navigate(AppScreen.MODELS) },
                    onOpenConversation = { vm.openConversation(it) },
                    onNewConversation = { vm.startNewConversation(it) },
                    onDeleteConversation = { vm.deleteConversation(it) },
                    onTogglePin = { vm.togglePinConversation(it) },
                    onCreateProject = { n, d -> vm.createProject(n, d) },
                    onDeleteProject = { vm.deleteProject(it) },
                    onComposerChange = { vm.updateComposer(it) },
                    onSend = { vm.sendFromComposer() },
                    onStop = { vm.stopStreaming() },
                    onOpenModelPicker = { showSlotPicker = true },
                    onCyclePermission = { vm.cyclePermissionPreset() }
                )

                AppScreen.CHAT -> ChatScreen(
                    ui = ui,
                    settings = settings,
                    activeModelLabel = activeLabel,
                    onBack = { vm.navigateBack() },
                    onNewChat = { vm.startNewConversation(ui.activeConversation?.projectId) },
                    onOpenModels = { vm.navigate(AppScreen.MODELS) },
                    onDeleteCurrentChat = {
                        ui.activeConversation?.id?.let { vm.deleteConversation(it) }
                    },
                    onComposerChange = { vm.updateComposer(it) },
                    onSend = { overridePrompt -> vm.sendFromComposer(overridePrompt) },
                    onStop = { vm.stopStreaming() },
                    onRetryLast = { vm.retryLastMessage() },
                    onOpenModelPicker = { showSlotPicker = true },
                    onCyclePermission = { vm.cyclePermissionPreset() }
                )

                AppScreen.MODELS -> ModelsUsageScreen(
                    ui = ui,
                    settings = settings,
                    maskedKeyFor = { vm.maskedKey(it) },
                    hasKeyFor = { vm.hasKey(it) },
                    onBack = { vm.navigateBack() },
                    onSaveProvider = { cfg, key -> vm.saveProvider(cfg, key) },
                    onDeleteProvider = { vm.deleteProvider(it) },
                    onToggleEnabled = { vm.toggleProviderEnabled(it) },
                    onMovePriority = { prov, up -> vm.moveProviderPriority(prov, up) },
                    onSelectModel = { prov, model -> vm.selectProviderModel(prov, model) },
                    onTestPing = { vm.testPing(it) },
                    onLoadModels = { vm.loadModels(it) },
                    onBindSlot = { slot, pid, mid -> vm.bindSlot(slot, pid, mid) }
                )

                AppScreen.SETTINGS -> SettingsScreen(
                    ui = ui,
                    settingsSnapshot = settings,
                    settings = vm.settings,
                    onBack = { vm.navigateBack() },
                    onOpenModels = { vm.navigate(AppScreen.MODELS) },
                    onShowBanner = { vm.showBanner(it) }
                )
            }

            // Dismissible Toast-like Glass Banner
            ui.statusBanner?.let { banner ->
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 56.dp, start = 20.dp, end = 20.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(p.surface)
                        .clickable { vm.clearBanner() }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(banner, color = p.textPrimary, fontSize = 12.5.sp, modifier = Modifier.weight(1f, fill = false))
                    Text("OK", color = p.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        if (showSlotPicker) {
            AlertDialog(
                onDismissRequest = { showSlotPicker = false },
                containerColor = p.surface,
                title = { Text("Active Model Slot", color = p.textPrimary, fontWeight = FontWeight.SemiBold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ModelSlot.entries.forEach { slot ->
                            val selected = ui.activeSlot == slot
                            val chain = vm.router.resolveCandidateChain(slot)
                            val targetText = chain.firstOrNull()?.let { "${it.first.displayName} · ${it.second.substringAfterLast('/')}" }
                                ?: "Not configured"
                            GlassCard(
                                cornerRadius = 12.dp,
                                contentPadding = PaddingValues(12.dp),
                                highlighted = selected,
                                onClick = {
                                    vm.setActiveSlot(slot)
                                    showSlotPicker = false
                                }
                            ) {
                                Text(slot.title, color = p.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                                Text(targetText, color = if (chain.isNotEmpty()) p.accent else p.textSecondary, fontSize = 11.5.sp)
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        showSlotPicker = false
                        vm.navigate(AppScreen.MODELS)
                    }) {
                        Text("Manage Providers", color = p.accent)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showSlotPicker = false }) {
                        Text("Close", color = p.textSecondary)
                    }
                }
            )
        }
    }
}
