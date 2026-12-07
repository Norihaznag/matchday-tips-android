import org.jetbrains.kotlin.gradle.dsl.JvmTarget


plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val admobAppId = providers.gradleProperty("ADMOB_APP_ID").orElse(providers.environmentVariable("ADMOB_APP_ID")).orNull
val admobBannerId = providers.gradleProperty("ADMOB_BANNER_ID").orElse(providers.environmentVariable("ADMOB_BANNER_ID")).orNull
val dataApiBaseUrl = providers.gradleProperty("DATA_API_BASE_URL").orElse(providers.environmentVariable("DATA_API_BASE_URL")).orNull
val signingStore = System.getenv("SIGNING_KEYSTORE_PATH")
val signingAlias = System.getenv("SIGNING_KEY_ALIAS")
val signingStorePassword = System.getenv("SIGNING_STORE_PASSWORD")
val signingKeyPassword = System.getenv("SIGNING_KEY_PASSWORD")

android {
    namespace = "com.whispers.football"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.whispers.football"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"

        manifestPlaceholders["ADMOB_APP_ID"] = admobAppId ?: "ca-app-pub-3940256099942544~3347511713"
        buildConfigField("String", "DATA_API_BASE_URL", "\"" + (dataApiBaseUrl ?: "https://YOUR_WORKER.workers.dev") + "\"")
        buildConfigField("String", "ADMOB_BANNER_ID", "\"" + (admobBannerId ?: "ca-app-pub-3940256099942544/9214589741") + "\"")
    }

    signingConfigs {
        create("release") {
            if (!signingStore.isNullOrBlank()) {
                storeFile = file(signingStore)
                storePassword = signingStorePassword
                keyAlias = signingAlias
                keyPassword = signingKeyPassword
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
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }
    // Kotlin 2.3: use the typed compilerOptions DSL.

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.10.00"))
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("com.google.android.gms:play-services-ads:25.5.0")
    implementation("com.google.android.ump:user-messaging-platform:4.0.0")
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")
    debugImplementation("androidx.compose.ui:ui-tooling")
}

tasks.register("verifyPlayReleaseConfig") {
    doLast {
        val required = mapOf(
            "ADMOB_APP_ID" to admobAppId,
            "ADMOB_BANNER_ID" to admobBannerId,
            "DATA_API_BASE_URL" to dataApiBaseUrl,
            "SIGNING_KEYSTORE_PATH" to signingStore,
            "SIGNING_KEY_ALIAS" to signingAlias,
            "SIGNING_STORE_PASSWORD" to signingStorePassword,
            "SIGNING_KEY_PASSWORD" to signingKeyPassword
        )
        val missing = required.filterValues { it.isNullOrBlank() }.keys
        if (missing.isNotEmpty()) throw GradleException("Cannot create a Play release. Configure: " + missing.joinToString(", "))
        if (dataApiBaseUrl!!.contains("YOUR_WORKER")) throw GradleException("DATA_API_BASE_URL still points to the placeholder worker.")
    }
}
tasks.matching { it.name == "bundleRelease" }.configureEach { dependsOn("verifyPlayReleaseConfig") }
