package com.example

import com.example.domain.model.TransactionType
import com.example.ui.screens.SplitDraft
import com.example.ui.screens.TransactionEditorSnapshot
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TransactionEditorSnapshotTest {

  private fun baseSnapshot() = TransactionEditorSnapshot(
    editingId = null,
    type = TransactionType.EXPENSE,
    amountText = "",
    accountId = "acc_cash",
    destAccountId = "acc_bank",
    destAmountText = "",
    feeText = "",
    exchangeRateText = "",
    categoryId = null,
    subcategoryId = null,
    description = "",
    notes = "",
    tagsText = "",
    paymentMethod = "Cash",
    reference = "",
    counterparty = "",
    status = "Cleared",
    taxText = "",
    quantity = "1",
    unit = "PCS",
    dateMillis = 1_700_000_000_000L,
    merchantName = "",
    receiptPaths = emptyList(),
    splitMode = false,
    splitDrafts = listOf(SplitDraft(), SplitDraft()),
  )

  @Test
  fun untouchedForm_hasNoUnsavedChanges() {
    val initial = baseSnapshot()
    val current = baseSnapshot()
    assertFalse(current.hasChangesComparedTo(initial, copiedFromExisting = false))
  }

  @Test
  fun editingAmountOrCategoryOrDate_marksFormDirty() {
    val initial = baseSnapshot()
    assertTrue(initial.copy(amountText = "250").hasChangesComparedTo(initial, copiedFromExisting = false))
    assertTrue(initial.copy(categoryId = "cat_food").hasChangesComparedTo(initial, copiedFromExisting = false))
    assertTrue(initial.copy(dateMillis = initial.dateMillis + 60_000L).hasChangesComparedTo(initial, copiedFromExisting = false))
    assertTrue(initial.copy(type = TransactionType.INCOME).hasChangesComparedTo(initial, copiedFromExisting = false))
    assertTrue(initial.copy(notes = "Lunch").hasChangesComparedTo(initial, copiedFromExisting = false))
    assertTrue(initial.copy(receiptPaths = listOf("/tmp/r1.jpg", "/tmp/r2.jpg")).hasChangesComparedTo(initial, copiedFromExisting = false))
    val withReceipt = initial.copy(receiptPaths = listOf("/tmp/r1.jpg"))
    assertTrue(withReceipt.copy(receiptPaths = emptyList()).hasChangesComparedTo(withReceipt, copiedFromExisting = false))
    assertTrue(
      initial.copy(
        splitMode = true,
        splitDrafts = listOf(SplitDraft(categoryId = "cat_food", amountText = "100"), SplitDraft()),
      ).hasChangesComparedTo(initial, copiedFromExisting = false)
    )
  }

  @Test
  fun revertingFieldToOriginalValue_clearsUnsavedFlag() {
    val initial = baseSnapshot().copy(editingId = "tx_1", amountText = "500")
    val edited = initial.copy(amountText = "750")
    assertTrue(edited.hasChangesComparedTo(initial, copiedFromExisting = false))
    val reverted = edited.copy(amountText = "500")
    assertFalse(reverted.hasChangesComparedTo(initial, copiedFromExisting = false))
  }

  @Test
  fun copiedExistingTransaction_isAlwaysMarkedDirty() {
    val initial = baseSnapshot().copy(editingId = "tx_1", amountText = "500")
    val copied = initial.copy(editingId = null)
    assertTrue(copied.hasChangesComparedTo(initial, copiedFromExisting = true))
  }
}
