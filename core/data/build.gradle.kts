plugins {
    id("gym.android.library")
    id("gym.room")
    id("gym.dbtest")
}

dependencies {
    api(project(":core:model"))
    implementation(libs.datastore.preferences)
}
