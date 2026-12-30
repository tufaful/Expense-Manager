package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.TransactionEntity
import com.example.domain.model.ReportPeriod
import com.example.domain.model.TransactionType
import com.example.domain.service.DashboardDrillDownCalculator
import com.example.domain.service.DashboardMetricType
import com.example.domain.service.DrillDownViewMode
import com.example.domain.service.MetricBucketRow
import com.example.domain.service.MetricDrillDownSpec
import com.example.domain.util.MoneyMath
import com.example.ui.components.IosHairlineDivider
import com.example.ui.components.categoryIcon
import com.example.ui.components.formatMoney
import com.example.ui.state.MainUiState
import com.example.ui.theme.FinanceTheme

@Composable
fun MetricDrillDownScreen(
  initialSpec: MetricDrillDownSpec,
  state: MainUiState,
  onBack: () -> Unit,
  onOpenTransaction: (TransactionEntity) -> Unit,
  onQuickAdd: (type: TransactionType, accountId: String?, categoryId: String?, dateMillis: Long) -> Unit,
  onOpenReports: (ReportPeriod) -> Unit,
) {
  BackHandler(onBack = onBack)

  val colors = FinanceTheme.colors
  val isBn = state.isBn
  val useBnDigits = state.useBnDigits
  val masked = state.settings.hideBalances

  var spec by remember(initialSpec) { mutableStateOf(initialSpec) }
  var viewMode by remember { mutableStateOf(DrillDownViewMode.DATE) }
  var hideZeroDays by remember { mutableStateOf(false) }
  var showAccountMenu by remember { mutableStateOf(false) }
  var showOverflowMenu by remember { mutableStateOf(false) }
  var selectedBucket by remember { mutableStateOf<MetricBucketRow?>(null) }
  var showChartSheet by remember { mutableStateOf(false) }

  val activeAccounts = remember(state.accounts) { state.accounts.filter { it.isActive } }
  val selectedAccount = spec.accountId?.let { state.accountMap[it] }
  val displayCurrency = selectedAccount?.let { state.currencyMap[it.currencyId] } ?: state.baseCurrency

  val rateLookup: (String, String) -> String? = remember(state.rates) {
    { from, to -> state.rates.firstOrNull { it.fromCurrencyId == from && it.toCurrencyId == to }?.rate }
  }

  val result = remember(
    spec,
    state.accounts,
    state.transactions,
    state.categoryMap,
    state.splitsByTxId,
    state.currencyMap,
    state.baseCurrency,
    rateLookup,
    isBn,
    useBnDigits,
  ) {
    DashboardDrillDownCalculator.compute(
      spec = spec,
      accounts = state.accounts,
      transactions = state.transactions,
      categories = state.categoryMap,
      splitsByTxId = state.splitsByTxId,
      currencies = state.currencyMap,
      baseCurrency = state.baseCurrency,
      latestRateLookup = rateLookup,
      isBn = isBn,
      useBnDigits = useBnDigits,
    )
  }

  val metricColor = when (spec.metric) {
    DashboardMetricType.INCOME -> colors.income
    DashboardMetricType.EXPENSE -> colors.expense
    DashboardMetricType.BALANCE -> if (result.headlineMinor < 0) colors.expense else colors.income
  }

  val visibleDateBuckets = remember(result.dateBuckets, hideZeroDays) {
    if (hideZeroDays) result.dateBuckets.filter { !it.isZero } else result.dateBuckets
  }

  val accountLabel = selectedAccount?.name ?: if (isBn) "সব অ্যাকাউন্ট" else "All Accounts"

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .statusBarsPadding()
      .navigationBarsPadding()
      .testTag("metric_drilldown_screen"),
  ) {
    // 1. Classic iOS Top Bar: Back | Account Dropdown | Overflow Menu
    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
      Column {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(
            onClick = onBack,
            modifier = Modifier.testTag("drilldown_back_button"),
          ) {
            Icon(
              Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = if (isBn) "পেছনে" else "Back",
              tint = MaterialTheme.colorScheme.primary,
            )
          }

          Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            Surface(
              onClick = { showAccountMenu = true },
              color = Color.Transparent,
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.heightIn(min = 48.dp).testTag("drilldown_account_dropdown"),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
              ) {
                Text(
                  text = accountLabel,
                  style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                  Icons.Rounded.KeyboardArrowDown,
                  contentDescription = if (isBn) "অ্যাকাউন্ট বদলান" else "Switch account",
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(20.dp),
                )
              }
            }
            DropdownMenu(
              expanded = showAccountMenu,
              onDismissRequest = { showAccountMenu = false },
            ) {
              DropdownMenuItem(
                text = { Text(if (isBn) "সব অ্যাকাউন্ট" else "All Accounts") },
                leadingIcon = {
                  if (spec.accountId == null) Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                },
                onClick = {
                  spec = spec.copy(accountId = null)
                  showAccountMenu = false
                },
              )
              activeAccounts.forEach { acc ->
                DropdownMenuItem(
                  text = {
                    Text("${acc.name} (${state.currencyMap[acc.currencyId]?.code ?: ""})")
                  },
                  leadingIcon = {
                    if (spec.accountId == acc.id) Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                  },
                  onClick = {
                    spec = spec.copy(accountId = acc.id)
                    showAccountMenu = false
                  },
                )
              }
            }
          }

          Box {
            IconButton(
              onClick = { showOverflowMenu = true },
              modifier = Modifier.testTag("drilldown_overflow_button"),
            ) {
              Icon(
                Icons.Rounded.MoreVert,
                contentDescription = if (isBn) "আরও অপশন" else "More options",
                tint = MaterialTheme.colorScheme.onSurface,
              )
            }
            DropdownMenu(
              expanded = showOverflowMenu,
              onDismissRequest = { showOverflowMenu = false },
            ) {
              DashboardMetricType.entries.forEach { m ->
                DropdownMenuItem(
                  text = { Text(m.label(isBn)) },
                  leadingIcon = {
                    if (spec.metric == m) Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                  },
                  onClick = {
                    spec = spec.copy(
                      metric = m,
                      includeOpeningBalance = if (m == DashboardMetricType.BALANCE) spec.includeOpeningBalance else false,
                    )
                    showOverflowMenu = false
                  },
                )
              }
              HorizontalDivider()
              DropdownMenuItem(
                text = { Text(if (isBn) "শূন্য দিন লুকান" else "Hide Zero Days") },
                leadingIcon = {
                  Icon(
                    if (hideZeroDays) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                    contentDescription = null,
                    tint = if (hideZeroDays) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                },
                onClick = {
                  hideZeroDays = !hideZeroDays
                  showOverflowMenu = false
                },
              )
              DropdownMenuItem(
                text = { Text(if (isBn) "রিপোর্টে খুলুন" else "Open in Reports") },
                leadingIcon = { Icon(Icons.Rounded.BarChart, contentDescription = null) },
                onClick = {
                  showOverflowMenu = false
                  onOpenReports(spec.period)
                },
              )
            }
          }
        }

        // 2. Period Tabs: Daily | Weekly | Monthly | Yearly | All
        val tabs = listOf(
          ReportPeriod.DAY to if (isBn) "দৈনিক" else "Daily",
          ReportPeriod.WEEK to if (isBn) "সাপ্তাহিক" else "Weekly",
          ReportPeriod.MONTH to if (isBn) "মাসিক" else "Monthly",
          ReportPeriod.YEAR to if (isBn) "বার্ষিক" else "Yearly",
          ReportPeriod.ALL to if (isBn) "সব" else "All",
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          tabs.forEach { (p, label) ->
            val selected = spec.period == p
            Column(
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .clickable {
                  spec = spec.copy(
                    period = p,
                    includeOpeningBalance = if (p == ReportPeriod.ALL && spec.metric == DashboardMetricType.BALANCE) {
                      spec.includeOpeningBalance
                    } else if (p != ReportPeriod.ALL) {
                      false
                    } else {
                      spec.includeOpeningBalance
                    },
                  )
                }
                .testTag("drilldown_tab_${p.name.lowercase()}"),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.SpaceBetween,
            ) {
              Spacer(Modifier.height(10.dp))
              Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                  fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                ),
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Spacer(Modifier.height(10.dp))
              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .height(2.5.dp)
                  .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent),
              )
            }
          }
        }
        IosHairlineDivider()
      }
    }

    // 3. Date Range Stepper & Colored Headline Total Banner
    Surface(
      color = colors.fillSecondary.copy(alpha = 0.65f),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(
            onClick = {
              spec = spec.copy(anchorMillis = DashboardDrillDownCalculator.shiftAnchor(spec.period, spec.anchorMillis, -1))
            },
            enabled = spec.period != ReportPeriod.ALL,
            modifier = Modifier.testTag("drilldown_prev_period"),
          ) {
            Icon(
              Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = if (isBn) "আগের সময়" else "Previous period",
              tint = if (spec.period != ReportPeriod.ALL) MaterialTheme.colorScheme.primary else colors.chevronTint,
            )
          }
          Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Text(
              text = result.rangeLabel,
              style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = "tnum",
              ),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
              text = "${spec.metric.label(isBn)}: ${formatMoney(
                minor = result.headlineMinor,
                currency = displayCurrency,
                masked = masked,
                showSign = false,
                useBnDigits = useBnDigits,
              )}",
              style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
              ),
              color = metricColor,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.testTag("drilldown_headline_total"),
            )
            if (result.hasOpeningBalance) {
              Text(
                text = if (isBn) {
                  "প্রারম্ভিক: ${formatMoney(result.openingBalanceMinor, displayCurrency, masked = masked, useBnDigits = useBnDigits)} • নিট: ${formatMoney(result.totalMinor, displayCurrency, masked = masked, showSign = true, useBnDigits = useBnDigits)}"
                } else {
                  "Opening: ${formatMoney(result.openingBalanceMinor, displayCurrency, masked = masked, useBnDigits = useBnDigits)} • Net: ${formatMoney(result.totalMinor, displayCurrency, masked = masked, showSign = true, useBnDigits = useBnDigits)}"
                },
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
          IconButton(
            onClick = {
              spec = spec.copy(anchorMillis = DashboardDrillDownCalculator.shiftAnchor(spec.period, spec.anchorMillis, 1))
            },
            enabled = spec.period != ReportPeriod.ALL,
            modifier = Modifier.testTag("drilldown_next_period"),
          ) {
            Icon(
              Icons.AutoMirrored.Rounded.ArrowForward,
              contentDescription = if (isBn) "পরের সময়" else "Next period",
              tint = if (spec.period != ReportPeriod.ALL) MaterialTheme.colorScheme.primary else colors.chevronTint,
            )
          }
        }
        IosHairlineDivider()
      }
    }

    // 4. Mode Toggle Row: Date View | Category View | Hide Zero | CHART
    Surface(
      color = MaterialTheme.colorScheme.surface,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          RadioToggleOption(
            selected = viewMode == DrillDownViewMode.DATE,
            label = if (isBn) "তারিখ" else "Date View",
            onClick = { viewMode = DrillDownViewMode.DATE },
            testTag = "drilldown_mode_date",
          )
          RadioToggleOption(
            selected = viewMode == DrillDownViewMode.CATEGORY,
            label = if (isBn) "ক্যাটাগরি" else "Category",
            onClick = { viewMode = DrillDownViewMode.CATEGORY },
            testTag = "drilldown_mode_category",
          )
          Spacer(Modifier.weight(1f))
          Surface(
            onClick = { showChartSheet = true },
            shape = RoundedCornerShape(10.dp),
            color = colors.fillSecondary,
            border = BorderStroke(0.6.dp, colors.separator),
            modifier = Modifier.heightIn(min = 48.dp).testTag("drilldown_chart_button"),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
              Icon(
                imageVector = if (viewMode == DrillDownViewMode.DATE) Icons.Rounded.BarChart else Icons.Rounded.PieChart,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
              )
              Spacer(Modifier.width(4.dp))
              Text(
                text = if (isBn) "চার্ট" else "Chart",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
              )
            }
          }
        }
        if (viewMode == DrillDownViewMode.DATE) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            val zeroCount = result.dateBuckets.count { it.isZero }
            Text(
              text = if (isBn) {
                "${if (useBnDigits) MoneyMath.toBengaliDigits(visibleDateBuckets.size.toString()) else visibleDateBuckets.size}টি সারি দেখানো হচ্ছে"
              } else {
                "Showing ${visibleDateBuckets.size} row${if (visibleDateBuckets.size == 1) "" else "s"}"
              },
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FilterChip(
              selected = hideZeroDays,
              onClick = { hideZeroDays = !hideZeroDays },
              label = {
                val z = if (useBnDigits && isBn) MoneyMath.toBengaliDigits(zeroCount.toString()) else "$zeroCount"
                Text(if (isBn) "শূন্য দিন লুকান ($z)" else "Hide Zero ($z)")
              },
              leadingIcon = if (hideZeroDays) {
                { Icon(Icons.Rounded.VisibilityOff, contentDescription = null, modifier = Modifier.size(15.dp)) }
              } else null,
              shape = RoundedCornerShape(50),
              modifier = Modifier.heightIn(min = 48.dp).testTag("drilldown_hide_zero_toggle"),
            )
          }
        }
        IosHairlineDivider()
      }
    }

    // 5. Scrollable Buckets List with smooth animated mode transition
    AnimatedContent(
      targetState = viewMode,
      transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
      modifier = Modifier.weight(1f).fillMaxWidth(),
      label = "drilldown_mode_content",
    ) { mode ->
      val buckets = if (mode == DrillDownViewMode.DATE) visibleDateBuckets else result.categoryBuckets
      if (buckets.isEmpty()) {
        Box(
          modifier = Modifier.fillMaxSize().padding(28.dp),
          contentAlignment = Alignment.Center,
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
              modifier = Modifier
                .size(60.dp)
                .clip(CircleShape)
                .background(colors.fillSecondary),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                if (mode == DrillDownViewMode.DATE) Icons.Rounded.EventBusy else Icons.Rounded.Category,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(28.dp),
              )
            }
            Text(
              text = if (isBn) "কোনো তথ্য পাওয়া যায়নি" else "No entries found",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            )
            Text(
              text = if (hideZeroDays && mode == DrillDownViewMode.DATE) {
                if (isBn) "সব শূন্য দিন লুকানো আছে। সব দিন দেখতে টগলটি বন্ধ করুন।" else "Zero-activity days are hidden. Turn off Hide Zero to view all days."
              } else {
                if (isBn) "এই সময়ে নতুন লেনদেন যোগ করুন।" else "Add a transaction for this period to see it here."
              },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center,
            )
            if (hideZeroDays && mode == DrillDownViewMode.DATE) {
              OutlinedButton(
                onClick = { hideZeroDays = false },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.heightIn(min = 48.dp),
              ) {
                Text(if (isBn) "সব দিন দেখান" else "Show All Days")
              }
            } else {
              Button(
                onClick = {
                  val t = when (spec.metric) {
                    DashboardMetricType.INCOME -> TransactionType.INCOME
                    else -> TransactionType.EXPENSE
                  }
                  onQuickAdd(t, spec.accountId, null, System.currentTimeMillis().coerceIn(result.periodStart, result.periodEnd))
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.heightIn(min = 48.dp),
              ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (isBn) "লেনদেন যোগ করুন" else "Add Transaction")
              }
            }
          }
        }
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxSize().testTag("drilldown_list"),
          contentPadding = PaddingValues(bottom = 24.dp),
        ) {
          itemsIndexed(buckets, key = { _, b -> b.key }) { idx, bucket ->
            val zebraBg = if (idx % 2 == 0) {
              MaterialTheme.colorScheme.surface
            } else {
              MaterialTheme.colorScheme.background
            }
            val amtColor = when {
              spec.metric == DashboardMetricType.INCOME -> colors.income
              spec.metric == DashboardMetricType.EXPENSE -> if (bucket.amountMinor < 0) colors.income else colors.expense
              bucket.amountMinor < 0 -> colors.expense
              else -> colors.income
            }
            val rowAlpha = if (bucket.isZero) 0.72f else 1f
            Column(modifier = Modifier.fillMaxWidth().background(zebraBg)) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .heightIn(min = 52.dp)
                  .clickable { selectedBucket = bucket }
                  .padding(horizontal = 16.dp, vertical = 10.dp)
                  .testTag("drilldown_row_${bucket.key}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                if (mode == DrillDownViewMode.CATEGORY) {
                  Box(
                    modifier = Modifier
                      .size(34.dp)
                      .clip(RoundedCornerShape(9.dp))
                      .background(Color(bucket.colorHex).copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                  ) {
                    Icon(
                      imageVector = categoryIcon(bucket.iconKey),
                      contentDescription = null,
                      tint = Color(bucket.colorHex),
                      modifier = Modifier.size(18.dp),
                    )
                  }
                }
                Column(modifier = Modifier.weight(1f)) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    Text(
                      text = bucket.label,
                      style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = if (!bucket.isZero) FontWeight.SemiBold else FontWeight.Normal,
                      ),
                      color = MaterialTheme.colorScheme.onSurface.copy(alpha = rowAlpha),
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    if (bucket.transactionCount > 0) {
                      Surface(
                        shape = RoundedCornerShape(50),
                        color = colors.fillSecondary,
                      ) {
                        Text(
                          text = if (useBnDigits && isBn) MoneyMath.toBengaliDigits(bucket.transactionCount.toString()) else "${bucket.transactionCount}",
                          style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                          modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                        )
                      }
                    }
                  }
                  if (mode == DrillDownViewMode.CATEGORY) {
                    Spacer(Modifier.height(5.dp))
                    LinearProgressIndicator(
                      progress = { bucket.shareFraction.coerceIn(0f, 1f) },
                      color = Color(bucket.colorHex),
                      trackColor = colors.fillSecondary,
                      modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(4.dp)),
                    )
                  }
                }
                Text(
                  text = formatMoney(
                    minor = bucket.amountMinor,
                    currency = displayCurrency,
                    masked = masked,
                    showSign = false,
                    useBnDigits = useBnDigits,
                  ),
                  style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = if (!bucket.isZero) FontWeight.Bold else FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                  ),
                  color = amtColor.copy(alpha = rowAlpha),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Icon(
                  Icons.Rounded.ChevronRight,
                  contentDescription = null,
                  tint = colors.chevronTint,
                  modifier = Modifier.size(18.dp),
                )
              }
              IosHairlineDivider(insetStart = if (mode == DrillDownViewMode.CATEGORY) 60.dp else 16.dp)
            }
          }
        }
      }
    }
  }

  // In-screen Bucket Transactions Sheet
  selectedBucket?.let { bucket ->
    val txs = remember(bucket, result, state.splitsByTxId) {
      DashboardDrillDownCalculator.transactionsForBucket(bucket, result, state.splitsByTxId)
    }
    BucketTransactionsSheet(
      bucket = bucket,
      transactions = txs,
      metric = spec.metric,
      displayCurrency = displayCurrency,
      state = state,
      onDismiss = { selectedBucket = null },
      onOpenTransaction = { tx ->
        selectedBucket = null
        onOpenTransaction(tx)
      },
      onQuickAdd = {
        selectedBucket = null
        val t = when (spec.metric) {
          DashboardMetricType.INCOME -> TransactionType.INCOME
          else -> TransactionType.EXPENSE
        }
        val seedDate = bucket.startMillis ?: System.currentTimeMillis()
        val seedCat = bucket.categoryId?.takeUnless {
          it == DashboardDrillDownCalculator.KEY_UNCATEGORIZED ||
            it == DashboardDrillDownCalculator.KEY_TRANSFER_FEE ||
            it == DashboardDrillDownCalculator.KEY_TRANSFER_PRINCIPAL
        }
        onQuickAdd(t, spec.accountId, seedCat, seedDate)
      },
    )
  }

  // In-screen Interactive Chart Sheet
  if (showChartSheet) {
    MetricChartSheet(
      title = spec.metric.label(isBn),
      rangeLabel = result.rangeLabel,
      metric = spec.metric,
      viewMode = viewMode,
      dateBuckets = result.dateBuckets,
      categoryBuckets = result.categoryBuckets,
      displayCurrency = displayCurrency,
      masked = masked,
      isBn = isBn,
      useBnDigits = useBnDigits,
      onDismiss = { showChartSheet = false },
      onSelectCategoryBucket = { catBucket ->
        showChartSheet = false
        selectedBucket = catBucket
      },
    )
  }
}

@Composable
private fun RadioToggleOption(
  selected: Boolean,
  label: String,
  onClick: () -> Unit,
  testTag: String,
) {
  Row(
    modifier = Modifier
      .clip(RoundedCornerShape(10.dp))
      .heightIn(min = 48.dp)
      .clickable(onClick = onClick)
      .padding(horizontal = 8.dp, vertical = 6.dp)
      .testTag(testTag),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Icon(
      imageVector = if (selected) Icons.Rounded.RadioButtonChecked else Icons.Rounded.RadioButtonUnchecked,
      contentDescription = null,
      tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.size(18.dp),
    )
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium.copy(
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
      ),
      color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1,
    )
  }
}
