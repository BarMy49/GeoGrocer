package io.github.barmy49.geogrocer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.barmy49.geogrocer.R
import io.github.barmy49.geogrocer.core.Catalog
import io.github.barmy49.geogrocer.core.Category
import io.github.barmy49.geogrocer.core.StoreDraft
import io.github.barmy49.geogrocer.core.StoreFile.SectionEntry
import io.github.barmy49.geogrocer.core.adding
import io.github.barmy49.geogrocer.core.includes
import io.github.barmy49.geogrocer.core.removing
import kotlinx.serialization.json.Json

private val sectionSaver = Saver<SectionEntry, String>({ Json.encodeToString(it) }, { Json.decodeFromString(it) })

/**
 * The name of a section and what is in it. Changes are made on closing, because half a name can already
 * mean something: "Ser" is cheese on the way to "Serwetki".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SectionSheet(
    draft: StoreDraft,
    saved: SectionEntry,
    onChange: (SectionEntry, List<String>) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    val language = shownLanguage()
    val id = saved.id.orEmpty()
    var section by rememberSaveable(id, stateSaver = sectionSaver) { mutableStateOf(saved) }
    var name by rememberSaveable(id) { mutableStateOf(saved.nameIn(language)) }
    var products by rememberSaveable(id) { mutableStateOf(draft.productsIn(id)) }
    var product by rememberSaveable(id) { mutableStateOf("") }
    var open by rememberSaveable(id) { mutableStateOf<String?>(null) }

    fun addProduct() {
        val new = product.trim().lowercase()
        if (new.isNotEmpty() && new !in products) products = products + new
        product = ""
    }
    val close = {
        addProduct()
        if (section != saved || products != draft.productsIn(id)) onChange(section, products)
        onDismiss()
    }

    ModalBottomSheet(onDismissRequest = close, sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))) {
        LazyColumn {
            item {
                Row(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        name,
                        {
                            name = it
                            if (it.isNotBlank()) section = draft.named(section, it.trim(), language)
                        },
                        Modifier.weight(1f),
                        label = { Text(stringResource(R.string.section_name)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    )
                    OutlinedTextField(
                        section.aisle.orEmpty(),
                        { section = section.copy(aisle = it.ifBlank { null }) },
                        Modifier.width(104.dp),
                        label = { Text(stringResource(R.string.section_aisle)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    )
                }
            }
            item {
                SectionTitle(stringResource(R.string.section_contents), stringResource(R.string.section_contents_body))
                Contents(
                    draft,
                    section,
                    products,
                    language,
                    onRemoveCategory = { section = section.copy(stocks = section.stocks - it) },
                    onRemoveProduct = { products = products - it },
                )
            }
            item {
                OutlinedTextField(
                    product,
                    { product = it },
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    label = { Text(stringResource(R.string.section_product)) },
                    trailingIcon = { IconButton(::addProduct, enabled = product.isNotBlank()) { Icon(painterResource(R.drawable.ic_add), stringResource(R.string.section_product_add)) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { addProduct() }),
                )
            }
            item { SectionTitle(stringResource(R.string.section_categories)) }
            for (group in Catalog.children(null)) {
                val rows = if (open == group.id) below(group) else listOf(group to 0)
                items(rows, key = { it.first.id }) { (category, depth) ->
                    CategoryRow(
                        category,
                        depth,
                        section.stocks,
                        language,
                        expanded = (open == group.id).takeIf { depth == 0 && Catalog.children(group.id).isNotEmpty() },
                        onExpand = { open = if (open == group.id) null else group.id },
                        onChange = { section = section.copy(stocks = it) },
                    )
                }
            }
            item {
                TextButton(
                    {
                        onRemove()
                        onDismiss()
                    },
                    Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                ) { Text(stringResource(R.string.section_remove), color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}

/** A category and everything in it, with how deep it is. */
private fun below(category: Category, depth: Int = 0): List<Pair<Category, Int>> =
    listOf(category to depth) + Catalog.children(category.id).flatMap { below(it, depth + 1) }

@Composable
private fun Contents(
    draft: StoreDraft,
    section: SectionEntry,
    products: List<String>,
    language: String,
    onRemoveCategory: (String) -> Unit,
    onRemoveProduct: (String) -> Unit,
) {
    Column(Modifier.padding(horizontal = 16.dp)) {
        if (section.stocks.isEmpty() && products.isEmpty()) Text(stringResource(R.string.section_nothing), style = MaterialTheme.typography.bodyLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (category in section.stocks.mapNotNull(Catalog::get)) {
                Removable(category.labelIn(language)) { onRemoveCategory(category.id) }
            }
            for (product in products) Removable(product) { onRemoveProduct(product) }
        }
        for (category in section.stocks.mapNotNull(Catalog::get)) {
            val others = draft.alsoStocking(category.id, section.id).ifEmpty { continue }
            Text(
                stringResource(R.string.section_also, category.labelIn(language), others.joinToString { it.nameIn(language) }),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun Removable(label: String, onRemove: () -> Unit) {
    InputChip(
        selected = true,
        onClick = onRemove,
        label = { Text(label) },
        trailingIcon = { Icon(painterResource(R.drawable.ic_close), stringResource(R.string.section_take_out), Modifier.size(18.dp)) },
    )
}

/** [expanded] is null for categories that have nothing to unfold. */
@Composable
private fun CategoryRow(
    category: Category,
    depth: Int,
    stocks: List<String>,
    language: String,
    expanded: Boolean?,
    onExpand: () -> Unit,
    onChange: (List<String>) -> Unit,
) {
    val state = when {
        stocks.includes(category.id) -> ToggleableState.On
        stocks.any { category.id in Catalog.lineage(it) } -> ToggleableState.Indeterminate
        else -> ToggleableState.Off
    }
    val toggled = if (state == ToggleableState.On) stocks.removing(category.id) else stocks.adding(category.id)
    // Some parts cannot be taken out of a whole.
    val enabled = toggled != stocks
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .weight(1f)
                .triStateToggleable(state, enabled = enabled, role = Role.Checkbox) { onChange(toggled) }
                .heightIn(min = 52.dp)
                .padding(start = 16.dp + 28.dp * depth, end = 8.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TriStateCheckbox(state, onClick = null, enabled = enabled)
            Column(Modifier.padding(start = 16.dp)) {
                Text(category.labelIn(language), style = MaterialTheme.typography.bodyLarge)
                val examples = Catalog.children(category.id).takeIf { it.size > 1 }?.map { it.labelIn(language) } ?: category.examplesIn(language)
                if (examples.isNotEmpty()) {
                    Text(
                        examples.joinToString(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
        if (expanded != null) {
            IconButton(onExpand) {
                val action = stringResource(if (expanded) R.string.section_fold else R.string.section_unfold, category.labelIn(language))
                Icon(painterResource(R.drawable.ic_expand), action, Modifier.rotate(if (expanded) 180f else 0f))
            }
        }
    }
}
