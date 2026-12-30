package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.localization.LocalStrings
import com.example.domain.model.AppLanguage
import com.example.domain.model.ThemeMode
import com.example.ui.components.IosGroupedSection
import com.example.ui.components.IosLargeTitleHeader
import com.example.ui.components.IosNavigationRow
import com.example.ui.state.MainUiState
import com.example.ui.state.MainViewModel

enum class SecondaryScreen {
  ACCOUNTS,
  CATEGORIES,
  EXPENSE_CATEGORIES,
  INCOME_CATEGORIES,
  CURRENCIES,
  BACKUP,
  SECURITY,
  PAYEES,
  PAYERS,
  PAYMENT_METHODS,
  STATUSES,
  TAGS,
  DIAGNOSTICS,
  ABOUT,
}

@Composable
fun MoreHubScreen(
  state: MainUiState,
  vm: MainViewModel,
  onNavigate: (SecondaryScreen) -> Unit,
) {
  val strings = LocalStrings.current
  var showDisplayDialog by remember { mutableStateOf(false) }
  var showLanguageDialog by remember { mutableStateOf(false) }

  val payeeCount = state.lookupItems.count { it.type == "PAYEE" && it.isActive }
  val payerCount = state.lookupItems.count { it.type == "PAYER" && it.isActive }
  val pmCount = state.lookupItems.count { it.type == "PAYMENT_METHOD" && it.isActive }
  val statusCount = state.lookupItems.count { it.type == "STATUS" && it.isActive }
  val expCatCount = state.categories.count { it.type == "EXPENSE" && it.isActive }
  val incCatCount = state.categories.count { it.type == "INCOME" && it.isActive }

  LazyColumn(
    modifier = Modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background),
    contentPadding = PaddingValues(top = 4.dp, bottom = 96.dp),
    verticalArrangement = Arrangement.spacedBy(18.dp),
  ) {
    item {
      IosLargeTitleHeader(title = strings.navMore)
    }

    // Group 1: Security & Backup
    item {
      IosGroupedSection(
        header = if (state.isBn) "নিরাপত্তা ও ব্যাকআপ" else "Security & Backup",
        modifier = Modifier.padding(horizontal = 16.dp),
      ) {
        IosNavigationRow(
          icon = Icons.Rounded.Lock,
          iconBgColor = MaterialTheme.colorScheme.surfaceContainerHigh,
          title = strings.securityTitle,
          trailing = if (state.settings.pinEnabled) {
            if (state.isBn) "চালু" else "On"
          } else {
            if (state.isBn) "বন্ধ" else "Off"
          },
          modifier = Modifier.testTag("menu_security"),
          onClick = { onNavigate(SecondaryScreen.SECURITY) },
        )
        IosNavigationRow(
          icon = Icons.Rounded.Backup,
          iconBgColor = MaterialTheme.colorScheme.surfaceContainerHigh,
          title = strings.backupRestoreTitle,
          trailing = if (state.isBn) "এনক্রিপ্টেড" else "Encrypted",
          showDivider = false,
          modifier = Modifier.testTag("menu_backup"),
          onClick = { onNavigate(SecondaryScreen.BACKUP) },
        )
      }
    }

    // Group 2: General & Finance
    item {
      val currentThemeLabel = runCatching { ThemeMode.valueOf(state.settings.themeMode) }
        .getOrDefault(ThemeMode.SYSTEM)
        .label(state.isBn)
      IosGroupedSection(
        header = if (state.isBn) "সাধারণ ও অ্যাকাউন্ট" else "General & Finance",
        modifier = Modifier.padding(horizontal = 16.dp),
      ) {
        IosNavigationRow(
          icon = Icons.Rounded.AccountBalanceWallet,
          iconBgColor = MaterialTheme.colorScheme.surfaceContainerHigh,
          title = strings.accounts,
          trailing = "${state.accounts.count { it.isActive }}",
          modifier = Modifier.testTag("menu_accounts"),
          onClick = { onNavigate(SecondaryScreen.ACCOUNTS) },
        )
        IosNavigationRow(
          icon = Icons.Rounded.DarkMode,
          iconBgColor = MaterialTheme.colorScheme.surfaceContainerHigh,
          title = if (state.isBn) "ডিসপ্লে ও থিম" else "Display & Theme",
          trailing = currentThemeLabel,
          onClick = { showDisplayDialog = true },
        )
        IosNavigationRow(
          icon = Icons.Rounded.CurrencyExchange,
          iconBgColor = MaterialTheme.colorScheme.surfaceContainerHigh,
          title = strings.currenciesTitle,
          trailing = "${state.baseCurrency.code} (${state.baseCurrency.symbol})",
          modifier = Modifier.testTag("menu_currencies"),
          onClick = { onNavigate(SecondaryScreen.CURRENCIES) },
        )
        IosNavigationRow(
          icon = Icons.Rounded.Translate,
          iconBgColor = MaterialTheme.colorScheme.surfaceContainerHigh,
          title = strings.languageTitle,
          trailing = if (state.isBn) "বাংলা" else "English",
          showDivider = false,
          modifier = Modifier.testTag("menu_language"),
          onClick = { showLanguageDialog = true },
        )
      }
    }

    // Group 3: Categories & Lists
    item {
      IosGroupedSection(
        header = if (state.isBn) "ক্যাটাগরি ও তালিকা" else "Categories & Lists",
        modifier = Modifier.padding(horizontal = 16.dp),
      ) {
        IosNavigationRow(
          icon = Icons.Rounded.ShoppingBag,
          iconBgColor = MaterialTheme.colorScheme.errorContainer,
          iconTint = MaterialTheme.colorScheme.onErrorContainer,
          useTonalIcon = true,
          title = strings.expenseCategoriesTitle,
          trailing = "$expCatCount",
          modifier = Modifier.testTag("menu_categories"),
          onClick = { onNavigate(SecondaryScreen.EXPENSE_CATEGORIES) },
        )
        IosNavigationRow(
          icon = Icons.Rounded.Payments,
          iconBgColor = MaterialTheme.colorScheme.primaryContainer,
          iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
          useTonalIcon = true,
          title = strings.incomeCategoriesTitle,
          trailing = "$incCatCount",
          onClick = { onNavigate(SecondaryScreen.INCOME_CATEGORIES) },
        )
        IosNavigationRow(
          icon = Icons.Rounded.PersonOutline,
          iconBgColor = MaterialTheme.colorScheme.surfaceContainerHigh,
          title = strings.payee,
          trailing = "$payeeCount",
          modifier = Modifier.testTag("menu_payees"),
          onClick = { onNavigate(SecondaryScreen.PAYEES) },
        )
        IosNavigationRow(
          icon = Icons.Rounded.Groups,
          iconBgColor = MaterialTheme.colorScheme.surfaceContainerHigh,
          title = strings.payer,
          trailing = "$payerCount",
          modifier = Modifier.testTag("menu_payers"),
          onClick = { onNavigate(SecondaryScreen.PAYERS) },
        )
        IosNavigationRow(
          icon = Icons.Rounded.CreditCard,
          iconBgColor = MaterialTheme.colorScheme.surfaceContainerHigh,
          title = strings.paymentMethodsTitle,
          trailing = "$pmCount",
          modifier = Modifier.testTag("menu_payment_methods"),
          onClick = { onNavigate(SecondaryScreen.PAYMENT_METHODS) },
        )
        IosNavigationRow(
          icon = Icons.Rounded.CheckCircleOutline,
          iconBgColor = MaterialTheme.colorScheme.surfaceContainerHigh,
          title = strings.statusesTitle,
          trailing = "$statusCount",
          modifier = Modifier.testTag("menu_statuses"),
          onClick = { onNavigate(SecondaryScreen.STATUSES) },
        )
        IosNavigationRow(
          icon = Icons.Rounded.Tag,
          iconBgColor = MaterialTheme.colorScheme.surfaceContainerHigh,
          title = strings.tagsTitle,
          trailing = "${state.tags.size}",
          showDivider = false,
          modifier = Modifier.testTag("menu_tags"),
          onClick = { onNavigate(SecondaryScreen.TAGS) },
        )
      }
    }

    // Group 4: Diagnostics & About
    item {
      IosGroupedSection(
        header = if (state.isBn) "সিস্টেম ও তথ্য" else "Diagnostics & Info",
        modifier = Modifier.padding(horizontal = 16.dp),
      ) {
        IosNavigationRow(
          icon = Icons.Rounded.Analytics,
          iconBgColor = MaterialTheme.colorScheme.surfaceContainerHigh,
          title = strings.diagnosticsTitle,
          trailing = "${state.auditLogs.size}",
          onClick = { onNavigate(SecondaryScreen.DIAGNOSTICS) },
        )
        IosNavigationRow(
          icon = Icons.Rounded.Info,
          iconBgColor = MaterialTheme.colorScheme.surfaceContainerHigh,
          title = strings.aboutTitle,
          trailing = "",
          showDivider = false,
          onClick = { onNavigate(SecondaryScreen.ABOUT) },
        )
      }
    }
  }

  if (showDisplayDialog) {
    AlertDialog(
      onDismissRequest = { showDisplayDialog = false },
      title = { Text(strings.themeTitle) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          ThemeMode.entries.forEach { tm ->
            FilterChip(
              selected = state.settings.themeMode == tm.name,
              onClick = { vm.setThemeMode(tm.name) },
              label = { Text(tm.label(state.isBn)) },
              modifier = Modifier.fillMaxWidth(),
            )
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(strings.bengaliDigits)
            Switch(checked = state.useBnDigits, onCheckedChange = { vm.setBengaliDigits(it) })
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showDisplayDialog = false }) { Text(strings.close) }
      },
    )
  }

  if (showLanguageDialog) {
    AlertDialog(
      onDismissRequest = { showLanguageDialog = false },
      title = { Text(strings.languageTitle) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          AppLanguage.entries.forEach { lang ->
            FilterChip(
              selected = state.settings.language == lang.code,
              onClick = {
                vm.setLanguage(lang.code)
                showLanguageDialog = false
              },
              label = { Text(lang.displayName) },
              modifier = Modifier.fillMaxWidth().testTag("lang_chip_${lang.code}"),
            )
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showLanguageDialog = false }) { Text(strings.close) }
      },
    )
  }
}
