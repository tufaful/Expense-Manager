package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.core.localization.LocalStrings
import com.example.data.local.CurrencyEntity
import com.example.data.local.ExpenseDatabase
import com.example.data.repository.BackupPreview
import com.example.data.repository.BackupScope
import com.example.domain.service.AnalyticsCalculator
import com.example.domain.util.DateUtils
import com.example.domain.util.MoneyMath
import com.example.security.BiometricHelper
import com.example.ui.components.MiuiCard
import com.example.ui.state.MainUiState
import com.example.ui.state.MainViewModel
import com.example.ui.theme.FinanceTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun CurrenciesScreen(state: MainUiState, vm: MainViewModel, onBack: () -> Unit) {
  val strings = LocalStrings.current
  var showAddCurrency by remember { mutableStateOf(false) }
  var showAddRate by remember { mutableStateOf(false) }
  var calcAmount by remember { mutableStateOf("100") }
  var calcFromId by remember { mutableStateOf(state.currencies.firstOrNull { it.id != state.baseCurrency.id }?.id ?: state.baseCurrency.id) }

  SubScreenScaffold(
    title = strings.currenciesTitle,
    onBack = onBack,
    actions = {
      TextButton(onClick = { showAddRate = true }) { Text(strings.addRate) }
      IconButton(onClick = { showAddCurrency = true }) { Icon(Icons.Rounded.Add, contentDescription = strings.addCurrency) }
    },
  ) { pad ->
    LazyColumn(
      modifier = Modifier.padding(pad),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      // Offline Currency Conversion Calculator
      if (state.currencies.size >= 2) {
        item {
          val fromCur = state.currencyMap[calcFromId] ?: state.currencies.first()
          val baseCur = state.baseCurrency
          val rateStr = AnalyticsCalculator.resolveRate(fromCur.id, baseCur.id, state.rates, baseCur.id) ?: "1"
          val fromMinor = MoneyMath.parseToMinorUnits(
            calcAmount,
            fromCur.decimalPlaces,
            fromCur.decimalSeparator,
            fromCur.thousandSeparator,
          ) ?: 0L
          val convertedMinor = MoneyMath.convertMinorUnits(fromMinor, fromCur.decimalPlaces, baseCur.decimalPlaces, rateStr)
          MiuiCard(modifier = Modifier.fillMaxWidth()) {
            Text(if (state.isBn) "মুদ্রা রূপান্তর ক্যালকুলেটর" else "Currency Converter", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              items(state.currencies) { c ->
                FilterChip(selected = calcFromId == c.id, onClick = { calcFromId = c.id }, label = { Text(c.code) })
              }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
              value = calcAmount,
              onValueChange = { calcAmount = it },
              label = { Text(if (state.isBn) "${fromCur.code} পরিমাণ" else "${fromCur.code} amount") },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(6.dp))
            Text(
              "≈ ${MoneyMath.format(amountMinor = convertedMinor, symbol = baseCur.symbol, decimalPlaces = baseCur.decimalPlaces, symbolBefore = baseCur.symbolBefore, thousandSeparator = baseCur.thousandSeparator, decimalSeparator = baseCur.decimalSeparator, useBengaliDigits = state.useBnDigits)} ${baseCur.code}  (${if (state.isBn) "হার" else "rate"}: $rateStr)",
              style = MaterialTheme.typography.titleSmall,
              color = FinanceTheme.colors.savings,
            )
          }
        }
      }

      items(state.currencies, key = { it.id }) { cur ->
        MiuiCard(modifier = Modifier.fillMaxWidth()) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
              Text("${cur.symbol}  ${cur.code} — ${cur.name}", style = MaterialTheme.typography.titleMedium)
              val pos = if (cur.symbolBefore) {
                if (state.isBn) "আগে" else "Before"
              } else {
                if (state.isBn) "পরে" else "After"
              }
              Text(
                if (state.isBn) "দশমিক: ${cur.decimalPlaces} • চিহ্ন: $pos • বিভাজক: '${cur.thousandSeparator}'/'${cur.decimalSeparator}'"
                else "Decimals: ${cur.decimalPlaces} • Symbol: $pos • Sep: '${cur.thousandSeparator}'/'${cur.decimalSeparator}'",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            if (cur.id == state.baseCurrency.id) {
              Surface(shape = RoundedCornerShape(8.dp), color = FinanceTheme.colors.incomeContainer) {
                Text(
                  if (state.isBn) "মূল" else "BASE",
                  color = FinanceTheme.colors.income,
                  style = MaterialTheme.typography.labelSmall,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
              }
            } else {
              TextButton(onClick = { vm.saveCurrency(cur.copy(isBase = true), makeBase = true) }) {
                Text(if (state.isBn) "মূল মুদ্রা করুন" else "Set Base")
              }
            }
          }
        }
      }
      if (state.rates.isNotEmpty()) {
        item {
          Spacer(Modifier.height(6.dp))
          Text(strings.exchangeRate, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        }
        items(state.rates, key = { it.id }) { r ->
          val from = state.currencyMap[r.fromCurrencyId]?.code ?: r.fromCurrencyId
          val to = state.currencyMap[r.toCurrencyId]?.code ?: r.toCurrencyId
          MiuiCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text("1 $from = ${r.rate} $to", style = MaterialTheme.typography.titleSmall)
              Text(DateUtils.formatShortDate(r.effectiveDate, state.isBn), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
          }
        }
      }
    }
  }

  if (showAddCurrency) {
    var code by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var symbol by remember { mutableStateOf("") }
    var dec by remember { mutableStateOf("2") }
    var symbolBefore by remember { mutableStateOf(true) }
    var thousandSep by remember { mutableStateOf(",") }
    var decimalSep by remember { mutableStateOf(".") }
    var formError by remember { mutableStateOf<String?>(null) }
    AlertDialog(
      onDismissRequest = { showAddCurrency = false },
      title = { Text(strings.addCurrency) },
      text = {
        Column(
          modifier = Modifier.verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedTextField(value = code, onValueChange = { code = it.uppercase().take(5); formError = null }, label = { Text(if (state.isBn) "কোড (যেমন JPY)" else "Code (e.g. JPY)") }, singleLine = true)
          OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(if (state.isBn) "নাম" else "Name") }, singleLine = true)
          OutlinedTextField(value = symbol, onValueChange = { symbol = it.take(4); formError = null }, label = { Text(if (state.isBn) "চিহ্ন (যেমন ¥)" else "Symbol (e.g. ¥)") }, singleLine = true)
          OutlinedTextField(value = dec, onValueChange = { dec = it }, label = { Text(if (state.isBn) "দশমিক ঘর (0-4)" else "Decimal Places (0-4)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = symbolBefore, onClick = { symbolBefore = true }, label = { Text(if (state.isBn) "চিহ্ন আগে" else "Symbol Before") })
            FilterChip(selected = !symbolBefore, onClick = { symbolBefore = false }, label = { Text(if (state.isBn) "চিহ্ন পরে" else "After") })
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = thousandSep, onValueChange = { thousandSep = it.take(1) }, label = { Text(if (state.isBn) "হাজার বিভাজক" else "Thousand Sep") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = decimalSep, onValueChange = { decimalSep = it.take(1) }, label = { Text(if (state.isBn) "দশমিক বিভাজক" else "Decimal Sep") }, singleLine = true, modifier = Modifier.weight(1f))
          }
          if (formError != null) {
            Text(formError!!, color = FinanceTheme.colors.expense, style = MaterialTheme.typography.labelSmall)
          }
        }
      },
      confirmButton = {
        TextButton(onClick = {
          when {
            code.isBlank() -> formError = if (state.isBn) "মুদ্রার কোড লিখুন (যেমন USD, JPY)।" else "Enter a currency code (e.g. USD, JPY)."
            symbol.isBlank() -> formError = if (state.isBn) "মুদ্রার চিহ্ন লিখুন (যেমন $, ¥)।" else "Enter a currency symbol (e.g. $, ¥)."
            else -> {
              vm.saveCurrency(
                CurrencyEntity(
                  id = "curr_${code.trim().lowercase()}",
                  code = code.trim(),
                  name = name.trim().ifBlank { code.trim() },
                  symbol = symbol.trim(),
                  decimalPlaces = (dec.toIntOrNull() ?: 2).coerceIn(0, 4),
                  symbolBefore = symbolBefore,
                  thousandSeparator = thousandSep.ifEmpty { "," },
                  decimalSeparator = decimalSep.ifEmpty { "." },
                  isCustom = true,
                ),
                makeBase = false,
              )
              showAddCurrency = false
            }
          }
        }) { Text(strings.save) }
      },
      dismissButton = { TextButton(onClick = { showAddCurrency = false }) { Text(strings.cancel) } },
    )
  }

  if (showAddRate) {
    var fromId by remember { mutableStateOf(state.currencies.firstOrNull { it.id != state.baseCurrency.id }?.id ?: state.baseCurrency.id) }
    var rateText by remember { mutableStateOf("") }
    var rateError by remember { mutableStateOf<String?>(null) }
    val foreignCurrencies = remember(state.currencies, state.baseCurrency.id) {
      state.currencies.filter { it.id != state.baseCurrency.id }
    }
    AlertDialog(
      onDismissRequest = { showAddRate = false },
      title = { Text("${strings.addRate} → ${state.baseCurrency.code}") },
      text = {
        Column(
          modifier = Modifier.verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          if (foreignCurrencies.isEmpty()) {
            Text(
              if (state.isBn) "বিনিময় হার যোগ করতে প্রথমে আরেকটি মুদ্রা যোগ করুন।" else "Add another currency first to set an exchange rate.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              items(foreignCurrencies) { c ->
                FilterChip(selected = fromId == c.id, onClick = { fromId = c.id; rateError = null }, label = { Text(c.code) })
              }
            }
            val selCode = state.currencyMap[fromId]?.code ?: ""
            OutlinedTextField(
              value = rateText,
              onValueChange = { rateText = it; rateError = null },
              label = {
                Text(
                  if (state.isBn) "১ $selCode = কত ${state.baseCurrency.code}?"
                  else "1 $selCode = ? ${state.baseCurrency.code}",
                )
              },
              isError = rateError != null,
              supportingText = rateError?.let { msg -> { Text(msg) } },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
              singleLine = true,
            )
          }
        }
      },
      confirmButton = {
        TextButton(
          enabled = foreignCurrencies.isNotEmpty(),
          onClick = {
            val parsed = MoneyMath.parsePositiveRate(rateText)
            if (parsed == null) {
              rateError = if (state.isBn) "০ এর চেয়ে বড় একটি সঠিক বিনিময় হার লিখুন।" else "Enter a valid positive exchange rate."
              return@TextButton
            }
            vm.addExchangeRate(fromId, state.baseCurrency.id, parsed.toPlainString(), null)
            showAddRate = false
          },
        ) { Text(strings.save) }
      },
      dismissButton = { TextButton(onClick = { showAddRate = false }) { Text(strings.cancel) } },
    )
  }
}

@Composable
fun BackupRestoreScreen(state: MainUiState, vm: MainViewModel, onBack: () -> Unit) {
  val strings = LocalStrings.current
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var password by remember { mutableStateOf("") }
  var selectedScope by remember { mutableStateOf(BackupScope.FULL) }
  var pendingBytes by remember { mutableStateOf<Pair<String, ByteArray>?>(null) }
  var restorePreview by remember { mutableStateOf<Pair<String, BackupPreview>?>(null) }
  var isPreviewing by remember { mutableStateOf(false) }
  var errorMsg by remember { mutableStateOf<String?>(null) }

  val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
    if (uri != null) {
      scope.launch {
        isPreviewing = true
        try {
          val maxBytes = 60 * 1024 * 1024
          val readRes = withContext(Dispatchers.IO) {
            runCatching {
              val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                while (true) {
                  val n = input.read(buf)
                  if (n <= 0) break
                  total += n
                  require(total <= maxBytes) {
                    if (state.isBn) "ব্যাকআপ ফাইল সর্বোচ্চ নিরাপদ সীমা (৬০ MB) ছাড়িয়ে গেছে।"
                    else "Backup file exceeds maximum safe size (60 MB)."
                  }
                  out.write(buf, 0, n)
                }
                out.toByteArray()
              } ?: ByteArray(0)
              (uri.lastPathSegment ?: "backup") to bytes
            }
          }
          readRes.onFailure {
            errorMsg = it.message
          }.onSuccess { (name, bytes) ->
            val res = vm.previewBackupBytesAsync(bytes, password.takeIf { it.isNotBlank() })
            if (res.isSuccess) {
              restorePreview = name to res.getOrThrow()
              pendingBytes = null
              errorMsg = null
            } else {
              pendingBytes = name to bytes
              errorMsg = res.exceptionOrNull()?.message
            }
          }
        } finally {
          isPreviewing = false
        }
      }
    }
  }

  SubScreenScaffold(title = strings.backupRestoreTitle, onBack = onBack) { pad ->
    LazyColumn(
      modifier = Modifier.padding(pad),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        MiuiCard(modifier = Modifier.fillMaxWidth()) {
          Text(strings.createEncryptedBackup, style = MaterialTheme.typography.titleMedium)
          Spacer(Modifier.height(6.dp))
          Text(
            if (state.isBn) {
              "ডাটাবেস ও রিসিপ্ট ছবিসহ সম্পূর্ণ AES-256-GCM এনক্রিপ্টেড ZIP ব্যাকআপ অথবা নিচের আংশিক পরিসর বেছে নিন।"
            } else {
              "Supports full AES-256-GCM encrypted ZIP archives bundling database + receipt photos, or partial scopes below."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(Modifier.height(10.dp))
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(BackupScope.entries) { sc ->
              FilterChip(
                selected = selectedScope == sc,
                onClick = { selectedScope = sc },
                label = { Text(localizedBackupScope(sc, state.isBn)) },
              )
            }
          }
          Spacer(Modifier.height(10.dp))
          OutlinedTextField(
            value = password,
            onValueChange = { password = it; errorMsg = null },
            label = { Text(strings.backupPassword) },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          Spacer(Modifier.height(12.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
              enabled = !state.isBackingUp,
              onClick = {
                if (password.isNotEmpty() && password.length < 6) {
                  errorMsg = if (state.isBn) {
                    "AES-256-GCM এনক্রিপশনের জন্য পাসওয়ার্ড কমপক্ষে ৬ অক্ষরের হতে হবে।"
                  } else {
                    "Password must be at least 6 characters for AES-256-GCM encryption."
                  }
                  return@Button
                }
                errorMsg = null
                vm.createBackupAndShare(password.takeIf { it.length >= 6 }, selectedScope)
              },
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("create_backup_button"),
            ) {
              if (state.isBackingUp) {
                CircularProgressIndicator(
                  modifier = Modifier.size(16.dp),
                  strokeWidth = 2.dp,
                  color = MaterialTheme.colorScheme.onPrimary,
                )
              } else {
                Icon(Icons.Rounded.EnhancedEncryption, contentDescription = null, modifier = Modifier.size(18.dp))
              }
              Spacer(Modifier.width(6.dp))
              Text(
                when {
                  state.isBackingUp -> if (state.isBn) "প্রস্তুত হচ্ছে..." else "Working..."
                  password.length >= 6 -> if (state.isBn) "এনক্রিপ্টেড" else "Encrypted"
                  else -> if (state.isBn) "তৈরি করুন" else "Create"
                },
              )
            }
            OutlinedButton(
              enabled = !state.isBackingUp && !isPreviewing,
              onClick = { filePicker.launch(arrayOf("*/*")) },
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("restore_backup_button"),
            ) {
              if (isPreviewing) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
              } else {
                Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
              }
              Spacer(Modifier.width(6.dp))
              Text(if (isPreviewing) (if (state.isBn) "যাচাই হচ্ছে..." else "Reading...") else strings.restoreBackup)
            }
          }
          if (pendingBytes != null) {
            Spacer(Modifier.height(8.dp))
            TextButton(
              enabled = !isPreviewing,
              onClick = {
                val (name, bytes) = pendingBytes!!
                scope.launch {
                  isPreviewing = true
                  try {
                    val res = vm.previewBackupBytesAsync(bytes, password.takeIf { it.isNotBlank() })
                    if (res.isSuccess) {
                      restorePreview = name to res.getOrThrow()
                      pendingBytes = null
                      errorMsg = null
                    } else {
                      errorMsg = res.exceptionOrNull()?.message
                    }
                  } finally {
                    isPreviewing = false
                  }
                }
              },
            ) {
              Text(if (state.isBn) "উপরের পাসওয়ার্ড দিয়ে আনলক করুন" else "Decrypt with password above")
            }
          }
          if (errorMsg != null) {
            Spacer(Modifier.height(8.dp))
            Text(errorMsg!!, color = FinanceTheme.colors.expense, style = MaterialTheme.typography.labelMedium)
          }
        }
      }

      item { Text(strings.backupHistory, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)) }
      items(state.backupHistory, key = { it.id }) { h ->
        MiuiCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column(modifier = Modifier.weight(1f)) {
              Text(h.fileName, style = MaterialTheme.typography.titleSmall)
              Text(
                if (state.isBn) "${localizedBackupAction(h.action, true)} • ${h.recordCount}টি রেকর্ড • ${localizedBackupStatus(h.status, true)}"
                else "${h.action} • ${h.recordCount} records • ${h.status}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Text(DateUtils.formatShortDate(h.createdAt, state.isBn), style = MaterialTheme.typography.labelSmall)
          }
        }
      }
    }
  }

  restorePreview?.let { (name, preview) ->
    AlertDialog(
      onDismissRequest = { restorePreview = null },
      title = { Text(if (state.isBn) "রিস্টোর নিশ্চিত করুন" else "Confirm Restore") },
      text = {
        Text(
          if (state.isBn) {
            "স্কিমা v${preview.schemaVersion} (${preview.scope})\n" +
              "মুদ্রা: ${preview.currencyCount}\n" +
              "অ্যাকাউন্ট: ${preview.accountCount}\n" +
              "ক্যাটাগরি: ${preview.categoryCount}\n" +
              "লেনদেন: ${preview.transactionCount}\n" +
              "বাজেট: ${preview.budgetCount}, লক্ষ্য: ${preview.goalCount}, ঋণ: ${preview.debtCount}\n" +
              "সংযুক্ত রিসিপ্ট: ${preview.receiptFiles.size}\n\n" +
              "ডুপ্লিকেট ছাড়াই সব তথ্য নিরাপদে পুনরুদ্ধার হবে।"
          } else {
            "Schema v${preview.schemaVersion} (${preview.scope})\n" +
              "Currencies: ${preview.currencyCount}\n" +
              "Accounts: ${preview.accountCount}\n" +
              "Categories: ${preview.categoryCount}\n" +
              "Transactions: ${preview.transactionCount}\n" +
              "Budgets: ${preview.budgetCount}, Goals: ${preview.goalCount}, Debts: ${preview.debtCount}\n" +
              "Bundled Receipts: ${preview.receiptFiles.size}\n\n" +
              "Records restore atomically using stable IDs without duplicates."
          },
        )
      },
      confirmButton = {
        TextButton(onClick = {
          vm.confirmRestore(preview, name)
          restorePreview = null
        }) { Text(strings.confirm) }
      },
      dismissButton = { TextButton(onClick = { restorePreview = null }) { Text(strings.cancel) } },
    )
  }
}

@Composable
fun SecuritySettingsScreen(state: MainUiState, vm: MainViewModel, onBack: () -> Unit) {
  val strings = LocalStrings.current
  val context = LocalContext.current
  var showSetPin by remember { mutableStateOf(false) }
  var showDisablePinConfirm by remember { mutableStateOf(false) }
  val canBiometric = remember { BiometricHelper.isBiometricAvailable(context) }

  val notifPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
    vm.setNotificationsEnabled(granted)
  }

  SubScreenScaffold(title = strings.securityTitle, onBack = onBack) { pad ->
    LazyColumn(
      modifier = Modifier.padding(pad),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Privacy & Security Dashboard Card
      item {
        MiuiCard(modifier = Modifier.fillMaxWidth()) {
          Text(strings.privacyDashboard, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
          Spacer(Modifier.height(8.dp))
          Text(
            if (state.isBn) "• ইন্টারনেট অনুমতি: নেই (১০০% অফলাইন)" else "• Network Permission: NONE (100% Offline)",
            style = MaterialTheme.typography.bodySmall,
            color = FinanceTheme.colors.income,
          )
          Text(
            if (state.isBn) "• ক্লাউড অটো-ব্যাকআপ: বন্ধ (গোপনীয়তা সুরক্ষিত)" else "• Cloud Auto-Backup: Disabled",
            style = MaterialTheme.typography.bodySmall,
            color = FinanceTheme.colors.income,
          )
          Text(
            if (state.isBn) {
              "• পিন লক: ${if (state.settings.pinEnabled) "চালু আছে" else "চালু নেই"}"
            } else {
              "• PIN Lock: ${if (state.settings.pinEnabled) "Active" else "Not Enabled"}"
            },
            style = MaterialTheme.typography.bodySmall,
          )
          Text(
            if (state.isBn) {
              "• বায়োমেট্রিক আনলক: ${if (canBiometric) "পাওয়া যাচ্ছে" else "এই ডিভাইসে নেই"}"
            } else {
              "• Biometric Hardware: ${if (canBiometric) "Available" else "Unavailable"}"
            },
            style = MaterialTheme.typography.bodySmall,
          )
          Text(
            if (state.isBn) "• ক্লাউড সিঙ্ক: বন্ধ" else "• Cloud Sync: Disabled",
            style = MaterialTheme.typography.bodySmall,
          )
        }
      }

      item {
        MiuiCard(modifier = Modifier.fillMaxWidth()) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
              Text(strings.appPinLock, style = MaterialTheme.typography.titleMedium)
              Text(
                if (state.isBn) "নিরাপদ এনক্রিপ্টেড পিন যাচাই" else "Salted hash PIN protection",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            if (state.settings.pinEnabled) {
              TextButton(onClick = { showDisablePinConfirm = true }) { Text(strings.disablePin, color = FinanceTheme.colors.expense) }
            }
          }
          Spacer(Modifier.height(10.dp))
          FilledTonalButton(
            onClick = { showSetPin = true },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
          ) {
            Icon(Icons.Rounded.Pin, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text(strings.setPin)
          }
          if (state.settings.pinEnabled && canBiometric) {
            com.example.ui.components.IosHairlineDivider(modifier = Modifier.padding(vertical = 10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
              Text(strings.biometricUnlock, style = MaterialTheme.typography.titleSmall)
              Switch(checked = state.settings.biometricEnabled, onCheckedChange = { vm.setBiometricEnabled(it) })
            }
          }
          if (state.settings.pinEnabled) {
            Spacer(Modifier.height(8.dp))
            Text(strings.autoLock, style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              val lockOptions = if (state.isBn) {
                listOf(0 to "তাৎক্ষণিক", 30 to "৩০ সে.", 60 to "১ মি.", 300 to "৫ মি.")
              } else {
                listOf(0 to "Immediate", 30 to "30s", 60 to "1 min", 300 to "5 min")
              }
              items(lockOptions) { (sec, lbl) ->
                FilterChip(
                  selected = state.settings.autoLockSeconds == sec,
                  onClick = { vm.setAutoLockSeconds(sec) },
                  label = { Text(lbl) },
                  shape = RoundedCornerShape(50),
                  modifier = Modifier.heightIn(min = 48.dp),
                )
              }
            }
          }
        }
      }

      item {
        MiuiCard(modifier = Modifier.fillMaxWidth()) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
              Text(strings.screenshotProtection, style = MaterialTheme.typography.titleSmall)
              Text(
                if (state.isBn) "স্ক্রিনশট ও রিসেন্ট প্রিভিউ লুকিয়ে রাখে" else "Prevents screenshots & recents preview",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(checked = state.settings.screenshotProtection, onCheckedChange = { vm.setScreenshotProtection(it) })
          }
          com.example.ui.components.IosHairlineDivider(modifier = Modifier.padding(vertical = 10.dp))
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
              Text(strings.hideBalance, style = MaterialTheme.typography.titleSmall)
              Text(
                if (state.isBn) "ড্যাশবোর্ড, হিসাব ও উইজেটে অঙ্ক লুকায়" else "Masks amounts on Dashboard, Ledger & Widgets",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(checked = state.settings.hideBalances, onCheckedChange = { vm.toggleHideBalances() })
          }
          com.example.ui.components.IosHairlineDivider(modifier = Modifier.padding(vertical = 10.dp))
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
              Text(strings.notificationsLabel, style = MaterialTheme.typography.titleSmall)
              Text(
                if (state.isBn) "অফলাইন বাজেট ও বিল রিমাইন্ডার" else "Offline reminders",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = state.notificationsEnabled,
              onCheckedChange = { enable ->
                if (enable && Build.VERSION.SDK_INT >= 33 &&
                  ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                  notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                  vm.setNotificationsEnabled(enable)
                }
              },
            )
          }
          com.example.ui.components.IosHairlineDivider(modifier = Modifier.padding(vertical = 10.dp))
          Text(strings.accentColor, style = MaterialTheme.typography.titleSmall)
          Spacer(Modifier.height(8.dp))
          com.example.ui.components.IosSegmentedControl(
            items = listOf(
              if (state.isBn) "নীল (Sapphire)" else "Sapphire Blue",
              if (state.isBn) "সবুজ (Emerald)" else "Emerald Green",
            ),
            selectedIndex = if (state.settings.primaryAccent.uppercase() == "EMERALD_ACCENT") 1 else 0,
            onSelect = { idx -> vm.setPrimaryAccent(if (idx == 1) "EMERALD_ACCENT" else "IOS_BLUE") },
            testTagPrefix = "accent_seg",
          )
        }
      }

      item {
        MiuiCard(modifier = Modifier.fillMaxWidth()) {
          Text(
            if (state.isBn) "ডাটা সুরক্ষা তথ্য" else "Database Protection Note",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
          )
          Spacer(Modifier.height(6.dp))
          Text(
            if (state.isBn) {
              "আপনার স্থানীয় ডাটাবেস ফোনের বিল্ট-ইন এনক্রিপশন দিয়ে সুরক্ষিত। পাসওয়ার্ডযুক্ত ব্যাকআপ ফাইল AES-256-GCM এনক্রিপশন ব্যবহার করে।"
            } else {
              "Local Room/SQLite relies on Android device-level file-based encryption. Password-protected backups use AES-256-GCM encryption."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }

  if (showSetPin) {
    val requiresCurrent = state.settings.pinEnabled
    var currentPin by remember { mutableStateOf("") }
    var pin1 by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var lockoutSec by remember { mutableLongStateOf(vm.pinLockoutRemainingSeconds()) }
    LaunchedEffect(showSetPin, lockoutSec) {
      while (lockoutSec > 0L) {
        kotlinx.coroutines.delay(1000L)
        lockoutSec = vm.pinLockoutRemainingSeconds()
      }
    }
    AlertDialog(
      onDismissRequest = { showSetPin = false },
      title = { Text(strings.setPin) },
      text = {
        Column(
          modifier = Modifier.verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (requiresCurrent) {
            OutlinedTextField(
              value = currentPin,
              onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) { currentPin = it; err = null } },
              enabled = lockoutSec <= 0L,
              label = { Text(if (state.isBn) "বর্তমান পিন" else "Current PIN") },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
              visualTransformation = PasswordVisualTransformation(),
              singleLine = true,
            )
          }
          OutlinedTextField(
            value = pin1,
            onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) { pin1 = it; err = null } },
            enabled = !requiresCurrent || lockoutSec <= 0L,
            label = { Text(if (state.isBn) "নতুন ৪–৬ সংখ্যার পিন" else "Enter 4-6 digit PIN") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
          )
          OutlinedTextField(
            value = pin2,
            onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) { pin2 = it; err = null } },
            enabled = !requiresCurrent || lockoutSec <= 0L,
            label = { Text(if (state.isBn) "পিন নিশ্চিত করুন" else "Confirm PIN") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
          )
          if (requiresCurrent && lockoutSec > 0L) {
            Text(
              if (state.isBn) "অনেকবার ভুল চেষ্টা। $lockoutSec সেকেন্ড পরে আবার চেষ্টা করুন।"
              else "Too many failed attempts. Try again in ${lockoutSec}s.",
              color = FinanceTheme.colors.expense,
              style = MaterialTheme.typography.labelSmall,
            )
          } else if (err != null) {
            Text(err!!, color = FinanceTheme.colors.expense, style = MaterialTheme.typography.labelSmall)
          }
        }
      },
      confirmButton = {
        TextButton(
          enabled = !requiresCurrent || lockoutSec <= 0L,
          onClick = {
            if (requiresCurrent && !vm.verifyCurrentPin(currentPin)) {
              lockoutSec = vm.pinLockoutRemainingSeconds()
              err = if (lockoutSec > 0L) {
                if (state.isBn) "অনেকবার ভুল চেষ্টা। $lockoutSec সেকেন্ড অপেক্ষা করুন।"
                else "Too many attempts. Wait ${lockoutSec}s."
              } else {
                strings.wrongPin
              }
              return@TextButton
            }
            if (pin1.length < 4) err = if (state.isBn) "পিন কমপক্ষে ৪ সংখ্যার হতে হবে।" else "PIN must be at least 4 digits."
            else if (pin1 != pin2) err = if (state.isBn) "পিন দুটি মেলেনি।" else "PINs do not match."
            else { vm.setPin(pin1); showSetPin = false }
          },
        ) { Text(strings.save) }
      },
      dismissButton = { TextButton(onClick = { showSetPin = false }) { Text(strings.cancel) } },
    )
  }

  if (showDisablePinConfirm) {
    var currentPin by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var lockoutSec by remember { mutableLongStateOf(vm.pinLockoutRemainingSeconds()) }
    LaunchedEffect(showDisablePinConfirm, lockoutSec) {
      while (lockoutSec > 0L) {
        kotlinx.coroutines.delay(1000L)
        lockoutSec = vm.pinLockoutRemainingSeconds()
      }
    }
    AlertDialog(
      onDismissRequest = { showDisablePinConfirm = false },
      title = { Text(strings.disablePin) },
      text = {
        Column(
          modifier = Modifier.verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            if (state.isBn) "পিন লক বন্ধ করতে আপনার বর্তমান পিন লিখুন।" else "Enter your current PIN to disable app lock.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          OutlinedTextField(
            value = currentPin,
            onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) { currentPin = it; err = null } },
            enabled = lockoutSec <= 0L,
            label = { Text(if (state.isBn) "বর্তমান পিন" else "Current PIN") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
          )
          if (lockoutSec > 0L) {
            Text(
              if (state.isBn) "অনেকবার ভুল চেষ্টা। $lockoutSec সেকেন্ড পরে আবার চেষ্টা করুন।"
              else "Too many failed attempts. Try again in ${lockoutSec}s.",
              color = FinanceTheme.colors.expense,
              style = MaterialTheme.typography.labelSmall,
            )
          } else if (err != null) {
            Text(err!!, color = FinanceTheme.colors.expense, style = MaterialTheme.typography.labelSmall)
          }
        }
      },
      confirmButton = {
        TextButton(
          enabled = lockoutSec <= 0L,
          onClick = {
            if (vm.verifyCurrentPin(currentPin)) {
              vm.disablePin()
              showDisablePinConfirm = false
            } else {
              lockoutSec = vm.pinLockoutRemainingSeconds()
              err = if (lockoutSec > 0L) {
                if (state.isBn) "অনেকবার ভুল চেষ্টা। $lockoutSec সেকেন্ড অপেক্ষা করুন।"
                else "Too many attempts. Wait ${lockoutSec}s."
              } else {
                strings.wrongPin
              }
            }
          },
          colors = ButtonDefaults.textButtonColors(contentColor = FinanceTheme.colors.expense),
        ) { Text(strings.disablePin) }
      },
      dismissButton = { TextButton(onClick = { showDisablePinConfirm = false }) { Text(strings.cancel) } },
    )
  }
}

@Composable
fun DiagnosticsScreen(state: MainUiState, onBack: () -> Unit) {
  val strings = LocalStrings.current
  SubScreenScaffold(title = strings.diagnosticsTitle, onBack = onBack) { pad ->
    LazyColumn(
      modifier = Modifier.padding(pad),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      item {
        MiuiCard(modifier = Modifier.fillMaxWidth()) {
          Text(if (state.isBn) "ডাটাবেস স্ন্যাপশট" else "Database Snapshot", style = MaterialTheme.typography.titleMedium)
          Spacer(Modifier.height(6.dp))
          Text(
            if (state.isBn) {
              "স্কিমা v${ExpenseDatabase.SCHEMA_VERSION} • অ্যাকাউন্ট: ${state.accounts.size} • ক্যাটাগরি: ${state.categories.size}\n" +
                "সক্রিয় লেনদেন: ${state.transactions.size} • ট্র্যাশ: ${state.deletedTransactions.size} • লেজার: ${state.ledgerEntries.size}\n" +
                "বাজেট: ${state.budgets.size} • লক্ষ্য: ${state.goals.size} • ঋণ: ${state.debts.size}\n" +
                "পৌনঃপুনিক: ${state.recurringRules.size} • ইভেন্ট: ${state.financialEvents.size}\n" +
                "সিঙ্ক আউটবক্স: ${state.outboxCount} (ক্লাউড সিঙ্ক বন্ধ)"
            } else {
              "Schema v${ExpenseDatabase.SCHEMA_VERSION} • Accounts: ${state.accounts.size} • Categories: ${state.categories.size}\n" +
                "Active Txs: ${state.transactions.size} • Trash: ${state.deletedTransactions.size} • Ledger: ${state.ledgerEntries.size}\n" +
                "Budgets: ${state.budgets.size} • Goals: ${state.goals.size} • Debts: ${state.debts.size}\n" +
                "Recurring: ${state.recurringRules.size} • Events: ${state.financialEvents.size}\n" +
                "Sync Outbox: ${state.outboxCount} (Cloud Sync Disabled)"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      item {
        Column {
          Text(strings.auditLog, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
          Text(
            if (state.isBn) "সর্বোচ্চ ৭ দিন বা ১০০টি এন্ট্রি সংরক্ষিত থাকে" else "Keeps up to 7 days or 100 entries",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      items(state.auditLogs, key = { it.id }) { log ->
        MiuiCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("${log.action} • ${log.entityType}", style = MaterialTheme.typography.labelLarge)
            Text(DateUtils.formatShortDate(log.createdAt, state.isBn), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
          Text(log.summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      }
    }
  }
}

@Composable
fun AboutScreen(
  isBn: Boolean = false,
  onBack: () -> Unit,
) {
  val strings = LocalStrings.current
  val colors = FinanceTheme.colors
  val context = LocalContext.current
  val githubUrl = "https://github.com/tufaful/Expense-Manager"
  val privacyPolicyUrl = "https://tufaful.github.io/Expense-Manager/privacy-policy.html"
  val receiptItemBn = Icons.Rounded.PhotoLibrary to ("একাধিক রিসিপ্ট ছবি, ভয়েস এন্ট্রি ও ক্যালকুলেটর" to "ক্যামেরা বা গ্যালারি থেকে একাধিক রিসিপ্ট সংযুক্ত, মুছে ফেলা ও জুম করে দেখা, সাথে বাংলা ও ইংরেজি ভয়েস ইনপুট এবং ক্যালকুলেটর।")
  val receiptItemEn = Icons.Rounded.PhotoLibrary to ("Receipt Photos, Voice Entry & Calculator" to "Attach multiple receipt photos, remove or zoom full screen, plus bilingual English & Bengali voice parsing and inline arithmetic keypad.")
  val capabilities = if (isBn) {
    listOf(
      Icons.Rounded.AccountBalanceWallet to ("নিখুঁত ডাবল-এন্ট্রি লেজার ও পর্যায়ক্রমিক স্থিতি" to "ইন্টিজার মাইনর-ইউনিট হিসাব, প্রতিটি লেনদেনের সাথে ফিল্টার-সচেতন চলমান স্থিতি, রিফান্ড ও রিভার্সাল ট্র্যাকিং।"),
      Icons.Rounded.PieChart to ("স্মার্ট রিপোর্ট, ড্রিল-ডাউন ও সম্পূর্ণ এক্সপোর্ট" to "৩-ধাপের ফিল্টার, ক্লিকেবল সামারি ও গ্রুপ বিশ্লেষণ এবং ২৬ কলামের CSV, Excel (.xlsx) ও PDF/প্রিন্ট রিপোর্ট।"),
      Icons.Rounded.AccountTree to ("২-স্তরের ক্যাটাগরি, স্প্লিট ও লুকআপ ম্যানেজার" to "একই লেনদেনে একাধিক খাতে স্প্লিট, প্রাপক/দাতা, পেমেন্ট মাধ্যম, স্ট্যাটাস ও বহু-মুদ্রা বিনিময় হার।"),
      Icons.Rounded.EventNote to ("বাজেট, সঞ্চয়, ঋণ, পৌনঃপুনিক ও ক্যালেন্ডার" to "রোলওভার বাজেট, লক্ষ্যভিত্তিক সঞ্চয়, কিস্তি ও ঋণের সুদ-আসল হিসাব এবং অফলাইন রিমাইন্ডার।"),
      receiptItemBn,
      Icons.Rounded.VerifiedUser to ("এনক্রিপ্টেড ব্যাকআপ ও সর্বোচ্চ গোপনীয়তা" to "পিন লক (লকআউটসহ), বায়োমেট্রিক আনলক, স্ক্রিন প্রটেকশন এবং AES-256-GCM পাসওয়ার্ড ব্যাকআপ (.emzip)।"),
    )
  } else {
    listOf(
      Icons.Rounded.AccountBalanceWallet to ("Double-Entry Ledger & Progressive Balances" to "Exact Long minor-unit accounting with filter-aware chronological running balances, refunds, and compensating reversals."),
      Icons.Rounded.PieChart to ("Interactive Reports & Full-Field Exports" to "3-step filter tabs, clickable Summary & Group drill-downs into transactions, and complete 26-column CSV, Excel (.xlsx) & PDF/Print exports."),
      Icons.Rounded.AccountTree to ("2-Level Categories, Splits & Lookup Manager" to "Split transactions across categories, custom payees/payers, payment methods, statuses, and multi-currency FX history."),
      Icons.Rounded.EventNote to ("Budgets, Goals, Debts, Recurring & Calendar" to "Multi-category rollover budgets, savings goals, installment debt tracking, recurring rules, and offline reminders."),
      receiptItemEn,
      Icons.Rounded.VerifiedUser to ("Zero-Cloud Privacy & Encrypted Backups" to "Zero INTERNET permission, PBKDF2 PIN with brute-force lockout, Biometric unlock, FLAG_SECURE, and AES-256-GCM backups (.emzip)."),
    )
  }

  SubScreenScaffold(title = strings.aboutTitle, onBack = onBack) { pad ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(pad)
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      MiuiCard(modifier = Modifier.fillMaxWidth()) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          com.example.ui.components.IosSquircleIcon(
            icon = Icons.Rounded.AccountBalanceWallet,
            backgroundColor = MaterialTheme.colorScheme.primary,
            boxSize = 48.dp,
            iconSize = 26.dp,
            cornerRadius = 12.dp,
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = strings.appName,
              style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            )
            Text(
              text = if (isBn) "১০০% অফলাইন ব্যক্তিগত হিসাব ব্যবস্থাপক" else "100% Offline Personal Finance Manager",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        Spacer(Modifier.height(10.dp))
        Text(
          text = if (isBn) {
            "দৈনন্দিন আয়-ব্যয়, বাজেট ও হিসাবরক্ষণের জন্য তৈরি একটি ব্যক্তিগত অফলাইন অ্যান্ড্রয়েড অ্যাপ। কোনো বিজ্ঞাপন, ট্র্যাকার বা ক্লাউড অ্যাকাউন্ট ছাড়াই সব তথ্য আপনার ফোনেই সংরক্ষিত থাকে।"
          } else {
            "A personal offline Android app for tracking income, expenses, and budgets. All records stay on your device with no ads, trackers, or cloud accounts."
          },
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      com.example.ui.components.IosGroupedSection(
        header = if (isBn) "মূল বৈশিষ্ট্যসমূহ" else "Core Capabilities",
      ) {
        capabilities.forEachIndexed { idx, (icon, pair) ->
          val (heading, desc) = pair
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            com.example.ui.components.IosSquircleIcon(
              icon = icon,
              backgroundColor = MaterialTheme.colorScheme.surfaceContainerHigh,
              iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
              boxSize = 36.dp,
              iconSize = 19.dp,
              cornerRadius = 18.dp,
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(
                text = heading,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
              )
              Text(
                text = desc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          if (idx < capabilities.lastIndex) {
            com.example.ui.components.IosHairlineDivider(insetStart = 58.dp)
          }
        }
      }

      com.example.ui.components.IosGroupedSection(
        header = if (isBn) "গোপনীয়তা ও প্রযুক্তি" else "Privacy & Architecture",
      ) {
        val techFacts = if (isBn) {
          listOf(
            "নেটওয়ার্ক অনুমতি" to "শূন্য (Zero INTERNET Permission)",
            "ডাটাবেস ইঞ্জিন" to "স্থানীয় Room SQLite + অ্যাটমিক লেজার",
            "ব্যাকআপ ফরম্যাট" to "AES-256-GCM এনক্রিপ্টেড (.emzip / .embackup)",
            "থিম ও ভাষা" to "Material 3 লাইট ও ডার্ক • বাংলা / English",
          )
        } else {
          listOf(
            "Network Access" to "Zero INTERNET Permission",
            "Storage Engine" to "Local Room SQLite + Atomic Ledger",
            "Backup Security" to "AES-256-GCM Encrypted (.emzip / .embackup)",
            "Appearance & Locale" to "Material 3 Light & Dark • EN / বাংলা",
          )
        }
        techFacts.forEachIndexed { idx, (label, value) ->
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 14.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              label,
              modifier = Modifier.weight(0.42f),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(12.dp))
            Text(
              value,
              modifier = Modifier.weight(0.58f),
              textAlign = TextAlign.End,
              style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            )
          }
          if (idx < techFacts.lastIndex) {
            com.example.ui.components.IosHairlineDivider(insetStart = 14.dp)
          }
        }
      }

      com.example.ui.components.IosGroupedSection(
        header = if (isBn) "সোর্স কোড ও নির্মাতা" else "Source Code & Developer",
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clickable {
              val intent = Intent(Intent.ACTION_VIEW, Uri.parse(githubUrl))
              runCatching { context.startActivity(intent) }.onFailure {
                Toast.makeText(
                  context,
                  if (isBn) "ব্রাউজার খোলা যায়নি" else "No browser found to open link",
                  Toast.LENGTH_SHORT,
                ).show()
              }
            }
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("about_github_credit_row"),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Box(
            modifier = Modifier
              .size(38.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(Color(0xFF24292F)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              painter = painterResource(id = R.drawable.ic_github),
              contentDescription = "GitHub",
              tint = Color.White,
              modifier = Modifier.size(22.dp),
            )
          }
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = "tufaful",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            )
            Text(
              text = "github.com/tufaful/Expense-Manager",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.primary,
            )
          }
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
            contentDescription = if (isBn) "গিটহাবে খুলুন" else "Open on GitHub",
            tint = colors.chevronTint,
            modifier = Modifier.size(18.dp),
          )
        }
        com.example.ui.components.IosHairlineDivider(insetStart = 64.dp)
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clickable {
              val intent = Intent(Intent.ACTION_VIEW, Uri.parse(privacyPolicyUrl))
              runCatching { context.startActivity(intent) }.onFailure {
                Toast.makeText(
                  context,
                  if (isBn) "ব্রাউজার খোলা যায়নি" else "No browser found to open link",
                  Toast.LENGTH_SHORT,
                ).show()
              }
            }
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("about_privacy_policy_row"),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          com.example.ui.components.IosSquircleIcon(
            icon = Icons.Rounded.VerifiedUser,
            backgroundColor = MaterialTheme.colorScheme.primaryContainer,
            iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
            boxSize = 38.dp,
            iconSize = 20.dp,
            cornerRadius = 10.dp,
          )
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = if (isBn) "গোপনীয়তা নীতি (Privacy Policy)" else "Privacy Policy",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            )
            Text(
              text = if (isBn) "১০০% অফলাইন • কোনো তথ্য সংগ্রহ করা হয় না" else "100% offline • No data collected or shared",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.primary,
            )
          }
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
            contentDescription = if (isBn) "গোপনীয়তা নীতি খুলুন" else "Open Privacy Policy",
            tint = colors.chevronTint,
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }
  }
}

private fun localizedBackupScope(scope: BackupScope, isBn: Boolean): String = if (!isBn) {
  scope.label
} else {
  when (scope) {
    BackupScope.FULL -> "সম্পূর্ণ + রিসিপ্ট"
    BackupScope.DATABASE_ONLY -> "শুধু ডাটাবেস"
    BackupScope.SETTINGS_ONLY -> "শুধু সেটিংস"
    BackupScope.CATEGORIES_ONLY -> "শুধু ক্যাটাগরি"
  }
}

private fun localizedBackupAction(action: String, isBn: Boolean): String = if (!isBn) {
  action
} else {
  when (action.uppercase()) {
    "BACKUP", "EXPORT" -> "ব্যাকআপ"
    "RESTORE", "IMPORT" -> "রিস্টোর"
    else -> action
  }
}

private fun localizedBackupStatus(status: String, isBn: Boolean): String = if (!isBn) {
  status
} else {
  when (status.uppercase()) {
    "SUCCESS", "OK", "COMPLETED" -> "সফল"
    "FAILED", "ERROR" -> "ব্যর্থ"
    "PARTIAL" -> "আংশিক"
    else -> status
  }
}

