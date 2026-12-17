package app.ciel.haze.data.web

import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient

internal open class QuietWebChromeClient : WebChromeClient() {
    override fun onConsoleMessage(consoleMessage: ConsoleMessage): Boolean = true
}
