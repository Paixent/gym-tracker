plugins { id("com.google.devtools.ksp") }

val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")

ksp { arg("room.schemaLocation", "$projectDir/schemas") }

dependencies {
    "implementation"(libs.findLibrary("room-runtime").get())
    "implementation"(libs.findLibrary("sqlite-bundled").get())
    "ksp"(libs.findLibrary("room-compiler").get())
    "testImplementation"(libs.findLibrary("room-testing").get())
}
