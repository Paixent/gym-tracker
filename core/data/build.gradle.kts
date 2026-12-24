plugins {
    id("gym.android.library")
    id("gym.room")
}

dependencies {
    api(project(":core:model"))
    implementation(libs.datastore.preferences)
    implementation(libs.documentfile)
}
