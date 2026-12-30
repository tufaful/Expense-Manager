package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.local.CategoryEntity
import com.example.data.local.CurrencyEntity
import com.example.data.local.TransactionEntity
import com.example.domain.model.AccountType
import com.example.domain.model.TransactionType
import com.example.domain.service.CashFlowBucket
import com.example.domain.service.CategoryBreakdownItem
import com.example.domain.util.DateUtils
import com.example.domain.util.MoneyMath
import com.example.ui.theme.FinanceTheme

fun categoryIcon(key: String): ImageVector = when (key) {
  "restaurant" -> Icons.Rounded.Restaurant
  "directions_bus" -> Icons.Rounded.DirectionsBus
  "home" -> Icons.Rounded.Home
  "shopping_bag" -> Icons.Rounded.ShoppingBag
  "medical_services" -> Icons.Rounded.MedicalServices
  "school" -> Icons.Rounded.School
  "receipt_long" -> Icons.Rounded.ReceiptLong
  "movie" -> Icons.Rounded.Movie
  "percent" -> Icons.Rounded.Percent
  "payments" -> Icons.Rounded.Payments
  "storefront" -> Icons.Rounded.Storefront
  "laptop" -> Icons.Rounded.LaptopMac
  "trending_up" -> Icons.Rounded.TrendingUp
  "card_giftcard" -> Icons.Rounded.CardGiftcard
  "add_circle" -> Icons.Rounded.AddCircleOutline
  "more_horiz" -> Icons.Rounded.MoreHoriz
  else -> Icons.Rounded.Category
}

fun accountIcon(type: String): ImageVector = when (runCatching { AccountType.valueOf(type) }.getOrNull()) {
  AccountType.CASH -> Icons.Rounded.AccountBalanceWallet
  AccountType.BANK -> Icons.Rounded.AccountBalance
  AccountType.MFS -> Icons.Rounded.PhoneAndroid
  AccountType.SAVINGS -> Icons.Rounded.Savings
  AccountType.CREDIT_CARD -> Icons.Rounded.CreditCard
  else -> Icons.Rounded.Wallet
}

fun formatMoney(
  minor: Long,
  currency: CurrencyEntity,
  masked: Boolean = false,
  showSign: Boolean = false,
  useBnDigits: Boolean = false,
): String = MoneyMath.format(
  amountMinor = minor,
  symbol = currency.symbol,
  decimalPlaces = currency.decimalPlaces,
  symbolBefore = currency.symbolBefore,
  thousandSeparator = currency.thousandSeparator,
  decimalSeparator = currency.decimalSeparator,
  showSign = showSign,
  masked = masked,
  useBengaliDigits = useBnDigits,
)

@Composable
fun IosHairlineDivider(
  modifier: Modifier = Modifier,
  insetStart: Dp = 0.dp,
) {
  HorizontalDivider(
    modifier = modifier.padding(start = insetStart),
    thickness = 0.5.dp,
    color = FinanceTheme.colors.separator,
  )
}

@Composable
fun IosGrabberHandle(modifier: Modifier = Modifier) {
  Box(
    modifier = modifier
      .fillMaxWidth()
      .padding(top = 8.dp, bottom = 6.dp),
    contentAlignment = Alignment.Center,
  ) {
    Box(
      modifier = Modifier
        .width(36.dp)
        .height(4.dp)
        .clip(CircleShape)
        .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
    )
  }
}

@Composable
fun IosSquircleIcon(
  icon: ImageVector,
  backgroundColor: Color,
  modifier: Modifier = Modifier,
  iconTint: Color = Color.White,
  boxSize: Dp = 36.dp,
  iconSize: Dp = 20.dp,
  cornerRadius: Dp = 12.dp,
) {
  Box(
    modifier = modifier
      .size(boxSize)
      .clip(RoundedCornerShape(cornerRadius))
      .background(backgroundColor),
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = iconTint,
      modifier = Modifier.size(iconSize),
    )
  }
}

@Composable
fun IosLargeTitleHeader(
  title: String,
  subtitle: String? = null,
  modifier: Modifier = Modifier,
  trailing: @Composable RowScope.() -> Unit = {},
) {
  Row(
    modifier = modifier
      .fillMaxWidth()
      .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.onBackground,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (!subtitle.isNullOrBlank()) {
        Spacer(Modifier.height(2.dp))
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
    Row(verticalAlignment = Alignment.CenterVertically, content = trailing)
  }
}

@Composable
fun IosSegmentedControl(
  items: List<String>,
  selectedIndex: Int,
  onSelect: (Int) -> Unit,
  modifier: Modifier = Modifier,
  badgeCounts: List<Int> = emptyList(),
  testTagPrefix: String = "seg",
) {
  if (items.isEmpty()) return
  val safeIndex = selectedIndex.coerceIn(0, items.lastIndex)
  val thumbBg = MaterialTheme.colorScheme.secondaryContainer
  val trackBg = MaterialTheme.colorScheme.surfaceContainer

  BoxWithConstraints(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(50))
      .background(trackBg)
      .padding(4.dp),
  ) {
    val segWidth = maxWidth / items.size
    val thumbOffset by animateDpAsState(
      targetValue = segWidth * safeIndex,
      animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
      label = "m3_seg_offset",
    )

    Box(
      modifier = Modifier
        .offset(x = thumbOffset)
        .width(segWidth)
        .height(40.dp)
        .clip(RoundedCornerShape(50))
        .background(thumbBg),
    )

    Row(modifier = Modifier.fillMaxWidth()) {
      items.forEachIndexed { idx, label ->
        val selected = idx == safeIndex
        val badge = badgeCounts.getOrNull(idx) ?: 0
        val txtColor by animateColorAsState(
          targetValue = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
          label = "m3_seg_color",
        )
        Box(
          modifier = Modifier
            .weight(1f)
            .minimumInteractiveComponentSize()
            .height(40.dp)
            .clip(RoundedCornerShape(50))
            .clickable { onSelect(idx) }
            .testTag("${testTagPrefix}_$idx"),
          contentAlignment = Alignment.Center,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 6.dp),
          ) {
            Text(
              text = label,
              style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
              ),
              color = txtColor,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            if (badge > 0) {
              Spacer(Modifier.width(4.dp))
              Box(
                modifier = Modifier
                  .clip(CircleShape)
                  .background(MaterialTheme.colorScheme.primary)
                  .padding(horizontal = 5.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = badge.toString(),
                  style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                  color = Color.White,
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
fun IosGroupedSection(
  header: String? = null,
  footer: String? = null,
  modifier: Modifier = Modifier,
  content: @Composable ColumnScope.() -> Unit,
) {
  Column(modifier = modifier.fillMaxWidth()) {
    if (!header.isNullOrBlank()) {
      Text(
        text = header,
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
      )
    }
    Surface(
      shape = RoundedCornerShape(20.dp),
      color = MaterialTheme.colorScheme.surface,
      border = if (FinanceTheme.colors.isDark) null else BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
    if (!footer.isNullOrBlank()) {
      Text(
        text = footer,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp),
      )
    }
  }
}

@Composable
fun IosNavigationRow(
  icon: ImageVector,
  iconBgColor: Color,
  title: String,
  trailing: String = "",
  showDivider: Boolean = true,
  modifier: Modifier = Modifier,
  iconTint: Color = MaterialTheme.colorScheme.onSecondaryContainer,
  useTonalIcon: Boolean = false,
  onClick: () -> Unit,
) {
  val resolvedBg = if (useTonalIcon) iconBgColor else MaterialTheme.colorScheme.surfaceContainerHigh
  val resolvedTint = if (useTonalIcon) iconTint else MaterialTheme.colorScheme.onSurfaceVariant
  Column(modifier = modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 58.dp)
        .clickable(onClick = onClick)
        .padding(horizontal = 16.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier = Modifier
          .size(38.dp)
          .clip(CircleShape)
          .background(resolvedBg),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = resolvedTint,
          modifier = Modifier.size(20.dp),
        )
      }
      Spacer(Modifier.width(14.dp))
      Text(
        text = title,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.weight(1f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (trailing.isNotBlank()) {
        Spacer(Modifier.width(8.dp))
        Text(
          text = trailing,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Spacer(Modifier.width(4.dp))
      Icon(
        imageVector = Icons.Rounded.ChevronRight,
        contentDescription = null,
        tint = FinanceTheme.colors.chevronTint,
        modifier = Modifier.size(20.dp),
      )
    }
    if (showDivider) {
      IosHairlineDivider(insetStart = 68.dp)
    }
  }
}

/**
 * Material 3 tonal surface card (maintains legacy name for seamless compatibility across screens).
 */
@Composable
fun MiuiCard(
  modifier: Modifier = Modifier,
  onClick: (() -> Unit)? = null,
  containerColor: Color = MaterialTheme.colorScheme.surface,
  contentPadding: PaddingValues = PaddingValues(16.dp),
  content: @Composable ColumnScope.() -> Unit,
) {
  val border = if (FinanceTheme.colors.isDark) null else BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
  if (onClick != null) {
    Surface(
      onClick = onClick,
      modifier = modifier,
      shape = RoundedCornerShape(20.dp),
      color = containerColor,
      border = border,
    ) {
      Column(modifier = Modifier.padding(contentPadding), content = content)
    }
  } else {
    Surface(
      modifier = modifier,
      shape = RoundedCornerShape(20.dp),
      color = containerColor,
      border = border,
    ) {
      Column(modifier = Modifier.padding(contentPadding), content = content)
    }
  }
}

@Composable
fun EmptyStateView(
  icon: ImageVector,
  title: String,
  subtitle: String,
  modifier: Modifier = Modifier,
  actionLabel: String? = null,
  onAction: (() -> Unit)? = null,
) {
  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 24.dp, vertical = 32.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Box(
      modifier = Modifier
        .size(64.dp)
        .clip(CircleShape)
        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f)),
      contentAlignment = Alignment.Center,
    ) {
      Icon(icon, contentDescription = title, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
    }
    Spacer(Modifier.height(14.dp))
    Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    Spacer(Modifier.height(6.dp))
    Text(
      subtitle,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )
    if (actionLabel != null && onAction != null) {
      Spacer(Modifier.height(16.dp))
      FilledTonalButton(
        onClick = onAction,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.heightIn(min = 48.dp),
      ) {
        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(actionLabel)
      }
    }
  }
}

@Composable
fun TransactionRow(
  tx: TransactionEntity,
  category: CategoryEntity?,
  subcategory: CategoryEntity?,
  accountName: String,
  destinationName: String?,
  currency: CurrencyEntity,
  masked: Boolean,
  isBn: Boolean,
  useBnDigits: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  runningBalanceText: String? = null,
  runningBalanceNegative: Boolean = false,
  secondaryBalanceNote: String? = null,
) {
  val colors = FinanceTheme.colors
  val type = runCatching { TransactionType.valueOf(tx.transactionType) }.getOrDefault(TransactionType.EXPENSE)
  val (accent, container, icon, signPrefix) = when (type) {
    TransactionType.INCOME -> Quad(colors.income, colors.incomeContainer, Icons.Rounded.ArrowDownward, "+")
    TransactionType.EXPENSE -> Quad(colors.expense, colors.expenseContainer, Icons.Rounded.ArrowUpward, "-")
    TransactionType.TRANSFER -> Quad(colors.transfer, colors.transferContainer, Icons.Rounded.SwapHoriz, "")
    TransactionType.REFUND -> Quad(colors.savings, colors.savingsContainer, Icons.Rounded.Undo, "+")
    TransactionType.ADJUSTMENT -> Quad(colors.warning, colors.warningContainer, Icons.Rounded.Tune, "")
    TransactionType.DEBT_PRINCIPAL -> Quad(colors.transfer, colors.transferContainer, Icons.Rounded.Handshake, "")
  }
  val title = tx.description.ifBlank {
    when {
      type == TransactionType.TRANSFER && destinationName != null -> "$accountName → $destinationName"
      subcategory != null -> if (isBn) subcategory.nameBn else subcategory.name
      category != null -> if (isBn) category.nameBn else category.name
      else -> type.label(isBn)
    }
  }
  val catLabel = buildString {
    if (category != null) append(if (isBn) category.nameBn else category.name)
    if (subcategory != null) {
      if (isNotEmpty()) append(" › ")
      append(if (isBn) subcategory.nameBn else subcategory.name)
    }
    if (isEmpty()) append(type.label(isBn))
  }
  val timeText = DateUtils.formatTime(tx.transactionDate, useBnDigits)

  Surface(
    onClick = onClick,
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surface,
    border = if (colors.isDark) null else BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier = Modifier
          .size(40.dp)
          .clip(CircleShape)
          .background(container),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = if (category != null && type != TransactionType.TRANSFER) categoryIcon(category.iconKey) else icon,
          contentDescription = type.label(isBn),
          tint = accent,
          modifier = Modifier.size(20.dp),
        )
      }
      Spacer(Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
          )
          if (tx.isReversed) {
            Spacer(Modifier.width(6.dp))
            Text(
              if (isBn) "রিভার্সড" else "REVERSED",
              style = MaterialTheme.typography.labelSmall,
              color = colors.warning,
              modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(colors.warningContainer)
                .padding(horizontal = 5.dp, vertical = 2.dp),
            )
          }
        }
        Spacer(Modifier.height(2.dp))
        Text(
          text = if (runningBalanceText != null) "$catLabel • $accountName • $timeText" else "$catLabel • $accountName",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (!secondaryBalanceNote.isNullOrBlank()) {
          Spacer(Modifier.height(2.dp))
          Text(
            text = secondaryBalanceNote,
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      Spacer(Modifier.width(8.dp))
      Column(horizontalAlignment = Alignment.End) {
        Text(
          text = if (masked) "${currency.symbol} •••" else "$signPrefix${formatMoney(tx.amountMinor, currency, masked = false, useBnDigits = useBnDigits)}",
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
          color = if (tx.isReversed) MaterialTheme.colorScheme.onSurfaceVariant else accent,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (runningBalanceText != null) {
          Text(
            text = runningBalanceText,
            style = MaterialTheme.typography.labelSmall.copy(
              fontWeight = FontWeight.Medium,
              fontFeatureSettings = "tnum",
            ),
            color = if (runningBalanceNegative && !masked) colors.expense else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        } else {
          Text(
            timeText,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      Spacer(Modifier.width(4.dp))
      Icon(
        imageVector = Icons.Rounded.ChevronRight,
        contentDescription = null,
        tint = colors.chevronTint,
        modifier = Modifier.size(18.dp),
      )
    }
  }
}

private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

@Composable
fun DonutChart(
  items: List<CategoryBreakdownItem>,
  size: Dp = 156.dp,
  strokeWidth: Dp = 20.dp,
  centerLabel: String,
  centerValue: String,
  modifier: Modifier = Modifier,
) {
  val trackColor = MaterialTheme.colorScheme.surfaceVariant
  Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val sw = strokeWidth.toPx()
      val pad = sw / 2f + 2f
      val arcSize = Size(this.size.width - pad * 2, this.size.height - pad * 2)
      val topLeft = Offset(pad, pad)
      if (items.isEmpty()) {
        drawArc(trackColor, 0f, 360f, false, topLeft, arcSize, style = Stroke(sw, cap = StrokeCap.Round))
      } else {
        var startAngle = -90f
        items.take(8).forEach { item ->
          val sweep = (item.percent * 360f).coerceAtLeast(3f)
          drawArc(
            color = Color(item.colorHex),
            startAngle = startAngle,
            sweepAngle = (sweep - 2f).coerceAtLeast(1f),
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = sw, cap = StrokeCap.Butt),
          )
          startAngle += sweep
        }
      }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(strokeWidth + 8.dp)) {
      Text(centerLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
      Text(centerValue, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
  }
}

@Composable
fun CashFlowBarChart(
  buckets: List<CashFlowBucket>,
  modifier: Modifier = Modifier,
) {
  val incomeColor = FinanceTheme.colors.income
  val expenseColor = FinanceTheme.colors.expense
  val maxVal = buckets.maxOfOrNull { maxOf(it.incomeMinor, it.expenseMinor) }?.coerceAtLeast(1L) ?: 1L
  Column(modifier = modifier.fillMaxWidth()) {
    Canvas(
      modifier = Modifier
        .fillMaxWidth()
        .height(150.dp)
        .padding(horizontal = 4.dp),
    ) {
      val count = buckets.size.coerceAtLeast(1)
      val groupW = size.width / count
      val barW = (groupW * 0.28f).coerceAtMost(28f)
      val gap = 6f
      val bottom = size.height - 6f
      val usableH = size.height - 14f

      buckets.forEachIndexed { idx, b ->
        val cx = idx * groupW + groupW / 2f
        val incH = (b.incomeMinor.toFloat() / maxVal.toFloat()) * usableH
        val expH = (b.expenseMinor.toFloat() / maxVal.toFloat()) * usableH
        drawRoundRect(
          color = incomeColor,
          topLeft = Offset(cx - barW - gap / 2f, bottom - incH.coerceAtLeast(if (b.incomeMinor > 0) 6f else 2f)),
          size = Size(barW, incH.coerceAtLeast(if (b.incomeMinor > 0) 6f else 2f)),
          cornerRadius = CornerRadius(6f, 6f),
        )
        drawRoundRect(
          color = expenseColor,
          topLeft = Offset(cx + gap / 2f, bottom - expH.coerceAtLeast(if (b.expenseMinor > 0) 6f else 2f)),
          size = Size(barW, expH.coerceAtLeast(if (b.expenseMinor > 0) 6f else 2f)),
          cornerRadius = CornerRadius(6f, 6f),
        )
      }
    }
    Spacer(Modifier.height(4.dp))
    Row(modifier = Modifier.fillMaxWidth()) {
      buckets.forEach { b ->
        Text(
          b.label,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

@Composable
fun SectionHeader(
  title: String,
  actionText: String? = null,
  onAction: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
    if (actionText != null && onAction != null) {
      TextButton(onClick = onAction, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
        Text(actionText, style = MaterialTheme.typography.labelLarge)
      }
    }
  }
}
