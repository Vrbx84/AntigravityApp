package com.alam.antigravity

import android.app.Application
import android.content.Context
import com.alam.antigravity.data.db.AppDatabase
import com.alam.antigravity.data.prefs.SettingsStore
import com.alam.antigravity.data.security.TinkVault
import com.alam.antigravity.llm.ProviderRouter
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.module.module

class AntigravityApp : Application() {

    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidLogger()
            modules(appModule)
        }
    }

    companion object {
        private val appModule = module {
            single { AppDatabase.getInstance(androidContext()) }
            single { SettingsStore(androidContext()) }
            single { TinkVault(androidContext()) }
            single { ProviderRouter(get(), get(), get()) }
            // ViewModels will be added here
        }
    }
}