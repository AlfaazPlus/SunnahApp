// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.androidApplication) apply false
    alias(libs.plugins.composeCompiler) apply false
    alias(libs.plugins.kotlinSerialization) apply false
    alias(libs.plugins.daggerHilt) apply false
    alias(libs.plugins.protobuf) apply false
    id("com.google.devtools.ksp") version "2.3.6" apply false
    alias(libs.plugins.androidx.room3) apply false
}

// Auto-configure repo git hooks on Gradle sync without overriding custom paths.
if (file(".git").exists() && file(".githooks").isDirectory) {
    val currentHooksPath = providers.exec {
        commandLine("git", "config", "--local", "--get", "core.hooksPath")
        isIgnoreExitValue = true
    }.standardOutput.asText.map { it.trim() }.orNull

    if (currentHooksPath.isNullOrEmpty()) {
        providers.exec {
            commandLine("git", "config", "--local", "core.hooksPath", ".githooks")
            isIgnoreExitValue = true
        }.result.get()
    }
}
