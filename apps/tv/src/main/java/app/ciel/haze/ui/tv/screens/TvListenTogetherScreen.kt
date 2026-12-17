package app.ciel.haze.ui.tv.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.ciel.haze.R
import app.ciel.haze.data.listentogether.JamInviteLink
import app.ciel.haze.data.listentogether.ListenTogether
import app.ciel.haze.data.listentogether.PartyMember
import app.ciel.haze.data.listentogether.PartyPreview
import app.ciel.haze.data.listentogether.ServerUrlValidationResult
import app.ciel.haze.ui.components.QrCode
import app.ciel.haze.ui.tv.components.TvButton
import app.ciel.haze.ui.tv.components.TvChromePinned
import app.ciel.haze.ui.tv.components.TvDialog
import app.ciel.haze.ui.tv.components.TvDialogButton
import app.ciel.haze.ui.tv.components.TvListRow
import app.ciel.haze.ui.tv.theme.TvGlass
import kotlinx.coroutines.launch

/** Uses the same party service and playback synchronization as the phone. */
@Composable
fun TvListenTogetherScreen(signedIn: Boolean) {
    TvChromePinned()
    val state by ListenTogether.state.collectAsState()
    val invite by JamInviteLink.pending.collectAsState()
    val server by ListenTogether.customServerUrl.collectAsState()
    val canJoin = signedIn && ListenTogether.canJoin()
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf<Pair<PartyPreview, String?>?>(null) }
    var failure by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var nickname by remember { mutableStateOf(ListenTogether.nickname()) }
    var capacity by remember { mutableStateOf(5) }
    var showQr by remember { mutableStateOf(false) }
    var kick by remember { mutableStateOf<PartyMember?>(null) }

    fun lookUp(code: String, target: String? = null) {
        busy = true
        failure = null
        scope.launch {
            ListenTogether.previewParty(code, target)
                .onSuccess { preview = it to target }
                .onFailure { failure = it.message ?: "Could not find the party." }
            busy = false
        }
    }
    LaunchedEffect(Unit) { ListenTogether.ensureConnected() }
    DisposableEffect(Unit) {
        ListenTogether.setScreenActive(true)
        onDispose { ListenTogether.setScreenActive(false) }
    }
    LaunchedEffect(invite, canJoin) {
        val incoming = invite ?: return@LaunchedEffect
        if (canJoin) {
            val target = incoming.serverUrl ?: ListenTogether.defaultServer
            lookUp(incoming.code, target)
            JamInviteLink.handled()
        }
    }

    LazyColumn(contentPadding = PaddingValues(horizontal = 38.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text(stringResource(R.string.listen_together), color = TvGlass.TextPrimary) }
        if (!canJoin) item { Text("Sign in to YouTube Music in Settings to listen together.", color = TvGlass.TextSecondary) }
        if (!state.inParty) {
            item { TvListRow("Your party name", { editing = "name" }, value = nickname.ifBlank { "Use account name" }) }
            item { TvListRow("Party size", { capacity = if (capacity >= 10) 2 else capacity + 1 }, value = capacity.toString()) }
            item { TvButton(stringResource(R.string.listen_together_create), {
                busy = true
                failure = null
                scope.launch {
                    val result = ListenTogether.createParty(nickname, capacity)
                    failure = result.exceptionOrNull()?.message
                    busy = false
                    if (result.isSuccess) showQr = true
                }
            }, isPrimary = true, enabled = canJoin && !busy && ListenTogether.hasServer) }
            item { TvButton(stringResource(R.string.listen_together_join), { editing = "code" },
                enabled = canJoin && !busy && ListenTogether.hasServer) }
            item { TvListRow(stringResource(R.string.listen_together_custom_server), { editing = "server" },
                value = server.ifBlank { stringResource(R.string.listen_together_using_default) }, enabled = !busy) }
            if (server.isNotBlank()) item { TvButton(stringResource(R.string.listen_together_remove_server), {
                busy = true
                scope.launch { ListenTogether.setCustomServerUrl(""); busy = false }
            }, enabled = !busy) }
        } else {
            item { Text("Code · ${state.code.orEmpty()}", color = TvGlass.TextPrimary) }
            item { Text("${state.connection} · ${state.members.size} of ${state.maxMembers}", color = TvGlass.TextSecondary) }
            state.playback.track?.let { track -> item { Text("${track.title} · ${track.artist}", color = TvGlass.TextPrimary) } }
            item { TvButton(stringResource(R.string.listen_together_scan_qr), { showQr = !showQr }) }
            if (showQr) item { QrCode(ListenTogether.inviteLink(state.code.orEmpty()), size = 180.dp) }
            if (state.you?.isHost == true) {
                item { TvListRow(stringResource(R.string.listen_together_host_only),
                    { ListenTogether.setHostOnlyControl(!state.hostOnlyControl) }, value = if (state.hostOnlyControl) "On" else "Off") }
            }
            items(state.members, key = { it.memberId }) { member ->
                TvListRow(member.displayName.ifBlank { "Listener" }, { kick = member },
                    value = if (member.memberId == state.you?.memberId) "You" else if (member.isHost) "Host" else "Listener",
                    enabled = state.you?.isHost == true && member.memberId != state.you?.memberId)
            }
            item { TvButton(stringResource(R.string.listen_together_leave), {
                scope.launch { ListenTogether.leaveParty(); showQr = false }
            }, destructive = true) }
        }
        (failure ?: state.error)?.let { item { Text(it, color = TvGlass.Destructive) } }
    }

    editing?.let { field ->
        val title = when (field) {
            "name" -> "Your party name"
            "code" -> stringResource(R.string.listen_together_code)
            else -> stringResource(R.string.listen_together_custom_server)
        }
        val initial = when (field) { "name" -> nickname; "server" -> server; else -> "" }
        TvStudioTextDialog(title, initial, { editing = null }) { text ->
            editing = null
            when (field) {
                "name" -> { nickname = text.take(80); ListenTogether.setNickname(nickname) }
                "code" -> lookUp(text)
                "server" -> when (val parsed = ListenTogether.parseAndNormalizeServerUrl(text)) {
                    is ServerUrlValidationResult.Invalid -> failure = "Enter a valid server address."
                    is ServerUrlValidationResult.Valid -> {
                        busy = true
                        scope.launch { ListenTogether.setCustomServerUrl(parsed.normalizedUrl); busy = false; failure = null }
                    }
                }
            }
        }
    }
    preview?.let { (party, target) ->
        TvDialog(onDismissRequest = { preview = null }, title = "Join ${party.hostName.ifBlank { "this" }}’s party?",
            message = "${party.code} · ${party.memberCount} of ${party.maxMembers}") {
            TvDialogButton("Join", {
                preview = null
                busy = true
                scope.launch {
                    val current = ListenTogether.activePartyServerBase() ?: ListenTogether.effectiveIdleServerBase()
                    val result = if (state.inParty || (target != null && !target.trimEnd('/').equals(current.trimEnd('/'), true))) {
                        when (val switched = ListenTogether.switchPartyWithRecovery(target ?: current, party.code, nickname)) {
                            is ListenTogether.SwitchPartyResult.Success -> null
                            is ListenTogether.SwitchPartyResult.TargetFailedRecovered -> switched.targetError
                            is ListenTogether.SwitchPartyResult.TargetFailedNoParty -> switched.targetError
                        }
                    } else ListenTogether.joinParty(party.code, nickname).exceptionOrNull()?.message
                    failure = result
                    busy = false
                }
            }, enabled = !party.isFull, initialFocus = true)
            TvDialogButton(stringResource(R.string.cancel), { preview = null })
        }
    }
    kick?.let { member ->
        TvDialog(onDismissRequest = { kick = null }, title = "Remove ${member.displayName}?") {
            TvDialogButton("Remove", { ListenTogether.kick(member.memberId); kick = null }, destructive = true)
            TvDialogButton(stringResource(R.string.cancel), { kick = null }, initialFocus = true)
        }
    }
}
