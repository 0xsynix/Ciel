pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // NewPipeExtractor is published via JitPack.
        maven("https://jitpack.io")
    }
}

rootProject.name = "Ciel"
include(":shared")
include(":sharedUi")
project(":shared").projectDir = file("shared/core")
project(":sharedUi").projectDir = file("shared/ui")

// The Android module only when there is an SDK to build it against. Without an SDK, only the shared Kotlin targets can build.
// Read as a Properties file, not line by line: Android Studio writes the path
// escaped (`C\:\Users\...` on Windows), and only Properties undoes that.
val androidSdk: String? = file("local.properties")
    .takeIf { it.isFile }
    ?.let { f -> java.util.Properties().apply { f.inputStream().use(::load) } }
    ?.getProperty("sdk.dir")
    ?.trim()
    ?: System.getenv("ANDROID_HOME")
    ?: System.getenv("ANDROID_SDK_ROOT")

if (androidSdk != null && file(androidSdk).isDirectory) {
    include(":app")
    include(":tv")
    project(":app").projectDir = file("apps/android")
    project(":tv").projectDir = file("apps/tv")
} else {
    logger.lifecycle("No Android SDK found — building shared Kotlin targets only.")
}
