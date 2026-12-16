// SPDX-License-Identifier: GPL-3.0-or-later
// Ported from cielsource (app.daze.night.data.link), by haze.
package app.ciel.haze.data.link

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import app.ciel.haze.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** A pairing QR or link: `https://ciel.party/pair?h=…&p=…&c=…&n=…`, opened by the app on the other device. */
object LinkInvite {
    private const val EXTRA_CONSUMED = "ciel.linkInviteConsumed"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    fun url(pairing: LinkPairing): String = Uri.Builder().scheme("https").authority("ciel.party").path("/pair")
        .apply { pairing.host?.let { appendQueryParameter("h", it) } }
        .appendQueryParameter("p", pairing.port.toString())
        .appendQueryParameter("c", pairing.code)
        .appendQueryParameter("n", pairing.name)
        .build().toString()

    fun consume(context: Context, intent: Intent?): Boolean {
        if (intent?.action != Intent.ACTION_VIEW || intent.getBooleanExtra(EXTRA_CONSUMED, false)) return false
        val data = intent.data ?: return false
        if (data.host != "ciel.party" || data.path != "/pair") return false
        intent.putExtra(EXTRA_CONSUMED, true)
        val host = data.getQueryParameter("h")
        val port = data.getQueryParameter("p")?.toIntOrNull()
        val code = data.getQueryParameter("c")
        val app = context.applicationContext
        if (host == null || port == null || code == null) {
            Toast.makeText(app, R.string.link_pair_incomplete, Toast.LENGTH_LONG).show()
            return true
        }
        scope.launch {
            val message = LinkHub.pairWith(host, port, code).fold(
                { app.getString(R.string.link_connected_to, it.name) },
                { it.message ?: app.getString(R.string.link_pair_failed) },
            )
            Toast.makeText(app, message, Toast.LENGTH_LONG).show()
        }
        return true
    }
}
