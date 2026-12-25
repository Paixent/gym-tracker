plugins { id("gym.android.library") }

android { defaultConfig { testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner" } }

dependencies {
    api(project(":core:model"))
    implementation(libs.core.ktx)
    api(libs.health.connect)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
}
