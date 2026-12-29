package app.avefiles.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

/** The one switch for every buzz the app makes. */
object Haptics {
    var on by mutableStateOf(true)
}

/** The phone's haptics, silent while the switch is off. Each window has its own, so ask where it is used. */
@Composable
fun rememberHaptics(): HapticFeedback {
    val real = LocalHapticFeedback.current
    return remember(real) {
        object : HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                if (Haptics.on) real.performHapticFeedback(hapticFeedbackType)
            }
        }
    }
}
