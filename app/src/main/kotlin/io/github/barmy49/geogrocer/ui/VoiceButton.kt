package io.github.barmy49.geogrocer.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import io.github.barmy49.geogrocer.R

/** Opens the phone's own speech recognition, which needs no permission, and hands over what it heard. */
@Composable
fun VoiceButton(onHeard: (String) -> Unit, onUnavailable: () -> Unit, modifier: Modifier = Modifier) {
    val language = stringResource(R.string.language_tag)
    val recognizer = rememberLauncherForActivityResult(RecognizeSpeech()) { it?.let(onHeard) }
    FilledIconButton(
        {
            try {
                recognizer.launch(language)
            } catch (_: ActivityNotFoundException) {
                onUnavailable()
            }
        },
        modifier,
    ) { Icon(painterResource(R.drawable.ic_mic), stringResource(R.string.voice)) }
}

/** Takes the language to listen for. Returns null when the shopper backed out. */
private class RecognizeSpeech : ActivityResultContract<String, String?>() {
    override fun createIntent(context: Context, input: String): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, input)
        .putExtra(RecognizerIntent.EXTRA_PROMPT, context.getString(R.string.voice_prompt))
        .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)

    override fun parseResult(resultCode: Int, intent: Intent?): String? =
        intent?.takeIf { resultCode == Activity.RESULT_OK }?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
}
