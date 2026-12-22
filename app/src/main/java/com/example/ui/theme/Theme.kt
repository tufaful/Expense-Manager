package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

data class FinanceSemanticColors(
  val income: Color,
  val incomeContainer: Color,
  val expense: Color,
  val expenseContainer: Color,
  val transfer: Color,
  val transferContainer: Color,
  val savings: Color,
  val savingsContainer: Color,
  val warning: Color,
  val warningContainer: Color,
  val heroStart: Color,
  val heroEnd: Color,
  val separator: Color,
  val fillSecondary: Color,
  val chevronTint: Color,
  val isDark: Boolean,
)

private val LightSemantic = FinanceSemanticColors(
  income = IncomeGreen,
  incomeContainer = IncomeContainerLight,
  expense = ExpenseRed,
  expenseContainer = ExpenseContainerLight,
  transfer = TransferBlue,
  transferContainer = TransferContainerLight,
  savings = SavingsTeal,
  savingsContainer = SavingsContainerLight,
  warning = WarningAmber,
  warningContainer = WarningContainerLight,
  heroStart = Color(0xFF0063D1),
  heroEnd = IosSystemBlue,
  separator = OutlineLight.copy(alpha = 0.65f),
  fillSecondary = SurfaceVariantLight,
  chevronTint = Color(0xFFC7C7CC),
  isDark = false,
)

private val DarkSemantic = FinanceSemanticColors(
  income = IncomeGreenBright,
  incomeContainer = IncomeContainerDark,
  expense = ExpenseRedBright,
  expenseContainer = ExpenseContainerDark,
  transfer = TransferBlueBright,
  transferContainer = TransferContainerDark,
  savings = SavingsTealBright,
  savingsContainer = SavingsContainerDark,
  warning = WarningAmberBright,
  warningContainer = WarningContainerDark,
  heroStart = Color(0xFF0A2A52),
  heroEnd = IosSystemBlueDark,
  separator = OutlineDark.copy(alpha = 0.85f),
  fillSecondary = SurfaceVariantDark,
  chevronTint = Color(0xFF636366),
  isDark = true,
)

val LocalFinanceColors = staticCompositionLocalOf { LightSemantic }

private val LightColorScheme = lightColorScheme(
  primary = IosSystemBlue,
  onPrimary = Color.White,
  primaryContainer = IosBlueContainerLight,
  onPrimaryContainer = Color(0xFF004999),
  secondary = SavingsTeal,
  onSecondary = Color.White,
  secondaryContainer = SavingsContainerLight,
  onSecondaryContainer = Color(0xFF3634A3),
  background = CanvasLight,
  onBackground = TextPrimaryLight,
  surface = SurfaceCardLight,
  onSurface = TextPrimaryLight,
  surfaceVariant = SurfaceVariantLight,
  onSurfaceVariant = TextSecondaryLight,
  outline = OutlineLight,
  error = ExpenseRed,
  onError = Color.White,
)

private val DarkColorScheme = darkColorScheme(
  primary = IosSystemBlueDark,
  onPrimary = Color.White,
  primaryContainer = IosBlueContainerDark,
  onPrimaryContainer = Color(0xFF9AC9FF),
  secondary = SavingsTealBright,
  onSecondary = Color.White,
  secondaryContainer = SavingsContainerDark,
  onSecondaryContainer = Color(0xFFC2C1FF),
  background = CanvasDark,
  onBackground = TextPrimaryDark,
  surface = SurfaceCardDark,
  onSurface = TextPrimaryDark,
  surfaceVariant = SurfaceVariantDark,
  onSurfaceVariant = TextSecondaryDark,
  outline = OutlineDark,
  error = ExpenseRedBright,
  onError = Color.White,
)

private val AppShapes = Shapes(
  small = RoundedCornerShape(10.dp),
  medium = RoundedCornerShape(14.dp),
  large = RoundedCornerShape(16.dp),
  extraLarge = RoundedCornerShape(22.dp),
)

object FinanceTheme {
  val colors: FinanceSemanticColors
    @Composable
    @ReadOnlyComposable
    get() = LocalFinanceColors.current
}

@Composable
fun ExpenseManagerTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  isBengali: Boolean = false,
  primaryAccent: String = "IOS_BLUE",
  content: @Composable () -> Unit,
) {
  val useEmerald = primaryAccent.uppercase() == "EMERALD_ACCENT"
  val baseScheme = if (darkTheme) DarkColorScheme else LightColorScheme
  val colorScheme = if (useEmerald) {
    if (darkTheme) {
      baseScheme.copy(
        primary = IncomeGreenBright,
        onPrimary = Color(0xFF042F16),
        primaryContainer = IncomeContainerDark,
        onPrimaryContainer = Color(0xFFA7F3D0),
      )
    } else {
      baseScheme.copy(
        primary = IncomeGreen,
        onPrimary = Color.White,
        primaryContainer = IncomeContainerLight,
        onPrimaryContainer = Color(0xFF0A4D22),
      )
    }
  } else {
    baseScheme
  }
  val baseSemantic = if (darkTheme) DarkSemantic else LightSemantic
  val semantic = if (useEmerald) {
    if (darkTheme) {
      baseSemantic.copy(heroStart = Color(0xFF0A3A1E), heroEnd = IncomeGreenBright)
    } else {
      baseSemantic.copy(heroStart = Color(0xFF126E32), heroEnd = IncomeGreen)
    }
  } else {
    baseSemantic
  }
  CompositionLocalProvider(LocalFinanceColors provides semantic) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = appTypography(isBengali),
      shapes = AppShapes,
      content = content,
    )
  }
}
