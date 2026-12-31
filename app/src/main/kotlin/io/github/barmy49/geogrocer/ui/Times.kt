package io.github.barmy49.geogrocer.ui

import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.barmy49.geogrocer.R
import io.github.barmy49.geogrocer.core.RunSize
import java.text.DecimalFormatSymbols
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.abs

// Digits of equal width, so that a running clock does not wobble.
private const val EVEN_DIGITS = "tnum"

@Composable
private fun locale(): Locale = LocalConfiguration.current.locales[0]

/** 4:32, or 1:04:32 from an hour on. */
internal fun clock(millis: Long): String {
    val seconds = millis / 1000
    val rest = (seconds % 60).toString().padStart(2, '0')
    val minutes = seconds / 60
    return if (minutes < 60) "$minutes:$rest" else "${minutes / 60}:${(minutes % 60).toString().padStart(2, '0')}:$rest"
}

/** 4:32.7 */
@Composable
internal fun preciseClock(millis: Long): String =
    clock(millis) + DecimalFormatSymbols.getInstance(locale()).decimalSeparator + millis / 100 % 10

/** +0:08 when late, −0:12 when ahead. */
internal fun signedClock(millis: Long): String = (if (millis < 0) "−" else "+") + clock(abs(millis))

/** A time set like the price on a shelf tag, with the tenths small and raised. With [shrink] it gets smaller to fit the width. */
@Composable
internal fun PriceClock(millis: Long, style: TextStyle, modifier: Modifier = Modifier, color: Color = Color.Unspecified, shrink: Boolean = false) {
    val spoken = preciseClock(millis)
    val text = buildAnnotatedString {
        append(clock(millis))
        withStyle(SpanStyle(fontSize = 0.5.em, baselineShift = BaselineShift(0.35f))) { append("${millis / 100 % 10}") }
    }
    Text(
        text,
        modifier.semantics { contentDescription = spoken },
        color = color,
        autoSize = if (shrink) TextAutoSize.StepBased(minFontSize = 24.sp, maxFontSize = style.fontSize, stepSize = 2.sp) else null,
        maxLines = 1,
        style = style.copy(fontFeatureSettings = EVEN_DIGITS),
    )
}

/** 48 min, or 2 h 14 min. */
@Composable
internal fun longTime(millis: Long): String {
    val minutes = (millis / 60_000).toInt()
    return if (minutes < 60) stringResource(R.string.minutes, minutes) else stringResource(R.string.hours_minutes, minutes / 60, minutes % 60)
}

/** 240 m, or 1.3 km. */
@Composable
internal fun distance(metres: Int): String {
    if (metres < 1000) return stringResource(R.string.metres_short, metres)
    val kilometres = NumberFormat.getInstance(locale()).apply {
        minimumFractionDigits = 1
        maximumFractionDigits = 1
    }
    return stringResource(R.string.kilometres, kilometres.format(metres / 1000.0))
}

@Composable
internal fun date(millis: Long): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale()).format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

@Composable
internal fun sizeName(size: RunSize): String = stringResource(
    when (size) {
        RunSize.SMALL -> R.string.size_small
        RunSize.MEDIUM -> R.string.size_medium
        RunSize.LARGE -> R.string.size_large
    },
)
