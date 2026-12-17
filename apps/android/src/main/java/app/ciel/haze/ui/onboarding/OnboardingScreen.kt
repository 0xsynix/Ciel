package app.ciel.haze.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import app.ciel.haze.ui.icons.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ciel.haze.R
import app.ciel.haze.sharedui.resources.Res
import app.ciel.haze.sharedui.resources.ic_google_g
import app.ciel.haze.sharedui.resources.ic_logo
import org.jetbrains.compose.resources.painterResource
import app.ciel.haze.ui.icons.CielIcons
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ciel.haze.auth.CielAccounts
import app.ciel.haze.data.stats.Backup
import app.ciel.haze.ui.components.AccountAvatar
import app.ciel.haze.ui.components.CielAccountDialog
import app.ciel.haze.ui.components.rememberCielAccountOpener
import app.ciel.haze.ui.components.encodeAvatar
import app.ciel.haze.ui.screens.countOfMonths
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import app.ciel.haze.data.ai.AiMusicStore
import app.ciel.haze.data.settings.AppSettings
import app.ciel.haze.data.settings.AudioQuality
import app.ciel.haze.data.settings.ThemeMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun OnboardingScreen(
    signedIn: Boolean,
    initialName: String,
    onNameChosen: (String) -> Unit,
    onSignIn: () -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pages = remember {
        WelcomePage.entries.filter { it != WelcomePage.CONNECT || !signedIn }
    }
    var page by rememberSaveable { mutableStateOf(WelcomePage.NAME) }
    var name by rememberSaveable { mutableStateOf(initialName) }
    val focusManager = LocalFocusManager.current
    val next = { pages.getOrNull(pages.indexOf(page) + 1)?.let { page = it } ?: onFinish() }

    BackHandler(enabled = page != pages.first()) { page = pages[pages.indexOf(page) - 1] }
    LaunchedEffect(signedIn, page) {
        if (signedIn && page == WelcomePage.CONNECT) next()
    }

    Box(
        modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) { detectTapGestures { focusManager.clearFocus() } },
    ) {
        AnimatedContent(
            targetState = page,
            transitionSpec = {
                val forward = targetState > initialState
                val slide = tween<IntOffset>(420)
                (slideInHorizontally(slide) { if (forward) it / 3 else -it / 3 } + fadeIn(tween(320, 100)))
                    .togetherWith(
                        slideOutHorizontally(slide) { if (forward) -it / 3 else it / 3 } + fadeOut(tween(200)),
                    )
            },
            label = "onboardingPage",
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .imePadding(),
        ) { shown ->
            val back = { page = pages[pages.indexOf(shown) - 1] }
            val last = shown == pages.last()
            when (shown) {
                WelcomePage.NAME -> OnboardingPage {
                    NamePage(
                        name = name,
                        onNameChange = { name = it.take(NAME_LIMIT) },
                        onNext = next@{
                            val chosen = name.trim()
                            if (chosen.isEmpty()) return@next
                            focusManager.clearFocus()
                            onNameChosen(chosen)
                            next()
                        },
                    )
                }
                WelcomePage.CONNECT -> OnboardingPage {
                    ConnectPage(onBack = back, onSignIn = onSignIn, onSkip = next)
                }
                WelcomePage.TASTE -> OnboardingPage { TastePage(onBack = back, onNext = next, last = last) }
                WelcomePage.IMPORT -> OnboardingPage { ImportPage(onBack = back, onFinish = onFinish) }
            }
        }
    }
}

private enum class WelcomePage {
    NAME,
    CONNECT,
    TASTE,
    IMPORT,
}

@Composable
private fun OnboardingPage(content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier
                .fillMaxSize()
                .widthIn(max = 520.dp)
                .padding(horizontal = 28.dp),
            content = content,
        )
    }
}

@Composable
private fun ColumnScope.TastePage(onBack: () -> Unit, onNext: () -> Unit, last: Boolean) {
    val theme by AppSettings.themeMode.collectAsStateWithLifecycle()
    val quality by AppSettings.audioQualityWifi.collectAsStateWithLifecycle()
    val crossfade by AppSettings.crossfadeSeconds.collectAsStateWithLifecycle()
    val hideAi by AiMusicStore.hideAll.collectAsStateWithLifecycle()
    Spacer(Modifier.height(16.dp))
    BackButton(onBack)
    Spacer(Modifier.height(20.dp))
    Title(stringResource(R.string.onboarding_taste_title))
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Spacer(Modifier.height(28.dp))
        ChoiceLabel(stringResource(R.string.appearance))
        ChoiceRow(
            options = listOf(ThemeMode.SYSTEM to R.string.system, ThemeMode.LIGHT to R.string.light, ThemeMode.DARK to R.string.dark),
            selected = theme,
            onSelect = AppSettings::setThemeMode,
        )
        Spacer(Modifier.height(24.dp))
        ChoiceLabel(stringResource(R.string.audio_quality))
        ChoiceRow(
            options = listOf(
                AudioQuality.LOW to R.string.low,
                AudioQuality.MEDIUM to R.string.medium,
                AudioQuality.HIGH to R.string.high,
                AudioQuality.LOSSLESS to R.string.lossless,
            ),
            selected = quality,
            onSelect = {
                AppSettings.setAudioQualityWifi(it)
                AppSettings.setAudioQualityCellular(it)
            },
        )
        Spacer(Modifier.height(24.dp))
        ToggleTile(
            title = stringResource(R.string.crossfade),
            subtitle = stringResource(R.string.crossfade_subtitle),
            on = crossfade > 0,
            onToggle = { AppSettings.setCrossfadeSeconds(if (crossfade > 0) 0 else CROSSFADE_SECONDS) },
        )
        Spacer(Modifier.height(12.dp))
        ToggleTile(
            title = stringResource(R.string.ai_music_hide),
            subtitle = stringResource(R.string.onboarding_hide_ai_subtitle),
            on = hideAi,
            onToggle = { AiMusicStore.setHideAll(!hideAi) },
        )
        Spacer(Modifier.height(16.dp))
    }
    Text(
        text = stringResource(R.string.onboarding_settings_footer),
        style = MaterialTheme.typography.bodyMedium,
        color = Color.White.copy(alpha = 0.6f),
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
    )
    PillButton(
        label = stringResource(if (last) R.string.onboarding_start else R.string.onboarding_next),
        onClick = onNext,
        primary = true,
    )
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun ChoiceLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontSize = 15.sp,
        fontWeight = FontWeight.W600,
        color = Color.White.copy(alpha = 0.6f),
        modifier = Modifier.padding(start = 4.dp, bottom = 10.dp),
    )
}

@Composable
private fun <T> ChoiceRow(options: List<Pair<T, Int>>, selected: T, onSelect: (T) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        options.forEach { (value, label) ->
            val on = value == selected
            val fill by animateColorAsState(if (on) Color.White else Color.White.copy(alpha = 0.1f), tween(180), label = "choiceFill")
            Box(
                Modifier
                    .weight(1f)
                    .height(52.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(fill)
                    .clickable { onSelect(value) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(label),
                    style = MaterialTheme.typography.titleMedium,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.W600,
                    color = if (on) Color.Black else Color.White,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun ToggleTile(title: String, subtitle: String, on: Boolean, onToggle: () -> Unit) {
    val fill by animateColorAsState(if (on) Color.White else Color.White.copy(alpha = 0.1f), tween(180), label = "toggleFill")
    val ink = if (on) Color.Black else Color.White
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(fill)
            .clickable(onClick = onToggle)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontSize = 17.sp, fontWeight = FontWeight.W700, color = ink)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = ink.copy(alpha = 0.65f))
        }
        Spacer(Modifier.width(12.dp))
        Box(
            Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(if (on) Color.Black else Color.White.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center,
        ) {
            if (on) Icon(imageVector = CielIcons.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
        }
    }
}

@Composable
private fun ColumnScope.ImportPage(onBack: () -> Unit, onFinish: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { source ->
        if (source == null) return@rememberLauncherForActivityResult
        scope.launch {
            status = Backup.importFrom(context, source).fold(
                onSuccess = { resources.getString(R.string.import_succeeded, context.countOfMonths(it.months), it.from) },
                onFailure = {
                    resources.getString(R.string.import_failed, it.message ?: resources.getString(R.string.unknown_error))
                },
            )
        }
    }
    Spacer(Modifier.height(16.dp))
    BackButton(onBack)
    Spacer(Modifier.height(20.dp))
    Title(stringResource(R.string.onboarding_import_title))
    Spacer(Modifier.height(14.dp))
    Text(
        text = status ?: stringResource(R.string.onboarding_import_body),
        style = MaterialTheme.typography.bodyLarge,
        fontSize = 17.sp,
        lineHeight = 23.sp,
        color = Color.White.copy(alpha = 0.72f),
    )

    Spacer(Modifier.weight(1f))

    PillButton(
        label = stringResource(R.string.onboarding_import_button),
        onClick = { picker.launch(arrayOf("application/json", "text/plain", "*/*")) },
        primary = false,
    )
    Spacer(Modifier.height(12.dp))
    PillButton(label = stringResource(R.string.onboarding_start), onClick = onFinish, primary = true)
    Spacer(Modifier.height(16.dp))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.NamePage(
    name: String,
    onNameChange: (String) -> Unit,
    onNext: () -> Unit,
) {
    val keyboardUp = WindowInsets.isImeVisible
    AnimatedVisibility(
        visible = !keyboardUp,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
    ) {
        Column {
            Spacer(Modifier.height(56.dp))
            Image(
                painter = painterResource(Res.drawable.ic_logo),
                contentDescription = null,
                modifier = Modifier.size(width = 46.dp, height = 30.dp),
            )
        }
    }
    Spacer(Modifier.height(24.dp))
    RotatingTitle()

    Spacer(Modifier.weight(1f))

    AnimatedVisibility(
        visible = !keyboardUp,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
        modifier = Modifier.align(Alignment.CenterHorizontally),
    ) {
        PhotoPicker()
    }
    Spacer(Modifier.height(20.dp))
    Text(
        text = stringResource(R.string.onboarding_name_prompt),
        style = MaterialTheme.typography.titleMedium,
        fontSize = 17.sp,
        color = Color.White.copy(alpha = 0.78f),
        modifier = Modifier.padding(start = 4.dp),
    )
    Spacer(Modifier.height(12.dp))
    NameField(value = name, onValueChange = onNameChange, onDone = onNext)
    Spacer(Modifier.height(10.dp))
    Text(
        text = stringResource(R.string.onboarding_account_link),
        style = MaterialTheme.typography.bodyMedium,
        color = Color.White.copy(alpha = 0.55f),
        modifier = Modifier.padding(horizontal = 4.dp),
    )
    CielAccountLink()
    Spacer(Modifier.height(20.dp))
    PillButton(
        label = stringResource(R.string.onboarding_next),
        onClick = onNext,
        enabled = name.isNotBlank(),
        primary = true,
    )
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun RotatingTitle() {
    var index by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(PHRASE_MILLIS)
            index = (index + 1) % Phrases.size
        }
    }
    AnimatedContent(
        targetState = index,
        transitionSpec = {
            (fadeIn(tween(520, 160)) + slideInVertically(tween(520, 160)) { it / 5 })
                .togetherWith(fadeOut(tween(260)) + slideOutVertically(tween(260)) { -it / 5 })
        },
        label = "welcomePhrase",
    ) { Title(stringResource(Phrases[it])) }
}

@Composable
private fun PhotoPicker() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val session by CielAccounts.session.collectAsStateWithLifecycle()
    val localAvatar by CielAccounts.localAvatar.collectAsStateWithLifecycle()
    val photo = session?.user?.avatar ?: localAvatar
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            runCatching { CielAccounts.setAvatar(context, encodeAvatar(context, uri)) }
        }
    }
    val pick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        AccountAvatar(photo, stringResource(R.string.onboarding_photo), 88.dp, Modifier.clickable(onClick = pick))
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(if (photo == null) R.string.onboarding_photo else R.string.onboarding_photo_change),
            style = MaterialTheme.typography.labelLarge,
            color = Color.White.copy(alpha = 0.85f),
            modifier = Modifier.clip(CircleShape).clickable(onClick = pick).padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun CielAccountLink() {
    val session by CielAccounts.session.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    val openAccount = rememberCielAccountOpener { open = true }
    if (session == null) {
        Text(
            text = stringResource(R.string.onboarding_account_sign_in),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.W600,
            color = Color.White,
            modifier = Modifier.clip(CircleShape).clickable(onClick = openAccount).padding(horizontal = 4.dp, vertical = 8.dp),
        )
    }
    if (open) CielAccountDialog(onDismiss = { open = false })
}

@Composable
private fun ColumnScope.ConnectPage(
    onBack: () -> Unit,
    onSignIn: () -> Unit,
    onSkip: () -> Unit,
) {
    Spacer(Modifier.height(16.dp))
    BackButton(onBack)
    Spacer(Modifier.height(20.dp))
    Title(stringResource(R.string.onboarding_connect_title))
    Spacer(Modifier.height(14.dp))
    Text(
        text = stringResource(R.string.onboarding_connect_body),
        style = MaterialTheme.typography.bodyLarge,
        fontSize = 17.sp,
        lineHeight = 23.sp,
        color = Color.White.copy(alpha = 0.72f),
    )

    Spacer(Modifier.weight(1f))

    PillButton(
        label = stringResource(R.string.onboarding_sign_in_google),
        onClick = onSignIn,
        primary = true,
        leading = {
            Image(
                painter = painterResource(Res.drawable.ic_google_g),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
        },
    )
    Spacer(Modifier.height(12.dp))
    PillButton(
        label = stringResource(R.string.onboarding_skip_sign_in),
        onClick = onSkip,
        primary = false,
    )
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun Title(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.displayLarge.copy(
            fontSize = 40.sp,
            lineHeight = 44.sp,
            letterSpacing = (-1.2).sp,
        ),
        color = Color.White,
    )
}

@Composable
private fun NameField(value: String, onValueChange: (String) -> Unit, onDone: () -> Unit) {
    val style = MaterialTheme.typography.displayLarge.copy(
        fontSize = 26.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.6).sp,
        color = Color.White,
    )
    Box(
        Modifier
            .fillMaxWidth()
            .height(64.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.14f))
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty()) {
            Text(
                text = stringResource(R.string.onboarding_name_hint),
                style = style,
                color = Color.White.copy(alpha = 0.38f),
                maxLines = 1,
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = style,
            cursorBrush = SolidColor(Color.White),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Next,
            ),
            keyboardActions = KeyboardActions(onNext = { onDone() }),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
internal fun PillButton(
    label: String,
    onClick: () -> Unit,
    primary: Boolean,
    enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, spring(stiffness = 900f), label = "pillScale")
    val alpha by animateFloatAsState(if (enabled) 1f else 0.4f, tween(180), label = "pillAlpha")
    Row(
        Modifier
            .fillMaxWidth()
            .height(56.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
            }
            .clip(CircleShape)
            .background(if (primary) Color.White else Color.White.copy(alpha = 0.16f))
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            ),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(10.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            fontSize = 17.sp,
            fontWeight = FontWeight.W700,
            color = if (primary) Color.Black else Color.White,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

@Composable
private fun BackButton(onClick: () -> Unit) {
    Box(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.16f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = CielIcons.ChevronRight,
            contentDescription = stringResource(R.string.onboarding_back),
            tint = Color.White,
            modifier = Modifier
                .size(18.dp)
                .graphicsLayer { scaleX = -1f },
        )
    }
}

private const val NAME_LIMIT = 40

private const val CROSSFADE_SECONDS = 5

private const val PHRASE_MILLIS = 3_000L

private val Phrases = listOf(
    R.string.onboarding_title,
    R.string.onboarding_phrase_1,
    R.string.onboarding_phrase_2,
    R.string.onboarding_phrase_3,
    R.string.onboarding_phrase_4,
    R.string.onboarding_phrase_5,
    R.string.onboarding_phrase_6,
    R.string.onboarding_phrase_7,
    R.string.onboarding_phrase_8,
    R.string.onboarding_phrase_9,
    R.string.onboarding_phrase_10,
)
