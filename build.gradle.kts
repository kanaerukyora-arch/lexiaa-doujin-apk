plugins {
    id("com.android.application") version "8.5.2"
    id("org.jetbrains.kotlin.android") version "2.0.20"
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.20"
}
android {
    namespace = "id.doujinku"
    compileSdk = 34
    defaultConfig { applicationId = "id.doujinku"; minSdk = 26; targetSdk = 34; versionCode = 100 + (System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 0); versionName = "1.2" }
    // kunci tanda tangan TETAP (sama dengan Lexiaa) supaya SHA-1 nggak berubah tiap build, syarat login Google
    signingConfigs { getByName("debug") { storeFile = file("lexiaa.keystore"); storePassword = "lexiaa123"; keyAlias = "lexiaa"; keyPassword = "lexiaa123" } }
    // APK rilis: nggak debuggable + kode dioptimalkan R8, jauh lebih lancar daripada debug
    buildTypes { getByName("release") {
        isMinifyEnabled = true; isShrinkResources = true
        signingConfig = signingConfigs.getByName("debug")
        proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    } }
    lint { checkReleaseBuilds = false; abortOnError = false }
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
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("io.coil-kt:coil-compose:2.7.0")          // gambar sampul & halaman
    implementation("com.squareup.okhttp3:okhttp:4.12.0")      // HTTP ke semua sumber
    implementation("org.jsoup:jsoup:1.18.1")                  // parser HTML situs
    implementation("androidx.credentials:credentials:1.3.0")  // login Google (akun Lexiaa)
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
}
