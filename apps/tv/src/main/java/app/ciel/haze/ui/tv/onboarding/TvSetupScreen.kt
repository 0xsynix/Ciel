package app.ciel.haze.ui.tv.onboarding

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.ciel.haze.R
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ciel.haze.data.settings.AppSettings
import app.ciel.haze.data.settings.DownloadQuality
import app.ciel.haze.data.settings.TvSettings
import app.ciel.haze.data.stats.Backup
import app.ciel.haze.ui.MainViewModel
import app.ciel.haze.ui.icons.Glyphs
import app.ciel.haze.ui.icons.Icon
import app.ciel.haze.ui.tv.TvAppMark
import app.ciel.haze.ui.tv.components.TvButton
import app.ciel.haze.ui.tv.components.TvDialog
import app.ciel.haze.ui.tv.components.TvDialogButton
import app.ciel.haze.ui.tv.components.TvListRow
import app.ciel.haze.ui.tv.components.tvClick
import app.ciel.haze.ui.tv.components.tvInitialFocus
import app.ciel.haze.ui.tv.components.tvLift
import app.ciel.haze.ui.tv.dialogs.TvAccountDialog
import app.ciel.haze.ui.tv.dialogs.TvCielAccountDialog
import app.ciel.haze.ui.tv.dialogs.TvPinDialog
import app.ciel.haze.ui.tv.personalization.AppThemeOption
import app.ciel.haze.ui.tv.theme.TvDarkPalette
import app.ciel.haze.ui.tv.theme.TvGlass
import app.ciel.haze.ui.tv.theme.TvMidnightPalette
import app.ciel.haze.ui.tv.theme.TvOledPalette
import app.ciel.haze.ui.tv.theme.TvType
import kotlinx.coroutines.launch

internal enum class SetupStep { Name, Connect, Downloads, Playback, AppLock, Content, Appearance, Import, Done }

internal fun nextSetupStep(step: SetupStep, signedIn: Boolean): SetupStep {
    val next = SetupStep.entries.getOrNull(step.ordinal + 1) ?: SetupStep.Done
    return if (next == SetupStep.Connect && signedIn) SetupStep.Downloads else next
}

internal fun previousSetupStep(step: SetupStep, signedIn: Boolean): SetupStep {
    val previous = SetupStep.entries.getOrNull(step.ordinal - 1) ?: SetupStep.Name
    return if (previous == SetupStep.Connect && signedIn) SetupStep.Name else previous
}

@Composable
fun TvSetupScreen(viewModel: MainViewModel, onComplete: () -> Unit, modifier: Modifier = Modifier) {
    val signedIn by viewModel.signedIn.collectAsState()
    var step by rememberSaveable { mutableStateOf(SetupStep.Name) }
    var name by rememberSaveable { mutableStateOf(TvSettings.tvNickname.value) }
    var themeId by rememberSaveable { mutableStateOf(TvSettings.tvTheme.value) }
    val next = {
        step = nextSetupStep(step, signedIn)
    }
    BackHandler(enabled = step != SetupStep.Name) { step = previousSetupStep(step, signedIn) }
    LaunchedEffect(signedIn, step) {
        if (signedIn && step == SetupStep.Connect) step = SetupStep.Downloads
    }
    val finish = {
        TvSettings.setTvPersonalization(name.trim().ifBlank { TvSettings.tvNickname.value }, themeId, maxOf(1, TvSettings.tvSetupVersionCompleted.value))
        onComplete()
    }
    AnimatedContent(
        targetState = step,
        transitionSpec = {
            val forward = targetState.ordinal > initialState.ordinal
            (slideInHorizontally(tween(320)) { if (forward) it / 6 else -it / 6 } + fadeIn(tween(320)))
                .togetherWith(slideOutHorizontally(tween(240)) { if (forward) -it / 6 else it / 6 } + fadeOut(tween(200)))
        },
        label = "setupStep",
        modifier = modifier.fillMaxSize(),
    ) { current ->
        when (current) {
            SetupStep.Name -> {
                var editing by remember { mutableStateOf(false) }
                var account by remember { mutableStateOf(false) }
                val cielSession by app.ciel.haze.auth.CielAccounts.session.collectAsState()
                TvSetupPage(stringResource(R.string.onboarding_title), stringResource(R.string.onboarding_name_prompt)) {
                    TvListRow(stringResource(R.string.onboarding_name_hint), value = name, modifier = Modifier.tvInitialFocus(), onClick = { editing = true })
                    TvListRow("Ciel account", value = cielSession?.user?.name ?: "Sign in", onClick = { account = true })
                    TvSetupButton(stringResource(R.string.onboarding_next), enabled = validTvName(name)) {
                        name = name.trim()
                        next()
                    }
                }
                if (editing) TvNameDialog(name, onDismiss = { editing = false }) { chosen ->
                    name = chosen
                    editing = false
                }
                if (account) TvCielAccountDialog { account = false }
            }
            SetupStep.Connect -> TvSignInStep(viewModel) { step = SetupStep.Downloads }
            SetupStep.Downloads -> {
                val quality by AppSettings.downloadQuality.collectAsState()
                val wifi by AppSettings.wifiOnlyDownloads.collectAsState()
                val sync by AppSettings.syncDownloadedPlaylists.collectAsState()
                TvSettingsPage(stringResource(R.string.downloads), "Choose how music is saved for offline listening.", onNext = next) {
                    TvListRow("Download quality", value = quality.label, modifier = Modifier.tvInitialFocus(), onClick = {
                        val options = DownloadQuality.entries
                        AppSettings.setDownloadQuality(options[(quality.ordinal + 1) % options.size])
                    })
                    TvToggle("Wi-Fi only", wifi, { AppSettings.setWifiOnlyDownloads(it) })
                    TvToggle("Sync downloaded playlists", sync, { AppSettings.setSyncDownloadedPlaylists(it) })
                }
            }
            SetupStep.Playback -> {
                val autoplay by AppSettings.autoplay.collectAsState()
                val skip by AppSettings.skipSilence.collectAsState()
                val mix by AppSettings.smartFadeEnabled.collectAsState()
                val spatial by AppSettings.spatialAudio.collectAsState()
                TvSettingsPage(stringResource(R.string.playback), "Adjust how your music plays.", onNext = next) {
                    TvToggle("Autoplay", autoplay, { AppSettings.setAutoplay(it) }, initialFocus = true)
                    TvToggle("Skip quiet gaps", skip, { AppSettings.setSkipSilence(it) })
                    TvToggle("Automix", mix, { AppSettings.setSmartFadeEnabled(it) })
                    TvToggle("Spatial audio", spatial, { AppSettings.setSpatialAudio(it) })
                }
            }
            SetupStep.AppLock -> TvProfileLockStep(viewModel, next)
            SetupStep.Content -> {
                val lyrics by AppSettings.syncedLyrics.collectAsState()
                val videos by AppSettings.hideHomeVideos.collectAsState()
                val filter by AppSettings.filterNonMusicAudio.collectAsState()
                TvSettingsPage(stringResource(R.string.content_preferences), "Choose what appears while you browse and listen.", onNext = next) {
                    TvToggle("Timed lyrics", lyrics, { AppSettings.setSyncedLyrics(it) }, initialFocus = true)
                    TvToggle(stringResource(R.string.hide_home_videos), videos, { AppSettings.setHideHomeVideos(it) })
                    TvToggle(stringResource(R.string.filter_non_music_audio), filter, { AppSettings.setFilterNonMusicAudio(it) })
                }
            }
            SetupStep.Appearance -> {
                val selected = AppThemeOption.fromId(themeId)
                TvSettingsPage(stringResource(R.string.appearance), "Choose the background for Ciel.", onNext = next) {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        AppThemeOption.entries.forEach { option ->
                            TvThemeSwatch(option, selected == option, selected == option) {
                                themeId = option.id
                                TvSettings.setTvTheme(option.id)
                            }
                        }
                    }
                }
            }
            SetupStep.Import -> TvImportStep(onNext = next, onImported = { importedName, importedTheme ->
                name = importedName ?: name
                themeId = importedTheme ?: themeId
            })
            SetupStep.Done -> TvSetupPage("All done", "Discover music in Home and Explore. Your saved music lives in Library.") {
                TvSetupButton(stringResource(R.string.onboarding_start), initialFocus = true, onClick = finish)
            }
        }
    }
}

@Composable
private fun TvSetupPage(title: String, message: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 38.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = TvType.LargeTitle, color = TvGlass.TextPrimary, textAlign = TextAlign.Center)
        Spacer(Modifier.height(5.dp))
        Text(message, style = TvType.Body, color = TvGlass.TextSecondary, textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 560.dp))
        Spacer(Modifier.height(14.dp))
        Column(
            Modifier.widthIn(max = 550.dp).fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            content = content,
        )
    }
}

@Composable
private fun TvSettingsPage(title: String, message: String, onNext: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    TvSetupPage(title, message) {
        content()
        Spacer(Modifier.height(6.dp))
        TvSetupButton(stringResource(R.string.onboarding_next), onClick = onNext)
    }
}

@Composable
private fun TvSetupButton(text: String, initialFocus: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    TvButton(text, onClick, Modifier.fillMaxWidth().tvInitialFocus(initialFocus), enabled = enabled)
}

@Composable
private fun TvToggle(title: String, value: Boolean, set: (Boolean) -> Unit, initialFocus: Boolean = false) {
    TvListRow(title, value = if (value) "On" else "Off", modifier = Modifier.tvInitialFocus(initialFocus), onClick = { set(!value) })
}

private fun validTvName(name: String) = name.isNotBlank() && name.length <= 80 && name.none { it.isISOControl() }

@Composable
private fun TvNameDialog(initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    TvDialog(title = "Your name", message = "Select the field to type with the TV keyboard.", onDismissRequest = onDismiss) {
        BasicTextField(
            value = text, onValueChange = { text = it.take(80) },
            modifier = Modifier.fillMaxWidth().background(TvGlass.Fill, RoundedCornerShape(10.dp)).padding(12.dp),
            textStyle = TextStyle(color = TvGlass.TextPrimary, fontSize = 18.sp),
            cursorBrush = SolidColor(Color.White), singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        )
        TvDialogButton("Save", onClick = { onSave(text.trim()) }, enabled = validTvName(text), initialFocus = true)
        TvDialogButton("Cancel", onClick = onDismiss)
    }
}

@Composable
private fun TvSignInStep(viewModel: MainViewModel, onContinue: () -> Unit) {
    var signingIn by remember { mutableStateOf(false) }
    TvSetupPage(stringResource(R.string.onboarding_connect_title), stringResource(R.string.onboarding_connect_body)) {
        TvSetupButton(stringResource(R.string.onboarding_sign_in_google), initialFocus = true) { signingIn = true }
        TvSetupButton(stringResource(R.string.onboarding_skip_sign_in), onClick = onContinue)
    }
    if (signingIn) TvAccountDialog(viewModel = viewModel, onDismiss = { signingIn = false }, allowPhoneSignIn = true)
}

@Composable
private fun TvProfileLockStep(viewModel: MainViewModel, onContinue: () -> Unit) {
    val accounts by viewModel.googleAccounts.collectAsState()
    val accountId by viewModel.activeAccountId.collectAsState()
    val activeId by viewModel.activeProfileId.collectAsState()
    val account = accounts.firstOrNull { it.accountId == accountId } ?: accounts.firstOrNull()
    val profileId = activeId ?: account?.profiles?.firstOrNull { !it.isBrandAccount }?.profileId
        ?: account?.profiles?.firstOrNull()?.profileId ?: account?.let { "default:" + it.accountId }
    var locked by remember(profileId) { mutableStateOf(profileId != null && TvSettings.isProfileLocked(profileId)) }
    var pinStep by remember { mutableStateOf(0) }
    var firstPin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    TvSettingsPage("App lock", "A PIN protects your signed-in YouTube profile on this TV.", onNext = onContinue) {
        if (profileId != null) {
            TvListRow("Profile PIN", value = if (locked) "On" else "Off", modifier = Modifier.tvInitialFocus(), onClick = {
                error = null
                pinStep = if (locked) 3 else 1
            })
        } else {
            Text("Sign in to YouTube Music to set a profile PIN.", style = TvType.Body, color = TvGlass.TextSecondary)
        }
    }
    if (pinStep != 0 && profileId != null) {
        TvPinDialog(
            title = when (pinStep) { 1 -> "Choose a 4-digit PIN"; 2 -> "Type the PIN again"; else -> "Remove the PIN lock" },
            message = if (pinStep == 3) "Enter your current PIN." else "Set a PIN for this profile.",
            errorMessage = error, throttleKey = if (pinStep == 3) profileId else null,
            onPinEntered = { pin ->
                when (pinStep) {
                    1 -> { firstPin = pin; error = null; pinStep = 2; true }
                    2 -> if (pin == firstPin) {
                        TvSettings.setProfilePin(profileId, pin); locked = true; pinStep = 0; firstPin = ""; true
                    } else { error = "PINs did not match. Try again."; pinStep = 1; false }
                    else -> if (TvSettings.verifyProfilePin(profileId, pin)) {
                        TvSettings.setProfilePin(profileId, null); locked = false; pinStep = 0; true
                    } else { error = "Incorrect PIN"; false }
                }
            },
            onDismiss = { pinStep = 0; firstPin = ""; error = null },
        )
    }
}

@Composable
private fun TvImportStep(onNext: () -> Unit, onImported: (String?, String?) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var source by remember { mutableStateOf<android.net.Uri?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    var importing by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { source = it }
    TvSetupPage(stringResource(R.string.onboarding_import_title), status ?: stringResource(R.string.onboarding_import_body)) {
        TvSetupButton(stringResource(R.string.onboarding_import_button), initialFocus = true, enabled = !importing) { picker.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }
        TvSetupButton(stringResource(R.string.onboarding_next), enabled = !importing, onClick = onNext)
    }
    val selected = source
    if (selected != null) TvDialog(title = "Import backup?", message = "This replaces settings and listening history on this device.", onDismissRequest = { source = null }) {
        TvDialogButton("Import", initialFocus = true, destructive = true, onClick = {
            source = null
            importing = true
            val previousVersion = TvSettings.tvSetupVersionCompleted.value
            val previousName = TvSettings.tvNickname.value
            val previousTheme = TvSettings.tvTheme.value
            scope.launch {
                status = Backup.importFrom(context, selected).fold(
                    onSuccess = {
                        val prefs = context.getSharedPreferences("ciel_settings", android.content.Context.MODE_PRIVATE)
                        TvSettings.init(prefs)
                        val importedName = TvSettings.tvNickname.value.takeIf { prefs.contains("tv_nickname") }
                        val importedTheme = TvSettings.tvTheme.value.takeIf { prefs.contains("tv_theme") }
                        TvSettings.setTvPersonalization(importedName ?: previousName, importedTheme ?: previousTheme, previousVersion)
                        onImported(importedName, importedTheme)
                        "Backup imported successfully."
                    },
                    onFailure = { "Import failed: " + (it.message ?: "Unknown error") },
                )
                importing = false
            }
        })
        TvDialogButton("Cancel", onClick = { source = null })
    }
}


@Composable
private fun TvThemeSwatch(
    option: AppThemeOption,
    selected: Boolean,
    initialFocus: Boolean,
    onClick: () -> Unit,
) {
    val palette = when (option) {
        AppThemeOption.MIDNIGHT -> TvMidnightPalette
        AppThemeOption.PURE_BLACK -> TvOledPalette
        AppThemeOption.DYNAMIC_ARTWORK -> TvDarkPalette
    }
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .width(168.dp)
                .aspectRatio(16f / 10f)
                .tvInitialFocus(initialFocus)
                .tvLift(interaction, RoundedCornerShape(11.dp), focusedScale = 1.08f, elevation = 18.dp)
                .tvClick(interaction, onClick = onClick)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            if (option == AppThemeOption.DYNAMIC_ARTWORK) Color(0xFF3A2A44) else palette.canvasTop,
                            palette.canvasBottom,
                        ),
                    ),
                )
                .padding(13.dp),
        ) {
            Row(
                modifier = Modifier.align(Alignment.BottomStart),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                repeat(3) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color.White.copy(alpha = 0.16f)),
                    )
                }
            }
            if (selected) {
                Icon(
                    imageVector = Glyphs.CheckCircle,
                    contentDescription = "Selected",
                    tint = Color.White,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(19.dp)
                        .clip(CircleShape),
                )
            }
        }
        Spacer(modifier = Modifier.height(11.dp))
        Text(
            text = option.title,
            style = TvType.CardTitle,
            color = if (focused || selected) TvGlass.TextPrimary else TvGlass.TextSecondary,
        )
    }
}
