package com.example

import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AccountEntity
import com.example.data.local.CurrencyEntity
import com.example.data.local.ExpenseDatabase
import com.example.data.local.TransactionEntity
import com.example.data.repository.BackupExportManager
import com.example.data.repository.ExpenseRepository
import com.example.data.repository.ReportExportHelper
import com.example.domain.model.TransactionType
import com.example.security.SecurityManager
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SecurityAuditRobolectricTest {

  @Test
  fun securityManager_rejectsOutOfBoundsKdfIterationsAndBadMetadata() {
    val encrypted = SecurityManager.encryptBackup("""{"app":"ExpenseManager"}""", "StrongPass1!")

    val lowIter = JSONObject(encrypted).put("iterations", 1).toString()
    assertTrue(runCatching { SecurityManager.decryptBackup(lowIter, "StrongPass1!") }.isFailure)

    val highIter = JSONObject(encrypted).put("iterations", 999_999_999).toString()
    assertTrue(runCatching { SecurityManager.decryptBackup(highIter, "StrongPass1!") }.isFailure)

    val badCipher = JSONObject(encrypted).put("cipher", "AES-128-ECB").toString()
    assertTrue(runCatching { SecurityManager.decryptBackup(badCipher, "StrongPass1!") }.isFailure)

    val badSalt = JSONObject(encrypted).put("salt", "AAAA").toString()
    assertTrue(runCatching { SecurityManager.decryptBackup(badSalt, "StrongPass1!") }.isFailure)

    val ok = SecurityManager.decryptBackup(encrypted, "StrongPass1!")
    assertTrue(ok.contains("ExpenseManager"))
  }

  @Test
  fun securityManager_verifiesSixDigitPinAndRejectsBlankSalt() {
    val (hash, salt) = SecurityManager.hashPin("482913")
    assertTrue(SecurityManager.verifyPin("482913", hash, salt))
    assertFalse(SecurityManager.verifyPin("482914", hash, salt))
    assertFalse(SecurityManager.verifyPin("482913", hash, ""))
    assertFalse(SecurityManager.verifyPin("482913", "", salt))
  }

  @Test
  fun backupManager_rejectsZipSlipReceiptPath() {
    val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    val db = ExpenseDatabase.getInstance(ctx)
    val mgr = BackupExportManager(ctx, ExpenseRepository(db))

    val baos = ByteArrayOutputStream()
    ZipOutputStream(baos).use { zip ->
      zip.putNextEntry(ZipEntry("backup.json"))
      zip.write("""{"app":"ExpenseManager","schemaVersion":3}""".toByteArray(Charsets.UTF_8))
      zip.closeEntry()
      zip.putNextEntry(ZipEntry("receipts/../../shared_prefs/evil.xml"))
      zip.write("pwn".toByteArray(Charsets.UTF_8))
      zip.closeEntry()
    }

    val res = mgr.parseAndPreviewBackupBytes(baos.toByteArray(), null)
    assertTrue(res.isFailure)
  }

  @Test
  fun reportExportHelper_neutralizesSpreadsheetFormulasInCsv() {
    val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    val helper = ReportExportHelper(ctx)
    val bdt = CurrencyEntity(id = "c1", code = "BDT", name = "Taka", symbol = "৳", decimalPlaces = 2, isBase = true)
    val acc = AccountEntity(id = "a1", name = "Wallet", accountType = "CASH", currencyId = "c1")
    val tx = TransactionEntity(
      id = "t1",
      transactionType = TransactionType.EXPENSE.name,
      amountMinor = 50000L,
      baseAmountMinor = 50000L,
      currencyId = "c1",
      accountId = "a1",
      transactionDate = 1_700_000_000_000L,
      counterparty = "=SUM(A1:A2)",
      description = "+cmd|'/C calc'!A0",
    )
    val csvFile = helper.generateCsvFile(
      transactions = listOf(tx),
      accounts = mapOf("a1" to acc),
      categories = emptyMap(),
      currencies = mapOf("c1" to bdt),
    )
    val content = csvFile.readText(Charsets.UTF_8)
    assertTrue(content.contains("'=SUM(A1:A2)"))
    assertTrue(content.contains("'+cmd|'/C calc'!A0"))
    assertEquals(true, content.contains(",500,0,"))
    csvFile.delete()
  }

  @Test
  fun backupManager_rejectsTraversalInAttachmentFilePathAndRelinksSafeNames() = kotlinx.coroutines.runBlocking {
    val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    val db = ExpenseDatabase.getInstance(ctx)
    val repo = ExpenseRepository(db)
    val mgr = BackupExportManager(ctx, repo)

    val evilJson = """
      {
        "app": "ExpenseManager",
        "schemaVersion": 3,
        "scope": "DATABASE_ONLY",
        "currencies": [{"id":"c_t","code":"BDT","name":"Taka","symbol":"৳","isBase":true}],
        "accounts": [{"id":"a_t","name":"Wallet","accountType":"CASH","currencyId":"c_t","openingBalanceMinor":0}],
        "transactions": [{"id":"t_t","transactionType":"EXPENSE","amountMinor":100,"currencyId":"c_t","accountId":"a_t","transactionDate":1700000000000}],
        "attachments": [{"id":"att_evil","transactionId":"t_t","filePath":"../../shared_prefs/evil.xml"}]
      }
    """.trimIndent()
    val evilPreview = mgr.parseAndPreviewBackupBytes(evilJson.toByteArray(Charsets.UTF_8), null).getOrThrow()
    val evilRestore = mgr.restoreFromPreview(evilPreview, "evil.json")
    assertTrue(evilRestore.isFailure)

    val safeJson = """
      {
        "app": "ExpenseManager",
        "schemaVersion": 3,
        "scope": "DATABASE_ONLY",
        "currencies": [{"id":"c_t2","code":"BDT","name":"Taka","symbol":"৳","isBase":true}],
        "accounts": [{"id":"a_t2","name":"Wallet","accountType":"CASH","currencyId":"c_t2","openingBalanceMinor":0}],
        "transactions": [{"id":"t_t2","transactionId":"t_t2","transactionType":"EXPENSE","amountMinor":100,"currencyId":"c_t2","accountId":"a_t2","transactionDate":1700000000000}],
        "attachments": [{"id":"att_safe","transactionId":"t_t2","filePath":"/data/user/0/com.old.pkg/files/receipts/rcpt_999.jpg"}]
      }
    """.trimIndent()
    val safePreview = mgr.parseAndPreviewBackupBytes(safeJson.toByteArray(Charsets.UTF_8), null).getOrThrow()
    val safeRestore = mgr.restoreFromPreview(safePreview, "safe.json")
    assertTrue(safeRestore.isSuccess)
    val restoredAtt = db.transactionDao().getAllAttachments().first { it.id == "att_safe" }
    val receiptsRoot = java.io.File(ctx.filesDir, "receipts").canonicalPath + java.io.File.separator
    assertTrue(restoredAtt.filePath.startsWith(receiptsRoot))
    assertTrue(restoredAtt.filePath.endsWith("rcpt_999.jpg"))
  }
}
