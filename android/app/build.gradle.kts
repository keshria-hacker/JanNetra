import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

// A separate test install keeps cloud credentials out of local emulator sessions.
val configuredUrl = providers.gradleProperty("apiBaseUrl").getOrElse("").trim()
val testUrl = (providers.environmentVariable("JANNETRA_TEST_URL").orNull
    ?: configuredUrl.takeIf { it.trimEnd('/').endsWith(".onrender.com") })
    ?.trim()?.trimEnd('/')
if (testUrl != null) {
    require(Regex("https://[a-z0-9][a-z0-9-]*[.]onrender[.]com").matches(testUrl)) {
        "JANNETRA_TEST_URL must be your HTTPS onrender.com origin without a path"
    }
}
val apiUrl = testUrl ?: configuredUrl

android {
    namespace = "app.jannetra"
    compileSdk = 36

    defaultConfig {
        applicationId = if (testUrl == null) "app.jannetra" else "app.jannetra.cloudtest"
        buildConfigField("boolean", "CLOUD_TEST", (testUrl != null).toString())
        manifestPlaceholders["allowLocalHttp"] = (testUrl == null).toString()
        minSdk = 26
        targetSdk = 36
        versionCode = 10
        versionName = "0.7.0"
        // Leave blank to run on built-in sample data. Example: -PapiBaseUrl=http://10.0.2.2:8787/
        buildConfigField("String", "API_BASE_URL", "\"$apiUrl\"")
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        // Fast, minified build signed with the debug key. Use this to judge real speed. Never publish it.
        create("perf") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true; buildConfig = true }
    lint { disable += "MissingTranslation" }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.icons)
    implementation(libs.androidx.datastore)
    implementation(libs.androidx.exifinterface)
    implementation(libs.androidx.splashscreen)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.retrofit)
    implementation(libs.retrofit.serialization)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.coil.compose)
    implementation(libs.coil.network)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
