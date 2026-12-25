plugins {
    id("gym.feature")
    id("gym.dbtest")
}

dependencies {
    implementation(project(":core:gymengine"))
    implementation(libs.activity.compose)
}
