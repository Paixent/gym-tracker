plugins { id("gym.feature") }

dependencies {
    "implementation"(project(":core:updater"))
    "implementation"(libs.activity.compose)
}
