/*
 * Copyright (C) 2025 The Android Open Source Project
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

import org.gradle.api.tasks.testing.logging.TestExceptionFormat

plugins {
  alias(libs.plugins.androidApplication)
  alias(libs.plugins.hiltAndroid)
  alias(libs.plugins.kotlinCompose)
  alias(libs.plugins.kotlinSerialization)
  alias(libs.plugins.ksp)
  alias(libs.plugins.roborazzi)
  id("kotlin-parcelize")
}

android {
  namespace = "com.example.cahier"
  compileSdk { version = release(37) { minorApiLevel = 2 } }
  defaultConfig {
    applicationId = "com.example.cahier"
    minSdk = 26
    targetSdk = 36
    versionCode = 1
    versionName = "1.0"

    testInstrumentationRunner = "com.example.cahier.HiltTestRunner"
    vectorDrawables { useSupportLibrary = true }
  }

  buildTypes {
    release {
      isMinifyEnabled = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  buildFeatures { compose = true }
  packaging { resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" } }
  testOptions { unitTests { isIncludeAndroidResources = true } }

  sourceSets {
    getByName("test").kotlin.srcDir("src/testShared/java")
    getByName("androidTest").kotlin.srcDir("src/testShared/java")
    // The exported Room schemas, as assets for database migration tests. Local tests read
    // the assets of the debug build, not those of the "test" source set.
    getByName("debug").assets.srcDir("$projectDir/schemas")
  }
}

roborazzi { outputDir.set(file("../screenshots")) }

// Prints each failed unit test's full stack trace, so it shows up in the CI log.
tasks.withType<Test>().configureEach { testLogging { exceptionFormat = TestExceptionFormat.FULL } }

ksp {
  // Room exports the database schema here so that migrations can be tested.
  arg("room.schemaLocation", "$projectDir/schemas")
}

// The released Ink library marks getEncodedTextureId as experimental. Ink's source no longer does,
// so the opt-in is set here and not in the Kotlin code. Remove it when Cahier's Ink version no
// longer has this annotation.
kotlin { compilerOptions { optIn.add("androidx.ink.brush.ExperimentalInkBrushCompatibilityApi") } }

// The Android and JVM artifacts of Ink's native loader have the same NativeLoader class. The
// Android one loads a library that exists only on a device, so local tests must not see it.
configurations.configureEach {
  if (name.endsWith("UnitTestRuntimeClasspath")) {
    exclude(group = "androidx.ink", module = "ink-nativeloader-android")
  }
}

dependencies {
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.activity.compose)
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.ui)
  implementation(libs.androidx.ui.graphics)
  implementation(libs.androidx.ui.tooling.preview)
  implementation(libs.androidx.material3)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.navigation.runtime.ktx)
  implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.window.core)
  implementation(libs.androidx.foundation)

  // Adaptive layouts dependencies
  implementation(libs.material3.adaptive.navigation.suite.android)
  implementation(libs.androidx.adaptive.navigation.android)

  // Room
  implementation(libs.androidx.room.runtime)
  implementation(libs.androidx.compose.material3.window.size.class1)
  ksp(libs.androidx.room.compiler)
  implementation(libs.androidx.room.ktx)

  // Testing - For local unit tests
  testImplementation(libs.junit)
  testImplementation(libs.mockito.core)
  testImplementation(libs.mockito.kotlin)
  testImplementation(libs.androidx.arch.core.testing)
  testImplementation(libs.androidx.room.testing)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.turbine)
  testImplementation(libs.robolectric)
  testImplementation(libs.roborazzi)
  testImplementation(libs.roborazzi.compose)
  testImplementation(libs.roborazzi.rule)
  testImplementation(platform(libs.androidx.compose.bom))
  testImplementation(libs.androidx.ui.test.junit4)
  testImplementation(libs.testparameterinjector)
  testImplementation(libs.truth)
  // Local tests run on the host, where Ink's native code comes from this JVM artifact.
  testRuntimeOnly(libs.androidx.ink.nativeloader.jvm)

  // Android Testing - For instrumented tests
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.ui.test.junit4)
  debugImplementation(libs.androidx.ui.tooling)
  debugImplementation(libs.androidx.ui.test.manifest)
  androidTestImplementation(libs.mockito.kotlin)
  androidTestImplementation(libs.mockito.android)
  androidTestImplementation(libs.androidx.arch.core.testing)
  androidTestImplementation(libs.kotlinx.coroutines.test)
  androidTestImplementation(libs.turbine)
  androidTestImplementation(libs.truth)

  // Hilt Testing
  androidTestImplementation(libs.hilt.android.testing)
  kspAndroidTest(libs.hilt.android.compiler)

  // Ink dependencies
  implementation(libs.androidx.ink.authoring)
  implementation(libs.androidx.ink.brush)
  implementation(libs.androidx.ink.geometry)
  implementation(libs.androidx.ink.nativeloader)
  implementation(libs.androidx.ink.rendering)
  implementation(libs.androidx.ink.strokes)
  implementation(libs.androidx.ink.storage)
  implementation(libs.androidx.ink.authoring.android)
  implementation(libs.androidx.ink.authoring.compose)
  implementation(libs.androidx.ink.brush.compose)
  implementation(libs.androidx.ink.geometry.compose)

  // Motion prediction
  implementation(libs.androidx.input.motionprediction)

  // Kotlin serialization
  implementation(libs.kotlinx.serialization.json)

  // Instrumented tests run against the app APK's kotlinx-coroutines, so keep it at the version
  // kotlinx-coroutines-test needs.
  implementation(platform(libs.kotlinx.coroutines.bom))

  implementation(libs.appcompat.v7)
  implementation(libs.appcompat.v7.resources)

  // Hilt
  implementation(libs.hilt.android)
  ksp(libs.hilt.android.compiler)
  implementation(libs.androidx.hilt.navigation.compose)
  // Hilt's annotation processor can lag behind new Kotlin metadata versions. Constrain
  // kotlin-metadata-jvm to at least the project's Kotlin version so Hilt can read classes
  // compiled by newer Kotlin releases.
  constraints {
    ksp("org.jetbrains.kotlin:kotlin-metadata-jvm:${libs.versions.kotlin.get()}")
    kspAndroidTest("org.jetbrains.kotlin:kotlin-metadata-jvm:${libs.versions.kotlin.get()}")
  }

  // Coil
  implementation(libs.coil.compose)
  implementation(libs.coil.network.okhttp)

  // Protobuf
  implementation(project(":ink-proto"))
  implementation(libs.protobuf.javalite)

  // Color Picker
  implementation(libs.compose.color.picker.android)
}

java { toolchain { languageVersion = JavaLanguageVersion.of(17) } }
