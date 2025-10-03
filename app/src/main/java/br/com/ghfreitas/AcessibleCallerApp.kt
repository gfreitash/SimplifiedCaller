package br.com.ghfreitas

import android.app.Application
import br.com.ghfreitas.data.AppDatabase
import br.com.ghfreitas.data.FavoritesRepository

class AccessibleCallerApp : Application() {
    lateinit var ttsManager: TTSManager
    lateinit var favoritesRepository: FavoritesRepository

    override fun onCreate() {
        super.onCreate()
        ttsManager = TTSManager(this)

        val database = AppDatabase.getDatabase(this)
        favoritesRepository = FavoritesRepository(database.favoriteContactDao())
    }

    override fun onTerminate() {
        super.onTerminate()
        ttsManager.shutdown()
    }
}
