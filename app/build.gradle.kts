import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

/**
 * Optional, developer-supplied configuration.
 *
 * The app ships with no keys and needs none: its primary data source (NSE India) is a
 * public, keyless endpoint. These entries only exist so a developer can plug in their own
 * *licensed* provider for data that has no free public API (GMP, financials) without
 * touching source code. Absent values leave the corresponding provider disabled, and the
 * UI reports that data as unavailable rather than inventing it.
 */
val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

fun localProperty(key: String): String = localProperties.getProperty(key).orEmpty()

android {
    namespace = "com.prabh.ipotracker"
    compileSdk {
        version = release(libs.versions.compileSdk.get().toInt()) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.prabh.ipotracker"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables.useSupportLibrary = true

        // --- Pluggable market-data providers (all optional, all default to disabled) ---
        buildConfigField("String", "GMP_PROVIDER_BASE_URL", "\"${localProperty("gmp.provider.baseUrl")}\"")
        buildConfigField("String", "GMP_PROVIDER_API_KEY", "\"${localProperty("gmp.provider.apiKey")}\"")
        buildConfigField("String", "FINANCIALS_PROVIDER_BASE_URL", "\"${localProperty("financials.provider.baseUrl")}\"")
        buildConfigField("String", "FINANCIALS_PROVIDER_API_KEY", "\"${localProperty("financials.provider.apiKey")}\"")
        // IPO Guru's free GMP plan: request a key on its developer page.
        buildConfigField("String", "IPOGURU_API_KEY", "\"${localProperty("ipoguru.apiKey")}\"")
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            // A published APK must not carry the developer's key: anyone could extract it, and
            // every install would share one free quota. Users paste their own in Settings.
            buildConfigField("String", "IPOGURU_API_KEY", "\"\"")
            // Keeps `assembleRelease` runnable straight after cloning. Published APKs are signed
            // with the release keystore via Build > Generate Signed App Bundle or APK, which
            // overrides this.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
        // minSdk is 24, but the whole app uses java.time. Desugaring backports it.
        isCoreLibraryDesugaringEnabled = true
    }

    packaging {
        resources.excludes += setOf(
            "/META-INF/{AL2.0,LGPL2.1}",
            "META-INF/INDEX.LIST",
            "META-INF/DEPENDENCIES",
        )
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

ksp {
    // Room's generated schema is not exported: the database is a rebuildable cache of
    // public data, and destructive migration is the correct policy for it.
    arg("room.incremental", "true")
}

dependencies {

    /*
     * Kotlin metadata ceiling.
     *
     * AGP 9.1.0 compiles this project with its built-in Kotlin 2.2.10, and a 2.2 compiler
     * can only read class metadata up to version 2.3.0. Gradle resolves kotlin-stdlib to
     * the highest version any dependency asks for, so a single library requesting 2.4.0 is
     * enough to break the whole build with a confusing "incompatible version of Kotlin"
     * error pointing at generated code.
     *
     * Pinning it strictly keeps that from happening silently again: a dependency that
     * genuinely needs a newer stdlib now fails with an explicit version conflict instead.
     * Raise this only alongside the Kotlin compiler itself.
     */
    implementation("org.jetbrains.kotlin:kotlin-stdlib") {
        version { strictly("2.3.21") }
        because("AGP 9.1.0's built-in Kotlin 2.2.10 cannot read 2.4.0 class metadata")
    }

    // --- Compose ---
    val composeBom = platform(libs.compose.bom)
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.material3.window.size)
    implementation(libs.compose.material.icons.extended)

    // --- AndroidX ---
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.splashscreen)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime)

    // --- Room ---
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    // --- Networking ---
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.json)
    implementation(libs.ktor.client.logging)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    // --- DI ---
    implementation(libs.koin.android)
    implementation(libs.koin.androidx.compose)

    // --- Images ---
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    coreLibraryDesugaring(libs.desugar.jdk.libs)

    // --- Test ---
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.ktor.client.mock)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)
}
