package app.avefiles.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.avefiles.AveFilesViewModel
import app.avefiles.R
import app.avefiles.Words
import app.avefiles.core.Body
import app.avefiles.core.Format
import app.avefiles.core.Orbit
import app.avefiles.ui.Pick
import app.avefiles.ui.WordButton
import app.avefiles.ui.actions.dockRoom
import app.avefiles.ui.icons.Glyphs
import app.avefiles.ui.theme.LocalReducedMotion
import app.avefiles.ui.theme.Motion
import java.io.File
import java.text.NumberFormat
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.layout.PaddingValues

/** Lists files whose names give away what is in them. Nothing is opened or changed. */
@Composable
internal fun TelltaleScreen(model: AveFilesViewModel, close: () -> Unit) {
    val found by produceState<List<Pair<File, String>>?>(null, model.revision) {
        value = withContext(Dispatchers.IO) {
            val job = coroutineContext[Job]!!
            model.volumes.asSequence().flatMap { volume ->
                File(volume.path).walk().onEnter { job.isActive && !it.isHidden && !(it.name == "Android" && it.parent == volume.path) }
            }.filter { it.isFile }.mapNotNull { file -> app.avefiles.core.Telltale.word(file.name)?.let { file to it } }.take(500).toList()
        }
    }
    BackHandler { close() }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        ScreenHeader(stringResource(R.string.telltale_title), close, back = true)
        Text(
            stringResource(if (found == null) R.string.orbit_scanning else if (found!!.isEmpty()) R.string.telltale_none else R.string.telltale_hint),
            Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium,
        )
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, dockRoom().dp)) {
            items(found.orEmpty(), key = { it.first.path }) { (file, word) ->
                Column(Modifier.fillMaxWidth().clickable { close(); model.goTo(file.parent.orEmpty()) }.padding(vertical = 10.dp)) {
                    // The telling word, large: it is what a stranger reads first.
                    Text(word.uppercase(), style = MaterialTheme.typography.headlineSmall)
                    Text(file.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
