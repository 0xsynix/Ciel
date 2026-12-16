package app.ciel.haze.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import app.ciel.haze.R
import app.ciel.haze.ui.icons.Icon
import app.ciel.haze.ui.onboarding.PillButton

/** Covers the app while [app.ciel.haze.security.AppLock] is locked; asks once on its own, then on Unlock. */
@Composable
fun AppLockScreen(onUnlock: (title: String, onResult: (Boolean) -> Unit) -> Unit) {
    val title = stringResource(R.string.app_lock_prompt)
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            securePolicy = SecureFlagPolicy.SecureOn,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        LaunchedEffect(Unit) { onUnlock(title) {} }
        Box(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding()) {
            Column(
                Modifier.align(Alignment.Center).padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(ImageVector.vectorResource(R.drawable.ic_logo), contentDescription = null, tint = Color.White, modifier = Modifier.size(72.dp))
                Spacer(Modifier.height(20.dp))
                Text(stringResource(R.string.app_lock_locked), style = MaterialTheme.typography.headlineMedium, color = Color.White)
            }
            Box(Modifier.align(Alignment.BottomCenter).padding(horizontal = 32.dp, vertical = 40.dp)) {
                PillButton(label = stringResource(R.string.app_lock_unlock), onClick = { onUnlock(title) {} }, primary = true)
            }
        }
    }
}
