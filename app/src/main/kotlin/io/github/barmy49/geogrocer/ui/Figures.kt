package io.github.barmy49.geogrocer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** Labels with a big number each, as many side by side as fit. */
@Composable
internal fun Figures(figures: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    FlowRow(modifier, Arrangement.spacedBy(28.dp), Arrangement.spacedBy(12.dp)) {
        for ((label, value) in figures) {
            Column(Modifier.semantics(mergeDescendants = true) {}) {
                Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                Text(value, style = MaterialTheme.typography.headlineLarge)
            }
        }
    }
}

@Composable
internal fun SectionTitle(title: String, note: String? = null) {
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp)) {
        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
        note?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
    }
}
