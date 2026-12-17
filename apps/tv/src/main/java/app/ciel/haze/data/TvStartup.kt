package app.ciel.haze.data

import android.content.Context
import androidx.startup.Initializer
import app.ciel.haze.data.customization.CustomizationStore
import app.ciel.haze.data.customization.Platform
import app.ciel.haze.data.settings.TvSettings
import app.ciel.haze.ui.player.CanvasPlaybackLimits
import app.ciel.haze.ui.tv.DeviceType

class TvStartup : Initializer<Unit> {
    override fun create(context: Context) {
        TvSettings.init(context)
        CustomizationStore.platform = Platform.Tv
        val appContext = context.applicationContext
        CustomizationStore.reloadExtra = { TvSettings.init(appContext) }
        TvUsbMusic.install()
        if (DeviceType.isTv(context)) CanvasPlaybackLimits.maxFrameRate = 24
    }

    override fun dependencies(): List<Class<out Initializer<*>>> = emptyList()
}
