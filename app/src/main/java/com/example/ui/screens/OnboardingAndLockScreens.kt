package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.core.localization.LocalStrings
import com.example.data.local.CurrencyEntity
import com.example.domain.model.AccountType
import com.example.domain.model.AppLanguage
import com.example.domain.model.ThemeMode
import com.example.domain.util.MoneyMath
import com.example.ui.components.MiuiCard
import com.example.ui.theme.FinanceTheme

@Composable
fun OnboardingScreen(
  currencies: List<CurrencyEntity>,
  onComplete: (language: String, themeMode: String, baseCurrencyId: String, accountName: String?, accountType: String, openingMinor: Long) -> Unit,
) {
  val strings = LocalStrings.current
  var selectedLang by remember { mutableStateOf("en") }
  var selectedTheme by remember { mutableStateOf("SYSTEM") }
  var selectedCurrencyId by remember { mutableStateOf(currencies.firstOrNull()?.id ?: "curr_bdt") }
  var accountName by remember { mutableStateOf("Cash Wallet") }
  var accountNameEdited by remember { mutableStateOf(false) }
  var accountType by remember { mutableStateOf(AccountType.CASH) }
  var openingBalanceText by remember { mutableStateOf("") }
  var openingBalanceError by remember { mutableStateOf<String?>(null) }
  val isBn = selectedLang == "bn"
  LaunchedEffect(isBn) {
    if (!accountNameEdited) {
      accountName = if (isBn) "ক্যাশ ওয়ালেট" else "Cash Wallet"
    }
  }
  val selectedCurrency = currencies.firstOrNull { it.id == selectedCurrencyId } ?: currencies.firstOrNull()

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .statusBarsPadding()
      .navigationBarsPadding()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 20.dp, vertical = 16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    // Hero Header
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(22.dp))
        .background(
          Brush.linearGradient(
            listOf(FinanceTheme.colors.heroStart, FinanceTheme.colors.heroEnd)
          )
        )
        .padding(24.dp),
    ) {
      Column {
        Box(
          modifier = Modifier
            .size(52.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.18f)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(
          if (isBn) "খরচ ব্যবস্থাপক" else strings.onboardingTitle,
          style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
          color = Color.White,
        )
        Spacer(Modifier.height(6.dp))
        Text(
          if (isBn) "সঠিক লেজার হিসাব, ক্যাটাগরি, বাজেট, ঋণ এবং এনক্রিপ্টেড ব্যাকআপ—সম্পূর্ণ আপনার ডিভাইসে।" else strings.onboardingSubtitle,
          style = MaterialTheme.typography.bodyMedium,
          color = Color.White.copy(alpha = 0.9f),
        )
        Spacer(Modifier.height(12.dp))
        Surface(shape = RoundedCornerShape(50), color = Color.White.copy(alpha = 0.18f)) {
          Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.WifiOff, contentDescription = null, tint = FinanceTheme.colors.income, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
              if (isBn) "১০০% অফলাইন • লগইন প্রয়োজন নেই" else strings.offlineBadge,
              style = MaterialTheme.typography.labelMedium,
              color = Color.White,
            )
          }
        }
      }
    }

    // Language & Theme
    MiuiCard(modifier = Modifier.fillMaxWidth()) {
      Text(if (isBn) "ভাষা নির্বাচন" else strings.selectLanguage, style = MaterialTheme.typography.titleMedium)
      Spacer(Modifier.height(10.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        AppLanguage.entries.forEach { lang ->
          FilterChip(
            selected = selectedLang == lang.code,
            onClick = { selectedLang = lang.code },
            label = { Text(lang.displayName) },
            shape = RoundedCornerShape(50),
            leadingIcon = if (selectedLang == lang.code) {
              { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
            } else null,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("onboarding_lang_${lang.code}"),
          )
        }
      }
      Spacer(Modifier.height(14.dp))
      Text(if (isBn) "থিম নির্বাচন" else strings.selectTheme, style = MaterialTheme.typography.titleMedium)
      Spacer(Modifier.height(10.dp))
      com.example.ui.components.IosSegmentedControl(
        items = ThemeMode.entries.map { it.label(isBn) },
        selectedIndex = ThemeMode.entries.indexOfFirst { it.name == selectedTheme }.coerceAtLeast(0),
        onSelect = { idx -> selectedTheme = ThemeMode.entries[idx].name },
        testTagPrefix = "onboarding_theme_seg",
      )
    }

    // Base Currency
    MiuiCard(modifier = Modifier.fillMaxWidth()) {
      Text(if (isBn) "মূল মুদ্রা" else strings.baseCurrency, style = MaterialTheme.typography.titleMedium)
      Spacer(Modifier.height(10.dp))
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(currencies) { cur ->
          FilterChip(
            selected = selectedCurrencyId == cur.id,
            onClick = { selectedCurrencyId = cur.id },
            label = { Text("${cur.symbol} ${cur.code}") },
            shape = RoundedCornerShape(50),
            modifier = Modifier.heightIn(min = 48.dp).testTag("onboarding_cur_${cur.code}"),
          )
        }
      }
    }

    // Initial Account
    MiuiCard(modifier = Modifier.fillMaxWidth()) {
      Text(if (isBn) "প্রথম অ্যাকাউন্ট (ঐচ্ছিক)" else strings.createFirstAccount, style = MaterialTheme.typography.titleMedium)
      Spacer(Modifier.height(10.dp))
      OutlinedTextField(
        value = accountName,
        onValueChange = { accountName = it; accountNameEdited = true },
        label = { Text(if (isBn) "অ্যাকাউন্টের নাম" else strings.accountName) },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().testTag("onboarding_account_name"),
      )
      Spacer(Modifier.height(10.dp))
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(AccountType.entries.take(4)) { type ->
          FilterChip(
            selected = accountType == type,
            onClick = { accountType = type },
            label = { Text(type.label(isBn)) },
            shape = RoundedCornerShape(50),
            modifier = Modifier.heightIn(min = 48.dp),
          )
        }
      }
      Spacer(Modifier.height(10.dp))
      OutlinedTextField(
        value = openingBalanceText,
        onValueChange = { openingBalanceText = it; openingBalanceError = null },
        label = { Text("${if (isBn) "প্রারম্ভিক ব্যালেন্স" else strings.openingBalance} (${selectedCurrency?.symbol ?: "৳"})") },
        isError = openingBalanceError != null,
        supportingText = openingBalanceError?.let { msg -> { Text(msg) } },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().testTag("onboarding_opening_balance"),
      )
    }

    Button(
      onClick = {
        val decimals = selectedCurrency?.decimalPlaces ?: 2
        val openingMinor = if (openingBalanceText.isBlank()) {
          0L
        } else {
          MoneyMath.parseToMinorUnits(
            rawInput = openingBalanceText,
            decimalPlaces = decimals,
            decimalSeparator = selectedCurrency?.decimalSeparator ?: ".",
            thousandSeparator = selectedCurrency?.thousandSeparator ?: ",",
          ) ?: run {
            openingBalanceError = if (isBn) "সঠিক অঙ্ক লিখুন (০ বা তার বেশি)" else "Enter a valid non-negative amount."
            return@Button
          }
        }
        onComplete(
          selectedLang,
          selectedTheme,
          selectedCurrencyId,
          accountName.trim().takeIf { it.isNotEmpty() },
          accountType.name,
          openingMinor,
        )
      },
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 52.dp)
        .testTag("onboarding_start_button"),
      shape = RoundedCornerShape(14.dp),
    ) {
      Text(if (isBn) "শুরু করুন" else strings.getStarted, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
      Spacer(Modifier.width(8.dp))
      Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null)
    }
    Spacer(Modifier.height(8.dp))
  }
}

@Composable
fun PinLockScreen(
  onUnlock: (String) -> Boolean,
  lockoutRemainingSeconds: Long = 0L,
  showBiometric: Boolean = false,
  onBiometricClick: () -> Unit = {},
) {
  val strings = LocalStrings.current
  var pin by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
  var error by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
  val isLockedOut = lockoutRemainingSeconds > 0L

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .statusBarsPadding()
      .navigationBarsPadding()
      .verticalScroll(rememberScrollState())
      .padding(24.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Box(
      modifier = Modifier
        .size(68.dp)
        .clip(CircleShape)
        .background(MaterialTheme.colorScheme.primaryContainer),
      contentAlignment = Alignment.Center,
    ) {
      Icon(Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(34.dp))
    }
    Spacer(Modifier.height(18.dp))
    Text(strings.enterPin, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
    Spacer(Modifier.height(6.dp))
    Text(strings.appName, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(24.dp))

    // PIN Dots (supports 4 to 6 digits)
    val visibleSlots = maxOf(4, pin.length).coerceAtMost(6)
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
      repeat(visibleSlots) { idx ->
        val filled = idx < pin.length
        Box(
          modifier = Modifier
            .size(16.dp)
            .clip(CircleShape)
            .background(
              when {
                error || isLockedOut -> FinanceTheme.colors.expense
                filled -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
              }
            ),
        )
      }
    }

    AnimatedVisibility(visible = error || isLockedOut) {
      Text(
        if (isLockedOut) {
          if (strings.isBn) "অনেকবার ভুল চেষ্টা হয়েছে। ${lockoutRemainingSeconds} সেকেন্ড পর আবার চেষ্টা করুন।"
          else "Too many attempts. Try again in ${lockoutRemainingSeconds}s."
        } else {
          strings.wrongPin
        },
        color = FinanceTheme.colors.expense,
        style = MaterialTheme.typography.labelLarge,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = 12.dp),
      )
    }

    Spacer(Modifier.height(28.dp))

    val rows = listOf(
      listOf("1", "2", "3"),
      listOf("4", "5", "6"),
      listOf("7", "8", "9"),
      listOf("C", "0", "<"),
    )
    rows.forEach { row ->
      Row(
        modifier = Modifier.padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
      ) {
        row.forEach { key ->
          Surface(
            modifier = Modifier
              .size(72.dp)
              .clip(CircleShape)
              .clickable(enabled = !isLockedOut) {
                error = false
                when (key) {
                  "C" -> pin = ""
                  "<" -> if (pin.isNotEmpty()) pin = pin.dropLast(1)
                  else -> {
                    if (pin.length < 6) {
                      pin += key
                      if (pin.length == 6) {
                        if (onUnlock(pin)) {
                          pin = ""
                        } else {
                          error = true
                          pin = ""
                        }
                      }
                    }
                  }
                }
              },
            shape = CircleShape,
            color = FinanceTheme.colors.fillSecondary,
            tonalElevation = 0.dp,
          ) {
            Box(contentAlignment = Alignment.Center) {
              when (key) {
                "<" -> Icon(Icons.AutoMirrored.Rounded.Backspace, contentDescription = strings.delete)
                "C" -> Text("C", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium), color = MaterialTheme.colorScheme.onSurfaceVariant)
                else -> Text(key, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Normal))
              }
            }
          }
        }
      }
    }
    Spacer(Modifier.height(16.dp))
    Button(
      onClick = {
        if (pin.length >= 4 && !isLockedOut) {
          if (onUnlock(pin)) {
            pin = ""
            error = false
          } else {
            error = true
            pin = ""
          }
        }
      },
      enabled = pin.length >= 4 && !isLockedOut,
      shape = RoundedCornerShape(50),
      modifier = Modifier.heightIn(min = 48.dp).testTag("pin_unlock_button"),
    ) {
      Icon(Icons.Rounded.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(Modifier.width(8.dp))
      Text(strings.confirm)
    }
    if (showBiometric) {
      Spacer(Modifier.height(10.dp))
      FilledTonalButton(
        onClick = onBiometricClick,
        shape = RoundedCornerShape(50),
        modifier = Modifier.heightIn(min = 48.dp).testTag("pin_biometric_button"),
      ) {
        Icon(Icons.Rounded.Fingerprint, contentDescription = strings.biometricUnlock)
        Spacer(Modifier.width(8.dp))
        Text(strings.biometricUnlock)
      }
    }
  }
}
