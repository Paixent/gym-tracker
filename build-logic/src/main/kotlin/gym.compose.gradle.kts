import com.android.build.api.dsl.CommonExtension

plugins {
    id("org.jetbrains.kotlin.plugin.compose")
    id("io.github.takahirom.roborazzi")
}

val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")

(extensions.getByName("android") as CommonExtension).buildFeatures.compose = true

dependencies {
    val bom = platform(libs.findLibrary("compose-bom").get())
    "implementation"(bom)
    "testImplementation"(bom)
    listOf("compose-ui", "compose-foundation", "compose-animation", "compose-material3", "compose-ui-tooling-preview", "lifecycle-runtime-compose", "lifecycle-viewmodel-compose")
        .forEach { "implementation"(libs.findLibrary(it).get()) }
    "debugImplementation"(libs.findLibrary("compose-ui-tooling").get())
    "debugImplementation"(libs.findLibrary("compose-ui-test-manifest").get())
    listOf("compose-ui-test-junit4", "roborazzi", "roborazzi-compose", "roborazzi-junit")
        .forEach { "testImplementation"(libs.findLibrary(it).get()) }
}
