package app.ciel.haze.data.sources

import android.security.NetworkSecurityPolicy
import app.ciel.haze.BuildConfig
import app.ciel.haze.data.sources.module.ModuleSandboxPolicy
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal fun cleartextPermitted(url: String): Boolean {
    val host = url.trim().toHttpUrlOrNull()?.host ?: return true
    val platform = runCatching { NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted(host) }
        .getOrDefault(true)
    if (!platform) return false
    return BuildConfig.FLAVOR == "dev" || isLocalNetworkHost(host)
}

internal fun isLocalNetworkHost(host: String): Boolean {
    val h = host.lowercase().trimEnd('.')
    if (h.endsWith(".local") && ModuleSandboxPolicy.ipLiteral(h) == null) return true
    return ModuleSandboxPolicy.isLocalOrPrivateHost(h) && !ModuleSandboxPolicy.isLinkLocal(h)
}
