package com.alam.antigravity

import android.app.Application
import com.alam.antigravity.agent.AgentEngine
import com.alam.antigravity.agent.ShellBridge
import com.alam.antigravity.agent.WorkspaceStore
import com.alam.antigravity.automation.AutomationScheduler
import com.alam.antigravity.automation.NotificationHelper
import com.alam.antigravity.data.db.AppDatabase
import com.alam.antigravity.data.prefs.AppSettings
import com.alam.antigravity.data.security.KeystoreVault
import com.alam.antigravity.llm.ProviderRouter
import com.alam.antigravity.mcp.McpClientManager

class AntigravityApplication : Application() {

    lateinit var vault: KeystoreVault
        private set
    lateinit var db: AppDatabase
        private set
    lateinit var settings: AppSettings
        private set
    lateinit var router: ProviderRouter
        private set
    lateinit var workspace: WorkspaceStore
        private set
    lateinit var shellBridge: ShellBridge
        private set
    lateinit var mcpManager: McpClientManager
        private set
    lateinit var agent: AgentEngine
        private set

    override fun onCreate() {
        super.onCreate()
        vault = KeystoreVault(this)
        db = AppDatabase(this)
        settings = AppSettings(this)
        router = ProviderRouter(db, vault, settings)
        workspace = WorkspaceStore(this)
        shellBridge = ShellBridge(this, workspace)
        mcpManager = McpClientManager(db, vault)
        agent = AgentEngine(router, workspace, shellBridge = shellBridge, mcpManager = mcpManager)

        // One-time migration: move any pre-Phase-3 plaintext Network Secrets into KeystoreVault
        settings.state.value.envVars
            .filter { it.isNetworkSecret && it.value.isNotBlank() && it.value != AppSettings.VAULT_MARKER }
            .forEach { ev ->
                if (vault.saveSecret("netsec_${ev.key}", ev.value)) {
                    settings.markSecretVaulted(ev.key)
                }
            }

        NotificationHelper.ensureChannel(this)
        runCatching { AutomationScheduler.syncAll(this, settings.state.value.automations) }
    }
}
