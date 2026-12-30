package com.example.data.repository

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.room.withTransaction
import com.example.data.local.*
import com.example.domain.service.CategoryBreakdownItem
import com.example.domain.service.GroupedReportRow
import com.example.domain.service.PeriodSummary
import com.example.domain.util.DateUtils
import com.example.domain.util.MoneyMath
import com.example.security.SecurityManager
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

enum class BackupScope(val label: String) {
  FULL("Full + Receipts"),
  DATABASE_ONLY("Database Only"),
  SETTINGS_ONLY("Settings Only"),
  CATEGORIES_ONLY("Categories Only"),
}

data class BackupPreview(
  val rawPlainJson: String,
  val schemaVersion: Int,
  val exportedAt: Long,
  val scope: String,
  val currencyCount: Int,
  val accountCount: Int,
  val categoryCount: Int,
  val transactionCount: Int,
  val budgetCount: Int,
  val goalCount: Int,
  val debtCount: Int,
  val recurringCount: Int,
  val receiptFiles: Map<String, ByteArray> = emptyMap(),
  val isEncrypted: Boolean = false,
) {
  val totalRecords: Int
    get() = currencyCount + accountCount + categoryCount + transactionCount + budgetCount + goalCount + debtCount + recurringCount
}

class BackupExportManager(private val context: Context, private val repository: ExpenseRepository) {

  private val db: ExpenseDatabase get() = repository.db
  private val reportHelper = ReportExportHelper(context)

  suspend fun buildPlainJsonBackup(scope: BackupScope = BackupScope.FULL): Pair<String, Int> {
    val root = JSONObject().apply {
      put("app", "ExpenseManager")
      put("schemaVersion", ExpenseDatabase.SCHEMA_VERSION)
      put("scope", scope.name)
      put("exportedAt", System.currentTimeMillis())
    }
    var totalCount = 0

    if (scope == BackupScope.FULL || scope == BackupScope.SETTINGS_ONLY) {
      db.settingsDao().getSettings()?.let { s ->
        root.put("settings", JSONObject().apply {
          put("language", s.language); put("useBengaliDigits", s.useBengaliDigits); put("themeMode", s.themeMode)
          put("baseCurrencyId", s.baseCurrencyId); put("hideBalances", s.hideBalances)
          put("autoLockSeconds", s.autoLockSeconds); put("screenshotProtection", s.screenshotProtection)
          put("budgetAlertThreshold", s.budgetAlertThreshold); put("primaryAccent", s.primaryAccent)
          put("widgetOrder", s.widgetOrder)
          put("defaultAccountId", s.defaultAccountId ?: JSONObject.NULL)
        })
        totalCount++
      }
    }

    if (scope == BackupScope.FULL || scope == BackupScope.DATABASE_ONLY || scope == BackupScope.CATEGORIES_ONLY) {
      val categories = db.categoryDao().getAll().sortedBy { if (it.parentId == null) 0 else 1 }
      root.put("categories", JSONArray().apply {
        categories.forEach { c ->
          put(JSONObject().apply {
            put("id", c.id); put("parentId", c.parentId ?: JSONObject.NULL); put("name", c.name)
            put("nameBn", c.nameBn); put("type", c.type); put("iconKey", c.iconKey)
            put("colorHex", c.colorHex); put("sortOrder", c.sortOrder); put("isActive", c.isActive)
            put("createdAt", c.createdAt); put("updatedAt", c.updatedAt)
          })
        }
      })
      totalCount += categories.size
    }

    if (scope == BackupScope.FULL || scope == BackupScope.DATABASE_ONLY) {
      val currencies = db.currencyDao().getAll()
      val rates = db.currencyDao().getAllRates()
      val accounts = db.accountDao().getAll()
      val transactions = db.transactionDao().getAll()
      val ledger = db.transactionDao().getAllLedger()
      val attachments = db.transactionDao().getAllAttachments()
      val budgets = db.planningDao().getAllBudgets()
      val goals = db.planningDao().getAllGoals()
      val contribs = db.planningDao().getAllContributions()
      val debts = db.planningDao().getAllDebts()
      val debtPayments = db.planningDao().getAllDebtPayments()
      val rules = db.planningDao().getAllRecurringRules()
      val occs = db.planningDao().getAllOccurrences()
      val events = db.planningDao().getAllFinancialEvents()
      repository.pruneAuditLogs()
      val logs = db.auditDao().getAllAuditLogs()

      root.put("currencies", JSONArray().apply {
        currencies.forEach { c ->
          put(JSONObject().apply {
            put("id", c.id); put("code", c.code); put("name", c.name); put("symbol", c.symbol)
            put("decimalPlaces", c.decimalPlaces); put("symbolBefore", c.symbolBefore)
            put("thousandSeparator", c.thousandSeparator); put("decimalSeparator", c.decimalSeparator)
            put("isBase", c.isBase); put("isCustom", c.isCustom); put("isActive", c.isActive); put("createdAt", c.createdAt)
          })
        }
      })
      root.put("currencyRates", JSONArray().apply {
        rates.forEach { r ->
          put(JSONObject().apply {
            put("id", r.id); put("fromCurrencyId", r.fromCurrencyId); put("toCurrencyId", r.toCurrencyId)
            put("rate", r.rate); put("effectiveDate", r.effectiveDate); put("note", r.note ?: "")
          })
        }
      })
      root.put("accounts", JSONArray().apply {
        accounts.forEach { a ->
          put(JSONObject().apply {
            put("id", a.id); put("name", a.name); put("accountType", a.accountType); put("currencyId", a.currencyId)
            put("openingBalanceMinor", a.openingBalanceMinor); put("description", a.description)
            put("iconKey", a.iconKey); put("colorHex", a.colorHex); put("sortOrder", a.sortOrder); put("isActive", a.isActive)
            put("createdAt", a.createdAt); put("updatedAt", a.updatedAt)
          })
        }
      })
      root.put("transactions", JSONArray().apply {
        transactions.forEach { t ->
          put(JSONObject().apply {
            put("id", t.id); put("transactionType", t.transactionType); put("amountMinor", t.amountMinor)
            put("currencyId", t.currencyId); put("exchangeRate", t.exchangeRate); put("baseAmountMinor", t.baseAmountMinor)
            put("accountId", t.accountId); put("destinationAccountId", t.destinationAccountId ?: JSONObject.NULL)
            put("destinationAmountMinor", t.destinationAmountMinor ?: JSONObject.NULL); put("feeMinor", t.feeMinor)
            put("categoryId", t.categoryId ?: JSONObject.NULL); put("subcategoryId", t.subcategoryId ?: JSONObject.NULL)
            put("transactionDate", t.transactionDate); put("description", t.description); put("notes", t.notes)
            put("paymentMethod", t.paymentMethod); put("reference", t.reference); put("tags", t.tags)
            put("counterparty", t.counterparty); put("status", t.status)
            put("taxMinor", t.taxMinor); put("quantity", t.quantity); put("unit", t.unit)
            put("relatedTransactionId", t.relatedTransactionId ?: JSONObject.NULL); put("isReversed", t.isReversed)
            put("createdAt", t.createdAt); put("updatedAt", t.updatedAt); put("deletedAt", t.deletedAt ?: JSONObject.NULL)
          })
        }
      })
      root.put("ledgerEntries", JSONArray().apply {
        ledger.forEach { l ->
          put(JSONObject().apply {
            put("id", l.id); put("transactionId", l.transactionId); put("accountId", l.accountId)
            put("signedAmountMinor", l.signedAmountMinor); put("currencyId", l.currencyId)
            put("entryType", l.entryType); put("memo", l.memo); put("createdAt", l.createdAt)
          })
        }
      })
      val lookupItems = db.transactionDao().getAllLookupItems()
      root.put("lookupItems", JSONArray().apply {
        lookupItems.forEach { li ->
          put(JSONObject().apply {
            put("id", li.id); put("type", li.type); put("name", li.name)
            put("sortOrder", li.sortOrder); put("isActive", li.isActive); put("createdAt", li.createdAt)
          })
        }
      })
      val splits = db.transactionDao().getAllSplits()
      root.put("transactionSplits", JSONArray().apply {
        splits.forEach { sp ->
          put(JSONObject().apply {
            put("id", sp.id); put("transactionId", sp.transactionId)
            put("categoryId", sp.categoryId ?: JSONObject.NULL); put("subcategoryId", sp.subcategoryId ?: JSONObject.NULL)
            put("amountMinor", sp.amountMinor); put("note", sp.note)
          })
        }
      })
      val tags = db.transactionDao().getAllTags()
      root.put("tags", JSONArray().apply {
        tags.forEach { tg ->
          put(JSONObject().apply {
            put("id", tg.id); put("name", tg.name); put("createdAt", tg.createdAt)
          })
        }
      })
      val txTags = db.transactionDao().getAllTransactionTags()
      root.put("transactionTags", JSONArray().apply {
        txTags.forEach { tt ->
          put(JSONObject().apply {
            put("transactionId", tt.transactionId); put("tagId", tt.tagId)
          })
        }
      })
      val budgetCats = db.planningDao().getAllBudgetCategories()
      root.put("budgetCategories", JSONArray().apply {
        budgetCats.forEach { bc ->
          put(JSONObject().apply {
            put("budgetId", bc.budgetId); put("categoryId", bc.categoryId)
          })
        }
      })
      val reminders = db.planningDao().getAllReminders()
      root.put("reminders", JSONArray().apply {
        reminders.forEach { rm ->
          put(JSONObject().apply {
            put("id", rm.id); put("title", rm.title); put("message", rm.message)
            put("entityType", rm.entityType); put("entityId", rm.entityId)
            put("remindAt", rm.remindAt); put("isEnabled", rm.isEnabled)
            put("lastTriggeredAt", rm.lastTriggeredAt ?: JSONObject.NULL)
          })
        }
      })
      root.put("attachments", JSONArray().apply {
        attachments.forEach { a ->
          put(JSONObject().apply {
            put("id", a.id); put("transactionId", a.transactionId); put("filePath", a.filePath)
            put("mimeType", a.mimeType); put("merchantName", a.merchantName)
            put("receiptTotalMinor", a.receiptTotalMinor ?: JSONObject.NULL); put("createdAt", a.createdAt)
          })
        }
      })
      root.put("budgets", JSONArray().apply {
        budgets.forEach { b ->
          put(JSONObject().apply {
            put("id", b.id); put("name", b.name); put("limitMinor", b.limitMinor); put("currencyId", b.currencyId)
            put("period", b.period); put("categoryId", b.categoryId ?: JSONObject.NULL)
            put("subcategoryId", b.subcategoryId ?: JSONObject.NULL); put("startDate", b.startDate ?: JSONObject.NULL)
            put("endDate", b.endDate ?: JSONObject.NULL); put("warningThreshold", b.warningThreshold)
            put("rolloverEnabled", b.rolloverEnabled); put("rolloverCarryMinor", b.rolloverCarryMinor)
            put("isActive", b.isActive); put("createdAt", b.createdAt); put("updatedAt", b.updatedAt)
          })
        }
      })
      root.put("savingsGoals", JSONArray().apply {
        goals.forEach { g ->
          put(JSONObject().apply {
            put("id", g.id); put("name", g.name); put("targetMinor", g.targetMinor); put("currentMinor", g.currentMinor)
            put("currencyId", g.currencyId); put("targetDate", g.targetDate ?: JSONObject.NULL)
            put("description", g.description); put("iconKey", g.iconKey); put("colorHex", g.colorHex)
            put("isCompleted", g.isCompleted); put("isArchived", g.isArchived)
            put("createdAt", g.createdAt); put("updatedAt", g.updatedAt)
          })
        }
      })
      root.put("savingsContributions", JSONArray().apply {
        contribs.forEach { c ->
          put(JSONObject().apply {
            put("id", c.id); put("goalId", c.goalId); put("signedAmountMinor", c.signedAmountMinor)
            put("note", c.note); put("linkedTransactionId", c.linkedTransactionId ?: JSONObject.NULL)
            put("contributedAt", c.contributedAt)
          })
        }
      })
      root.put("debts", JSONArray().apply {
        debts.forEach { d ->
          put(JSONObject().apply {
            put("id", d.id); put("debtType", d.debtType); put("counterpartyName", d.counterpartyName)
            put("principalMinor", d.principalMinor); put("paidMinor", d.paidMinor); put("currencyId", d.currencyId)
            put("interestRateText", d.interestRateText); put("dueDate", d.dueDate ?: JSONObject.NULL)
            put("installmentCount", d.installmentCount); put("installmentIntervalDays", d.installmentIntervalDays)
            put("notes", d.notes); put("reminderEnabled", d.reminderEnabled); put("isSettled", d.isSettled)
            put("createdAt", d.createdAt); put("updatedAt", d.updatedAt)
          })
        }
      })
      root.put("debtPayments", JSONArray().apply {
        debtPayments.forEach { p ->
          put(JSONObject().apply {
            put("id", p.id); put("debtId", p.debtId); put("principalAmountMinor", p.principalAmountMinor)
            put("interestAmountMinor", p.interestAmountMinor); put("accountId", p.accountId ?: JSONObject.NULL)
            put("linkedTransactionId", p.linkedTransactionId ?: JSONObject.NULL)
            put("note", p.note); put("paidAt", p.paidAt)
          })
        }
      })
      root.put("recurringRules", JSONArray().apply {
        rules.forEach { r ->
          put(JSONObject().apply {
            put("id", r.id); put("title", r.title); put("transactionType", r.transactionType)
            put("amountMinor", r.amountMinor); put("currencyId", r.currencyId); put("accountId", r.accountId)
            put("categoryId", r.categoryId ?: JSONObject.NULL); put("subcategoryId", r.subcategoryId ?: JSONObject.NULL)
            put("recurrenceType", r.recurrenceType); put("intervalDays", r.intervalDays); put("startDate", r.startDate)
            put("endDate", r.endDate ?: JSONObject.NULL); put("nextDueDate", r.nextDueDate)
            put("autoCreate", r.autoCreate); put("isActive", r.isActive); put("notes", r.notes)
            put("createdAt", r.createdAt); put("updatedAt", r.updatedAt)
          })
        }
      })
      root.put("recurringOccurrences", JSONArray().apply {
        occs.forEach { o ->
          put(JSONObject().apply {
            put("id", o.id); put("ruleId", o.ruleId); put("occurrenceKey", o.occurrenceKey)
            put("scheduledDate", o.scheduledDate); put("status", o.status)
            put("transactionId", o.transactionId ?: JSONObject.NULL); put("createdAt", o.createdAt)
          })
        }
      })
      root.put("financialEvents", JSONArray().apply {
        events.forEach { e ->
          put(JSONObject().apply {
            put("id", e.id); put("title", e.title); put("eventType", e.eventType)
            put("eventDate", e.eventDate); put("amountMinor", e.amountMinor ?: JSONObject.NULL)
            put("notes", e.notes); put("createdAt", e.createdAt)
          })
        }
      })
      root.put("auditLogs", JSONArray().apply {
        logs.forEach { l ->
          put(JSONObject().apply {
            put("id", l.id); put("action", l.action); put("entityType", l.entityType)
            put("entityId", l.entityId); put("summary", l.summary); put("createdAt", l.createdAt)
          })
        }
      })
      totalCount += currencies.size + accounts.size + transactions.size + budgets.size + goals.size + debts.size + rules.size + events.size
    }

    return root.toString(2) to totalCount
  }

  suspend fun createBackupFile(password: String?, scope: BackupScope = BackupScope.FULL): Result<File> {
    return runCatching {
      val (plainJson, count) = buildPlainJsonBackup(scope)
      val encrypted = !password.isNullOrBlank()
      val dir = File(context.filesDir, "backups").apply { mkdirs() }
      val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())

      val outFile = if (scope == BackupScope.FULL) {
        // Build ZIP archive bundling backup.json + local receipt photos
        val zipBytes = ByteArrayOutputStream()
        ZipOutputStream(zipBytes).use { zip ->
          zip.putNextEntry(ZipEntry("backup.json"))
          zip.write(plainJson.toByteArray(Charsets.UTF_8))
          zip.closeEntry()
          val receiptsDir = File(context.filesDir, "receipts")
          receiptsDir.listFiles()?.filter { it.isFile }?.forEach { img ->
            zip.putNextEntry(ZipEntry("receipts/${img.name}"))
            img.inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
          }
        }
        val b64Zip = android.util.Base64.encodeToString(zipBytes.toByteArray(), android.util.Base64.NO_WRAP)
        val ext = if (encrypted) "emzip" else "zip"
        val file = File(dir, "expense_backup_$stamp.$ext")
        if (encrypted) {
          val envelope = SecurityManager.encryptBackup(b64Zip, password!!)
          file.writeText(envelope)
        } else {
          file.writeBytes(zipBytes.toByteArray())
        }
        file
      } else {
        val ext = if (encrypted) "embackup" else "json"
        val file = File(dir, "expense_${scope.name.lowercase()}_$stamp.$ext")
        val content = if (encrypted) SecurityManager.encryptBackup(plainJson, password!!) else plainJson
        file.writeText(content)
        file
      }

      db.auditDao().insertBackupHistory(
        BackupHistoryEntity(fileName = outFile.name, action = "EXPORT_${scope.name}", encrypted = encrypted, recordCount = count, schemaVersion = ExpenseDatabase.SCHEMA_VERSION, status = "SUCCESS")
      )
      repository.logAudit("BACKUP_EXPORT", "BACKUP", outFile.name, "Scope=${scope.name} count=$count encrypted=$encrypted")
      outFile
    }
  }

  fun parseAndPreviewBackupBytes(bytes: ByteArray, password: String?): Result<BackupPreview> {
    return runCatching {
      val asText = try { String(bytes, Charsets.UTF_8) } catch (_: Exception) { "" }
      val receiptMap = mutableMapOf<String, ByteArray>()

      val encryptedEnvelope = SecurityManager.isEncryptedEnvelope(asText)
      val plainJson = when {
        bytes.size >= 2 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte() -> {
          // Plain ZIP archive
          extractZip(bytes, receiptMap)
        }
        encryptedEnvelope -> {
          require(!password.isNullOrBlank()) { "Encrypted backup: please enter password." }
          val decrypted = SecurityManager.decryptBackup(asText, password)
          if (decrypted.trimStart().startsWith("{")) {
            decrypted
          } else {
            val zipBytes = android.util.Base64.decode(decrypted, android.util.Base64.NO_WRAP)
            extractZip(zipBytes, receiptMap)
          }
        }
        else -> asText
      }

      val root = JSONObject(plainJson)
      require(root.optString("app") == "ExpenseManager") { "Invalid Expense Manager backup file." }
      val schemaVersion = root.optInt("schemaVersion", 0)
      require(schemaVersion in 1..ExpenseDatabase.SCHEMA_VERSION) { "Unsupported schema version: $schemaVersion" }
      BackupPreview(
        rawPlainJson = plainJson,
        schemaVersion = schemaVersion,
        exportedAt = root.optLong("exportedAt", 0L),
        scope = root.optString("scope", "FULL"),
        currencyCount = root.optJSONArray("currencies")?.length() ?: 0,
        accountCount = root.optJSONArray("accounts")?.length() ?: 0,
        categoryCount = root.optJSONArray("categories")?.length() ?: 0,
        transactionCount = root.optJSONArray("transactions")?.length() ?: 0,
        budgetCount = root.optJSONArray("budgets")?.length() ?: 0,
        goalCount = root.optJSONArray("savingsGoals")?.length() ?: 0,
        debtCount = root.optJSONArray("debts")?.length() ?: 0,
        recurringCount = root.optJSONArray("recurringRules")?.length() ?: 0,
        receiptFiles = receiptMap,
        isEncrypted = encryptedEnvelope,
      )
    }
  }

  private fun isSafeReceiptFileName(rawName: String): Boolean {
    if (rawName.isBlank() || rawName.length > 180) return false
    if (rawName.contains('/') || rawName.contains('\\') || rawName.contains('\u0000') || rawName.contains("..")) return false
    return rawName.all { it.isLetterOrDigit() || it == '_' || it == '-' || it == '.' }
  }

  private fun readBounded(zis: ZipInputStream, maxEntryBytes: Int, remainingTotal: Long): ByteArray {
    val out = ByteArrayOutputStream()
    val buf = ByteArray(8192)
    var readTotal = 0L
    val cap = minOf(maxEntryBytes.toLong(), remainingTotal)
    while (true) {
      val n = zis.read(buf)
      if (n <= 0) break
      readTotal += n
      require(readTotal <= cap) { "Backup archive exceeds safe size limit." }
      out.write(buf, 0, n)
    }
    return out.toByteArray()
  }

  private fun extractZip(zipBytes: ByteArray, receiptOut: MutableMap<String, ByteArray>): String {
    val maxEntries = 500
    val maxEntryBytes = 15 * 1024 * 1024 // 15 MB per file
    val maxTotalBytes = 50L * 1024 * 1024 // 50 MB total uncompressed
    var totalExtracted = 0L
    var entryCount = 0
    var jsonContent = ""
    ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
      var entry = zis.nextEntry
      while (entry != null) {
        entryCount++
        require(entryCount <= maxEntries) { "Backup archive has too many entries." }
        if (!entry.isDirectory) {
          val remaining = maxTotalBytes - totalExtracted
          require(remaining > 0L) { "Backup archive exceeds safe total size limit." }
          val data = readBounded(zis, maxEntryBytes, remaining)
          totalExtracted += data.size
          val name = entry.name
          if (name == "backup.json") {
            jsonContent = String(data, Charsets.UTF_8)
          } else if (name.startsWith("receipts/")) {
            val fileName = name.substringAfter("receipts/")
            require(isSafeReceiptFileName(fileName)) { "Invalid receipt filename in backup archive." }
            receiptOut[fileName] = data
          }
        }
        zis.closeEntry()
        entry = zis.nextEntry
      }
    }
    require(jsonContent.isNotEmpty()) { "ZIP archive does not contain backup.json" }
    return jsonContent
  }

  suspend fun restoreFromPreview(preview: BackupPreview, fileName: String): Result<Unit> {
    return runCatching {
      val root = JSONObject(preview.rawPlainJson)
      db.withTransaction {
        root.optJSONObject("settings")?.let { s ->
          val cur = db.settingsDao().getSettings() ?: AppSettingsEntity()
          db.settingsDao().upsert(
            cur.copy(
              language = s.optString("language", cur.language),
              useBengaliDigits = s.optBoolean("useBengaliDigits", cur.useBengaliDigits),
              themeMode = s.optString("themeMode", cur.themeMode),
              baseCurrencyId = s.optString("baseCurrencyId", cur.baseCurrencyId),
              hideBalances = s.optBoolean("hideBalances", cur.hideBalances),
              autoLockSeconds = s.optInt("autoLockSeconds", cur.autoLockSeconds),
              screenshotProtection = s.optBoolean("screenshotProtection", cur.screenshotProtection),
              budgetAlertThreshold = s.optInt("budgetAlertThreshold", cur.budgetAlertThreshold),
              primaryAccent = s.optString("primaryAccent", cur.primaryAccent),
              widgetOrder = s.optString("widgetOrder", cur.widgetOrder),
              defaultAccountId = if (s.has("defaultAccountId")) {
                if (s.isNull("defaultAccountId")) null else s.optString("defaultAccountId").takeIf { it.isNotBlank() }
              } else {
                cur.defaultAccountId
              },
            )
          )
        }
        root.optJSONArray("currencies")?.let { arr ->
          db.currencyDao().upsertAll((0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            CurrencyEntity(
              id = o.getString("id"), code = o.getString("code"), name = o.getString("name"), symbol = o.getString("symbol"),
              decimalPlaces = o.optInt("decimalPlaces", 2), symbolBefore = o.optBoolean("symbolBefore", true),
              thousandSeparator = o.optString("thousandSeparator", ","), decimalSeparator = o.optString("decimalSeparator", "."),
              isBase = o.optBoolean("isBase", false), isCustom = o.optBoolean("isCustom", false),
              isActive = o.optBoolean("isActive", true), createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            )
          })
        }
        root.optJSONArray("currencyRates")?.let { arr ->
          db.currencyDao().upsertRates((0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            CurrencyRateEntity(
              id = o.getString("id"), fromCurrencyId = o.getString("fromCurrencyId"), toCurrencyId = o.getString("toCurrencyId"),
              rate = o.getString("rate"), effectiveDate = o.optLong("effectiveDate", System.currentTimeMillis()), note = o.optString("note").takeIf { it.isNotEmpty() },
            )
          })
        }
        root.optJSONArray("accounts")?.let { arr ->
          db.accountDao().upsertAll((0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            AccountEntity(
              id = o.getString("id"), name = o.getString("name"), accountType = o.getString("accountType"),
              currencyId = o.getString("currencyId"), openingBalanceMinor = o.optLong("openingBalanceMinor", 0L),
              description = o.optString("description", ""), iconKey = o.optString("iconKey", "wallet"),
              colorHex = o.optLong("colorHex", 0xFF059669),
              sortOrder = o.optInt("sortOrder", 0),
              isActive = o.optBoolean("isActive", true),
              createdAt = o.optLong("createdAt", System.currentTimeMillis()), updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
            )
          })
        }
        root.optJSONArray("categories")?.let { arr ->
          db.categoryDao().upsertAll((0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            CategoryEntity(
              id = o.getString("id"), parentId = if (o.isNull("parentId")) null else o.optString("parentId"),
              name = o.getString("name"), nameBn = o.optString("nameBn", o.getString("name")), type = o.getString("type"),
              iconKey = o.optString("iconKey", "category"), colorHex = o.optLong("colorHex", 0xFF64748B),
              sortOrder = o.optInt("sortOrder", 0), isActive = o.optBoolean("isActive", true),
              createdAt = o.optLong("createdAt", System.currentTimeMillis()), updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
            )
          })
        }
        root.optJSONArray("transactions")?.let { arr ->
          db.transactionDao().upsertAll((0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            TransactionEntity(
              id = o.getString("id"), transactionType = o.getString("transactionType"), amountMinor = o.getLong("amountMinor"),
              currencyId = o.getString("currencyId"), exchangeRate = o.optString("exchangeRate", "1"),
              baseAmountMinor = o.optLong("baseAmountMinor", o.getLong("amountMinor")), accountId = o.getString("accountId"),
              destinationAccountId = if (o.isNull("destinationAccountId")) null else o.optString("destinationAccountId"),
              destinationAmountMinor = if (o.isNull("destinationAmountMinor")) null else o.optLong("destinationAmountMinor"),
              feeMinor = o.optLong("feeMinor", 0L),
              categoryId = if (o.isNull("categoryId")) null else o.optString("categoryId"),
              subcategoryId = if (o.isNull("subcategoryId")) null else o.optString("subcategoryId"),
              transactionDate = o.getLong("transactionDate"), description = o.optString("description", ""),
              notes = o.optString("notes", ""), paymentMethod = o.optString("paymentMethod", ""),
              reference = o.optString("reference", ""), tags = o.optString("tags", ""),
              counterparty = o.optString("counterparty", ""), status = o.optString("status", "Cleared"),
              taxMinor = o.optLong("taxMinor", 0L), quantity = o.optString("quantity", "1"), unit = o.optString("unit", "PCS"),
              relatedTransactionId = if (o.isNull("relatedTransactionId")) null else o.optString("relatedTransactionId"),
              isReversed = o.optBoolean("isReversed", false),
              createdAt = o.optLong("createdAt", System.currentTimeMillis()), updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
              deletedAt = if (o.isNull("deletedAt")) null else o.optLong("deletedAt"),
            )
          })
        }
        root.optJSONArray("lookupItems")?.let { arr ->
          db.transactionDao().insertLookupItems((0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            LookupItemEntity(
              id = o.optString("id", newId()), type = o.getString("type"), name = o.getString("name"),
              sortOrder = o.optInt("sortOrder", 0), isActive = o.optBoolean("isActive", true),
              createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            )
          })
        }
        root.optJSONArray("ledgerEntries")?.let { arr ->
          db.transactionDao().insertLedgerEntries((0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            LedgerEntryEntity(
              id = o.getString("id"), transactionId = o.getString("transactionId"), accountId = o.getString("accountId"),
              signedAmountMinor = o.getLong("signedAmountMinor"), currencyId = o.getString("currencyId"),
              entryType = o.getString("entryType"), memo = o.optString("memo", ""), createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            )
          })
        }
        root.optJSONArray("attachments")?.let { arr ->
          val receiptsDir = File(context.filesDir, "receipts").apply { mkdirs() }
          val baseCanonical = receiptsDir.canonicalPath + File.separator
          db.transactionDao().upsertAttachments((0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val rawPath = o.getString("filePath")
            require(!rawPath.contains("..") && !rawPath.contains('\u0000')) {
              "Unsafe attachment path in backup."
            }
            val safeName = rawPath.substringAfterLast('/').substringAfterLast('\\')
            require(isSafeReceiptFileName(safeName)) {
              "Invalid attachment filename in backup."
            }
            val target = File(receiptsDir, safeName)
            require(target.canonicalPath.startsWith(baseCanonical)) {
              "Attachment path escaped app storage."
            }
            TransactionAttachmentEntity(
              id = o.getString("id"), transactionId = o.getString("transactionId"), filePath = target.canonicalPath,
              mimeType = o.optString("mimeType", "image/jpeg"), merchantName = o.optString("merchantName", ""),
              receiptTotalMinor = if (o.isNull("receiptTotalMinor")) null else o.optLong("receiptTotalMinor"),
              createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            )
          })
        }
        root.optJSONArray("budgets")?.let { arr ->
          db.planningDao().upsertBudgets((0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            BudgetEntity(
              id = o.getString("id"), name = o.getString("name"), limitMinor = o.getLong("limitMinor"),
              currencyId = o.getString("currencyId"), period = o.optString("period", "MONTHLY"),
              categoryId = if (o.isNull("categoryId")) null else o.optString("categoryId"),
              subcategoryId = if (o.isNull("subcategoryId")) null else o.optString("subcategoryId"),
              startDate = if (o.isNull("startDate")) null else o.optLong("startDate"),
              endDate = if (o.isNull("endDate")) null else o.optLong("endDate"),
              warningThreshold = o.optInt("warningThreshold", 80),
              rolloverEnabled = o.optBoolean("rolloverEnabled", false),
              rolloverCarryMinor = o.optLong("rolloverCarryMinor", 0L),
              isActive = o.optBoolean("isActive", true), createdAt = o.optLong("createdAt", System.currentTimeMillis()),
              updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
            )
          })
        }
        root.optJSONArray("savingsGoals")?.let { arr ->
          db.planningDao().upsertGoals((0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            SavingsGoalEntity(
              id = o.getString("id"), name = o.getString("name"), targetMinor = o.getLong("targetMinor"),
              currentMinor = o.optLong("currentMinor", 0L), currencyId = o.getString("currencyId"),
              targetDate = if (o.isNull("targetDate")) null else o.optLong("targetDate"),
              description = o.optString("description", ""), iconKey = o.optString("iconKey", "savings"),
              colorHex = o.optLong("colorHex", 0xFF0D9488), isCompleted = o.optBoolean("isCompleted", false),
              isArchived = o.optBoolean("isArchived", false), createdAt = o.optLong("createdAt", System.currentTimeMillis()),
              updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
            )
          })
        }
        root.optJSONArray("savingsContributions")?.let { arr ->
          db.planningDao().upsertContributions((0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            SavingsContributionEntity(
              id = o.getString("id"), goalId = o.getString("goalId"), signedAmountMinor = o.getLong("signedAmountMinor"),
              note = o.optString("note", ""), linkedTransactionId = if (o.isNull("linkedTransactionId")) null else o.optString("linkedTransactionId"),
              contributedAt = o.optLong("contributedAt", System.currentTimeMillis()),
            )
          })
        }
        root.optJSONArray("debts")?.let { arr ->
          db.planningDao().upsertDebts((0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            DebtEntity(
              id = o.getString("id"), debtType = o.getString("debtType"), counterpartyName = o.getString("counterpartyName"),
              principalMinor = o.getLong("principalMinor"), paidMinor = o.optLong("paidMinor", 0L), currencyId = o.getString("currencyId"),
              interestRateText = o.optString("interestRateText", ""), dueDate = if (o.isNull("dueDate")) null else o.optLong("dueDate"),
              installmentCount = o.optInt("installmentCount", 0), installmentIntervalDays = o.optInt("installmentIntervalDays", 30),
              notes = o.optString("notes", ""), reminderEnabled = o.optBoolean("reminderEnabled", false),
              isSettled = o.optBoolean("isSettled", false), createdAt = o.optLong("createdAt", System.currentTimeMillis()),
              updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
            )
          })
        }
        root.optJSONArray("debtPayments")?.let { arr ->
          db.planningDao().upsertDebtPayments((0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            DebtPaymentEntity(
              id = o.getString("id"), debtId = o.getString("debtId"), principalAmountMinor = o.getLong("principalAmountMinor"),
              interestAmountMinor = o.optLong("interestAmountMinor", 0L),
              accountId = if (o.isNull("accountId")) null else o.optString("accountId"),
              linkedTransactionId = if (o.isNull("linkedTransactionId")) null else o.optString("linkedTransactionId"),
              note = o.optString("note", ""), paidAt = o.optLong("paidAt", System.currentTimeMillis()),
            )
          })
        }
        root.optJSONArray("recurringRules")?.let { arr ->
          db.planningDao().upsertRecurringRules((0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            RecurringRuleEntity(
              id = o.getString("id"), title = o.getString("title"), transactionType = o.getString("transactionType"),
              amountMinor = o.getLong("amountMinor"), currencyId = o.getString("currencyId"), accountId = o.getString("accountId"),
              categoryId = if (o.isNull("categoryId")) null else o.optString("categoryId"),
              subcategoryId = if (o.isNull("subcategoryId")) null else o.optString("subcategoryId"),
              recurrenceType = o.optString("recurrenceType", "MONTHLY"), intervalDays = o.optInt("intervalDays", 30),
              startDate = o.getLong("startDate"), endDate = if (o.isNull("endDate")) null else o.optLong("endDate"),
              nextDueDate = o.getLong("nextDueDate"), autoCreate = o.optBoolean("autoCreate", false),
              isActive = o.optBoolean("isActive", true), notes = o.optString("notes", ""),
              createdAt = o.optLong("createdAt", System.currentTimeMillis()), updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
            )
          })
        }
        root.optJSONArray("financialEvents")?.let { arr ->
          db.planningDao().upsertFinancialEvents((0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            FinancialEventEntity(
              id = o.getString("id"), title = o.getString("title"), eventType = o.optString("eventType", "EVENT"),
              eventDate = o.getLong("eventDate"), amountMinor = if (o.isNull("amountMinor")) null else o.optLong("amountMinor"),
              notes = o.optString("notes", ""), createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            )
          })
        }

        root.optJSONArray("transactionSplits")?.let { arr ->
          db.transactionDao().insertSplits((0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            TransactionSplitEntity(
              id = o.getString("id"), transactionId = o.getString("transactionId"),
              categoryId = if (o.isNull("categoryId")) null else o.optString("categoryId"),
              subcategoryId = if (o.isNull("subcategoryId")) null else o.optString("subcategoryId"),
              amountMinor = o.getLong("amountMinor"), note = o.optString("note", ""),
            )
          })
        }
        root.optJSONArray("tags")?.let { arr ->
          (0 until arr.length()).forEach { i ->
            val o = arr.getJSONObject(i)
            db.transactionDao().insertTag(
              TagEntity(id = o.getString("id"), name = o.getString("name"), createdAt = o.optLong("createdAt", System.currentTimeMillis()))
            )
          }
        }
        root.optJSONArray("transactionTags")?.let { arr ->
          (0 until arr.length()).forEach { i ->
            val o = arr.getJSONObject(i)
            db.transactionDao().insertTransactionTag(
              TransactionTagEntity(transactionId = o.getString("transactionId"), tagId = o.getString("tagId"))
            )
          }
        }
        root.optJSONArray("budgetCategories")?.let { arr ->
          (0 until arr.length()).forEach { i ->
            val o = arr.getJSONObject(i)
            db.planningDao().insertBudgetCategory(
              BudgetCategoryEntity(budgetId = o.getString("budgetId"), categoryId = o.getString("categoryId"))
            )
          }
        }
        root.optJSONArray("recurringOccurrences")?.let { arr ->
          db.planningDao().upsertOccurrences((0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            RecurringOccurrenceEntity(
              id = o.getString("id"), ruleId = o.getString("ruleId"), occurrenceKey = o.getString("occurrenceKey"),
              scheduledDate = o.getLong("scheduledDate"), status = o.optString("status", "POSTED"),
              transactionId = if (o.isNull("transactionId")) null else o.optString("transactionId"),
              createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            )
          })
        }
        root.optJSONArray("reminders")?.let { arr ->
          (0 until arr.length()).forEach { i ->
            val o = arr.getJSONObject(i)
            db.planningDao().upsertReminder(
              ReminderEntity(
                id = o.getString("id"), title = o.getString("title"), message = o.optString("message", ""),
                entityType = o.optString("entityType", "BUDGET"), entityId = o.optString("entityId", ""),
                remindAt = o.getLong("remindAt"), isEnabled = o.optBoolean("isEnabled", true),
                lastTriggeredAt = if (o.isNull("lastTriggeredAt")) null else o.optLong("lastTriggeredAt"),
              )
            )
          }
        }
        root.optJSONArray("auditLogs")?.let { arr ->
          db.auditDao().upsertLogs((0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            AuditLogEntity(
              id = o.getString("id"), action = o.getString("action"), entityType = o.getString("entityType"),
              entityId = o.getString("entityId"), summary = o.optString("summary", ""),
              createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            )
          })
        }

        // Restore bundled receipt photos safely with strict canonical directory confinement
        if (preview.receiptFiles.isNotEmpty()) {
          val dir = File(context.filesDir, "receipts").apply { mkdirs() }
          val baseCanonical = dir.canonicalPath + File.separator
          preview.receiptFiles.forEach { (rName, data) ->
            require(isSafeReceiptFileName(rName)) { "Unsafe receipt filename rejected." }
            val target = File(dir, rName)
            require(target.canonicalPath.startsWith(baseCanonical)) { "Receipt path escaped app storage." }
            target.writeBytes(data)
          }
        }

        db.auditDao().insertBackupHistory(
          BackupHistoryEntity(fileName = fileName, action = "RESTORE_${preview.scope}", encrypted = preview.isEncrypted, recordCount = preview.totalRecords, schemaVersion = preview.schemaVersion, status = "SUCCESS")
        )
        repository.logAudit("BACKUP_RESTORE", "BACKUP", fileName, "Restored ${preview.totalRecords} records + ${preview.receiptFiles.size} receipts")
      }
    }.onFailure { err ->
      db.auditDao().insertBackupHistory(
        BackupHistoryEntity(fileName = fileName, action = "RESTORE_FAILED", encrypted = preview.isEncrypted, recordCount = 0, schemaVersion = preview.schemaVersion, status = "ERROR: ${err.message?.take(40)}")
      )
    }
  }

  suspend fun exportTransactionsCsv(
    filteredTransactions: List<TransactionEntity>? = null,
    summary: PeriodSummary? = null,
    groupedRows: List<GroupedReportRow> = emptyList(),
    groupByLabel: String = "Category",
    periodLabel: String = "",
    baseCurrency: CurrencyEntity? = null,
    isBn: Boolean = false,
    useBnDigits: Boolean = false,
  ): File {
    val transactions = filteredTransactions ?: db.transactionDao().getAll().filter { it.deletedAt == null }
      .sortedByDescending { it.transactionDate }
    val splitsByTxId = db.transactionDao().getAllSplits().groupBy { it.transactionId }
    return reportHelper.generateCsvFile(
      transactions = transactions,
      accounts = db.accountDao().getAll().associateBy { it.id },
      categories = db.categoryDao().getAll().associateBy { it.id },
      currencies = db.currencyDao().getAll().associateBy { it.id },
      summary = summary,
      groupedRows = groupedRows,
      groupByLabel = groupByLabel,
      periodLabel = periodLabel,
      baseCurrency = baseCurrency,
      splitsByTxId = splitsByTxId,
      isBn = isBn,
      useBnDigits = useBnDigits,
    )
  }

  suspend fun exportPdfReport(
    title: String,
    periodLabel: String,
    baseCurrency: CurrencyEntity,
    summary: PeriodSummary,
    breakdown: List<CategoryBreakdownItem>,
    filteredTransactions: List<TransactionEntity>? = null,
    groupedRows: List<GroupedReportRow> = emptyList(),
    groupByLabel: String = "Category",
    isBn: Boolean = false,
    useBnDigits: Boolean = false,
  ): File {
    val txs = filteredTransactions ?: db.transactionDao().getAll().filter { it.deletedAt == null }
      .sortedByDescending { it.transactionDate }
    val splitsByTxId = db.transactionDao().getAllSplits().groupBy { it.transactionId }
    return reportHelper.generatePdfReport(
      title = title,
      periodLabel = periodLabel,
      baseCurrency = baseCurrency,
      summary = summary,
      breakdown = breakdown,
      transactions = txs,
      accounts = db.accountDao().getAll().associateBy { it.id },
      categories = db.categoryDao().getAll().associateBy { it.id },
      currencies = db.currencyDao().getAll().associateBy { it.id },
      groupedRows = groupedRows,
      groupByLabel = groupByLabel,
      splitsByTxId = splitsByTxId,
      isBn = isBn,
      useBnDigits = useBnDigits,
    )
  }

  fun printPdf(activityContext: Context, pdfFile: File, jobName: String) {
    reportHelper.printPdf(activityContext, pdfFile, jobName)
  }

  suspend fun exportXlsxReport(
    filteredTransactions: List<TransactionEntity>? = null,
    summary: PeriodSummary? = null,
    groupedRows: List<GroupedReportRow> = emptyList(),
    groupByLabel: String = "Category",
    periodLabel: String = "",
    baseCurrency: CurrencyEntity? = null,
    isBn: Boolean = false,
    useBnDigits: Boolean = false,
  ): File {
    val txs = filteredTransactions ?: db.transactionDao().getAll().filter { it.deletedAt == null }
      .sortedByDescending { it.transactionDate }
    val splitsByTxId = db.transactionDao().getAllSplits().groupBy { it.transactionId }
    return reportHelper.generateXlsxWorkbook(
      transactions = txs,
      accounts = db.accountDao().getAll().associateBy { it.id },
      categories = db.categoryDao().getAll().associateBy { it.id },
      currencies = db.currencyDao().getAll().associateBy { it.id },
      summary = summary,
      groupedRows = groupedRows,
      groupByLabel = groupByLabel,
      periodLabel = periodLabel,
      baseCurrency = baseCurrency,
      splitsByTxId = splitsByTxId,
      isBn = isBn,
      useBnDigits = useBnDigits,
    )
  }

  fun shareFile(file: File, mimeType: String, chooserTitle: String) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
      type = mimeType
      putExtra(Intent.EXTRA_STREAM, uri)
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, chooserTitle).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
  }
}
