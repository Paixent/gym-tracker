import org.gradle.internal.os.OperatingSystem

plugins {
    id("gym.android.library")
    id("gym.room")
}

// Beides holt Gradle, damit Spiegel, Prüfung und Cache wie bei allen anderen Abhängigkeiten gelten:
// Robolectric lädt sein Android-Abbild sonst selbst von Maven Central, und das AAR von sqlite-bundled
// enthält die SQLite-Bibliothek nur für Android, nicht für den Rechner, auf dem die Tests laufen.
val robolectricAndroid = configurations.create("robolectricAndroid") { isTransitive = false }
val sqliteHost = configurations.create("sqliteHost") { isTransitive = false }

dependencies {
    api(project(":core:model"))
    implementation(libs.datastore.preferences)
    implementation(libs.documentfile)

    robolectricAndroid("org.robolectric:android-all-instrumented:16-robolectric-13921718-2-i7")
    sqliteHost("androidx.sqlite:sqlite-bundled-jvm:${libs.versions.sqlite.get()}")
}

val sqliteHostLibrary = tasks.register<Sync>("sqliteHostLibrary") {
    val arch = if (System.getProperty("os.arch") in listOf("aarch64", "arm64")) "arm64" else "x64"
    val os = with(OperatingSystem.current()) { if (isWindows) "windows" else if (isMacOsX) "osx" else "linux" }
    val jar = sqliteHost
    from({ zipTree(jar.singleFile) }) {
        include("natives/${os}_$arch/*")
        eachFile { path = "sqliteJni.bin" }
        includeEmptyDirs = false
    }
    into(layout.buildDirectory.dir("sqlite-host"))
}

/** Systemeigenschaften mit Pfaden, die erst beim Ausführen feststehen. */
class HostPaths(
    @get:InputFiles @get:PathSensitive(PathSensitivity.NAME_ONLY) val android: FileCollection,
    @get:InputFiles @get:PathSensitive(PathSensitivity.NAME_ONLY) val sqlite: FileCollection,
) : CommandLineArgumentProvider {
    override fun asArguments() = listOf(
        "-Drobolectric.offline=true",
        "-Drobolectric.dependency.dir=${android.singleFile.parent}",
        "-Dandroidx.sqlite.driver.bundled.path=${sqlite.singleFile}",
        "-Dandroidx.sqlite.driver.bundled.name=sqliteJni.bin",
    )
}

tasks.withType<Test>().configureEach {
    jvmArgumentProviders += HostPaths(robolectricAndroid, files(sqliteHostLibrary))
}
