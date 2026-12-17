package app.ciel.haze.ui.components

import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.PickVisualMediaRequest
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ciel.haze.MainActivity
import app.ciel.haze.R
import app.ciel.haze.auth.CielAccounts
import app.ciel.haze.data.listentogether.ListenTogether
import app.ciel.haze.data.settings.AppSettings
import app.ciel.haze.security.AppLock
import app.ciel.haze.ui.icons.Glyphs
import app.ciel.haze.ui.icons.Icon
import app.ciel.haze.ui.icons.SfIcons
import app.ciel.haze.ui.screens.SettingsRow
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.CachePolicy
import coil3.toBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/** Opens the account only after the device credential check when its lock is on. */
@Composable
fun rememberCielAccountOpener(onOpen: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val activity = remember(context) {
        generateSequence(context) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<MainActivity>().firstOrNull()
    }
    val title = stringResource(R.string.app_lock_prompt)
    return {
        val locked = AppSettings.appLock.value || CielAccounts.session.value?.user?.appLockEnabled == true
        if (locked) {
            activity?.unlock(title) { if (it) onOpen() }
        } else {
            onOpen()
        }
    }
}

@Composable
fun CielAccountDialog(youtubePhoto: String? = null, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val session by CielAccounts.session.collectAsStateWithLifecycle()
    val localAvatar by CielAccounts.localAvatar.collectAsStateWithLifecycle()
    val signInError by CielAccounts.error.collectAsStateWithLifecycle()
    val user = session?.user
    var providers by remember { mutableStateOf<List<String>?>(null) }
    var changing by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf(ListenTogether.nickname()) }
    LaunchedEffect(Unit) {
        CielAccounts.refresh(context)
        providers = CielAccounts.providers()
    }
    fun savePhoto(source: Any) {
        scope.launch {
            changing = true
            failed = false
            try {
                val result = CielAccounts.setAvatar(context, encodeAvatar(context, source))
                result.exceptionOrNull()?.let { android.util.Log.w("CielAccountDialog", "Could not save profile photo", it) }
                failed = result.isFailure
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                android.util.Log.w("CielAccountDialog", "Could not load profile photo", error)
                failed = true
            } finally {
                changing = false
            }
        }
    }
    val pickAvatar = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        savePhoto(uri)
    }
    val pickPhoto = { pickAvatar.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    val activity = remember(context) {
        generateSequence(context) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<MainActivity>().firstOrNull()
    }
    val lockTitle = stringResource(R.string.app_lock_prompt)

    GlassAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ciel_account_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AccountAvatar(user?.avatar ?: localAvatar.takeIf { user == null }, stringResource(R.string.ciel_account_change_photo), 64.dp,
                    Modifier.align(Alignment.CenterHorizontally).clickable(enabled = !changing, onClick = pickPhoto))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = pickPhoto, enabled = !changing) {
                        Text(stringResource(R.string.ciel_account_change_photo))
                    }
                    if (!youtubePhoto.isNullOrBlank()) {
                        TextButton(onClick = { savePhoto(youtubePhoto) }, enabled = !changing) {
                            Text(stringResource(R.string.ciel_account_use_youtube_photo))
                        }
                    }
                    if (user?.customAvatar == true || user == null && localAvatar != null) {
                        TextButton(
                            enabled = !changing,
                            onClick = {
                                scope.launch {
                                    changing = true
                                    try {
                                        failed = CielAccounts.setAvatar(context, "").isFailure
                                    } finally {
                                        changing = false
                                    }
                                }
                            },
                        ) { Text(stringResource(R.string.ciel_account_reset_photo)) }
                    }
                }
                if (user == null) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it.take(40) },
                        label = { Text(stringResource(R.string.ciel_account_name)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    val available = providers
                    if (!available.isNullOrEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(R.string.ciel_account_sign_in_prompt))
                            available.forEach { provider ->
                                val label = if (provider == "google") "Google" else "Discord"
                                TextButton(enabled = !changing, onClick = {
                                    ListenTogether.setNickname(name.trim())
                                    CielAccounts.signIn(context, provider)
                                }) { Text(stringResource(R.string.ciel_account_continue_with, label)) }
                            }
                        }
                    }
                    signInError?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
                } else {
                    Text(stringResource(R.string.ciel_account_signed_in, user.name))
                }
                    val localLock by AppSettings.appLock.collectAsStateWithLifecycle()
                    val canChangeLock = !changing && activity != null && AppLock.available(context)
                    val lockEnabled = if (user == null) localLock else user.appLockEnabled == true
                    val changeLock: (Boolean) -> Unit = { enable ->
                        activity?.unlock(lockTitle) { authorized ->
                            if (authorized) scope.launch {
                                changing = true
                                try {
                                    if (user == null) AppSettings.setAppLock(enable)
                                    else failed = CielAccounts.setAccountAppLock(context, enable).isFailure
                                } finally {
                                    changing = false
                                }
                            }
                        }
                    }
                    SettingsRow(
                        icon = SfIcons.Lock,
                        title = stringResource(R.string.ciel_account_app_lock),
                        subtitle = stringResource(if (user == null) R.string.app_lock_subtitle else R.string.ciel_account_app_lock_subtitle),
                        enabled = canChangeLock,
                        trailing = { IosSwitch(lockEnabled, changeLock, enabled = canChangeLock) },
                        onClick = { changeLock(!lockEnabled) },
                    )
                    if (user != null) {
                        TextButton(enabled = !changing, onClick = { scope.launch { CielAccounts.signOut(context) } }) {
                            Text(stringResource(R.string.sign_out))
                        }
                    }
                if (failed) Text(stringResource(R.string.ciel_account_update_failed), color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(enabled = !changing, onClick = {
                if (user == null) ListenTogether.setNickname(name.trim())
                onDismiss()
            }) { Text(stringResource(R.string.done)) }
        },
    )
}

private const val AVATAR_PREFIX = "data:image/jpeg;base64,"
private const val AVATAR_SIDE = 256

internal suspend fun encodeAvatar(context: Context, source: Any): String = withContext(Dispatchers.IO) {
    val request = ImageRequest.Builder(context).data(source).size(AVATAR_SIDE)
        .allowHardware(false).memoryCachePolicy(CachePolicy.DISABLED).diskCachePolicy(CachePolicy.DISABLED).build()
    val bitmap = (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image?.toBitmap()
        ?: error("Could not read profile photo")
    val side = minOf(bitmap.width, bitmap.height)
    val square = Bitmap.createBitmap(bitmap, (bitmap.width - side) / 2, (bitmap.height - side) / 2, side, side)
    val avatar = Bitmap.createScaledBitmap(square, AVATAR_SIDE, AVATAR_SIDE, true)
    val bytes = ByteArrayOutputStream()
    for (quality in 85 downTo 35 step 10) {
        bytes.reset()
        check(avatar.compress(Bitmap.CompressFormat.JPEG, quality, bytes))
        if (bytes.size() <= 64 * 1024) return@withContext AVATAR_PREFIX + Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP)
    }
    error("Profile photo is too large")
}

@Composable
internal fun AccountAvatar(photo: String?, label: String?, size: Dp, modifier: Modifier = Modifier) {
    val model = remember(photo) {
        if (photo?.startsWith(AVATAR_PREFIX) == true) {
            runCatching { Base64.decode(photo.removePrefix(AVATAR_PREFIX), Base64.DEFAULT) }.getOrNull()
        } else photo
    }
    Box(
        modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)
            .thumbnailBorder(CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Glyphs.Person, contentDescription = if (model == null) label else null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(size * 0.62f))
        if (model != null) {
            AsyncImage(model, contentDescription = label, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
        }
    }
}
