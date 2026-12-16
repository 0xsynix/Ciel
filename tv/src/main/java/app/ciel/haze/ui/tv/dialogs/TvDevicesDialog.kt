// SPDX-License-Identifier: GPL-3.0-or-later
// Ported from cielsource (TvDevicesDialog), by haze.
package app.ciel.haze.ui.tv.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.ciel.haze.R
import app.ciel.haze.data.link.LibrarySync
import app.ciel.haze.data.link.LinkDiscovery
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.ciel.haze.data.link.LinkHub
import app.ciel.haze.ui.components.QrCode
import app.ciel.haze.ui.tv.components.TvDialog
import app.ciel.haze.ui.tv.components.TvDialogButton
import app.ciel.haze.ui.tv.components.TvListRow

/** The TV shows its code and QR; the phone pairs to it and can then control it. */
@Composable
fun TvDevicesDialog(onDismiss: () -> Unit) {
    val pairing by LinkHub.pairing.collectAsState()
    val devices by LinkHub.devices.collectAsState()
    val context = LocalContext.current
    DisposableEffect(Unit) {
        val opened = LinkHub.openPairing()
        if (opened != null) LinkDiscovery.start(context, opened.port, opened.id, opened.name, LinkHub.kind)
        onDispose { LinkDiscovery.stop(); LinkHub.closePairing() }
    }
    TvDialog(
        title = stringResource(R.string.link_devices_title),
        message = stringResource(R.string.link_scan_hint),
        onDismissRequest = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val current = pairing
            if (current != null) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { QrCode(content = current.link, size = 140.dp) }
                Text(current.code, modifier = Modifier.fillMaxWidth(), color = Color.White)
                Text("${current.host ?: stringResource(R.string.link_no_address)}:${current.port}", color = Color.White.copy(alpha = 0.6f))
            } else {
                Text(stringResource(R.string.link_no_network), color = Color.White)
            }
            var sharing by remember { mutableStateOf(LibrarySync.sharing) }
            TvListRow(
                title = stringResource(R.string.link_share_library),
                value = if (sharing) "On" else "Off",
                onClick = { sharing = !sharing; LibrarySync.sharing = sharing },
            )
            devices.forEach { TvListRow(title = it.name, value = stringResource(R.string.remove), onClick = { LinkHub.unpair(it.id) }) }
        }
        Spacer(Modifier.height(16.dp))
        TvDialogButton(text = stringResource(R.string.done), onClick = onDismiss, initialFocus = true)
    }
}
