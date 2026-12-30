package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.CurrencyEntity
import com.example.data.local.TransactionEntity
import com.example.domain.service.DashboardMetricType
import com.example.domain.service.DrillDownViewMode
import com.example.domain.service.MetricBucketRow
import com.example.domain.util.MoneyMath
import com.example.ui.components.IosGrabberHandle
import com.example.ui.components.IosHairlineDivider
import com.example.ui.components.TransactionRow
import com.example.ui.components.categoryIcon
import com.example.ui.components.formatMoney
import com.example.ui.state.MainUiState
import com.example.ui.theme.FinanceTheme
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BucketTransactionsSheet(
  bucket: MetricBucketRow,
  transactions: List<TransactionEntity>,
  metric: DashboardMetricType,
  displayCurrency: CurrencyEntity,
  state: MainUiState,
  onDismiss: () -> Unit,
  onOpenTransaction: (TransactionEntity) -> Unit,
  onQuickAdd: () -> Unit,
) {
  val colors = FinanceTheme.colors
  val isBn = state.isBn
  val masked = state.settings.hideBalances
  val useBnDigits = state.useBnDigits
  val valueColor = when (metric) {
    DashboardMetricType.INCOME -> colors.income
    DashboardMetricType.EXPENSE -> if (bucket.amountMinor < 0) colors.income else colors.expense
    DashboardMetricType.BALANCE -> if (bucket.amountMinor < 0) colors.expense else colors.income
  }
  val countLabel = if (isBn) {
    "${if (useBnDigits) MoneyMath.toBengaliDigits(transactions.size.toString()) else transactions.size}টি লেনদেন"
  } else {
    "${transactions.size} transaction${if (transactions.size == 1) "" else "s"}"
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor = MaterialTheme.colorScheme.background,
    dragHandle = { IosGrabberHandle() },
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .fillMaxHeight(0.78f)
        .testTag("drilldown_bucket_sheet"),
    ) {
      Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth()) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = bucket.label,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Spacer(Modifier.height(2.dp))
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                  text = countLabel,
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text("•", color = MaterialTheme.colorScheme.outline)
                Text(
                  text = formatMoney(
                    minor = bucket.amountMinor,
                    currency = displayCurrency,
                    masked = masked,
                    showSign = metric == DashboardMetricType.BALANCE,
                    useBnDigits = useBnDigits,
                  ),
                  style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                  ),
                  color = valueColor,
                )
              }
            }
            FilledTonalIconButton(
              onClick = onQuickAdd,
              modifier = Modifier.testTag("drilldown_bucket_add_btn"),
            ) {
              Icon(Icons.Rounded.Add, contentDescription = if (isBn) "লেনদেন যোগ করুন" else "Add transaction")
            }
            IconButton(
              onClick = onDismiss,
              modifier = Modifier.testTag("drilldown_bucket_close_btn"),
            ) {
              Icon(Icons.Rounded.Close, contentDescription = if (isBn) "বন্ধ করুন" else "Close")
            }
          }
          IosHairlineDivider()
        }
      }

      if (transactions.isEmpty()) {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
            .padding(24.dp),
          contentAlignment = Alignment.Center,
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
              modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(colors.fillSecondary),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                Icons.Rounded.ReceiptLong,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(28.dp),
              )
            }
            Text(
              text = if (isBn) "এই সময়ে কোনো লেনদেন নেই" else "No transactions in this slot",
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = if (isBn) "এখানে নতুন লেনদেন যোগ করতে নিচের বাটনে ট্যাপ করুন।" else "Tap below to record a transaction for this entry.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(4.dp))
            Button(
              onClick = onQuickAdd,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.heightIn(min = 48.dp).testTag("drilldown_bucket_empty_add"),
            ) {
              Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text(if (isBn) "লেনদেন যোগ করুন" else "Add Transaction")
            }
          }
        }
      } else {
        LazyColumn(
          modifier = Modifier.weight(1f).fillMaxWidth(),
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(transactions, key = { it.id }) { tx ->
            TransactionRow(
              tx = tx,
              category = tx.categoryId?.let { state.categoryMap[it] },
              subcategory = tx.subcategoryId?.let { state.categoryMap[it] },
              accountName = state.accountMap[tx.accountId]?.name ?: "",
              destinationName = tx.destinationAccountId?.let { state.accountMap[it]?.name },
              currency = state.currencyMap[tx.currencyId] ?: state.baseCurrency,
              masked = masked,
              isBn = isBn,
              useBnDigits = useBnDigits,
              onClick = { onOpenTransaction(tx) },
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MetricChartSheet(
  title: String,
  rangeLabel: String,
  metric: DashboardMetricType,
  viewMode: DrillDownViewMode,
  dateBuckets: List<MetricBucketRow>,
  categoryBuckets: List<MetricBucketRow>,
  displayCurrency: CurrencyEntity,
  masked: Boolean,
  isBn: Boolean,
  useBnDigits: Boolean,
  onDismiss: () -> Unit,
  onSelectCategoryBucket: (MetricBucketRow) -> Unit,
) {
  val colors = FinanceTheme.colors
  var selectedDateIndex by remember(dateBuckets) {
    mutableStateOf(dateBuckets.indexOfFirst { !it.isZero }.takeIf { it >= 0 })
  }
  var selectedCatIndex by remember(categoryBuckets) {
    mutableStateOf(categoryBuckets.indexOfFirst { !it.isZero }.takeIf { it >= 0 })
  }

  val metricColor = when (metric) {
    DashboardMetricType.INCOME -> colors.income
    DashboardMetricType.EXPENSE -> colors.expense
    DashboardMetricType.BALANCE -> MaterialTheme.colorScheme.primary
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor = MaterialTheme.colorScheme.background,
    dragHandle = { IosGrabberHandle() },
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(max = 640.dp)
        .testTag("drilldown_chart_sheet"),
    ) {
      Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
        Column {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = if (viewMode == DrillDownViewMode.DATE) Icons.Rounded.BarChart else Icons.Rounded.PieChart,
              contentDescription = null,
              tint = metricColor,
              modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "$title • ${viewMode.label(isBn)}",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = rangeLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            IconButton(
              onClick = onDismiss,
              modifier = Modifier.testTag("drilldown_chart_close_btn"),
            ) {
              Icon(Icons.Rounded.Close, contentDescription = if (isBn) "বন্ধ করুন" else "Close")
            }
          }
          IosHairlineDivider()
        }
      }

      if (viewMode == DrillDownViewMode.DATE) {
        val visible = dateBuckets
        val hasAnyData = visible.any { !it.isZero }
        if (!hasAnyData) {
          EmptyChartState(isBn)
        } else {
          val activeBucket = selectedDateIndex?.let { visible.getOrNull(it) } ?: visible.firstOrNull { !it.isZero }
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .verticalScroll(rememberScrollState())
              .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            if (activeBucket != null) {
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column {
                    Text(
                      text = activeBucket.label,
                      style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    )
                    Text(
                      text = if (isBn) {
                        "${if (useBnDigits) MoneyMath.toBengaliDigits(activeBucket.transactionCount.toString()) else activeBucket.transactionCount}টি লেনদেন"
                      } else {
                        "${activeBucket.transactionCount} transaction${if (activeBucket.transactionCount == 1) "" else "s"}"
                      },
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  Text(
                    text = formatMoney(
                      minor = activeBucket.amountMinor,
                      currency = displayCurrency,
                      masked = masked,
                      showSign = metric == DashboardMetricType.BALANCE,
                      useBnDigits = useBnDigits,
                    ),
                    style = MaterialTheme.typography.titleMedium.copy(
                      fontWeight = FontWeight.Bold,
                      fontFeatureSettings = "tnum",
                    ),
                    color = when (metric) {
                      DashboardMetricType.INCOME -> colors.income
                      DashboardMetricType.EXPENSE -> colors.expense
                      DashboardMetricType.BALANCE -> if (activeBucket.amountMinor < 0) colors.expense else colors.income
                    },
                  )
                }
              }
            }

            Surface(
              shape = RoundedCornerShape(16.dp),
              color = MaterialTheme.colorScheme.surface,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 16.dp)) {
                val maxAbs = visible.maxOfOrNull { abs(it.amountMinor) }?.coerceAtLeast(1L) ?: 1L
                val isBalance = metric == DashboardMetricType.BALANCE
                val trackColor = colors.fillSecondary
                val incColor = colors.income
                val expColor = colors.expense
                val axisColor = colors.separator

                Canvas(
                  modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .pointerInput(visible) {
                      detectTapGestures { offset ->
                        if (visible.isNotEmpty()) {
                          val idx = ((offset.x / size.width.toFloat()) * visible.size)
                            .toInt()
                            .coerceIn(0, visible.lastIndex)
                          selectedDateIndex = idx
                        }
                      }
                    },
                ) {
                  val count = visible.size.coerceAtLeast(1)
                  val slotW = size.width / count
                  val barW = (slotW * 0.62f).coerceIn(4f, 44f)
                  val baselineY = if (isBalance) size.height / 2f else size.height - 8f
                  val usableH = if (isBalance) (size.height / 2f) - 14f else size.height - 20f

                  drawLine(
                    color = axisColor,
                    start = Offset(0f, baselineY),
                    end = Offset(size.width, baselineY),
                    strokeWidth = 1.5f,
                  )

                  visible.forEachIndexed { idx, b ->
                    val cx = idx * slotW + slotW / 2f
                    val isSel = idx == selectedDateIndex
                    if (isSel) {
                      drawRoundRect(
                        color = trackColor.copy(alpha = 0.7f),
                        topLeft = Offset(idx * slotW + 1f, 0f),
                        size = Size((slotW - 2f).coerceAtLeast(2f), size.height),
                        cornerRadius = CornerRadius(8f, 8f),
                      )
                    }
                    val ratio = abs(b.amountMinor).toFloat() / maxAbs.toFloat()
                    val h = (ratio * usableH).coerceAtLeast(if (b.amountMinor != 0L) 6f else 2f)
                    val barColor = when {
                      b.amountMinor == 0L -> trackColor
                      metric == DashboardMetricType.INCOME -> incColor
                      metric == DashboardMetricType.EXPENSE -> if (b.amountMinor < 0) incColor else expColor
                      b.amountMinor < 0 -> expColor
                      else -> incColor
                    }.copy(alpha = if (selectedDateIndex == null || isSel) 1f else 0.45f)

                    val topY = if (isBalance && b.amountMinor < 0L) baselineY else baselineY - h
                    drawRoundRect(
                      color = barColor,
                      topLeft = Offset(cx - barW / 2f, topY),
                      size = Size(barW, h),
                      cornerRadius = CornerRadius(6f, 6f),
                    )
                  }
                }

                Spacer(Modifier.height(8.dp))
                val step = (visible.size / 6).coerceAtLeast(1)
                Row(modifier = Modifier.fillMaxWidth()) {
                  visible.forEachIndexed { idx, b ->
                    val showLbl = visible.size <= 12 || idx == 0 || idx == visible.lastIndex || idx % step == 0
                    Text(
                      text = if (showLbl) b.shortLabel else "",
                      style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = if (idx == selectedDateIndex) FontWeight.Bold else FontWeight.Normal,
                      ),
                      color = if (idx == selectedDateIndex) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                      textAlign = TextAlign.Center,
                      maxLines = 1,
                      modifier = Modifier.weight(1f),
                    )
                  }
                }
              }
            }

            // Quick tap pills to jump between non-zero bars
            val nonZero = visible.withIndex().filter { !it.value.isZero }
            if (nonZero.size > 1) {
              LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(nonZero, key = { it.value.key }) { (idx, b) ->
                  FilterChip(
                    selected = idx == selectedDateIndex,
                    onClick = { selectedDateIndex = idx },
                    label = { Text(b.shortLabel, maxLines = 1) },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.heightIn(min = 48.dp),
                  )
                }
              }
            }
          }
        }
      } else {
        // Category Donut Chart
        val nonZeroCats = categoryBuckets.filter { it.amountMinor != 0L }
        if (nonZeroCats.isEmpty()) {
          EmptyChartState(isBn)
        } else {
          val activeCat = selectedCatIndex?.let { nonZeroCats.getOrNull(it) } ?: nonZeroCats.first()
          val totalAbs = nonZeroCats.sumOf { abs(it.amountMinor) }.coerceAtLeast(1L)
          val trackColor = colors.fillSecondary

          Column(
            modifier = Modifier
              .fillMaxWidth()
              .verticalScroll(rememberScrollState())
              .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            Box(
              modifier = Modifier.fillMaxWidth(),
              contentAlignment = Alignment.Center,
            ) {
              Box(modifier = Modifier.size(196.dp), contentAlignment = Alignment.Center) {
                Canvas(
                  modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(nonZeroCats) {
                      detectTapGestures { offset ->
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val dx = offset.x - cx
                        val dy = offset.y - cy
                        val dist = hypot(dx, dy)
                        if (dist in (cx * 0.35f)..(cx * 1.05f)) {
                          var angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat() + 90f
                          if (angle < 0f) angle += 360f
                          var acc = 0f
                          nonZeroCats.forEachIndexed { idx, item ->
                            val sweep = (abs(item.amountMinor).toFloat() / totalAbs.toFloat()) * 360f
                            if (angle in acc..(acc + sweep)) {
                              selectedCatIndex = idx
                              return@detectTapGestures
                            }
                            acc += sweep
                          }
                        }
                      }
                    },
                ) {
                  val baseStroke = 26.dp.toPx()
                  val pad = baseStroke / 2f + 10f
                  val arcSize = Size(size.width - pad * 2, size.height - pad * 2)
                  val topLeft = Offset(pad, pad)
                  if (nonZeroCats.isEmpty()) {
                    drawArc(trackColor, 0f, 360f, false, topLeft, arcSize, style = Stroke(baseStroke, cap = StrokeCap.Round))
                  } else {
                    var start = -90f
                    nonZeroCats.forEachIndexed { idx, item ->
                      val sweep = (abs(item.amountMinor).toFloat() / totalAbs.toFloat()) * 360f
                      val isSel = idx == selectedCatIndex
                      val sw = if (isSel) baseStroke + 8f else baseStroke
                      drawArc(
                        color = Color(item.colorHex).copy(alpha = if (selectedCatIndex == null || isSel) 1f else 0.55f),
                        startAngle = start,
                        sweepAngle = (sweep - if (nonZeroCats.size > 1) 2f else 0f).coerceAtLeast(1f),
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = sw, cap = StrokeCap.Butt),
                      )
                      start += sweep
                    }
                  }
                }
                Column(
                  horizontalAlignment = Alignment.CenterHorizontally,
                  modifier = Modifier.padding(36.dp),
                ) {
                  val pct = ((abs(activeCat.amountMinor).toFloat() / totalAbs.toFloat()) * 100f).toInt()
                  Text(
                    text = activeCat.label,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                  )
                  Text(
                    text = formatMoney(
                      minor = activeCat.amountMinor,
                      currency = displayCurrency,
                      masked = masked,
                      showSign = metric == DashboardMetricType.BALANCE,
                      useBnDigits = useBnDigits,
                    ),
                    style = MaterialTheme.typography.titleSmall.copy(
                      fontWeight = FontWeight.Bold,
                      fontFeatureSettings = "tnum",
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                  )
                  Text(
                    text = "${if (useBnDigits && isBn) MoneyMath.toBengaliDigits(pct.toString()) else pct}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(activeCat.colorHex),
                  )
                }
              }
            }

            LazyColumn(
              modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              itemsIndexed(nonZeroCats, key = { _, item -> item.key }) { idx, item ->
                val pct = ((abs(item.amountMinor).toFloat() / totalAbs.toFloat()) * 100f).toInt()
                val isSel = idx == selectedCatIndex
                Surface(
                  onClick = {
                    selectedCatIndex = idx
                    onSelectCategoryBucket(item)
                  },
                  shape = RoundedCornerShape(12.dp),
                  color = if (isSel) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surface,
                  modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    Box(
                      modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(item.colorHex).copy(alpha = 0.16f)),
                      contentAlignment = Alignment.Center,
                    ) {
                      Icon(categoryIcon(item.iconKey), contentDescription = null, tint = Color(item.colorHex), modifier = Modifier.size(16.dp))
                    }
                    Text(
                      text = item.label,
                      style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal),
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      modifier = Modifier.weight(1f),
                    )
                    Text(
                      text = "${if (useBnDigits && isBn) MoneyMath.toBengaliDigits(pct.toString()) else pct}%",
                      style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                      text = formatMoney(
                        minor = item.amountMinor,
                        currency = displayCurrency,
                        masked = masked,
                        showSign = metric == DashboardMetricType.BALANCE,
                        useBnDigits = useBnDigits,
                      ),
                      style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                      ),
                      color = Color(item.colorHex),
                    )
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.chevronTint, modifier = Modifier.size(18.dp))
                  }
                }
              }
            }
          }
        }
      }
      Spacer(Modifier.height(10.dp))
    }
  }
}

@Composable
private fun EmptyChartState(isBn: Boolean) {
  Box(
    modifier = Modifier
      .fillMaxWidth()
      .height(220.dp)
      .padding(24.dp),
    contentAlignment = Alignment.Center,
  ) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Icon(
        Icons.Rounded.BarChart,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
        modifier = Modifier.size(40.dp),
      )
      Text(
        text = if (isBn) "চার্ট দেখানোর মতো কোনো লেনদেন নেই" else "No data to chart for this period",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
    }
  }
}
