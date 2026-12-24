plugins {
    id("gym.android.library")
    id("gym.compose")
}

dependencies {
    "implementation"(project(":core:model"))
    "implementation"(project(":core:data"))
    "implementation"(project(":core:ui"))
}
