package io.github.barmy49.geogrocer.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import io.github.barmy49.geogrocer.R
import io.github.barmy49.geogrocer.SavedStore
import io.github.barmy49.geogrocer.core.StoreFile

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoresScreen(
    stores: List<SavedStore>,
    activeId: String?,
    snackbar: SnackbarHostState,
    onBack: () -> Unit,
    onSelect: (String) -> Unit,
    onCreate: () -> Unit,
    onImport: () -> Unit,
    onEdit: (SavedStore) -> Unit,
    onCopy: (SavedStore) -> Unit,
    onSave: (SavedStore, Uri) -> Unit,
    onRemove: (SavedStore) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.stores), style = MaterialTheme.typography.headlineMedium) },
                navigationIcon = { IconButton(onBack) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back)) } },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = TagYellow,
                    titleContentColor = TagInk,
                    navigationIconContentColor = TagInk,
                ),
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            Column(
                Modifier
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(16.dp),
                Arrangement.spacedBy(8.dp),
            ) {
                val button = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                Button(onCreate, button) { Text(stringResource(R.string.store_create)) }
                OutlinedButton(onImport, button) { Text(stringResource(R.string.import_store)) }
            }
        },
    ) { padding ->
        LazyColumn(contentPadding = padding) {
            items(stores, key = { it.file.id.orEmpty() }) { store ->
                StoreRow(
                    store,
                    store.file.id == activeId,
                    onSelect = { onSelect(store.file.id.orEmpty()) },
                    onEdit = { onEdit(store) },
                    onCopy = { onCopy(store) },
                    onSave = { onSave(store, it) },
                    onRemove = { onRemove(store) },
                )
            }
            item {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 20.dp), Arrangement.spacedBy(12.dp)) {
                    val link = TextLinkStyles(SpanStyle(textDecoration = TextDecoration.Underline))
                    for (note in listOf(AnnotatedString(stringResource(R.string.stores_help)), AnnotatedString.fromHtml(stringResource(R.string.credit), link))) {
                        Text(note, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun StoreRow(
    store: SavedStore,
    active: Boolean,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onCopy: () -> Unit,
    onSave: (Uri) -> Unit,
    onRemove: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> uri?.let(onSave) }
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(active, role = Role.RadioButton, onClick = onSelect)
            .padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(active, onClick = null)
        Column(
            Modifier
                .weight(1f)
                .padding(start = 16.dp),
        ) {
            Text(store.file.name.orEmpty(), style = MaterialTheme.typography.titleLarge)
            store.file.address?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            Text(storeSummary(store.file), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
        Box {
            IconButton({ menu = true }) { Icon(painterResource(R.drawable.ic_more), stringResource(R.string.more)) }
            DropdownMenu(menu, { menu = false }) {
                DropdownMenuItem(
                    { Text(stringResource(R.string.store_edit)) },
                    {
                        menu = false
                        onEdit()
                    },
                )
                DropdownMenuItem(
                    { Text(stringResource(R.string.store_copy)) },
                    {
                        menu = false
                        onCopy()
                    },
                )
                DropdownMenuItem(
                    { Text(stringResource(R.string.store_save)) },
                    {
                        menu = false
                        saver.launch("${store.file.id}.json")
                    },
                )
                DropdownMenuItem(
                    { Text(stringResource(R.string.store_remove)) },
                    {
                        menu = false
                        onRemove()
                    },
                )
            }
        }
    }
}

@Composable
internal fun storeSummary(file: StoreFile): String =
    pluralStringResource(R.plurals.sections, file.sections.size, file.sections.size) + stringResource(R.string.separator) +
        stringResource(if (file.map != null) R.string.with_plan else R.string.without_plan)
