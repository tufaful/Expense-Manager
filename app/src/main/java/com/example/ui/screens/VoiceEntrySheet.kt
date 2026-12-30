package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.localization.LocalStrings
import com.example.domain.util.ParsedVoiceEntry
import com.example.domain.util.VoiceParser
import com.example.ui.state.MainUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceEntrySheet(
  state: MainUiState,
  onDismiss: () -> Unit,
  onConfirmToEditor: (ParsedVoiceEntry) -> Unit,
) {
  val strings = LocalStrings.current
  var voiceLang by rememberSaveable { mutableStateOf(if (state.isBn) "bn-BD" else "en-US") }
  var rawText by rememberSaveable { mutableStateOf("") }
  val parsed = remember(rawText) { if (rawText.isNotBlank()) VoiceParser.parse(rawText) else null }
  var statusMsg by rememberSaveable { mutableStateOf<String?>(null) }

  val speechLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
    if (result.resultCode == Activity.RESULT_OK) {
      val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
      val best = matches?.firstOrNull().orEmpty()
      if (best.isNotBlank()) {
        rawText = best
        statusMsg = null
      }
    }
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    dragHandle = { com.example.ui.components.IosGrabberHandle() },
    containerColor = MaterialTheme.colorScheme.background,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .imePadding()
        .padding(horizontal = 16.dp)
        .padding(bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(strings.voiceReviewTitle, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
      Text(strings.voicePromptTip, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
          selected = voiceLang == "en-US",
          onClick = { voiceLang = "en-US" },
          label = { Text("English") },
          shape = RoundedCornerShape(50),
          modifier = Modifier.heightIn(min = 48.dp),
        )
        FilterChip(
          selected = voiceLang == "bn-BD",
          onClick = { voiceLang = "bn-BD" },
          label = { Text("বাংলা") },
          shape = RoundedCornerShape(50),
          modifier = Modifier.heightIn(min = 48.dp),
        )
      }

      Button(
        onClick = {
          runCatching {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
              putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
              putExtra(RecognizerIntent.EXTRA_LANGUAGE, voiceLang)
              putExtra(RecognizerIntent.EXTRA_PROMPT, strings.voicePromptTip)
            }
            speechLauncher.launch(intent)
          }.onFailure {
            statusMsg = if (state.isBn) {
              "এই ডিভাইসে ভয়েস রিকগনিশন পাওয়া যায়নি। নিচে লিখেও পার্স করতে পারবেন।"
            } else {
              "Speech recognition engine is unavailable on this device. You can type below to parse."
            }
          }
        },
        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
        shape = RoundedCornerShape(12.dp),
      ) {
        Icon(Icons.Rounded.Mic, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text(strings.startListening)
      }

      if (statusMsg != null) {
        Text(statusMsg!!, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
      }

      OutlinedTextField(
        value = rawText,
        onValueChange = { rawText = it },
        label = { Text(if (state.isBn) "লিখিত বিবরণ (সম্পাদনাযোগ্য)" else "Transcript (editable)") },
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
      )

      parsed?.let { p ->
        com.example.ui.components.IosGroupedSection(
          header = if (state.isBn) "শনাক্তকৃত তথ্য (সংরক্ষণের আগে যাচাই করুন)" else "Parsed Preview (confirm before saving)",
        ) {
          Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
              "${if (state.isBn) "ধরন" else "Type"}: ${p.type.label(state.isBn)}",
              style = MaterialTheme.typography.bodyMedium,
            )
            Text(
              "${strings.amount}: ${p.amountInput.ifEmpty { "—" }}",
              style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            )
            Text(
              "${if (state.isBn) "সম্ভাব্য ক্যাটাগরি" else "Category hint"}: ${p.categoryHint ?: "—"}",
              style = MaterialTheme.typography.bodyMedium,
            )
            if (p.accountHint != null) {
              Text(
                "${if (state.isBn) "সম্ভাব্য অ্যাকাউন্ট" else "Account hint"}: ${p.accountHint}",
                style = MaterialTheme.typography.bodyMedium,
              )
            }
            if (p.dateLabel != null) {
              Text(
                "${strings.date}: ${p.dateLabel}",
                style = MaterialTheme.typography.bodyMedium,
              )
            }
          }
        }
        Button(
          onClick = { onConfirmToEditor(p) },
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) {
          Text(strings.confirmAndEdit)
        }
      }
    }
  }
}
