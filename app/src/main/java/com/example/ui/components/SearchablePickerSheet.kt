package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.localization.LocalStrings
import com.example.ui.theme.FinanceTheme

data class PickerOption(
  val id: String,
  val title: String,
  val subtitle: String? = null,
  val isClearOption: Boolean = false,
)

@Composable
fun PickerField(
  value: String,
  placeholder: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  testTag: String? = null,
) {
  val colors = FinanceTheme.colors
  val containerColor = if (enabled) {
    MaterialTheme.colorScheme.surface
  } else {
    colors.fillSecondary.copy(alpha = 0.5f)
  }
  val borderColor = if (enabled) colors.separator else colors.separator.copy(alpha = 0.35f)
  val textColor = when {
    !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
    value.isBlank() -> MaterialTheme.colorScheme.onSurfaceVariant
    else -> MaterialTheme.colorScheme.onSurface
  }

  Surface(
    onClick = onClick,
    enabled = enabled,
    shape = RoundedCornerShape(10.dp),
    color = containerColor,
    border = BorderStroke(0.8.dp, borderColor),
    modifier = modifier
      .heightIn(min = 48.dp)
      .let { if (testTag != null) it.testTag(testTag) else it },
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = value.ifBlank { placeholder },
        style = MaterialTheme.typography.bodyMedium,
        color = textColor,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      Spacer(Modifier.width(6.dp))
      Icon(
        imageVector = Icons.Rounded.UnfoldMore,
        contentDescription = null,
        tint = if (enabled) colors.chevronTint else colors.chevronTint.copy(alpha = 0.45f),
        modifier = Modifier.size(18.dp),
      )
    }
  }
}

@Composable
private fun IosSheetSearchBar(
  query: String,
  onQueryChange: (String) -> Unit,
  placeholder: String,
  clearContentDescription: String,
  inputTestTag: String,
) {
  TextField(
    value = query,
    onValueChange = onQueryChange,
    placeholder = { Text(placeholder) },
    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
    trailingIcon = {
      if (query.isNotEmpty()) {
        IconButton(onClick = { onQueryChange("") }) {
          Icon(Icons.Rounded.Cancel, contentDescription = clearContentDescription, modifier = Modifier.size(18.dp))
        }
      }
    },
    singleLine = true,
    shape = RoundedCornerShape(12.dp),
    colors = TextFieldDefaults.colors(
      focusedContainerColor = FinanceTheme.colors.fillSecondary,
      unfocusedContainerColor = FinanceTheme.colors.fillSecondary,
      focusedIndicatorColor = Color.Transparent,
      unfocusedIndicatorColor = Color.Transparent,
      disabledIndicatorColor = Color.Transparent,
    ),
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 4.dp)
      .testTag(inputTestTag),
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SingleSelectPickerSheet(
  title: String,
  options: List<PickerOption>,
  selectedId: String?,
  onSelect: (PickerOption) -> Unit,
  onDismiss: () -> Unit,
  searchPlaceholder: String? = null,
  allowCustomEntry: Boolean = false,
  onCustomEntry: ((String) -> Unit)? = null,
  sheetTestTag: String = "single_picker_sheet",
) {
  val strings = LocalStrings.current
  var query by remember { mutableStateOf("") }

  val filtered = remember(options, query) {
    val q = query.trim()
    if (q.isEmpty()) options
    else options.filter {
      it.isClearOption ||
        it.title.contains(q, ignoreCase = true) ||
        (it.subtitle?.contains(q, ignoreCase = true) == true)
    }
  }

  val trimmedQuery = query.trim()
  val showCustomRow = allowCustomEntry &&
    onCustomEntry != null &&
    trimmedQuery.isNotEmpty() &&
    options.none { !it.isClearOption && it.title.equals(trimmedQuery, ignoreCase = true) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor = MaterialTheme.colorScheme.background,
    dragHandle = { IosGrabberHandle() },
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(max = 580.dp)
        .navigationBarsPadding()
        .imePadding()
        .testTag(sheetTestTag),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(start = 16.dp, end = 8.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
          modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onDismiss) {
          Text(strings.close, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
        }
      }

      IosSheetSearchBar(
        query = query,
        onQueryChange = { query = it },
        placeholder = searchPlaceholder ?: strings.searchOptions,
        clearContentDescription = strings.clearSelection,
        inputTestTag = "picker_search_input",
      )

      Spacer(Modifier.height(8.dp))

      val selectableMatches = filtered.filterNot { it.isClearOption }
      if (selectableMatches.isEmpty() && !showCustomRow && filtered.isEmpty()) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 32.dp, horizontal = 24.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Icon(
            Icons.Rounded.SearchOff,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(36.dp),
          )
          Spacer(Modifier.height(8.dp))
          Text(
            strings.noMatchingOptions,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      } else {
        LazyColumn(
          modifier = Modifier.weight(1f, fill = false).fillMaxWidth(),
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          if (showCustomRow) {
            item(key = "_custom_entry") {
              Surface(
                onClick = {
                  onCustomEntry?.invoke(trimmedQuery)
                  onDismiss()
                },
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
                modifier = Modifier
                  .fillMaxWidth()
                  .heightIn(min = 50.dp)
                  .testTag("picker_custom_entry_row"),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Icon(
                    Icons.Rounded.AddCircleOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                  )
                  Text(
                    "${strings.useCustomValue}: \"$trimmedQuery\"",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.weight(1f),
                  )
                }
              }
            }
          }

          items(filtered, key = { it.id }) { option ->
            val isSelected = selectedId != null && option.id == selectedId
            Surface(
              onClick = {
                onSelect(option)
                onDismiss()
              },
              shape = RoundedCornerShape(12.dp),
              color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surface,
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = option.title,
                    style = MaterialTheme.typography.bodyMedium.copy(
                      fontWeight = if (isSelected || option.isClearOption) FontWeight.SemiBold else FontWeight.Normal,
                    ),
                    color = when {
                      option.isClearOption -> MaterialTheme.colorScheme.onSurfaceVariant
                      isSelected -> MaterialTheme.colorScheme.primary
                      else -> MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  if (!option.subtitle.isNullOrBlank()) {
                    Text(
                      text = option.subtitle,
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
                if (isSelected) {
                  Spacer(Modifier.width(8.dp))
                  Icon(
                    Icons.Rounded.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                  )
                }
              }
            }
          }
          if (selectableMatches.isEmpty() && !showCustomRow) {
            item(key = "_empty_hint") {
              Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  strings.noMatchingOptions,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      }
      Spacer(Modifier.height(10.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MultiSelectPickerSheet(
  title: String,
  options: List<String>,
  selectedItems: Set<String>,
  onConfirm: (Set<String>) -> Unit,
  onDismiss: () -> Unit,
  allowCustomEntry: Boolean = true,
  sheetTestTag: String = "multi_picker_sheet",
) {
  val strings = LocalStrings.current
  var query by remember { mutableStateOf("") }
  var currentSelection by remember(selectedItems) { mutableStateOf(selectedItems.toMutableSet()) }
  var customAdded by remember { mutableStateOf(setOf<String>()) }

  val combinedOptions = remember(options, customAdded, selectedItems) {
    (options + customAdded + selectedItems).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
  }
  val filtered = remember(combinedOptions, query) {
    val q = query.trim()
    if (q.isEmpty()) combinedOptions
    else combinedOptions.filter { it.contains(q, ignoreCase = true) }
  }
  val trimmedQuery = query.trim()
  val showCustomRow = allowCustomEntry &&
    trimmedQuery.isNotEmpty() &&
    combinedOptions.none { it.equals(trimmedQuery, ignoreCase = true) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor = MaterialTheme.colorScheme.background,
    dragHandle = { IosGrabberHandle() },
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(max = 590.dp)
        .navigationBarsPadding()
        .imePadding()
        .testTag(sheetTestTag),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(start = 16.dp, end = 8.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
          modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onDismiss) {
          Text(strings.close, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
        }
      }

      IosSheetSearchBar(
        query = query,
        onQueryChange = { query = it },
        placeholder = strings.searchOptions,
        clearContentDescription = strings.clearSelection,
        inputTestTag = "multi_picker_search_input",
      )

      Spacer(Modifier.height(6.dp))

      LazyColumn(
        modifier = Modifier.weight(1f, fill = false).fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        if (showCustomRow) {
          item(key = "_add_custom_tag") {
            Surface(
              onClick = {
                customAdded = customAdded + trimmedQuery
                currentSelection = (currentSelection + trimmedQuery).toMutableSet()
                query = ""
              },
              shape = RoundedCornerShape(12.dp),
              color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Icon(Icons.Rounded.AddCircleOutline, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                  "${strings.add}: \"$trimmedQuery\"",
                  style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                  color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
              }
            }
          }
        }

        if (filtered.isEmpty() && !showCustomRow) {
          item(key = "_empty") {
            Box(
              modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                strings.noMatchingOptions,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        } else {
          items(filtered, key = { it }) { item ->
            val checked = item in currentSelection
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = MaterialTheme.colorScheme.surface,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .heightIn(min = 48.dp)
                  .clickable {
                    currentSelection = if (checked) {
                      (currentSelection - item).toMutableSet()
                    } else {
                      (currentSelection + item).toMutableSet()
                    }
                  }
                  .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Checkbox(
                  checked = checked,
                  onCheckedChange = { isNowChecked ->
                    currentSelection = if (isNowChecked) {
                      (currentSelection + item).toMutableSet()
                    } else {
                      (currentSelection - item).toMutableSet()
                    }
                  },
                )
                Spacer(Modifier.width(6.dp))
                Text(
                  text = item,
                  style = MaterialTheme.typography.bodyMedium,
                  modifier = Modifier.weight(1f),
                )
              }
            }
          }
        }
      }

      IosHairlineDivider()
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        TextButton(
          onClick = { currentSelection = mutableSetOf() },
          enabled = currentSelection.isNotEmpty(),
        ) {
          Text(strings.clearSelection)
        }
        Button(
          onClick = {
            onConfirm(currentSelection.toSet())
            onDismiss()
          },
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.heightIn(min = 48.dp).testTag("multi_picker_done_button"),
        ) {
          Text("${strings.done} (${currentSelection.size})")
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MultiSelectOptionPickerSheet(
  title: String,
  options: List<PickerOption>,
  selectedIds: Set<String>,
  onConfirm: (Set<String>) -> Unit,
  onDismiss: () -> Unit,
  sheetTestTag: String = "multi_option_picker_sheet",
) {
  val strings = LocalStrings.current
  var query by remember { mutableStateOf("") }
  var currentSelection by remember(selectedIds) { mutableStateOf(selectedIds.toSet()) }

  val filtered = remember(options, query) {
    val q = query.trim()
    if (q.isEmpty()) options
    else options.filter {
      it.title.contains(q, ignoreCase = true) ||
        (it.subtitle?.contains(q, ignoreCase = true) == true)
    }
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
        .heightIn(max = 590.dp)
        .navigationBarsPadding()
        .imePadding()
        .testTag(sheetTestTag),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(start = 16.dp, end = 8.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
          modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onDismiss) {
          Text(strings.close, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
        }
      }

      IosSheetSearchBar(
        query = query,
        onQueryChange = { query = it },
        placeholder = strings.searchOptions,
        clearContentDescription = strings.clearSelection,
        inputTestTag = "multi_option_search_input",
      )

      Spacer(Modifier.height(6.dp))

      if (filtered.isEmpty()) {
        Box(
          modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            strings.noMatchingOptions,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      } else {
        LazyColumn(
          modifier = Modifier.weight(1f, fill = false).fillMaxWidth(),
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          items(filtered, key = { it.id }) { opt ->
            val checked = opt.id in currentSelection
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = MaterialTheme.colorScheme.surface,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .heightIn(min = 48.dp)
                  .clickable {
                    currentSelection = if (checked) currentSelection - opt.id else currentSelection + opt.id
                  }
                  .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Checkbox(
                  checked = checked,
                  onCheckedChange = { isNowChecked ->
                    currentSelection = if (isNowChecked) currentSelection + opt.id else currentSelection - opt.id
                  },
                )
                Spacer(Modifier.width(6.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = opt.title,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  if (!opt.subtitle.isNullOrBlank()) {
                    Text(
                      text = opt.subtitle,
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
              }
            }
          }
        }
      }

      IosHairlineDivider()
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        TextButton(
          onClick = { currentSelection = emptySet() },
          enabled = currentSelection.isNotEmpty(),
        ) {
          Text(strings.clearSelection)
        }
        Button(
          onClick = {
            onConfirm(currentSelection)
            onDismiss()
          },
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.heightIn(min = 48.dp).testTag("multi_option_done_button"),
        ) {
          Text("${strings.done} (${currentSelection.size})")
        }
      }
    }
  }
}
