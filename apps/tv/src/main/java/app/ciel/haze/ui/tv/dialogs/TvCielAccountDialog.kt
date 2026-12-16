package app.ciel.haze.ui.tv.dialogs

import androidx.compose.ui.res.stringResource
import app.ciel.haze.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.ciel.haze.auth.CielAccounts
import app.ciel.haze.data.account.CielAccountClient
import app.ciel.haze.ui.tv.auth.TvQrCodeView
import app.ciel.haze.ui.tv.components.TvActivityIndicator
import app.ciel.haze.ui.tv.components.TvDialog
import app.ciel.haze.ui.tv.components.TvDialogButton
import app.ciel.haze.ui.tv.theme.TvGlass
import app.ciel.haze.ui.tv.theme.TvType
import kotlinx.coroutines.launch

/**
 * The Ciel account on the TV. A remote is no place to type a password, so the
 * TV shows a code and a QR; the phone opens it and signs in there.
 */
@Composable
fun TvCielAccountDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val session by CielAccounts.session.collectAsState()
    val error by CielAccounts.error.collectAsState()
    var code by remember { mutableStateOf<CielAccountClient.DeviceStart?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var available by remember { mutableStateOf<Boolean?>(null) }

    LaunchedEffect(Unit) {
        // The TV may not have read the stored session yet (the phone app reads it at start).
        if (session == null) kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { CielAccounts.load(context) }
        CielAccounts.refresh(context)
        available = CielAccounts.providers().isNotEmpty()
    }
    LaunchedEffect(attempt, session == null, available) {
        if (session != null || available != true) return@LaunchedEffect
        code = null
        CielAccounts.signInWithDevice(context) { code = it }
    }

    val current = session
    TvDialog(
        title = "Ciel account",
        message = when {
            current != null -> "Signed in as ${current.user.name}. Your customization syncs with your other devices."
            available == false -> "Ciel accounts aren't available on this server."
            else -> "Scan the code with your phone, or open the address and enter the code."
        },
        onDismissRequest = onDismiss,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (current == null && available == true) {
                val start = code
                if (start != null) {
                    TvQrCodeView(content = start.verificationUri, size = 147.dp)
                    Text(start.verificationUri.substringBefore('?'), style = TvType.Caption, color = TvGlass.TextSecondary, textAlign = TextAlign.Center)
                    Text(start.userCode.chunked(4).joinToString(" "), style = TvType.Title)
                } else if (error == null) {
                    TvActivityIndicator()
                }
                error?.let {
                    Text(stringResource(it), style = TvType.Caption, color = TvGlass.TextSecondary, textAlign = TextAlign.Center)
                    TvDialogButton(text = "Try again", onClick = { attempt++ }, initialFocus = true)
                }
            }
            Spacer(Modifier.height(6.dp))
            if (current != null) {
                TvDialogButton(text = "Sign out", onClick = { scope.launch { CielAccounts.signOut(context) } }, initialFocus = true)
                TvDialogButton(text = "Sign out on all devices", onClick = { scope.launch { CielAccounts.signOut(context, everywhere = true) } })
            }
            TvDialogButton(text = "Done", onClick = onDismiss, initialFocus = current == null && error == null)
        }
    }
}
