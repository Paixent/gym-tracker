plugins { `kotlin-dsl` }

dependencies {
    implementation(libs.agp)
    implementation(libs.kotlin.gradle)
    implementation(libs.compose.compiler.gradle)
    implementation(libs.serialization.gradle)
    implementation(libs.ksp.gradle)
    implementation(libs.roborazzi.gradle)
}
