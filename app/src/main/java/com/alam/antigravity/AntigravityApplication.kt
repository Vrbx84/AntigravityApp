package com.alam.antigravity

import android.app.Application
import com.alam.antigravity.agent.AgentEngine
import com.alam.antigravity.agent.WorkspaceStore
import com.alam.antigravity.data.db.AppDatabase
import com.alam.antigravity.data.prefs.AppSettings
import com.alam.antigravity.data.security.KeystoreVault
import com.alam.antigravity.llm.ProviderRouter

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
    lateinit var agent: AgentEngine
        private set

    override fun onCreate() {
        super.onCreate()
        vault = KeystoreVault(this)
        db = AppDatabase(this)
        settings = AppSettings(this)
        router = ProviderRouter(db, vault, settings)
        workspace = WorkspaceStore(this)
        agent = AgentEngine(router, workspace)
    }
}
