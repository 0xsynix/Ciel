extra["cielVersionCode"] = System.getenv("CIEL_VERSION_CODE")?.toIntOrNull()?.also {
    require(it in 1..2_100_000_000) { "Invalid Android version code" }
} ?: 1
extra["cielVersionName"] = System.getenv("CIEL_VERSION_NAME")?.takeIf {
    it.matches(Regex("""\d+\.\d+\.\d+(-nightly\.\d+)?"""))
} ?: "2.0.0"

extra["cielBetaSuffix"] = ""

plugins {
    id("com.android.application") version "9.5.3" apply false
    id("com.android.kotlin.multiplatform.library") version "9.5.3" apply false
    id("org.jetbrains.kotlin.multiplatform") version "2.5.0" apply false
    id("org.jetbrains.kotlin.jvm") version "2.5.0" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.5.0" apply false
    id("org.jetbrains.compose") version "1.13.0" apply false
}
