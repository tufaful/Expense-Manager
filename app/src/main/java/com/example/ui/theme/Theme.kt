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
  heroStart = Color(0xFF0A4EB8),
  heroEnd = Color(0xFF1D6CE0),
  separator = OutlineVariantLight,
  fillSecondary = SurfaceContainerLight,
  chevronTint = TextSecondaryLight.copy(alpha = 0.65f),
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
  heroStart = Color(0xFF142C52),
  heroEnd = Color(0xFF1F3D6E),
  separator = OutlineVariantDark,
  fillSecondary = SurfaceContainerDark,
  chevronTint = TextSecondaryDark.copy(alpha = 0.7f),
  isDark = true,
)

val LocalFinanceColors = staticCompositionLocalOf { LightSemantic }

private val LightColorScheme = lightColorScheme(
  primary = M3PrimaryLight,
  onPrimary = M3OnPrimaryLight,
  primaryContainer = M3PrimaryContainerLight,
  onPrimaryContainer = M3OnPrimaryContainerLight,
  secondary = M3SecondaryLight,
  onSecondary = Color.White,
  secondaryContainer = M3SecondaryContainerLight,
  onSecondaryContainer = M3OnSecondaryContainerLight,
  tertiary = SavingsTeal,
  onTertiary = Color.White,
  tertiaryContainer = SavingsContainerLight,
  onTertiaryContainer = Color(0xFF002020),
  background = CanvasLight,
  onBackground = TextPrimaryLight,
  surface = SurfaceLowestLight,
  onSurface = TextPrimaryLight,
  surfaceVariant = SurfaceVariantLight,
  onSurfaceVariant = TextSecondaryLight,
  surfaceContainerLowest = SurfaceLowestLight,
  surfaceContainerLow = SurfaceLowLight,
  surfaceContainer = SurfaceContainerLight,
  surfaceContainerHigh = SurfaceHighLight,
  surfaceContainerHighest = SurfaceHighestLight,
  outline = OutlineLight,
  outlineVariant = OutlineVariantLight,
  error = ExpenseRed,
  onError = Color.White,
  errorContainer = ExpenseContainerLight,
  onErrorContainer = Color(0xFF410E0B),
)

private val DarkColorScheme = darkColorScheme(
  primary = M3PrimaryDark,
  onPrimary = M3OnPrimaryDark,
  primaryContainer = M3PrimaryContainerDark,
  onPrimaryContainer = M3OnPrimaryContainerDark,
  secondary = M3SecondaryDark,
  onSecondary = Color(0xFF1E293B),
  secondaryContainer = M3SecondaryContainerDark,
  onSecondaryContainer = M3OnSecondaryContainerDark,
  tertiary = SavingsTealBright,
  onTertiary = Color(0xFF003737),
  tertiaryContainer = SavingsContainerDark,
  onTertiaryContainer = Color(0xFFB5F0F0),
  background = CanvasDark,
  onBackground = TextPrimaryDark,
  surface = SurfaceLowDark,
  onSurface = TextPrimaryDark,
  surfaceVariant = SurfaceVariantDark,
  onSurfaceVariant = TextSecondaryDark,
  surfaceContainerLowest = SurfaceLowestDark,
  surfaceContainerLow = SurfaceLowDark,
  surfaceContainer = SurfaceContainerDark,
  surfaceContainerHigh = SurfaceHighDark,
  surfaceContainerHighest = SurfaceHighestDark,
  outline = OutlineDark,
  outlineVariant = OutlineVariantDark,
  error = ExpenseRedBright,
  onError = Color(0xFF601410),
  errorContainer = ExpenseContainerDark,
  onErrorContainer = Color(0xFFF9DEDC),
)

private val AppShapes = Shapes(
  small = RoundedCornerShape(10.dp),
  medium = RoundedCornerShape(16.dp),
  large = RoundedCornerShape(20.dp),
  extraLarge = RoundedCornerShape(28.dp),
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
        onPrimary = Color(0xFF003915),
        primaryContainer = IncomeContainerDark,
        onPrimaryContainer = Color(0xFFB7F3C9),
      )
    } else {
      baseScheme.copy(
        primary = IncomeGreen,
        onPrimary = Color.White,
        primaryContainer = IncomeContainerLight,
        onPrimaryContainer = Color(0xFF00210B),
      )
    }
  } else {
    baseScheme
  }
  val baseSemantic = if (darkTheme) DarkSemantic else LightSemantic
  val semantic = if (useEmerald) {
    if (darkTheme) {
      baseSemantic.copy(heroStart = Color(0xFF0F3520), heroEnd = Color(0xFF1A4B30))
    } else {
      baseSemantic.copy(heroStart = Color(0xFF115E29), heroEnd = Color(0xFF1A7A38))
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
