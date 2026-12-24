plugins {
    id("gym.android.library")
    id("gym.compose")
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:data"))
    implementation(libs.activity.compose)
    api(libs.navigation3.runtime)
}
