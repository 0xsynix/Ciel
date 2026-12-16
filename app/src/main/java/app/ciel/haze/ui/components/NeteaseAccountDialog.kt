package app.ciel.haze.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ciel.haze.R
import app.ciel.haze.auth.NeteaseAccount
import app.ciel.haze.auth.neteaseErrorText
import app.ciel.haze.data.netease.QrLoginMachine
import app.ciel.haze.data.sources.SourceKind
import app.ciel.haze.data.sources.SourceRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * NetEase Cloud Music sign-in: a QR code scanned with the NetEase app, the
 * only sign-in that needs no NetEase SDK. Signed in, it shows the account and
 * a Disconnect button that ends the session and wipes it from this device.
 */
@Composable
fun NeteaseAccountDialog(onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val res = LocalResources.current
    val session by NeteaseAccount.session.collectAsStateWithLifecycle()
    val profile by NeteaseAccount.profile.collectAsStateWithLifecycle()

    var qrKey by remember { mutableStateOf<String?>(null) }
    var scanned by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }

    LaunchedEffect(session.signedIn) { if (session.signedIn) NeteaseAccount.refreshProfile() }

    // One poll loop per sign-in attempt; leaving the dialog cancels it.
    LaunchedEffect(session.signedIn, attempt) {
        if (session.signedIn) return@LaunchedEffect
        if (!NeteaseAccount.canStore) {
            message = res.getString(R.string.netease_no_secure_storage)
            return@LaunchedEffect
        }
        val machine = QrLoginMachine()
        val client = NeteaseAccount.client()
        try {
            qrKey = withContext(Dispatchers.IO) { client.qrKey() }
            scanned = false
            message = null
            while (true) {
                delay(2_000)
                val key = qrKey ?: break
                when (machine.on(withContext(Dispatchers.IO) { client.qrCheck(key) })) {
                    QrLoginMachine.Step.ShowCode -> scanned = false
                    QrLoginMachine.Step.ShowScanned -> scanned = true
                    QrLoginMachine.Step.NewCode -> { qrKey = withContext(Dispatchers.IO) { client.qrKey() }; scanned = false }
                    QrLoginMachine.Step.Done -> {
                        // Signing in is the intent to stream; TV has no sources screen to switch it on from.
                        SourceRegistry.configs.value.firstOrNull { it.kind == SourceKind.NETEASE && !it.enabled }
                            ?.let { SourceRegistry.setEnabled(it.id, true) }
                        NeteaseAccount.refreshProfile()
                        break
                    }
                    QrLoginMachine.Step.GiveUp -> { qrKey = null; message = res.getString(R.string.netease_code_expired); break }
                }
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            qrKey = null
            message = res.getString(neteaseErrorText(e))
        }
    }

    GlassAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.netease_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                when {
                    session.signedIn -> {
                        val p = profile
                        Text(
                            when {
                                p == null -> stringResource(R.string.signed_in)
                                p.vip -> stringResource(R.string.netease_signed_in_as_vip, p.nickname)
                                else -> stringResource(R.string.netease_signed_in_as, p.nickname)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedButton(onClick = { scope.launch { NeteaseAccount.signOut() } }, Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.netease_disconnect))
                        }
                    }
                    qrKey != null -> {
                        Text(
                            stringResource(if (scanned) R.string.netease_scanned else R.string.netease_scan_hint),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        QrCode(content = "https://music.163.com/login?codekey=$qrKey", size = 200.dp)
                    }
                    message == null -> Text(stringResource(R.string.netease_getting_code), modifier = Modifier.fillMaxWidth())
                }
                message?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth())
                    TextButton(onClick = { message = null; attempt++ }) { Text(stringResource(R.string.try_again)) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.done)) } },
    )
}
