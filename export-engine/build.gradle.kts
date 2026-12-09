plugins {
  alias(libs.plugins.android.library)
  alias(libs.plugins.kotlin.serialization)
}

android {
  namespace = "com.aistudio.aivideostudio.exportengine"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    minSdk = 24
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
}

dependencies {
  implementation(project(":core"))
  implementation(project(":domain"))
  implementation(project(":data"))
  implementation(project(":film-styles"))
  implementation(project(":media-import"))
  implementation(project(":audio-engine"))
  implementation(project(":rendering-engine"))
  implementation(project(":video-preview"))
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.media3.common)
  implementation(libs.androidx.media3.transformer)
  implementation(libs.androidx.work.runtime.ktx)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.serialization.json)
}
