package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.localization.LocalStrings
import com.example.data.local.LookupItemEntity
import com.example.data.local.TagEntity
import com.example.ui.components.EmptyStateView
import com.example.ui.components.MiuiCard
import com.example.ui.state.MainUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LookupManagerScreen(
  title: String,
  lookupType: String, // PAYEE, PAYER, PAYMENT_METHOD, STATUS, or TAG
  state: MainUiState,
  onBack: () -> Unit,
  onSaveLookup: (LookupItemEntity) -> Unit,
  onDeleteLookup: (String) -> Unit,
  onSaveTag: (String) -> Unit,
  onDeleteTag: (String) -> Unit,
) {
  val strings = LocalStrings.current
  var newItemName by remember { mutableStateOf("") }
  var addError by remember { mutableStateOf<String?>(null) }
  var editingItem by remember { mutableStateOf<LookupItemEntity?>(null) }
  var pendingDeleteTag by remember { mutableStateOf<TagEntity?>(null) }
  var pendingDeleteLookup by remember { mutableStateOf<LookupItemEntity?>(null) }

  val isTagMode = lookupType == "TAG"
  val lookupList = remember(state.lookupItems, lookupType) {
    state.lookupItems.filter { it.type == lookupType }
  }
  val tagList = state.tags

  SubScreenScaffold(title = title, onBack = onBack) { pad ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(pad)
        .background(MaterialTheme.colorScheme.background)
        .padding(horizontal = 16.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
          OutlinedTextField(
            value = newItemName,
            onValueChange = { newItemName = it; addError = null },
            placeholder = { Text(if (state.isBn) "নতুন নাম লিখুন..." else "Add new $title item...") },
            isError = addError != null,
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f).testTag("lookup_input"),
          )
          Button(
            onClick = {
              val clean = newItemName.trim()
              if (clean.isEmpty()) {
                addError = if (state.isBn) "অনুগ্রহ করে একটি নাম লিখুন।" else "Please enter a name."
              } else {
                addError = null
                if (isTagMode) {
                  onSaveTag(clean)
                } else {
                  onSaveLookup(LookupItemEntity(type = lookupType, name = clean, sortOrder = lookupList.size + 1))
                }
                newItemName = ""
              }
            },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.heightIn(min = 52.dp).testTag("lookup_add_button"),
          ) {
            Icon(Icons.Rounded.Add, contentDescription = strings.add)
          }
        }
        addError?.let { msg ->
          Text(
            text = msg,
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(start = 4.dp),
          )
        }
      }

      val isEmpty = if (isTagMode) tagList.isEmpty() else lookupList.isEmpty()
      if (isEmpty) {
        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
          EmptyStateView(
            icon = if (isTagMode) Icons.Rounded.Tag else Icons.Rounded.ListAlt,
            title = if (state.isBn) "কোনো তালিকা আইটেম নেই" else "No items yet",
            subtitle = if (state.isBn) "উপরের বক্সে নাম লিখে নতুন আইটেম যোগ করুন।" else "Enter a name above to add your first item.",
          )
        }
      } else LazyColumn(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
      ) {
        if (isTagMode) {
          items(tagList, key = { it.id }) { tag: TagEntity ->
            MiuiCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
              Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Tag, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                Text(tag.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                IconButton(onClick = { pendingDeleteTag = tag }) {
                  Icon(Icons.Rounded.DeleteOutline, contentDescription = strings.delete, tint = MaterialTheme.colorScheme.error)
                }
              }
            }
          }
        } else {
          items(lookupList, key = { it.id }) { item ->
            MiuiCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) {
              Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    item.name,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = if (item.isActive) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  if (!item.isActive) {
                    Text(strings.archived, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                  }
                }
                IconButton(onClick = { editingItem = item }) {
                  Icon(Icons.Rounded.Edit, contentDescription = strings.edit)
                }
                IconButton(onClick = { onSaveLookup(item.copy(isActive = !item.isActive)) }) {
                  Icon(
                    if (item.isActive) Icons.Rounded.Archive else Icons.Rounded.Unarchive,
                    contentDescription = if (item.isActive) strings.archived else strings.active,
                  )
                }
                IconButton(onClick = { pendingDeleteLookup = item }) {
                  Icon(Icons.Rounded.DeleteOutline, contentDescription = strings.delete, tint = MaterialTheme.colorScheme.error)
                }
              }
            }
          }
        }
      }
    }
  }

  editingItem?.let { item ->
    var editedName by remember(item.id) { mutableStateOf(item.name) }
    var editError by remember(item.id) { mutableStateOf<String?>(null) }
    AlertDialog(
      onDismissRequest = { editingItem = null },
      title = { Text(strings.edit) },
      text = {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
          OutlinedTextField(
            value = editedName,
            onValueChange = { editedName = it; editError = null },
            isError = editError != null,
            supportingText = editError?.let { msg -> { Text(msg) } },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      },
      confirmButton = {
        Button(onClick = {
          val clean = editedName.trim()
          if (clean.isEmpty()) {
            editError = if (state.isBn) "নাম খালি রাখা যাবে না।" else "Name cannot be empty."
            return@Button
          }
          onSaveLookup(item.copy(name = clean))
          editingItem = null
        }) { Text(strings.save) }
      },
      dismissButton = {
        TextButton(onClick = { editingItem = null }) { Text(strings.cancel) }
      },
    )
  }

  pendingDeleteTag?.let { tag ->
    AlertDialog(
      onDismissRequest = { pendingDeleteTag = null },
      title = { Text(strings.delete) },
      text = {
        Text(
          if (state.isBn) "\"${tag.name}\" ট্যাগটি মুছে ফেলতে চান?"
          else "Delete tag \"${tag.name}\"?",
        )
      },
      confirmButton = {
        TextButton(
          onClick = { onDeleteTag(tag.id); pendingDeleteTag = null },
          colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
        ) { Text(strings.delete) }
      },
      dismissButton = {
        TextButton(onClick = { pendingDeleteTag = null }) { Text(strings.cancel) }
      },
    )
  }

  pendingDeleteLookup?.let { item ->
    AlertDialog(
      onDismissRequest = { pendingDeleteLookup = null },
      title = { Text(strings.delete) },
      text = {
        Text(
          if (state.isBn) "\"${item.name}\" মুছে ফেলতে চান?"
          else "Delete \"${item.name}\"?",
        )
      },
      confirmButton = {
        TextButton(
          onClick = { onDeleteLookup(item.id); pendingDeleteLookup = null },
          colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
        ) { Text(strings.delete) }
      },
      dismissButton = {
        TextButton(onClick = { pendingDeleteLookup = null }) { Text(strings.cancel) }
      },
    )
  }
}
