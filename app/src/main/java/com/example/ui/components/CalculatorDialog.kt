package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.core.localization.LocalStrings
import com.example.domain.util.CalculatorEvaluator

/**
 * Compact in-app arithmetic keypad modal for Transaction Amount and Tax inputs.
 */
@Composable
fun CalculatorDialog(
  initialValue: String,
  onDismiss: () -> Unit,
  onApply: (String) -> Unit,
) {
  val strings = LocalStrings.current
  var expression by remember { mutableStateOf(initialValue.ifBlank { "" }) }
  var showInvalidError by remember { mutableStateOf(false) }
  val errorLabel = if (strings.isBn) "ত্রুটি" else "Error"
  val livePreview = remember(expression, errorLabel) {
    if (expression.isBlank()) "" else CalculatorEvaluator.formatResult(expression) ?: errorLabel
  }

  Dialog(onDismissRequest = onDismiss) {
    Surface(
      shape = RoundedCornerShape(22.dp),
      color = MaterialTheme.colorScheme.surface,
      tonalElevation = 6.dp,
      modifier = Modifier.fillMaxWidth().testTag("calculator_dialog"),
    ) {
      Column(
        modifier = Modifier
          .verticalScroll(rememberScrollState())
          .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(strings.calculatorTitle, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))

        Surface(
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.End,
          ) {
            Text(
              text = expression.ifBlank { "0" },
              style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
              textAlign = TextAlign.End,
              maxLines = 2,
            )
            if (livePreview.isNotEmpty() && livePreview != expression) {
              Text(
                text = "= $livePreview",
                style = MaterialTheme.typography.bodyMedium,
                color = if (livePreview == errorLabel) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
              )
            }
            if (showInvalidError) {
              Text(
                text = if (strings.isBn) "সঠিক হিসাব লিখুন" else "Please enter a valid expression",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
              )
            }
          }
        }

        val rows = listOf(
          listOf("C", "⌫", "%", "÷"),
          listOf("7", "8", "9", "×"),
          listOf("4", "5", "6", "−"),
          listOf("1", "2", "3", "+"),
          listOf("00", "0", ".", "="),
        )

        rows.forEach { row ->
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { key ->
              val isOp = key in setOf("÷", "×", "−", "+", "%")
              val isEq = key == "="
              val isClear = key == "C" || key == "⌫"
              val bgColor = when {
                isEq -> MaterialTheme.colorScheme.primary
                isOp -> MaterialTheme.colorScheme.primaryContainer
                isClear -> MaterialTheme.colorScheme.errorContainer
                else -> MaterialTheme.colorScheme.surfaceVariant
              }
              val fgColor = when {
                isEq -> MaterialTheme.colorScheme.onPrimary
                isOp -> MaterialTheme.colorScheme.onPrimaryContainer
                isClear -> MaterialTheme.colorScheme.onErrorContainer
                else -> MaterialTheme.colorScheme.onSurface
              }
              Surface(
                onClick = {
                  showInvalidError = false
                  when (key) {
                    "C" -> expression = ""
                    "⌫" -> if (expression.isNotEmpty()) expression = expression.dropLast(1)
                    "=" -> {
                      CalculatorEvaluator.formatResult(expression)?.let { expression = it }
                        ?: run { showInvalidError = true }
                    }
                    else -> expression += key
                  }
                },
                shape = RoundedCornerShape(12.dp),
                color = bgColor,
                modifier = Modifier.weight(1f).height(48.dp).testTag("calc_key_$key"),
              ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                  Text(key, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = fgColor)
                }
              }
            }
          }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
            Text(strings.cancel)
          }
          Button(
            onClick = {
              if (expression.isBlank()) {
                onDismiss()
                return@Button
              }
              val res = CalculatorEvaluator.formatResult(expression)
              if (res == null || res == "Error") {
                showInvalidError = true
              } else {
                onApply(res)
                onDismiss()
              }
            },
            modifier = Modifier.weight(1f).testTag("calculator_apply_button"),
          ) {
            Text(strings.okLabel)
          }
        }
      }
    }
  }
}
