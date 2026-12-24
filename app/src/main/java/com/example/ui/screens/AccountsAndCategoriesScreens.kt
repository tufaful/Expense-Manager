package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.core.localization.LocalStrings
import com.example.data.local.AccountEntity
import com.example.data.local.CategoryEntity
import com.example.domain.model.AccountType
import com.example.domain.util.MoneyMath
import com.example.ui.components.*
import com.example.ui.state.MainUiState
import com.example.ui.state.MainViewModel
import com.example.ui.theme.FinanceTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubScreenScaffold(title: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}, content: @Composable (PaddingValues) -> Unit) {
  BackHandler(onBack = onBack)
  Scaffold(
    topBar = {
      Column(modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
        TopAppBar(
          title = { Text(title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)) },
          navigationIcon = {
            IconButton(onClick = onBack, modifier = Modifier.testTag("subscreen_back")) {
              Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.primary)
            }
          },
          actions = actions,
          colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
            actionIconContentColor = MaterialTheme.colorScheme.primary,
          ),
        )
        IosHairlineDivider()
      }
    },
    containerColor = MaterialTheme.colorScheme.background,
    content = content,
  )
}

@Composable
fun AccountsScreen(state: MainUiState, vm: MainViewModel, onBack: () -> Unit) {
  val strings = LocalStrings.current
  var showAdd by remember { mutableStateOf(false) }
  var editing by remember { mutableStateOf<AccountEntity?>(null) }
  var reconciling by remember { mutableStateOf<AccountEntity?>(null) }
  var historyAccount by remember { mutableStateOf<AccountEntity?>(null) }

  SubScreenScaffold(
    title = strings.accounts,
    onBack = onBack,
    actions = {
      IconButton(onClick = { editing = null; showAdd = true }, modifier = Modifier.testTag("add_account_button")) {
        Icon(Icons.Rounded.Add, contentDescription = strings.add)
      }
    },
  ) { pad ->
    if (state.accounts.isEmpty()) {
      EmptyStateView(
        icon = Icons.Rounded.AccountBalanceWallet,
        title = strings.noDataTitle,
        subtitle = strings.createAccountFirst,
        actionLabel = strings.add,
        onAction = { showAdd = true },
        modifier = Modifier.padding(pad),
      )
    } else {
      val activeAccounts = remember(state.accounts) { state.accounts.filter { it.isActive } }
      val archivedAccounts = remember(state.accounts) { state.accounts.filter { !it.isActive } }
      val activeById = remember(activeAccounts) { activeAccounts.associateBy { it.id } }
      val canReorder = activeAccounts.size > 1
      val listState = rememberLazyListState()
      val haptic = LocalHapticFeedback.current
      val itemSpacingPx = with(LocalDensity.current) { 10.dp.toPx() }
      val itemHeightsPx = remember { mutableStateMapOf<String, Int>() }
      var localActiveIds by remember { mutableStateOf(activeAccounts.map { it.id }) }
      var draggingId by remember { mutableStateOf<String?>(null) }
      var dragOffsetY by remember { mutableFloatStateOf(0f) }

      LaunchedEffect(activeAccounts, draggingId) {
        if (draggingId == null) {
          localActiveIds = activeAccounts.map { it.id }
        }
      }

      val latestLocalIds by rememberUpdatedState(localActiveIds)
      val latestOriginalIds by rememberUpdatedState(activeAccounts.map { it.id })
      val latestCanReorder by rememberUpdatedState(canReorder)

      LazyColumn(
        state = listState,
        modifier = Modifier.padding(pad),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        if (canReorder) {
          item(key = "accounts_reorder_hint") {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.DragIndicator,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = if (state.isBn) "চেপে ধরে উপরে-নিচে টেনে সিরিয়াল সাজান" else "Hold and drag accounts to reorder",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }

        items(localActiveIds, key = { it }) { accId ->
          val acc = activeById[accId] ?: return@items
          val isDragging = draggingId == acc.id
          val isDefault = acc.id == state.settings.defaultAccountId
          val cur = state.currencyMap[acc.currencyId] ?: state.baseCurrency
          val bal = state.accountBalances[acc.id] ?: acc.openingBalanceMinor
          val typeLabel = runCatching { AccountType.valueOf(acc.accountType).label(state.isBn) }.getOrDefault(acc.accountType)

          val itemModifier = Modifier
            .fillMaxWidth()
            .then(if (isDragging) Modifier else Modifier.animateItem())
            .zIndex(if (isDragging) 1f else 0f)
            .onSizeChanged { size -> itemHeightsPx[acc.id] = size.height }
            .graphicsLayer {
              translationY = if (isDragging) dragOffsetY else 0f
              scaleX = if (isDragging) 1.02f else 1f
              scaleY = if (isDragging) 1.02f else 1f
              shadowElevation = if (isDragging) 12.dp.toPx() else 0f
            }
            .pointerInput(acc.id) {
              detectDragGesturesAfterLongPress(
                onDragStart = {
                  if (!latestCanReorder) return@detectDragGesturesAfterLongPress
                  haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                  draggingId = acc.id
                  dragOffsetY = 0f
                },
                onDrag = { change, dragAmount ->
                  if (draggingId != acc.id) return@detectDragGesturesAfterLongPress
                  change.consume()
                  dragOffsetY += dragAmount.y

                  val mutableIds = latestLocalIds.toMutableList()
                  var currentIndex = mutableIds.indexOf(acc.id)
                  if (currentIndex == -1) return@detectDragGesturesAfterLongPress
                  val currentHeight = itemHeightsPx[acc.id] ?: 0
                  if (currentHeight <= 0) return@detectDragGesturesAfterLongPress

                  var swapped = false
                  while (dragOffsetY > 0f && currentIndex < mutableIds.lastIndex) {
                    val nextId = mutableIds[currentIndex + 1]
                    val nextHeight = itemHeightsPx[nextId] ?: currentHeight
                    val threshold = (nextHeight + itemSpacingPx) / 2f
                    if (dragOffsetY >= threshold) {
                      mutableIds[currentIndex] = nextId
                      mutableIds[currentIndex + 1] = acc.id
                      dragOffsetY -= nextHeight + itemSpacingPx
                      currentIndex += 1
                      swapped = true
                    } else {
                      break
                    }
                  }
                  while (dragOffsetY < 0f && currentIndex > 0) {
                    val prevId = mutableIds[currentIndex - 1]
                    val prevHeight = itemHeightsPx[prevId] ?: currentHeight
                    val threshold = (prevHeight + itemSpacingPx) / 2f
                    if (dragOffsetY <= -threshold) {
                      mutableIds[currentIndex] = prevId
                      mutableIds[currentIndex - 1] = acc.id
                      dragOffsetY += prevHeight + itemSpacingPx
                      currentIndex -= 1
                      swapped = true
                    } else {
                      break
                    }
                  }
                  if (swapped) {
                    localActiveIds = mutableIds
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  }
                },
                onDragEnd = {
                  if (draggingId != acc.id) return@detectDragGesturesAfterLongPress
                  val finalIds = latestLocalIds
                  val originalIds = latestOriginalIds
                  draggingId = null
                  dragOffsetY = 0f
                  if (finalIds != originalIds) {
                    vm.reorderAccounts(finalIds)
                  }
                },
                onDragCancel = {
                  if (draggingId == acc.id) {
                    localActiveIds = latestOriginalIds
                    draggingId = null
                    dragOffsetY = 0f
                  }
                },
              )
            }
            .then(
              if (isDragging) {
                Modifier.border(
                  width = 1.5.dp,
                  color = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                  shape = RoundedCornerShape(20.dp),
                )
              } else {
                Modifier
              }
            )

          MiuiCard(
            modifier = itemModifier.testTag("account_card_${acc.id}"),
            containerColor = if (isDragging) {
              MaterialTheme.colorScheme.surfaceContainerHigh
            } else {
              MaterialTheme.colorScheme.surface
            },
            onClick = { if (draggingId == null) historyAccount = acc },
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
              if (canReorder) {
                Icon(
                  imageVector = Icons.Rounded.DragIndicator,
                  contentDescription = if (state.isBn) "সিরিয়াল বদলাতে চেপে ধরে টানুন" else "Hold and drag to reorder",
                  tint = if (isDragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                  modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(6.dp))
              }
              Box(
                modifier = Modifier
                  .size(44.dp)
                  .clip(RoundedCornerShape(14.dp))
                  .background(Color(acc.colorHex).copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
              ) {
                Icon(accountIcon(acc.accountType), contentDescription = null, tint = Color(acc.colorHex))
              }
              Spacer(Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(acc.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("$typeLabel • ${cur.code}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
              }
              Text(
                formatMoney(bal, cur, masked = state.settings.hideBalances, useBnDigits = state.useBnDigits),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              )
            }
            Spacer(Modifier.height(4.dp))
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
              modifier = Modifier.fillMaxWidth(),
            ) {
              FilterChip(
                selected = isDefault,
                onClick = { vm.setDefaultAccount(if (isDefault) null else acc.id) },
                label = {
                  Text(
                    text = if (isDefault) {
                      if (state.isBn) "ডিফল্ট" else "Default"
                    } else {
                      if (state.isBn) "ডিফল্ট করুন" else "Set default"
                    },
                    maxLines = 1,
                  )
                },
                leadingIcon = {
                  Icon(
                    imageVector = if (isDefault) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                  selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                  selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
                modifier = Modifier.testTag("account_default_${acc.id}"),
              )
            }
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
              FilledTonalButton(onClick = { reconciling = acc }, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                Text(strings.reconcileBalance, maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
              OutlinedButton(onClick = { editing = acc; showAdd = true }, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                Text(strings.edit, maxLines = 1)
              }
              IconButton(onClick = { vm.archiveOrDeleteAccount(acc.id) }, modifier = Modifier.testTag("account_archive_${acc.id}")) {
                Icon(Icons.Rounded.Archive, contentDescription = strings.archived)
              }
            }
          }
        }

        if (archivedAccounts.isNotEmpty()) {
          item(key = "accounts_archived_header") {
            Text(
              text = strings.archived,
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(top = 8.dp, start = 4.dp),
            )
          }
          items(archivedAccounts, key = { it.id }) { acc ->
            val cur = state.currencyMap[acc.currencyId] ?: state.baseCurrency
            val bal = state.accountBalances[acc.id] ?: acc.openingBalanceMinor
            val typeLabel = runCatching { AccountType.valueOf(acc.accountType).label(state.isBn) }.getOrDefault(acc.accountType)
            MiuiCard(modifier = Modifier.fillMaxWidth().testTag("account_card_${acc.id}"), onClick = { historyAccount = acc }) {
              Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Box(
                  modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(acc.colorHex).copy(alpha = 0.12f)),
                  contentAlignment = Alignment.Center,
                ) {
                  Icon(accountIcon(acc.accountType), contentDescription = null, tint = Color(acc.colorHex).copy(alpha = 0.7f))
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text("${acc.name} (${strings.archived})", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                  Text("$typeLabel • ${cur.code}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                  formatMoney(bal, cur, masked = state.settings.hideBalances, useBnDigits = state.useBnDigits),
                  style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Spacer(Modifier.height(10.dp))
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FilledTonalButton(onClick = { reconciling = acc }, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                  Text(strings.reconcileBalance, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(onClick = { editing = acc; showAdd = true }, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                  Text(strings.edit, maxLines = 1)
                }
                IconButton(onClick = { vm.restoreAccount(acc.id) }, modifier = Modifier.testTag("account_restore_${acc.id}")) {
                  Icon(Icons.Rounded.Unarchive, contentDescription = strings.restoreItem, tint = FinanceTheme.colors.income)
                }
              }
            }
          }
        }
      }
    }
  }

  if (showAdd) {
    val existing = editing
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var accType by remember { mutableStateOf(runCatching { AccountType.valueOf(existing?.accountType ?: "CASH") }.getOrDefault(AccountType.CASH)) }
    var curId by remember { mutableStateOf(existing?.currencyId ?: state.baseCurrency.id) }
    var openingText by remember { mutableStateOf(existing?.let { MoneyMath.minorToEditableString(it.openingBalanceMinor, state.currencyMap[it.currencyId]?.decimalPlaces ?: 2) } ?: "") }
    val cur = state.currencyMap[curId] ?: state.baseCurrency

    AlertDialog(
      onDismissRequest = { showAdd = false; editing = null },
      title = { Text(if (existing != null) strings.edit else strings.add) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(strings.accountName) }, singleLine = true)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(AccountType.entries) { t ->
              FilterChip(selected = accType == t, onClick = { accType = t }, label = { Text(t.label(state.isBn)) })
            }
          }
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(state.currencies) { c ->
              FilterChip(selected = curId == c.id, onClick = { curId = c.id }, label = { Text("${c.symbol} ${c.code}") })
            }
          }
          OutlinedTextField(
            value = openingText,
            onValueChange = { openingText = it },
            label = { Text("${strings.openingBalance} (${cur.symbol})") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
          )
        }
      },
      confirmButton = {
        TextButton(onClick = {
          if (name.isNotBlank()) {
            val openMinor = MoneyMath.parseToMinorUnits(openingText, cur.decimalPlaces) ?: 0L
            val color = when (accType) {
              AccountType.CASH -> 0xFF059669
              AccountType.BANK -> 0xFF2563EB
              AccountType.MFS -> 0xFFEC4899
              AccountType.SAVINGS -> 0xFF0D9488
              AccountType.CREDIT_CARD -> 0xFF8B5CF6
              AccountType.CUSTOM -> 0xFF64748B
            }
            vm.saveAccount(
              (existing ?: AccountEntity(name = "", accountType = accType.name, currencyId = curId)).copy(
                name = name.trim(),
                accountType = accType.name,
                currencyId = curId,
                openingBalanceMinor = openMinor,
                colorHex = color,
              )
            )
            showAdd = false
            editing = null
          }
        }) { Text(strings.save) }
      },
      dismissButton = { TextButton(onClick = { showAdd = false; editing = null }) { Text(strings.cancel) } },
    )
  }

  reconciling?.let { acc ->
    val cur = state.currencyMap[acc.currencyId] ?: state.baseCurrency
    var actualText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { reconciling = null },
      title = { Text("${strings.reconcileBalance}: ${acc.name}") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            "Current ledger balance: ${formatMoney(state.accountBalances[acc.id] ?: acc.openingBalanceMinor, cur, useBnDigits = state.useBnDigits)}",
            style = MaterialTheme.typography.bodyMedium,
          )
          OutlinedTextField(
            value = actualText,
            onValueChange = { actualText = it },
            label = { Text("${strings.actualBalance} (${cur.symbol})") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
          )
          OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text(strings.notes) }, singleLine = true)
        }
      },
      confirmButton = {
        TextButton(onClick = {
          val target = MoneyMath.parseToMinorUnits(actualText, cur.decimalPlaces) ?: return@TextButton
          vm.reconcileAccount(acc.id, target, note)
          reconciling = null
        }) { Text(strings.confirm) }
      },
      dismissButton = { TextButton(onClick = { reconciling = null }) { Text(strings.cancel) } },
    )
  }

  historyAccount?.let { acc ->
    val accTxs = state.transactions.filter { it.accountId == acc.id || it.destinationAccountId == acc.id }.take(20)
    val cur = state.currencyMap[acc.currencyId] ?: state.baseCurrency
    AlertDialog(
      onDismissRequest = { historyAccount = null },
      title = { Text("${acc.name} History") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          if (accTxs.isEmpty()) {
            Text(strings.noTransactionsYet, style = MaterialTheme.typography.bodyMedium)
          } else {
            accTxs.forEach { t ->
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(t.description.ifBlank { t.transactionType }, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                Text(formatMoney(t.amountMinor, cur, useBnDigits = state.useBnDigits), style = MaterialTheme.typography.labelSmall)
              }
            }
          }
        }
      },
      confirmButton = { TextButton(onClick = { historyAccount = null }) { Text(strings.close) } },
    )
  }
}

@Composable
fun CategoriesScreen(state: MainUiState, vm: MainViewModel, onBack: () -> Unit, initialType: String = "EXPENSE") {
  val strings = LocalStrings.current
  var selectedType by remember(initialType) { mutableStateOf(initialType) }
  var showDialog by remember { mutableStateOf(false) }
  var parentForNewSub by remember { mutableStateOf<CategoryEntity?>(null) }
  val parents = remember(state.categories, selectedType) {
    state.categories.filter { it.parentId == null && it.type == selectedType }.sortedBy { it.sortOrder }
  }

  SubScreenScaffold(
    title = strings.categoriesTitle,
    onBack = onBack,
    actions = {
      IconButton(onClick = { parentForNewSub = null; showDialog = true }, modifier = Modifier.testTag("add_category_button")) {
        Icon(Icons.Rounded.Add, contentDescription = strings.addCategory)
      }
    },
  ) { pad ->
    LazyColumn(
      modifier = Modifier.padding(pad),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      item {
        IosSegmentedControl(
          items = listOf(strings.expense, strings.income),
          selectedIndex = if (selectedType == "INCOME") 1 else 0,
          onSelect = { idx -> selectedType = if (idx == 1) "INCOME" else "EXPENSE" },
          testTagPrefix = "cat_type_seg",
        )
      }
      items(parents, key = { it.id }) { parent ->
        val subs = state.categories.filter { it.parentId == parent.id }.sortedBy { it.sortOrder }
        MiuiCard(modifier = Modifier.fillMaxWidth()) {
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Box(
              modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(parent.colorHex).copy(alpha = 0.14f)),
              contentAlignment = Alignment.Center,
            ) {
              Icon(categoryIcon(parent.iconKey), contentDescription = null, tint = Color(parent.colorHex), modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                (if (state.isBn) parent.nameBn else parent.name) + if (!parent.isActive) " (${strings.archived})" else "",
                style = MaterialTheme.typography.titleMedium,
              )
              Text("${subs.size} ${strings.subcategories}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = { parentForNewSub = parent; showDialog = true }) {
              Icon(Icons.Rounded.AddCircleOutline, contentDescription = "Add subcategory")
            }
            IconButton(onClick = { vm.archiveCategory(parent.id, !parent.isActive) }) {
              Icon(if (parent.isActive) Icons.Rounded.Archive else Icons.Rounded.Unarchive, contentDescription = strings.archived, modifier = Modifier.size(18.dp))
            }
          }
          if (subs.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(start = 52.dp)) {
              subs.forEach { sub ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                  Text(
                    "└ " + (if (state.isBn) sub.nameBn else sub.name) + if (!sub.isActive) " (${strings.archived})" else "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (sub.isActive) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  IconButton(onClick = { vm.archiveCategory(sub.id, !sub.isActive) }) {
                    Icon(
                      if (sub.isActive) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                      contentDescription = "Toggle active",
                      modifier = Modifier.size(16.dp),
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  if (showDialog) {
    var nameEn by remember { mutableStateOf("") }
    var nameBn by remember { mutableStateOf("") }
    val p = parentForNewSub
    AlertDialog(
      onDismissRequest = { showDialog = false; parentForNewSub = null },
      title = {
        Text(
          if (p != null) "${strings.subcategories}: ${if (state.isBn) p.nameBn else p.name}"
          else "${strings.addCategory} (${if (selectedType == "INCOME") strings.income else strings.expense})"
        )
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedTextField(value = nameEn, onValueChange = { nameEn = it }, label = { Text("Name (English)") }, singleLine = true)
          OutlinedTextField(value = nameBn, onValueChange = { nameBn = it }, label = { Text("নাম (বাংলা)") }, singleLine = true)
        }
      },
      confirmButton = {
        TextButton(onClick = {
          if (nameEn.isNotBlank()) {
            vm.saveCategory(
              CategoryEntity(
                parentId = p?.id,
                name = nameEn.trim(),
                nameBn = nameBn.trim().ifBlank { nameEn.trim() },
                type = p?.type ?: selectedType,
                iconKey = p?.iconKey ?: if (selectedType == "INCOME") "payments" else "category",
                colorHex = p?.colorHex ?: if (selectedType == "INCOME") 0xFF10B981 else 0xFF2563EB,
              )
            )
            showDialog = false
            parentForNewSub = null
          }
        }) { Text(strings.save) }
      },
      dismissButton = { TextButton(onClick = { showDialog = false; parentForNewSub = null }) { Text(strings.cancel) } },
    )
  }
}
