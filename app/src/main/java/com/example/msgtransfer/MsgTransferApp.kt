package com.example.msgtransfer

import android.app.Application
import com.example.msgtransfer.data.api.BotApi
import com.example.msgtransfer.data.api.HttpBotApi
import com.example.msgtransfer.data.crypto.KeystoreCipher
import com.example.msgtransfer.data.queue.AppDatabase
import com.example.msgtransfer.data.queue.OutboxDao
import com.example.msgtransfer.data.settings.SettingsStore
import com.example.msgtransfer.update.UpdateClient
import com.example.msgtransfer.work.SendScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Holds the app-wide objects. Dependencies are wired by hand, without a DI framework. */
class MsgTransferApp : Application() {

    /** Outlives screens: used for work that must finish even if the UI is closed. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val cipher: KeystoreCipher by lazy { KeystoreCipher() }
    val settings: SettingsStore by lazy { SettingsStore(this, cipher) }
    val database: AppDatabase by lazy { AppDatabase.create(this) }
    val outbox: OutboxDao by lazy { database.outboxDao() }
    val api: BotApi by lazy { HttpBotApi() }
    val scheduler: SendScheduler by lazy { SendScheduler(this) }
    val updates: UpdateClient by lazy { UpdateClient(this) }
}
