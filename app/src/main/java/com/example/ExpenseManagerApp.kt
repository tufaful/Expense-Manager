package com.example

import android.app.Application
import com.example.data.local.ExpenseDatabase
import com.example.data.preferences.UserPrefsStore
import com.example.data.repository.BackupExportManager
import com.example.data.repository.ExpenseRepository

class ExpenseManagerApp : Application() {
  lateinit var repository: ExpenseRepository
    private set
  lateinit var backupManager: BackupExportManager
    private set
  lateinit var prefsStore: UserPrefsStore
    private set

  override fun onCreate() {
    super.onCreate()
    val db = ExpenseDatabase.getInstance(this)
    repository = ExpenseRepository(db)
    backupManager = BackupExportManager(this, repository)
    prefsStore = UserPrefsStore(this)
  }
}
