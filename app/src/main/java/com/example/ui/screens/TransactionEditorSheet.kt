package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.example.core.localization.LocalStrings
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionSplitEntity
import com.example.data.ocr.ReceiptOcrEngine
import com.example.domain.model.TransactionType
import com.example.domain.service.OcrScanPhase
import com.example.domain.util.CategorySelectionHelper
import com.example.domain.util.MoneyMath
import com.example.domain.util.ParsedReceiptData
import com.example.ui.components.CalculatorDialog
import com.example.ui.components.MultiSelectPickerSheet
import com.example.ui.components.PickerField
import com.example.ui.components.PickerOption
import com.example.ui.components.SingleSelectPickerSheet
import com.example.ui.state.MainUiState
import com.example.ui.theme.FinanceTheme
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class TransactionEditorSeed(
  val editingId: String? = null,
  val initialType: TransactionType = TransactionType.EXPENSE,
  val amountInput: String = "",
  val accountId: String? = null,
  val destAccountId: String? = null,
  val categoryId: String? = null,
  val subcategoryId: String? = null,
  val description: String = "",
  val notes: String = "",
  val tags: String = "",
  val paymentMethod: String = "Cash",
  val reference: String = "",
  val counterparty: String = "",
  val status: String = "Cleared",
  val taxInput: String = "",
  val quantity: String = "1",
  val unit: String = "PCS",
  val initialSplits: List<TransactionSplitEntity> = emptyList(),
  val feeInput: String = "",
  val destAmountInput: String = "",
  val exchangeRateInput: String = "",
  val dateMillis: Long = System.currentTimeMillis(),
  val relatedTransactionId: String? = null,
  val openReceiptMode: Boolean = false,
) {
  companion object {
    fun fromTransaction(
      tx: TransactionEntity,
      decimals: Int,
      duplicate: Boolean = false,
      splits: List<TransactionSplitEntity> = emptyList(),
      destDecimals: Int = decimals,
    ): TransactionEditorSeed {
      return TransactionEditorSeed(
        editingId = if (duplicate) null else tx.id,
        initialType = runCatching { TransactionType.valueOf(tx.transactionType) }.getOrDefault(TransactionType.EXPENSE),
        amountInput = MoneyMath.minorToEditableString(tx.amountMinor, decimals),
        accountId = tx.accountId,
        destAccountId = tx.destinationAccountId,
        categoryId = tx.categoryId,
        subcategoryId = tx.subcategoryId,
        description = tx.description,
        notes = tx.notes,
        tags = tx.tags,
        paymentMethod = tx.paymentMethod.ifBlank { "Cash" },
        reference = tx.reference,
        counterparty = tx.counterparty,
        status = tx.status.ifBlank { "Cleared" },
        taxInput = if (tx.taxMinor > 0L) MoneyMath.minorToEditableString(tx.taxMinor, decimals) else "",
        quantity = tx.quantity.ifBlank { "1" },
        unit = tx.unit.ifBlank { "PCS" },
        initialSplits = splits,
        feeInput = if (tx.feeMinor > 0L) MoneyMath.minorToEditableString(tx.feeMinor, decimals) else "",
        destAmountInput = tx.destinationAmountMinor?.takeIf { it > 0L }?.let { MoneyMath.minorToEditableString(it, destDecimals) } ?: "",
        exchangeRateInput = if (tx.exchangeRate.isNotBlank() && tx.exchangeRate != "1") tx.exchangeRate else "",
        dateMillis = if (duplicate) System.currentTimeMillis() else tx.transactionDate,
        relatedTransactionId = if (duplicate) null else tx.relatedTransactionId,
      )
    }
  }
}

internal data class SplitDraft(
  val categoryId: String? = null,
  val subcategoryId: String? = null,
  val amountText: String = "",
  val note: String = "",
)

internal data class TransactionEditorSnapshot(
  val editingId: String?,
  val type: TransactionType,
  val amountText: String,
  val accountId: String,
  val destAccountId: String,
  val destAmountText: String,
  val feeText: String,
  val exchangeRateText: String,
  val categoryId: String?,
  val subcategoryId: String?,
  val description: String,
  val notes: String,
  val tagsText: String,
  val paymentMethod: String,
  val reference: String,
  val counterparty: String,
  val status: String,
  val taxText: String,
  val quantity: String,
  val unit: String,
  val dateMillis: Long,
  val merchantName: String,
  val receiptPath: String?,
  val splitMode: Boolean,
  val splitDrafts: List<SplitDraft>,
) {
  fun hasChangesComparedTo(initial: TransactionEditorSnapshot, copiedFromExisting: Boolean): Boolean {
    return copiedFromExisting || this != initial
  }
}

private sealed interface ActiveTxPicker {
  data object Account : ActiveTxPicker
  data object DestAccount : ActiveTxPicker
  data object Category : ActiveTxPicker
  data object Subcategory : ActiveTxPicker
  data object Party : ActiveTxPicker
  data object PaymentMethod : ActiveTxPicker
  data object Status : ActiveTxPicker
  data object Tags : ActiveTxPicker
  data object Unit : ActiveTxPicker
  data class SplitCategory(val index: Int) : ActiveTxPicker
  data class SplitSubcategory(val index: Int) : ActiveTxPicker
}

private const val CLEAR_OPTION_ID = "__none__"
private val COMMON_UNITS = listOf("PCS", "KG", "G", "L", "ML", "BOX", "PACK", "SET", "HOUR", "DAY", "MONTH")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionEditorSheet(
  seed: TransactionEditorSeed,
  state: MainUiState,
  onDismiss: () -> Unit,
  onSave: (
    id: String?,
    type: TransactionType,
    amountMinor: Long,
    accountId: String,
    destAccountId: String?,
    destAmountMinor: Long?,
    feeMinor: Long,
    categoryId: String?,
    subcategoryId: String?,
    dateMillis: Long,
    description: String,
    notes: String,
    paymentMethod: String,
    reference: String,
    tags: String,
    counterparty: String,
    status: String,
    taxMinor: Long,
    quantity: String,
    unit: String,
    splits: List<TransactionSplitEntity>,
    relatedTxId: String?,
    attachmentPath: String?,
    attachmentMerchant: String,
    overrideRate: String?,
  ) -> Unit,
  onDelete: ((String) -> Unit)? = null,
  onNeedAccount: () -> Unit,
) {
  val strings = LocalStrings.current
  val colors = FinanceTheme.colors
  val context = LocalContext.current
  val isBn = state.isBn
  val activeAccounts = state.accounts.filter { it.isActive }

  var editingId by remember { mutableStateOf(seed.editingId) }
  var type by remember { mutableStateOf(seed.initialType) }
  var amountText by remember { mutableStateOf(seed.amountInput) }
  var accountId by remember { mutableStateOf(seed.accountId ?: activeAccounts.firstOrNull()?.id ?: "") }
  var destAccountId by remember { mutableStateOf(seed.destAccountId ?: activeAccounts.firstOrNull { it.id != accountId }?.id ?: "") }
  var destAmountText by remember { mutableStateOf(seed.destAmountInput) }
  var feeText by remember { mutableStateOf(seed.feeInput) }
  var exchangeRateText by remember { mutableStateOf(seed.exchangeRateInput) }
  var categoryId by remember { mutableStateOf(seed.categoryId) }
  var subcategoryId by remember {
    mutableStateOf(CategorySelectionHelper.resolveSubcategoryForParent(state.categories, seed.categoryId, seed.subcategoryId))
  }
  var description by remember { mutableStateOf(seed.description) }
  var notes by remember { mutableStateOf(seed.notes) }
  var tagsText by remember { mutableStateOf(seed.tags) }
  var paymentMethod by remember { mutableStateOf(seed.paymentMethod.ifBlank { "Cash" }) }
  var reference by remember { mutableStateOf(seed.reference) }
  var counterparty by remember { mutableStateOf(seed.counterparty) }
  var status by remember { mutableStateOf(seed.status.ifBlank { "Cleared" }) }
  var taxText by remember { mutableStateOf(seed.taxInput) }
  var quantity by remember { mutableStateOf(seed.quantity.ifBlank { "1" }) }
  var unit by remember { mutableStateOf(seed.unit.ifBlank { "PCS" }) }
  var dateMillis by remember { mutableStateOf(seed.dateMillis) }
  var merchantName by remember { mutableStateOf("") }
  var receiptPath by remember { mutableStateOf<String?>(null) }
  var pendingCameraFile by remember { mutableStateOf<File?>(null) }
  var ocrPhase by remember { mutableStateOf<OcrScanPhase?>(null) }
  var ocrErrorText by remember { mutableStateOf<String?>(null) }
  var parsedReceipt by remember { mutableStateOf<ParsedReceiptData?>(null) }
  var errorText by remember { mutableStateOf<String?>(null) }

  var showMoreFields by remember {
    mutableStateOf(
      seed.notes.isNotBlank() || seed.tags.isNotBlank() || seed.taxInput.isNotBlank() ||
        seed.quantity != "1" || seed.openReceiptMode ||
        seed.feeInput.isNotBlank() || seed.destAmountInput.isNotBlank() || seed.exchangeRateInput.isNotBlank()
    )
  }
  var splitMode by remember { mutableStateOf(seed.initialSplits.isNotEmpty()) }
  var splitDrafts by remember {
    val dec = state.currencyMap[activeAccounts.firstOrNull { it.id == accountId }?.currencyId]?.decimalPlaces
      ?: state.baseCurrency.decimalPlaces
    mutableStateOf(
      if (seed.initialSplits.isNotEmpty()) {
        seed.initialSplits.map {
          SplitDraft(
            categoryId = it.categoryId,
            subcategoryId = CategorySelectionHelper.resolveSubcategoryForParent(state.categories, it.categoryId, it.subcategoryId),
            amountText = MoneyMath.minorToEditableString(it.amountMinor, dec),
            note = it.note,
          )
        }
      } else {
        listOf(SplitDraft(), SplitDraft())
      }
    )
  }

  // Unified bottom-sheet picker state
  var activePicker by remember { mutableStateOf<ActiveTxPicker?>(null) }
  var showDatePicker by remember { mutableStateOf(false) }
  var showTimePicker by remember { mutableStateOf(false) }
  var calcTarget by remember { mutableStateOf<String?>(null) } // "AMOUNT" or "TAX"
  var showDiscardDialog by remember { mutableStateOf(false) }
  var copiedFromExisting by remember { mutableStateOf(false) }

  // Capture normalized initial state once so untouched defaults never trigger a discard prompt.
  val initialSnapshot = remember {
    TransactionEditorSnapshot(
      editingId = editingId,
      type = type,
      amountText = amountText,
      accountId = accountId,
      destAccountId = destAccountId,
      destAmountText = destAmountText,
      feeText = feeText,
      exchangeRateText = exchangeRateText,
      categoryId = categoryId,
      subcategoryId = subcategoryId,
      description = description,
      notes = notes,
      tagsText = tagsText,
      paymentMethod = paymentMethod,
      reference = reference,
      counterparty = counterparty,
      status = status,
      taxText = taxText,
      quantity = quantity,
      unit = unit,
      dateMillis = dateMillis,
      merchantName = merchantName,
      receiptPath = receiptPath,
      splitMode = splitMode,
      splitDrafts = splitDrafts,
    )
  }

  val hasUnsavedChanges by remember {
    derivedStateOf {
      val current = TransactionEditorSnapshot(
        editingId = editingId,
        type = type,
        amountText = amountText,
        accountId = accountId,
        destAccountId = destAccountId,
        destAmountText = destAmountText,
        feeText = feeText,
        exchangeRateText = exchangeRateText,
        categoryId = categoryId,
        subcategoryId = subcategoryId,
        description = description,
        notes = notes,
        tagsText = tagsText,
        paymentMethod = paymentMethod,
        reference = reference,
        counterparty = counterparty,
        status = status,
        taxText = taxText,
        quantity = quantity,
        unit = unit,
        dateMillis = dateMillis,
        merchantName = merchantName,
        receiptPath = receiptPath,
        splitMode = splitMode,
        splitDrafts = splitDrafts,
      )
      current.hasChangesComparedTo(initialSnapshot, copiedFromExisting)
    }
  }

  val selectedAccount = state.accountMap[accountId] ?: activeAccounts.firstOrNull()
  val destAccount = state.accountMap[destAccountId]
  val srcCurrency = selectedAccount?.let { state.currencyMap[it.currencyId] } ?: state.baseCurrency
  val isCrossCurrencyTransfer = type == TransactionType.TRANSFER && destAccount != null && destAccount.currencyId != selectedAccount?.currencyId

  // Cascading Category -> Sub-category options
  val parentCategories = remember(state.categories, type) {
    CategorySelectionHelper.parentCategoriesForType(state.categories, type)
  }
  val childSubcategories = remember(state.categories, categoryId) {
    CategorySelectionHelper.subcategoriesForParent(state.categories, categoryId)
  }
  val currentCategoryLabel = remember(categoryId, parentCategories, isBn) {
    val cat = parentCategories.firstOrNull { it.id == categoryId }
    if (cat != null) (if (isBn) cat.nameBn else cat.name) else ""
  }
  val currentSubcategoryLabel = remember(subcategoryId, childSubcategories, isBn) {
    val sub = childSubcategories.firstOrNull { it.id == subcategoryId }
    if (sub != null) (if (isBn) sub.nameBn else sub.name) else ""
  }

  // Lookups (Status remains fully independent of Payment Method per user choice)
  val partyLookupType = if (type == TransactionType.INCOME) "PAYER" else "PAYEE"
  val partyOptions = remember(state.lookupItems, partyLookupType) {
    state.lookupItems.filter { it.type == partyLookupType && it.isActive }.map { it.name }
  }
  val pmOptions = remember(state.lookupItems) {
    state.lookupItems.filter { it.type == "PAYMENT_METHOD" && it.isActive }.map { it.name }
      .ifEmpty { listOf("Cash", "Card", "Bank Transfer", "bKash", "Nagad") }
  }
  val statusOptions = remember(state.lookupItems) {
    state.lookupItems.filter { it.type == "STATUS" && it.isActive }.map { it.name }
      .ifEmpty { listOf("Cleared", "Pending", "Reconciled", "Unverified") }
  }
  val allTagNames = remember(state.tags) { state.tags.map { it.name } }

  fun runOcrOnFile(path: String) {
    ocrErrorText = null
    ocrPhase = OcrScanPhase.SCANNING
    ReceiptOcrEngine.scanFile(
      context = context,
      filePath = path,
      onPhase = { phase -> ocrPhase = phase },
      onSuccess = { parsed ->
        parsedReceipt = parsed
        if (parsed.merchantName.isNotBlank()) {
          merchantName = parsed.merchantName
          if (counterparty.isBlank()) counterparty = parsed.merchantName
          if (description.isBlank()) description = parsed.merchantName
        }
        if (parsed.totalAmountInput.isNotBlank() && amountText.isBlank()) amountText = parsed.totalAmountInput
        if (parsed.taxInput.isNotBlank() && taxText.isBlank()) taxText = parsed.taxInput
        ocrPhase = null
        ocrErrorText = null
      },
      onError = { msgEn, msgBn ->
        ocrPhase = null
        ocrErrorText = if (isBn) msgBn else msgEn
      },
    )
  }

  val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
    if (uri != null) {
      val dest = File(File(context.filesDir, "receipts").apply { mkdirs() }, "rcpt_${System.currentTimeMillis()}.jpg")
      context.contentResolver.openInputStream(uri)?.use { input -> dest.outputStream().use { input.copyTo(it) } }
      receiptPath = dest.absolutePath
      runOcrOnFile(dest.absolutePath)
    }
  }
  val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
    if (success && pendingCameraFile != null) {
      receiptPath = pendingCameraFile!!.absolutePath
      runOcrOnFile(pendingCameraFile!!.absolutePath)
    }
  }
  val cameraPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
    if (granted) {
      val file = File(File(context.filesDir, "receipts").apply { mkdirs() }, "rcpt_${System.currentTimeMillis()}.jpg")
      pendingCameraFile = file
      val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
      cameraLauncher.launch(uri)
    }
  }

  fun doSave() {
    if (selectedAccount == null) {
      errorText = strings.createAccountFirst
      return
    }
    val amtMinor = MoneyMath.parseToMinorUnits(amountText, srcCurrency.decimalPlaces)
    if (amtMinor == null || amtMinor <= 0L) {
      errorText = if (isBn) "সঠিক পরিমাণ লিখুন" else "Enter a valid positive amount."
      return
    }
    if (type == TransactionType.TRANSFER && (destAccountId.isBlank() || destAccountId == selectedAccount.id)) {
      errorText = if (isBn) "ভিন্ন গন্তব্য অ্যাকাউন্ট নির্বাচন করুন" else "Choose a different destination account."
      return
    }
    val taxMinor = if (taxText.isBlank()) 0L else (MoneyMath.parseToMinorUnits(taxText, srcCurrency.decimalPlaces) ?: 0L)
    val feeMinor = if (type == TransactionType.TRANSFER) (MoneyMath.parseToMinorUnits(feeText, srcCurrency.decimalPlaces) ?: 0L) else 0L
    val destAmtMinor = if (isCrossCurrencyTransfer && destAccount != null) {
      val dDec = state.currencyMap[destAccount.currencyId]?.decimalPlaces ?: 2
      MoneyMath.parseToMinorUnits(destAmountText, dDec)
    } else null

    val builtSplits = if (splitMode && (type == TransactionType.EXPENSE || type == TransactionType.INCOME)) {
      val parsed = splitDrafts.mapNotNull { d ->
        val m = MoneyMath.parseToMinorUnits(d.amountText, srcCurrency.decimalPlaces) ?: return@mapNotNull null
        if (m <= 0L) return@mapNotNull null
        TransactionSplitEntity(
          transactionId = editingId ?: "",
          categoryId = d.categoryId,
          subcategoryId = CategorySelectionHelper.resolveSubcategoryForParent(state.categories, d.categoryId, d.subcategoryId),
          amountMinor = m,
          note = d.note.trim(),
        )
      }
      val sum = parsed.sumOf { it.amountMinor }
      if (parsed.isNotEmpty() && sum != amtMinor) {
        errorText = if (isBn) "স্প্লিট লাইনগুলোর যোগফল মোট টাকার সমান হতে হবে" else "Split amounts must equal total amount."
        return
      }
      parsed
    } else emptyList()

    val firstCat = if (builtSplits.isNotEmpty()) builtSplits.first().categoryId else categoryId
    val firstSub = if (builtSplits.isNotEmpty()) {
      builtSplits.first().subcategoryId
    } else {
      CategorySelectionHelper.resolveSubcategoryForParent(state.categories, categoryId, subcategoryId)
    }

    val validatedRate = if (exchangeRateText.isNotBlank()) {
      val parsedRate = MoneyMath.parsePositiveRate(exchangeRateText)
      if (parsedRate == null) {
        errorText = if (isBn) "সঠিক বিনিময় হার লিখুন (০-এর বেশি)" else "Enter a valid positive exchange rate."
        return
      }
      parsedRate.toPlainString()
    } else null

    onSave(
      editingId,
      type,
      amtMinor,
      selectedAccount.id,
      if (type == TransactionType.TRANSFER) destAccountId else null,
      destAmtMinor,
      feeMinor,
      if (type == TransactionType.TRANSFER) null else firstCat,
      if (type == TransactionType.TRANSFER) null else firstSub,
      dateMillis,
      description,
      notes,
      paymentMethod,
      reference,
      tagsText,
      counterparty,
      status,
      taxMinor,
      quantity.ifBlank { "1" },
      unit,
      builtSplits,
      seed.relatedTransactionId,
      receiptPath,
      merchantName,
      validatedRate,
    )
  }

  val dateTimeLabel = remember(dateMillis) {
    SimpleDateFormat("yyyy-MM-dd  HH:mm", Locale.US).format(Date(dateMillis))
  }

  val currentHasUnsavedChanges by rememberUpdatedState(hasUnsavedChanges)
  val requestDismiss: () -> Unit = {
    if (currentHasUnsavedChanges) {
      showDiscardDialog = true
    } else {
      onDismiss()
    }
  }

  val sheetState = rememberModalBottomSheetState(
    skipPartiallyExpanded = true,
    confirmValueChange = { target ->
      if (target == SheetValue.Hidden && currentHasUnsavedChanges) {
        showDiscardDialog = true
        false
      } else {
        true
      }
    },
  )
  val formScrollState = rememberScrollState()
  // Consume residual upward scroll/fling at the bottom edge to prevent bottom-edge bounce/jitter.
  val editorNestedScrollConnection = remember {
    object : NestedScrollConnection {
      override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
      ): Offset = if (available.y < 0f) Offset(0f, available.y) else Offset.Zero

      override suspend fun onPostFling(
        consumed: Velocity,
        available: Velocity,
      ): Velocity = if (available.y < 0f) Velocity(0f, available.y) else Velocity.Zero
    }
  }

  ModalBottomSheet(
    onDismissRequest = requestDismiss,
    sheetState = sheetState,
    sheetGesturesEnabled = false,
    properties = ModalBottomSheetProperties(
      shouldDismissOnBackPress = true,
      shouldDismissOnClickOutside = true,
    ),
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
    dragHandle = null,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .fillMaxHeight(0.95f)
        .navigationBarsPadding()
        .imePadding(),
    ) {
      // Classic iOS Sheet Navigation Bar with Account Picker Trigger
      Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth()) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            TextButton(
              onClick = requestDismiss,
              modifier = Modifier.heightIn(min = 48.dp).testTag("tx_cancel_button"),
            ) {
              Text(
                strings.cancel,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.primary,
              )
            }
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
              Row(
                modifier = Modifier
                  .clip(RoundedCornerShape(10.dp))
                  .heightIn(min = 48.dp)
                  .clickable {
                    if (activeAccounts.isNotEmpty()) activePicker = ActiveTxPicker.Account else onNeedAccount()
                  }
                  .padding(horizontal = 10.dp, vertical = 6.dp)
                  .testTag("tx_account_dropdown"),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  selectedAccount?.name ?: strings.selectAccount,
                  style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.width(4.dp))
                Icon(Icons.Rounded.UnfoldMore, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
              }
            }
            TextButton(
              onClick = { doSave() },
              modifier = Modifier.heightIn(min = 48.dp).testTag("tx_top_save_button"),
            ) {
              Text(
                strings.save,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
              )
            }
          }
          com.example.ui.components.IosHairlineDivider()
        }
      }

      // Scrollable Compact Form Body
      Column(
        modifier = Modifier
          .weight(1f)
          .nestedScroll(editorNestedScrollConnection)
          .verticalScroll(formScrollState)
          .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (activeAccounts.isEmpty()) {
          Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
              Text(strings.createAccountFirst, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
              TextButton(onClick = onNeedAccount) { Text(strings.add) }
            }
          }
        }

        // Type Segmented Tabs (or prominent Refund pill) + Clickable Date/Time
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (type == TransactionType.REFUND) {
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = colors.incomeContainer,
              modifier = Modifier.weight(1f).height(42.dp).testTag("type_badge_refund"),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 12.dp),
              ) {
                Icon(Icons.Rounded.Undo, contentDescription = null, tint = colors.income, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                  TransactionType.REFUND.label(isBn),
                  style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                  color = colors.income,
                )
              }
            }
          } else {
            val types = listOf(TransactionType.EXPENSE, TransactionType.INCOME, TransactionType.TRANSFER)
            Row(
              modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(11.dp))
                .background(colors.fillSecondary)
                .padding(3.dp),
            ) {
              types.forEach { t ->
                val sel = type == t
                val activeColor = when (t) {
                  TransactionType.INCOME -> colors.income
                  TransactionType.TRANSFER -> colors.transfer
                  else -> colors.expense
                }
                Surface(
                  onClick = {
                    type = t
                    if (t == TransactionType.EXPENSE || t == TransactionType.INCOME) {
                      val (resolvedCat, resolvedSub) = CategorySelectionHelper.resolveSelectionForTypeChange(
                        state.categories, t, categoryId, subcategoryId
                      )
                      categoryId = resolvedCat
                      subcategoryId = resolvedSub
                      splitDrafts = splitDrafts.map { d ->
                        val (sCat, sSub) = CategorySelectionHelper.resolveSelectionForTypeChange(
                          state.categories, t, d.categoryId, d.subcategoryId
                        )
                        d.copy(categoryId = sCat, subcategoryId = sSub)
                      }
                    }
                  },
                  shape = RoundedCornerShape(8.dp),
                  color = if (sel) activeColor else androidx.compose.ui.graphics.Color.Transparent,
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("type_chip_${t.name.lowercase()}"),
                ) {
                  Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                    Text(
                      t.label(isBn),
                      style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium),
                      color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 1,
                    )
                  }
                }
              }
            }
          }
          Column(horizontalAlignment = Alignment.End) {
            Text(
              dateTimeLabel.substringBefore("  "),
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
              color = colors.expense,
              modifier = Modifier.clickable { showDatePicker = true }.padding(2.dp),
            )
            Text(
              dateTimeLabel.substringAfter("  "),
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
              color = colors.expense,
              modifier = Modifier.clickable { showTimePicker = true }.padding(2.dp),
            )
          }
        }

        // Amount + Calculator
        CompactFormRow(label = strings.amount) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(
              value = amountText,
              onValueChange = { amountText = it; errorText = null },
              placeholder = { Text("0.00") },
              prefix = { Text("${srcCurrency.symbol} ") },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
              singleLine = true,
              textStyle = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              modifier = Modifier.weight(1f).testTag("tx_amount_input"),
            )
            FilledTonalIconButton(
              onClick = { calcTarget = "AMOUNT" },
              modifier = Modifier.size(48.dp).testTag("tx_calc_amount_button"),
            ) {
              Icon(Icons.Rounded.Calculate, contentDescription = strings.calculatorTitle, tint = MaterialTheme.colorScheme.primary)
            }
          }
        }

        // Transfer Destination Account Picker Sheet Trigger
        if (type == TransactionType.TRANSFER) {
          CompactFormRow(label = strings.destinationAccount) {
            val destLabel = destAccount?.let { "${it.name} (${state.currencyMap[it.currencyId]?.code ?: ""})" } ?: ""
            PickerField(
              value = destLabel,
              placeholder = strings.selectAccount,
              onClick = { activePicker = ActiveTxPicker.DestAccount },
              enabled = activeAccounts.any { it.id != accountId },
              modifier = Modifier.fillMaxWidth(),
              testTag = "tx_dest_account_picker",
            )
          }
        }

        // Split Toggle (for Income / Expense)
        if (type == TransactionType.EXPENSE || type == TransactionType.INCOME) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            TextButton(
              onClick = { splitMode = !splitMode },
              contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
              modifier = Modifier.testTag("tx_split_toggle"),
            ) {
              Icon(Icons.Rounded.CallSplit, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text(if (splitMode) "${strings.splitLabel} ON" else strings.splitLabel, fontWeight = FontWeight.SemiBold)
            }
            if (splitMode) {
              val totalMinor = MoneyMath.parseToMinorUnits(amountText, srcCurrency.decimalPlaces) ?: 0L
              val splitSum = splitDrafts.sumOf { MoneyMath.parseToMinorUnits(it.amountText, srcCurrency.decimalPlaces) ?: 0L }
              val rem = totalMinor - splitSum
              Text(
                "${strings.remaining}: ${MoneyMath.format(rem, srcCurrency.symbol, srcCurrency.decimalPlaces)}",
                style = MaterialTheme.typography.labelSmall,
                color = if (rem == 0L) colors.income else colors.expense,
              )
            }
          }

          if (splitMode) {
            Surface(
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                splitDrafts.forEachIndexed { idx, draft ->
                  val rowParent = parentCategories.firstOrNull { it.id == draft.categoryId }
                  val rowChildren = remember(state.categories, draft.categoryId) {
                    CategorySelectionHelper.subcategoriesForParent(state.categories, draft.categoryId)
                  }
                  val rowSub = rowChildren.firstOrNull { it.id == draft.subcategoryId }
                  val rowParentLabel = if (rowParent != null) (if (isBn) rowParent.nameBn else rowParent.name) else ""
                  val rowSubPlaceholder = when {
                    draft.categoryId == null -> strings.selectCategoryFirst
                    rowChildren.isEmpty() -> strings.noSubcategories
                    else -> strings.subcategory
                  }
                  val rowSubLabel = if (rowSub != null) (if (isBn) rowSub.nameBn else rowSub.name) else ""

                  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                      PickerField(
                        value = rowParentLabel,
                        placeholder = strings.category,
                        onClick = { activePicker = ActiveTxPicker.SplitCategory(idx) },
                        modifier = Modifier.weight(1f),
                        testTag = "tx_split_cat_$idx",
                      )
                      PickerField(
                        value = rowSubLabel,
                        placeholder = rowSubPlaceholder,
                        onClick = { activePicker = ActiveTxPicker.SplitSubcategory(idx) },
                        enabled = draft.categoryId != null && rowChildren.isNotEmpty(),
                        modifier = Modifier.weight(1f),
                        testTag = "tx_split_sub_$idx",
                      )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                      OutlinedTextField(
                        value = draft.amountText,
                        onValueChange = { v ->
                          splitDrafts = splitDrafts.toMutableList().apply { this[idx] = draft.copy(amountText = v) }
                        },
                        placeholder = { Text(strings.amount) },
                        prefix = { Text("${srcCurrency.symbol} ") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                      )
                      if (splitDrafts.size > 2) {
                        IconButton(onClick = {
                          splitDrafts = splitDrafts.toMutableList().apply { removeAt(idx) }
                        }) {
                          Icon(Icons.Rounded.RemoveCircleOutline, contentDescription = strings.delete, tint = colors.expense)
                        }
                      }
                    }
                    if (idx < splitDrafts.lastIndex) {
                      HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    }
                  }
                }
                TextButton(onClick = { splitDrafts = splitDrafts + SplitDraft() }) {
                  Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text(if (isBn) "লাইন যোগ করুন" else "Add split line")
                }
              }
            }
          }
        }

        // Payee / Payer Searchable Bottom Sheet Trigger
        if (type == TransactionType.EXPENSE || type == TransactionType.INCOME) {
          CompactFormRow(label = if (type == TransactionType.INCOME) strings.payer else strings.payee) {
            PickerField(
              value = counterparty,
              placeholder = if (type == TransactionType.INCOME) strings.selectPayer else strings.selectPayee,
              onClick = { activePicker = ActiveTxPicker.Party },
              modifier = Modifier.fillMaxWidth(),
              testTag = "tx_party_dropdown",
            )
          }
        }

        // Separate Cascading Category & Sub-category Bottom Sheet Triggers
        if (!splitMode && type != TransactionType.TRANSFER) {
          CompactFormRow(label = strings.category) {
            PickerField(
              value = currentCategoryLabel,
              placeholder = strings.selectCategory,
              onClick = { activePicker = ActiveTxPicker.Category },
              modifier = Modifier.fillMaxWidth(),
              testTag = "tx_category_dropdown",
            )
          }

          val subEnabled = categoryId != null && childSubcategories.isNotEmpty()
          val subPlaceholder = when {
            categoryId == null -> strings.selectCategoryFirst
            childSubcategories.isEmpty() -> strings.noSubcategories
            else -> strings.selectSubcategory
          }
          CompactFormRow(label = strings.subcategory) {
            PickerField(
              value = currentSubcategoryLabel,
              placeholder = subPlaceholder,
              onClick = { activePicker = ActiveTxPicker.Subcategory },
              enabled = subEnabled,
              modifier = Modifier.fillMaxWidth(),
              testTag = "tx_subcategory_picker",
            )
          }
        }

        // Payment Method Searchable Bottom Sheet Trigger
        CompactFormRow(label = strings.paymentMethod) {
          PickerField(
            value = paymentMethod,
            placeholder = strings.selectPaymentMethod,
            onClick = { activePicker = ActiveTxPicker.PaymentMethod },
            modifier = Modifier.fillMaxWidth(),
            testTag = "tx_payment_dropdown",
          )
        }

        // Status Searchable Bottom Sheet Trigger (independent of Payment Method)
        CompactFormRow(label = strings.statusLabel) {
          PickerField(
            value = status,
            placeholder = strings.selectStatus,
            onClick = { activePicker = ActiveTxPicker.Status },
            modifier = Modifier.fillMaxWidth(),
            testTag = "tx_status_dropdown",
          )
        }

        // Ref / Cheque No
        CompactFormRow(label = strings.refChequeNo) {
          OutlinedTextField(
            value = reference,
            onValueChange = { reference = it },
            placeholder = { Text(strings.optional) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("tx_ref_input"),
          )
        }

        // Description + Camera Receipt OCR Button
        CompactFormRow(label = strings.description) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(
              value = description,
              onValueChange = { description = it },
              placeholder = { Text(strings.description) },
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("tx_description_input"),
            )
            FilledTonalIconButton(
              onClick = {
                val hasCam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                if (hasCam) {
                  val file = File(File(context.filesDir, "receipts").apply { mkdirs() }, "rcpt_${System.currentTimeMillis()}.jpg")
                  pendingCameraFile = file
                  val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                  cameraLauncher.launch(uri)
                } else {
                  cameraPermLauncher.launch(Manifest.permission.CAMERA)
                }
              },
              modifier = Modifier.size(48.dp).testTag("tx_camera_button"),
            ) {
              Icon(Icons.Rounded.PhotoCamera, contentDescription = strings.scanReceipt)
            }
          }
        }

        // Receipt preview / gallery picker / OCR status & retry
        if (receiptPath != null || ocrPhase != null || ocrErrorText != null || seed.openReceiptMode) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
              onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            ) {
              Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text(if (isBn) "গ্যালারি" else "Gallery")
            }
            AnimatedVisibility(visible = ocrPhase != null) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Text(
                  text = when (ocrPhase) {
                    OcrScanPhase.DOWNLOADING_MODULE -> if (isBn) "OCR মডেল ডাউনলোড হচ্ছে..." else "Downloading OCR module..."
                    OcrScanPhase.SCANNING -> if (isBn) "OCR চলছে..." else "Scanning..."
                    null -> ""
                  },
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            receiptPath?.let { path ->
              AsyncImage(
                model = File(path),
                contentDescription = strings.attachReceipt,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)),
              )
            }
          }
          AnimatedVisibility(visible = ocrErrorText != null) {
            Surface(
              color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
              ) {
                Text(
                  text = ocrErrorText.orEmpty(),
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onErrorContainer,
                  modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                receiptPath?.let { path ->
                  TextButton(
                    onClick = { runOcrOnFile(path) },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("tx_ocr_retry_button"),
                  ) {
                    Text(
                      text = if (isBn) "পুনরায় চেষ্টা" else "Retry",
                      style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                      color = MaterialTheme.colorScheme.error,
                    )
                  }
                }
              }
            }
          }
          parsedReceipt?.let { pr ->
            Text(
              "${strings.receiptHint} (${pr.merchantName} ${pr.totalAmountInput})",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        // Collapsible More / Hide Section
        TextButton(
          onClick = { showMoreFields = !showMoreFields },
          contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
          modifier = Modifier.testTag("tx_more_hide_toggle"),
        ) {
          Text(
            if (showMoreFields) strings.hideFields else strings.moreFields,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = colors.savings,
          )
          Icon(
            if (showMoreFields) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
            contentDescription = null,
            tint = colors.savings,
          )
        }

        AnimatedVisibility(visible = showMoreFields) {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Multi-Select Tags Bottom Sheet Trigger
            CompactFormRow(label = strings.tags) {
              PickerField(
                value = tagsText,
                placeholder = strings.selectTags,
                onClick = { activePicker = ActiveTxPicker.Tags },
                modifier = Modifier.fillMaxWidth(),
                testTag = "tx_tag_dropdown",
              )
            }

            // Tax + Calculator
            CompactFormRow(label = strings.taxLabel) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                  value = taxText,
                  onValueChange = { taxText = it },
                  placeholder = { Text("0.00") },
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                  singleLine = true,
                  modifier = Modifier.weight(1f).testTag("tx_tax_input"),
                )
                FilledTonalIconButton(
                  onClick = { calcTarget = "TAX" },
                  modifier = Modifier.size(48.dp),
                ) {
                  Icon(Icons.Rounded.Calculate, contentDescription = strings.calculatorTitle)
                }
              }
            }

            // Quantity + Unit Bottom Sheet Trigger
            CompactFormRow(label = strings.quantityLabel) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                  value = quantity,
                  onValueChange = { quantity = it },
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                  singleLine = true,
                  modifier = Modifier.weight(1f).testTag("tx_quantity_input"),
                )
                PickerField(
                  value = unit,
                  placeholder = strings.selectUnit,
                  onClick = { activePicker = ActiveTxPicker.Unit },
                  modifier = Modifier.width(116.dp),
                  testTag = "tx_unit_dropdown",
                )
              }
            }

            // Transfer Fee / Exchange Rate
            if (type == TransactionType.TRANSFER) {
              CompactFormRow(label = strings.transferFee) {
                OutlinedTextField(
                  value = feeText,
                  onValueChange = { feeText = it },
                  placeholder = { Text("0.00") },
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth(),
                )
              }
            }
            if (isCrossCurrencyTransfer && destAccount != null) {
              val destSym = state.currencyMap[destAccount.currencyId]?.symbol ?: ""
              CompactFormRow(label = strings.destinationAmount) {
                OutlinedTextField(
                  value = destAmountText,
                  onValueChange = { destAmountText = it },
                  prefix = { Text("$destSym ") },
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth(),
                )
              }
            }
            if (srcCurrency.id != state.baseCurrency.id) {
              CompactFormRow(label = strings.exchangeRate) {
                OutlinedTextField(
                  value = exchangeRateText,
                  onValueChange = { exchangeRateText = it },
                  placeholder = { Text("1 ${srcCurrency.code} → ${state.baseCurrency.code}") },
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth(),
                )
              }
            }

            CompactFormRow(label = strings.notes) {
              OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                maxLines = 2,
                modifier = Modifier.fillMaxWidth(),
              )
            }
          }
        }

        errorText?.let { err ->
          Text(err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        Spacer(Modifier.height(16.dp))
      }

      // Sticky Bottom Action Bar: Delete | Copy | Save
      com.example.ui.components.IosHairlineDivider()
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .background(MaterialTheme.colorScheme.surface)
          .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        if (editingId != null && onDelete != null) {
          FilledTonalButton(
            onClick = { onDelete(editingId!!); onDismiss() },
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.filledTonalButtonColors(
              containerColor = colors.expenseContainer,
              contentColor = colors.expense,
            ),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("tx_delete_button"),
          ) {
            Text(strings.delete, maxLines = 1)
          }
        }
        FilledTonalButton(
          onClick = {
            editingId = null
            copiedFromExisting = true
            dateMillis = System.currentTimeMillis()
            errorText = null
          },
          shape = RoundedCornerShape(50),
          colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
          ),
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("tx_copy_button"),
        ) {
          Text(strings.copyLabel, maxLines = 1)
        }
        Button(
          onClick = { doSave() },
          shape = RoundedCornerShape(50),
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("save_transaction_button"),
        ) {
          Text(strings.okLabel, maxLines = 1)
        }
      }
    }
  }

  // Unified Searchable Bottom Sheet Pickers
  when (val picker = activePicker) {
    ActiveTxPicker.Account -> {
      val opts = activeAccounts.map { acc ->
        val cur = state.currencyMap[acc.currencyId]
        PickerOption(id = acc.id, title = acc.name, subtitle = cur?.code)
      }
      SingleSelectPickerSheet(
        title = strings.selectAccount,
        options = opts,
        selectedId = accountId,
        onSelect = { opt ->
          accountId = opt.id
          if (destAccountId == opt.id) {
            destAccountId = activeAccounts.firstOrNull { it.id != opt.id }?.id ?: ""
          }
        },
        onDismiss = { activePicker = null },
        sheetTestTag = "picker_sheet_account",
      )
    }

    ActiveTxPicker.DestAccount -> {
      val opts = activeAccounts.filter { it.id != accountId }.map { acc ->
        val cur = state.currencyMap[acc.currencyId]
        PickerOption(id = acc.id, title = acc.name, subtitle = cur?.code)
      }
      SingleSelectPickerSheet(
        title = strings.destinationAccount,
        options = opts,
        selectedId = destAccountId,
        onSelect = { opt -> destAccountId = opt.id },
        onDismiss = { activePicker = null },
        sheetTestTag = "picker_sheet_dest_account",
      )
    }

    ActiveTxPicker.Category -> {
      val opts = listOf(PickerOption(CLEAR_OPTION_ID, strings.noneOption, isClearOption = true)) +
        parentCategories.map { cat ->
          val childCount = CategorySelectionHelper.subcategoriesForParent(state.categories, cat.id).size
          val subHint = if (childCount > 0) {
            if (isBn) "$childCount টি সাব-ক্যাটাগরি" else "$childCount subcategories"
          } else null
          PickerOption(id = cat.id, title = if (isBn) cat.nameBn else cat.name, subtitle = subHint)
        }
      SingleSelectPickerSheet(
        title = strings.selectCategory,
        options = opts,
        selectedId = categoryId,
        onSelect = { opt ->
          if (opt.isClearOption) {
            categoryId = null
            subcategoryId = null
          } else {
            val newCatId = opt.id
            categoryId = newCatId
            subcategoryId = CategorySelectionHelper.resolveSubcategoryForParent(state.categories, newCatId, subcategoryId)
          }
        },
        onDismiss = { activePicker = null },
        sheetTestTag = "picker_sheet_category",
      )
    }

    ActiveTxPicker.Subcategory -> {
      val opts = listOf(PickerOption(CLEAR_OPTION_ID, strings.noneOption, isClearOption = true)) +
        childSubcategories.map { sub ->
          PickerOption(id = sub.id, title = if (isBn) sub.nameBn else sub.name)
        }
      SingleSelectPickerSheet(
        title = strings.selectSubcategory,
        options = opts,
        selectedId = subcategoryId,
        onSelect = { opt ->
          subcategoryId = if (opt.isClearOption) null else opt.id
        },
        onDismiss = { activePicker = null },
        sheetTestTag = "picker_sheet_subcategory",
      )
    }

    ActiveTxPicker.Party -> {
      val opts = listOf(PickerOption(CLEAR_OPTION_ID, strings.noneOption, isClearOption = true)) +
        partyOptions.map { PickerOption(id = it, title = it) }
      SingleSelectPickerSheet(
        title = if (type == TransactionType.INCOME) strings.selectPayer else strings.selectPayee,
        options = opts,
        selectedId = counterparty.takeIf { it.isNotBlank() },
        allowCustomEntry = true,
        onCustomEntry = { typed -> counterparty = typed },
        onSelect = { opt -> counterparty = if (opt.isClearOption) "" else opt.title },
        onDismiss = { activePicker = null },
        sheetTestTag = "picker_sheet_party",
      )
    }

    ActiveTxPicker.PaymentMethod -> {
      val opts = pmOptions.map { PickerOption(id = it, title = it) }
      SingleSelectPickerSheet(
        title = strings.selectPaymentMethod,
        options = opts,
        selectedId = paymentMethod,
        allowCustomEntry = true,
        onCustomEntry = { typed -> paymentMethod = typed },
        onSelect = { opt -> paymentMethod = opt.title },
        onDismiss = { activePicker = null },
        sheetTestTag = "picker_sheet_payment",
      )
    }

    ActiveTxPicker.Status -> {
      val opts = statusOptions.map { PickerOption(id = it, title = it) }
      SingleSelectPickerSheet(
        title = strings.selectStatus,
        options = opts,
        selectedId = status,
        onSelect = { opt -> status = opt.title },
        onDismiss = { activePicker = null },
        sheetTestTag = "picker_sheet_status",
      )
    }

    ActiveTxPicker.Tags -> {
      val currentSet = tagsText.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
      MultiSelectPickerSheet(
        title = strings.selectTags,
        options = allTagNames,
        selectedItems = currentSet,
        onConfirm = { chosen -> tagsText = chosen.joinToString(", ") },
        onDismiss = { activePicker = null },
        allowCustomEntry = true,
        sheetTestTag = "picker_sheet_tags",
      )
    }

    ActiveTxPicker.Unit -> {
      val opts = COMMON_UNITS.map { PickerOption(id = it, title = it) }
      SingleSelectPickerSheet(
        title = strings.selectUnit,
        options = opts,
        selectedId = unit,
        allowCustomEntry = true,
        onCustomEntry = { typed -> unit = typed.uppercase() },
        onSelect = { opt -> unit = opt.title },
        onDismiss = { activePicker = null },
        sheetTestTag = "picker_sheet_unit",
      )
    }

    is ActiveTxPicker.SplitCategory -> {
      val idx = picker.index
      val draft = splitDrafts.getOrNull(idx)
      if (draft != null) {
        val opts = listOf(PickerOption(CLEAR_OPTION_ID, strings.noneOption, isClearOption = true)) +
          parentCategories.map { cat ->
            val childCount = CategorySelectionHelper.subcategoriesForParent(state.categories, cat.id).size
            val subHint = if (childCount > 0) {
              if (isBn) "$childCount টি সাব-ক্যাটাগরি" else "$childCount subcategories"
            } else null
            PickerOption(id = cat.id, title = if (isBn) cat.nameBn else cat.name, subtitle = subHint)
          }
        SingleSelectPickerSheet(
          title = strings.selectCategory,
          options = opts,
          selectedId = draft.categoryId,
          onSelect = { opt ->
            val newParentId = if (opt.isClearOption) null else opt.id
            val validSub = CategorySelectionHelper.resolveSubcategoryForParent(state.categories, newParentId, draft.subcategoryId)
            splitDrafts = splitDrafts.toMutableList().apply {
              this[idx] = draft.copy(categoryId = newParentId, subcategoryId = validSub)
            }
          },
          onDismiss = { activePicker = null },
          sheetTestTag = "picker_sheet_split_category",
        )
      } else {
        activePicker = null
      }
    }

    is ActiveTxPicker.SplitSubcategory -> {
      val idx = picker.index
      val draft = splitDrafts.getOrNull(idx)
      if (draft != null && draft.categoryId != null) {
        val children = CategorySelectionHelper.subcategoriesForParent(state.categories, draft.categoryId)
        val opts = listOf(PickerOption(CLEAR_OPTION_ID, strings.noneOption, isClearOption = true)) +
          children.map { sub -> PickerOption(id = sub.id, title = if (isBn) sub.nameBn else sub.name) }
        SingleSelectPickerSheet(
          title = strings.selectSubcategory,
          options = opts,
          selectedId = draft.subcategoryId,
          onSelect = { opt ->
            val newSubId = if (opt.isClearOption) null else opt.id
            splitDrafts = splitDrafts.toMutableList().apply {
              this[idx] = draft.copy(subcategoryId = newSubId)
            }
          },
          onDismiss = { activePicker = null },
          sheetTestTag = "picker_sheet_split_subcategory",
        )
      } else {
        activePicker = null
      }
    }

    null -> Unit
  }

  // Calculator Modal
  calcTarget?.let { target ->
    CalculatorDialog(
      initialValue = if (target == "TAX") taxText else amountText,
      onDismiss = { calcTarget = null },
      onApply = { res ->
        if (target == "TAX") taxText = res else amountText = res
        errorText = null
      },
    )
  }

  // Date Picker
  if (showDatePicker) {
    val pickerState = rememberDatePickerState(initialSelectedDateMillis = dateMillis)
    DatePickerDialog(
      onDismissRequest = { showDatePicker = false },
      confirmButton = {
        TextButton(onClick = {
          pickerState.selectedDateMillis?.let { chosen ->
            val oldCal = Calendar.getInstance().apply { timeInMillis = dateMillis }
            val newCal = Calendar.getInstance().apply {
              timeInMillis = chosen
              set(Calendar.HOUR_OF_DAY, oldCal.get(Calendar.HOUR_OF_DAY))
              set(Calendar.MINUTE, oldCal.get(Calendar.MINUTE))
            }
            dateMillis = newCal.timeInMillis
          }
          showDatePicker = false
        }) { Text(strings.confirm) }
      },
      dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text(strings.cancel) } },
    ) {
      DatePicker(state = pickerState)
    }
  }

  // Time Picker
  if (showTimePicker) {
    val cal = remember(dateMillis) { Calendar.getInstance().apply { timeInMillis = dateMillis } }
    val tpState = rememberTimePickerState(initialHour = cal.get(Calendar.HOUR_OF_DAY), initialMinute = cal.get(Calendar.MINUTE))
    AlertDialog(
      onDismissRequest = { showTimePicker = false },
      title = { Text(if (isBn) "সময় নির্বাচন" else "Select Time") },
      text = { TimePicker(state = tpState) },
      confirmButton = {
        TextButton(onClick = {
          val updated = Calendar.getInstance().apply {
            timeInMillis = dateMillis
            set(Calendar.HOUR_OF_DAY, tpState.hour)
            set(Calendar.MINUTE, tpState.minute)
          }
          dateMillis = updated.timeInMillis
          showTimePicker = false
        }) { Text(strings.confirm) }
      },
      dismissButton = { TextButton(onClick = { showTimePicker = false }) { Text(strings.cancel) } },
    )
  }

  // Unsaved-changes confirmation dialog (Discard / Keep editing)
  if (showDiscardDialog) {
    AlertDialog(
      onDismissRequest = { showDiscardDialog = false },
      title = {
        Text(if (isBn) "পরিবর্তন বাতিল করবেন?" else "Discard changes?")
      },
      text = {
        Text(
          if (isBn) {
            "আপনার লেখা অসংরক্ষিত তথ্য মুছে যাবে।"
          } else {
            "Your unsaved entries will be lost."
          },
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            showDiscardDialog = false
            onDismiss()
          },
          colors = ButtonDefaults.textButtonColors(contentColor = colors.expense),
          modifier = Modifier.heightIn(min = 48.dp).testTag("tx_discard_confirm_button"),
        ) {
          Text(if (isBn) "বাতিল করুন" else "Discard")
        }
      },
      dismissButton = {
        TextButton(
          onClick = { showDiscardDialog = false },
          modifier = Modifier.heightIn(min = 48.dp).testTag("tx_discard_keep_button"),
        ) {
          Text(if (isBn) "থাকুন" else "Keep editing")
        }
      },
    )
  }
}

@Composable
private fun CompactFormRow(label: String, content: @Composable () -> Unit) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(
      label,
      style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.width(82.dp),
      maxLines = 2,
    )
    Box(modifier = Modifier.weight(1f)) {
      content()
    }
  }
}
