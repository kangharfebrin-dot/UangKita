package com.example

import android.app.Application
import com.example.data.AppDatabase
import com.example.data.repository.KasRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MoneyTrackerApp : Application() {
    val database by lazy { AppDatabase.getDatabase(this) }
    val kasRepository by lazy { KasRepository(database) }

    override fun onCreate() {
        super.onCreate()
        CoroutineScope(Dispatchers.IO).launch {
            database.openHelper.writableDatabase
        }
    }
}
