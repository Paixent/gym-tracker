plugins {
    id("gym.android.application")
    id("gym.compose")
    id("gym.dbtest")
}

val versionFile = providers.fileContents(rootProject.layout.projectDirectory.file("version.txt")).asText.map { it.trim() }

android {
    namespace = "io.github.paixent.gymtracker"
    defaultConfig {
        applicationId = "io.github.paixent.gymtracker"
        val (major, minor, patch) = versionFile.get().split(".").map(String::toInt)
        versionCode = major * 1_000_000 + minor * 1_000 + patch
        versionName = versionFile.get()
        // Handys und der Emulator. Alles andere macht nur die Datei größer.
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
    }
    signingConfigs {
        create("release") {
            providers.environmentVariable("GYM_KEYSTORE").orNull?.let {
                storeFile = file(it)
                storePassword = System.getenv("GYM_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("GYM_KEY_ALIAS")
                keyPassword = System.getenv("GYM_KEY_PASSWORD")
            }
        }
    }
    buildTypes {
        debug { applicationIdSuffix = ".debug" }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release").takeIf { it.storeFile != null }
        }
    }
    buildFeatures { buildConfig = true }
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:data"))
    implementation(project(":core:device"))
    implementation(project(":core:ui"))
    implementation(project(":core:updater"))
    implementation(project(":core:gymengine"))
    listOf("home", "plan", "training", "exercises", "stats", "supplements", "gym", "settings").forEach { implementation(project(":feature:$it")) }
    implementation(libs.activity.compose)
    implementation(libs.core.ktx)
    implementation(libs.core.splashscreen)
    implementation(libs.navigation3.runtime)
    implementation(libs.navigation3.ui)
    implementation(libs.lifecycle.viewmodel.navigation3)
    implementation(libs.profileinstaller)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.junit)
    testImplementation(libs.coroutines.test)
}
