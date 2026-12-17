@file:androidx.media3.common.util.UnstableApi

package app.ciel.haze.ui.screens

import app.ciel.haze.ui.components.IosTextField
import androidx.compose.runtime.mutableIntStateOf
import app.ciel.haze.ui.icons.Glyphs
import app.ciel.haze.ui.components.GlassAlertDialog
import app.ciel.haze.ui.icons.CielIcons
import app.ciel.haze.ui.icons.SfIcons
import app.ciel.haze.ui.icons.SymbolIcon
import app.ciel.haze.ui.icons.sfSymbol
import android.content.Context
import androidx.annotation.StringRes
import android.content.Intent
import android.media.AudioFormat
import android.media.audiofx.AudioEffect
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.ScrollState
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import app.ciel.haze.data.lyrics.translationLanguageName
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import app.ciel.haze.ui.icons.Icon
import androidx.compose.material3.MaterialTheme
import app.ciel.haze.ui.components.IosSwitch
import app.ciel.haze.ui.components.CielSlider
import app.ciel.haze.ui.components.AudioLabDialog
import app.ciel.haze.ui.components.GlassTuningDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.positionChanged
import kotlin.math.abs
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import app.ciel.haze.ui.haptics.Haptic
import app.ciel.haze.ui.haptics.HapticsSettings
import app.ciel.haze.ui.haptics.rememberHaptics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.viewinterop.AndroidView
import app.ciel.haze.AppIcon
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import app.ciel.haze.ui.components.PillSegmentedControl
import app.ciel.haze.ui.components.isGlassSupported
import app.ciel.haze.ui.components.languageDisplayNameRes
import app.ciel.haze.ui.components.MessageState
import app.ciel.haze.ui.components.SearchField
import app.ciel.haze.ui.components.thumbnailBorder
import app.ciel.haze.ui.performance.resolvePerformanceRefreshRate
import app.ciel.haze.ui.performance.supportedPerformanceRefreshRates
import app.ciel.haze.data.model.Account
import app.ciel.haze.data.LocalMediaRepository
import app.ciel.haze.data.NerdStats
import app.ciel.haze.data.listentogether.ListenTogether
import app.ciel.haze.data.settings.AppSettings
import app.ciel.haze.data.AppUpdateChecker
import app.ciel.haze.data.settings.OutputPcmMode
import app.ciel.haze.data.settings.BitPerfectMode
import app.ciel.haze.playback.AudioOutputStatus
import app.ciel.haze.playback.audio.bitperfect.BitPerfectOutput
import app.ciel.haze.data.settings.AutomixPerformanceMode
import app.ciel.haze.playback.smart.AutomixModels
import app.ciel.haze.R
import app.ciel.haze.data.sources.DeviceCodecs
import app.ciel.haze.data.settings.AudioQuality
import app.ciel.haze.data.settings.DownloadQuality
import app.ciel.haze.data.settings.ThemeMode
import app.ciel.haze.data.settings.AppFont
import app.ciel.haze.data.settings.PlayerTheme
import app.ciel.haze.data.stats.Backup
import app.ciel.haze.playback.AudioCache
import app.ciel.haze.ui.player.fullBleedArtworkAvailable
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    windowWidth: Dp,
    signedIn: Boolean,
    account: Account?,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit,
    onAccountScrobbling: () -> Unit,
    onEqualizer: () -> Unit,
    onOpenReplay: () -> Unit,
    onOpenStudio: () -> Unit = {},
    onDriveBackup: () -> Unit,
    onLyricsSources: () -> Unit,
    onCustomizeHome: () -> Unit,
    onTranslationLanguage: () -> Unit,
    onSources: () -> Unit,
    onListenTogether: () -> Unit,
    onSpotifyCanvasAuth: () -> Unit,
    onAppLanguage: () -> Unit,
    onEditSignatureApi: () -> Unit,
    onEditProxy: () -> Unit = {},
    onConfirmBitPerfect: (BitPerfectMode) -> Unit,
    onConfirmFixedVolume: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    section: SettingsCategory? = null,
    onOpenSection: (SettingsCategory) -> Unit = {},
    onOpenChoice: (SettingsChoiceKind) -> Unit = {},
) {
    val context = LocalContext.current
    val resources = LocalResources.current

    val wifiQuality by AppSettings.audioQualityWifi.collectAsStateWithLifecycle()
    val cellularQuality by AppSettings.audioQualityCellular.collectAsStateWithLifecycle()
    val metered by AppSettings.meteredConnection.collectAsStateWithLifecycle()
    val crossfade by AppSettings.crossfadeSeconds.collectAsStateWithLifecycle()
    val smartFade by AppSettings.smartFadeEnabled.collectAsStateWithLifecycle()
    val hapticFeedback by AppSettings.hapticFeedbackEnabled.collectAsStateWithLifecycle()
    val hapticStrength by AppSettings.hapticStrength.collectAsStateWithLifecycle()
    val splashHaptic by AppSettings.splashHaptic.collectAsStateWithLifecycle()
    val automixModels by AutomixModels.state.collectAsStateWithLifecycle()
    val automixPerformance by AppSettings.automixPerformanceMode.collectAsStateWithLifecycle()
    val skipSilence by AppSettings.skipSilence.collectAsStateWithLifecycle()
    val sleepTimerFadeOut by AppSettings.sleepTimerFadeOut.collectAsStateWithLifecycle()
    val dolbyAtmos by AppSettings.dolbyAtmos.collectAsStateWithLifecycle()
    val directSourceStream by AppSettings.directSourceStream.collectAsStateWithLifecycle()
    val dolbyAtmosSupported = DeviceCodecs.playsDolbyAtmos
    val spatialAudio by AppSettings.spatialAudio.collectAsStateWithLifecycle()
    val eightDAudio by AppSettings.eightDAudio.collectAsStateWithLifecycle()
    val reverbAudio by AppSettings.reverbAudio.collectAsStateWithLifecycle()
    val nerdStats by AppSettings.showNerdStats.collectAsStateWithLifecycle()
    val bestPart by AppSettings.showBestPart.collectAsStateWithLifecycle()
    val listenTogetherButton by AppSettings.showListenTogetherButton.collectAsStateWithLifecycle()
    val keepScreenOn by AppSettings.keepScreenOn.collectAsStateWithLifecycle()
    val reduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val disableBlendEffects by AppSettings.disableBlendEffects.collectAsStateWithLifecycle()
    val liquidGlass by AppSettings.liquidGlass.collectAsStateWithLifecycle()
    val glassPerformance by AppSettings.glassPerformance.collectAsStateWithLifecycle()
    val tintedPopups by AppSettings.tintedPopups.collectAsStateWithLifecycle()
    val progressiveBlur by AppSettings.progressiveBlur.collectAsStateWithLifecycle()
    val liquidGlassSupported = isGlassSupported()
    val lyricsBlur by AppSettings.lyricsBlur.collectAsStateWithLifecycle()
    val animatedCanvas by AppSettings.animatedCanvas.collectAsStateWithLifecycle()
    val disableArtistVideo by AppSettings.disableArtistVideo.collectAsStateWithLifecycle()
    val canvasOverCellular by AppSettings.canvasOverCellular.collectAsStateWithLifecycle()
    val signatureApiEnabled by AppSettings.signatureApiEnabled.collectAsStateWithLifecycle()
    val signatureApiUrl by AppSettings.signatureApiUrl.collectAsStateWithLifecycle()
    val proxyEnabled by AppSettings.proxyEnabled.collectAsStateWithLifecycle()
    val proxyProtocol by AppSettings.proxyProtocol.collectAsStateWithLifecycle()
    val proxyHost by AppSettings.proxyHost.collectAsStateWithLifecycle()
    val proxyPort by AppSettings.proxyPort.collectAsStateWithLifecycle()
    val fullBleedArtwork by AppSettings.fullBleedArtwork.collectAsStateWithLifecycle()
    val fullBleedDetailArtwork by AppSettings.fullBleedDetailArtwork.collectAsStateWithLifecycle()
    val showTotalDuration by AppSettings.showTotalDuration.collectAsStateWithLifecycle()
    val playerTheme by AppSettings.playerTheme.collectAsStateWithLifecycle()
    val syncedLyrics by AppSettings.syncedLyrics.collectAsStateWithLifecycle()
    val hideLyricsPreview by AppSettings.hideLyricsPreview.collectAsStateWithLifecycle()
    val lyricsSources by AppSettings.lyricsSources.collectAsStateWithLifecycle()
    val translationLanguage by AppSettings.translationLanguage.collectAsStateWithLifecycle()
    val theme by AppSettings.themeMode.collectAsStateWithLifecycle()
    val appFont by AppSettings.appFont.collectAsStateWithLifecycle()
    val sessionId by AppSettings.audioSessionId.collectAsStateWithLifecycle()
    val outputPcmMode by AppSettings.outputPcmMode.collectAsStateWithLifecycle()
    val preferUsbDac by AppSettings.preferUsbDac.collectAsStateWithLifecycle()
    val bitPerfectMode by AppSettings.bitPerfectMode.collectAsStateWithLifecycle()
    val bitPerfectStatus by BitPerfectOutput.status.collectAsStateWithLifecycle()
    val bitPerfectReady by BitPerfectOutput.ready.collectAsStateWithLifecycle()
    val dacVolume by BitPerfectOutput.hardwareVolume.collectAsStateWithLifecycle()
    val usbAllowFixedVolume by AppSettings.usbAllowFixedVolume.collectAsStateWithLifecycle()
    val convertForLimitedDac by AppSettings.convertForLimitedDac.collectAsStateWithLifecycle()
    val loudnessNormalization by AppSettings.loudnessNormalization.collectAsStateWithLifecycle()
    val loudnessOffOnSpeaker by AppSettings.loudnessOffOnSpeaker.collectAsStateWithLifecycle()
    val outputStatus by AudioOutputStatus.current.collectAsStateWithLifecycle()
    val playingFormat by NerdStats.current.collectAsStateWithLifecycle()
    val playingDolbyAtmos = playingFormat?.isDolbyAtmos == true
    val cacheLimitBytes by AppSettings.audioCacheLimitBytes.collectAsStateWithLifecycle()
    val showCacheFolder by AppSettings.showCacheFolder.collectAsStateWithLifecycle()
    val downloadQuality by AppSettings.downloadQuality.collectAsStateWithLifecycle()
    val wifiOnlyDownloads by AppSettings.wifiOnlyDownloads.collectAsStateWithLifecycle()
    val exportDownloads by AppSettings.exportDownloads.collectAsStateWithLifecycle()
    val syncDownloadedPlaylists by AppSettings.syncDownloadedPlaylists.collectAsStateWithLifecycle()
    val downloadLikedSongs by AppSettings.downloadLikedSongs.collectAsStateWithLifecycle()
    val downloadWhileListening by AppSettings.downloadWhileListening.collectAsStateWithLifecycle()
    val listenDownloadSeconds by AppSettings.listenDownloadSeconds.collectAsStateWithLifecycle()
    val stopOnTaskRemoved by AppSettings.stopOnTaskRemoved.collectAsStateWithLifecycle()
    val hideVolumeBar by AppSettings.hideVolumeBar.collectAsStateWithLifecycle()
    val hidePlayerHandle by AppSettings.hidePlayerHandle.collectAsStateWithLifecycle()
    val miniPlayerPrevious by AppSettings.miniPlayerPrevious.collectAsStateWithLifecycle()
    val hideStatusBarInPlayer by AppSettings.hideStatusBarInPlayer.collectAsStateWithLifecycle()
    val hideSongStatus by AppSettings.hideSongStatus.collectAsStateWithLifecycle()
    val autoPlayOnBluetoothConnection by AppSettings.autoPlayOnBluetoothConnection.collectAsStateWithLifecycle()
    val showQueueHistory by AppSettings.showQueueHistory.collectAsStateWithLifecycle()
    val swipeToPlayNext by AppSettings.swipeToPlayNext.collectAsStateWithLifecycle()
    val dontRepeatSuggestions by AppSettings.dontRepeatSuggestions.collectAsStateWithLifecycle()
    val preferMusicOnly by AppSettings.preferMusicOnly.collectAsStateWithLifecycle()
    val squareVideoThumbnails by AppSettings.squareVideoThumbnails.collectAsStateWithLifecycle()
    val hideRecents by AppSettings.hideRecents.collectAsStateWithLifecycle()
    val hideHomeVideos by AppSettings.hideHomeVideos.collectAsStateWithLifecycle()
    val hideTopPicks by AppSettings.hideTopPicks.collectAsStateWithLifecycle()
    val homeSpeedDial by AppSettings.homeSpeedDial.collectAsStateWithLifecycle()
    val neteaseFeatures by AppSettings.neteaseFeatures.collectAsStateWithLifecycle()
    val hideHomeChips by AppSettings.hideHomeChips.collectAsStateWithLifecycle()
    val hideHomeMoods by AppSettings.hideHomeMoods.collectAsStateWithLifecycle()
    val smartVersionAlignment by AppSettings.smartVersionAlignment.collectAsStateWithLifecycle()
    val filterNonMusicAudio by AppSettings.filterNonMusicAudio.collectAsStateWithLifecycle()
    val localMusicFolderUri by AppSettings.localMusicFolderUri.collectAsStateWithLifecycle()
    val highPerformanceMode by AppSettings.highPerformanceMode.collectAsStateWithLifecycle()
    val performanceRefreshRate by AppSettings.performanceRefreshRate.collectAsStateWithLifecycle()
    val currentDisplay = LocalView.current.display
    val supportedRefreshRates = remember(currentDisplay) {
        currentDisplay.supportedPerformanceRefreshRates()
    }
    val selectedPerformanceRefreshRate = remember(currentDisplay, performanceRefreshRate) {
        currentDisplay.resolvePerformanceRefreshRate(performanceRefreshRate)
    }

    LaunchedEffect(selectedPerformanceRefreshRate, performanceRefreshRate) {
        if (selectedPerformanceRefreshRate != performanceRefreshRate) {
            AppSettings.setPerformanceRefreshRate(selectedPerformanceRefreshRate)
        }
    }

    val lastfmEnabled by AppSettings.lastfmEnabled.collectAsStateWithLifecycle()
    val lastfmUsername by AppSettings.lastfmUsername.collectAsStateWithLifecycle()
    val lastfmSessionKey by AppSettings.lastfmSessionKey.collectAsStateWithLifecycle()
    val lastfmScrobbleEnabled by AppSettings.lastfmScrobbleEnabled.collectAsStateWithLifecycle()
    val lastfmNowPlayingEnabled by AppSettings.lastfmNowPlaying.collectAsStateWithLifecycle()
    val scrobbleMinDuration by AppSettings.scrobbleMinDuration.collectAsStateWithLifecycle()
    val scrobbleDelayPercent by AppSettings.scrobbleDelayPercent.collectAsStateWithLifecycle()
    val scrobbleDelaySeconds by AppSettings.scrobbleDelaySeconds.collectAsStateWithLifecycle()
    val listenBrainzEnabled by AppSettings.listenBrainzEnabled.collectAsStateWithLifecycle()
    val listenBrainzToken by AppSettings.listenBrainzToken.collectAsStateWithLifecycle()

    val replayGenres by AppSettings.replayGenres.collectAsStateWithLifecycle()

    val party by ListenTogether.state.collectAsStateWithLifecycle()

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var exportStatus by remember { mutableStateOf<String?>(null) }
    var importStatus by remember { mutableStateOf<String?>(null) }
    var confirmImport by remember { mutableStateOf(false) }
    var chooseExportImport by remember { mutableStateOf(false) }
    var confirmClearSongCache by remember { mutableStateOf(false) }
    var confirmResetSettings by remember { mutableStateOf(false) }
    val resetLockPrompt = stringResource(R.string.app_lock_prompt)
    fun resetSettings() {
        val activity = generateSequence(context) { (it as? android.content.ContextWrapper)?.baseContext }
            .filterIsInstance<app.ciel.haze.MainActivity>().firstOrNull() ?: return
        val reset = {
            AppSettings.resetSettings()
            app.ciel.haze.AppIcon.apply(context, app.ciel.haze.AppIcon.Default)
            val locales = androidx.core.os.LocaleListCompat.getEmptyLocaleList()
            val changedLanguage = !AppCompatDelegate.getApplicationLocales().isEmpty
            if (changedLanguage) AppCompatDelegate.setApplicationLocales(locales)
            else activity.recreate()
        }
        if (AppSettings.appLock.value || app.ciel.haze.auth.CielAccounts.session.value?.user?.appLockEnabled == true) {
            activity.unlock(resetLockPrompt) { if (it) reset() }
        } else reset()
    }
    var confirmDeleteAutomixModel by remember { mutableStateOf(false) }
    var showPerformanceWarning by remember { mutableStateOf(false) }
    var showPerformanceConfirmation by remember { mutableStateOf(false) }
    var showAudioLab by remember { mutableStateOf(false) }
    var showGlassTuning by remember { mutableStateOf(false) }
    val backupScope = rememberCoroutineScope()

    val batterySettingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        showPerformanceConfirmation = true
    }
    val localMusicFolderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { folder ->
        if (folder == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                folder,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
        AppSettings.setLocalMusicFolderUri(folder.toString())
    }

    val exportPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { target ->
        if (target == null) return@rememberLauncherForActivityResult
        backupScope.launch {
            exportStatus = Backup.exportTo(context, target).fold(
                onSuccess = { months ->
                    resources.getString(R.string.export_succeeded, context.countOfMonths(months))
                },
                onFailure = {
                    resources.getString(R.string.export_failed, it.message ?: resources.getString(R.string.unknown_error))
                },
            )
        }
    }
    val importPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { source ->
        if (source == null) return@rememberLauncherForActivityResult
        backupScope.launch {
            importStatus = Backup.importFrom(context, source).fold(
                onSuccess = {
                    resources.getString(R.string.import_succeeded, context.countOfMonths(it.months), it.from)
                },
                onFailure = {
                    resources.getString(R.string.import_failed, it.message ?: resources.getString(R.string.unknown_error))
                },
            )
        }
    }
    val playerImportPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { source ->
        if (source == null) return@rememberLauncherForActivityResult
        backupScope.launch {
            importStatus = app.ciel.haze.data.stats.PlayerImport.importFrom(context, source).fold(
                onSuccess = { resources.getString(R.string.player_import_done, it.playlists, it.liked, it.plays) },
                onFailure = {
                    resources.getString(R.string.import_failed, it.message ?: resources.getString(R.string.unknown_error))
                },
            )
        }
    }
    var showListenBrainzTokenDialog by remember { mutableStateOf(false) }

    val version = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "1.0"
    }

    val search = SettingsSearch(if (section == null) searchQuery else "", inPage = section != null)
    val searching = section == null && searchQuery.isNotBlank()
    fun shows(category: SettingsCategory) = section == category || searching

    val scrollState = rememberSaveable(saver = ScrollState.Saver) { ScrollState(0) }
    var isFirstSearchComposition by remember { mutableStateOf(true) }
    LaunchedEffect(searchQuery) {
        if (isFirstSearchComposition) {
            isFirstSearchComposition = false
        } else {
            isFirstSearchComposition = false
            scrollState.scrollTo(0)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(scrollState)
            .padding(contentPadding),
    ) {
        SettingsPageTitle(stringResource(section?.title ?: R.string.settings))
        if (section == null) {
            SearchField(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                onSubmit = {},
                placeholder = stringResource(R.string.settings_search_hint),
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 4.dp),
            )

            SearchableSettingsGroup(search) {
                val accountTitle = stringResource(R.string.account_integrations)
                row(accountTitle, "scrobbling", "last.fm", "listenbrainz") {
                    val avatarUrl = account?.thumbnailUrl?.takeIf { signedIn }
                    SettingsRow(
                        icon = SfIcons.Person,
                        iconContent = avatarUrl?.let { url ->
                            {
                                AsyncImage(
                                    model = url,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(ICON_SIZE).clip(CircleShape),
                                )
                            }
                        },
                        title = accountTitle,
                        subtitle = account?.email?.takeIf { it.isNotBlank() }
                            ?: stringResource(if (signedIn) R.string.signed_in else R.string.not_signed_in),
                        onClick = onAccountScrobbling,
                    )
                }
                val intelligenceTitle = stringResource(R.string.ciel_intelligence)
                row(intelligenceTitle, "ai", "studio", "playlist", "model") {
                    SettingsRow(
                        icon = SfIcons.AutoAwesome,
                        title = intelligenceTitle,
                        subtitle = stringResource(R.string.ciel_intelligence_subtitle),
                        onClick = { onOpenSection(SettingsCategory.INTELLIGENCE) },
                    )
                }
                val connectTitle = stringResource(R.string.link_devices_title)
                row(connectTitle, "devices", "pair", "remote", "link") {
                    var showDevices by remember { mutableStateOf(false) }
                    SettingsRow(
                        icon = SfIcons.Link,
                        title = connectTitle,
                        subtitle = stringResource(R.string.link_devices_subtitle),
                        onClick = { showDevices = true },
                    )
                    if (showDevices) ConnectedDevicesDialog(onDismiss = { showDevices = false })
                }
                val listenTogetherTitle = stringResource(R.string.listen_together)
                row(listenTogetherTitle, "jam", "party", "sync", "friends") {
                    SettingsRow(
                        icon = SfIcons.Groups,
                        title = listenTogetherTitle,
                        subtitle = party.code?.let {
                            stringResource(R.string.listen_together_in_party, it)
                        } ?: stringResource(R.string.listen_together_subtitle),
                        badge = party.members.size.takeIf { party.inParty && it > 1 }?.toString(),
                        onClick = onListenTogether,
                    )
                }
            }

            SearchableSettingsGroup(search, header = stringResource(R.string.audio_quality)) {
                val sourceTitle = stringResource(R.string.source)
                val sourceSubtitle = stringResource(R.string.sources_subtitle)
                row(sourceTitle, sourceSubtitle, "addon", "lossless") {
                    SettingsRow(
                        icon = SfIcons.Extension,
                        title = sourceTitle,
                        subtitle = sourceSubtitle,
                        onClick = onSources,
                    )
                }
                val directSourceTitle = stringResource(R.string.direct_source_stream)
                row(directSourceTitle, "addon", "direct", "prefetch", "read-ahead", divided = false) {
                    SettingsSubRow(
                        title = directSourceTitle,
                        checked = directSourceStream && !party.inParty,
                        onCheckedChange = AppSettings::setDirectSourceStream,
                        subtitle = stringResource(R.string.direct_source_stream_in_party).takeIf { party.inParty },
                        enabled = !party.inParty,
                    )
                }
                val onWifiTitle = stringResource(R.string.on_wifi)
                row(onWifiTitle, "wi-fi", "streaming quality") {
                    SettingsRow(
                        icon = SfIcons.Wifi,
                        title = onWifiTitle,
                        badge = stringResource(R.string.in_use).takeIf { metered == false },
                        value = wifiQuality.localizedLabel(),
                        onClick = { onOpenChoice(SettingsChoiceKind.AUDIO_QUALITY_WIFI) },
                    )
                }
                val onMobileDataTitle = stringResource(R.string.on_mobile_data)
                row(onMobileDataTitle, "cellular", "streaming quality") {
                    SettingsRow(
                        icon = SfIcons.SignalCellularAlt,
                        title = onMobileDataTitle,
                        badge = stringResource(R.string.in_use).takeIf { metered == true },
                        value = cellularQuality.localizedLabel(),
                        onClick = { onOpenChoice(SettingsChoiceKind.AUDIO_QUALITY_CELLULAR) },
                    )
                }
                val dolbyAtmosTitle = stringResource(R.string.dolby_atmos)
                row(dolbyAtmosTitle, "surround", "e-ac-3") {
                    BypassedByBitPerfect(bitPerfectReady) {
                        SettingsRow(
                            iconPainter = painterResource(R.drawable.ic_dolby_atmos),
                            title = dolbyAtmosTitle,
                            subtitle = stringResource(
                                if (dolbyAtmosSupported) {
                                    R.string.dolby_atmos_subtitle
                                } else {
                                    R.string.dolby_atmos_unavailable
                                },
                            ),
                            enabled = dolbyAtmosSupported,
                            trailing = {
                                IosSwitch(
                                    checked = dolbyAtmos && dolbyAtmosSupported,
                                    onCheckedChange = AppSettings::setDolbyAtmos,
                                    enabled = dolbyAtmosSupported,
                                )
                            },
                            onClick = { AppSettings.setDolbyAtmos(!dolbyAtmos) },
                        )
                    }
                }
            }

            if (!searching) {
                SettingsCategoryList(onOpen = onOpenSection)
            }
        }

        if (shows(SettingsCategory.DOWNLOADS)) SearchableSettingsGroup(search, header = stringResource(R.string.downloads)) {
            val downloadQualityTitle = stringResource(R.string.download_quality)
            row(downloadQualityTitle, "offline", "lossless") {
                SettingsRow(
                    icon = SfIcons.Download,
                    title = downloadQualityTitle,
                    subtitle = stringResource(R.string.download_quality_subtitle, downloadQuality.perTrack),
                    value = downloadQuality.localizedLabel(),
                    onClick = { onOpenChoice(SettingsChoiceKind.DOWNLOAD_QUALITY) },
                )
            }
            val downloadWifiOnlyTitle = stringResource(R.string.download_wifi_only)
            row(downloadWifiOnlyTitle, "wi-fi", "cellular", divided = false) {
                SettingsSubRow(
                    icon = SfIcons.Wifi,
                    title = downloadWifiOnlyTitle,
                    checked = wifiOnlyDownloads,
                    onCheckedChange = AppSettings::setWifiOnlyDownloads,
                    badge = stringResource(R.string.blocking).takeIf { wifiOnlyDownloads && metered == true },
                )
            }
            val exportDownloadsTitle = stringResource(R.string.export_compatible_downloads)
            row(exportDownloadsTitle, "music folder") {
                SettingsSubRow(
                    icon = SfIcons.Folder,
                    title = exportDownloadsTitle,
                    checked = exportDownloads,
                    onCheckedChange = AppSettings::setExportDownloads,
                    subtitle = "Music/Ciel".takeIf { exportDownloads },
                )
            }
            val syncPlaylistsTitle = stringResource(R.string.sync_downloaded_playlists)
            row(syncPlaylistsTitle, "playlist", "new songs", "background", "automatic") {
                SettingsSubRow(
                    icon = SfIcons.PlaylistPlay,
                    title = syncPlaylistsTitle,
                    checked = syncDownloadedPlaylists,
                    onCheckedChange = AppSettings::setSyncDownloadedPlaylists,
                    subtitle = stringResource(R.string.sync_downloaded_playlists_subtitle),
                )
            }
            val downloadLikedTitle = stringResource(R.string.download_liked_songs)
            row(downloadLikedTitle, "liked", "favorites", "offline", "automatic") {
                SettingsSubRow(
                    icon = SfIcons.Heart,
                    title = downloadLikedTitle,
                    checked = downloadLikedSongs,
                    onCheckedChange = AppSettings::setDownloadLikedSongs,
                    subtitle = stringResource(R.string.download_liked_songs_subtitle),
                )
            }
            val listenTitle = stringResource(R.string.download_while_listening)
            row(listenTitle, "history", "listen", "automatic", "offline") {
                SettingsSubRow(
                    icon = SfIcons.Downloaded,
                    title = listenTitle,
                    checked = downloadWhileListening,
                    onCheckedChange = AppSettings::setDownloadWhileListening,
                    subtitle = stringResource(R.string.download_while_listening_subtitle, listenDownloadSeconds),
                )
            }
            if (downloadWhileListening) {
                val afterTitle = stringResource(R.string.download_while_listening_after)
                row(afterTitle, "history", "listen", "seconds") {
                    SliderRow(
                        icon = SfIcons.Download,
                        title = afterTitle,
                        value = stringResource(R.string.seconds_short, listenDownloadSeconds),
                        sliderValue = listenDownloadSeconds.toFloat(),
                        onSliderValue = { AppSettings.setListenDownloadSeconds(it.roundToInt()) },
                        valueRange = 5f..60f,
                        steps = 10,
                    )
                }
            }
        }

        if (shows(SettingsCategory.PLAYBACK)) SearchableSettingsGroup(
            search,
            header = stringResource(R.string.playback),
            footer = stringResource(R.string.bit_perfect_bypassed_footer).takeIf { bitPerfectReady },
        ) {
            val outputPrecisionTitle = stringResource(R.string.output_precision)
            row(outputPrecisionTitle, "pcm", "bit depth", "sample rate", "dac") {
                SettingsRow(
                    icon = SfIcons.GraphicEq,
                    title = outputPrecisionTitle,
                    subtitle = buildString {
                        append(outputStatus.sink)
                        append(" · ")
                        append(outputStatus.deviceName)
                        (outputStatus.actualSampleRateHz ?: outputStatus.sampleRatesHz.firstOrNull())
                            ?.let { append(" · ${it / 1000.0} kHz") }
                        append(" · ")
                        append(AudioOutputStatus.encodingLabel(outputStatus))
                    },
                )
                SegmentedControl(
                    options = OutputPcmMode.entries.map(OutputPcmMode::label),
                    selectedIndex = OutputPcmMode.entries.indexOf(outputPcmMode),
                    onSelect = { AppSettings.setOutputPcmMode(OutputPcmMode.entries[it]) },
                    modifier = Modifier.padding(start = TEXT_INSET, end = ROW_INSET, bottom = 14.dp),
                )
            }
            val preferUsbDacTitle = stringResource(R.string.prefer_usb_dac)
            row(preferUsbDacTitle, "headphone", "output") {
                SettingsSubRow(
                    title = preferUsbDacTitle,
                    checked = preferUsbDac,
                    onCheckedChange = AppSettings::setPreferUsbDac,
                    badge = stringResource(R.string.connected).takeIf { outputStatus.isUsb },
                )
            }
            val bitPerfectTitle = stringResource(R.string.bit_perfect_output)
            row(bitPerfectTitle, "usb", "dac", "exclusive", "hi-res", "bitperfect") {
                SettingsRow(
                    icon = SfIcons.Usb,
                    title = bitPerfectTitle,
                    subtitleContent = {
                        Column {
                            Text(
                                text = bitPerfectSubtitle(bitPerfectMode, bitPerfectStatus),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = bitPerfectMode.localizedLabel(),
                                modifier = Modifier.padding(top = 2.dp),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    },
                    onClick = { onOpenChoice(SettingsChoiceKind.BIT_PERFECT) },
                )
            }
            dacVolume?.let { volume ->
                val dacVolumeTitle = stringResource(R.string.dac_volume)
                row(dacVolumeTitle, "volume", "usb", "dac", divided = false) {
                    SliderRow(
                        icon = SfIcons.VolumeUp,
                        title = dacVolumeTitle,
                        subtitle = stringResource(R.string.dac_volume_subtitle),
                        value = "%.1f dB".format(volume.currentDb),
                        sliderValue = volume.currentDb.toFloat(),
                        onSliderValue = { BitPerfectOutput.setHardwareVolume(it.toDouble()) },
                        valueRange = volume.minDb.toFloat()..volume.maxDb.toFloat(),
                        steps = 0,
                    )
                }
            }
            if (bitPerfectMode == BitPerfectMode.USB_DIRECT) {
                val fixedVolumeTitle = stringResource(R.string.usb_allow_fixed_volume)
                row(fixedVolumeTitle, "volume", "usb", "dac", divided = false) {
                    SettingsSubRow(
                        title = fixedVolumeTitle,
                        subtitle = stringResource(R.string.usb_allow_fixed_volume_subtitle),
                        checked = usbAllowFixedVolume,
                        onCheckedChange = { on ->
                            if (on) onConfirmFixedVolume() else AppSettings.setUsbAllowFixedVolume(false)
                        },
                    )
                }
            }
            if (bitPerfectMode != BitPerfectMode.OFF && bitPerfectMode.isSupported) {
                val convertTitle = stringResource(R.string.convert_for_limited_dac)
                row(convertTitle, "convert", "resample", "usb", "dac", "bitperfect", divided = false) {
                    SettingsSubRow(
                        title = convertTitle,
                        subtitle = stringResource(R.string.convert_for_limited_dac_subtitle),
                        checked = convertForLimitedDac,
                        onCheckedChange = AppSettings::setConvertForLimitedDac,
                    )
                }
            }
            val loudnessTitle = stringResource(R.string.loudness_normalization)
            row(loudnessTitle, "loudness", "volume", "normalize", "replaygain", "lufs") {
                BypassedByBitPerfect(bitPerfectReady) {
                    SettingsRow(
                        icon = SfIcons.VolumeUp,
                        title = loudnessTitle,
                        subtitle = stringResource(R.string.loudness_normalization_subtitle),
                        trailing = {
                            IosSwitch(
                                checked = loudnessNormalization,
                                onCheckedChange = AppSettings::setLoudnessNormalization,
                            )
                        },
                        onClick = { AppSettings.setLoudnessNormalization(!loudnessNormalization) },
                    )
                }
            }
            val loudnessSpeakerTitle = stringResource(R.string.loudness_off_on_speaker)
            row(loudnessSpeakerTitle, "loudness", "speaker", "normalize") {
                BypassedByBitPerfect(bitPerfectReady) {
                    SettingsSubRow(
                        title = loudnessSpeakerTitle,
                        checked = loudnessOffOnSpeaker,
                        onCheckedChange = AppSettings::setLoudnessOffOnSpeaker,
                    )
                }
            }
            if (!smartFade) {
                val crossfadeTitle = stringResource(R.string.crossfade)
                row(crossfadeTitle, "fade", "gapless") {
                    BypassedByBitPerfect(bitPerfectReady) {
                        SliderRow(
                            icon = SfIcons.Waves,
                            title = crossfadeTitle,
                            subtitle = stringResource(R.string.crossfade_subtitle),
                            value = if (crossfade == 0) stringResource(R.string.off) else "${crossfade}s",
                            sliderValue = crossfade.toFloat(),
                            onSliderValue = { AppSettings.setCrossfadeSeconds(it.roundToInt()) },
                            valueRange = 0f..12f,
                            steps = 11,
                        )
                    }
                }
            }
            val automixTitle = stringResource(R.string.automix)
            val artTransitionTitle = stringResource(R.string.automix_art_transition)
            val miniArtTransitionTitle = stringResource(R.string.automix_mini_art_transition)
            row(
                automixTitle, "crossfade", "smart fade", "mix", "beta",
                artTransitionTitle.takeIf { smartFade }, miniArtTransitionTitle.takeIf { smartFade },
            ) {
                BypassedByBitPerfect(bitPerfectReady) {
                    SettingsRow(
                        icon = SfIcons.AutoAwesome,
                        title = automixTitle,
                        badge = stringResource(R.string.beta),
                        subtitle = stringResource(
                            if (smartFade) R.string.automix_enabled_subtitle else R.string.automix_disabled_subtitle,
                        ),
                        trailing = {
                            IosSwitch(
                                checked = smartFade,
                                onCheckedChange = AppSettings::setSmartFadeEnabled,
                            )
                        },
                        onClick = { AppSettings.setSmartFadeEnabled(!smartFade) },
                    )
                    if (smartFade) {
                        val artwork by AppSettings.autoMixArtwork.collectAsStateWithLifecycle()
                        SettingsSubRow(
                            title = artTransitionTitle,
                            subtitle = stringResource(R.string.automix_art_transition_subtitle),
                            checked = artwork.artTransition,
                            onCheckedChange = AppSettings::setAutoMixArtTransition,
                            enabled = !bitPerfectReady,
                            subtitleEndPadding = 12.dp,
                        )
                        SettingsSubRow(
                            title = miniArtTransitionTitle,
                            subtitle = stringResource(R.string.automix_mini_art_transition_subtitle),
                            checked = artwork.miniPlayerTransition,
                            onCheckedChange = AppSettings::setAutoMixMiniPlayerTransition,
                            enabled = !bitPerfectReady,
                            titleMaxLines = 2,
                            subtitleEndPadding = 12.dp,
                        )
                    }
                }
            }
            val karaokeTitle = stringResource(R.string.karaoke_setting)
            row(karaokeTitle, "karaoke", "sing", "stems", "vocals", "beta") {
                val karaokeFeature by AppSettings.karaokeFeature.collectAsStateWithLifecycle()
                val karaokeUnsupported by app.ciel.haze.playback.karaoke.KaraokeDevice.unsupported
                    .collectAsStateWithLifecycle()
                val setKaraoke = { on: Boolean ->
                    if (on) KaraokeAlert.asking = true else AppSettings.setKaraokeFeature(false)
                }
                SettingsRow(
                    icon = SfIcons.MusicMicrophone,
                    title = karaokeTitle,
                    badge = stringResource(R.string.beta),
                    subtitle = stringResource(
                        if (karaokeUnsupported) R.string.karaoke_setting_unsupported else R.string.karaoke_setting_subtitle,
                    ),
                    trailing = { IosSwitch(checked = karaokeFeature, onCheckedChange = setKaraoke) },
                    onClick = { setKaraoke(!karaokeFeature) },
                )
            }
            val automixModelTitle = stringResource(R.string.automix_model)
            row(automixModelTitle, "automix", "karaoke", "model", "download", "storage", "free space") {
                val modelMb = (AutomixModels.totalBytes / 1_000_000).toInt()
                when (val model = automixModels) {
                    is AutomixModels.State.Downloading -> SettingsRow(
                        icon = SfIcons.Download,
                        title = automixModelTitle,
                        subtitle = stringResource(
                            R.string.automix_models_downloading,
                            modelMb,
                            (model.fraction * 100).toInt(),
                        ),
                    )
                    AutomixModels.State.Failed -> SettingsRow(
                        icon = SfIcons.Download,
                        title = automixModelTitle,
                        subtitleContent = {
                            SubtitleWithAction(
                                stringResource(R.string.automix_models_failed),
                                stringResource(R.string.retry),
                            )
                        },
                        onClick = AutomixModels::download,
                        trailing = {},
                    )
                    AutomixModels.State.Ready -> SettingsRow(
                        icon = SfIcons.Downloaded,
                        title = automixModelTitle,
                        subtitleContent = {
                            SubtitleWithAction(
                                stringResource(R.string.automix_model_ready, (AutomixModels.presentBytes / 1_000_000).toInt()),
                                stringResource(R.string.delete),
                                actionColor = MaterialTheme.colorScheme.error,
                            )
                        },
                        onClick = { confirmDeleteAutomixModel = true },
                        trailing = {},
                    )
                    AutomixModels.State.Missing -> SettingsRow(
                        icon = SfIcons.Download,
                        title = automixModelTitle,
                        subtitleContent = {
                            SubtitleWithAction(
                                stringResource(R.string.automix_model_missing),
                                stringResource(R.string.automix_model_download, (AutomixModels.missingBytes / 1_000_000).toInt()),
                            )
                        },
                        onClick = AutomixModels::download,
                        trailing = {},
                    )
                }
            }
            val automixPerformanceTitle = stringResource(R.string.automix_performance)
            row(automixPerformanceTitle, "cpu", "battery") {
                BypassedByBitPerfect(bitPerfectReady) {
                    SettingsRow(
                        icon = SfIcons.Tune,
                        title = automixPerformanceTitle,
                        subtitle = stringResource(R.string.automix_performance_subtitle),
                        value = automixPerformance.localizedLabel(),
                        onClick = { onOpenChoice(SettingsChoiceKind.AUTOMIX_PERFORMANCE) },
                    )
                }
            }
            val skipSilenceTitle = stringResource(R.string.skip_silence)
            row(skipSilenceTitle, "silence") {
                BypassedByBitPerfect(bitPerfectReady) {
                    SettingsRow(
                        icon = SfIcons.VolumeOff,
                        title = skipSilenceTitle,
                        subtitle = if (outputStatus.actualEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
                            stringResource(R.string.skip_silence_float_subtitle)
                        } else {
                            stringResource(R.string.skip_silence_subtitle)
                        },
                        trailing = {
                            IosSwitch(
                                checked = skipSilence,
                                onCheckedChange = AppSettings::setSkipSilence,
                            )
                        },
                        onClick = { AppSettings.setSkipSilence(!skipSilence) },
                    )
                }
            }
            val hapticFeedbackTitle = stringResource(R.string.haptic_feedback)
            row(hapticFeedbackTitle, "haptic", "vibration", "feedback", "touch") {
                SettingsRow(
                    icon = SfIcons.SmartButton,
                    title = hapticFeedbackTitle,
                    subtitle = stringResource(R.string.haptic_feedback_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = hapticFeedback,
                            onCheckedChange = AppSettings::setHapticFeedbackEnabled,
                        )
                    },
                    onClick = { AppSettings.setHapticFeedbackEnabled(!hapticFeedback) },
                )
            }
            if (hapticFeedback) {
                val strengthTitle = stringResource(R.string.haptic_strength)
                row(strengthTitle, "haptic", "vibration", "strength", "stronger", "weaker") {
                    val haptics = rememberHaptics()
                    SliderRow(
                        icon = SfIcons.SmartButton,
                        title = strengthTitle,
                        subtitle = stringResource(R.string.haptic_strength_subtitle),
                        value = "${(hapticStrength * 100).roundToInt()}%",
                        sliderValue = hapticStrength,
                        onSliderValue = {
                            if (it != hapticStrength) {
                                AppSettings.setHapticStrength(it)
                                haptics.play(Haptic.Select)
                            }
                        },
                        valueRange = HapticsSettings.MIN_STRENGTH..HapticsSettings.MAX_STRENGTH,
                        steps = 5,
                    )
                }
                val splashTitle = stringResource(R.string.haptic_splash)
                row(splashTitle, "haptic", "vibration", "splash", "opening", "spin") {
                    SettingsRow(
                        icon = SfIcons.SmartButton,
                        title = splashTitle,
                        subtitle = stringResource(R.string.haptic_splash_subtitle),
                        trailing = {
                            IosSwitch(checked = splashHaptic, onCheckedChange = AppSettings::setSplashHaptic)
                        },
                        onClick = { AppSettings.setSplashHaptic(!splashHaptic) },
                    )
                }
            }
            val sleepTimerFadeOutTitle = stringResource(R.string.sleep_timer_fade_out)
            row(sleepTimerFadeOutTitle, "sleep", "timer", "fade") {
                SettingsRow(
                    icon = SfIcons.SleepTimer,
                    title = sleepTimerFadeOutTitle,
                    subtitle = stringResource(R.string.sleep_timer_fade_out_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = sleepTimerFadeOut,
                            onCheckedChange = AppSettings::setSleepTimerFadeOut,
                        )
                    },
                    onClick = { AppSettings.setSleepTimerFadeOut(!sleepTimerFadeOut) },
                )
            }
            val autoPlayOnBluetoothConnectionTitle = stringResource(R.string.auto_play_on_bluetooth_connection)
            row(autoPlayOnBluetoothConnectionTitle, "bluetooth", "auto", "play") {
                SettingsRow(
                    icon = CielIcons.BluetoothBroadcast,
                    title = autoPlayOnBluetoothConnectionTitle,
                    subtitle = stringResource(R.string.auto_play_on_bluetooth_connection_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = autoPlayOnBluetoothConnection,
                            onCheckedChange = AppSettings::setAutoPlayOnBluetoothConnection,
                        )
                    },
                    onClick = { AppSettings.setAutoPlayOnBluetoothConnection(!autoPlayOnBluetoothConnection) },
                )
            }
            val spatialAudioTitle = stringResource(R.string.spatial_audio)
            row(spatialAudioTitle, "surround", "3d") {
                BypassedByBitPerfect(bitPerfectReady) {
                    SettingsRow(
                        icon = SfIcons.SurroundSound,
                        title = spatialAudioTitle,
                        subtitle = if (playingDolbyAtmos) {
                            stringResource(R.string.spatial_audio_atmos_subtitle)
                        } else {
                            stringResource(R.string.spatial_audio_subtitle)
                        },
                        trailing = {
                            IosSwitch(
                                checked = spatialAudio,
                                onCheckedChange = AppSettings::setSpatialAudio,
                            )
                        },
                        onClick = { AppSettings.setSpatialAudio(!spatialAudio) },
                    )
                }
            }
            val eightDAudioTitle = "8D audio"
            row(eightDAudioTitle, "orbit", "panning", "stereo") {
                BypassedByBitPerfect(bitPerfectReady) {
                    SettingsRow(
                        iconContent = {
                            SymbolIcon(
                                symbol = sfSymbol("water.waves"),
                                contentDescription = null,
                                selected = eightDAudio.enabled,
                            )
                        },
                        title = eightDAudioTitle,
                        subtitle = "Slow stereo orbit with ${"%.2f".format(eightDAudio.rotationSpeedHz)} Hz rotation",
                        trailing = {
                            IosSwitch(
                                checked = eightDAudio.enabled,
                                onCheckedChange = { AppSettings.setEightDAudio(eightDAudio.copy(enabled = it)) },
                            )
                        },
                        onClick = { AppSettings.setEightDAudio(eightDAudio.copy(enabled = !eightDAudio.enabled)) },
                    )
                }
            }
            val reverbAudioTitle = "Room reverb"
            row(reverbAudioTitle, "echo", "room", "ambience") {
                BypassedByBitPerfect(bitPerfectReady) {
                    SettingsRow(
                        iconContent = {
                            SymbolIcon(
                                symbol = sfSymbol("waveform.path"),
                                contentDescription = null,
                                selected = reverbAudio.enabled,
                            )
                        },
                        title = reverbAudioTitle,
                        subtitle = "Room size ${"%.0f".format(reverbAudio.roomSize * 100)}% · mix ${"%.0f".format(reverbAudio.mix * 100)}%",
                        trailing = {
                            IosSwitch(
                                checked = reverbAudio.enabled,
                                onCheckedChange = { AppSettings.setReverbAudio(reverbAudio.copy(enabled = it)) },
                            )
                        },
                        onClick = { AppSettings.setReverbAudio(reverbAudio.copy(enabled = !reverbAudio.enabled)) },
                    )
                }
            }
            val audioLabTitle = "Audio Lab"
            row(audioLabTitle, "audio effects", "room reverb", "8d") {
                BypassedByBitPerfect(bitPerfectReady) {
                    SettingsRow(
                        icon = SfIcons.GraphicEq,
                        title = audioLabTitle,
                        subtitle = "Adjust how the sound moves, the room size and the echo",
                        onClick = { showAudioLab = true },
                    )
                }
            }
            val equalizerTitle = stringResource(R.string.equalizer)
            row(equalizerTitle, "eq", "bass", "treble") {
                BypassedByBitPerfect(bitPerfectReady) {
                    SettingsRow(
                        icon = SfIcons.Tune,
                        title = equalizerTitle,
                        subtitle = stringResource(R.string.equalizer_subtitle),
                        onClick = onEqualizer,
                    )
                }
            }
        }

        if (shows(SettingsCategory.CONTENT_PREFERENCES)) SearchableSettingsGroup(search, header = stringResource(R.string.content_preferences)) {
            val customizeHomeTitle = stringResource(R.string.customize_home)
            row(customizeHomeTitle, "home", "feed", "sections", "reorder", "layout") {
                SettingsRow(
                    icon = SfIcons.Apps,
                    title = customizeHomeTitle,
                    subtitle = stringResource(R.string.customize_home_subtitle),
                    onClick = onCustomizeHome,
                )
            }
            val speedDialTitle = stringResource(R.string.speed_dial)
            row(speedDialTitle, "speed dial", "listen again", "most played", "grid", "home", "feed") {
                SettingsRow(
                    icon = SfIcons.Apps,
                    title = speedDialTitle,
                    subtitle = stringResource(R.string.speed_dial_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = homeSpeedDial,
                            onCheckedChange = AppSettings::setHomeSpeedDial,
                        )
                    },
                    onClick = { AppSettings.setHomeSpeedDial(!homeSpeedDial) },
                )
            }
            val replaceVideosTitle = stringResource(R.string.prefer_music_only)
            row(replaceVideosTitle, "video", "audio", "music video", "convert", "song", "replace", "track") {
                SettingsRow(
                    icon = SfIcons.Video,
                    title = replaceVideosTitle,
                    subtitle = stringResource(R.string.prefer_music_only_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = preferMusicOnly,
                            onCheckedChange = AppSettings::setPreferMusicOnly,
                        )
                    },
                    onClick = { AppSettings.setPreferMusicOnly(!preferMusicOnly) },
                )
            }
            val hideRecentsTitle = stringResource(R.string.hide_recents)
            row(hideRecentsTitle, "recents", "recent", "history", "feed", "home") {
                SettingsRow(
                    icon = SfIcons.VisibilityOff,
                    title = hideRecentsTitle,
                    trailing = {
                        IosSwitch(
                            checked = hideRecents,
                            onCheckedChange = AppSettings::setHideRecents,
                        )
                    },
                    onClick = { AppSettings.setHideRecents(!hideRecents) },
                )
            }
            val hideHomeVideosTitle = stringResource(R.string.hide_home_videos)
            row(hideHomeVideosTitle, "video", "music video", "feed", "home") {
                SettingsRow(
                    icon = SfIcons.VisibilityOff,
                    title = hideHomeVideosTitle,
                    subtitle = stringResource(R.string.hide_home_videos_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = hideHomeVideos,
                            onCheckedChange = AppSettings::setHideHomeVideos,
                        )
                    },
                    onClick = { AppSettings.setHideHomeVideos(!hideHomeVideos) },
                )
            }
            val hideTopPicksTitle = stringResource(R.string.hide_top_picks)
            row(hideTopPicksTitle, "top picks", "recommendations", "feed", "home") {
                SettingsRow(
                    icon = SfIcons.AutoAwesome,
                    title = hideTopPicksTitle,
                    trailing = {
                        IosSwitch(
                            checked = hideTopPicks,
                            onCheckedChange = AppSettings::setHideTopPicks,
                        )
                    },
                    onClick = { AppSettings.setHideTopPicks(!hideTopPicks) },
                )
            }
            val hideHomeMoodsTitle = stringResource(R.string.hide_home_moods)
            row(hideHomeMoodsTitle, "mood", "moods", "find your mood", "feed", "home") {
                SettingsRow(
                    icon = SfIcons.Star,
                    title = hideHomeMoodsTitle,
                    trailing = {
                        IosSwitch(
                            checked = hideHomeMoods,
                            onCheckedChange = AppSettings::setHideHomeMoods,
                        )
                    },
                    onClick = { AppSettings.setHideHomeMoods(!hideHomeMoods) },
                )
            }
            val hideHomeChipsTitle = stringResource(R.string.hide_home_chips)
            row(hideHomeChipsTitle, "chips", "categories", "tabs", "podcasts", "relax", "feed", "home") {
                SettingsRow(
                    icon = SfIcons.VisibilityOff,
                    title = hideHomeChipsTitle,
                    trailing = {
                        IosSwitch(
                            checked = hideHomeChips,
                            onCheckedChange = AppSettings::setHideHomeChips,
                        )
                    },
                    onClick = { AppSettings.setHideHomeChips(!hideHomeChips) },
                )
            }
            val squareVideoThumbnailsTitle = stringResource(R.string.square_video_thumbnails)
            row(squareVideoThumbnailsTitle, "video", "thumbnail", "cover", "artwork", "player") {
                SettingsRow(
                    icon = SfIcons.Apps,
                    title = squareVideoThumbnailsTitle,
                    subtitle = stringResource(R.string.square_video_thumbnails_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = squareVideoThumbnails,
                            onCheckedChange = AppSettings::setSquareVideoThumbnails,
                        )
                    },
                    onClick = { AppSettings.setSquareVideoThumbnails(!squareVideoThumbnails) },
                )
            }
        }

        if (shows(SettingsCategory.APPEARANCE)) SearchableSettingsGroup(search, header = stringResource(R.string.appearance)) {
            val themeTitle = stringResource(R.string.theme)
            row(themeTitle, "dark mode", "light mode") {
                SettingsRow(icon = Glyphs.Brightness4, title = themeTitle)
                SegmentedControl(
                    options = ThemeMode.entries.map { it.localizedLabel() },
                    selectedIndex = ThemeMode.entries.indexOf(theme),
                    onSelect = { AppSettings.setThemeMode(ThemeMode.entries[it]) },
                    modifier = Modifier.padding(start = ROW_INSET, end = ROW_INSET, bottom = 14.dp),
                )
            }
            val fontTitle = stringResource(R.string.font)
            row(fontTitle, "typeface", "sf pro", "legacy") {
                SettingsRow(
                    icon = SfIcons.Font,
                    title = fontTitle,
                    subtitle = appFont.description(),
                    value = appFont.localizedLabel(),
                    onClick = { onOpenChoice(SettingsChoiceKind.FONT) },
                )
            }
            val reduceAnimationTitle = stringResource(R.string.reduce_animation)
            row(reduceAnimationTitle, "motion") {
                SettingsRow(
                    icon = SfIcons.MotionPhotosOff,
                    title = reduceAnimationTitle,
                    subtitle = stringResource(R.string.reduce_animation_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = reduceAnimation,
                            onCheckedChange = AppSettings::setReduceAnimation,
                        )
                    },
                    onClick = { AppSettings.setReduceAnimation(!reduceAnimation) },
                )
            }
            val reduceDynamicBlurTitle = stringResource(R.string.reduce_dynamic_blur)
            row(reduceDynamicBlurTitle, "blur", "performance") {
                SettingsRow(
                    icon = SfIcons.BlurOff,
                    title = reduceDynamicBlurTitle,
                    subtitle = stringResource(R.string.reduce_dynamic_blur_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = reduceDynamicBlur,
                            onCheckedChange = AppSettings::setReduceDynamicBlur,
                        )
                    },
                    onClick = { AppSettings.setReduceDynamicBlur(!reduceDynamicBlur) },
                )
            }
            val neteaseFeaturesTitle = stringResource(R.string.netease_features)
            row(neteaseFeaturesTitle, "netease", "163", "charts", "daily", "scrobble", "cloud", "upload") {
                SettingsRow(
                    icon = SfIcons.Cloud,
                    title = neteaseFeaturesTitle,
                    subtitle = stringResource(R.string.netease_features_summary),
                    trailing = {
                        IosSwitch(checked = neteaseFeatures, onCheckedChange = AppSettings::setNeteaseFeatures)
                    },
                    onClick = { AppSettings.setNeteaseFeatures(!neteaseFeatures) },
                )
            }
            val homeStudioTitle = stringResource(R.string.home_studio_button)
            row(homeStudioTitle, "studio", "playlist", "home", "button", "ai") {
                val on by AppSettings.homeStudioButton.collectAsStateWithLifecycle()
                SettingsRow(
                    icon = SfIcons.AutoAwesome,
                    title = homeStudioTitle,
                    subtitle = stringResource(R.string.home_studio_button_subtitle),
                    trailing = { IosSwitch(checked = on, onCheckedChange = AppSettings::setHomeStudioButton) },
                    onClick = { AppSettings.setHomeStudioButton(!on) },
                )
            }
            val recognitionTitle = stringResource(R.string.song_recognition)
            row(recognitionTitle, "recognition", "shazam", "identify", "listen", "home", "button") {
                val on by AppSettings.homeRecognitionButton.collectAsStateWithLifecycle()
                val context = LocalContext.current
                fun set(value: Boolean) {
                    AppSettings.setHomeRecognitionButton(value)
                    if (value) app.ciel.haze.recognition.SongIndex.refresh(context)
                }
                SettingsRow(
                    icon = SfIcons.GraphicEq,
                    title = recognitionTitle,
                    subtitle = stringResource(R.string.song_recognition_subtitle),
                    trailing = { IosSwitch(checked = on, onCheckedChange = ::set) },
                    onClick = { set(!on) },
                )
            }
            val searchPopupTitle = stringResource(R.string.search_popup_title)
            row(searchPopupTitle, "search", "popup", "tab", "layout") {
                val popup by AppSettings.searchPopup.collectAsStateWithLifecycle()
                SettingsRow(
                    icon = Glyphs.Search,
                    title = searchPopupTitle,
                    subtitle = stringResource(R.string.search_popup_subtitle),
                    trailing = { IosSwitch(checked = popup, onCheckedChange = AppSettings::setSearchPopup) },
                    onClick = { AppSettings.setSearchPopup(!popup) },
                )
            }
            val disableBlendEffectsTitle = stringResource(R.string.disable_blend_effects)
            row(disableBlendEffectsTitle, "blend", "blending", "colour", "color", "tint", "player", "menu") {
                SettingsRow(
                    icon = SfIcons.Gradient,
                    title = disableBlendEffectsTitle,
                    subtitle = stringResource(R.string.disable_blend_effects_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = disableBlendEffects,
                            onCheckedChange = AppSettings::setDisableBlendEffects,
                        )
                    },
                    onClick = { AppSettings.setDisableBlendEffects(!disableBlendEffects) },
                )
            }
            val liquidGlassTitle = stringResource(R.string.liquid_glass)
            row(liquidGlassTitle, "glass", "blur") {
                SettingsRow(
                    icon = SfIcons.AutoAwesome,
                    title = liquidGlassTitle,
                    subtitle = stringResource(
                        if (liquidGlassSupported) {
                            R.string.liquid_glass_subtitle
                        } else {
                            R.string.liquid_glass_unavailable
                        },
                    ),
                    enabled = liquidGlassSupported,
                    trailing = {
                        IosSwitch(
                            checked = liquidGlass,
                            onCheckedChange = AppSettings::setLiquidGlass,
                            enabled = liquidGlassSupported,
                        )
                    },
                    onClick = { AppSettings.setLiquidGlass(!liquidGlass) },
                )
            }
            if (liquidGlass && liquidGlassSupported) {
                val glassPerformanceTitle = stringResource(R.string.glass_performance)
                row(glassPerformanceTitle, "glass", "performance", "refraction", "frosted", "lag", divided = false) {
                    SettingsSubRow(
                        title = glassPerformanceTitle,
                        checked = glassPerformance,
                        onCheckedChange = AppSettings::setGlassPerformance,
                    )
                }
                val tintedPopupsTitle = stringResource(R.string.tinted_popups)
                row(tintedPopupsTitle, "glass", "popup", "menu", "sheet", "dialog", "tint", "frosted", divided = false) {
                    SettingsSubRow(
                        title = tintedPopupsTitle,
                        subtitle = stringResource(R.string.tinted_popups_summary),
                        checked = tintedPopups,
                        onCheckedChange = AppSettings::setTintedPopups,
                    )
                }
                val glassTuningTitle = stringResource(R.string.glass_tuning)
                row(glassTuningTitle, "glass", "blur", "lens", "preset", "tint", divided = false) {
                    SettingsRow(
                        title = glassTuningTitle,
                        subtitle = stringResource(R.string.glass_tuning_summary),
                        onClick = { showGlassTuning = true },
                    )
                }
                val progressiveBlurTitle = stringResource(R.string.progressive_blur)
                row(progressiveBlurTitle, "blur", "status bar", "top", divided = false) {
                    SettingsSubRow(
                        title = progressiveBlurTitle,
                        checked = progressiveBlur,
                        onCheckedChange = AppSettings::setProgressiveBlur,
                    )
                }
            }
            if (fullBleedArtworkAvailable(windowWidth)) {
                val fullScreenCoverArtTitle = stringResource(R.string.full_screen_cover_art)
                row(fullScreenCoverArtTitle, "artwork", "player") {
                    SettingsRow(
                        icon = SfIcons.Fullscreen,
                        title = fullScreenCoverArtTitle,
                        subtitle = stringResource(R.string.full_screen_cover_art_subtitle),
                        trailing = {
                            IosSwitch(
                                checked = fullBleedArtwork,
                                onCheckedChange = AppSettings::setFullBleedArtwork,
                            )
                        },
                        onClick = { AppSettings.setFullBleedArtwork(!fullBleedArtwork) },
                    )
                }
            }
            val fullScreenDetailCoverTitle = stringResource(R.string.full_screen_detail_cover)
            row(fullScreenDetailCoverTitle, "artwork", "album", "playlist", "cover") {
                SettingsRow(
                    icon = SfIcons.Fullscreen,
                    title = fullScreenDetailCoverTitle,
                    subtitle = stringResource(R.string.full_screen_detail_cover_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = fullBleedDetailArtwork,
                            onCheckedChange = AppSettings::setFullBleedDetailArtwork,
                        )
                    },
                    onClick = { AppSettings.setFullBleedDetailArtwork(!fullBleedDetailArtwork) },
                )
            }
            val showTotalDurationTitle = stringResource(R.string.show_total_duration)
            row(showTotalDurationTitle, "seek bar", "remaining time", "duration", "song length") {
                SettingsRow(
                    icon = SfIcons.Clock,
                    title = showTotalDurationTitle,
                    subtitle = stringResource(R.string.show_total_duration_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = showTotalDuration,
                            onCheckedChange = AppSettings::setShowTotalDuration,
                        )
                    },
                    onClick = { AppSettings.setShowTotalDuration(!showTotalDuration) },
                )
            }
            val playerThemeTitle = stringResource(R.string.player_theme)
            row(playerThemeTitle, "background", "player", "mesh", "gradient", "legacy", "simple", "blur") {
                SettingsRow(
                    icon = SfIcons.Gradient,
                    title = playerThemeTitle,
                    subtitle = playerTheme.description(),
                )
                SegmentedControl(
                    options = PlayerTheme.entries.map { it.localizedLabel() },
                    selectedIndex = PlayerTheme.entries.indexOf(playerTheme),
                    onSelect = { AppSettings.setPlayerTheme(PlayerTheme.entries[it]) },
                    modifier = Modifier.padding(start = ROW_INSET, end = ROW_INSET, bottom = 14.dp),
                )
            }
            val animatedCoverArtTitle = stringResource(R.string.animated_cover_art)
            row(animatedCoverArtTitle, "canvas", "video", "spotify") {
                SettingsRow(
                    icon = SfIcons.Animation,
                    title = animatedCoverArtTitle,
                    subtitle = stringResource(R.string.animated_cover_art_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = animatedCanvas,
                            onCheckedChange = AppSettings::setAnimatedCanvas,
                        )
                    },
                    onClick = { AppSettings.setAnimatedCanvas(!animatedCanvas) },
                )
            }
            val disableArtistVideoTitle = stringResource(R.string.disable_artist_video)
            row(disableArtistVideoTitle, "artist", "video", "motion") {
                SettingsRow(
                    icon = SfIcons.Video,
                    title = disableArtistVideoTitle,
                    subtitle = stringResource(R.string.disable_artist_video_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = disableArtistVideo,
                            onCheckedChange = AppSettings::setDisableArtistVideo,
                        )
                    },
                    onClick = { AppSettings.setDisableArtistVideo(!disableArtistVideo) },
                )
            }
            if (animatedCanvas) {
                val coverCellularTitle = stringResource(R.string.animated_cover_cellular)
                row(coverCellularTitle, "canvas", "cellular", divided = false) {
                    SettingsSubRow(
                        title = coverCellularTitle,
                        checked = canvasOverCellular,
                        onCheckedChange = AppSettings::setCanvasOverCellular,
                    )
                }
            }
            if (animatedCanvas) {
                val orderTitle = stringResource(R.string.canvas_order)
                row(orderTitle, "canvas", "community", "order", "apple", "tidal", "spotify", divided = false) {
                    val order by AppSettings.canvasOrder.collectAsStateWithLifecycle()
                    Column {
                        Text(
                            text = orderTitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = ROW_INSET, end = ROW_INSET, top = 6.dp, bottom = 2.dp),
                        )
                        ReorderableRows(
                            addons = order,
                            id = { it.name },
                            onReorder = AppSettings::setCanvasOrder,
                        ) { rank, provider, handle ->
                            SettingsRow(
                                icon = SfIcons.Animation,
                                title = "$rank  " + if (provider == app.ciel.haze.data.canvas.CanvasProvider.COMMUNITY) {
                                    stringResource(R.string.canvas_community)
                                } else {
                                    provider.label
                                },
                                trailing = handle,
                            )
                        }
                    }
                }
            }
            if (animatedCanvas) {
                val spotifyCanvasTitle = stringResource(R.string.integrate_spotify_canvas)
                row(spotifyCanvasTitle, "spotify", "canvas", divided = false) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onSpotifyCanvasAuth)
                            .padding(start = ROW_INSET, end = ROW_INSET, top = 4.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = spotifyCanvasTitle,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Chevron()
                    }
                }
            }
            val artistSignaturesTitle = stringResource(R.string.artist_signatures)
            row(artistSignaturesTitle, "signature", "artist", "logo") {
                SettingsRow(
                    icon = SfIcons.Draw,
                    title = artistSignaturesTitle,
                    subtitle = stringResource(R.string.artist_signatures_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = signatureApiEnabled,
                            onCheckedChange = AppSettings::setSignatureApiEnabled,
                        )
                    },
                    onClick = { AppSettings.setSignatureApiEnabled(!signatureApiEnabled) },
                )
            }
            if (signatureApiEnabled) {
                val signatureUrlTitle = stringResource(R.string.artist_signatures_url)
                row(signatureUrlTitle, "signature", "api", "url", divided = false) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onEditSignatureApi)
                            .padding(start = ROW_INSET, end = ROW_INSET, top = 4.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = signatureApiUrl.ifBlank {
                                stringResource(R.string.artist_signatures_unconfigured)
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Chevron()
                    }
                }
            }
            val lyricsHidden = hideLyricsPreview || !syncedLyrics
            val setLyricsHidden: (Boolean) -> Unit = { hide ->
                AppSettings.setHideLyricsPreview(hide)
                if (!hide && !syncedLyrics) AppSettings.setSyncedLyrics(true)
            }
            val hideLyricsTitle = stringResource(R.string.hide_lyrics_preview)
            row(hideLyricsTitle, "lyrics", "hide", "preview", "synced", "translation", "lrclib") {
                SettingsRow(
                    icon = SfIcons.VisibilityOff,
                    title = hideLyricsTitle,
                    subtitle = stringResource(R.string.hide_lyrics_preview_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = lyricsHidden,
                            onCheckedChange = setLyricsHidden,
                        )
                    },
                    onClick = { setLyricsHidden(!lyricsHidden) },
                )
            }
            if (syncedLyrics) {
                val lyricsBlurTitle = stringResource(R.string.blur_unfocused_lyrics)
                row(lyricsBlurTitle, "lyrics", "blur") {
                    SettingsRow(
                        icon = SfIcons.BlurOn,
                        title = lyricsBlurTitle,
                        subtitle = stringResource(R.string.blur_unfocused_lyrics_subtitle),
                        trailing = {
                            IosSwitch(
                                checked = lyricsBlur,
                                onCheckedChange = AppSettings::setLyricsBlur,
                            )
                        },
                        onClick = { AppSettings.setLyricsBlur(!lyricsBlur) },
                    )
                }
                val lyricsSourcesTitle = stringResource(R.string.lyrics_sources)
                row(lyricsSourcesTitle, "lyrics", "lrclib") {
                    SettingsRow(
                        icon = SfIcons.Language,
                        title = lyricsSourcesTitle,
                        subtitle = lyricsSources
                            .sortedBy { it.ordinal }
                            .joinToString(", ") { it.label }
                            .ifEmpty { stringResource(R.string.no_lyrics_sources_enabled) },
                        trailing = { Chevron() },
                        onClick = onLyricsSources,
                    )
                }
                val translationLanguageTitle = stringResource(R.string.translation_language)
                row(translationLanguageTitle, "lyrics", "translate") {
                    SettingsRow(
                        icon = SfIcons.Translate,
                        title = translationLanguageTitle,
                        subtitle = if (translationLanguage.isBlank()) {
                            stringResource(R.string.translation_language_subtitle)
                        } else {
                            translationLanguageName(
                                translationLanguage,
                                AppCompatDelegate.getApplicationLocales().get(0) ?: LocalLocale.current.platformLocale,
                            )
                        },
                        trailing = { Chevron() },
                        onClick = onTranslationLanguage,
                    )
                }
            }
            val customizationTitle = stringResource(R.string.customization_profile)
            row(customizationTitle, "customization", "profile", "theme", "export", "import", "reset") {
                app.ciel.haze.ui.components.CustomizationSettingsRow(title = customizationTitle)
            }
        }

        if (shows(SettingsCategory.PERFORMANCE)) SearchableSettingsGroup(search, header = stringResource(R.string.performance)) {
            val highPerformanceModeTitle = stringResource(R.string.high_performance_mode)
            row(highPerformanceModeTitle, "frame rate", "refresh rate", "hz", "battery", "smooth") {
                SettingsRow(
                    icon = SfIcons.Performance,
                    title = highPerformanceModeTitle,
                    subtitle = if (highPerformanceMode) {
                        stringResource(R.string.high_performance_active, selectedPerformanceRefreshRate)
                    } else {
                        stringResource(R.string.high_performance_subtitle)
                    },
                    trailing = {
                        IosSwitch(
                            checked = highPerformanceMode,
                            onCheckedChange = { enabled ->
                                if (enabled) {
                                    showPerformanceWarning = true
                                } else {
                                    AppSettings.setHighPerformanceMode(false)
                                }
                            },
                        )
                    },
                    onClick = {
                        if (highPerformanceMode) {
                            AppSettings.setHighPerformanceMode(false)
                        } else {
                            showPerformanceWarning = true
                        }
                    },
                )
            }
            if (highPerformanceMode) {
                val refreshRateTitle = stringResource(R.string.refresh_rate)
                row(refreshRateTitle, "hz", "frame rate") {
                    SettingsRow(
                        icon = SfIcons.FrameRate,
                        title = refreshRateTitle,
                    )
                    SegmentedControl(
                        options = supportedRefreshRates.map { "$it Hz" },
                        selectedIndex = supportedRefreshRates.indexOf(selectedPerformanceRefreshRate),
                        onSelect = { index ->
                            AppSettings.setPerformanceRefreshRate(supportedRefreshRates[index])
                        },
                        modifier = Modifier.padding(
                            start = TEXT_INSET,
                            end = ROW_INSET,
                            bottom = 14.dp,
                        ),
                    )
                }
            }
        }

        if (shows(SettingsCategory.LOCAL_MUSIC)) SearchableSettingsGroup(search, header = stringResource(R.string.local_music)) {
            val localMusicFolderTitle = stringResource(R.string.local_music_folder)
            row(localMusicFolderTitle, "folder", "offline", "files") {
                SettingsRow(
                    icon = SfIcons.Folder,
                    title = localMusicFolderTitle,
                    subtitle = LocalMediaRepository.selectedFolderLabel(localMusicFolderUri)
                        ?: stringResource(R.string.all_audio_folders),
                    onClick = { localMusicFolderPicker.launch(null) },
                )
            }
            if (localMusicFolderUri.isNotBlank()) {
                val useAllAudioFoldersTitle = stringResource(R.string.use_all_audio_folders)
                row(useAllAudioFoldersTitle, "folder") {
                    SettingsRow(
                        icon = SfIcons.LibraryMusic,
                        title = useAllAudioFoldersTitle,
                        subtitle = stringResource(R.string.use_all_audio_folders_subtitle),
                        onClick = { AppSettings.setLocalMusicFolderUri("") },
                    )
                }
            }
            val filterNonMusicAudioTitle = stringResource(R.string.filter_non_music_audio)
            row(filterNonMusicAudioTitle, "podcast", "recording") {
                SettingsRow(
                    icon = SfIcons.FilterAlt,
                    title = filterNonMusicAudioTitle,
                    subtitle = stringResource(R.string.filter_non_music_audio_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = filterNonMusicAudio,
                            onCheckedChange = AppSettings::setFilterNonMusicAudio,
                        )
                    },
                    onClick = { AppSettings.setFilterNonMusicAudio(!filterNonMusicAudio) },
                )
            }
        }

        val cacheUnlimited = cacheLimitBytes == AppSettings.UNLIMITED_CACHE_LIMIT_BYTES
        val cacheLimitMb = if (cacheUnlimited) CACHE_UNLIMITED_STOP_MB else (cacheLimitBytes / (1024 * 1024)).toInt()
        val unlimitedLabel = stringResource(R.string.song_cache_unlimited)
        val cacheLimitLabel = if (cacheUnlimited) unlimitedLabel else formatCacheSize(cacheLimitMb)
        if (shows(SettingsCategory.STORAGE)) SearchableSettingsGroup(search, header = stringResource(R.string.storage)) {
            val showCacheFolderTitle = stringResource(R.string.show_cache_folder)
            row(showCacheFolderTitle, "cache", "cached songs", "library", "folder") {
                SettingsRow(
                    icon = SfIcons.Cached,
                    title = showCacheFolderTitle,
                    subtitle = stringResource(R.string.show_cache_folder_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = showCacheFolder,
                            onCheckedChange = AppSettings::setShowCacheFolder,
                        )
                    },
                    onClick = { AppSettings.setShowCacheFolder(!showCacheFolder) },
                )
            }
            val songCacheLimitTitle = stringResource(R.string.song_cache_limit)
            row(songCacheLimitTitle, "cache", "space", "unlimited") {
                SliderRow(
                    icon = SfIcons.Storage,
                    title = songCacheLimitTitle,
                    subtitle = when {
                        cacheUnlimited -> stringResource(R.string.song_cache_unlimited_subtitle)
                        cacheLimitMb > CACHE_WARNING_MB ->
                            stringResource(R.string.song_cache_large_subtitle, cacheLimitLabel)
                        else -> stringResource(R.string.song_cache_limit_subtitle)
                    },
                    value = cacheLimitLabel,
                    sliderValue = cacheLimitMb.toFloat(),
                    onSliderValue = {
                        AppSettings.setAudioCacheLimitBytes(it.roundToInt().toLong() * 1024 * 1024)
                    },
                    valueRange = (AppSettings.DEFAULT_CACHE_LIMIT_BYTES / (1024 * 1024)).toFloat()..
                        CACHE_UNLIMITED_STOP_MB.toFloat(),
                    steps = 19,
                )
            }
            val clearSongCacheTitle = stringResource(R.string.clear_song_cache)
            row(clearSongCacheTitle, "cache", "free space") {
                SettingsRow(
                    icon = SfIcons.DeleteSweep,
                    title = clearSongCacheTitle,
                    subtitle = stringResource(R.string.clear_song_cache_subtitle),
                    onClick = { confirmClearSongCache = true },
                )
            }
            val clearImageCacheTitle = stringResource(R.string.clear_image_cache)
            row(clearImageCacheTitle, "cache", "artwork", "free space") {
                SettingsRow(
                    icon = SfIcons.DeleteSweep,
                    title = clearImageCacheTitle,
                    subtitle = stringResource(R.string.clear_image_cache_subtitle),
                    onClick = {
                        val loader = SingletonImageLoader.get(context)
                        loader.memoryCache?.clear()
                        loader.diskCache?.clear()
                        Toast.makeText(context, resources.getString(R.string.image_cache_cleared), Toast.LENGTH_SHORT).show()
                    },
                )
            }
        }

        if (shows(SettingsCategory.NETWORK)) SearchableSettingsGroup(search, header = stringResource(R.string.network)) {
            val proxyTitle = stringResource(R.string.proxy)
            row(proxyTitle, "proxy", "http", "https", "socks5", "network", "connection") {
                SettingsRow(
                    icon = SfIcons.Dns,
                    title = proxyTitle,
                    subtitle = when {
                        !proxyEnabled -> stringResource(R.string.proxy_off)
                        proxyHost.isBlank() || proxyPort == 0 -> stringResource(R.string.proxy_not_configured)
                        else -> {
                            val host = if (proxyHost.contains(':')) "[$proxyHost]" else proxyHost
                            "${proxyProtocol.name} · $host:$proxyPort"
                        }
                    },
                    value = stringResource(if (proxyEnabled) R.string.proxy_on else R.string.off),
                    onClick = onEditProxy,
                )
            }
        }

        if (shows(SettingsCategory.YOUR_DATA)) SearchableSettingsGroup(search, header = stringResource(R.string.your_data)) {
            val replayTitle = stringResource(R.string.replay)
            row(replayTitle, "stats", "history", "wrapped") {
                SettingsRow(
                    icon = SfIcons.BarChart,
                    title = replayTitle,
                    subtitle = stringResource(R.string.replay_subtitle),
                    onClick = onOpenReplay,
                )
            }
            val workOutGenresTitle = stringResource(R.string.work_out_genres)
            row(workOutGenresTitle, "genre", "replay") {
                SettingsRow(
                    icon = SfIcons.LocalOffer,
                    title = workOutGenresTitle,
                    subtitle = if (replayGenres) {
                        stringResource(R.string.replay_genres_enabled_subtitle)
                    } else {
                        stringResource(R.string.replay_genres_disabled_subtitle)
                    },
                    trailing = {
                        IosSwitch(
                            checked = replayGenres,
                            onCheckedChange = AppSettings::setReplayGenres,
                        )
                    },
                    onClick = { AppSettings.setReplayGenres(!replayGenres) },
                )
            }
            val exportImportTitle = stringResource(R.string.export_import_data)
            row(exportImportTitle, "backup", "restore", "export", "import") {
                SettingsRow(
                    icon = SfIcons.FileUpload,
                    title = exportImportTitle,
                    subtitle = exportStatus ?: importStatus ?: stringResource(R.string.export_data_subtitle),
                    onClick = { chooseExportImport = true },
                )
            }
            val driveBackupTitle = stringResource(R.string.drive_backup_title)
            row(driveBackupTitle, "backup", "restore", "google", "drive", "cloud") {
                DriveBackupSettingsRow(title = driveBackupTitle, onClick = onDriveBackup)
            }
        }

        if (shows(SettingsCategory.INTELLIGENCE)) SearchableSettingsGroup(
            search,
            header = stringResource(R.string.ciel_intelligence),
            footer = stringResource(R.string.ai_models_footer),
        ) {
            val aiStates by app.ciel.haze.ai.AiModels.states.collectAsStateWithLifecycle()
            fun modelState(st: app.ciel.haze.ai.AiModels.State?, bytes: Long, context: android.content.Context): String = when (st) {
                is app.ciel.haze.ai.AiModels.State.Downloading -> context.getString(R.string.ai_model_downloading, (st.fraction * 100).toInt())
                app.ciel.haze.ai.AiModels.State.Ready -> context.getString(R.string.ai_model_ready)
                is app.ciel.haze.ai.AiModels.State.Failed -> context.getString(R.string.ai_model_failed)
                app.ciel.haze.ai.AiModels.State.NotInstalled ->
                    context.getString(R.string.ai_model_not_installed, android.text.format.Formatter.formatShortFileSize(context, bytes))
                else -> context.getString(R.string.ai_model_unavailable)
            }
            fun modelAction(id: app.ciel.haze.ai.AiModels.Id, st: app.ciel.haze.ai.AiModels.State?): (() -> Unit)? = when (st) {
                app.ciel.haze.ai.AiModels.State.Unavailable, null -> null
                app.ciel.haze.ai.AiModels.State.Ready -> ({ app.ciel.haze.ai.AiModels.delete(id) })
                is app.ciel.haze.ai.AiModels.State.Downloading -> ({ app.ciel.haze.ai.AiModels.cancel(id) })
                else -> ({ app.ciel.haze.ai.AiModels.download(id) })
            }
            fun modelButton(st: app.ciel.haze.ai.AiModels.State?, action: (() -> Unit)?): (@Composable () -> Unit)? = action?.let {
                {
                    IconButton(onClick = it) {
                        Icon(
                            if (st == app.ciel.haze.ai.AiModels.State.Ready) SfIcons.Trash else SfIcons.Download,
                            contentDescription = stringResource(
                                if (st == app.ciel.haze.ai.AiModels.State.Ready) R.string.delete else R.string.download,
                            ),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            val studioTitle = stringResource(R.string.studio_title)
            row(studioTitle, "ai", "intelligence", "playlist", "generate", "model", "download") {
                val textModel = app.ciel.haze.ai.AiModels.catalog.first { it.id == app.ciel.haze.ai.AiModels.Id.TEXT_EMBEDDING }
                val st = aiStates[textModel.id]
                val action = modelAction(textModel.id, st)
                SettingsRow(
                    icon = SfIcons.AutoAwesome,
                    title = studioTitle,
                    subtitle = stringResource(R.string.studio_settings_subtitle) + "\n" + modelState(st, textModel.bytes, LocalContext.current),
                    onClick = onOpenStudio,
                    trailing = modelButton(st, action),
                )
            }
            app.ciel.haze.ai.AiModels.catalog.filter { it.id != app.ciel.haze.ai.AiModels.Id.TEXT_EMBEDDING }.forEach { model ->
                row(model.title, "ai", "intelligence", "model", "download") {
                    val st = aiStates[model.id]
                    val action = modelAction(model.id, st)
                    SettingsRow(
                        icon = SfIcons.AutoAwesome,
                        title = model.title,
                        subtitle = modelState(st, model.bytes, LocalContext.current) + "\n" + model.purpose,
                        onClick = action,
                        trailing = modelButton(st, action),
                    )
                }
            }
            val forgetTitle = stringResource(R.string.ai_forget_taste)
            row(forgetTitle, "ai", "taste", "feedback", "reset", "privacy") {
                var cleared by remember { mutableStateOf(false) }
                SettingsRow(
                    icon = SfIcons.Trash,
                    title = forgetTitle,
                    subtitle = stringResource(if (cleared) R.string.ai_forget_taste_done else R.string.ai_forget_taste_subtitle),
                    onClick = { app.ciel.haze.ai.TasteFeedback.clear(); cleared = true },
                )
            }
        }

        if (shows(SettingsCategory.MISCELLANEOUS)) SearchableSettingsGroup(search, header = stringResource(R.string.miscellaneous)) {
            val followNightly by AppUpdateChecker.nightly.collectAsStateWithLifecycle()
            val nightlyTitle = stringResource(R.string.nightly_updates)
            row(nightlyTitle, "beta", "preview", "release", "update") {
                SettingsRow(
                    icon = SfIcons.Upgrade,
                    title = nightlyTitle,
                    subtitle = stringResource(R.string.nightly_updates_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = followNightly,
                            onCheckedChange = { AppUpdateChecker.setNightly(context, it) },
                        )
                    },
                    onClick = { AppUpdateChecker.setNightly(context, !followNightly) },
                )
            }
            val playNextOnSwipeTitle = stringResource(R.string.play_next_on_swipe)
            row(playNextOnSwipeTitle, "swipe", "queue") {
                SettingsRow(
                    icon = SfIcons.PlayNext,
                    title = playNextOnSwipeTitle,
                    subtitle = if (swipeToPlayNext) {
                        stringResource(R.string.swipe_plays_next)
                    } else {
                        stringResource(R.string.swipe_adds_to_queue)
                    },
                    trailing = {
                        IosSwitch(
                            checked = swipeToPlayNext,
                            onCheckedChange = AppSettings::setSwipeToPlayNext,
                        )
                    },
                    onClick = { AppSettings.setSwipeToPlayNext(!swipeToPlayNext) },
                )
            }
            val dontRepeatSongsTitle = stringResource(R.string.dont_repeat_songs)
            row(dontRepeatSongsTitle, "radio", "suggestions") {
                SettingsRow(
                    icon = SfIcons.Radio,
                    title = dontRepeatSongsTitle,
                    subtitle = stringResource(R.string.dont_repeat_songs_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = dontRepeatSuggestions,
                            onCheckedChange = AppSettings::setDontRepeatSuggestions,
                        )
                    },
                    onClick = { AppSettings.setDontRepeatSuggestions(!dontRepeatSuggestions) },
                )
            }
            val hideAiMusic by app.ciel.haze.data.ai.AiMusicStore.hideAll.collectAsStateWithLifecycle()
            val hideAiMusicTitle = stringResource(R.string.ai_music_hide)
            row(hideAiMusicTitle, "ai", "generated", "suno", "udio", "report") {
                SettingsRow(
                    icon = SfIcons.AutoAwesome,
                    title = hideAiMusicTitle,
                    subtitle = stringResource(R.string.ai_music_hide_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = hideAiMusic,
                            onCheckedChange = app.ciel.haze.data.ai.AiMusicStore::setHideAll,
                        )
                    },
                    onClick = { app.ciel.haze.data.ai.AiMusicStore.setHideAll(!hideAiMusic) },
                )
            }
            val hideLongSongs by app.ciel.haze.data.ai.AiMusicStore.hideLong.collectAsStateWithLifecycle()
            val hideLongSongsTitle = stringResource(R.string.hide_long_songs)
            row(hideLongSongsTitle, "long", "length", "minutes", "duration", "skip") {
                SettingsRow(
                    icon = SfIcons.Clock,
                    title = hideLongSongsTitle,
                    subtitle = stringResource(R.string.hide_long_songs_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = hideLongSongs,
                            onCheckedChange = app.ciel.haze.data.ai.AiMusicStore::setHideLong,
                        )
                    },
                    onClick = { app.ciel.haze.data.ai.AiMusicStore.setHideLong(!hideLongSongs) },
                )
            }
            val stopMusicOnCloseTitle = stringResource(R.string.stop_music_on_close)
            row(stopMusicOnCloseTitle, "notification", "background") {
                SettingsRow(
                    icon = SfIcons.Close,
                    title = stopMusicOnCloseTitle,
                    subtitle = stringResource(R.string.stop_music_on_close_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = stopOnTaskRemoved,
                            onCheckedChange = AppSettings::setStopOnTaskRemoved,
                        )
                    },
                    onClick = { AppSettings.setStopOnTaskRemoved(!stopOnTaskRemoved) },
                )
            }
            val hideVolumeBarTitle = stringResource(R.string.hide_volume_bar)
            row(hideVolumeBarTitle, "volume", "player") {
                SettingsRow(
                    icon = SfIcons.VolumeUp,
                    title = hideVolumeBarTitle,
                    subtitle = stringResource(R.string.hide_volume_bar_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = hideVolumeBar,
                            onCheckedChange = AppSettings::setHideVolumeBar,
                        )
                    },
                    onClick = { AppSettings.setHideVolumeBar(!hideVolumeBar) },
                )
            }
            val hidePlayerHandleTitle = stringResource(R.string.hide_player_handle)
            row(hidePlayerHandleTitle, "handle", "dash", "pill", "grabber", "player") {
                SettingsRow(
                    icon = SfIcons.DragHandle,
                    title = hidePlayerHandleTitle,
                    subtitle = stringResource(R.string.hide_player_handle_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = hidePlayerHandle,
                            onCheckedChange = AppSettings::setHidePlayerHandle,
                        )
                    },
                    onClick = { AppSettings.setHidePlayerHandle(!hidePlayerHandle) },
                )
            }
            val miniPlayerPreviousTitle = stringResource(R.string.mini_player_previous)
            row(miniPlayerPreviousTitle, "previous", "back", "rewind", "mini player", "playback bar", "player") {
                SettingsRow(
                    icon = SfIcons.SmartButton,
                    title = miniPlayerPreviousTitle,
                    subtitle = stringResource(R.string.mini_player_previous_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = miniPlayerPrevious,
                            onCheckedChange = AppSettings::setMiniPlayerPrevious,
                        )
                    },
                    onClick = { AppSettings.setMiniPlayerPrevious(!miniPlayerPrevious) },
                )
            }
            val listenTogetherButtonTitle = stringResource(R.string.show_listen_together_button)
            row(listenTogetherButtonTitle, "party", "jam", "output", "headphones", "player") {
                SettingsRow(
                    icon = SfIcons.Groups,
                    title = listenTogetherButtonTitle,
                    subtitle = stringResource(R.string.show_listen_together_button_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = listenTogetherButton,
                            onCheckedChange = AppSettings::setShowListenTogetherButton,
                        )
                    },
                    onClick = { AppSettings.setShowListenTogetherButton(!listenTogetherButton) },
                )
            }
            val keepScreenOnTitle = stringResource(R.string.keep_screen_on)
            row(keepScreenOnTitle, "screen", "awake", "display", "timeout", "player") {
                SettingsRow(
                    icon = SfIcons.Brightness,
                    title = keepScreenOnTitle,
                    subtitle = stringResource(R.string.keep_screen_on_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = keepScreenOn,
                            onCheckedChange = AppSettings::setKeepScreenOn,
                        )
                    },
                    onClick = { AppSettings.setKeepScreenOn(!keepScreenOn) },
                )
            }
            val hideStatusBarTitle = stringResource(R.string.hide_status_bar_in_player)
            row(hideStatusBarTitle, "status bar", "immersive", "fullscreen", "player") {
                SettingsRow(
                    icon = SfIcons.Fullscreen,
                    title = hideStatusBarTitle,
                    subtitle = stringResource(R.string.hide_status_bar_in_player_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = hideStatusBarInPlayer,
                            onCheckedChange = AppSettings::setHideStatusBarInPlayer,
                        )
                    },
                    onClick = { AppSettings.setHideStatusBarInPlayer(!hideStatusBarInPlayer) },
                )
            }
            val showQueueHistoryTitle = stringResource(R.string.show_queue_history)
            row(showQueueHistoryTitle, "player", "queue", "history", "previously played") {
                SettingsRow(
                    icon = SfIcons.History,
                    title = showQueueHistoryTitle,
                    subtitle = stringResource(R.string.show_queue_history_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = showQueueHistory,
                            onCheckedChange = AppSettings::setShowQueueHistory,
                        )
                    },
                    onClick = { AppSettings.setShowQueueHistory(!showQueueHistory) },
                )
            }
            val hideSongStatusTitle = stringResource(R.string.hide_song_status)
            row(hideSongStatusTitle, "player", "playing from", "played by") {
                SettingsRow(
                    icon = SfIcons.Info,
                    title = hideSongStatusTitle,
                    subtitle = stringResource(R.string.hide_song_status_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = hideSongStatus,
                            onCheckedChange = AppSettings::setHideSongStatus,
                        )
                    },
                    onClick = { AppSettings.setHideSongStatus(!hideSongStatus) },
                )
            }
            val smartAlignmentTitle = stringResource(R.string.smart_version_alignment)
            row(smartAlignmentTitle, "alignment", "sync", "waveform", "video", "audio", "skit", "intro") {
                SettingsRow(
                    icon = SfIcons.Waves,
                    title = smartAlignmentTitle,
                    subtitle = stringResource(R.string.smart_version_alignment_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = smartVersionAlignment,
                            onCheckedChange = AppSettings::setSmartVersionAlignment,
                        )
                    },
                    onClick = { AppSettings.setSmartVersionAlignment(!smartVersionAlignment) },
                )
            }
            val bestPartTitle = stringResource(R.string.show_best_part)
            row(bestPartTitle, "best part", "chorus", "skip", "replayed", "highlight") {
                SettingsRow(
                    icon = SfIcons.StarFill,
                    title = bestPartTitle,
                    subtitle = stringResource(R.string.show_best_part_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = bestPart,
                            onCheckedChange = AppSettings::setShowBestPart,
                        )
                    },
                    onClick = { AppSettings.setShowBestPart(!bestPart) },
                )
            }
            val showNerdStatsTitle = stringResource(R.string.show_nerd_stats)
            row(showNerdStatsTitle, "debug", "bitrate", "codec") {
                SettingsRow(
                    icon = SfIcons.Bug,
                    title = showNerdStatsTitle,
                    subtitle = stringResource(R.string.show_nerd_stats_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = nerdStats,
                            onCheckedChange = AppSettings::setShowNerdStats,
                        )
                    },
                    onClick = { AppSettings.setShowNerdStats(!nerdStats) },
                )
            }
            val appIconTitle = stringResource(R.string.app_icon)
            row(appIconTitle, "icon", "launcher", "logo") {
                var selectedIcon by remember { mutableStateOf(AppIcon.current(context)) }
                SettingsRow(icon = SfIcons.Apps, title = appIconTitle)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(start = ROW_INSET, end = ROW_INSET, bottom = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AppIcon.entries.forEach { option ->
                        val selected = option == selectedIcon
                        Column(
                            modifier = Modifier
                                .width(84.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    selectedIcon = option
                                    AppIcon.apply(context, option)
                                }
                                .padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            val preview = option.previewRes
                            if (preview == null) {
                                AndroidView(
                                    factory = { ctx ->
                                        android.widget.ImageView(ctx).apply { setImageResource(option.iconRes) }
                                    },
                                    modifier = Modifier
                                        .size(68.dp)
                                        .clip(RoundedCornerShape(22.dp)),
                                )
                            } else {
                                Image(
                                    painter = painterResource(preview),
                                    contentDescription = null,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .size(68.dp)
                                        .scale(1.5f),
                                )
                            }
                            Text(
                                text = stringResource(option.labelRes),
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                    }
                }
            }
        }

        if (shows(SettingsCategory.LANGUAGE)) SearchableSettingsGroup(search, header = stringResource(R.string.language)) {
            val appLanguageTitle = stringResource(R.string.app_language)
            row(appLanguageTitle, "locale", "translate") {
                val selectedLanguage = AppCompatDelegate.getApplicationLocales().get(0)?.toLanguageTag()
                    ?: LocalLocale.current.platformLocale.toLanguageTag()
                SettingsRow(
                    icon = SfIcons.Language,
                    title = appLanguageTitle,
                    subtitle = stringResource(languageDisplayNameRes(selectedLanguage)),
                    onClick = onAppLanguage,
                )
            }
        }

        if (shows(SettingsCategory.MISCELLANEOUS)) SearchableSettingsGroup(search) {
            val resetTitle = stringResource(R.string.reset_settings)
            row(resetTitle, "reset", "defaults", "onboarding") {
                SettingsRow(
                    icon = SfIcons.Settings,
                    title = resetTitle,
                    subtitle = stringResource(R.string.reset_settings_confirmation),
                    onClick = { confirmResetSettings = true },
                )
            }
        }

        if (searching && !search.anyMatch) {
            MessageState(stringResource(R.string.settings_search_empty, searchQuery))
        }

        if (section == null && searchQuery.isBlank()) {
        Text(
            text = "Ciel by haze · $version · GPLv3",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 24.dp, bottom = 8.dp),
        )
        }
    }

    if (confirmResetSettings) {
        GlassAlertDialog(
            onDismissRequest = { confirmResetSettings = false },
            title = { Text(stringResource(R.string.reset_settings)) },
            text = { Text(stringResource(R.string.reset_settings_confirmation)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmResetSettings = false
                    resetSettings()
                }) { Text(stringResource(R.string.reset_settings)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmResetSettings = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }

    if (confirmClearSongCache) {
        GlassAlertDialog(
            onDismissRequest = { confirmClearSongCache = false },
            title = { Text(stringResource(R.string.clear_song_cache_title)) },
            text = { Text(stringResource(R.string.clear_song_cache_warning)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmClearSongCache = false
                    AudioCache.clear {
                        Toast.makeText(context, resources.getString(R.string.song_cache_cleared), Toast.LENGTH_SHORT).show()
                    }
                }) {
                    Text(stringResource(R.string.clear))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearSongCache = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (confirmDeleteAutomixModel) {
        GlassAlertDialog(
            onDismissRequest = { confirmDeleteAutomixModel = false },
            title = { Text(stringResource(R.string.automix_model_delete_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.automix_model_delete_warning,
                        (AutomixModels.presentBytes / 1_000_000).toInt(),
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeleteAutomixModel = false
                    AppSettings.setSmartFadeEnabled(false)
                    AppSettings.karaokeEnabled.value = false
                    AutomixModels.delete()
                }) {
                    Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteAutomixModel = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (chooseExportImport) {
        GlassAlertDialog(
            onDismissRequest = { chooseExportImport = false },
            title = { Text(stringResource(R.string.export_import_data)) },
            text = {
                Column(Modifier.fillMaxWidth()) {
                    TextButton(onClick = { chooseExportImport = false; exportPicker.launch(Backup.suggestedName()) }) {
                        Text(stringResource(R.string.export_data))
                    }
                    TextButton(onClick = { chooseExportImport = false; confirmImport = true }) {
                        Text(stringResource(R.string.import_data))
                    }
                    TextButton(onClick = { chooseExportImport = false; playerImportPicker.launch(arrayOf("*/*")) }) {
                        Text(stringResource(R.string.player_import))
                    }
                    Text(
                        stringResource(R.string.player_import_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }
            },
            confirmButton = { TextButton(onClick = { chooseExportImport = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    if (confirmImport) {
        GlassAlertDialog(
            onDismissRequest = { confirmImport = false },
            title = { Text(stringResource(R.string.import_backup_title)) },
            text = {
                Text(stringResource(R.string.import_backup_warning))
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmImport = false
                    importPicker.launch(arrayOf("application/json", "text/plain", "*/*"))
                }) {
                    Text(stringResource(R.string.choose_file))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmImport = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (showPerformanceWarning) {
        GlassAlertDialog(
            onDismissRequest = { showPerformanceWarning = false },
            title = { Text(stringResource(R.string.high_performance_before_enabling)) },
            text = { Text(stringResource(R.string.high_performance_battery_warning)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showPerformanceWarning = false
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", context.packageName, null)
                        }
                        val settingsIntent = intent.takeIf {
                            it.resolveActivity(context.packageManager) != null
                        } ?: Intent(Settings.ACTION_SETTINGS)
                        batterySettingsLauncher.launch(settingsIntent)
                    },
                ) {
                    Text(stringResource(R.string.open_battery_settings))
                }
            },
            dismissButton = {
                TextButton(onClick = { showPerformanceWarning = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (showPerformanceConfirmation) {
        GlassAlertDialog(
            onDismissRequest = { showPerformanceConfirmation = false },
            title = { Text(stringResource(R.string.enable_high_performance_title)) },
            text = { Text(stringResource(R.string.enable_high_performance_confirmation)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showPerformanceConfirmation = false
                        AppSettings.setHighPerformanceMode(true)
                    },
                ) {
                    Text(stringResource(R.string.enable))
                }
            },
            dismissButton = {
                TextButton(onClick = { showPerformanceConfirmation = false }) {
                    Text(stringResource(R.string.not_yet))
                }
            },
        )
    }

    if (showListenBrainzTokenDialog) {
        var tokenInput by remember { mutableStateOf(listenBrainzToken) }
        GlassAlertDialog(
            onDismissRequest = { showListenBrainzTokenDialog = false },
            title = { Text(stringResource(R.string.listenbrainz_token)) },
            text = {
                IosTextField(
                    value = tokenInput,
                    onValueChange = { tokenInput = it },
                    label = { Text(stringResource(R.string.api_token)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    AppSettings.setListenBrainzToken(tokenInput.trim())
                    showListenBrainzTokenDialog = false
                }) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showListenBrainzTokenDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (showGlassTuning) {
        GlassTuningDialog(onDismiss = { showGlassTuning = false })
    }
    if (showAudioLab) {
        AudioLabDialog(onDismiss = { showAudioLab = false })
    }
}

internal fun Context.countOfMonths(months: Int): String = if (months == 0) {
    getString(R.string.no_listening_history)
} else {
    resources.getQuantityString(R.plurals.listening_month_count, months, months)
}

@Composable
private fun AudioQuality.localizedLabel(): String = stringResource(
    when (this) {
        AudioQuality.LOW -> R.string.low
        AudioQuality.MEDIUM -> R.string.medium
        AudioQuality.HIGH -> R.string.high
        AudioQuality.LOSSLESS -> R.string.lossless
    },
)

@Composable
private fun DownloadQuality.localizedLabel(): String = stringResource(
    when (this) {
        DownloadQuality.STANDARD -> R.string.standard
        DownloadQuality.HIGH -> R.string.high
        DownloadQuality.LOSSLESS -> R.string.lossless
    },
)

@Composable
private fun ThemeMode.localizedLabel(): String = stringResource(
    when (this) {
        ThemeMode.SYSTEM -> R.string.system
        ThemeMode.LIGHT -> R.string.light
        ThemeMode.DARK -> R.string.dark
    },
)

@Composable
private fun PlayerTheme.localizedLabel(): String = stringResource(
    when (this) {
        PlayerTheme.DEFAULT -> R.string.player_theme_default
        PlayerTheme.LEGACY -> R.string.player_theme_legacy
        PlayerTheme.SIMPLE -> R.string.player_theme_simple
    },
)

@Composable
private fun PlayerTheme.description(): String = stringResource(
    when (this) {
        PlayerTheme.DEFAULT -> R.string.player_theme_default_subtitle
        PlayerTheme.LEGACY -> R.string.player_theme_legacy_subtitle
        PlayerTheme.SIMPLE -> R.string.player_theme_simple_subtitle
    },
)

@Composable
private fun AppFont.localizedLabel(): String = stringResource(
    when (this) {
        AppFont.DEFAULT -> R.string.font_default
        AppFont.LEGACY -> R.string.font_legacy
    },
)

@Composable
private fun AppFont.description(): String = stringResource(
    when (this) {
        AppFont.DEFAULT -> R.string.font_default_subtitle
        AppFont.LEGACY -> R.string.font_legacy_subtitle
    },
)

@Composable
private fun AutomixPerformanceMode.localizedLabel(): String = stringResource(
    when (this) {
        AutomixPerformanceMode.EFFICIENT -> R.string.automix_mode_efficient
        AutomixPerformanceMode.BALANCED -> R.string.automix_mode_balanced
        AutomixPerformanceMode.PERFORMANCE -> R.string.automix_mode_performance
    },
)

internal fun openEqualizer(context: Context, sessionId: Int) {
    val intent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).apply {
        putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sessionId)
        putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
        putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
    }
    runCatching { context.startActivity(intent) }.onFailure {
        Toast.makeText(context, context.getString(R.string.no_equalizer), Toast.LENGTH_SHORT).show()
    }
}

private const val CACHE_WARNING_MB = 2048

private const val CACHE_UNLIMITED_STOP_MB = 10 * 1024 + 512

private fun formatCacheSize(mb: Int): String {
    if (mb < 1024) return "$mb MB"
    val gb = mb / 1024f
    return if (gb == gb.toInt().toFloat()) "${gb.toInt()} GB" else "%.1f GB".format(Locale.ROOT, gb)
}

@Composable
internal fun AccountCard(
    signedIn: Boolean,
    account: Account?,
    onSignIn: () -> Unit,
    onClick: (() -> Unit)? = null,
    grouped: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (grouped) {
                    Modifier
                } else {
                    Modifier
                        .padding(horizontal = GROUP_INSET)
                        .clip(GroupShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                },
            )
            .then(
                when {
                    signedIn && onClick != null -> Modifier.clickable(onClick = onClick)
                    !signedIn -> Modifier.clickable(onClick = onSignIn)
                    else -> Modifier
                },
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (account?.thumbnailUrl != null) {
            AsyncImage(
                model = account.thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(52.dp).clip(CircleShape).thumbnailBorder(CircleShape),
            )
        } else {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.outline),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    SfIcons.Person,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = account?.name
                    ?: stringResource(if (signedIn) R.string.signed_in else R.string.not_signed_in),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = account?.email?.takeIf { it.isNotBlank() }
                    ?: stringResource(
                        if (signedIn) R.string.youtube_music_account else R.string.tap_to_sign_in_google,
                    ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!signedIn) {
            Spacer(Modifier.width(8.dp))
            Chevron()
        }
    }
}

@Composable
private fun BypassedByBitPerfect(bypassed: Boolean, content: @Composable () -> Unit) {
    val alpha by animateFloatAsState(if (bypassed) 0.38f else 1f, label = "bypassed")
    Column(
        Modifier
            .alpha(alpha)
            .then(
                if (bypassed) {
                    Modifier.pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial).consume()
                            var sideways: Boolean? = null
                            var travel = Offset.Zero
                            do {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                event.changes.forEach { change ->
                                    when {
                                        change.changedToUpIgnoreConsumed() -> change.consume()
                                        change.positionChanged() -> {
                                            travel += change.positionChange()
                                            if (sideways == null && travel.getDistance() > viewConfiguration.touchSlop / 2) {
                                                sideways = abs(travel.x) > abs(travel.y)
                                            }
                                            if (sideways == true) change.consume()
                                        }
                                    }
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    }
                } else {
                    Modifier
                },
            ),
    ) {
        content()
    }
}

@Composable
private fun BitPerfectMode.localizedLabel(): String = stringResource(
    when (this) {
        BitPerfectMode.OFF -> R.string.off
        BitPerfectMode.USB_ANDROID -> R.string.bit_perfect_mode_usb_android
        BitPerfectMode.DAP_EXCLUSIVE -> R.string.bit_perfect_mode_dap_exclusive
        BitPerfectMode.USB_DIRECT -> R.string.bit_perfect_mode_usb_direct
    },
)

private val BitPerfectMode.isSupported: Boolean
    get() = when (this) {
        BitPerfectMode.OFF -> true
        BitPerfectMode.USB_ANDROID -> Build.VERSION.SDK_INT >= 34
        BitPerfectMode.DAP_EXCLUSIVE -> Build.VERSION.SDK_INT >= 27
        BitPerfectMode.USB_DIRECT -> true
    }

@Composable
private fun BitPerfectMode.description(): String = stringResource(
    when {
        this == BitPerfectMode.USB_ANDROID && !isSupported -> R.string.bit_perfect_requires_android_14
        this == BitPerfectMode.DAP_EXCLUSIVE && !isSupported -> R.string.bit_perfect_requires_android_8_1
        this == BitPerfectMode.OFF -> R.string.bit_perfect_mode_off_subtitle
        this == BitPerfectMode.USB_ANDROID -> R.string.bit_perfect_mode_usb_android_subtitle
        this == BitPerfectMode.USB_DIRECT -> R.string.bit_perfect_mode_usb_direct_subtitle
        else -> R.string.bit_perfect_mode_dap_exclusive_subtitle
    },
)

@Composable
private fun bitPerfectSubtitle(mode: BitPerfectMode, status: BitPerfectOutput.Status): String = when {
    mode == BitPerfectMode.OFF || !mode.isSupported -> mode.description()
    status.active && status.dacLimited -> stringResource(
        R.string.bit_perfect_status_dac_limited,
        status.deviceName.orEmpty(),
        "%.1f".format(status.sampleRateHz / 1000.0),
        status.outputBits,
    )
    status.active && !status.exact -> stringResource(
        R.string.bit_perfect_status_inexact,
        status.deviceName.orEmpty(),
    )
    status.active -> stringResource(
        R.string.bit_perfect_status_active,
        status.deviceName.orEmpty(),
        "%.1f".format(status.sampleRateHz / 1000.0),
        status.outputBits,
    )
    status.fallbackReason != null -> stringResource(R.string.bit_perfect_status_unavailable, status.fallbackReason)
    else -> stringResource(R.string.bit_perfect_status_waiting)
}

internal val GroupShape = RoundedCornerShape(14.dp)
internal val GROUP_INSET = 16.dp
internal val ROW_INSET = 16.dp
internal val ICON_SIZE = 22.dp
internal val ICON_GAP = 14.dp

internal val TEXT_INSET = ROW_INSET + ICON_SIZE + ICON_GAP

private class SettingsSearch(
    query: String,
    val inPage: Boolean = false,
) {
    private val needle = query.trim()

    var anyMatch = false
        private set

    fun matches(vararg keywords: String?): Boolean {
        val hit = needle.isEmpty() ||
            keywords.any { it?.contains(needle, ignoreCase = true) == true }
        if (hit) anyMatch = true
        return hit
    }
}

private class SettingsGroupScope(
    private val search: SettingsSearch,
    private val header: String?,
) {
    class Entry(val divided: Boolean, val content: @Composable () -> Unit)

    val entries = mutableListOf<Entry>()

    fun row(
        vararg keywords: String?,
        divided: Boolean = true,
        content: @Composable () -> Unit,
    ) {
        if (search.matches(header, *keywords)) entries += Entry(divided, content)
    }
}

@Composable
private inline fun SearchableSettingsGroup(
    search: SettingsSearch,
    header: String? = null,
    footer: String? = null,
    topSpacing: Dp = 26.dp,
    content: @Composable SettingsGroupScope.() -> Unit,
) {
    val scope = SettingsGroupScope(search, header)
    scope.content()
    if (scope.entries.isEmpty()) return
    val inPageHeader = header != null && search.inPage
    SettingsGroup(
        header = header.takeUnless { inPageHeader },
        footer = footer,
        topSpacing = if (inPageHeader) 0.dp else topSpacing,
    ) {
        scope.entries.forEachIndexed { index, entry ->
            when {
                index > 0 && entry.divided -> RowDivider()
                index == 0 && !entry.divided -> Spacer(Modifier.height(10.dp))
            }
            CompositionLocalProvider(LocalSubRowStandalone provides entry.divided) {
                entry.content()
            }
        }
    }
}

@Composable
internal fun SettingsPageTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.displayLarge,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 14.dp),
    )
}

@Composable
internal fun SettingsGroup(
    header: String? = null,
    footer: String? = null,
    topSpacing: Dp = 26.dp,
    content: @Composable () -> Unit,
) {
    if (header != null) {
        Text(
            text = header.uppercase(Locale.ROOT),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(
                start = GROUP_INSET + 4.dp,
                end = GROUP_INSET,
                top = 26.dp,
                bottom = 8.dp,
            ),
        )
    } else {
        Spacer(Modifier.height(topSpacing))
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = GROUP_INSET)
            .clip(GroupShape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        content()
    }
    if (footer != null) {
        Text(
            text = footer,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(
                start = GROUP_INSET + 4.dp,
                end = GROUP_INSET + 4.dp,
                top = 8.dp,
            ),
        )
    }
}

@Composable
internal fun RowDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = TEXT_INSET),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outline,
    )
}

@Composable
private fun SubtitleWithAction(
    subtitle: String,
    action: String,
    actionColor: Color = MaterialTheme.colorScheme.primary,
) {
    Text(
        text = subtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 5,
    )
    Text(
        text = action,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Medium,
        color = actionColor,
        modifier = Modifier.padding(top = 6.dp),
    )
}

@Composable
internal fun SettingsRow(
    icon: ImageVector? = null,
    title: String,
    subtitle: String? = null,
    subtitleContent: (@Composable () -> Unit)? = null,
    value: String? = null,
    badge: String? = null,
    enabled: Boolean = true,
    iconPainter: Painter? = null,
    iconContent: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    var taps by remember { mutableIntStateOf(0) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null && enabled) Modifier.clickable { taps++; onClick() } else Modifier)
            .alpha(if (enabled) 1f else 0.45f)
            .heightIn(min = 52.dp)
            .padding(horizontal = ROW_INSET, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (iconContent != null) {
            iconContent()
        } else if (iconPainter != null) {
            Icon(
                painter = iconPainter,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(ICON_SIZE),
            )
        } else if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(ICON_SIZE),
                bounceKey = taps,
            )
        }
        Spacer(Modifier.width(ICON_GAP))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (badge != null) {
                    Spacer(Modifier.width(8.dp))
                    Badge(badge)
                }
            }
            if (subtitleContent != null) {
                subtitleContent()
            } else if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 5,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        if (trailing != null) {
            trailing()
        } else if (value != null || onClick != null) {
            if (value != null) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                Spacer(Modifier.width(4.dp))
            }
            Chevron()
        }
    }
}

private val LocalSubRowStandalone = staticCompositionLocalOf { false }

@Composable
internal fun SettingsSubRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    badge: String? = null,
    subtitle: String? = null,
    enabled: Boolean = true,
    indent: Dp = 0.dp,
    titleMaxLines: Int = 1,
    subtitleEndPadding: Dp = 0.dp,
    icon: ImageVector? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .alpha(if (enabled) 1f else 0.45f)
            .padding(
                start = ROW_INSET + indent,
                end = ROW_INSET,
                top = if (LocalSubRowStandalone.current) 10.dp else 0.dp,
                bottom = 10.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(ICON_SIZE),
            )
            Spacer(Modifier.width(ICON_GAP))
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = titleMaxLines,
                    overflow = TextOverflow.Ellipsis,
                )
                if (badge != null) {
                    Spacer(Modifier.width(8.dp))
                    Badge(badge)
                }
            }
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    modifier = Modifier.padding(end = subtitleEndPadding),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 5,
                )
            }
        }
        IosSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
        )
    }
}

@Composable
internal fun Badge(text: String) {
    Text(
        text = text.uppercase(Locale.ROOT),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

@Composable
internal fun Chevron() {
    Icon(
        SfIcons.ChevronRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
        modifier = Modifier.size(20.dp),
    )
}

@Composable
internal fun SliderRow(
    icon: ImageVector,
    title: String,
    value: String,
    sliderValue: Float,
    onSliderValue: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    subtitle: String? = null,
) {
    Column(Modifier.padding(start = ROW_INSET, end = ROW_INSET, top = 12.dp, bottom = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(ICON_SIZE),
            )
            Spacer(Modifier.width(ICON_GAP))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        CielSlider(
            value = sliderValue,
            onValueChange = onSliderValue,
            valueRange = valueRange,
            steps = steps,
            modifier = Modifier.padding(start = ICON_SIZE + ICON_GAP, top = 12.dp, bottom = 12.dp),
        )
    }
}

@Composable
internal fun DestructiveRow(
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 15.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
internal fun SegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    disabled: Set<Int> = emptySet(),
) {
    PillSegmentedControl(options, selectedIndex, onSelect, modifier, enabled, disabled)
}

enum class SettingsCategory(@param:StringRes val title: Int) {
    DOWNLOADS(R.string.downloads),
    PLAYBACK(R.string.playback),
    CONTENT_PREFERENCES(R.string.content_preferences),
    APPEARANCE(R.string.appearance),
    PERFORMANCE(R.string.performance),
    LOCAL_MUSIC(R.string.local_music),
    STORAGE(R.string.storage),
    NETWORK(R.string.network),
    YOUR_DATA(R.string.your_data),
    INTELLIGENCE(R.string.ciel_intelligence),
    MISCELLANEOUS(R.string.miscellaneous),
    LANGUAGE(R.string.language),
    ;

    val icon: ImageVector
        get() = when (this) {
            DOWNLOADS -> SfIcons.Download
            PLAYBACK -> SfIcons.PlayCircle
            CONTENT_PREFERENCES -> SfIcons.Video
            APPEARANCE -> SfIcons.Appearance
            PERFORMANCE -> SfIcons.Performance
            LOCAL_MUSIC -> SfIcons.LibraryMusic
            STORAGE -> SfIcons.Storage
            NETWORK -> SfIcons.Dns
            YOUR_DATA -> SfIcons.YourData
            INTELLIGENCE -> SfIcons.AutoAwesome
            MISCELLANEOUS -> SfIcons.Miscellaneous
            LANGUAGE -> SfIcons.Language
        }
}

enum class SettingsChoiceKind(@param:StringRes val title: Int) {
    AUDIO_QUALITY_WIFI(R.string.on_wifi),
    AUDIO_QUALITY_CELLULAR(R.string.on_mobile_data),
    DOWNLOAD_QUALITY(R.string.download_quality),
    AUTOMIX_PERFORMANCE(R.string.automix_performance),
    BIT_PERFECT(R.string.bit_perfect_output),
    FONT(R.string.font),
}

@Composable
private fun SettingsCategoryList(onOpen: (SettingsCategory) -> Unit) {
    SettingsGroup {
        SettingsCategory.entries.filter { it != SettingsCategory.INTELLIGENCE }.forEachIndexed { index, category ->
            if (index > 0) RowDivider()
            SettingsRow(
                icon = category.icon,
                title = stringResource(category.title),
                onClick = { onOpen(category) },
            )
        }
    }
}

@Composable
fun SettingsChoicePage(
    choice: SettingsChoiceKind,
    onChosen: () -> Unit,
    onConfirmBitPerfect: (BitPerfectMode) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(contentPadding),
    ) {
        SettingsPageTitle(stringResource(choice.title))
        when (choice) {
            SettingsChoiceKind.AUDIO_QUALITY_WIFI, SettingsChoiceKind.AUDIO_QUALITY_CELLULAR -> {
                val wifi = choice == SettingsChoiceKind.AUDIO_QUALITY_WIFI
                val wifiQuality by AppSettings.audioQualityWifi.collectAsStateWithLifecycle()
                val cellularQuality by AppSettings.audioQualityCellular.collectAsStateWithLifecycle()
                ChoiceGroup(
                    options = AudioQuality.entries.reversed(),
                    selected = if (wifi) wifiQuality else cellularQuality,
                    label = { it.localizedLabel() },
                    detail = { stringResource(R.string.quality_hourly, it.detail, it.hourly) },
                    footer = stringResource(
                        R.string.audio_quality_connection,
                        stringResource(if (wifi) R.string.wifi else R.string.mobile_data).lowercase(LocalLocale.current.platformLocale),
                    ),
                ) { quality ->
                    if (wifi) AppSettings.setAudioQualityWifi(quality) else AppSettings.setAudioQualityCellular(quality)
                    onChosen()
                }
            }

            SettingsChoiceKind.DOWNLOAD_QUALITY -> {
                val selected by AppSettings.downloadQuality.collectAsStateWithLifecycle()
                ChoiceGroup(
                    options = DownloadQuality.entries.reversed(),
                    selected = selected,
                    label = { it.localizedLabel() },
                    detail = { stringResource(R.string.quality_per_track, it.detail, it.perTrack) },
                    footer = stringResource(R.string.download_quality_dialog_subtitle),
                ) { quality ->
                    AppSettings.setDownloadQuality(quality)
                    onChosen()
                }
            }

            SettingsChoiceKind.AUTOMIX_PERFORMANCE -> {
                val selected by AppSettings.automixPerformanceMode.collectAsStateWithLifecycle()
                ChoiceGroup(
                    options = AutomixPerformanceMode.entries,
                    selected = selected,
                    label = { it.localizedLabel() },
                    detail = {
                        stringResource(
                            when (it) {
                                AutomixPerformanceMode.EFFICIENT -> R.string.automix_mode_efficient_subtitle
                                AutomixPerformanceMode.BALANCED -> R.string.automix_mode_balanced_subtitle
                                AutomixPerformanceMode.PERFORMANCE -> R.string.automix_mode_performance_subtitle
                            },
                        )
                    },
                    footer = stringResource(R.string.automix_performance_warning),
                ) { mode ->
                    AppSettings.setAutomixPerformanceMode(mode)
                    onChosen()
                }
            }

            SettingsChoiceKind.BIT_PERFECT -> {
                val selected by AppSettings.bitPerfectMode.collectAsStateWithLifecycle()
                ChoiceGroup(
                    options = BitPerfectMode.entries,
                    selected = selected,
                    label = { it.localizedLabel() },
                    detail = { it.description() },
                    footer = stringResource(R.string.bit_perfect_sheet_warning),
                    enabled = { it.isSupported },
                ) { mode ->
                    onChosen()
                    if (mode == BitPerfectMode.OFF) AppSettings.setBitPerfectMode(mode) else onConfirmBitPerfect(mode)
                }
            }

            SettingsChoiceKind.FONT -> {
                val selected by AppSettings.appFont.collectAsStateWithLifecycle()
                ChoiceGroup(
                    options = AppFont.entries,
                    selected = selected,
                    label = { it.localizedLabel() },
                    detail = { it.description() },
                    footer = stringResource(R.string.font_footer),
                ) { font ->
                    AppSettings.setAppFont(font)
                    onChosen()
                }
            }
        }
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
internal fun <T> ChoiceGroup(
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    footer: String?,
    detail: (@Composable (T) -> String)? = null,
    enabled: (T) -> Boolean = { true },
    header: String? = null,
    onSelect: (T) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    SettingsGroup(header = header, footer = footer, topSpacing = 0.dp) {
        options.forEachIndexed { index, option ->
            if (index > 0) {
                HorizontalDivider(
                    modifier = Modifier.padding(start = ROW_INSET),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
            val available = enabled(option)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = available) {
                        if (HapticsSettings.enabled) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onSelect(option)
                    }
                    .alpha(if (available) 1f else 0.45f)
                    .heightIn(min = 52.dp)
                    .padding(horizontal = ROW_INSET, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = label(option),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    detail?.let {
                        Text(
                            text = it(option),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (option == selected) {
                    Spacer(Modifier.width(12.dp))
                    Icon(
                        SfIcons.Check,
                        contentDescription = stringResource(R.string.selected),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}
