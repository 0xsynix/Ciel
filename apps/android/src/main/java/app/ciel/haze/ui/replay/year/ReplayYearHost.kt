package app.ciel.haze.ui.replay.year

import app.ciel.haze.ui.components.ModalSheetTopShape
import app.ciel.haze.ui.components.sheetGlass
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.activity.compose.BackHandler
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReplayYearHost(year: ReplayYear?, open: Boolean, onClose: () -> Unit) {
    var sharing by rememberSaveable { mutableStateOf<YearSlide?>(null) }
    year ?: return

    BackHandler(enabled = open && sharing == null, onBack = onClose)
    BackHandler(enabled = sharing != null) { sharing = null }

    if (open) {
        ReplayYearStories(
            year = year,
            onClose = onClose,
            onShare = { slide -> sharing = slide },
            paused = sharing != null,
        )
    }
    sharing?.let { slide ->
        ModalBottomSheet(
            onDismissRequest = { sharing = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            modifier = Modifier.sheetGlass(ModalSheetTopShape),
            shape = ModalSheetTopShape,
            containerColor = Color.Transparent,
        ) {
            ReplayYearShareSheet(year = year, slide = slide, onDismiss = { sharing = null })
        }
    }
}
