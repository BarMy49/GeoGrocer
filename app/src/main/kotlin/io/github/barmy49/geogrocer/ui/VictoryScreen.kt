package io.github.barmy49.geogrocer.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.barmy49.geogrocer.R
import io.github.barmy49.geogrocer.core.RunRecord
import io.github.barmy49.geogrocer.core.Skip
import io.github.barmy49.geogrocer.core.Split
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The result of a trip, on a price tag. [previousBest] is the time it had to beat. */
@Composable
fun VictoryScreen(result: RunRecord, previousBest: RunRecord?, onSave: () -> Unit, onResume: () -> Unit, onDiscard: () -> Unit) {
    val isBest = result.complete && (previousBest == null || result.millis < previousBest.millis)
    val splits = remember(result) { result.splits }
    Scaffold(
        bottomBar = { Actions(onSave, onResume, onDiscard) },
    ) { padding ->
        LazyColumn(Modifier.padding(bottom = padding.calculateBottomPadding())) {
            item { Tag(result, previousBest, isBest) }
            item {
                Figures(
                    listOfNotNull(
                        stringResource(R.string.figure_items) to result.picks.size.toString(),
                        stringResource(R.string.figure_stops) to splits.size.toString(),
                        result.metres?.let { stringResource(R.string.figure_walked) to distance(it) },
                        if (result.picks.isNotEmpty()) stringResource(R.string.figure_per_item) to clock(result.millisInStore / result.picks.size) else null,
                        (if (isBest) result else previousBest)?.let { stringResource(R.string.figure_best) to preciseClock(it.millis) },
                    ),
                    Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                )
            }
            item { SectionTitle(stringResource(R.string.splits)) }
            itemsIndexed(splits) { index, split -> SplitRow(index + 1, split) }
            if (result.skips.isNotEmpty()) {
                item { SectionTitle(stringResource(R.string.skipped), stringResource(R.string.skipped_body)) }
                items(result.skips) { SkipRow(it) }
            }
        }
    }
}

@Composable
private fun Tag(result: RunRecord, previousBest: RunRecord?, isBest: Boolean) {
    Surface(Modifier.fillMaxWidth(), color = TagYellow, contentColor = TagInk) {
        Column(
            Modifier
                .statusBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 20.dp),
        ) {
            Text(
                stringResource(R.string.size_in_store, result.storeName ?: stringResource(R.string.no_store), sizeName(result.size)),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelLarge,
            )
            Text(
                stringResource(
                    when {
                        !result.complete -> R.string.victory_partial
                        !isBest && result.skips.isNotEmpty() -> R.string.victory_skipped
                        !isBest -> R.string.victory_complete
                        previousBest == null -> R.string.victory_first
                        else -> R.string.victory_best
                    },
                ),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineLarge.copy(fontSize = 40.sp, lineHeight = 44.sp),
            )
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                PriceClock(result.millis, MaterialTheme.typography.headlineLarge.copy(fontSize = 128.sp, lineHeight = 1.em), Modifier.weight(1f, fill = false), shrink = true)
                if (isBest) Sticker(if (previousBest == null) stringResource(R.string.victory_new) else signedClock(result.millis - previousBest.millis))
            }
            Text(
                when {
                    !result.complete -> pluralStringResource(R.plurals.victory_left, result.left, result.left)
                    previousBest == null -> stringResource(R.string.victory_first_body)
                    isBest -> stringResource(R.string.victory_beaten, preciseClock(previousBest.millis - result.millis), preciseClock(previousBest.millis))
                    else -> stringResource(R.string.victory_missed, preciseClock(result.millis - previousBest.millis), preciseClock(previousBest.millis))
                },
                style = MaterialTheme.typography.bodyLarge,
            )
            if (result.skips.isNotEmpty()) {
                Text(
                    pluralStringResource(R.plurals.victory_penalty, result.skips.size, result.skips.size, clock(result.penalty)),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
    }
}

private const val SPIKES = 18
private val burst = GenericShape { size, _ ->
    for (i in 0 until 2 * SPIKES) {
        val radius = size.minDimension / 2 * if (i % 2 == 0) 1f else 0.86f
        val angle = PI * i / SPIKES
        val x = size.width / 2 + radius * cos(angle).toFloat()
        val y = size.height / 2 + radius * sin(angle).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

/** The red burst that shops put on a discount. Here the time saved is the discount. */
@Composable
private fun Sticker(text: String) {
    val stuck = remember { Animatable(0f) }
    LaunchedEffect(Unit) { stuck.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow)) }
    Surface(
        Modifier
            .size(104.dp)
            .graphicsLayer {
                scaleX = stuck.value
                scaleY = stuck.value
                rotationZ = -12f * stuck.value
            }
            // The line below the time says the same in words.
            .clearAndSetSemantics {},
        shape = burst,
        color = Color(0xFFD3202B),
        contentColor = Color.White,
    ) {
        Box(Modifier.padding(horizontal = 14.dp), Alignment.Center) {
            Text(text, autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = 30.sp, stepSize = 1.sp), maxLines = 1, style = MaterialTheme.typography.headlineMedium)
        }
    }
}

@Composable
private fun SplitRow(number: Int, split: Split) {
    Row(
        Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 16.dp, vertical = 8.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Text(number.toString(), Modifier.width(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleMedium)
        Column(Modifier.weight(1f)) {
            Text(split.section ?: stringResource(R.string.split_elsewhere), style = MaterialTheme.typography.titleMedium)
            Text(pluralStringResource(R.plurals.items, split.items, split.items), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        Text(clock(split.at), style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"))
    }
}

@Composable
private fun SkipRow(skip: Skip) {
    Row(
        Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 16.dp, vertical = 8.dp),
        Arrangement.spacedBy(12.dp),
    ) {
        Text(skip.name.replaceFirstChar(Char::titlecase), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Text(signedClock(skip.penalty), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"))
    }
}

@Composable
private fun Actions(onSave: () -> Unit, onResume: () -> Unit, onDiscard: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(
            Modifier
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
        ) {
            Button(
                onSave,
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),
            ) { Text(stringResource(R.string.victory_save)) }
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                TextButton(onResume) { Text(stringResource(R.string.victory_resume)) }
                TextButton(onDiscard) { Text(stringResource(R.string.victory_discard)) }
            }
        }
    }
}
