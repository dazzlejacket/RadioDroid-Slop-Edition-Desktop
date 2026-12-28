package net.programmierecke.radiodroid2.desktop

import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import kotlin.math.roundToInt

/**
 * A volume slider whose thumb answers the pointer immediately while the
 * backend receives the whole-percent value libVLC can actually apply.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun VolumeSlider(
    volume: Int,
    onVolumeChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var draggedValue by remember { mutableStateOf<Float?>(null) }
    Slider(
        value = draggedValue ?: volume.toFloat(),
        onValueChange = { value ->
            draggedValue = value
            val rounded = value.roundToInt().coerceIn(0, 100)
            if (rounded != volume) onVolumeChange(rounded)
        },
        onValueChangeFinished = {
            draggedValue?.let { value ->
                onVolumeChange(value.roundToInt().coerceIn(0, 100))
            }
            draggedValue = null
        },
        valueRange = 0f..100f,
        modifier = modifier.onPointerEvent(PointerEventType.Scroll) { event ->
            val delta = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
            val step = if (delta < 0f) 1 else if (delta > 0f) -1 else 0
            if (step != 0) {
                onVolumeChange((volume + step).coerceIn(0, 100))
                event.changes.forEach { it.consume() }
            }
        }
    )
}
