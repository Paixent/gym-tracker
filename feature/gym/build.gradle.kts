plugins { id("gym.feature") }

dependencies {
    implementation(project(":core:gymengine"))
    implementation(libs.activity.compose)
}
