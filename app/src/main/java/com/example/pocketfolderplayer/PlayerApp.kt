package com.example.pocketfolderplayer

import android.app.Application
import android.content.Context
import com.example.pocketfolderplayer.diagnostics.PlayerErrorLog
import com.example.pocketfolderplayer.diagnostics.PlayerOperation

class PlayerApp : Application() {
    internal lateinit var errorLog: PlayerErrorLog
        private set

    override fun onCreate() {
        super.onCreate()
        errorLog = PlayerErrorLog(this)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, failure ->
            try {
                errorLog.record(PlayerOperation.CRASH, failure)
            } catch (_: Throwable) {
                // Logging must never replace the original failure or stop Android's crash handler.
            } finally {
                if (previous != null) previous.uncaughtException(thread, failure)
                else kotlin.system.exitProcess(10)
            }
        }
    }
}

internal val Context.playerErrorLog: PlayerErrorLog
    get() = (applicationContext as PlayerApp).errorLog
