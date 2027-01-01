package io.github.barmy49.geogrocer.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.barmy49.geogrocer.R
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(skipPenalty: Int, onSkipPenalty: (Int) -> Unit, onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings), style = MaterialTheme.typography.headlineMedium) },
                navigationIcon = { IconButton(onBack) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back)) } },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = TagYellow,
                    titleContentColor = TagInk,
                    navigationIconContentColor = TagInk,
                ),
            )
        },
    ) { padding ->
        LazyColumn(contentPadding = padding) {
            item { SectionTitle(stringResource(R.string.run_speedrun)) }
            item { SkipPenalty(skipPenalty, onSkipPenalty) }
        }
    }
}

private const val STEP = 5
private const val LONGEST = 300

/** The buttons are for the exact value, the slider is for getting near it. */
@Composable
private fun SkipPenalty(saved: Int, onChange: (Int) -> Unit) {
    val slider = remember(saved) { SliderState(saved.toFloat(), LONGEST / STEP - 1, 0f..LONGEST.toFloat()) }
    val seconds = slider.value.roundToInt()
    val title = stringResource(R.string.skip_penalty)
    val shown = signedClock(seconds * 1000L)
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.skip_penalty_body), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalIconButton({ onChange((seconds - STEP).coerceAtLeast(0)) }, enabled = seconds > 0) {
                Icon(painterResource(R.drawable.ic_remove), stringResource(R.string.seconds_less, STEP))
            }
            Text(shown, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineLarge.copy(fontFeatureSettings = "tnum"))
            FilledTonalIconButton({ onChange((seconds + STEP).coerceAtMost(LONGEST)) }, enabled = seconds < LONGEST) {
                Icon(painterResource(R.drawable.ic_add), stringResource(R.string.seconds_more, STEP))
            }
        }
        // Sixty tick marks would only be noise.
        val colors = SliderDefaults.colors(
            activeTickColor = Color.Transparent,
            inactiveTickColor = Color.Transparent,
            inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant,
        )
        Slider(
            slider,
            onValueChange = { slider.value = it },
            modifier = Modifier.semantics {
                contentDescription = title
                stateDescription = shown
            },
            onValueChangeFinished = { onChange(slider.value.roundToInt()) },
            colors = colors,
        )
    }
}
