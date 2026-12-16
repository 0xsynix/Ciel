package app.ciel.haze

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * The home-screen icon choices: the waves on light, and white on black. Each is
 * an `<activity-alias>` in the manifest carrying the launcher intent filter;
 * exactly one is enabled at a time.
 */
enum class AppIcon(val alias: String, val iconRes: Int, val labelRes: Int, val previewRes: Int? = null) {
    Default("LauncherDefault", R.mipmap.ic_launcher, R.string.app_icon_default),
    // Kept on the old alias name so a Monochrome pick from before still has an icon.
    WhiteOnBlack("LauncherMonochrome", R.mipmap.ic_monochrome, R.string.app_icon_monochrome);

    private fun component(context: Context) =
        ComponentName(context.packageName, "app.ciel.haze.$alias")

    companion object {
        fun current(context: Context): AppIcon {
            val pm = context.packageManager
            return entries.firstOrNull {
                pm.getComponentEnabledSetting(it.component(context)) ==
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } ?: Default
        }

        /**
         * Icons removed in an update take their launcher entry with them; if the
         * one picked is gone, fall back to the default so the app keeps an icon.
         */
        fun ensureOne(context: Context) {
            val pm = context.packageManager
            if (entries.none { pm.getComponentEnabledSetting(it.component(context)) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED } &&
                pm.getComponentEnabledSetting(Default.component(context)) == PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            ) apply(context, Default)
        }

        /** Enables [icon] before disabling the rest so there is never a moment with no launcher entry. */
        fun apply(context: Context, icon: AppIcon) {
            val pm = context.packageManager
            pm.setComponentEnabledSetting(
                icon.component(context),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP,
            )
            entries.filter { it != icon }.forEach {
                pm.setComponentEnabledSetting(
                    it.component(context),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP,
                )
            }
        }
    }
}
