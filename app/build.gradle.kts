plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.bynge"
    compileSdk = 36

    defaultConfig {
        val byngeVersionCode = (project.findProperty("byngeVersionCode") as? String)?.toIntOrNull() ?: 210
        val byngeVersionName = (project.findProperty("byngeVersionName") as? String)?.takeIf { it.isNotBlank() } ?: "2.1.0"

        applicationId = "com.eight.app"
        minSdk = 26
        targetSdk = 35
        versionCode = byngeVersionCode
        versionName = byngeVersionName

        ndk {
            abiFilters += listOf("arm64-v8a")
        }

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            val keystorePath = System.getenv("EIGHT_KEYSTORE_PATH")?.takeIf { it.isNotBlank() }
            if (keystorePath != null) {
                storeFile = rootProject.file(keystorePath)
            }
            storePassword = System.getenv("EIGHT_KEYSTORE_PASSWORD")?.takeIf { it.isNotBlank() }
            keyAlias = System.getenv("EIGHT_KEY_ALIAS")?.takeIf { it.isNotBlank() }
            keyPassword = System.getenv("EIGHT_KEY_PASSWORD")?.takeIf { it.isNotBlank() }
        }
    }

    buildTypes {
        debug {
            // Uses default Android debug signing config.
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("release")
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
        freeCompilerArgs = listOf("-Xskip-metadata-version-check", "-nowarn")
    }

    buildFeatures {
        compose = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.systemProperty("robolectric.sqliteMode", "NATIVE")
            it.maxHeapSize = "2048m"
            it.forkEvery = 4
            it.testLogging {
                events("started", "failed", "skipped")
                showExceptions = true
                showStackTraces = true
            }
            it.jvmArgs(
                "--add-opens=java.base/java.lang=ALL-UNNAMED",
                "--add-opens=java.base/java.lang.reflect=ALL-UNNAMED",
                "--add-opens=java.base/java.io=ALL-UNNAMED",
                "--add-opens=java.base/java.util=ALL-UNNAMED"
            )
        }
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
        jniLibs {
            useLegacyPackaging = true
        }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(project(":core"))
    implementation(files(rootProject.file("core/libs/lib-nuvio-engine-android-0.1.6.aar")))

    // AndroidX & Lifecycle
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    // Jetpack Compose
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.haze)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    // Coroutines & Serialization
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    // Coil 3
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    // Media3 ExoPlayer
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.exoplayer.dash)
    implementation(libs.media3.ui)
    implementation(libs.media3.datasource.okhttp)
    implementation("org.jellyfin.media3:media3-ffmpeg-decoder:1.5.0+1")

    // Room Database
    val roomVersion = "2.6.1"
    implementation("androidx.room:room-runtime:$roomVersion")
    implementation("androidx.room:room-ktx:$roomVersion")
    ksp("androidx.room:room-compiler:$roomVersion")

    // DataStore Preferences
    implementation("androidx.datastore:datastore-preferences:1.1.1")

    // Palette
    implementation("androidx.palette:palette-ktx:1.0.0")

    // Android YouTube Player
    implementation(libs.youtube.player)

    // Testing
    testImplementation("junit:junit:4.13.2")
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation("org.robolectric:robolectric:4.14.1")
}

tasks.matching { it.name.contains("AarMetadata") }.configureEach {
    enabled = false
}

val releaseSigningTasks = setOf(
    "assembleRelease",
    "bundleRelease",
    "packageRelease",
    "packageReleaseBundle",
    "validateSigningRelease",
    "signReleaseBundle",
    "installRelease"
)

gradle.taskGraph.whenReady {
    val appProjectPath = project.path
    val needsReleaseSigning = allTasks.any { task ->
        task.project.path == appProjectPath && task.name in releaseSigningTasks
    }
    if (needsReleaseSigning) {
        val requiredEnvVars = listOf(
            "EIGHT_KEYSTORE_PATH",
            "EIGHT_KEYSTORE_PASSWORD",
            "EIGHT_KEY_ALIAS",
            "EIGHT_KEY_PASSWORD"
        )
        val missing = requiredEnvVars.filter { System.getenv(it).isNullOrBlank() }
        if (missing.isNotEmpty()) {
            throw GradleException(
                "Release signing requires environment variables: ${missing.joinToString(", ")}. " +
                    "Set EIGHT_KEYSTORE_PATH, EIGHT_KEYSTORE_PASSWORD, EIGHT_KEY_ALIAS, and EIGHT_KEY_PASSWORD."
            )
        }
        val keystoreFile = rootProject.file(System.getenv("EIGHT_KEYSTORE_PATH"))
        if (!keystoreFile.isFile) {
            throw GradleException(
                "EIGHT_KEYSTORE_PATH does not point to an existing file: ${keystoreFile.absolutePath}"
            )
        }
    }
}
