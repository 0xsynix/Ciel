package app.ciel.haze.data.netease

data class NeteaseTrack(
    val id: Long,
    val title: String,
    val artists: List<String>,
    val album: String?,
    val durationMs: Long,
    val artUrl: String?,
)

/** [trial]: NetEase handed back a preview clip (VIP-only track), not the song. */
data class NeteaseUrl(val url: String, val level: String?, val bitrate: Int, val trial: Boolean)

data class NeteaseLyric(val lrc: String?, val yrc: String?)

data class NeteaseProfile(val userId: Long, val nickname: String, val avatarUrl: String?, val vip: Boolean)

data class NeteaseChart(val id: Long, val name: String, val coverUrl: String?, val updateFrequency: String?)

sealed interface QrState {
    data object Waiting : QrState
    data object Scanned : QrState
    data object Expired : QrState
    data object Confirmed : QrState
}

/**
 * Everything a NetEase call can fail with that a caller treats differently.
 * Messages never carry the response body: it can echo cookies back.
 */
sealed class NeteaseError(message: String) : Exception(message) {
    class SignedOut : NeteaseError("Signed out of NetEase")
    class Throttled : NeteaseError("NetEase is rate-limiting requests")
    class NeedsVerification(val url: String?) : NeteaseError("NetEase wants to verify this sign-in")
    class RegionBlocked : NeteaseError("NetEase is not available from this network")
    class Unexpected(val code: Int) : NeteaseError("NetEase answered with code $code")
}
