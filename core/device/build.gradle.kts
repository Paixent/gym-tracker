plugins { id("gym.android.library") }

dependencies {
    api(project(":core:model"))
    implementation(libs.core.ktx)
    api(libs.health.connect)
}
