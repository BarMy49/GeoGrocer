package io.github.barmy49.geogrocer.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.barmy49.geogrocer.ImportReport
import io.github.barmy49.geogrocer.Notice
import io.github.barmy49.geogrocer.R
import io.github.barmy49.geogrocer.ShoppingViewModel
import io.github.barmy49.geogrocer.core.best

// Many file managers do not know .json and call it plain text or unknown bytes.
private val storeFileTypes = arrayOf("application/json", "text/*", "application/octet-stream")

@Composable
fun GeoGrocerApp(viewModel: ShoppingViewModel) {
    val shown by viewModel.ui.collectAsStateWithLifecycle()
    val reports by viewModel.importReports.collectAsStateWithLifecycle()
    var showStores by rememberSaveable { mutableStateOf(false) }
    var showStatistics by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var countdown by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val resources = LocalResources.current

    LaunchedEffect(viewModel) {
        viewModel.notices.collect { notice ->
            // A newer notice replaces the one on screen instead of queueing behind it.
            snackbar.currentSnackbarData?.dismiss()
            val (text, undoable) = when (notice) {
                is Notice.ItemsChanged -> resources.getString(notice.message, notice.argument) to true
                is Notice.ItemsHeard -> resources.getString(R.string.voice_added, notice.texts.joinToString()) to true
                is Notice.StoreRemoved -> resources.getString(R.string.store_removed, notice.store.file.name) to true
                is Notice.StoreChanged -> resources.getString(R.string.store_saved, notice.name) to true
                is Notice.ItemSkipped -> resources.getString(R.string.skipped_notice, notice.name, signedClock(notice.penalty)) to true
                is Notice.RunDropped -> resources.getString(notice.message) to true
                is Notice.RecordRemoved -> resources.getString(R.string.record_removed) to true
                is Notice.Message -> resources.getString(notice.message, notice.argument) to false
            }
            val result = snackbar.showSnackbar(text, if (undoable) resources.getString(R.string.undo) else null, duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) viewModel.undo(notice)
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { viewModel.importStores(it) }
    val import = { picker.launch(storeFileTypes) }

    Surface(color = MaterialTheme.colorScheme.background) {
        val ui = shown ?: return@Surface
        val result = ui.state.result
        if (result != null) {
            BackHandler(onBack = viewModel::saveResult)
            VictoryScreen(
                result,
                previousBest = ui.state.history.best(result.storeId, result.size),
                onSave = viewModel::saveResult,
                onResume = viewModel::resumeRun,
                onDiscard = viewModel::discardResult,
            )
        } else if (countdown) {
            BackHandler { countdown = false }
            Countdown(
                ui,
                onGo = {
                    countdown = false
                    viewModel.startRun(speedrun = true)
                },
                onCancel = { countdown = false },
            )
        } else if (viewModel.draft != null) {
            StoreEditor(viewModel, snackbar)
        } else if (showStatistics) {
            BackHandler { showStatistics = false }
            StatisticsScreen(ui.state.history, snackbar, onBack = { showStatistics = false }, onRemove = viewModel::removeRecord)
        } else if (showSettings) {
            BackHandler { showSettings = false }
            SettingsScreen(ui.state.skipPenalty, viewModel::setSkipPenalty, onBack = { showSettings = false })
        } else if (showStores) {
            BackHandler { showStores = false }
            StoresScreen(
                stores = ui.state.stores,
                activeId = ui.state.activeStore?.file?.id,
                snackbar = snackbar,
                onBack = { showStores = false },
                onSelect = {
                    viewModel.selectStore(it)
                    showStores = false
                },
                onCreate = viewModel::createStore,
                onImport = import,
                onEdit = viewModel::editStore,
                onCopy = viewModel::copyStore,
                onSave = viewModel::exportStore,
                onRemove = viewModel::removeStore,
            )
        } else {
            ShoppingScreen(
                ui,
                viewModel,
                snackbar,
                onStores = { showStores = true },
                onCreateStore = viewModel::createStore,
                onImport = import,
                onStatistics = { showStatistics = true },
                onSettings = { showSettings = true },
                onSpeedrun = { countdown = true },
            )
        }
    }

    reports.firstOrNull()?.let { report ->
        ImportDialog(report) {
            viewModel.dismissImportReport()
            // The new store is selected, so show the list the way it is sorted there.
            if (report is ImportReport.Done) showStores = false
        }
    }
}

@Composable
internal fun ImportDialog(report: ImportReport, onDismiss: () -> Unit) {
    val (title, intro, details) = when (report) {
        is ImportReport.Done -> Triple(
            stringResource(if (report.replaced) R.string.import_updated else R.string.import_done, report.store.name),
            if (report.warnings.isEmpty()) storeSummary(report.store.file) else stringResource(R.string.import_warnings),
            report.warnings.map { it.text() },
        )
        is ImportReport.Failed -> Triple(stringResource(R.string.import_failed), null, report.errors.map { it.text() })
        is ImportReport.Unreadable -> Triple(stringResource(R.string.import_failed), null, listOf(stringResource(report.message)))
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onDismiss) { Text(stringResource(R.string.ok)) } },
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                intro?.let { Text(it) }
                for (line in details) Text(line)
            }
        },
    )
}
