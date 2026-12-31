package io.github.barmy49.geogrocer.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.barmy49.geogrocer.R
import io.github.barmy49.geogrocer.ShoppingUi
import io.github.barmy49.geogrocer.core.Run
import io.github.barmy49.geogrocer.core.RunRecord
import io.github.barmy49.geogrocer.core.RunSize
import kotlinx.coroutines.delay
import kotlin.math.abs

// The speedrun strip is ink in both themes, so its colours are fixed as well.
private val OnInk = Color(0xFFF3F0E5)
private val OnInkMuted = Color(0xFFA8A393)
private val OnInkRed = Color(0xFFFF6A61)

/** Below the header: a way to start the clock, and then the clock. */
@Composable
fun RunBar(ui: ShoppingUi, onTimer: () -> Unit, onSpeedrun: () -> Unit, onFinish: () -> Unit) {
    val run = ui.state.run
    when {
        run == null -> if (ui.store != null && ui.runItems > 0) StartRow(ui.best, onTimer, onSpeedrun)
        run.speedrun -> SpeedrunStrip(run, ui.runItems, ui.best, onFinish)
        else -> TimerRow(run, ui.runItems, onFinish)
    }
}

@Composable
private fun StartRow(best: RunRecord?, onTimer: () -> Unit, onSpeedrun: () -> Unit) {
    Surface(Modifier.fillMaxWidth(), color = TagYellow, contentColor = TagInk) {
        FlowRow(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp), Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            Button(onSpeedrun, colors = ButtonDefaults.buttonColors(TagInk, TagYellow), contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
                Icon(painterResource(R.drawable.ic_bolt), null, Modifier.size(18.dp))
                Text(stringResource(R.string.run_speedrun), Modifier.padding(start = 6.dp), maxLines = 1)
            }
            OutlinedButton(
                onTimer,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = TagInk),
                border = ButtonDefaults.outlinedButtonBorder().copy(brush = SolidColor(TagInk)),
                contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
            ) {
                Icon(painterResource(R.drawable.ic_timer), null, Modifier.size(18.dp))
                Text(stringResource(R.string.run_timer), Modifier.padding(start = 6.dp), maxLines = 1)
            }
            best?.let {
                Text(stringResource(R.string.run_best, clock(it.millis)), style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}

@Composable
private fun TimerRow(run: Run, total: Int, onFinish: () -> Unit) {
    val elapsed by elapsed(run, step = 1_000)
    Surface(Modifier.fillMaxWidth(), color = TagYellow, contentColor = TagInk) {
        Row(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_timer), null)
            Text(clock(elapsed), style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"))
            Text(progress(run, total), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
            Button(onFinish, colors = ButtonDefaults.buttonColors(TagInk, TagYellow)) { Text(stringResource(R.string.run_finish)) }
        }
    }
}

@Composable
private fun SpeedrunStrip(run: Run, total: Int, best: RunRecord?, onFinish: () -> Unit) {
    val elapsed = elapsed(run, step = 100)
    // The shopper races with the phone in one hand, so it must not go dark.
    Surface(
        Modifier
            .fillMaxWidth()
            .keepScreenOn(),
        color = TagInk,
        contentColor = OnInk,
    ) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 10.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                RunningClock(elapsed)
                Box(Modifier.weight(1f)) { if (best != null) Gap(run, total, best, elapsed) }
                Button(onFinish, colors = ButtonDefaults.buttonColors(TagYellow, TagInk)) { Text(stringResource(R.string.run_finish)) }
            }
            Track(run.done.toFloat() / total.coerceAtLeast(1), best, elapsed)
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                val skipped = run.skips.size
                Text(
                    progress(run, total) + if (skipped > 0) stringResource(R.string.separator) + stringResource(R.string.run_skipped, skipped) else "",
                    Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                    color = TagYellow,
                    style = MaterialTheme.typography.labelLarge,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (best != null) {
                        Spacer(
                            Modifier
                                .padding(end = 6.dp)
                                .size(10.dp)
                                .border(2.dp, OnInk, CircleShape),
                        )
                    }
                    Text(
                        if (best != null) stringResource(R.string.run_best, clock(best.millis)) else stringResource(R.string.run_no_best),
                        color = if (best != null) OnInk else OnInkMuted,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
private fun progress(run: Run, total: Int) = pluralStringResource(R.plurals.run_progress, total, run.picks.size, total)

@Composable
private fun RunningClock(elapsed: State<Long>) =
    PriceClock(elapsed.value, MaterialTheme.typography.headlineLarge.copy(fontSize = 52.sp, lineHeight = 56.sp), color = TagYellow)

/** How far ahead of or behind the best time the shopper is, like the splits of a speedrun. */
@Composable
private fun Gap(run: Run, total: Int, best: RunRecord, elapsed: State<Long>) {
    // Whole seconds, so that this does not recompose with every tenth.
    val seconds by remember(run, total, best) { derivedStateOf { best.gap(run, total, elapsed.value)?.div(1000) } }
    val gap = (seconds ?: return) * 1000
    val spoken = stringResource(if (gap > 0) R.string.run_behind else R.string.run_ahead, clock(abs(gap)))
    Text(
        signedClock(gap),
        Modifier.semantics { contentDescription = spoken },
        color = if (gap > 0) OnInkRed else OnInk,
        style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"),
    )
}

/** The way to the checkout: a yellow marker for the shopper, and a ring for where the best run was at this time. */
@Composable
private fun Track(progress: Float, best: RunRecord?, elapsed: State<Long>) {
    val shopper = animateFloatAsState(progress)
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(30.dp)
            .clearAndSetSemantics {},
    ) {
        val square = 4.dp.toPx()
        val radius = 7.dp.toPx()
        val y = size.height / 2
        val from = radius
        val to = size.width - 2 * square - radius
        fun at(progress: Float) = Offset(from + (to - from) * progress, y)

        drawLine(OnInkMuted.copy(alpha = 0.45f), at(0f), Offset(size.width - 2 * square, y), 4.dp.toPx(), StrokeCap.Round)
        drawLine(TagYellow, at(0f), at(shopper.value), 4.dp.toPx(), StrokeCap.Round)
        // The chequered finish.
        for (row in 0 until 6) for (column in 0 until 2) {
            val color = if ((row + column) % 2 == 0) OnInk else TagInk
            drawRect(color, Offset(size.width - (2 - column) * square, y + (row - 3) * square), Size(square, square))
        }
        drawCircle(TagYellow, radius, at(shopper.value))
        if (best != null) drawCircle(OnInk, radius + 2.dp.toPx(), at(best.progressAt(elapsed.value)), style = Stroke(2.dp.toPx()))
    }
}

/** What the clock of the [run] shows, refreshed every [step] milliseconds while the app is on screen. */
@Composable
private fun elapsed(run: Run, step: Long): State<Long> {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    return produceState(run.clock(System.currentTimeMillis()), run.startedAt, run.skips, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = run.clock(System.currentTimeMillis())
                delay(step - value % step)
            }
        }
    }
}

/** Three, two, one: time to put the phone in position and look at the time to beat. */
@Composable
fun Countdown(ui: ShoppingUi, onGo: () -> Unit, onCancel: () -> Unit) {
    var count by remember { mutableIntStateOf(3) }
    val go by rememberUpdatedState(onGo)
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(Unit) {
        while (count > 0) {
            delay(1_000)
            count--
        }
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        go()
    }
    Surface(Modifier.fillMaxSize(), color = TagYellow, contentColor = TagInk) {
        Column(
            Modifier
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
            Alignment.CenterHorizontally,
        ) {
            Text(
                stringResource(R.string.size_in_store, ui.store?.name.orEmpty(), sizeName(RunSize.of(ui.runItems))),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(
                count.coerceAtLeast(1).toString(),
                style = MaterialTheme.typography.headlineLarge.copy(fontSize = 240.sp, lineHeight = 240.sp),
            )
            val best = ui.best
            if (best != null) {
                Text(stringResource(R.string.countdown_target), style = MaterialTheme.typography.titleLarge)
                PriceClock(best.millis, MaterialTheme.typography.headlineLarge.copy(fontSize = 64.sp, lineHeight = 68.sp))
            } else {
                Text(stringResource(R.string.countdown_first), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge)
            }
            if (ui.state.skipPenalty > 0) {
                Text(
                    stringResource(R.string.countdown_skip, signedClock(ui.state.skipPenalty * 1000L)),
                    Modifier.padding(top = 16.dp),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            TextButton(onCancel, Modifier.padding(top = 16.dp).heightIn(min = 48.dp), colors = ButtonDefaults.textButtonColors(contentColor = TagInk)) {
                Text(stringResource(R.string.cancel))
            }
        }
    }
}
