plugins {
  alias(libs.plugins.androidApplication) apply false
  alias(libs.plugins.androidLibrary) apply false
  alias(libs.plugins.hiltAndroid) apply false
  alias(libs.plugins.kotlinCompose) apply false
  alias(libs.plugins.kotlinSerialization) apply false
  alias(libs.plugins.ksp) apply false
  alias(libs.plugins.spotless)
}

spotless {
  kotlin {
    target("**/*.kt")
    targetExclude("**/build/**/*.kt")
    ktfmt(libs.versions.ktfmt.get()).googleStyle()
  }
  kotlinGradle {
    target("**/*.gradle.kts")
    targetExclude("**/build/**/*.gradle.kts")
    ktfmt(libs.versions.ktfmt.get()).googleStyle()
  }
}
