package io.github.barmy49.geogrocer.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.barmy49.geogrocer.R
import io.github.barmy49.geogrocer.core.ShoppingItem
import io.github.barmy49.geogrocer.core.Store

/** Rename an item, say where it is in this store, or remove it. A new name is saved on closing. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemSheet(
    item: ShoppingItem,
    store: Store?,
    currentSectionId: String?,
    onRename: (String) -> Unit,
    onPlace: (text: String, sectionId: String) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    var text by rememberSaveable(item.id) { mutableStateOf(item.text) }
    val close = {
        if (text.trim() != item.text) onRename(text)
        onDismiss()
    }
    val language = shownLanguage()
    ModalBottomSheet(onDismissRequest = close) {
        LazyColumn {
            item {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    label = { Text(stringResource(R.string.item_title)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { close() }),
                )
            }
            item {
                TextButton(
                    {
                        onRemove()
                        onDismiss()
                    },
                    Modifier.padding(horizontal = 4.dp),
                ) { Text(stringResource(R.string.item_remove), color = MaterialTheme.colorScheme.error) }
            }
            if (store != null) {
                item {
                    Text(
                        stringResource(R.string.item_where, store.name),
                        Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
                items(store.sections, key = { it.id }) { section ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .selectable(section.id == currentSectionId, role = Role.RadioButton) {
                                onPlace(text.ifBlank { item.text }, section.id)
                                close()
                            }
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(section.id == currentSectionId, onClick = null)
                        Text(
                            section.nameIn(language),
                            Modifier
                                .weight(1f)
                                .padding(start = 16.dp),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        section.aisle?.let {
                            Text(stringResource(R.string.aisle, it), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}
