import java.util.Properties
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.hilt.android)
    alias(libs.plugins.ksp)
}

// Release signing inputs live outside the repo: app/keystore.properties (git-ignored) with
// storeFile, storePassword, keyAlias, keyPassword. Missing file means release tasks fail closed.
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val hasReleaseSigning = listOf("storeFile", "storePassword", "keyAlias", "keyPassword")
    .all { !keystoreProps.getProperty(it).isNullOrBlank() }

android {
    namespace = "com.waypoint.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.waypoint.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // â”€â”€ Build Config fields for secrets â”€â”€
        // Replace these placeholder values with your real keys.
        buildConfigField("String", "SUPABASE_URL", "\"https://sjkldowaoemlaipezqjx.supabase.co\"")
        buildConfigField("String", "SUPABASE_ANON_KEY", "\"sb_publishable_0o3cBt8viWEwVLT3RasjwQ_PMtRSgmx\"")
        manifestPlaceholders["usesCleartext"] = "false"
        buildConfigField("String", "WEB_CLIENT_ID", "\"47630078561-moue3vvrpgohqb2vgnb0fuuoreaemf08.apps.googleusercontent.com\"") // from Google Cloud Console
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            if (project.findProperty("waypointSignedDebug") == "true" && hasReleaseSigning) signingConfig = signingConfigs.getByName("release")
            buildConfigField("String", "BACKEND_BASE_URL", "\"" + ((project.findProperty("waypointDebugUrl") as String?) ?: "http://10.0.2.2:8000").trim() + "\"") // local dev backend
            manifestPlaceholders["usesCleartext"] = "true"
        }
        release {
            if (hasReleaseSigning) signingConfig = signingConfigs.getByName("release")
            buildConfigField("String", "BACKEND_BASE_URL", "\"" + ((project.findProperty("waypointReleaseUrl") as String?) ?: "").trim() + "\"")
            manifestPlaceholders["usesCleartext"] = "false"
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all { it.systemProperty("roborazzi.test.record", "true"); it.maxHeapSize = "700m" }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation("org.maplibre.gl:android-sdk:11.5.2")
    implementation("com.composables:icons-lucide-android:1.1.0")
    // Core Android
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.splashscreen)

    // Compose (BOM manages versions)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)

    // Background refresh for leave alerts
    implementation("androidx.work:work-runtime-ktx:2.9.1")

    // Navigation
    implementation(libs.androidx.navigation.compose)

    // Hilt DI
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)

    // Networking
    implementation(libs.retrofit)
    implementation(libs.retrofit.moshi)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.moshi)
    ksp(libs.moshi.codegen)

    // Supabase
    implementation(platform(libs.supabase.bom))
    implementation(libs.supabase.auth)
    implementation(libs.supabase.postgrest)
    implementation(libs.ktor.client.okhttp)

    // Google Fonts
    implementation(libs.androidx.ui.text.google.fonts)

    // Google Credential Manager (Sign-In)
    implementation(libs.credentials)
    implementation(libs.credentials.play.services)
    implementation(libs.googleid)
    // Offline access (server auth code) for Calendar scope
    implementation(libs.play.services.auth)

    // Image loading
    implementation(libs.coil.compose)

    // Testing
    testImplementation(libs.junit)
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.1")
    testImplementation("org.robolectric:robolectric:4.13")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.26.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.26.0")
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.ui.test.junit4)
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
}

// Release builds fail closed: they need an explicit https backend URL and never fall back to the debug one.
tasks.configureEach {
    if (name == "assembleRelease" || name == "bundleRelease" || name == "packageRelease" || name == "compileReleaseKotlin") {
        doFirst {
            val u = ((project.findProperty("waypointReleaseUrl") as String?) ?: "").trim()
            require(u.startsWith("https://")) { "Release build needs -PwaypointReleaseUrl=https://<deployed backend>. No release backend URL is configured." }
            require(hasReleaseSigning) { "Release build needs app/keystore.properties (storeFile, storePassword, keyAlias, keyPassword). No release keystore is configured." }
        }
    }
}