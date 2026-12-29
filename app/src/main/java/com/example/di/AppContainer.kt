package com.example.di

import android.content.Context
import com.example.data.local.DiabloDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.remote.DiabloBackendClient
import com.example.data.remote.FirebaseAiService
import com.example.data.repository.DiabloRepository
import com.example.platform.VoiceManager
import com.example.security.CryptoManager

/**
 * Clean manual dependency container (constructor injection) for DIABLO.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val cryptoManager = CryptoManager()
    val preferencesRepository = PreferencesRepository(appContext, cryptoManager)
    val database = DiabloDatabase.getInstance(appContext)
    val firebaseAiService = FirebaseAiService()
    val backendClient = DiabloBackendClient()

    val repository = DiabloRepository(
        dao = database.diabloDao(),
        crypto = cryptoManager,
        prefsRepo = preferencesRepository,
        firebaseAi = firebaseAiService,
        backendClient = backendClient
    )

    val voiceManager = VoiceManager(appContext)

    fun dispose() {
        voiceManager.release()
    }
}
