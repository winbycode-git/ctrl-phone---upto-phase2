// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
}

// Keep Gradle build outputs out of OneDrive on Windows to prevent ReparsePoint locks and MAX_PATH errors.
val osName = providers.systemProperty("os.name").getOrElse("")
if (osName.contains("Windows", ignoreCase = true) &&
    rootDir.absolutePath.contains("OneDrive", ignoreCase = true)
) {
    val userHome = providers.systemProperty("user.home").get()
    val externalBuildBase = file("$userHome/.cpb")
    allprojects {
        val moduleDirName = if (this == rootProject) "root" else name
        layout.buildDirectory.set(file("$externalBuildBase/$moduleDirName"))
    }
}