import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

// Screenshot tests (Paparazzi) run only on request: ./gradlew :app:recordPaparazziDebug -Pscreenshots
// Keeping the plugin and its sources out of normal builds means a layoutlib hiccup can never block CI.
val screenshots = project.hasProperty("screenshots")
if (screenshots) apply(plugin = "app.cash.paparazzi")

// Firebase (Google sign-in + cloud sync) is configured by app/google-services.json, which CI writes
// from the GOOGLE_SERVICES_JSON secret. Without it the app builds, and the sign-in screen says that
// sign-in is not configured instead of crashing.
val firebaseConfigured = file("google-services.json").exists()
if (firebaseConfigured) apply(plugin = "com.google.gms.google-services")

// Secrets come from environment variables (CI) or local.properties (dev machine). Never commit them.
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun secret(name: String): String? = System.getenv(name) ?: localProps.getProperty(name)

val releaseKeystore = secret("MAM_KEYSTORE_FILE")?.let { rootProject.file(it) }?.takeIf { it.exists() }

android {
    namespace = "app.mamenglish"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.mamenglish"
        minSdk = 26
        // Only the app's two UI languages: drops unused library translations so every screen,
        // including system/library strings, is consistently English or Vietnamese.
        resourceConfigurations += listOf("en", "vi")
        targetSdk = 35
        versionCode = (secret("MAM_VERSION_CODE") ?: "1").toInt()
        versionName = secret("MAM_VERSION_NAME")?.removePrefix("v")?.takeIf { it.isNotBlank() } ?: "0.1.0"

        // Offline dictionary pack (built by .github/workflows/dictionary.yml). Direct download only works
        // when the hosting is public; for a private repo the app offers "import downloaded file" instead.
        buildConfigField(
            "String", "DICT_PACK_URL",
            "\"${secret("DICT_PACK_URL") ?: "https://github.com/vuhuusy/mam-english/releases/download/dict-v2/mam-dict-v2.sqlite.gz"}\"",
        )
        buildConfigField(
            "String", "DICT_RELEASES_PAGE",
            "\"${secret("DICT_RELEASES_PAGE") ?: "https://github.com/vuhuusy/mam-english/releases"}\"",
        )
    }

    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = releaseKeystore
                storePassword = secret("MAM_KEYSTORE_PASSWORD")
                keyAlias = secret("MAM_KEY_ALIAS")
                keyPassword = secret("MAM_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Without a release keystore the APK is signed with the debug key so it is still installable.
            // Fine for personal sideloading, NOT for Play Store distribution.
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
    if (screenshots) sourceSets["test"].java.srcDir("src/screenshotTest/kotlin")
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.extended)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    implementation(libs.datastore.preferences)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.browser)
    implementation(libs.okhttp)
    implementation(libs.glance.appwidget)
    implementation(libs.glance.material3)

    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services)
    implementation(libs.googleid)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
