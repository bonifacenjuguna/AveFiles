package app.avefiles.ui.screens

import app.avefiles.ui.rememberHaptics
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.avefiles.AveFilesViewModel
import app.avefiles.R
import app.avefiles.Words
import app.avefiles.core.ZipLock
import app.avefiles.ui.FlatField
import app.avefiles.ui.icons.Glyphs
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun UnlockZip(model: AveFilesViewModel, path: String) {
    var pass by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    var wrong by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val shake = remember { Animatable(0f) }
    val focus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val close = { model.unlocking = null }
    fun submit() {
        if (busy || pass.isEmpty()) return
        busy = true
        scope.launch {
            val secret = pass.toCharArray()
            if (withContext(Dispatchers.IO) { runCatching { if (app.avefiles.data.Rar.handles(path)) app.avefiles.data.Rar.accepts(File(path), secret) else ZipLock.accepts(File(path), secret) }.getOrDefault(false) }) {
                model.unlocking = null
                model.extract(path, secret)
            } else {
                wrong = true
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                for (x in listOf(24f, -20f, 14f, -8f, 0f)) shake.animateTo(x)
            }
            busy = false
        }
    }
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize()) {
            Page(Words.of(R.string.zip_needed), close, File(path).name, below = 16, actions = {
                Circle(Glyphs.Check, Words.of(R.string.ui_extract_here), enabled = pass.isNotEmpty() && !busy) { submit() }
            }) {
                Column(Modifier.fillMaxWidth().padding(24.dp).offset(x = shake.value.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Glyphs.Lock, null, Modifier.padding(top = 40.dp).size(72.dp), tint = MaterialTheme.colorScheme.onSurface)
                    FlatField(
                        pass, { pass = it; wrong = false }, Words.of(R.string.zip_pass), Modifier.fillMaxWidth().padding(top = 40.dp).focusRequester(focus),
                        isError = wrong, note = if (wrong) Words.of(R.string.zip_wrong) else null,
                        look = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                        keys = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                        actions = KeyboardActions(onDone = { submit() }),
                        trailing = { IconButton({ visible = !visible }) { Icon(if (visible) Glyphs.EyeOff else Glyphs.Eye, Words.of(R.string.zip_show)) } },
                    )
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
            LaunchedEffect(Unit) { focus.requestFocus() }
        }
    }
}
