package io.github.barmy49.geogrocer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import io.github.barmy49.geogrocer.R
import io.github.barmy49.geogrocer.core.RunRecord
import io.github.barmy49.geogrocer.core.Statistics

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatisticsScreen(history: List<RunRecord>, snackbar: SnackbarHostState, onBack: () -> Unit, onRemove: (RunRecord) -> Unit) {
    val statistics = remember(history) { Statistics(history) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.statistics), style = MaterialTheme.typography.headlineMedium) },
                navigationIcon = { IconButton(onBack) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back)) } },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = TagYellow,
                    titleContentColor = TagInk,
                    navigationIconContentColor = TagInk,
                ),
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        LazyColumn(contentPadding = padding) {
            if (history.isEmpty()) {
                item {
                    Column(Modifier.padding(16.dp), Arrangement.spacedBy(6.dp)) {
                        Text(stringResource(R.string.statistics_empty_title), style = MaterialTheme.typography.headlineMedium)
                        Text(stringResource(R.string.statistics_empty_body), style = MaterialTheme.typography.bodyLarge)
                    }
                }
                return@LazyColumn
            }
            item {
                Figures(
                    listOfNotNull(
                        stringResource(R.string.figure_trips) to statistics.trips.toString(),
                        stringResource(R.string.figure_items) to statistics.items.toString(),
                        statistics.millisPerItem?.let { stringResource(R.string.figure_per_item) to clock(it) },
                        stringResource(R.string.figure_total) to longTime(statistics.millis),
                        if (statistics.skipped > 0) stringResource(R.string.skipped) to statistics.skipped.toString() else null,
                        statistics.metres?.let { stringResource(R.string.figure_walked) to distance(it) },
                    ),
                    Modifier.padding(16.dp),
                )
            }
            if (statistics.bestTimes.isNotEmpty()) {
                item { SectionTitle(stringResource(R.string.best_times), stringResource(R.string.best_times_body)) }
                items(statistics.bestTimes) { best ->
                    Line(best.storeName ?: stringResource(R.string.no_store), listOf(sizeName(best.size), date(best.startedAt))) {
                        PriceClock(best.millis, MaterialTheme.typography.headlineMedium)
                    }
                }
            }
            if (statistics.favourites.isNotEmpty()) {
                item { SectionTitle(stringResource(R.string.favourites)) }
                items(statistics.favourites) { (name, count) ->
                    Line(name.replaceFirstChar(Char::titlecase)) { Text(stringResource(R.string.times, count), style = MaterialTheme.typography.titleLarge) }
                }
            }
            item { SectionTitle(stringResource(R.string.all_trips)) }
            items(history.asReversed()) { RecordRow(it) { onRemove(it) } }
        }
    }
}

@Composable
private fun RecordRow(record: RunRecord, onRemove: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val details = listOfNotNull(
        date(record.startedAt),
        pluralStringResource(R.plurals.items, record.picks.size, record.picks.size),
        if (record.skips.isNotEmpty()) stringResource(R.string.run_skipped, record.skips.size) else null,
        if (record.left > 0) stringResource(R.string.record_left, record.left) else null,
    )
    Line(record.storeName ?: stringResource(R.string.no_store), details, end = 4) {
        if (record.speedrun) Icon(painterResource(R.drawable.ic_bolt), stringResource(R.string.run_speedrun), Modifier.size(20.dp))
        Text(clock(record.millis), style = MaterialTheme.typography.titleLarge)
        Box {
            IconButton({ menu = true }) { Icon(painterResource(R.drawable.ic_more), stringResource(R.string.more)) }
            DropdownMenu(menu, { menu = false }) {
                DropdownMenuItem(
                    { Text(stringResource(R.string.record_remove)) },
                    {
                        menu = false
                        onRemove()
                    },
                )
            }
        }
    }
}

/** A name with [details] below it, and what is to be said about it at the end. */
@Composable
private fun Line(name: String, details: List<String> = emptyList(), end: Int = 16, value: @Composable () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = end.dp, top = 6.dp, bottom = 6.dp),
        Arrangement.spacedBy(4.dp),
        Alignment.CenterVertically,
    ) {
        Column(
            Modifier
                .weight(1f)
                .padding(end = 8.dp),
        ) {
            Text(name, style = MaterialTheme.typography.titleMedium)
            if (details.isNotEmpty()) {
                Text(details.joinToString(stringResource(R.string.separator)), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
        }
        value()
    }
}
