plugins {
    id("com.android.application") version "8.5.2"
    id("org.jetbrains.kotlin.android") version "2.0.20"
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.20"
}
android {
    namespace = "id.doujinku"
    compileSdk = 34
    defaultConfig { applicationId = "id.doujinku"; minSdk = 26; targetSdk = 34; versionCode = 3; versionName = "1.0" }
    buildFeatures { compose = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    sourceSets["main"].manifest.srcFile("AndroidManifest.xml")
    sourceSets["main"].java.srcDir("$projectDir/build/flat")
}
android.sourceSets["main"].assets.srcDir("$projectDir/build/assets")
val res = tasks.register<Copy>("res") { from(projectDir) { include("*.jpg", "*.ttf") }; into("$projectDir/build/assets") }
val flat = tasks.register<Copy>("flat") { dependsOn(res); from(projectDir) { include("*.kt") }; into("$projectDir/build/flat") }
tasks.named("preBuild") { dependsOn(flat) }
dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.09.02"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.2")
}
